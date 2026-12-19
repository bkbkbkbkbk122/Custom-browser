package com.loxry.browser.engine

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import com.loxry.browser.data.EngineType
import com.loxry.browser.search.UrlUtils
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.WebExtension

data class SecurityInfo(
    val secure: Boolean,
    val host: String,
    val issuer: String?,
    val subject: String?,
    val validUntil: Long?,
    val mixedContentLoaded: Boolean,
    val isException: Boolean,
)

/** A browser tab. Compose observes the mutable state; the GeckoSession may be discarded while the tab is in the background. */
class Tab(
    val id: String,
    val isPrivate: Boolean,
    val engine: EngineType,
    url: String,
    title: String,
    var sessionState: String?,
    group: String?,
    var parentId: String? = null,
) {
    /** Gecko engine: the session. Chromium engine: the WebView. Either may be null while the tab sleeps. */
    var session: GeckoSession? = null
    var webView: android.webkit.WebView? = null
    val isChromium: Boolean get() = engine == EngineType.CHROMIUM
    val isLive: Boolean get() = session != null || webView != null

    var url by mutableStateOf(url)
    var title by mutableStateOf(title)
    var progress by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var security by mutableStateOf<SecurityInfo?>(null)
    var thumbnail by mutableStateOf<ImageBitmap?>(null)
    var favicon by mutableStateOf<ImageBitmap?>(null)
    var findCurrent by mutableIntStateOf(0)
    var findTotal by mutableIntStateOf(0)
    var showHome by mutableStateOf(url.isBlank())
    var desktopMode by mutableStateOf(false)
    var groupName by mutableStateOf(group)
    var trackersBlocked by mutableIntStateOf(0)
    var filterBlocked by mutableIntStateOf(0)
    var popupsBlocked by mutableIntStateOf(0)
    var readerable by mutableStateOf(false)
    var readerActive by mutableStateOf(false)
    var permissions by mutableStateOf<List<ContentPermission>>(emptyList())
    var lastActive: Long = System.currentTimeMillis()
    var contentPort: WebExtension.Port? = null
    var scrollY: Int = 0

    /** Current top-level URL, readable from WebView's network threads for Shield's third-party checks. */
    @Volatile var pageUrl: String = url

    val displayTitle: String
        get() = when {
            showHome || url.isBlank() -> if (isPrivate) "Private tab" else "New tab"
            title.isNotBlank() -> title
            else -> UrlUtils.displayHost(url).ifBlank { url }
        }

    val host: String get() = UrlUtils.host(url)
}
