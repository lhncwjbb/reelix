from __future__ import annotations

import base64
import hashlib
import hmac
import json
import mimetypes
import os
import queue
import random
import re
import shutil
import sqlite3
import subprocess
import threading
import time
from contextlib import asynccontextmanager
from pathlib import Path
from typing import Optional

from fastapi import FastAPI, HTTPException, Query, Request, Response
from fastapi.responses import (FileResponse, HTMLResponse, JSONResponse,
                               StreamingResponse)
from fastapi.staticfiles import StaticFiles
from fastapi.middleware.gzip import GZipMiddleware

def _parse_roots(raw: str) -> list[Path]:
    roots: list[Path] = []
    for part in str(raw or "").replace(";", ",").split(","):
        part = part.strip()
        if not part:
            continue
        rp = Path(part).resolve()
        if rp not in roots:
            roots.append(rp)
    return roots


def _discover_roots() -> list[Path]:
    explicit = _parse_roots(os.environ.get("MEDIA_ROOT", ""))
    if explicit:
        return explicit
    roots: list[Path] = []
    base = Path("/media")
    if base.is_dir():
        roots.append(base)
    try:
        for item in sorted(Path("/").iterdir(), key=lambda x: x.name):
            if re.fullmatch(r"media\d+", item.name) and item.is_dir() and item not in roots:
                roots.append(item)
    except OSError:
        pass
    mnt = Path("/mnt")
    if mnt.is_dir():
        try:
            for item in sorted(mnt.iterdir(), key=lambda x: x.name):
                if item.is_dir() and item not in roots:
                    roots.append(item)
        except OSError:
            pass
    return roots or [base]


def _root_labels(roots: list[Path]) -> list[str]:
    labels: list[str] = []
    used: dict[str, int] = {}
    for root in roots:
        if str(root) == "/media":
            labels.append("")
            continue
        name = root.name or "media"
        count = used.get(name, 0) + 1
        used[name] = count
        labels.append(name if count == 1 else f"{name}{count}")
    return labels


MEDIA_ROOTS = _discover_roots()
MEDIA_LABELS = _root_labels(MEDIA_ROOTS)
MULTI_ROOT = len(MEDIA_ROOTS) > 1
MEDIA_ROOT = MEDIA_ROOTS[0]
DATA_DIR = Path(os.environ.get("DATA_DIR", "/data")).resolve()
STATIC_DIR = Path(__file__).parent / "static"
THUMB_DIR = DATA_DIR / "thumbs"
TRANSCODE_DIR = DATA_DIR / "transcode"
DB_PATH = DATA_DIR / "reelix.db"

VIDEO_EXTS = {".mp4", ".m4v", ".mov", ".webm", ".mkv", ".avi", ".flv",
              ".ts", ".m2ts", ".mts", ".wmv", ".mpg", ".mpeg", ".3gp", ".ogv",
              ".rmvb", ".rm", ".vob", ".f4v"}
MIME_MAP = {".mp4": "video/mp4", ".m4v": "video/mp4", ".mov": "video/quicktime",
            ".webm": "video/webm", ".mkv": "video/x-matroska", ".avi": "video/x-msvideo",
            ".flv": "video/x-flv", ".ts": "video/mp2t", ".m2ts": "video/mp2t",
            ".mts": "video/mp2t", ".wmv": "video/x-ms-wmv", ".mpg": "video/mpeg",
            ".mpeg": "video/mpeg", ".3gp": "video/3gpp", ".ogv": "video/ogg",
            ".rmvb": "video/vnd.rn-realvideo", ".rm": "video/vnd.rn-realvideo",
            ".vob": "video/mpeg", ".f4v": "video/mp4"}
SUB_EXTS = (".srt", ".vtt", ".ass", ".ssa")
SKIP_DIRS = {"@eaDir", "#recycle", "$RECYCLE.BIN", "System Volume Information",
             ".thumbnails", "__MACOSX"}

COOKIE = "reelix_session"
TOKEN_TTL = 12 * 3600
VERSION = "1.0.0"

DEFAULT_SETTINGS = {
    "swipe_mode": "vertical",
    "start_mute": "1",
    "mute": "1",
    "loop_single": "0",
    "speed": "1",
    "fit": "cover",
    "transcode_auto": "0",
    "theme": "dark",
    "volume": "1",
    "folder": "",
    "sort": "random",
}

for d in (DATA_DIR, THUMB_DIR, TRANSCODE_DIR):
    d.mkdir(parents=True, exist_ok=True)

