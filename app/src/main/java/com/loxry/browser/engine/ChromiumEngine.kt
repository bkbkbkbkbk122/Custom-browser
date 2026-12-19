package com.loxry.browser.engine

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.util.Log
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest as WebPermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SslErrorHandler
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.graphics.asImageBitmap
import androidx.webkit.ProfileStore
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.loxry.browser.data.AutoplayPolicy
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.CookiePolicy
import com.loxry.browser.data.EngineType
import com.loxry.browser.data.HttpsOnly
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.downloads.DownloadController
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.shield.FilterEngine
import com.loxry.browser.shield.ShieldManager
import com.loxry.browser.ui.Favicons
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.ByteArrayInputStream

/**
 * The Chromium engine: tabs backed by the system Android WebView (Chromium/Blink, the same engine as Chrome).
 * Everything the browser UI needs from a tab is wired here to Loxry's shared controllers.
 */
class ChromiumEngine(
    private val app: Application,
    private val db: LoxryDatabase,
    private val settings: () -> BrowserSettings,
    private val shield: ShieldManager,
    private val downloads: DownloadController,
    private val prompts: PromptController,
    private val permissions: PermissionController,
    private val scope: CoroutineScope,
) {
    lateinit var tabs: TabManager

    /** Private Chromium tabs need WebView's multi-profile support for storage isolated from normal tabs. */
    val privateProfileSupported: Boolean by lazy {
        runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)
    }

    /** Attach WebViews to the Activity so <select> pop-ups and other dialogs have a window token. */
    var activity: Activity? = null
        set(value) {
            field = value
            tabs.tabs.forEach { t -> (t.webView?.context as? MutableContextWrapper)?.baseContext = value ?: app }
        }

    private val readerJs: String by lazy { app.assets.open("reader.js").bufferedReader().use { it.readText() } }
    private val defaultUa: String by lazy { runCatching { WebSettings.getDefaultUserAgent(app) }.getOrDefault("") }

    /** Mobile UA without WebView markers, so sites treat Loxry like Chrome rather than an embedded app. */
    val mobileUa: String by lazy { defaultUa.replace("; wv)", ")").replace(Regex("Version/\\d+(\\.\\d+)* "), "") }
    val desktopUa: String by lazy {
        val chrome = Regex("Chrome/([\\d.]+)").find(defaultUa)?.groupValues?.get(1) ?: "131.0.0.0"
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
    }

    fun init() {
        // A crash could have left a private profile behind; private data must not outlive the session.
        if (privateProfileSupported) runCatching { ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE) }
        WebView.setWebContentsDebuggingEnabled(settings().developerMode && settings().remoteDebugging)
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun create(tab: Tab): WebView {
        val wv = WebView(MutableContextWrapper(activity ?: app))
        if (tab.isPrivate && privateProfileSupported) {
            ProfileStore.getInstance().getOrCreateProfile(PRIVATE_PROFILE)
            WebViewCompat.setProfile(wv, PRIVATE_PROFILE)
        }
        wv.layoutParams = android.view.ViewGroup.LayoutParams(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT)
        wv.isFocusable = true
        wv.isFocusableInTouchMode = true
        applySettings(wv, tab, settings())
        wv.webViewClient = Client(tab)
        wv.webChromeClient = Chrome(tab)
        wv.setDownloadListener { url, ua, cd, mime, len ->
            downloads.onHttpDownload(url, ua, cd, mime, len, tab.isPrivate, cookieManager(wv).getCookie(url))
        }
        wv.setFindListener { ordinal, count, _ ->
            tab.findTotal = count
            tab.findCurrent = if (count > 0) ordinal + 1 else 0
        }
        wv.setOnScrollChangeListener { _, _, y, _, oldY ->
            tab.scrollY = y
            tabs.onPageScrolled(tab, y - oldY, y)
        }
        wv.setOnLongClickListener { onLongPress(tab, wv) }
        tab.webView = wv
        return wv
    }

    fun cookieManager(wv: WebView): CookieManager =
        if (privateProfileSupported) runCatching { WebViewCompat.getProfile(wv).cookieManager }.getOrDefault(CookieManager.getInstance())
        else CookieManager.getInstance()

    @SuppressLint("SetJavaScriptEnabled")
    fun applySettings(wv: WebView, tab: Tab, s: BrowserSettings) {
        wv.settings.apply {
            javaScriptEnabled = s.javascript
            domStorageEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            mediaPlaybackRequiresUserGesture = s.autoplay != AutoplayPolicy.ALLOW_ALL
            setSupportMultipleWindows(true)
            javaScriptCanOpenWindowsAutomatically = !(s.blockPopups && s.shieldEnabled)
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            textZoom = (s.fontScale * 100).toInt()
            setGeolocationEnabled(true)
            cacheMode = if (tab.isPrivate) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
            userAgentString = if (tab.desktopMode) desktopUa else mobileUa
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) WebSettingsCompat.setSafeBrowsingEnabled(this, s.safeBrowsing)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) WebSettingsCompat.setAlgorithmicDarkeningAllowed(this, s.webDarkMode)
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) WebSettingsCompat.setRequestedWithHeaderOriginAllowList(this, emptySet())
        }
        val cm = cookieManager(wv)
        cm.setAcceptCookie(s.cookiePolicy != CookiePolicy.BLOCK_ALL)
        // WebView has no cookie partitioning, so anything stricter than "allow all" blocks third-party cookies.
        cm.setAcceptThirdPartyCookies(wv, s.cookiePolicy == CookiePolicy.ALLOW_ALL)
        WebView.setWebContentsDebuggingEnabled(s.developerMode && s.remoteDebugging)
    }

    fun loadHeaders(): Map<String, String> = if (settings().gpc) mapOf("Sec-GPC" to "1") else emptyMap()

    fun load(tab: Tab, url: String) {
        val wv = tab.webView ?: return
        tab.pageUrl = url
        wv.loadUrl(upgrade(tab, url), loadHeaders())
    }

    private fun httpsOnly(tab: Tab) = when (settings().httpsOnly) {
        HttpsOnly.ALWAYS -> true
        HttpsOnly.PRIVATE_ONLY -> tab.isPrivate
        HttpsOnly.OFF -> false
    }

    private fun upgrade(tab: Tab, url: String) =
        if (url.startsWith("http://") && httpsOnly(tab) && !isLocal(url)) "https://" + url.removePrefix("http://") else url

    private fun isLocal(url: String): Boolean {
        val h = UrlUtils.host(url)
        return h == "localhost" || h.endsWith(".local") || h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("127.")
    }

    fun destroy(tab: Tab) {
        val wv = tab.webView ?: return
        tab.webView = null
        (wv.parent as? android.view.ViewGroup)?.removeView(wv)
        wv.stopLoading()
        wv.destroy()
        if (tab.isPrivate && privateProfileSupported && tabs.tabs.none { it.isPrivate && it.webView != null }) {
            // Last private Chromium tab gone: delete its cookies, storage and cache together with the profile.
            Handler(Looper.getMainLooper()).postDelayed({
                if (tabs.tabs.none { it.isPrivate && it.webView != null }) runCatching { ProfileStore.getInstance().deleteProfile(PRIVATE_PROFILE) }
            }, 500)
        }
    }

    fun toggleReader(tab: Tab, dark: Boolean) {
        val wv = tab.webView ?: return
        wv.evaluateJavascript("$readerJs\n;__loxryReader(${!tab.readerActive}, $dark)") { r -> tab.readerActive = r == "true" }
    }

    private fun checkReaderable(tab: Tab, wv: WebView) {
        wv.evaluateJavascript("$readerJs\n;__loxryReaderable()") { r -> tab.readerable = r == "true" }
    }

    private fun injectCosmetic(tab: Tab, wv: WebView, url: String) {
        if (!UrlUtils.isHttp(url)) return
        val css = shield.nativeCss(UrlUtils.host(url))
        if (css.isEmpty()) return
        wv.evaluateJavascript(
            "(function(){var s=document.getElementById('__loxry_shield');if(!s){s=document.createElement('style');s.id='__loxry_shield';" +
                "(document.head||document.documentElement).appendChild(s);}s.textContent=${JSONObject.quote(css)};})()",
            null,
        )
    }

    private fun updateSecurity(tab: Tab, wv: WebView) {
        val url = wv.url ?: tab.url
        val cert = wv.certificate
        tab.security = if (url.startsWith("https://") && cert != null) SecurityInfo(
            secure = true,
            host = UrlUtils.host(url),
            issuer = cert.issuedBy?.cName?.ifBlank { cert.issuedBy?.oName },
            subject = cert.issuedTo?.cName,
            validUntil = cert.validNotAfterDate?.time,
            mixedContentLoaded = false,
            isException = false,
        ) else if (UrlUtils.isHttp(url)) SecurityInfo(false, UrlUtils.host(url), null, null, null, false, false) else null
    }

    private fun onLongPress(tab: Tab, wv: WebView): Boolean {
        val r = wv.hitTestResult
        return when (r.type) {
            WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                tabs.contextMenu = ContextMenuRequest(tab, r.extra, null, null); true
            }
            WebView.HitTestResult.IMAGE_TYPE -> {
                tabs.contextMenu = ContextMenuRequest(tab, null, r.extra, null); true
            }
            WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                val src = r.extra
                val handler = object : Handler(Looper.getMainLooper()) {
                    override fun handleMessage(msg: Message) {
                        tabs.contextMenu = ContextMenuRequest(tab, msg.data.getString("url"), src, msg.data.getString("title"))
                    }
                }
                wv.requestFocusNodeHref(handler.obtainMessage())
                true
            }
            else -> false
        }
    }

    private inner class Client(private val tab: Tab) : WebViewClient() {
        private var lastHost = ""

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            val scheme = request.url.scheme?.lowercase().orEmpty()
            if (scheme == "http" && request.isForMainFrame && httpsOnly(tab) && !isLocal(url)) {
                view.loadUrl("https://" + url.removePrefix("http://"))
                return true
            }
            if (scheme in TabManager.INTERNAL_SCHEMES) return false
            if (request.hasGesture() || !request.isRedirect) tabs.emit(UiEvent.OpenExternal(url))
            return true
        }

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            val host = UrlUtils.host(url)
            if (host != lastHost) {
                tab.trackersBlocked = 0; tab.filterBlocked = 0; tab.popupsBlocked = 0
                lastHost = host
                Favicons.get(host)?.let { tab.favicon = it } ?: run { tab.favicon = null }
            }
            tab.pageUrl = url
            tab.loading = true
            tab.progress = 8
            tab.readerable = false
            tab.readerActive = false
            if (!url.startsWith("data:") && url != "about:blank") {
                tab.url = url
                tab.showHome = false
            }
            favicon?.let { if (!tab.isPrivate) Favicons.put(app, host, it) }
            updateSecurity(tab, view)
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            injectCosmetic(tab, view, url)
        }

        override fun onPageFinished(view: WebView, url: String) {
            tab.loading = false
            tab.progress = 100
            tab.canGoBack = view.canGoBack()
            tab.canGoForward = view.canGoForward()
            updateSecurity(tab, view)
            injectCosmetic(tab, view, url)
            if (UrlUtils.isHttp(url)) checkReaderable(tab, view)
            if (!tab.isPrivate) tabs.schedulePersist()
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
            if (!url.startsWith("data:")) tab.url = url
            tab.pageUrl = url
            tab.canGoBack = view.canGoBack()
            tab.canGoForward = view.canGoForward()
            if (!tab.isPrivate && !isReload && UrlUtils.isHttp(url)) {
                val title = view.title.orEmpty().takeIf { it != url }.orEmpty()
                scope.launch(Dispatchers.IO) { db.history().recordVisit(url, title, System.currentTimeMillis()) }
            }
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
            if (request.isForMainFrame) return null
            val url = request.url.toString()
            if (!url.startsWith("http")) return null
            val blocked = shield.nativeBlock(url, guessType(request), tab.pageUrl) ?: return null
            return WebResourceResponse("text/plain", "utf-8", 403, "Blocked by Loxry Shield", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                .also { if (blocked.isEmpty()) Log.v(TAG, "blocked") }
        }

        @SuppressLint("WebViewClientOnReceivedSslError")
        override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
            // Never proceed on certificate errors.
            handler.cancel()
            if (error.url == view.url || error.url == tab.pageUrl) {
                showError(view, error.url, "Connection not secure",
                    "Loxry blocked this page because its security certificate could not be verified. Someone could be trying to intercept your connection. Loxry does not allow bypassing certificate errors.",
                    "SSL error ${error.primaryError}", retry = false)
            }
        }

        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
            if (!request.isForMainFrame) return
            val url = request.url.toString()
            val (title, body) = when (error.errorCode) {
                ERROR_HOST_LOOKUP -> "Site can't be found" to "The server address could not be resolved. Check the address or your connection."
                ERROR_CONNECT -> if (url.startsWith("https://") && httpsOnly(tab)) "Secure version not available" to "HTTPS-Only Mode is on and this site doesn't seem to support a secure connection. You can change HTTPS-Only Mode in Settings › Privacy & security."
                    else "Connection refused" to "The site refused the connection."
                ERROR_TIMEOUT -> "Connection timed out" to "The server took too long to respond."
                ERROR_FAILED_SSL_HANDSHAKE -> "Connection not secure" to "A secure connection to this site could not be established."
                ERROR_UNSAFE_RESOURCE -> "Dangerous site blocked" to "Safe Browsing reported this site as harmful."
                else -> "Page couldn't load" to (error.description?.toString() ?: "Something went wrong while loading this page.")
            }
            showError(view, url, title, body, "Error ${error.errorCode}", retry = error.errorCode != ERROR_FAILED_SSL_HANDSHAKE)
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            Log.w(TAG, "Renderer gone (crash=${detail.didCrash()}) for tab ${tab.id}")
            tabs.recoverChromium(tab, if (detail.didCrash()) "This tab's page crashed. Loxry restored it." else null)
            return true
        }
    }

    private fun showError(view: WebView, url: String, title: String, body: String, code: String, retry: Boolean) {
        view.loadDataWithBaseURL(url, ErrorPages.html(title, body, url, code, retry), "text/html", "utf-8", url)
    }

    private inner class Chrome(private val tab: Tab) : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            tab.progress = newProgress
            if (newProgress >= 100) tab.loading = false
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            val t = title.orEmpty()
            val url = view.url.orEmpty()
            tab.title = if (t == url || url.startsWith("data:")) tab.title.ifBlank { "" } else t
            if (!tab.isPrivate && t.isNotBlank() && UrlUtils.isHttp(url) && t != url) {
                scope.launch(Dispatchers.IO) { db.history().updateTitle(url, t) }
            }
        }

        override fun onReceivedIcon(view: WebView, icon: Bitmap) {
            tab.favicon = icon.asImageBitmap()
            if (!tab.isPrivate) Favicons.put(app, UrlUtils.host(view.url), icon)
        }

        override fun onShowCustomView(view: View, callback: CustomViewCallback) {
            tabs.showCustomView(tab, view) { callback.onCustomViewHidden() }
        }

        override fun onHideCustomView() {
            tabs.hideCustomView()
        }

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            val s = settings()
            if (!isUserGesture && s.blockPopups && s.shieldEnabled) {
                tab.popupsBlocked++
                shield.recordPopupBlocked()
                tabs.emit(UiEvent.Message("Pop-up blocked"))
                return false
            }
            val child = tabs.newTab(null, tab.isPrivate, select = true, parent = tab, open = false, engine = EngineType.CHROMIUM)
            val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false
            transport.webView = child.webView
            resultMsg.sendToTarget()
            child.showHome = false
            return true
        }

        override fun onCloseWindow(window: WebView) {
            tabs.close(tab, remember = false)
        }

        override fun onPermissionRequest(request: WebPermissionRequest) {
            val wanted = buildList {
                if (WebPermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources) add(Manifest.permission.CAMERA)
                if (WebPermissionRequest.RESOURCE_AUDIO_CAPTURE in request.resources) {
                    add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.MODIFY_AUDIO_SETTINGS)
                }
            }
            val origin = request.origin?.host ?: UrlUtils.host(tab.url)
            val enqueue = { permissions.queue.add(PermissionRequest.WebMedia(tab, origin, request)) }
            if (wanted.isEmpty()) {
                enqueue(); return
            }
            val requester = permissions.androidPermissionRequester
            if (requester == null) request.deny()
            else requester(wanted.toTypedArray()) { granted -> if (granted) enqueue() else request.deny() }
        }

        override fun onGeolocationPermissionsShowPrompt(origin: String, callback: GeolocationPermissions.Callback) {
            val requester = permissions.androidPermissionRequester
            if (requester == null) {
                callback.invoke(origin, false, false); return
            }
            requester(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) { granted ->
                if (granted) permissions.queue.add(PermissionRequest.WebGeo(tab, origin, callback)) else callback.invoke(origin, false, false)
            }
        }

        override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
            prompts.enqueue(PromptRequest.Js(tab, PromptRequest.Js.Kind.ALERT, message, null, result)); return true
        }

        override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean {
            prompts.enqueue(PromptRequest.Js(tab, PromptRequest.Js.Kind.CONFIRM, message, null, result)); return true
        }

        override fun onJsPrompt(view: WebView, url: String, message: String, defaultValue: String?, result: JsPromptResult): Boolean {
            prompts.enqueue(PromptRequest.Js(tab, PromptRequest.Js.Kind.PROMPT, message, defaultValue, result)); return true
        }

        override fun onJsBeforeUnload(view: WebView, url: String, message: String, result: JsResult): Boolean {
            prompts.enqueue(PromptRequest.Js(tab, PromptRequest.Js.Kind.BEFORE_UNLOAD, message, null, result)); return true
        }

        override fun onShowFileChooser(webView: WebView, filePathCallback: ValueCallback<Array<android.net.Uri>>, params: FileChooserParams): Boolean {
            val picker = prompts.filePicker ?: return false
            val mimes = params.acceptTypes.orEmpty().flatMap { it.split(',') }.map { it.trim() }
                .map { if (it.startsWith(".")) android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(it.drop(1)) ?: "*/*" else it }
                .filter { it.isNotBlank() }.distinct().toTypedArray().ifEmpty { arrayOf("*/*") }
            picker(mimes, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE) { uris ->
                filePathCallback.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
            }
            return true
        }

        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean = true

        override fun getDefaultVideoPoster(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    }

    companion object {
        private const val TAG = "ChromiumEngine"
        const val PRIVATE_PROFILE = "loxry-private"

        private val IMAGE_EXT = Regex("\\.(png|jpe?g|gif|webp|avif|svg|ico|bmp)$")
        private val FONT_EXT = Regex("\\.(woff2?|ttf|otf|eot)$")
        private val MEDIA_EXT = Regex("\\.(mp4|webm|m3u8|mp3|m4a|ogg|ts)$")

        /** WebView doesn't report resource types; infer them from the URL and Accept header. */
        fun guessType(request: WebResourceRequest): Int {
            val path = request.url.path?.lowercase().orEmpty()
            val accept = request.requestHeaders.entries.firstOrNull { it.key.equals("Accept", true) }?.value.orEmpty()
            return when {
                path.endsWith(".js") || path.endsWith(".mjs") -> FilterEngine.SCRIPT
                path.endsWith(".css") || accept.startsWith("text/css") -> FilterEngine.STYLESHEET
                accept.startsWith("image/") || IMAGE_EXT.containsMatchIn(path) -> FilterEngine.IMAGE
                FONT_EXT.containsMatchIn(path) -> FilterEngine.FONT
                MEDIA_EXT.containsMatchIn(path) -> FilterEngine.MEDIA
                accept.contains("text/html") -> FilterEngine.SUBDOCUMENT
                else -> FilterEngine.XHR or FilterEngine.OTHER or FilterEngine.PING
            }
        }
    }
}
