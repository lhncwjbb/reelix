package com.reelix.app

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class ApiException(val code: Int, message: String) : Exception(message)

data class Video(
    val path: String,
    val name: String,
    val folder: String,
    val mtime: Long,
    val sub: Boolean,
    val pos: Long,
    val plays: Int,
    val fav: Boolean
)

data class Page(val items: List<Video>, val total: Int, val next: Int)

class Api(private val prefs: Prefs) {

    var base: String = normalize(prefs.server)

    private val jar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            prefs.cookie = cookies.joinToString("; ") { "${it.name}=${it.value}" }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            if (prefs.cookie.isBlank()) return mutableListOf()
            return prefs.cookie.split(";").mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) null else Cookie.parse(url, part.trim())
            }.toMutableList()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .dispatcher(Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 16
        })
        .pingInterval(25, TimeUnit.SECONDS)
        .cookieJar(jar)
        .build()

    val media: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .dispatcher(Dispatcher().apply {
            maxRequests = 48
            maxRequestsPerHost = 16
        })
        .cookieJar(jar)
        .build()

    companion object {
        fun normalize(input: String): String {
            var s = input.trim()
            if (s.isEmpty()) return ""
            if (!s.startsWith("http://") && !s.startsWith("https://")) s = "http://$s"
            while (s.endsWith("/")) s = s.dropLast(1)
            return s
        }

        private val JSON = "application/json; charset=utf-8".toMediaType()
    }

    private fun url(path: String): String = base + path

    private fun exec(req: Request): String {
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: ""
            if (!resp.isSuccessful) {
                var msg = "请求失败 (${resp.code})"
                try {
                    val o = JSONObject(text)
                    val d = o.optString("detail", "")
                    if (d.isNotEmpty()) msg = d
                } catch (_: Exception) {
                }
                throw ApiException(resp.code, msg)
            }
            return text
        }
    }

    private fun get(path: String, params: Map<String, String> = emptyMap()): String {
        val q = params.entries.joinToString("&") {
            "${enc(it.key)}=${enc(it.value)}"
        }
        val full = if (q.isEmpty()) url(path) else url(path) + "?" + q
        return exec(Request.Builder().url(full).get().build())
    }

    private fun post(path: String, body: JSONObject): String {
        return exec(
            Request.Builder().url(url(path))
                .post(body.toString().toRequestBody(JSON))
                .build()
        )
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun login(user: String, pwd: String): JSONObject {
        val body = JSONObject().put("username", user).put("password", pwd)
        return JSONObject(post("/api/login", body))
    }

    fun session(): JSONObject = JSONObject(get("/api/session"))

    fun logout(): JSONObject = JSONObject(exec(Request.Builder().url(url("/api/logout")).post("{}".toRequestBody(JSON)).build()))

    fun settings(): JSONObject = JSONObject(get("/api/settings"))

    fun saveSettings(values: Map<String, String>): JSONObject {
        val body = JSONObject()
        values.forEach { (k, v) -> body.put(k, v) }
        return JSONObject(post("/api/settings", body))
    }

    fun folders(): JSONArray = JSONObject(get("/api/folders")).optJSONArray("folders") ?: JSONArray()

    fun deck(folder: String = "", q: String = "", seed: String = ""): List<Video> {
        val obj = JSONObject(
            get("/api/deck", mapOf("folder" to folder, "q" to q, "seed" to seed))
        )
        return parse(obj.optJSONArray("items"))
    }

    fun videosPage(folder: String = "", q: String = "", sort: String = "random", seed: String = "",
                   limit: Int = 60, offset: Int = 0): Page {
        val obj = JSONObject(
            get(
                "/api/videos",
                mapOf(
                    "folder" to folder, "q" to q, "sort" to sort, "seed" to seed,
                    "limit" to limit.toString(), "offset" to offset.toString()
                )
            )
        )
        return Page(parse(obj.optJSONArray("items")), obj.optInt("total", 0), obj.optInt("offset", offset))
    }

    fun videos(folder: String = "", q: String = "", sort: String = "new", limit: Int = 120): List<Video> {
        val obj = JSONObject(
            get(
                "/api/videos",
                mapOf(
                    "folder" to folder, "q" to q, "sort" to sort,
                    "limit" to limit.toString(), "offset" to "0"
                )
            )
        )
        return parse(obj.optJSONArray("items"))
    }

    fun favList(q: String = "", sort: String = "new"): List<Video> {
        val obj = JSONObject(get("/api/favorite/list", mapOf("q" to q, "sort" to sort)))
        return parse(obj.optJSONArray("items"))
    }

    fun transcodedReady(v: Video): Boolean {
        val req = Request.Builder()
            .url(transcodedUrl(v))
            .header("Range", "bytes=0-0")
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { it.code == 200 || it.code == 206 }
        } catch (_: Exception) {
            false
        }
    }

    fun setFav(path: String, on: Boolean): Boolean {
        val body = JSONObject().put("path", path).put("on", on)
        return JSONObject(post("/api/favorite", body)).optBoolean("fav", on)
    }

    fun history(): List<Video> {
        val obj = JSONObject(get("/api/history", mapOf("limit" to "100")))
        return parse(obj.optJSONArray("items"))
    }

    fun progress(path: String, pos: Long, dur: Long, playing: Boolean) {
        val body = JSONObject()
            .put("path", path)
            .put("position", pos / 1000.0)
            .put("duration", dur / 1000.0)
            .put("play", playing)
        post("/api/progress", body)
    }

    fun share(path: String): String {
        return JSONObject(get("/api/share", mapOf("path" to path))).optString("url", "")
    }

    fun account(old: String, name: String, new: String): JSONObject {
        val body = JSONObject().put("old", old).put("username", name).put("new", new)
        return JSONObject(post("/api/account", body))
    }

    fun exportFavorites(): String = get("/api/export/favorites")

    fun thumbsStatus(): JSONObject = JSONObject(get("/api/thumbs/status"))

    fun rebuildThumbs(): JSONObject = JSONObject(exec(Request.Builder().url(url("/api/thumbs/rebuild")).post("{}".toRequestBody(JSON)).build()))

    fun rescan(): JSONObject = JSONObject(exec(Request.Builder().url(url("/api/rescan")).post("{}".toRequestBody(JSON)).build()))

    fun prepare(path: String): JSONObject = JSONObject(get("/api/prepare", mapOf("path" to path)))

    fun streamUrl(v: Video): String = url("/api/stream") + "?path=" + enc(v.path)

    fun transcodedUrl(v: Video): String = url("/api/transcoded") + "?path=" + enc(v.path)

    fun thumbUrl(v: Video): String = url("/api/thumb") + "?path=" + enc(v.path)

    fun subtitleUrl(v: Video): String = url("/api/subtitle") + "?path=" + enc(v.path)

    private fun parse(arr: JSONArray?): List<Video> {
        if (arr == null) return emptyList()
        val out = ArrayList<Video>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out.add(
                Video(
                    path = o.optString("path"),
                    name = o.optString("name"),
                    folder = o.optString("folder"),
                    mtime = (o.optDouble("mtime", 0.0) * 1000).toLong(),
                    sub = o.optBoolean("sub", false),
                    pos = (o.optDouble("pos", 0.0) * 1000).toLong(),
                    plays = o.optInt("plays", 0),
                    fav = o.optBoolean("fav", false)
                )
            )
        }
        return out
    }
}