_db_lock = threading.Lock()
_db: Optional[sqlite3.Connection] = None


def db() -> sqlite3.Connection:
    global _db
    if _db is None:
        _db = sqlite3.connect(DB_PATH, check_same_thread=False)
        _db.row_factory = sqlite3.Row
        _db.execute("PRAGMA journal_mode=WAL")
        _db.execute("PRAGMA synchronous=NORMAL")
    return _db


def q(sql: str, args: tuple = (), one: bool = False):
    with _db_lock:
        cur = db().execute(sql, args)
        rows = cur.fetchall()
        db().commit()
    if one:
        return rows[0] if rows else None
    return rows


def init_db() -> None:
    with _db_lock:
        c = db()
        c.executescript(
            """
            CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT);
            CREATE TABLE IF NOT EXISTS favorites (path TEXT PRIMARY KEY, created_at REAL);
            CREATE TABLE IF NOT EXISTS history (
                path TEXT PRIMARY KEY, position REAL DEFAULT 0, duration REAL DEFAULT 0,
                plays INTEGER DEFAULT 0, last_played REAL);
            CREATE TABLE IF NOT EXISTS thumbs (path TEXT PRIMARY KEY, created_at REAL);
            """
        )
        c.commit()
    for k, v in DEFAULT_SETTINGS.items():
        if q("SELECT 1 FROM settings WHERE key=?", (k,), one=True) is None:
            q("INSERT INTO settings(key,value) VALUES(?,?)", (k, v))

    if q("SELECT 1 FROM settings WHERE key='admin_hash'", one=True) is None:
        pwd = os.environ.get("ADMIN_PASSWORD", "").strip() or "reelix"
        set_setting("admin_hash", hash_password(pwd))
        set_setting("password_is_default", "0" if os.environ.get("ADMIN_PASSWORD") else "1")
    if q("SELECT 1 FROM settings WHERE key='admin_user'", one=True) is None:
        set_setting("admin_user", os.environ.get("ADMIN_USERNAME", "").strip() or "admin")


def get_settings() -> dict:
    out = dict(DEFAULT_SETTINGS)
    for r in q("SELECT key,value FROM settings"):
        out[r["key"]] = r["value"]
    return out


def set_setting(key: str, value: str) -> None:
    q("INSERT INTO settings(key,value) VALUES(?,?) "
      "ON CONFLICT(key) DO UPDATE SET value=excluded.value", (key, value))


def hash_password(pwd: str) -> str:
    salt = os.urandom(16).hex()
    h = hashlib.pbkdf2_hmac("sha256", pwd.encode(), bytes.fromhex(salt), 120_000)
    return f"{salt}${h.hex()}"


def admin_user() -> str:
    row = q("SELECT value FROM settings WHERE key='admin_user'", one=True)
    return (row["value"] if row else "") or "admin"


def set_admin_user(name: str) -> None:
    set_setting("admin_user", name)


def check_login(username: str, pwd: str) -> bool:
    ok_user = hmac.compare_digest(username.strip().casefold(), admin_user().casefold())
    ok_pwd = check_password(pwd)
    return ok_user and ok_pwd


def check_password(pwd: str) -> bool:
    row = q("SELECT value FROM settings WHERE key='admin_hash'", one=True)
    if not row:
        return False
    try:
        salt, h = row["value"].split("$", 1)
        calc = hashlib.pbkdf2_hmac("sha256", pwd.encode(), bytes.fromhex(salt), 120_000)
        return hmac.compare_digest(calc.hex(), h)
    except Exception:
        return False


def secret() -> bytes:
    row = q("SELECT value FROM settings WHERE key='secret'", one=True)
    if row:
        return bytes.fromhex(row["value"])
    s = os.urandom(32)
    set_setting("secret", s.hex())
    return s


def _b64(data: bytes) -> str:
    return base64.urlsafe_b64encode(data).decode().rstrip("=")


def _unb64(s: str) -> bytes:
    return base64.urlsafe_b64decode(s + "=" * (-len(s) % 4))


def make_token(payload: dict) -> str:
    raw = json.dumps(payload, separators=(",", ":")).encode()
    sig = hmac.new(secret(), raw, hashlib.sha256).digest()[:16]
    return _b64(raw) + "." + _b64(sig)


