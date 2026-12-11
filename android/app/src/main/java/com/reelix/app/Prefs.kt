package com.reelix.app

import android.content.Context

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("reelix", Context.MODE_PRIVATE)

    var server: String
        get() = sp.getString("server", "") ?: ""
        set(v) = sp.edit().putString("server", v).apply()

    var username: String
        get() = sp.getString("username", "admin") ?: "admin"
        set(v) = sp.edit().putString("username", v).apply()

    var theme: String
        get() = sp.getString("theme", "dark") ?: "dark"
        set(v) = sp.edit().putString("theme", v).apply()

    var startMute: Boolean
        get() = sp.getBoolean("start_mute", true)
        set(v) = sp.edit().putBoolean("start_mute", v).apply()

    var loopSingle: Boolean
        get() = sp.getBoolean("loop", false)
        set(v) = sp.edit().putBoolean("loop", v).apply()

    var autoTranscode: Boolean
        get() = sp.getBoolean("transcode", false)
        set(v) = sp.edit().putBoolean("transcode", v).apply()

    var speed: Float
        get() = sp.getFloat("speed", 1f)
        set(v) = sp.edit().putFloat("speed", v).apply()

    var fit: String
        get() = sp.getString("fit", "cover") ?: "cover"
        set(v) = sp.edit().putString("fit", v).apply()

    var folder: String
        get() = sp.getString("folder", "") ?: ""
        set(v) = sp.edit().putString("folder", v).apply()

    var sort: String
        get() = sp.getString("sort", "random") ?: "random"
        set(v) = sp.edit().putString("sort", v).apply()

    var volume: Float
        get() = sp.getFloat("volume", 1f)
        set(v) = sp.edit().putFloat("volume", v).apply()

    var cookie: String
        get() = sp.getString("cookie", "") ?: ""
        set(v) = sp.edit().putString("cookie", v).apply()

    var logged: Boolean
        get() = sp.getBoolean("logged", false)
        set(v) = sp.edit().putBoolean("logged", v).apply()

    fun clearSession() {
        sp.edit().putBoolean("logged", false).putString("cookie", "").apply()
    }
}
