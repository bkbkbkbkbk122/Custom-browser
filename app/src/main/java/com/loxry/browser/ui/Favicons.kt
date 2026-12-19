package com.loxry.browser.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.util.concurrent.Executors

/** Site icons reported by the Chromium engine, cached in memory and on disk (normal tabs only). */
object Favicons {
    private val memory = LruCache<String, ImageBitmap>(200)
    private val io = Executors.newSingleThreadExecutor()
    private var dir: File? = null

    fun init(context: Context) {
        dir = File(context.cacheDir, "favicons").apply { mkdirs() }
    }

    private fun key(host: String) = host.removePrefix("www.").removePrefix("m.")

    fun get(host: String?): ImageBitmap? {
        if (host.isNullOrBlank()) return null
        val k = key(host)
        memory.get(k)?.let { return it }
        val f = File(dir ?: return null, "$k.png")
        if (!f.exists()) return null
        return BitmapFactory.decodeFile(f.path)?.asImageBitmap()?.also { memory.put(k, it) }
    }

    fun put(context: Context, host: String?, bitmap: Bitmap) {
        if (host.isNullOrBlank() || bitmap.width < 16) return
        if (dir == null) init(context)
        val k = key(host)
        memory.put(k, bitmap.asImageBitmap())
        val copy = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return
        io.execute { runCatching { File(dir, "$k.png").outputStream().use { copy.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
    }

    fun clear() {
        memory.evictAll()
        dir?.listFiles()?.forEach { it.delete() }
    }
}