def read_token(token: str) -> Optional[dict]:
    try:
        raw_s, sig_s = token.split(".", 1)
        raw = _unb64(raw_s)
        sig = hmac.new(secret(), raw, hashlib.sha256).digest()[:16]
        if not hmac.compare_digest(sig, _unb64(sig_s)):
            return None
        data = json.loads(raw)
        if data.get("exp", 0) < time.time():
            return None
        return data
    except Exception:
        return None


def session_epoch() -> int:
    row = q("SELECT value FROM settings WHERE key='session_epoch'", one=True)
    try:
        return int(row["value"]) if row else 0
    except Exception:
        return 0


def bump_epoch() -> None:
    set_setting("session_epoch", str(session_epoch() + 1))


def require(request: Request) -> None:
    data = read_token(request.cookies.get(COOKIE, ""))
    if data is None or data.get("ep") != session_epoch():
        raise HTTPException(status_code=401, detail="未登录")


_login_fails: dict[str, list] = {}


_scan_lock = threading.Lock()
_scan_cache = {"items": [], "ts": 0.0}


_scan_state = {"refreshing": False}


def _scan_walk() -> list[dict]:
    items = []
    seen: set[str] = set()
    for root, prefix in zip(MEDIA_ROOTS, MEDIA_LABELS):
        if not root.exists():
            continue
        for base, dirs, files in os.walk(root):
            dirs[:] = [d for d in dirs if d not in SKIP_DIRS and not d.startswith(".")]
            for fn in files:
                if fn.startswith("."):
                    continue
                ext = os.path.splitext(fn)[1].lower()
                if ext not in VIDEO_EXTS:
                    continue
                full = Path(base) / fn
                try:
                    st = full.stat()
                except OSError:
                    continue
                rel = str(full.relative_to(root)).replace(os.sep, "/")
                if prefix:
                    rel = prefix + "/" + rel
                if rel in seen:
                    continue
                seen.add(rel)
                name = os.path.splitext(fn)[0]
                sub = any((Path(base) / (name + se)).exists() for se in SUB_EXTS)
                items.append({
                    "path": rel,
                    "name": name,
                    "folder": os.path.dirname(rel) or "根目录",
                    "size": st.st_size,
                    "mtime": st.st_mtime,
                    "sub": sub,
                })
    return items


def _scan_refresh() -> None:
    try:
        items = _scan_walk()
        with _scan_lock:
            _scan_cache["items"] = items
            _scan_cache["ts"] = time.time()
    finally:
        with _scan_lock:
            _scan_state["refreshing"] = False


def scan_media(force: bool = False) -> list[dict]:
    now = time.time()
    start = False
    with _scan_lock:
        cached = _scan_cache["items"]
        fresh = (now - _scan_cache["ts"]) < 300
        if cached and fresh and not force:
            return cached
        if cached and not _scan_state["refreshing"]:
            _scan_state["refreshing"] = True
            start = True
    if start:
        threading.Thread(target=_scan_refresh, daemon=True).start()
        return cached
    if cached:
        return cached
    items = _scan_walk()
    with _scan_lock:
        _scan_cache["items"] = items
        _scan_cache["ts"] = time.time()
    return items


def safe_path(rel: str) -> Path:
    rel = (rel or "").lstrip("/")
    if "\x00" in rel:
        raise HTTPException(400, "非法路径")
    root = MEDIA_ROOTS[0]
    rest = rel
    head, _, tail = rel.partition("/")
    for r, label in zip(MEDIA_ROOTS, MEDIA_LABELS):
        if label and label == head:
            root, rest = r, tail
            break
    p = (root / rest).resolve()
    try:
        p.relative_to(root)
    except ValueError:
        raise HTTPException(400, "非法路径")
    return p


def migrate_paths() -> None:
    if not MULTI_ROOT:
        return
    try:
        items = scan_media()
    except Exception:
        return
    labels = {label for label in MEDIA_LABELS if label}
    amap: dict[str, str] = {}
    for it in items:
        head, _, tail = it["path"].partition("/")
        if tail and head in labels:
            amap.setdefault(tail, it["path"])
    if not amap:
        return
    moved = 0
    for table in ("history", "favorites"):
        for row in q(f"SELECT path FROM {table}"):
            old = row["path"]
            new = amap.get(old)
            if not new or new == old:
                continue
            q(f"DELETE FROM {table} WHERE path=?", (new,))
            q(f"UPDATE {table} SET path=? WHERE path=?", (new, old))
            moved += 1
    if moved:
        print(f"[Reelix] 已迁移 {moved} 条收藏/历史到多挂载路径", flush=True)


