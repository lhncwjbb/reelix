(function () {
  'use strict';

  var $ = function (s, r) { return (r || document).querySelector(s); };
  var $$ = function (s, r) { return Array.prototype.slice.call((r || document).querySelectorAll(s)); };
  var stage = $('#stage'), deck = $('#deck'), dim = $('#dim');
  var metaTitle = $('#metaTitle'), metaDate = $('#metaDate'), tcTag = $('#tcTag');
  var bar = $('#bar'), barFill = $('#barFill'), pulse = $('#pulse'), gtip = $('#gtip');
  var gridWrap = $('#gridWrap'), gridView = $('#gridView'), gridTitle = $('#gridTitle'), gridCount = $('#gridCount');
  var mine = $('#mine'), tabbar = $('#tabbar'), empty = $('#empty'), emptyText = $('#emptyText');
  var searchScreen = $('#search'), searchInput = $('#searchInput'), searchGrid = $('#searchGrid'), searchEmpty = $('#searchEmpty');
  var loginScreen = $('#login'), loginForm = $('#loginForm'), loginErr = $('#loginErr'), loginHint = $('#loginHint');
  var toastEl = $('#toast');

  var SPEEDS = [0.5, 1, 1.25, 1.5, 2];
  var DECK_PREFIX = 'reelix.deck.v3.';
  var HINT_KEY = 'reelix.hint.v3';

  var S = {
    tab: 'home',
    views: { home: 'feed', fav: 'feed' },
    logged: false,
    folder: '',
    theme: 'dark',
    speed: 1,
    muted: true,
    startMute: true,
    volume: 1,
    fit: 'cover',
    loop: false,
    transcodeAuto: false,
    item: null,
    video: null,
    slideEl: null,
    userPaused: false,
    switching: false,
    busy: false,
    transcode: null,
    listKey: 'home',
    drag: null,
    lastTap: 0,
    tapTimer: 0,
    longPress: 0,
    wheelAt: 0,
    bookmark: null
  };

  var D = { items: [], cursor: 0, key: 'home' };

  function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }
  function pad(n) { return n < 10 ? '0' + n : '' + n; }

  function fmtDate(ts) {
    var d = new Date((ts || 0) * 1000);
    if (!ts) return '';
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  }

  function fmtTime(t) {
    if (!isFinite(t) || t < 0) t = 0;
    var m = Math.floor(t / 60), s = Math.floor(t % 60);
    return m + ':' + pad(s);
  }

  var toastTimer = 0;
  function toast(msg, ms) {
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { toastEl.classList.remove('show'); }, ms || 2000);
  }

  async function api(path, opt) {
    opt = opt || {};
    var init = { method: opt.method || 'GET', credentials: 'same-origin', headers: {} };
    if (opt.body !== undefined) {
      init.headers['Content-Type'] = 'application/json';
      init.body = JSON.stringify(opt.body);
    }
    var res = await fetch(path, init);
    if (res.status === 401) {
      showLogin(null);
      throw new Error('登录已失效');
    }
    if (!res.ok) {
      var msg = '请求失败';
      try { var j = await res.json(); if (j && j.detail) msg = j.detail; } catch (e) {}
      throw new Error(msg);
    }
    if (res.status === 204) return {};
    var ct = res.headers.get('content-type') || '';
    if (ct.indexOf('application/json') >= 0) return res.json();
    return res.text();
  }

  function jget(p) { return api(p); }
  function jpost(p, body) { return api(p, { method: 'POST', body: body || {} }); }

  function applyTheme(t) {
    S.theme = t === 'light' ? 'light' : 'dark';
    document.documentElement.setAttribute('data-theme', S.theme);
    var m = document.querySelector('meta[name="theme-color"]');
    if (m) m.setAttribute('content', S.theme === 'light' ? '#f2f3f5' : '#000000');
    $$('#segTheme button').forEach(function (b) { b.classList.toggle('active', b.dataset.v === S.theme); });
  }

  function applyVolume() {
    if (S.video) {
      var want = clamp(S.volume, 0, 1);
      S.video.muted = S.muted;
      try {
        S.video.volume = want;
        S.volumeLocked = Math.abs(S.video.volume - want) > 0.05;
      } catch (e) { S.volumeLocked = true; }
    }
    updateMuteIcon();
  }

  function updateMuteIcon() {
    var btn = $('#btnMute'), label = $('#muteLabel');
    if (!btn) return;
    var silent = S.muted || S.volume <= 0.001;
    var lvl = S.volume > 0.72 ? 3 : S.volume > 0.38 ? 2 : 1;
    var w1 = btn.querySelector('.vol-1'), w2 = btn.querySelector('.vol-2'), w3 = btn.querySelector('.vol-3');
    if (w1) w1.style.display = (!silent && lvl >= 1) ? '' : 'none';
    if (w2) w2.style.display = (!silent && lvl >= 2) ? '' : 'none';
    if (w3) w3.style.display = (!silent && lvl >= 3) ? '' : 'none';
    btn.classList.toggle('off', silent);
    if (label) label.textContent = silent ? '静音' : (S.volume < 0.995 ? Math.round(S.volume * 100) + '%' : '音量');
  }

  function fitLabel() {
    var l = $('#fitLabel');
    if (l) l.textContent = S.fit === 'cover' ? '铺满' : '适应';
  }

  function speedLabel() {
    var l = $('#speedLabel');
    if (l) l.textContent = (S.speed % 1 ? S.speed.toFixed(2).replace(/0+$/, '').replace(/\.$/, '') : S.speed) + 'x';
  }

  function setSpeed(v, save) {
    S.speed = v;
    if (S.video) S.video.playbackRate = v;
    speedLabel();
    $$('#segSpeed button').forEach(function (b) { b.classList.toggle('active', Number(b.dataset.v) === v); });
    if (save !== false) saveSetting({ speed: String(v) });
  }

  function setFit(v, save) {
    S.fit = v === 'contain' ? 'contain' : 'cover';
    if (S.video) S.video.classList.toggle('cover', S.fit === 'cover');
    fitLabel();
    $$('#segFit button').forEach(function (b) { b.classList.toggle('active', b.dataset.v === S.fit); });
    if (save !== false) saveSetting({ fit: S.fit });
  }

  var saveTimer = 0, saveQueue = {};
  function saveSetting(obj) {
    Object.assign(saveQueue, obj);
    clearTimeout(saveTimer);
    saveTimer = setTimeout(function () {
      var body = saveQueue;
      saveQueue = {};
      jpost('/api/settings', body).catch(function () {});
    }, 220);
  }

  async function loadSettings() {
    var s = await jget('/api/settings');
    S.folder = s.folder || '';
    S.startMute = String(s.start_mute === undefined ? '1' : s.start_mute) === '1';
    S.muted = String(s.mute) === '1';
    S.volume = s.volume === undefined ? 1 : clamp(parseFloat(s.volume) || 0, 0, 1);
    S.speed = parseFloat(s.speed) || 1;
    S.fit = s.fit === 'contain' ? 'contain' : 'cover';
    S.loop = String(s.loop_single) === '1';
    S.transcodeAuto = String(s.transcode_auto) === '1';
    applyTheme(s.theme);
    setSpeed(S.speed, false);
    setFit(S.fit, false);
    updateMuteIcon();
    $('#cbMute').checked = S.startMute;
    $('#cbLoop').checked = S.loop;
    $('#cbTranscode').checked = S.transcodeAuto;
  }

  function shuffle(a) {
    for (var i = a.length - 1; i > 0; i--) {
      var j = Math.floor(Math.random() * (i + 1));
      var t = a[i]; a[i] = a[j]; a[j] = t;
    }
    return a;
  }

  function deckKey() { return DECK_PREFIX + (S.folder || 'all'); }

  function loadDeckStore() {
    try { return JSON.parse(localStorage.getItem(deckKey()) || 'null'); } catch (e) { return null; }
  }

  function saveDeckStore() {
    if (D.key !== 'home') return;
    try {
      localStorage.setItem(deckKey(), JSON.stringify({
        order: D.items.map(function (i) { return i.path; }),
        cursor: D.cursor
      }));
    } catch (e) {}
  }

  function buildHomeDeck(items) {
    items = items || [];
    var map = {}, i;
    for (i = 0; i < items.length; i++) map[items[i].path] = items[i];
    var store = loadDeckStore();
    var order = [], seen = {};
    if (store && Array.isArray(store.order)) {
      for (i = 0; i < store.order.length; i++) {
        var p = store.order[i];
        if (map[p] && !seen[p]) { order.push(p); seen[p] = 1; }
      }
    }
    var fresh = [];
    for (i = 0; i < items.length; i++) if (!seen[items[i].path]) fresh.push(items[i].path);
    shuffle(fresh);
    order = order.concat(fresh);
    if (!order.length) return [];
    D.items = order.map(function (p) { return map[p]; });
    var cur = store && typeof store.cursor === 'number' ? store.cursor : 0;
    D.cursor = clamp(cur, 0, D.items.length - 1);
    D.key = 'home';
    return D.items;
  }

  function newRound(notify) {
    var paths = D.items.map(function (i) { return i.path; });
    var map = {};
    D.items.forEach(function (i) { map[i.path] = i; });
    shuffle(paths);
    D.items = paths.map(function (p) { return map[p]; });
    D.cursor = 0;
    saveDeckStore();
    if (notify) toast('已开始新一轮随机播放');
  }

  async function loadHome(keepCursor) {
    var q = '/api/deck' + (S.folder ? '?folder=' + encodeURIComponent(S.folder) : '');
    var r = await jget(q);
    var items = r.items || [];
    buildHomeDeck(items);
    if (!items.length) {
      showEmpty(true);
      return;
    }
    showEmpty(false);
    var idx = keepCursor ? D.cursor : 0;
    show(idx, 0);
    if (S.views.home === 'grid') renderGrid('home');
  }

  function showEmpty(on) {
    empty.classList.toggle('hidden', !on);
    if (on) { gridWrap.classList.add('hidden'); }
  }

  async function loadFavDeck() {
    var r = await jget('/api/favorite/list');
    D.items = r.items || [];
    D.cursor = 0;
    D.key = 'fav';
  }

  async function loadList(key) {
    if (key === 'home') {
      await loadHome(true);
      return;
    }
    if (key === 'fav') {
      await loadFavDeck();
      if (!D.items.length) {
        D.items = [];
        gridView.innerHTML = '';
        showEmpty(true);
        emptyText.textContent = '还没有收藏的视频';
        return;
      }
      showEmpty(false);
      show(0, 0);
    }
  }

  function buildSlide(it, dir) {
    var el = document.createElement('div');
    el.className = 'slide';
    if (dir > 0) el.classList.add('enter-up');
    else if (dir < 0) el.classList.add('enter-down');

    var v = document.createElement('video');
    v.setAttribute('playsinline', '');
    v.setAttribute('webkit-playsinline', '');
    v.playsInline = true;
    v.preload = 'auto';
    v.loop = false;
    v.volume = S.volume;
    v.muted = S.muted;
    v.playbackRate = S.speed;
    if (S.fit === 'cover') v.className = 'cover';

    var poster = document.createElement('div');
    poster.className = 'poster';
    poster.style.backgroundImage = 'url("' + thumbUrl(it.path) + '")';

    el.appendChild(v);
    el.appendChild(poster);
    deck.appendChild(el);

    var old = S.slideEl;
    S.slideEl = el;
    S.video = v;

    if (old && old !== el) {
      try { var ov = old.querySelector('video'); if (ov) { ov.pause(); } } catch (e) {}
      old.classList.remove('enter-up', 'enter-down');
      old.classList.add(dir > 0 ? 'fly-up' : 'fly-down');
      setTimeout(function () {
        try {
          var ov2 = old.querySelector('video');
          if (ov2) { ov2.removeAttribute('src'); ov2.load(); }
        } catch (e) {}
        if (old.parentNode) old.parentNode.removeChild(old);
      }, 340);
    }

    requestAnimationFrame(function () {
      requestAnimationFrame(function () {
        el.classList.remove('enter-up', 'enter-down');
        if (dir) el.style.transform = 'translateY(0)';
      });
    });

    bindVideo(v, it, poster);
    v.src = '/api/stream?path=' + encodeURIComponent(it.path);
    tryPlay(v);
    return v;
  }

  function thumbUrl(path) { return '/api/thumb?path=' + encodeURIComponent(path); }

  function tryPlay(v) {
    if (!v) return;
    var p = v.play();
    if (p && p.catch) {
      p.catch(function (err) {
        if (err && err.name === 'NotAllowedError') {
          S.muted = true;
          v.muted = true;
          updateMuteIcon();
          v.play().catch(function () {});
        }
      });
    }
  }

  var resumeTimer = 0;
  function scheduleResume(v) {
    clearTimeout(resumeTimer);
    resumeTimer = setTimeout(function () {
      if (!v || v !== S.video || S.userPaused || document.hidden || S.switching) return;
      if (v.paused && !v.ended && v.readyState >= 2) tryPlay(v);
    }, 620);
  }

  function bindVideo(v, it, poster) {
    var metaSet = false;
    v.addEventListener('loadedmetadata', function () {
      if (metaSet) return;
      metaSet = true;
      var pos = Number(it.pos || 0);
      if (pos > 4 && v.duration && pos < v.duration * 0.96) {
        try { v.currentTime = pos; } catch (e) {}
      }
      syncRotate();
      updateBar();
    });

    v.addEventListener('playing', function () {
      poster.classList.add('gone');
      S.userPaused = false;
      S.switching = false;
      updateBar();
    });

    v.addEventListener('timeupdate', function () {
      if (v === S.video) {
        updateBar();
        if (Date.now() - (S.bookmark || 0) > 5000) saveProgress(false);
      }
    });

    v.addEventListener('pause', function () {
      if (v !== S.video || S.switching || S.userPaused || v.ended) return;
      scheduleResume(v);
    });

    v.addEventListener('ended', function () {
      if (v !== S.video) return;
      if (S.loop) {
        v.currentTime = 0;
        tryPlay(v);
        return;
      }
      saveProgress(true, true);
      next(1);
    });

    v.addEventListener('error', function () {
      if (v !== S.video) return;
      onVideoError(it);
    });
  }

  function applyBrightness() {
    var v = Number(localStorage.getItem('reelix.bright'));
    S.brightness = clamp(isFinite(v) && v > 0 ? v : 1, 0.12, 1);
    dim.style.opacity = String(1 - S.brightness);
  }

  function videoLandscape() {
    var v = S.video;
    return !!(v && v.videoWidth && v.videoHeight && v.videoWidth > v.videoHeight);
  }

  function syncRotate() {
    var rot = document.getElementById('btnRotate');
    if (!rot) return;
    var gridOn = !gridWrap.classList.contains('hidden');
    var full = !!document.fullscreenElement;
    var show = !gridOn && (full || videoLandscape());
    rot.classList.toggle('hidden', !show);
    var em = rot.querySelector('em');
    if (em) em.textContent = full ? '退出' : '旋转';
  }

  function syncStageMode() {
    var gridOn = !gridWrap.classList.contains('hidden');
    stage.classList.toggle('grid-mode', gridOn);
    if (gridOn) document.getElementById('rail').classList.remove('open');
    syncRotate();
  }

  function onVideoError(it) {
    if (!it || !S.item || S.item.path !== it.path) return;
    if (S.transcode) return;
    if (S.transcodeAuto) { startTranscode(it); return; }
    tcTag.className = 'tc-tag hot';
    tcTag.textContent = '无法直接播放 · 点此转码';
    tcTag.onclick = function () { startTranscode(it); };
  }

  async function startTranscode(it) {
    if (!S.item || S.item.path !== it.path || S.transcode) return;
    S.transcode = it.path;
    tcTag.className = 'tc-tag';
    tcTag.textContent = '转码准备中';
    tcTag.onclick = null;
    try {
      var st = await jget('/api/prepare?path=' + encodeURIComponent(it.path));
      handleTranscode(it, st);
    } catch (e) {
      S.transcode = null;
      tcTag.className = 'tc-tag';
      tcTag.textContent = '当前无法播放';
      setTimeout(function () {
        if (tcTag.textContent === '当前无法播放') tcTag.className = 'tc-tag hidden';
      }, 3600);
    }
  }

  function handleTranscode(it, st) {
    if (!S.item || S.item.path !== it.path) { S.transcode = null; return; }
    st = st || {};
    if (st.state === 'ready') { playTranscoded(it); return; }
    if (st.state === 'error') {
      S.transcode = null;
      tcTag.className = 'tc-tag';
      tcTag.textContent = '转码失败';
      setTimeout(function () {
        if (tcTag.textContent === '转码失败') tcTag.className = 'tc-tag hidden';
      }, 3600);
      return;
    }
    var pct = Math.round((st.progress || 0) * 100);
    tcTag.className = 'tc-tag';
    tcTag.textContent = '转码 ' + pct + '%';
    setTimeout(function () { pollTranscode(it); }, 1000);
  }

  async function pollTranscode(it) {
    if (!S.transcode || !S.item || S.item.path !== it.path) return;
    try {
      var st = await jget('/api/prepare?path=' + encodeURIComponent(it.path));
      handleTranscode(it, st);
    } catch (e) {
      S.transcode = null;
      tcTag.className = 'tc-tag hidden';
    }
  }

  function playTranscoded(it) {
    if (!S.item || S.item.path !== it.path) { S.transcode = null; return; }
    S.transcode = null;
    var v = S.video;
    if (!v) return;
    tcTag.className = 'tc-tag';
    tcTag.textContent = '转码完成';
    v.src = '/api/transcoded?path=' + encodeURIComponent(it.path);
    tryPlay(v);
    setTimeout(function () {
      if (tcTag.textContent === '转码完成') tcTag.className = 'tc-tag hidden';
    }, 2600);
  }

  function updateBar() {
    var v = S.video;
    if (!v || !v.duration) { barFill.style.width = '0%'; return; }
    barFill.style.width = clamp(v.currentTime / v.duration * 100, 0, 100) + '%';
  }

  var progSaving = false;
  function saveProgress(play, resetPos) {
    var v = S.video, it = S.item;
    if (!v || !it || !isFinite(v.currentTime)) return;
    S.bookmark = Date.now();
    if (progSaving) return;
    progSaving = true;
    jpost('/api/progress', {
      path: it.path,
      position: resetPos ? 0 : v.currentTime,
      duration: v.duration || 0,
      play: play ? 1 : 0
    }).catch(function () {}).then(function () { progSaving = false; });
  }

  function updateHud(it) {
    metaTitle.textContent = it.name || '';
    metaDate.textContent = fmtDate(it.mtime);
    tcTag.className = 'tc-tag hidden';
    tcTag.textContent = '';
    tcTag.onclick = null;
    $('#btnFav').classList.toggle('on', !!it.fav);
  }

  function show(idx, dir) {
    if (!D.items.length) return;
    idx = clamp(idx, 0, D.items.length - 1);
    D.cursor = idx;
    var it = D.items[idx];
    S.item = it;
    S.userPaused = false;
    S.switching = true;
    S.transcode = null;
    updateHud(it);
    buildSlide(it, dir);
    saveDeckStore();
    prefetch(idx + (dir < 0 ? -1 : 1));
    syncStageMode();
  }

  var prefetchTimer = 0;
  function prefetch(i) {
    clearTimeout(prefetchTimer);
    prefetchTimer = setTimeout(function () {
      var it = D.items[i];
      if (!it) return;
      var img = new Image();
      img.src = thumbUrl(it.path);
    }, 500);
  }

  function go(dir) {
    if (!D.items.length) return;
    var idx = D.cursor + dir;
    if (idx < 0) idx = 0;
    if (idx >= D.items.length) {
      if (D.key === 'home') {
        saveProgress(true, false);
        newRound(true);
        show(0, dir);
      } else {
        toast('这一轮已经播完了');
      }
      return;
    }
    saveProgress(true, false);
    show(idx, dir);
  }

  function next(dir) {
    var now = Date.now();
    if (now - (S.navAt || 0) < 300) return;
    S.navAt = now;
    go(dir || 1);
  }
  function prev() {
    var now = Date.now();
    if (now - (S.navAt || 0) < 300) return;
    S.navAt = now;
    saveProgress(true, false);
    show(D.cursor - 1, -1);
  }

  function togglePlay() {
    var v = S.video;
    if (!v) return;
    if (v.paused) {
      S.userPaused = false;
      tryPlay(v);
      flashPlay(true);
    } else {
      S.userPaused = true;
      v.pause();
      flashPlay(false);
    }
  }

  function tapAction() {
    var now = Date.now();
    if (now - S.lastTap < 320) {
      S.lastTap = 0;
      clearTimeout(S.tapTimer);
      toggleFav();
    } else {
      S.lastTap = now;
      clearTimeout(S.tapTimer);
      S.tapTimer = setTimeout(function () { togglePlay(); }, 340);
    }
  }

  var flashTimer = 0;
  function flashPlay(on) {
    pulse.innerHTML = on
      ? '<svg viewBox="0 0 24 24"><path d="M8 5v14l11-7z"/></svg>'
      : '<svg viewBox="0 0 24 24"><path d="M7 5h4v14H7zM13 5h4v14h-4z"/></svg>';
    pulse.classList.add('show');
    clearTimeout(flashTimer);
    flashTimer = setTimeout(function () { pulse.classList.remove('show'); }, 420);
  }

  function saveSettingAndToast(obj, msg) {
    saveSetting(obj);
    if (msg) toast(msg);
  }

  async function toggleFav() {
    var it = S.item;
    if (!it) return;
    var on = !it.fav;
    try {
      await jpost('/api/favorite', { path: it.path, on: on });
      it.fav = on;
      $('#btnFav').classList.toggle('on', on);
      $('#btnFav').classList.add('beat');
      setTimeout(function () { $('#btnFav').classList.remove('beat'); }, 460);
      toast(on ? '已加入收藏' : '已取消收藏');
      if (S.views.home === 'grid' || S.tab === 'fav') renderGrid(S.tab);
    } catch (e) {
      toast(e.message || '操作失败');
    }
  }

  var THUMB_MAX = 8, thumbActive = 0, thumbQueue = [], thumbIO = null;

  function pumpThumb() {
    while (thumbActive < THUMB_MAX && thumbQueue.length) {
      var img = thumbQueue.shift();
      if (!img || !img.isConnected) continue;
      thumbActive++;
      img.src = img.dataset.src + (Number(img.dataset.retry || 0) ? '&r=' + img.dataset.retry : '');
    }
  }
  function enqueueThumb(img) {
    thumbQueue.push(img);
    pumpThumb();
  }
  function releaseThumb() {
    if (thumbActive > 0) thumbActive--;
    pumpThumb();
  }
  function watchThumb(img) {
    if (thumbIO) { thumbIO.observe(img); return; }
    enqueueThumb(img);
  }
  if ('IntersectionObserver' in window) {
    thumbIO = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        thumbIO.unobserve(e.target);
        enqueueThumb(e.target);
      });
    }, { root: null, rootMargin: '400px 0px' });
  }

  function thumbRetry(img) {
    var n = Number(img.dataset.retry || 0);
    if (n >= 5) { img.style.opacity = '0'; return; }
    img.dataset.retry = n + 1;
    setTimeout(function () {
      if (img.isConnected) enqueueThumb(img);
    }, 600 + n * 900);
  }

  function makeCard(it, onTap) {
    var card = document.createElement('div');
    card.className = 'card';
    var img = document.createElement('img');
    img.dataset.src = thumbUrl(it.path);
    img.loading = 'lazy';
    img.alt = it.name || '';
    img.onload = function () { img.classList.add('ok'); releaseThumb(); };
    img.onerror = function () { releaseThumb(); thumbRetry(img); };
    var ph = document.createElement('div');
    ph.className = 'ph';
    var cap = document.createElement('div');
    cap.className = 'cap';
    cap.textContent = it.name || '';
    card.appendChild(ph);
    card.appendChild(img);
    card.appendChild(cap);
    if (it.fav) {
      var tag = document.createElement('span');
      tag.className = 'tag';
      tag.textContent = '♥';
      card.appendChild(tag);
    }
    card.addEventListener('click', function () { onTap(it); });
    return card;
  }

  var gridLimit = {};

  function renderGrid(key) {
    key = key || 'home';
    var list = D.items;
    gridTitle.textContent = key === 'fav' ? '我的收藏' : '推荐';
    gridCount.textContent = list.length ? list.length + ' 条' : '';
    gridView.innerHTML = '';
    if (!list.length) {
      showEmpty(true);
      emptyText.textContent = key === 'fav' ? '还没有收藏的视频' : '这里还没有视频';
      syncStageMode();
      return;
    }
    showEmpty(false);
    var lim = Math.min(gridLimit[key] || 60, list.length);
    var frag = document.createDocumentFragment();
    for (var i = 0; i < lim; i++) {
      (function (it, idx) {
        frag.appendChild(makeCard(it, function () {
          D.cursor = idx;
          setView(key, 'feed');
          show(idx, 0);
        }));
      })(list[i], i);
    }
    gridView.appendChild(frag);
    $$('.card img', gridView).forEach(watchThumb);
    if (list.length > lim) {
      var more = document.createElement('button');
      more.className = 'grid-more';
      more.textContent = '加载更多（剩余 ' + (list.length - lim) + '）';
      more.addEventListener('click', function () {
        gridLimit[key] = lim + 60;
        renderGrid(key);
      });
      gridView.appendChild(more);
    }
  }

  function setView(key, v) {
    S.views[key] = v;
    var cur = S.tab;
    gridWrap.classList.toggle('hidden', !(cur === key && v === 'grid'));
    if (v === 'grid') renderGrid(key);
    syncStageMode();
  }

  function setTab(tab) {
    S.tab = tab;
    tabbar.querySelectorAll('.tab').forEach(function (b) {
      b.classList.toggle('active', b.dataset.tab === tab);
    });
    var isMine = tab === 'mine';
    mine.classList.toggle('hidden', !isMine);
    stage.classList.toggle('hidden', isMine);
    document.body.classList.toggle('on-mine', isMine);
    if (isMine) {
      gridWrap.classList.add('hidden');
      syncStageMode();
      loadMine();
      return;
    }
    if (tab === 'fav' && D.key !== 'fav') {
      loadList('fav').then(function () {
        gridWrap.classList.toggle('hidden', S.views.fav !== 'grid');
        syncStageMode();
        if (S.views.fav === 'grid') renderGrid('fav');
      });
    } else if (tab === 'home' && D.key === 'fav') {
      loadList('home').then(function () {
        gridWrap.classList.toggle('hidden', S.views.home !== 'grid');
        syncStageMode();
        if (S.views.home === 'grid') renderGrid('home');
      });
    } else {
      gridWrap.classList.toggle('hidden', S.views[tab] !== 'grid');
      syncStageMode();
      if (S.views[tab] === 'grid') renderGrid(tab);
    }
  }

  function toggleHomeView() {
    var v = S.views.home === 'feed' ? 'grid' : 'feed';
    S.views.home = v;
    gridWrap.classList.toggle('hidden', v !== 'grid');
    syncStageMode();
    if (v === 'grid') { renderGrid('home'); toast('排列模式'); }
    else toast('推荐模式');
  }

  async function loadMine() {
    try {
      var sess = await jget('/api/session');
      $('#mineUser').textContent = sess.username || 'admin';
      var bv = $('#brandVer');
      if (bv) bv.textContent = 'v' + (sess.version || '1.0.0');
    } catch (e) { return; }
    try {
      var r = await jget('/api/folders');
      var sel = $('#selFolder');
      sel.innerHTML = '';
      var all = document.createElement('option');
      all.value = '';
      all.textContent = '全部目录';
      sel.appendChild(all);
      (r.folders || []).forEach(function (f) {
        var o = document.createElement('option');
        o.value = f.name;
        o.textContent = f.name + '（' + f.count + '）';
        sel.appendChild(o);
      });
      sel.value = S.folder;
    } catch (e) {}
    refreshThumbStatus();
  }

  var thumbTimer = 0;
  async function refreshThumbStatus() {
    clearTimeout(thumbTimer);
    try {
      var s = await jget('/api/thumbs/status');
      $('#thumbBar').style.width = (s.percent || 0) + '%';
      $('#thumbTip').textContent = s.done + '/' + s.total + (s.pending ? ' · 后台生成 ' + s.pending : '');
      if (s.pending > 0 && s.done < s.total) {
        thumbTimer = setTimeout(refreshThumbStatus, 3000);
      }
    } catch (e) {}
  }

  function openSearch() {
    searchScreen.classList.remove('hidden');
    searchInput.value = '';
    searchGrid.innerHTML = '';
    searchEmpty.classList.add('hidden');
    setTimeout(function () { searchInput.focus(); }, 80);
    runSearch('');
  }

  function closeSearch() {
    searchScreen.classList.add('hidden');
    searchInput.blur();
  }

  var searchTimer = 0;
  function runSearch(kw) {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(async function () {
      try {
        var r = await jget('/api/videos?sort=new&limit=120&q=' + encodeURIComponent(kw));
        var items = r.items || [];
        searchGrid.innerHTML = '';
        searchEmpty.classList.toggle('hidden', items.length > 0);
        var frag = document.createDocumentFragment();
        items.forEach(function (it, i) {
          frag.appendChild(makeCard(it, function () {
            D.items = items;
            D.cursor = i;
            D.key = 'search';
            closeSearch();
            setTab('home');
            S.views.home = 'feed';
            gridWrap.classList.add('hidden');
            syncStageMode();
            show(i, 0);
          }));
        });
        searchGrid.appendChild(frag);
      } catch (e) {
        searchEmpty.classList.remove('hidden');
      }
    }, kw ? 260 : 0);
  }

  function showLogin(session) {
    S.logged = false;
    searchScreen.classList.add('hidden');
    loginScreen.classList.remove('hidden');
    mine.classList.add('hidden');
    gridWrap.classList.add('hidden');
    if (S.video) { try { S.video.pause(); } catch (e) {} }
    loginHint.classList.toggle('hidden', !(session && session.default_password));
    if (session && session.username) $('#loginUser').value = session.username;
    setTimeout(function () { $('#loginPwd').value = ''; $('#loginPwd').focus(); }, 120);
  }

  async function leave() {
    try { await fetch('/api/leave', { method: 'POST', credentials: 'same-origin' }); } catch (e) {}
    sessionStorage.removeItem('reelix.live');
  }

  async function enter() {
    S.logged = true;
    loginScreen.classList.add('hidden');
    applyBrightness();
    await loadSettings();
    S.muted = S.startMute;
    updateMuteIcon();
    await loadHome(false);
    setTab('home');
    if (!localStorage.getItem(HINT_KEY)) {
      $('#hint').classList.remove('hidden');
      localStorage.setItem(HINT_KEY, '1');
    } else {
      $('#hint').classList.add('hidden');
    }
  }

  async function boot() {
    applyTheme(localStorage.getItem('reelix.theme') || 'dark');
    try {
      var s = await jget('/api/session');
      var live = sessionStorage.getItem('reelix.live');
      var nav = performance.getEntriesByType ? performance.getEntriesByType('navigation')[0] : null;
      var isReload = !!(nav && nav.type === 'reload');
      if (!s.logged_in || !live || !isReload) {
        if (s.logged_in) await leave();
        showLogin(s);
        return;
      }
      await enter();
    } catch (e) {
      showLogin(null);
    }
  }

  loginForm.addEventListener('submit', async function (e) {
    e.preventDefault();
    loginErr.textContent = '';
    var btn = loginForm.querySelector('button');
    btn.disabled = true;
    try {
      await jpost('/api/login', {
        username: $('#loginUser').value.trim(),
        password: $('#loginPwd').value
      });
      sessionStorage.setItem('reelix.live', '1');
      await enter();
    } catch (err) {
      loginErr.textContent = err.message || '登录失败';
    } finally {
      btn.disabled = false;
    }
  });

  $('#searchInput').addEventListener('input', function () { runSearch(this.value.trim()); });
  $('#searchInput').addEventListener('keydown', function (e) {
    if (e.key === 'Enter') { e.preventDefault(); this.blur(); runSearch(this.value.trim()); }
  });
  $('#searchClose').addEventListener('click', closeSearch);
  $('#btnSearch').addEventListener('click', openSearch);

  $('#btnFav').addEventListener('click', toggleFav);

  async function refreshList() {
    var key = S.tab === 'mine' ? 'home' : S.tab;
    gridLimit[key] = 0;
    if (key === 'fav') {
      await loadFavDeck();
      D.cursor = 0;
      if (!D.items.length) {
        showEmpty(true);
        emptyText.textContent = '还没有收藏的视频';
        syncStageMode();
        toast('收藏已刷新');
        return;
      }
      showEmpty(false);
      if (S.views.fav === 'grid') {
        gridWrap.classList.remove('hidden');
        renderGrid('fav');
      } else {
        gridWrap.classList.add('hidden');
        show(0, 0);
      }
      syncStageMode();
      toast('收藏已刷新');
      return;
    }
    if (D.key !== 'home') {
      D.key = 'home';
      await loadHome(false);
      D.cursor = 0;
      if (S.views.home === 'grid') { gridWrap.classList.remove('hidden'); renderGrid('home'); }
      else { gridWrap.classList.add('hidden'); show(0, 0); }
      syncStageMode();
      toast('已回到随机推荐');
      return;
    }
    await loadHome(true);
    newRound(true);
    if (S.views.home === 'grid') { gridWrap.classList.remove('hidden'); renderGrid('home'); }
    else { gridWrap.classList.add('hidden'); show(0, 0); }
    syncStageMode();
    toast('推荐已刷新');
  }

  $('#btnRefresh').addEventListener('click', refreshList);
  $('#gridRefresh').addEventListener('click', refreshList);

  $('#btnMute').addEventListener('click', function () {
    if (S.muted && S.volume <= 0.001) S.volume = 0.8;
    S.muted = !S.muted;
    applyVolume();
    toast(S.muted ? '已静音（不影响启动设置）' : '已开启声音');
  });

  $('#btnMore').addEventListener('click', function () {
    document.getElementById('rail').classList.toggle('open');
  });

  stage.addEventListener('pointerdown', function (e) {
    var rail = document.getElementById('rail');
    if (rail.classList.contains('open') && !e.target.closest('#rail')) rail.classList.remove('open');
  }, true);

  $('#btnShare').addEventListener('click', async function () {
    var it = S.item;
    if (!it) return;
    try {
      var r = await jget('/api/share?path=' + encodeURIComponent(it.path));
      var ok = false;
      if (navigator.clipboard && window.isSecureContext) {
        try { await navigator.clipboard.writeText(r.url); ok = true; } catch (e) {}
      }
      if (!ok) {
        var ta = document.createElement('textarea');
        ta.value = r.url;
        ta.style.position = 'fixed';
        ta.style.opacity = '0';
        document.body.appendChild(ta);
        ta.select();
        try { ok = document.execCommand('copy'); } catch (e) {}
        document.body.removeChild(ta);
      }
      toast(ok ? '分享链接已复制' : r.url, ok ? 1800 : 4200);
    } catch (e) {
      toast('分享失败');
    }
  });

  $('#btnSpeed').addEventListener('click', function () {
    var i = SPEEDS.indexOf(S.speed);
    setSpeed(SPEEDS[(i + 1) % SPEEDS.length]);
    toast('倍速 ' + $('#speedLabel').textContent);
  });

  $('#btnFit').addEventListener('click', function () {
    setFit(S.fit === 'cover' ? 'contain' : 'cover');
    toast(S.fit === 'cover' ? '铺满画面' : '适应全片');
  });

  $('#btnRotate').addEventListener('click', async function () {
    var v = S.video;
    if (!v) return;
    if (document.fullscreenElement) {
      try { await document.exitFullscreen(); } catch (e) {}
      setTimeout(syncRotate, 80);
      return;
    }
    if (stage.requestFullscreen) {
      try {
        await stage.requestFullscreen();
        if (screen.orientation && screen.orientation.lock) {
          try { await screen.orientation.lock('landscape'); } catch (e) {}
        }
      } catch (e) {}
    } else if (v.webkitEnterFullscreen) {
      v.webkitEnterFullscreen();
    }
    setTimeout(syncRotate, 220);
  });

  document.addEventListener('fullscreenchange', function () {
    syncRotate();
  });

  bar.addEventListener('pointerdown', function (e) {
    if (!S.video || !S.video.duration) return;
    bar.classList.add('active');
    bar.setPointerCapture(e.pointerId);
    seekBar(e);
    e.preventDefault();
  });
  bar.addEventListener('pointermove', function (e) {
    if (bar.hasPointerCapture && bar.hasPointerCapture(e.pointerId)) seekBar(e);
  });
  bar.addEventListener('pointerup', function (e) {
    bar.classList.remove('active');
    try { bar.releasePointerCapture(e.pointerId); } catch (err) {}
  });

  function seekBar(e) {
    var r = bar.getBoundingClientRect();
    var p = clamp((e.clientX - r.left) / r.width, 0, 1);
    if (S.video && S.video.duration) {
      S.video.currentTime = p * S.video.duration;
      updateBar();
    }
  }

  function regionOf(x, y) {
    var w = stage.clientWidth, h = stage.clientHeight;
    if (y < h / 3) {
      if (x < w / 3) return 'bright';
      if (x > w * 2 / 3) return 'volume';
    }
    return 'swipe';
  }

  var gesture = null;

  stage.addEventListener('pointerdown', function (e) {
    if (!S.logged || S.tab === 'mine' || !stage.classList.contains('on')) return;
    if (e.target.closest('#rail,#bar,#gridWrap,#btnRotate,#meta,.rotate-btn')) return;
    if (!S.video) return;
    if (!gridWrap.classList.contains('hidden')) return;
    var r = stage.getBoundingClientRect();
    var x = e.clientX - r.left, y = e.clientY - r.top;
    gesture = {
      id: e.pointerId,
      x0: x, y0: y,
      x: x, y: y,
      t0: Date.now(),
      region: regionOf(x, y),
      moved: false,
      axis: '',
      startVol: S.volume,
      startBright: S.brightness || 1,
      startTime: S.video.currentTime || 0,
      duration: S.video.duration || 0
    };
    if (gesture.region === 'bright' || gesture.region === 'volume') {
      S.brightness = S.brightness || 1;
    }
    try { stage.setPointerCapture(e.pointerId); } catch (err) {}
    clearTimeout(S.longPress);
    if (gesture.region === 'swipe') {
      S.longPress = setTimeout(function () {
        if (gesture && !gesture.moved && S.video) {
          S.video.playbackRate = 2;
          gesture.boost = true;
          toast('2x 快进中', 900);
        }
      }, 480);
    }
    e.preventDefault();
  });

  stage.addEventListener('pointermove', function (e) {
    if (!gesture || e.pointerId !== gesture.id) return;
    var r = stage.getBoundingClientRect();
    var x = e.clientX - r.left, y = e.clientY - r.top;
    var dx = x - gesture.x0, dy = y - gesture.y0;
    gesture.x = x; gesture.y = y;
    if (Math.abs(dx) > 8 || Math.abs(dy) > 8) gesture.moved = true;
    if (!gesture.moved) return;
    clearTimeout(S.longPress);

    if (gesture.region === 'swipe') {
      if (!gesture.axis) gesture.axis = Math.abs(dx) > Math.abs(dy) ? 'x' : 'y';
      if (gesture.axis === 'x') {
        if (!gesture.duration) return;
        var p0 = clamp(gesture.startTime / gesture.duration, 0, 1);
        var p = clamp(p0 + dx / stage.clientWidth, 0, 1);
        gesture.pendingSeek = p * gesture.duration;
        showGtip(fmtTime(gesture.pendingSeek) + ' / ' + fmtTime(gesture.duration));
      } else if (S.slideEl) {
        S.slideEl.style.transform = 'translateY(' + (dy * 0.36) + 'px)';
      }
      return;
    }
    if (gesture.region === 'bright') {
      S.brightness = clamp(gesture.startBright - dy / (stage.clientHeight * 0.7), 0.12, 1);
      dim.style.opacity = String(1 - S.brightness);
      showGtip('亮度 ' + Math.round(S.brightness * 100) + '%');
      return;
    }
    if (gesture.region === 'volume') {
      S.volume = clamp(gesture.startVol - dy / (stage.clientHeight * 0.7), 0, 1);
      S.muted = S.volume <= 0.001;
      applyVolume();
      showGtip(S.volumeLocked ? '请用手机音量键' : (S.muted ? '静音' : '音量 ' + Math.round(S.volume * 100) + '%'));
      return;
    }
    if (gesture.region === 'seek') {
      if (!gesture.duration) return;
      var p0 = clamp(gesture.startTime / gesture.duration, 0, 1);
      var p = clamp(p0 + dx / stage.clientWidth, 0, 1);
      var t = p * gesture.duration;
      gesture.pendingSeek = t;
      showGtip(fmtTime(t) + ' / ' + fmtTime(gesture.duration));
    }
  }, { passive: false });

  stage.addEventListener('pointerup', function (e) {
    if (!gesture || e.pointerId !== gesture.id) return;
    var g = gesture;
    gesture = null;
    S.userAct = Date.now();
    clearTimeout(S.longPress);
    if (g.boost && S.video) S.video.playbackRate = S.speed;
    hideGtip();

    if (g.region === 'swipe') {
      if (S.slideEl) S.slideEl.style.transform = '';
      var dx = g.x - g.x0, dy = g.y - g.y0;
      var h = stage.clientHeight, w = stage.clientWidth;
      if (g.axis === 'x' || (!g.axis && Math.abs(dx) > Math.abs(dy))) {
        if (g.pendingSeek !== undefined && S.video && S.video.duration) {
          S.video.currentTime = clamp(g.pendingSeek, 0, S.video.duration - 0.2);
          updateBar();
          toast(fmtTime(S.video.currentTime) + ' / ' + fmtTime(S.video.duration), 800);
        } else if (!g.moved && Date.now() - g.t0 < 500) {
          tapAction();
        }
        return;
      }
      if (Math.abs(dy) > Math.max(52, h * 0.1)) {
        if (dy < 0) next(1); else prev();
        return;
      }
      if (!g.moved && Date.now() - g.t0 < 500) tapAction();
      return;
    }

    if (g.region === 'volume') {
      saveSetting({ volume: String(Math.round(S.volume * 100) / 100) });
    }
    if (g.region === 'bright') {
      try { localStorage.setItem('reelix.bright', String(S.brightness)); } catch (e) {}
    }
  });

  stage.addEventListener('pointercancel', function () {
    if (gesture && gesture.boost && S.video) S.video.playbackRate = S.speed;
    gesture = null;
    hideGtip();
    if (S.slideEl) S.slideEl.style.transform = '';
  });

  var gtipTimer = 0;
  function showGtip(text) {
    gtip.textContent = text;
    gtip.classList.add('show');
    clearTimeout(gtipTimer);
    gtipTimer = setTimeout(function () { gtip.classList.remove('show'); }, 900);
  }
  function hideGtip() {
    clearTimeout(gtipTimer);
    gtipTimer = setTimeout(function () { gtip.classList.remove('show'); }, 260);
  }

  stage.addEventListener('wheel', function (e) {
    if (!S.logged || S.tab === 'mine') return;
    if (S.views[S.tab] === 'grid') return;
    if (e.target && e.target.closest && e.target.closest('#rail,#bar,.rail-more,.grid-wrap')) return;
    var dx = e.deltaX || 0, dy = e.deltaY || 0;
    var d = Math.abs(dy) >= Math.abs(dx) ? dy : dx;
    if (Math.abs(d) < 6) return;
    e.preventDefault();
    var now = Date.now();
    if (now - (S.wheelAt || 0) < 360) return;
    S.wheelAt = now;
    if (d > 0) next(1); else prev();
  }, { passive: false });

  document.addEventListener('keydown', function (e) {
    if (!S.logged || S.tab === 'mine') return;
    var tag = (e.target.tagName || '').toLowerCase();
    if (tag === 'input' || tag === 'select' || tag === 'textarea') return;
    var k = e.key;
    if (k === 'ArrowDown' || k === 'PageDown') { e.preventDefault(); next(1); }
    else if (k === 'ArrowUp' || k === 'PageUp') { e.preventDefault(); prev(); }
    else if (k === 'ArrowRight') { e.preventDefault(); if (S.video) S.video.currentTime += 5; }
    else if (k === 'ArrowLeft') { e.preventDefault(); if (S.video) S.video.currentTime -= 5; }
    else if (k === ' ') { e.preventDefault(); togglePlay(); }
    else if (k === 'm' || k === 'M') { S.muted = !S.muted; applyVolume(); }
    else if (k === 'f' || k === 'F') { setFit(S.fit === 'cover' ? 'contain' : 'cover'); }
    else if (k === 'l' || k === 'L') { toggleFav(); }
    else if (k === 'r' || k === 'R') { refreshList(); }
    else if (k === 'Escape') { document.getElementById('rail').classList.remove('open'); }
  });

  tabbar.addEventListener('click', function (e) {
    var b = e.target.closest('.tab');
    if (!b) return;
    var tab = b.dataset.tab;
    if (tab === S.tab && tab === 'home') { toggleHomeView(); return; }
    if (tab === S.tab && tab === 'fav') {
      var v = S.views.fav === 'feed' ? 'grid' : 'feed';
      S.views.fav = v;
      gridWrap.classList.toggle('hidden', v !== 'grid');
      syncStageMode();
      if (v === 'grid') { renderGrid('fav'); toast('排列模式'); } else toast('推荐模式');
      return;
    }
    setTab(tab);
  });

  $('#segTheme').addEventListener('click', function (e) {
    var b = e.target.closest('button');
    if (!b) return;
    applyTheme(b.dataset.v);
    localStorage.setItem('reelix.theme', S.theme);
    saveSetting({ theme: S.theme });
  });

  $('#segFit').addEventListener('click', function (e) {
    var b = e.target.closest('button');
    if (!b) return;
    setFit(b.dataset.v);
  });

  $('#segSpeed').addEventListener('click', function (e) {
    var b = e.target.closest('button');
    if (!b) return;
    setSpeed(Number(b.dataset.v));
  });

  $('#cbMute').addEventListener('change', function () {
    S.startMute = this.checked;
    saveSetting({ start_mute: S.startMute ? '1' : '0' });
    toast(S.startMute ? '以后每次启动都静音' : '以后启动不静音');
  });

  $('#cbLoop').addEventListener('change', function () {
    S.loop = this.checked;
    saveSetting({ loop_single: S.loop ? '1' : '0' });
  });

  $('#cbTranscode').addEventListener('change', function () {
    S.transcodeAuto = this.checked;
    saveSetting({ transcode_auto: S.transcodeAuto ? '1' : '0' });
    toast(this.checked ? '仅无法播放时自动转码' : '已关闭自动转码');
  });

  $('#selFolder').addEventListener('change', async function () {
    S.folder = this.value;
    saveSetting({ folder: S.folder });
    D.key = 'home';
    await loadHome(false);
    setTab('home');
    toast(S.folder ? '已切换到 ' + S.folder : '已切换到全部目录');
  });

  $('#btnRebuildThumb').addEventListener('click', async function () {
    try {
      var r = await jpost('/api/thumbs/rebuild');
      toast('已加入队列 ' + (r.queued || 0) + ' 条，低优先级生成');
      refreshThumbStatus();
    } catch (e) { toast('操作失败'); }
  });

  $('#btnRescan').addEventListener('click', rescan);
  $('#emptyRescan').addEventListener('click', rescan);

  async function rescan() {
    toast('正在扫描…');
    try {
      var r = await jpost('/api/rescan');
      toast('扫描完成，共 ' + (r.total || 0) + ' 条');
      D.key = 'home';
      await loadHome(false);
      setTab('home');
    } catch (e) { toast('扫描失败'); }
  }

  $('#btnExport').addEventListener('click', function () {
    window.location.href = '/api/export/favorites';
  });

  $('#btnLogout').addEventListener('click', async function () {
    await leave();
    showLogin(null);
    toast('已退出登录');
  });

  $('#pwdForm').addEventListener('submit', async function (e) {
    e.preventDefault();
    try {
      var r = await jpost('/api/account', {
        old: $('#pwdOld').value,
        username: $('#accName').value.trim(),
        new: $('#pwdNew').value
      });
      $('#pwdOld').value = '';
      $('#accName').value = '';
      $('#pwdNew').value = '';
      toast('已保存，请重新登录');
      await leave();
      showLogin({ username: r.username });
    } catch (err) {
      toast(err.message || '保存失败');
    }
  });

  document.addEventListener('visibilitychange', function () {
    if (document.hidden) {
      saveProgress(false);
      return;
    }
    if (S.video && !S.userPaused && S.video.paused && !S.video.ended) tryPlay(S.video);
  });

  window.addEventListener('pagehide', function (e) {
    if (e.persisted) { sessionStorage.setItem('reelix.stale', '1'); return; }
    if (!S.logged) return;
    saveProgress(false);
    try {
      if (navigator.sendBeacon) navigator.sendBeacon('/api/leave', new Blob([], { type: 'text/plain' }));
    } catch (err) {}
    sessionStorage.removeItem('reelix.live');
  });

  window.addEventListener('pageshow', function (e) {
    if (!e.persisted) return;
    if (!sessionStorage.getItem('reelix.stale')) return;
    sessionStorage.removeItem('reelix.stale');
    leave().then(function () { showLogin(null); });
  });

  setInterval(function () {
    if (!S.logged || document.hidden) return;
    var v = S.video;
    if (!v || S.userPaused || S.switching) return;
    if (Date.now() - (S.userAct || 0) < 1600) return;
    if (v.paused && !v.ended && v.readyState >= 2) tryPlay(v);
  }, 1400);

  stage.classList.add('on');
  boot();
})();
