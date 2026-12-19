package com.loxry.browser.ui

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Optional "Photo of the day" homepage background (off by default). When the user enables it, Loxry asks
 * Bing's public image-of-the-day feed once a day and caches the picture and its photo credit locally.
 */
object DailyPhoto {
    suspend fun load(context: Context): Pair<String, String>? = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "daily").apply { mkdirs() }
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val img = File(dir, "$day.jpg")
        val credit = File(dir, "$day.txt")
        if (img.exists() && credit.exists()) return@withContext "file://${img.path}" to credit.readText()
        runCatching {
            val api = URL("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=1&mkt=en-US").openConnection() as HttpURLConnection
            api.connectTimeout = 8000; api.readTimeout = 8000
            val json = JSONObject(api.inputStream.bufferedReader().use { it.readText() }).getJSONArray("images").getJSONObject(0)
            val base = json.getString("urlbase")
            val conn = URL("https://www.bing.com${base}_1080x1920.jpg").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 20000
            conn.inputStream.use { input -> img.outputStream().use { input.copyTo(it) } }
            val text = json.optString("copyright").ifBlank { json.optString("title") }
            credit.writeText("$text · Photo of the day via Bing")
            dir.listFiles()?.filter { !it.name.startsWith(day) }?.forEach { it.delete() }
            "file://${img.path}" to credit.readText()
        }.getOrNull()
    }
}