def decorate(items: list[dict], hist: Optional[dict] = None, favs: Optional[set] = None) -> list[dict]:
    if hist is None:
        hist = {r["path"]: r for r in q("SELECT path,position,duration,plays,last_played FROM history")}
    if favs is None:
        favs = {r["path"] for r in q("SELECT path FROM favorites")}
    out = []
    for it in items:
        h = hist.get(it["path"])
        d = dict(it)
        d["pos"] = round(float(h["position"]), 1) if h and h["position"] else 0
        d["plays"] = int(h["plays"]) if h else 0
        d["fav"] = it["path"] in favs
        out.append(d)
    return out


_thumb_q: "queue.Queue[str]" = queue.Queue()
_thumb_pending: set[str] = set()
_thumb_lock = threading.Lock()
NICE = ["nice", "-n", "19"] if shutil.which("nice") else []


def thumb_file(rel: str) -> Path:
    return THUMB_DIR / (hashlib.md5(rel.encode()).hexdigest() + ".jpg")


def make_thumb(rel: str) -> None:
    src = safe_path(rel)
    if not src.exists():
        return
    out = thumb_file(rel)
    tmp = out.with_suffix(".tmp.jpg")
    cmd = NICE + ["ffmpeg", "-y", "-loglevel", "error", "-threads", "1", "-ss", "1", "-i", str(src),
                  "-frames:v", "1", "-vf", "scale='min(360,iw)':-2", "-q:v", "6", str(tmp)]
    try:
        r = subprocess.run(cmd, timeout=45, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if r.returncode != 0 or not tmp.exists():
            cmd[cmd.index("-ss") + 1] = "0"
            subprocess.run(cmd, timeout=45, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if tmp.exists():
            tmp.replace(out)
            q("INSERT OR REPLACE INTO thumbs(path,created_at) VALUES(?,?)", (rel, time.time()))
    finally:
        if tmp.exists():
            try:
                tmp.unlink()
            except OSError:
                pass


def thumb_worker() -> None:
    while True:
        rel = _thumb_q.get()
        try:
            make_thumb(rel)
        except Exception:
            pass
        finally:
            with _thumb_lock:
                _thumb_pending.discard(rel)
            _thumb_q.task_done()
        time.sleep(0.05)


def enqueue_thumb(rel: str) -> None:
    with _thumb_lock:
        if rel in _thumb_pending:
            return
        _thumb_pending.add(rel)
    _thumb_q.put(rel)


_transcode: dict[str, dict] = {}
_tc_lock = threading.Lock()
_tc_sem = threading.Semaphore(1)


def probe_duration(path: Path) -> float:
    try:
        r = subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration",
                            "-of", "default=nw=1:nk=1", str(path)],
                           capture_output=True, text=True, timeout=20)
        return float(r.stdout.strip() or 0)
    except Exception:
        return 0.0


def transcode_file(rel: str) -> Path:
    return TRANSCODE_DIR / (hashlib.md5(rel.encode()).hexdigest() + ".mp4")


def _run_transcode(rel: str) -> None:
    with _tc_sem:
        try:
            src = safe_path(rel)
            out = transcode_file(rel)
            tmp = out.with_suffix(".part.mp4")
            dur = probe_duration(src)
            with _tc_lock:
                _transcode[rel] = {"state": "running", "progress": 0.0}
            cmd = NICE + ["ffmpeg", "-y", "-loglevel", "error", "-i", str(src),
                          "-c:v", "libx264", "-preset", "veryfast", "-crf", "26",
                          "-threads", "2", "-c:a", "aac", "-b:a", "96k", "-ac", "2",
                          "-movflags", "+faststart", "-pix_fmt", "yuv420p",
                          "-progress", "pipe:1", "-nostats", str(tmp)]
            p = subprocess.Popen(cmd, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL, text=True)
            assert p.stdout is not None
            for line in p.stdout:
                line = line.strip()
                if line.startswith("out_time_us=") and dur > 0:
                    try:
                        pct = min(0.99, int(line.split("=")[1]) / 1e6 / dur)
                        with _tc_lock:
                            _transcode[rel] = {"state": "running", "progress": round(pct, 3)}
                    except ValueError:
                        pass
            p.wait()
            if p.returncode == 0 and tmp.exists() and tmp.stat().st_size > 0:
                tmp.replace(out)
                with _tc_lock:
                    _transcode[rel] = {"state": "ready", "progress": 1.0}
            else:
                if tmp.exists():
                    tmp.unlink(missing_ok=True)
                with _tc_lock:
                    _transcode[rel] = {"state": "error", "progress": 0.0}
        except Exception:
            with _tc_lock:
                _transcode[rel] = {"state": "error", "progress": 0.0}


