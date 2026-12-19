package com.loxry.browser.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.scale
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.EngineType
import com.loxry.browser.data.db.ClosedTab
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.data.db.SavedTab
import com.loxry.browser.data.db.SiteSetting
import com.loxry.browser.downloads.DownloadController
import com.loxry.browser.extensions.ExtensionManager
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.shield.ShieldManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.ContentDelegate
import org.mozilla.geckoview.GeckoSession.HistoryDelegate
import org.mozilla.geckoview.GeckoSession.NavigationDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.ProgressDelegate
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.MediaSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse
import java.io.File
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

sealed interface UiEvent {
    data class Message(val text: String, val actionLabel: String? = null, val action: (() -> Unit)? = null) : UiEvent
    data class OpenExternal(val uri: String) : UiEvent
}

data class ContextMenuRequest(val tab: Tab, val linkUri: String?, val srcUri: String?, val title: String?)

class TabManager(
    private val context: Context,
    private val runtime: GeckoRuntime,
    private val db: LoxryDatabase,
    private val settings: () -> BrowserSettings,
    private val shield: ShieldManager,
    private val downloads: DownloadController,
    private val prompts: PromptController,
    private val permissions: PermissionController,
    private val extensions: ExtensionManager,
    private val chromium: ChromiumEngine,
    private val scope: CoroutineScope,
) {
    val tabs = mutableStateListOf<Tab>()
    var selectedId by mutableStateOf<String?>(null)
        private set
    val selected: Tab? get() = tabs.firstOrNull { it.id == selectedId }

    var ready by mutableStateOf(false)
        private set
    var fullscreen by mutableStateOf(false)
        private set
    var mediaFullscreen by mutableStateOf(false)
        private set
    var contextMenu by mutableStateOf<ContextMenuRequest?>(null)

    /** Chromium fullscreen video view (WebChromeClient.onShowCustomView). */
    var customView by mutableStateOf<android.view.View?>(null)
        private set
    private var customViewHidden: (() -> Unit)? = null

    /** Hide the toolbars while scrolling down a page (setting). */
    var barsHidden by mutableStateOf(false)
        private set

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<UiEvent> = _events

    val recentlyClosed = db.tabs().recentlyClosed()

    /** host -> desktop mode preference, mirrored from Room for synchronous access in onLoadRequest. */
    private val siteDesktop = ConcurrentHashMap<String, Boolean>()
    private val thumbDir = File(context.cacheDir, "thumbs").apply { mkdirs() }
    private var persistJob: Job? = null

    init {
        scope.launch {
            db.siteSettings().all().collect { list ->
                siteDesktop.clear()
                list.forEach { siteDesktop[it.host] = it.desktopMode }
            }
        }
        shield.onFilterBlocked = { pageHost, count ->
            val target = selected?.takeIf { it.host == pageHost } ?: tabs.firstOrNull { it.host == pageHost }
            target?.let { it.filterBlocked += count }
        }
        shield.onCoreReady = { core -> tabs.forEach { t -> t.session?.let { attachCore(t, it, core) } } }
        extensions.onExtensionsChanged = { tabs.forEach { t -> t.session?.let { attachExtensions(t, it) } } }
        extensions.newTabFromExtension = { url, active ->
            val t = newTab(url = null, private = false, select = active, open = false, engine = EngineType.GECKO)
            if (url != null) t.url = url
            t.session
        }
        extensions.openUrlInNewTab = { url -> newTab(url, private = false, engine = EngineType.GECKO) }
        chromium.tabs = this
        // Background tab suspension: discard idle background sessions, keeping their state for restore.
        scope.launch {
            while (true) {
                delay(60_000)
                if (settings().suspendBackgroundTabs) {
                    val cutoff = System.currentTimeMillis() - SUSPEND_AFTER_MS
                    tabs.filter { it.id != selectedId && it.isLive && it.lastActive < cutoff }.forEach { discard(it) }
                }
            }
        }
    }

    fun emit(e: UiEvent) {
        _events.tryEmit(e)
    }

    // ---------------------------------------------------------------- lifecycle

    suspend fun restore() {
        val saved = withContext(Dispatchers.IO) { db.tabs().all() }
        if (settings().restoreTabs && saved.isNotEmpty()) {
            saved.forEach { s ->
                val engine = runCatching { EngineType.valueOf(s.engine) }.getOrDefault(EngineType.GECKO)
                val tab = Tab(s.id, false, engine, s.url, s.title, s.sessionState, s.groupName)
                tab.lastActive = s.lastActive
                tab.desktopMode = siteDesktopFor(s.url)
                tabs.add(tab)
                loadThumbnail(tab)
            }
            val sel = saved.firstOrNull { it.selected }?.id ?: saved.last().id
            select(tabs.first { it.id == sel })
        } else {
            withContext(Dispatchers.IO) { db.tabs().clear() }
            newTab(null, private = false)
        }
        ready = true
    }

    /** Engine for new tabs: the user's choice, except private Chromium tabs need WebView profile support. */
    fun defaultEngine(private: Boolean): EngineType {
        val e = settings().engine
        return if (e == EngineType.CHROMIUM && private && !chromium.privateProfileSupported) EngineType.GECKO else e
    }

    fun newTab(
        url: String?,
        private: Boolean,
        select: Boolean = true,
        parent: Tab? = null,
        open: Boolean = true,
        engine: EngineType = parent?.engine?.takeIf { !(it == EngineType.CHROMIUM && private && !chromium.privateProfileSupported) } ?: defaultEngine(private),
    ): Tab {
        val tab = Tab(UUID.randomUUID().toString(), private, engine, url.orEmpty(), "", null, parent?.groupName, parent?.id)
        tab.desktopMode = if (url != null) siteDesktopFor(url) else settings().desktopModeDefault
        val index = if (parent != null) tabs.indexOf(parent) + 1 else tabs.size
        tabs.add(index.coerceIn(0, tabs.size), tab)
        if (tab.isChromium) {
            chromium.create(tab)
            if (!url.isNullOrBlank()) {
                tab.showHome = false
                chromium.load(tab, url)
            }
            if (select) select(tab)
            schedulePersist()
            return tab
        }
        val session = createSession(tab)
        tab.session = session
        if (open) {
            session.open(runtime)
            if (!url.isNullOrBlank()) {
                tab.showHome = false
                session.loadUri(url)
            }
            attachAll(tab, session)
        } else {
            attachWhenOpen(tab, session)
        }
        if (select) select(tab)
        schedulePersist()
        return tab
    }

    /** GeckoView opens sessions we hand back from onNewSession/onNewTab; hook delegates once that happened. */
    private fun attachWhenOpen(tab: Tab, session: GeckoSession) {
        scope.launch {
            repeat(100) {
                if (session.isOpen) {
                    attachAll(tab, session)
                    if (tab.id == selectedId) {
                        session.setActive(true)
                        runtime.webExtensionController.setTabActive(session, true)
                    }
                    return@launch
                }
                delay(20)
            }
        }
    }

    /** Makes sure the tab has a live engine instance (restoring discarded or restored tabs lazily). */
    fun ensureLive(tab: Tab) {
        if (!tab.isChromium) {
            ensureSession(tab); return
        }
        if (tab.webView != null) return
        chromium.create(tab)
        if (tab.url.isNotBlank()) chromium.load(tab, tab.url)
    }

    /** Gecko tabs: makes sure the tab has an open GeckoSession. */
    fun ensureSession(tab: Tab): GeckoSession {
        tab.session?.let { return it }
        val session = createSession(tab)
        tab.session = session
        session.open(runtime)
        attachAll(tab, session)
        val state = tab.sessionState
        var restored = false
        if (!state.isNullOrBlank()) {
            runCatching { GeckoSession.SessionState.fromString(state) }.getOrNull()?.let {
                session.restoreState(it)
                restored = true
            }
        }
        if (!restored && tab.url.isNotBlank()) session.loadUri(tab.url)
        return session
    }

    fun select(tab: Tab) {
        val previous = selected
        if (previous != null && previous !== tab) {
            previous.lastActive = System.currentTimeMillis()
            previous.session?.let {
                it.setActive(false)
                runtime.webExtensionController.setTabActive(it, false)
            }
            previous.webView?.onPause()
        }
        selectedId = tab.id
        tab.lastActive = System.currentTimeMillis()
        barsHidden = false
        if (tab.isChromium) {
            ensureLive(tab)
            tab.webView?.onResume()
        } else {
            // A session handed to GeckoView (onNewSession/onNewTab) is opened by the engine itself.
            val session = tab.session ?: ensureSession(tab)
            if (session.isOpen) {
                session.setActive(true)
                runtime.webExtensionController.setTabActive(session, true)
            }
        }
        fullscreen = false
        schedulePersist()
    }

    fun close(tab: Tab, remember: Boolean = true) {
        val index = tabs.indexOf(tab)
        if (index < 0) return
        if (remember && !tab.isPrivate && tab.url.isNotBlank()) {
            val closed = ClosedTab(url = tab.url, title = tab.displayTitle, sessionState = if (tab.isChromium) "chromium:" else tab.sessionState, closedAt = System.currentTimeMillis())
            scope.launch(Dispatchers.IO) {
                db.tabs().insertClosed(closed)
                db.tabs().trimClosed()
            }
        }
        prompts.dismissAllFor(tab)
        permissions.dismissAllFor(tab)
        if (customView != null && selectedId == tab.id) hideCustomView()
        tab.session?.close()
        tab.session = null
        tabs.removeAt(index)
        chromium.destroy(tab)
        File(thumbDir, "${tab.id}.jpg").delete()
        if (selectedId == tab.id) {
            val sameMode = tabs.filter { it.isPrivate == tab.isPrivate }
            val next = tabs.firstOrNull { it.id == tab.parentId && it.isPrivate == tab.isPrivate }
                ?: sameMode.getOrNull((sameMode.indexOfFirst { tabs.indexOf(it) >= index }).takeIf { it >= 0 } ?: (sameMode.size - 1))
                ?: tabs.lastOrNull()
            if (next != null) select(next) else {
                selectedId = null
                newTab(null, private = false)
            }
        }
        schedulePersist()
    }

    fun closeAll(private: Boolean) {
        tabs.filter { it.isPrivate == private }.forEach { close(it, remember = !private) }
    }

    fun reopen(closed: ClosedTab) {
        val engine = if (closed.sessionState?.startsWith("chromium:") == true) EngineType.CHROMIUM else defaultEngine(false)
        val state = closed.sessionState?.takeUnless { it.startsWith("chromium:") }
        val tab = Tab(UUID.randomUUID().toString(), false, engine, closed.url, closed.title, if (engine == EngineType.GECKO) state else null, null)
        tabs.add(tab)
        select(tab)
        scope.launch(Dispatchers.IO) { db.tabs().deleteClosed(closed.id) }
    }

    fun load(tab: Tab, url: String) {
        if (url.isBlank()) return
        tab.showHome = false
        tab.url = url
        val wantDesktop = siteDesktopFor(url)
        if (wantDesktop != tab.desktopMode) applyDesktopMode(tab, wantDesktop, reload = false)
        if (tab.isChromium) {
            ensureLive(tab)
            chromium.load(tab, url)
        } else ensureSession(tab).loadUri(url)
    }

    // ---------------------------------------------------------------- engine-neutral navigation

    fun goBack(tab: Tab) { tab.session?.goBack(); tab.webView?.goBack() }
    fun goForward(tab: Tab) { tab.session?.goForward(); tab.webView?.goForward() }
    fun reload(tab: Tab) { tab.session?.reload(); tab.webView?.reload() }
    fun stop(tab: Tab) { tab.session?.stop(); tab.webView?.stopLoading() }

    fun find(tab: Tab, text: String, backwards: Boolean, newSearch: Boolean) {
        if (tab.isChromium) {
            val wv = tab.webView ?: return
            if (text.isEmpty()) { wv.clearMatches(); tab.findCurrent = 0; tab.findTotal = 0; return }
            if (newSearch) wv.findAllAsync(text) else wv.findNext(!backwards)
            return
        }
        val finder = tab.session?.finder ?: return
        if (text.isEmpty()) { finder.clear(); tab.findCurrent = 0; tab.findTotal = 0; return }
        finder.setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL)
        finder.find(text, if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else 0).accept({ r ->
            if (r != null) { tab.findCurrent = r.current; tab.findTotal = r.total }
        }, { })
    }

    fun clearFind(tab: Tab) {
        tab.session?.finder?.clear()
        tab.webView?.clearMatches()
        tab.findCurrent = 0; tab.findTotal = 0
    }

    /** Re-opens the tab's page in the other engine (keeps position in the tab strip). */
    fun switchEngine(tab: Tab, engine: EngineType): Tab {
        if (tab.engine == engine) return tab
        if (engine == EngineType.CHROMIUM && tab.isPrivate && !chromium.privateProfileSupported) {
            emit(UiEvent.Message("Private Chromium tabs need a newer Android System WebView")); return tab
        }
        val index = tabs.indexOf(tab)
        val wasSelected = tab.id == selectedId
        val replacement = Tab(UUID.randomUUID().toString(), tab.isPrivate, engine, tab.url, tab.title, null, tab.groupName, tab.parentId)
        replacement.desktopMode = tab.desktopMode
        replacement.thumbnail = tab.thumbnail
        replacement.showHome = tab.showHome
        tabs.add(index + 1, replacement)
        if (wasSelected) select(replacement)
        close(tab, remember = false)
        schedulePersist()
        return replacement
    }

    /** Moves every open tab to [engine] (used when the default engine changes). */
    fun convertAll(engine: EngineType) {
        tabs.filter { it.engine != engine }.toList().forEach { switchEngine(it, engine) }
    }

    fun onSettingsChanged(s: BrowserSettings) {
        tabs.forEach { t -> t.webView?.let { chromium.applySettings(it, t, s) } }
        if (!s.hideBarsOnScroll) barsHidden = false
    }

    fun onPageScrolled(tab: Tab, dy: Int, y: Int) {
        if (tab.id != selectedId || !settings().hideBarsOnScroll) return
        if (y < 40 || dy < -14) barsHidden = false
        else if (dy > 14 && y > 160) barsHidden = true
    }

    fun showBars() { barsHidden = false }

    fun showCustomView(tab: Tab, view: android.view.View, onHidden: () -> Unit) {
        if (tab.id != selectedId) { onHidden(); return }
        customViewHidden?.invoke()
        customView = view
        customViewHidden = onHidden
        fullscreen = true
        mediaFullscreen = true
    }

    fun hideCustomView() {
        val cb = customViewHidden
        customViewHidden = null
        customView = null
        fullscreen = false
        mediaFullscreen = false
        cb?.invoke()
    }

    fun exitFullscreen(tab: Tab) {
        if (customView != null) hideCustomView() else tab.session?.exitFullScreen()
    }

    fun recoverChromium(tab: Tab, message: String?) {
        chromium.destroy(tab)
        if (tab.id == selectedId) {
            ensureLive(tab)
            val id = tab.id
            selectedId = null
            selectedId = id
        }
        message?.let { emit(UiEvent.Message(it)) }
    }

    fun goHome(tab: Tab) {
        tab.showHome = true
    }

    fun setDesktopMode(tab: Tab, enabled: Boolean) {
        applyDesktopMode(tab, enabled, reload = true)
        val host = tab.host
        if (host.isNotBlank() && !tab.isPrivate) {
            siteDesktop[host] = enabled
            scope.launch(Dispatchers.IO) {
                val cur = db.siteSettings().get(host) ?: SiteSetting(host)
                db.siteSettings().upsert(cur.copy(desktopMode = enabled))
            }
        }
    }

    private fun applyDesktopMode(tab: Tab, enabled: Boolean, reload: Boolean) {
        tab.desktopMode = enabled
        tab.webView?.let { wv ->
            wv.settings.userAgentString = if (enabled) chromium.desktopUa else chromium.mobileUa
            if (reload) wv.reload()
            return
        }
        tab.session?.settings?.let {
            it.setUserAgentMode(if (enabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            it.setViewportMode(if (enabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
        }
        if (reload) tab.session?.reload()
    }

    private fun siteDesktopFor(url: String): Boolean =
        siteDesktop[UrlUtils.host(url)] ?: settings().desktopModeDefault

    fun moveToGroup(tab: Tab, group: String?) {
        tab.groupName = group?.trim()?.takeIf { it.isNotEmpty() }
        schedulePersist()
    }

    fun discard(tab: Tab) {
        if (tab.id == selectedId) return
        if (tab.isChromium) {
            if (tab.webView == null || tab.isPrivate) return
            chromium.destroy(tab)
            return
        }
        val s = tab.session ?: return
        s.close()
        tab.session = null
        tab.contentPort = null
    }

    fun discardAllBackground() {
        tabs.filter { it.id != selectedId }.forEach { discard(it) }
    }

    fun toggleReader(tab: Tab, dark: Boolean) {
        if (tab.isChromium) {
            chromium.toggleReader(tab, dark); return
        }
        val port = tab.contentPort ?: return
        port.postMessage(JSONObject().put("type", "reader").put("on", !tab.readerActive).put("dark", dark))
    }

    // ---------------------------------------------------------------- thumbnails & persistence

    fun setThumbnail(tab: Tab, bitmap: Bitmap) {
        val w = 420
        val scaled = if (bitmap.width > w) bitmap.scale(w, (bitmap.height * w.toFloat() / bitmap.width).toInt().coerceAtLeast(1)) else bitmap
        tab.thumbnail = scaled.asImageBitmap()
        if (!tab.isPrivate) scope.launch(Dispatchers.IO) {
            runCatching {
                File(thumbDir, "${tab.id}.jpg").outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 78, it) }
            }
        }
    }

    private fun loadThumbnail(tab: Tab) {
        scope.launch(Dispatchers.IO) {
            val f = File(thumbDir, "${tab.id}.jpg")
            if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { bmp ->
                withContext(Dispatchers.Main) { tab.thumbnail = bmp.asImageBitmap() }
            }
        }
    }

    fun schedulePersist() {
        persistJob?.cancel()
        persistJob = scope.launch {
            delay(700)
            persistNow()
        }
    }

    suspend fun persistNow() {
        val list = tabs.filter { !it.isPrivate }.mapIndexed { i, t ->
            SavedTab(t.id, t.url, t.title, if (t.isChromium) null else t.sessionState, i, t.id == selectedId, t.groupName, t.lastActive, t.engine.name)
        }
        withContext(Dispatchers.IO) { db.tabs().replaceAll(list) }
    }

    // ---------------------------------------------------------------- sessions & delegates

    private fun createSession(tab: Tab): GeckoSession {
        val s = GeckoSessionSettings.Builder()
            .usePrivateMode(tab.isPrivate)
            .useTrackingProtection(true)
            .suspendMediaWhenInactive(false)
            .userAgentMode(if (tab.desktopMode) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP else GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
            .viewportMode(if (tab.desktopMode) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP else GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
            .build()
        val session = GeckoSession(s)
        session.navigationDelegate = navigationDelegate(tab)
        session.progressDelegate = progressDelegate(tab)
        session.contentDelegate = contentDelegate(tab)
        session.historyDelegate = historyDelegate(tab)
        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(session: GeckoSession, event: ContentBlocking.BlockEvent) {
                tab.trackersBlocked++
                shield.recordEtpBlock(event)
            }
        }
        session.permissionDelegate = permissions.delegateFor(tab)
        session.promptDelegate = prompts.delegateFor(
            tab,
            popupsBlocked = { settings().blockPopups && settings().shieldEnabled },
            onPopupBlocked = { target ->
                tab.popupsBlocked++
                shield.recordPopupBlocked()
                emit(UiEvent.Message("Pop-up blocked", if (target.isNullOrBlank()) null else "Open") {
                    if (!target.isNullOrBlank()) newTab(target, tab.isPrivate, parent = tab)
                })
            },
        )
        session.mediaSessionDelegate = object : MediaSession.Delegate {
            override fun onFullscreen(session: GeckoSession, mediaSession: MediaSession, enabled: Boolean, meta: MediaSession.ElementMetadata?) {
                if (tab.id == selectedId) mediaFullscreen = enabled
            }
        }
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                val dy = scrollY - tab.scrollY
                tab.scrollY = scrollY
                onPageScrolled(tab, dy, scrollY)
            }
        }
        return session
    }

    private fun attachAll(tab: Tab, session: GeckoSession) {
        shield.core?.let { attachCore(tab, session, it) }
        attachExtensions(tab, session)
    }

    private fun attachCore(tab: Tab, session: GeckoSession, core: WebExtension) {
        session.webExtensionController.setMessageDelegate(core, object : WebExtension.MessageDelegate {
            override fun onConnect(port: WebExtension.Port) {
                tab.contentPort = port
                port.setDelegate(object : WebExtension.PortDelegate {
                    override fun onPortMessage(message: Any, port: WebExtension.Port) {
                        val json = message as? JSONObject ?: return
                        when (json.optString("type")) {
                            "readerable" -> tab.readerable = json.optBoolean("value")
                            "reader" -> tab.readerActive = json.optBoolean("active")
                        }
                    }

                    override fun onDisconnect(port: WebExtension.Port) {
                        if (tab.contentPort === port) {
                            tab.contentPort = null
                            tab.readerable = false
                            tab.readerActive = false
                        }
                    }
                })
            }
        }, "loxry")
    }

    private fun attachExtensions(tab: Tab, session: GeckoSession) {
        extensions.extensions.forEach { ext ->
            session.webExtensionController.setTabDelegate(ext, object : WebExtension.SessionTabDelegate {
                override fun onCloseTab(source: WebExtension?, session: GeckoSession): GeckoResult<AllowOrDeny> {
                    close(tab)
                    return GeckoResult.allow()
                }

                override fun onUpdateTab(extension: WebExtension, session: GeckoSession, details: WebExtension.UpdateTabDetails): GeckoResult<AllowOrDeny> {
                    if (details.active == true) select(tab)
                    return GeckoResult.allow()
                }
            })
        }
    }

    private fun navigationDelegate(tab: Tab) = object : NavigationDelegate {
        override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<ContentPermission>, hasUserGesture: Boolean) {
            val u = url.orEmpty()
            if (UrlUtils.host(u) != tab.host) {
                tab.trackersBlocked = 0
                tab.filterBlocked = 0
                tab.popupsBlocked = 0
            }
            if (u.isNotBlank() && u != "about:blank") {
                tab.url = u
                tab.pageUrl = u
                tab.showHome = false
            }
            tab.permissions = perms.toList()
            tab.readerActive = false
        }

        override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
            tab.canGoBack = canGoBack
        }

        override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
            tab.canGoForward = canGoForward
        }

        override fun onLoadRequest(session: GeckoSession, request: NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny> {
            val scheme = request.uri.substringBefore(':', "").lowercase()
            if (scheme in INTERNAL_SCHEMES) {
                if (request.target == NavigationDelegate.TARGET_WINDOW_CURRENT && UrlUtils.isHttp(request.uri)) {
                    val want = siteDesktopFor(request.uri)
                    if (want != tab.desktopMode) applyDesktopMode(tab, want, reload = false)
                }
                return GeckoResult.allow()
            }
            // Only hand links to other apps when the user actually tapped something.
            if (request.hasUserGesture || request.isDirectNavigation) emit(UiEvent.OpenExternal(request.uri))
            return GeckoResult.deny()
        }

        override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession> {
            val child = newTab(url = null, private = tab.isPrivate, select = true, parent = tab, open = false, engine = EngineType.GECKO)
            child.url = uri
            child.showHome = false
            return GeckoResult.fromValue(child.session)
        }

        override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String> =
            GeckoResult.fromValue(ErrorPages.create(uri, error))
    }

    private fun progressDelegate(tab: Tab) = object : ProgressDelegate {
        override fun onPageStart(session: GeckoSession, url: String) {
            tab.loading = true
            tab.progress = 5
            tab.readerable = false
        }

        override fun onPageStop(session: GeckoSession, success: Boolean) {
            tab.loading = false
            tab.progress = 100
        }

        override fun onProgressChange(session: GeckoSession, progress: Int) {
            tab.progress = progress
        }

        override fun onSecurityChange(session: GeckoSession, info: ProgressDelegate.SecurityInformation) {
            val cert: X509Certificate? = info.certificate
            tab.security = SecurityInfo(
                secure = info.isSecure,
                host = info.host ?: "",
                issuer = cert?.issuerX500Principal?.name?.let(::commonName),
                subject = cert?.subjectX500Principal?.name?.let(::commonName),
                validUntil = cert?.notAfter?.time,
                mixedContentLoaded = info.mixedModeActive == ProgressDelegate.SecurityInformation.CONTENT_LOADED ||
                    info.mixedModePassive == ProgressDelegate.SecurityInformation.CONTENT_LOADED,
                isException = info.isException,
            )
        }

        override fun onSessionStateChange(session: GeckoSession, sessionState: GeckoSession.SessionState) {
            tab.sessionState = sessionState.toString()
            if (!tab.isPrivate) schedulePersist()
        }
    }

    private fun contentDelegate(tab: Tab) = object : ContentDelegate {
        override fun onTitleChange(session: GeckoSession, title: String?) {
            tab.title = title.orEmpty()
            val url = tab.url
            if (!tab.isPrivate && !title.isNullOrBlank() && UrlUtils.isHttp(url)) {
                scope.launch(Dispatchers.IO) { db.history().updateTitle(url, title) }
            }
        }

        override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
            if (tab.id == selectedId) fullscreen = fullScreen
        }

        override fun onCloseRequest(session: GeckoSession) {
            close(tab, remember = false)
        }

        override fun onContextMenu(session: GeckoSession, screenX: Int, screenY: Int, element: ContentDelegate.ContextElement) {
            if (element.linkUri != null || element.srcUri != null) contextMenu = ContextMenuRequest(tab, element.linkUri, element.srcUri, element.title)
        }

        override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
            val type = response.headers.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value.orEmpty()
            if (type.startsWith("application/x-xpinstall") || response.uri.substringBefore('?').endsWith(".xpi")) {
                runCatching { response.body?.close() }
                extensions.install(response.uri)
                return
            }
            downloads.onExternalResponse(response, tab.isPrivate)
        }

        override fun onCrash(session: GeckoSession) = recover(tab, "This tab's content process crashed. Loxry restored it.")
        override fun onKill(session: GeckoSession) = recover(tab, null)
    }

    private fun recover(tab: Tab, message: String?) {
        Log.w(TAG, "Recovering tab ${tab.id}")
        tab.session?.close()
        tab.session = null
        tab.contentPort = null
        if (tab.id == selectedId) {
            ensureSession(tab)
            val id = tab.id
            selectedId = null
            selectedId = id // forces the GeckoView host to rebind the new session
        }
        message?.let { emit(UiEvent.Message(it)) }
    }

    private fun historyDelegate(tab: Tab) = object : HistoryDelegate {
        override fun onVisited(session: GeckoSession, url: String, lastVisitedURL: String?, flags: Int): GeckoResult<Boolean> {
            val skip = tab.isPrivate || !UrlUtils.isHttp(url) ||
                (flags and HistoryDelegate.VISIT_TOP_LEVEL) == 0 ||
                (flags and HistoryDelegate.VISIT_UNRECOVERABLE_ERROR) != 0 ||
                (flags and (HistoryDelegate.VISIT_REDIRECT_SOURCE or HistoryDelegate.VISIT_REDIRECT_SOURCE_PERMANENT)) != 0
            if (skip) return GeckoResult.fromValue(false)
            scope.launch(Dispatchers.IO) { db.history().recordVisit(url, "", System.currentTimeMillis()) }
            return GeckoResult.fromValue(true)
        }

        override fun getVisited(session: GeckoSession, urls: Array<out String>): GeckoResult<BooleanArray> {
            val result = GeckoResult<BooleanArray>()
            val list = urls.toList()
            scope.launch(Dispatchers.IO) {
                val known = HashSet<String>()
                list.chunked(400).forEach { known.addAll(db.history().existing(it)) }
                result.complete(BooleanArray(list.size) { list[it] in known })
            }
            return result
        }
    }

    private fun commonName(dn: String): String =
        dn.split(',').map { it.trim() }.firstOrNull { it.startsWith("CN=") }?.removePrefix("CN=")
            ?: dn.split(',').map { it.trim() }.firstOrNull { it.startsWith("O=") }?.removePrefix("O=")
            ?: dn

    companion object {
        private const val TAG = "TabManager"
        private const val SUSPEND_AFTER_MS = 10 * 60_000L
        val INTERNAL_SCHEMES = setOf("http", "https", "about", "data", "blob", "file", "resource", "moz-extension", "view-source", "javascript", "chrome")
    }
}
