package com.loxry.browser.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.loxry.browser.R
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.db.DownloadEntry
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.search.UrlUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.WebResponse
import java.io.InputStream

data class PendingDownload(
    val url: String,
    val body: InputStream?,
    val fileName: String,
    val mimeType: String,
    val size: Long,
    val dangerous: Boolean,
    val isPrivate: Boolean,
)

/** Saves files the engine hands us (WebResponse bodies) into Download/Loxry through MediaStore. */
class DownloadController(
    private val context: Context,
    private val db: LoxryDatabase,
    private val scope: CoroutineScope,
    private val settings: () -> BrowserSettings,
) {
    var pending by mutableStateOf<PendingDownload?>(null)
        private set

    /** Live progress (0..1, or -1 when the size is unknown) keyed by download row id. */
    val progress = mutableStateMapOf<Long, Float>()
    private val jobs = HashMap<Long, Job>()
    var onMessage: ((String) -> Unit)? = null
    var notificationPermissionRequester: (() -> Unit)? = null

    init {
        scope.launch(Dispatchers.IO) { db.downloads().markInterrupted() }
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
    }

    fun onExternalResponse(response: WebResponse, isPrivate: Boolean) {
        val headers = response.headers
        fun header(name: String) = headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        val mime = header("Content-Type")?.substringBefore(';')?.trim()?.lowercase().takeUnless { it.isNullOrBlank() }
            ?: "application/octet-stream"
        var name = UrlUtils.fileNameFromDisposition(header("Content-Disposition"))
            ?: if (UrlUtils.isHttp(response.uri)) UrlUtils.fileNameFromUrl(response.uri) else "download"
        name = UrlUtils.sanitizeFileName(name)
        if (!name.contains('.')) {
            MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)?.let { name = "$name.$it" }
        }
        val size = header("Content-Length")?.toLongOrNull() ?: -1L
        response.setReadTimeoutMillis(10 * 60_000L)
        val p = PendingDownload(response.uri, response.body, name, mime, size, UrlUtils.isPotentiallyDangerousFile(name), isPrivate)
        if (settings().askBeforeDownload || p.dangerous) pending = p else start(p)
    }

    /**
     * Chromium engine downloads: fetch the URL ourselves with the page's cookies and user agent
     * (WebView hands us only the URL), then continue through the same confirm/save pipeline.
     */
    fun onHttpDownload(url: String, userAgent: String?, disposition: String?, mime: String?, length: Long, isPrivate: Boolean, cookies: String?) {
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            onMessage?.invoke("This download type isn't supported in the Chromium engine. Try the Gecko engine.")
            return
        }
        scope.launch(Dispatchers.IO) {
            val result = runCatching {
                val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 10 * 60_000
                    userAgent?.let { setRequestProperty("User-Agent", it) }
                    if (!cookies.isNullOrBlank()) setRequestProperty("Cookie", cookies)
                }
                val code = conn.responseCode
                if (code !in 200..299) error("HTTP $code")
                val type = (conn.contentType ?: mime ?: "application/octet-stream").substringBefore(';').trim().lowercase()
                var name = UrlUtils.fileNameFromDisposition(conn.getHeaderField("Content-Disposition") ?: disposition)
                    ?: android.webkit.URLUtil.guessFileName(url, disposition, type)
                name = UrlUtils.sanitizeFileName(name)
                if (!name.contains('.')) MimeTypeMap.getSingleton().getExtensionFromMimeType(type)?.let { name = "$name.$it" }
                val size = conn.contentLengthLong.takeIf { it > 0 } ?: length
                PendingDownload(url, conn.inputStream, name, type, size, UrlUtils.isPotentiallyDangerousFile(name), isPrivate)
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { p -> if (settings().askBeforeDownload || p.dangerous) pending = p else start(p) }
                    .onFailure { onMessage?.invoke("Download failed: ${it.message}") }
            }
        }
    }

    fun confirmPending() {
        val p = pending ?: return
        pending = null
        start(p)
    }

    fun cancelPending() {
        val p = pending ?: return
        pending = null
        runCatching { p.body?.close() }
    }

    /** Saves an app-produced stream (e.g. a page saved as PDF) straight to Download/Loxry. */
    fun saveStream(fileName: String, mime: String, input: InputStream, isPrivate: Boolean) {
        start(PendingDownload("", input, fileName, mime, -1, false, isPrivate))
    }

    fun cancel(id: Long) {
        jobs.remove(id)?.cancel()
    }

    private fun start(p: PendingDownload) {
        val body = p.body
        if (body == null) {
            onMessage?.invoke("Download failed: the server sent no data")
            return
        }
        notificationPermissionRequester?.invoke()
        scope.launch {
            val id = withContext(Dispatchers.IO) {
                if (p.isPrivate) -System.nanoTime()
                else db.downloads().insert(
                    DownloadEntry(url = p.url.take(2000), fileName = p.fileName, mimeType = p.mimeType, contentUri = null,
                        totalBytes = p.size, downloadedBytes = 0, status = DownloadEntry.STATUS_RUNNING, createdAt = System.currentTimeMillis()),
                )
            }
            onMessage?.invoke("Downloading ${p.fileName}")
            val job = scope.launch(Dispatchers.IO) { write(id, p, body) }
            jobs[id] = job
        }
    }

    private suspend fun write(id: Long, p: PendingDownload, body: InputStream) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, p.fileName)
            put(MediaStore.Downloads.MIME_TYPE, p.mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Loxry")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        var uri: Uri? = null
        val notifId = (id and 0x7fffffff).toInt()
        try {
            uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Storage unavailable")
            var written = 0L
            var lastUpdate = 0L
            resolver.openOutputStream(uri)!!.use { out ->
                body.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        kotlin.coroutines.coroutineContext.ensureActive()
                        out.write(buf, 0, n)
                        written += n
                        val now = System.currentTimeMillis()
                        if (now - lastUpdate > 400) {
                            lastUpdate = now
                            val frac = if (p.size > 0) written.toFloat() / p.size else -1f
                            withContext(Dispatchers.Main) { progress[id] = frac }
                            notifyProgress(notifId, p.fileName, written, p.size)
                            if (id > 0) db.downloads().progress(id, written, p.size)
                        }
                    }
                }
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            if (id > 0) {
                db.downloads().progress(id, written, if (p.size > 0) p.size else written)
                db.downloads().finish(id, DownloadEntry.STATUS_DONE, uri.toString())
            }
            notifyDone(notifId, p.fileName, uri, p.mimeType)
            withContext(Dispatchers.Main) { onMessage?.invoke("Downloaded ${p.fileName}") }
        } catch (t: Throwable) {
            uri?.let { runCatching { resolver.delete(it, null, null) } }
            val cancelled = t is kotlinx.coroutines.CancellationException
            if (id > 0) withContext(kotlinx.coroutines.NonCancellable) {
                db.downloads().finish(id, if (cancelled) DownloadEntry.STATUS_CANCELLED else DownloadEntry.STATUS_FAILED, null)
            }
            NotificationManagerCompat.from(context).cancel(notifId)
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                onMessage?.invoke(if (cancelled) "Download cancelled" else "Download failed: ${p.fileName}")
            }
        } finally {
            withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main) {
                progress.remove(id)
                jobs.remove(id)
            }
        }
    }

    private fun canNotify() = NotificationManagerCompat.from(context).areNotificationsEnabled()

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyProgress(id: Int, name: String, written: Long, total: Long) {
        if (!canNotify()) return
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(name)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, if (total > 0) (written * 100 / total).toInt() else 0, total <= 0)
        runCatching { NotificationManagerCompat.from(context).notify(id, b.build()) }
    }

    @android.annotation.SuppressLint("MissingPermission")
    private fun notifyDone(id: Int, name: String, uri: Uri, mime: String) {
        if (!canNotify()) return
        val pi = PendingIntent.getActivity(context, id, openIntent(uri, mime), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(name)
            .setContentText("Download complete")
            .setContentIntent(pi)
            .setAutoCancel(true)
        runCatching { NotificationManagerCompat.from(context).notify(id, b.build()) }
    }

    companion object {
        const val CHANNEL = "downloads"

        fun openIntent(uri: Uri, mime: String): Intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