def start_transcode(rel: str) -> dict:
    out = transcode_file(rel)
    if out.exists() and out.stat().st_size > 0:
        return {"state": "ready", "progress": 1.0}
    with _tc_lock:
        st = _transcode.get(rel)
        if st and st["state"] in ("running", "queued"):
            return st
        _transcode[rel] = {"state": "queued", "progress": 0.0}
    threading.Thread(target=_run_transcode, args=(rel,), daemon=True).start()
    return {"state": "queued", "progress": 0.0}


def range_response(path: Path, request: Request, media_type: str = "") -> Response:
    if not path.exists() or not path.is_file():
        raise HTTPException(404, "文件不存在")
    size = path.stat().st_size
    if not media_type:
        media_type = MIME_MAP.get(path.suffix.lower()) or mimetypes.guess_type(path.name)[0] or "application/octet-stream"
    rng = request.headers.get("range")
    common = {"Accept-Ranges": "bytes", "Cache-Control": "no-cache"}
    if rng:
        m = re.match(r"bytes=(\d*)-(\d*)", rng)
        if not m:
            raise HTTPException(416, "Range 无效")
        start = int(m.group(1)) if m.group(1) else 0
        end = int(m.group(2)) if m.group(2) else size - 1
        if start >= size:
            raise HTTPException(416, "Range 越界",
                                headers={"Content-Range": f"bytes */{size}"})
        end = min(end, size - 1)
        length = end - start + 1

        def gen():
            with open(path, "rb") as f:
                f.seek(start)
                left = length
                while left > 0:
                    chunk = f.read(min(1024 * 512, left))
                    if not chunk:
                        break
                    left -= len(chunk)
                    yield chunk

        headers = dict(common)
        headers["Content-Range"] = f"bytes {start}-{end}/{size}"
        headers["Content-Length"] = str(length)
        return StreamingResponse(gen(), status_code=206, media_type=media_type, headers=headers)

    def gen_full():
        with open(path, "rb") as f:
            while True:
                chunk = f.read(1024 * 512)
                if not chunk:
                    break
                yield chunk

    headers = dict(common)
    headers["Content-Length"] = str(size)
    return StreamingResponse(gen_full(), status_code=200, media_type=media_type, headers=headers)


def srt_to_vtt(text: str) -> str:
    text = text.replace("\r\n", "\n").replace("\r", "\n")
    lines = text.split("\n")
    out = ["WEBVTT", ""]
    for ln in lines:
        if re.match(r"^\d+$", ln.strip()):
            continue
        out.append(re.sub(r"(\d{2}:\d{2}:\d{2}),(\d{3})", r"\1.\2", ln))
    return "\n".join(out)


@asynccontextmanager
async def lifespan(app: FastAPI):
    init_db()
    for _ in range(2):
        threading.Thread(target=thumb_worker, daemon=True).start()
    threading.Thread(target=migrate_paths, daemon=True).start()
    src = "环境变量 ADMIN_PASSWORD" if os.environ.get("ADMIN_PASSWORD") else "默认值 reelix（请尽快在设置页修改）"
    print(f"[Reelix] 媒体目录 {', '.join(str(r) for r in MEDIA_ROOTS)} | 数据目录 {DATA_DIR} | 密码来源：{src}", flush=True)
    if not shutil.which("ffmpeg"):
        print("[Reelix] 警告：未找到 ffmpeg，缩略图与转码不可用", flush=True)
    yield


app = FastAPI(title="Reelix", lifespan=lifespan, docs_url=None, redoc_url=None)
app.add_middleware(GZipMiddleware, minimum_size=1024)


@app.post("/api/login")
async def api_login(request: Request, response: Response):
    ip = request.client.host if request.client else "?"
    now = time.time()
    rec = _login_fails.setdefault(ip, [0, now])
    if now - rec[1] > 60:
        rec[0], rec[1] = 0, now
    if rec[0] >= 5:
        raise HTTPException(429, "登录失败次数过多，请 60 秒后再试")
    body = await request.json()
    data = body or {}
    user = str(data.get("username", "")).strip()
    pwd = str(data.get("password", ""))
    if not check_login(user, pwd):
        rec[0] += 1
        rec[1] = now
        raise HTTPException(401, "账号或密码错误")
    rec[0] = 0
    token = make_token({"exp": time.time() + TOKEN_TTL, "ep": session_epoch()})
    response = JSONResponse({"ok": True})
    response.set_cookie(COOKIE, token, httponly=True, samesite="lax", path="/")
    return response


