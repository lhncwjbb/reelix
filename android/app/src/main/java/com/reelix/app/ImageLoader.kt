package com.reelix.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

class ImageLoader(private val client: OkHttpClient) {

    private val cache = object : android.util.LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
    private val pool = ThreadPoolExecutor(6, 6, 30, TimeUnit.SECONDS, LinkedBlockingQueue())
    private val main = Handler(Looper.getMainLooper())

    fun load(view: ImageView, url: String, onDone: ((Boolean) -> Unit)? = null) {
        load(view, url, 0, onDone)
    }

    private fun load(view: ImageView, url: String, attempt: Int, onDone: ((Boolean) -> Unit)?) {
        view.tag = url
        val hit = cache.get(url)
        if (hit != null) {
            view.setImageBitmap(hit)
            view.alpha = 1f
            onDone?.invoke(true)
            return
        }
        if (attempt == 0) view.setImageDrawable(null)
        pool.execute {
            var bmp: Bitmap? = null
            var pending = false
            try {
                val resp = client.newCall(Request.Builder().url(url).build()).execute()
                if (resp.isSuccessful) {
                    resp.body?.byteStream()?.use { bmp = BitmapFactory.decodeStream(it) }
                } else if (resp.code == 202) {
                    pending = true
                }
                resp.close()
            } catch (_: Exception) {
            }
            val result = bmp
            main.post {
                if (result != null) {
                    cache.put(url, result)
                    if (view.tag == url) {
                        view.setImageBitmap(result)
                        view.alpha = 1f
                    }
                    onDone?.invoke(true)
                } else if (pending && attempt < 6) {
                    main.postDelayed({
                        if (view.tag == url) load(view, url, attempt + 1, onDone)
                    }, 700L + attempt * 500L)
                } else {
                    onDone?.invoke(false)
                }
            }
        }
    }
}
