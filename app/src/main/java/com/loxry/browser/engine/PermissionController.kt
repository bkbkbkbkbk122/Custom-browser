package com.loxry.browser.engine

import androidx.compose.runtime.mutableStateListOf
import com.loxry.browser.data.AutoplayPolicy
import com.loxry.browser.data.BrowserSettings
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource

sealed class PermissionRequest(val tab: Tab) {
    class Content(tab: Tab, val permission: ContentPermission, val result: GeckoResult<Int>) : PermissionRequest(tab)
    class Media(
        tab: Tab,
        val uri: String,
        val video: List<MediaSource>,
        val audio: List<MediaSource>,
        val callback: PermissionDelegate.MediaCallback,
    ) : PermissionRequest(tab)

    /** Chromium: camera / microphone / protected media. */
    class WebMedia(tab: Tab, val origin: String, val request: android.webkit.PermissionRequest) : PermissionRequest(tab) {
        val wantsVideo get() = android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
        val wantsAudio get() = android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources
        val wantsDrm get() = android.webkit.PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID in request.resources
    }

    /** Chromium: geolocation. */
    class WebGeo(tab: Tab, val origin: String, val callback: android.webkit.GeolocationPermissions.Callback) : PermissionRequest(tab)
}

class PermissionController(private val settings: () -> BrowserSettings) {
    val queue = mutableStateListOf<PermissionRequest>()

    /** Set by the Activity: requests Android runtime permissions and reports whether all were granted. */
    var androidPermissionRequester: ((Array<String>, (Boolean) -> Unit) -> Unit)? = null

    fun answerContent(req: PermissionRequest.Content, allow: Boolean) {
        queue.remove(req)
        req.result.complete(if (allow) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
    }

    fun answerMedia(req: PermissionRequest.Media, video: MediaSource?, audio: MediaSource?) {
        queue.remove(req)
        if (video == null && audio == null) req.callback.reject() else req.callback.grant(video, audio)
    }

    fun answerWebMedia(req: PermissionRequest.WebMedia, allow: Boolean) {
        queue.remove(req)
        if (allow) req.request.grant(req.request.resources) else req.request.deny()
    }

    fun answerWebGeo(req: PermissionRequest.WebGeo, allow: Boolean) {
        queue.remove(req)
        req.callback.invoke(req.origin, allow, false)
    }

    fun dismissAllFor(tab: Tab) {
        queue.filter { it.tab == tab }.forEach {
            when (it) {
                is PermissionRequest.Content -> answerContent(it, false)
                is PermissionRequest.Media -> answerMedia(it, null, null)
                is PermissionRequest.WebMedia -> answerWebMedia(it, false)
                is PermissionRequest.WebGeo -> answerWebGeo(it, false)
            }
        }
    }

    fun delegateFor(tab: Tab): PermissionDelegate = object : PermissionDelegate {
        override fun onAndroidPermissionsRequest(
            session: GeckoSession,
            permissions: Array<out String>?,
            callback: PermissionDelegate.Callback,
        ) {
            val requester = androidPermissionRequester
            if (permissions.isNullOrEmpty() || requester == null) {
                callback.reject(); return
            }
            requester(arrayOf(*permissions)) { granted -> if (granted) callback.grant() else callback.reject() }
        }

        override fun onContentPermissionRequest(session: GeckoSession, perm: ContentPermission): GeckoResult<Int> {
            val s = settings()
            when (perm.permission) {
                PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> return GeckoResult.fromValue(
                    if (s.autoplay == AutoplayPolicy.ALLOW_ALL) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY,
                )
                PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> return GeckoResult.fromValue(
                    if (s.autoplay == AutoplayPolicy.BLOCK_ALL) ContentPermission.VALUE_DENY else ContentPermission.VALUE_ALLOW,
                )
                PermissionDelegate.PERMISSION_XR -> return GeckoResult.fromValue(ContentPermission.VALUE_DENY)
            }
            val result = GeckoResult<Int>()
            queue.add(PermissionRequest.Content(tab, perm, result))
            return result
        }

        override fun onMediaPermissionRequest(
            session: GeckoSession,
            uri: String,
            video: Array<out MediaSource>?,
            audio: Array<out MediaSource>?,
            callback: PermissionDelegate.MediaCallback,
        ) {
            queue.add(PermissionRequest.Media(tab, uri, video?.toList().orEmpty(), audio?.toList().orEmpty(), callback))
        }
    }

    companion object {
        fun label(permission: Int): String = when (permission) {
            PermissionDelegate.PERMISSION_GEOLOCATION -> "Location"
            PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Notifications"
            PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Persistent storage"
            PermissionDelegate.PERMISSION_XR -> "Virtual reality"
            PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE -> "Autoplay with sound"
            PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> "Muted autoplay"
            PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "Protected content (DRM)"
            PermissionDelegate.PERMISSION_TRACKING -> "Tracking protection exception"
            PermissionDelegate.PERMISSION_STORAGE_ACCESS -> "Cross-site cookies"
            PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS -> "Local device access"
            PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS -> "Local network access"
            else -> "Permission #$permission"
        }

        fun question(permission: Int, host: String): String = when (permission) {
            PermissionDelegate.PERMISSION_GEOLOCATION -> "Allow $host to access your location?"
            PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> "Allow $host to send notifications?"
            PermissionDelegate.PERMISSION_PERSISTENT_STORAGE -> "Allow $host to store data persistently?"
            PermissionDelegate.PERMISSION_MEDIA_KEY_SYSTEM_ACCESS -> "Allow $host to play DRM-protected content?"
            PermissionDelegate.PERMISSION_STORAGE_ACCESS -> "Allow $host to use its cookies on this site?"
            PermissionDelegate.PERMISSION_LOCAL_DEVICE_ACCESS -> "Allow $host to access devices on this computer?"
            PermissionDelegate.PERMISSION_LOCAL_NETWORK_ACCESS -> "Allow $host to access devices on your local network?"
            else -> "Allow $host: ${label(permission)}?"
        }
    }
}