@app.post("/api/leave")
def api_leave():
    r = JSONResponse({"ok": True})
    r.delete_cookie(COOKIE, path="/")
    return r


@app.get("/api/session")
def api_session(request: Request):
    data = read_token(request.cookies.get(COOKIE, ""))
    ok = data is not None and data.get("ep") == session_epoch()
    s = get_settings()
    return {"logged_in": ok,
            "username": admin_user(),
            "default_password": s.get("password_is_default") == "1",
            "version": VERSION}


@app.post("/api/logout")
def api_logout():
    bump_epoch()
    r = JSONResponse({"ok": True})
    r.delete_cookie(COOKIE)
    return r


@app.post("/api/account")
async def api_account(request: Request):
    require(request)
    body = await request.json()
    data = body or {}
    old = str(data.get("old", ""))
    name = str(data.get("username", "")).strip()
    new = str(data.get("new", ""))
    if not check_password(old):
        raise HTTPException(400, "当前密码错误")
    if name and not re.fullmatch(r"[A-Za-z0-9_.@-]{2,32}", name):
        raise HTTPException(400, "账号需 2-32 位，仅限字母、数字和 _ . @ -")
    if new and len(new) < 6:
        raise HTTPException(400, "新密码至少 6 位")
    if not name and not new:
        raise HTTPException(400, "没有需要修改的内容")
    if name:
        set_admin_user(name)
    if new:
        set_setting("admin_hash", hash_password(new))
        set_setting("password_is_default", "0")
    bump_epoch()
    r = JSONResponse({"ok": True, "relogin": True, "username": admin_user()})
    r.delete_cookie(COOKIE)
    return r


@app.post("/api/password")
async def api_password(request: Request):
    require(request)
    body = await request.json()
    old = (body or {}).get("old", "")
    new = (body or {}).get("new", "")
    if not check_password(old):
        raise HTTPException(400, "原密码错误")
    if len(new) < 6:
        raise HTTPException(400, "新密码至少 6 位")
    set_setting("admin_hash", hash_password(new))
    set_setting("password_is_default", "0")
    bump_epoch()
    r = JSONResponse({"ok": True, "relogin": True})
    r.delete_cookie(COOKIE)
    return r


@app.get("/api/settings")
def api_get_settings(request: Request):
    require(request)
    s = get_settings()
    s.pop("admin_hash", None)
    s.pop("secret", None)
    return s


@app.post("/api/settings")
async def api_set_settings(request: Request):
    require(request)
    body = await request.json()
    allow = set(DEFAULT_SETTINGS)
    for k, v in (body or {}).items():
        if k in allow:
            set_setting(k, str(v))
    s = get_settings()
    s.pop("admin_hash", None)
    s.pop("secret", None)
    return s


@app.get("/api/folders")
def api_folders(request: Request):
    require(request)
    counts: dict[str, int] = {}
    for it in scan_media():
        counts[it["folder"]] = counts.get(it["folder"], 0) + 1
    return {"folders": sorted(({"name": k, "count": v} for k, v in counts.items()),
                              key=lambda x: x["name"])}


@app.get("/api/videos")
def api_videos(request: Request, folder: str = "", q_: str = Query("", alias="q"),
               sort: str = "random", seed: str = "", offset: int = 0,
               limit: int = 30, start: str = ""):
    require(request)
    items = scan_media()
    if folder:
        items = [i for i in items if i["folder"] == folder]
    if q_:
        kw = q_.lower()
        items = [i for i in items if kw in i["name"].lower() or kw in i["folder"].lower()]

    total = len(items)
    if sort == "random":
        sd = seed or str(random.randint(1, 10 ** 9))
        random.Random(sd).shuffle(items)
    elif sort == "new":
        items.sort(key=lambda i: i["mtime"], reverse=True)
    elif sort == "hot":
        hist = {r["path"]: r["plays"] for r in q("SELECT path,plays FROM history")}
        items.sort(key=lambda i: hist.get(i["path"], 0), reverse=True)
    else:
        items.sort(key=lambda i: i["name"].lower())

    limit = min(max(int(limit), 1), 300)

    if start:
        for idx, it in enumerate(items):
            if it["path"] == start:
                items.insert(0, items.pop(idx))
                break
        page = items[:limit]
    else:
        page = items[offset:offset + limit]

    return {"items": decorate(page), "total": total,
            "seed": seed if sort == "random" else "", "offset": offset + len(page)}


