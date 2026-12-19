package com.loxry.browser

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate

/** Shows web notifications (for sites the user allowed) as Android notifications. */
class WebNotifications(
    private val context: Context,
    runtime: GeckoRuntime,
    private val openUrl: (String) -> Unit,
) {
    private val active = HashMap<String, WebNotification>()

    init {
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Website notifications", NotificationManager.IMPORTANCE_DEFAULT))
        runtime.webNotificationDelegate = object : WebNotificationDelegate {
            override fun onShowNotification(notification: WebNotification) = show(notification)
            override fun onCloseNotification(notification: WebNotification) {
                active.remove(notification.tag)
                NotificationManagerCompat.from(context).cancel(notification.tag, ID)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun show(n: WebNotification) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        active[n.tag] = n
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_CLICK
            putExtra(EXTRA_TAG, n.tag)
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pi = PendingIntent.getActivity(context, n.tag.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(n.title ?: n.source ?: "Website")
            .setContentText(n.text)
            .setSubText(n.source)
            .setAutoCancel(true)
            .setContentIntent(pi)
        runCatching { NotificationManagerCompat.from(context).notify(n.tag, ID, b.build()) }
    }

    fun handleClick(tag: String?) {
        val n = active.remove(tag ?: return) ?: return
        runCatching { n.click() }
        n.source?.let { if (it.startsWith("http")) openUrl(it) }
    }

    companion object {
        const val CHANNEL = "web_notifications"
        const val ACTION_CLICK = "com.loxry.browser.NOTIFICATION_CLICK"
        const val EXTRA_TAG = "tag"
        private const val ID = 7001
    }
}