@app.get("/api/deck")
def api_deck(request: Request, folder: str = "", q_: str = Query("", alias="q"),
             seed: str = ""):
    require(request)
    items = list(scan_media())
    if folder:
        items = [i for i in items if i["folder"] == folder]
    if q_:
        kw = q_.lower()
        items = [i for i in items if kw in i["name"].lower() or kw in i["folder"].lower()]
    sd = seed or str(random.randint(1, 10 ** 9))
    random.Random(sd).shuffle(items)
    return {"items": decorate(items), "total": len(items), "seed": sd}


@app.get("/api/favorite/list")
def api_fav_list(request: Request, q_: str = Query("", alias="q"), sort: str = "new"):
    require(request)
    favs = {r["path"]: r["created_at"] for r in q("SELECT path,created_at FROM favorites")}
    items = [i for i in scan_media() if i["path"] in favs]
    if q_:
        kw = q_.lower()
        items = [i for i in items if kw in i["name"].lower()]
    if sort == "name":
        items.sort(key=lambda i: i["name"].lower())
    elif sort == "random":
        random.shuffle(items)
    else:
        items.sort(key=lambda i: favs.get(i["path"], 0), reverse=True)
    return {"items": decorate(items)}


@app.post("/api/favorite")
async def api_fav(request: Request):
    require(request)
    body = await request.json()
    rel = (body or {}).get("path", "")
    safe_path(rel)
    if body.get("on"):
        q("INSERT OR IGNORE INTO favorites(path,created_at) VALUES(?,?)", (rel, time.time()))
    else:
        q("DELETE FROM favorites WHERE path=?", (rel,))
    return {"ok": True, "fav": bool(body.get("on"))}


@app.get("/api/history")
def api_history(request: Request, limit: int = 100):
    require(request)
    hist = {r["path"]: r for r in q(
        "SELECT path,position,duration,plays,last_played FROM history "
        "WHERE last_played IS NOT NULL ORDER BY last_played DESC LIMIT ?", (limit,))}
    items = [i for i in scan_media() if i["path"] in hist]
    order = {p: h["last_played"] for p, h in hist.items()}
    items.sort(key=lambda i: order.get(i["path"], 0), reverse=True)
    return {"items": decorate(items)}


@app.post("/api/progress")
async def api_progress(request: Request):
    require(request)
    body = await request.json() or {}
    rel = body.get("path", "")
    safe_path(rel)
    pos = float(body.get("position") or 0)
    dur = float(body.get("duration") or 0)
    play = 1 if body.get("play") else 0
    now = time.time()
    q("INSERT INTO history(path,position,duration,plays,last_played) VALUES(?,?,?,?,?) "
      "ON CONFLICT(path) DO UPDATE SET position=excluded.position, duration=excluded.duration, "
      "plays=plays+excluded.plays, last_played=excluded.last_played",
      (rel, pos, dur, play, now))
    return {"ok": True}


@app.get("/api/stream")
def api_stream(request: Request, path: str):
    require(request)
    return range_response(safe_path(path), request)


@app.get("/api/thumb")
def api_thumb(request: Request, path: str):
    require(request)
    p = safe_path(path)
    tp = thumb_file(path)
    if not tp.exists():
        if not p.exists():
            raise HTTPException(404, "文件不存在")
        enqueue_thumb(path)
        deadline = time.time() + 0.35
        while time.time() < deadline and not tp.exists():
            time.sleep(0.05)
        if not tp.exists():
            return Response(status_code=202, headers={"Retry-After": "1"})
    return FileResponse(tp, media_type="image/jpeg",
                        headers={"Cache-Control": "public, max-age=604800"})


@app.get("/api/subtitle")
def api_subtitle(request: Request, path: str):
    require(request)
    src = safe_path(path)
    base = src.with_suffix("")
    for ext in SUB_EXTS:
        cand = Path(str(base) + ext)
        if cand.exists():
            text = cand.read_text(errors="ignore")
            if ext in (".srt",):
                text = srt_to_vtt(text)
            elif ext in (".ass", ".ssa"):
                try:
                    r = subprocess.run(["ffmpeg", "-loglevel", "error", "-i", str(cand),
                                        "-f", "webvtt", "-"], capture_output=True, text=True,
                                       timeout=20)
                    text = r.stdout or ""
                except Exception:
                    text = ""
            return Response(text, media_type="text/vtt; charset=utf-8")
    raise HTTPException(404, "无字幕")


@app.get("/api/thumbs/status")
def api_thumb_status(request: Request):
    require(request)
    total = len(scan_media())
    done = 0
    for it in scan_media():
        if thumb_file(it["path"]).exists():
            done += 1
    with _thumb_lock:
        pending = len(_thumb_pending)
    return {"total": total, "done": done, "pending": pending,
            "percent": round(done / total * 100, 1) if total else 100}


@app.post("/api/thumbs/rebuild")
def api_thumb_rebuild(request: Request):
    require(request)
    n = 0
    for it in scan_media():
        tp = thumb_file(it["path"])
        if tp.exists():
            try:
                tp.unlink()
            except OSError:
                pass
        enqueue_thumb(it["path"])
        n += 1
    return {"ok": True, "queued": n}


@app.post("/api/rescan")
def api_rescan(request: Request):
    require(request)
    items = scan_media(force=True)
    return {"ok": True, "total": len(items)}


@app.get("/api/prepare")
def api_prepare(request: Request, path: str):
    require(request)
    src = safe_path(path)
    if not src.exists():
        raise HTTPException(404, "文件不存在")
    return start_transcode(path)


@app.get("/api/transcoded")
def api_transcoded(request: Request, path: str):
    require(request)
    out = transcode_file(path)
    if not out.exists():
        raise HTTPException(404, "尚未转码")
    return range_response(out, request, media_type="video/mp4")


@app.get("/api/export/favorites")
def api_export(request: Request):
    require(request)
    favs = {r["path"] for r in q("SELECT path FROM favorites")}
    lines = [i["path"] for i in scan_media() if i["path"] in favs]
    body = "\n".join(lines) + ("\n" if lines else "")
    return Response(body, media_type="text/plain; charset=utf-8",
                    headers={"Content-Disposition": 'attachment; filename="reelix-favorites.txt"'})


@app.get("/api/share")
def api_share(request: Request, path: str):
    require(request)
    safe_path(path)
    token = make_token({"p": path, "exp": time.time() + 7 * 86400})
    host = request.headers.get("host", "")
    scheme = request.headers.get("x-forwarded-proto") or request.url.scheme or "http"
    return {"url": f"{scheme}://{host}/s/{token}", "token": token}


@app.get("/api/shared/stream")
def api_shared_stream(request: Request, token: str):
    data = read_token(token)
    if not data or "p" not in data:
        raise HTTPException(401, "链接已失效")
    return range_response(safe_path(data["p"]), request)


@app.get("/api/shared/thumb")
def api_shared_thumb(token: str):
    data = read_token(token)
    if not data or "p" not in data:
        raise HTTPException(401, "链接已失效")
    tp = thumb_file(data["p"])
    if not tp.exists():
        enqueue_thumb(data["p"])
        time.sleep(1.2)
    if not tp.exists():
        raise HTTPException(404)
    return FileResponse(tp, media_type="image/jpeg")


@app.get("/s/{token}", response_class=HTMLResponse)
def share_page(token: str, request: Request):
    data = read_token(token)
    if not data or "p" not in data:
        return HTMLResponse("<h3 style='font:16px system-ui;color:#888;text-align:center;"
                            "margin-top:30vh'>分享链接已失效</h3>", status_code=410)
    name = Path(data["p"]).stem
    html = f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>{name} · Reelix</title>
<style>
*{{margin:0;padding:0;box-sizing:border-box}}
body{{background:#000;height:100dvh;display:flex;align-items:center;justify-content:center}}
video{{max-width:100%;max-height:100dvh;width:100%;outline:none}}
.bar{{position:fixed;left:0;right:0;bottom:0;padding:14px 18px calc(14px + env(safe-area-inset-bottom));
color:#fff;font:14px/1.4 -apple-system,system-ui,sans-serif;background:linear-gradient(transparent,rgba(0,0,0,.75))}}
.bar b{{font-weight:600}} .bar span{{color:#9aa0a6;font-size:12px}}
</style></head><body>
<video src="/api/shared/stream?token={token}" poster="/api/shared/thumb?token={token}"
 controls autoplay playsinline preload="metadata"></video>
<div class="bar"><b>{name}</b><br><span>Reelix · 单条分享</span></div>
</body></html>"""
    return HTMLResponse(html)


app.mount("/", StaticFiles(directory=STATIC_DIR, html=True), name="static")
