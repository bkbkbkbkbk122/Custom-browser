package com.loxry.browser.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.loxry.browser.LoxryApp
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.db.Bookmark
import com.loxry.browser.data.db.BookmarkFolder
import com.loxry.browser.data.db.Shortcut
import com.loxry.browser.engine.Tab
import com.loxry.browser.search.SearchEngines
import com.loxry.browser.search.Suggestion
import com.loxry.browser.search.UrlUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.GeckoView

enum class Screen { BROWSER, TABS, HISTORY, BOOKMARKS, DOWNLOADS, SHIELD, EXTENSIONS, SETTINGS }

enum class SettingsPage(val title: String) {
    ROOT("Settings"), ENGINE("Browser engine"), APPEARANCE("Appearance"), HOMEPAGE("Homepage"), SEARCH("Search engines"),
    PRIVACY("Privacy & security"), DOWNLOADS("Downloads"), ACCESSIBILITY("Accessibility"), TABS("Tab management"),
    PERMISSIONS("Website permissions"), ADVANCED("Advanced"), DATA("Browsing data"), ABOUT("About Loxry"), LICENSES("Open-source licenses"),
}

class BrowserViewModel(app: Application) : AndroidViewModel(app) {
    val c = (app as LoxryApp).container
    val tabs = c.tabs

    val settings: StateFlow<BrowserSettings> = c.settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, c.engine.current)
    val shortcuts = c.db.shortcuts().all().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val topSites = c.db.history().top(12).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val history = c.db.history().recent(1000).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val bookmarks = c.db.bookmarks().all().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val folders = c.db.bookmarks().folders().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val downloads = c.db.downloads().all().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val recentlyClosed = tabs.recentlyClosed.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val shieldTotals = c.shield.totals.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val siteSettings = c.db.siteSettings().all().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    var screen by mutableStateOf(Screen.BROWSER)
    var settingsPage by mutableStateOf(SettingsPage.ROOT)
    var showMenu by mutableStateOf(false)
    var showSiteInfo by mutableStateOf(false)
    var showShields by mutableStateOf(false)
    var editing by mutableStateOf(false)
    var findInPage by mutableStateOf(false)
    var immersive by mutableStateOf(false)
    var showTabsPrivate by mutableStateOf(false)
    var privateUnlocked by mutableStateOf(false)
    var appLocked by mutableStateOf(false)
    var query by mutableStateOf("")
    var suggestions by mutableStateOf<List<Suggestion>>(emptyList())
    private var suggestJob: Job? = null

    /** The single GeckoView instance and the WebView container; set by the host composable. */
    var geckoView: GeckoView? = null
    var webContainer: android.widget.FrameLayout? = null

    val shieldToday = c.shield.daily(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date()))
        .map { list -> list.sumOf { it.total } }.stateIn(viewModelScope, SharingStarted.Lazily, 0L)

    // ---- Homepage wallpapers
    private val wallpaperOverrides = androidx.compose.runtime.mutableStateMapOf<String, String>()
    var dailyCredit by mutableStateOf<String?>(null)
        private set
    private var dailyFile by mutableStateOf<String?>(null)

    fun wallpaperFor(tab: com.loxry.browser.engine.Tab?, s: BrowserSettings): String {
        tab?.id?.let { wallpaperOverrides[it] }?.let { return it }
        if (s.dailyPhoto) dailyFile?.let { return it }
        val pool = com.loxry.browser.ui.components.Wallpapers.map { it.id }.filter { it != "none" }
        return when (s.wallpaperRotation) {
            com.loxry.browser.data.WallpaperRotation.FIXED -> s.wallpaper
            com.loxry.browser.data.WallpaperRotation.DAILY -> pool[java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_YEAR) % pool.size]
            com.loxry.browser.data.WallpaperRotation.EVERY_TAB -> pool[Math.floorMod((tab?.id ?: "").hashCode(), pool.size)]
        }
    }

    fun shuffleWallpaper(tab: com.loxry.browser.engine.Tab?) {
        val current = wallpaperFor(tab, settings.value)
        val pool = com.loxry.browser.ui.components.Wallpapers.map { it.id }.filter { it != "none" && it != current }
        wallpaperOverrides[tab?.id ?: ""] = pool.random()
    }

    init {
        viewModelScope.launch {
            settings.map { it.dailyPhoto }.distinctUntilChanged().collect { on ->
                if (on) DailyPhoto.load(getApplication())?.let { (file, credit) -> dailyFile = file; dailyCredit = credit }
                else { dailyFile = null; dailyCredit = null }
            }
        }
    }

    /** Opens the page through Google's page translator (the URL is sent to Google). */
    fun translate(tab: com.loxry.browser.engine.Tab) {
        val lang = java.util.Locale.getDefault().language.ifBlank { "en" }
        val url = "https://translate.google.com/translate?sl=auto&tl=$lang&u=" + java.net.URLEncoder.encode(tab.url, "UTF-8")
        tabs.load(tab, url)
        tabs.emit(com.loxry.browser.engine.UiEvent.Message("Translating with Google Translate"))
    }

    /** Removes cookies and storage for the tab's site in the tab's engine. */
    fun clearSiteData(tab: com.loxry.browser.engine.Tab) {
        val host = tab.host
        val base = UrlUtils.baseDomain(host)
        if (tab.isChromium) {
            val wv = tab.webView
            val cm = if (wv != null) c.chromium.cookieManager(wv) else android.webkit.CookieManager.getInstance()
            listOf("https://$host", "http://$host", "https://$base").forEach { origin ->
                cm.getCookie(origin)?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.forEach { name ->
                    cm.setCookie(origin, "$name=; Max-Age=0; Path=/")
                    cm.setCookie(origin, "$name=; Max-Age=0; Path=/; Domain=.$base")
                }
                android.webkit.WebStorage.getInstance().deleteOrigin(origin)
            }
            cm.flush()
        } else {
            c.runtime.storageController.clearDataFromBaseDomain(base, org.mozilla.geckoview.StorageController.ClearFlags.ALL)
        }
        tabs.emit(com.loxry.browser.engine.UiEvent.Message("Cookies and site data cleared for $base"))
    }

    fun <T> set(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { c.settingsRepo.set(key, value) }
    }

    val engineDescriptor get() = settings.value.let { SearchEngines.resolve(it.searchEngine, it.customSearchName, it.customSearchUrl) }

    fun startEditing(prefill: String? = null) {
        val t = tabs.selected
        query = prefill ?: if (t == null || t.showHome) "" else t.url
        suggestions = emptyList()
        editing = true
    }

    fun onQueryChange(q: String) {
        query = q
        suggestJob?.cancel()
        suggestJob = viewModelScope.launch {
            delay(120)
            val local = c.suggestions.local(q)
            suggestions = local
            if (settings.value.searchSuggestions && q.isNotBlank() && tabs.selected?.isPrivate != true) {
                val remote = c.suggestions.remote(q, engineDescriptor)
                suggestions = remote + local
            }
        }
    }

    fun submit(input: String) {
        val url = UrlUtils.toLoadableUrl(input, engineDescriptor)
        editing = false
        if (url.isBlank()) return
        val tab = tabs.selected ?: tabs.newTab(null, private = false)
        tabs.load(tab, url)
    }

    fun openInNewTab(url: String, private: Boolean = tabs.selected?.isPrivate == true, background: Boolean = false) {
        captureCurrent()
        tabs.newTab(url, private, select = !background, parent = tabs.selected)
        screen = Screen.BROWSER
    }

    fun newTab(private: Boolean) {
        captureCurrent()
        tabs.newTab(null, private)
        screen = Screen.BROWSER
        editing = true
        query = ""
        suggestions = emptyList()
    }

    fun selectTab(tab: Tab) {
        captureCurrent()
        tabs.select(tab)
        screen = Screen.BROWSER
    }

    /** Captures a live preview of the visible page for the tab overview. */
    fun captureCurrent(then: (() -> Unit)? = null) {
        com.loxry.browser.ui.browser.captureVisible(this) { then?.invoke() }
    }

    fun openTabs() {
        showTabsPrivate = tabs.selected?.isPrivate == true
        captureCurrent { screen = Screen.TABS }
    }

    fun goBack(): Boolean {
        val tab = tabs.selected ?: return false
        if (tab.showHome) return false
        if (tab.canGoBack) {
            tabs.goBack(tab); return true
        }
        if (tab.parentId != null && tabs.tabs.any { it.id == tab.parentId }) {
            tabs.close(tab, remember = true); return true
        }
        tabs.goHome(tab)
        return true
    }

    fun toggleBookmark(tab: Tab, bookmarked: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            if (bookmarked) c.db.bookmarks().deleteByUrl(tab.url)
            else c.db.bookmarks().insert(Bookmark(url = tab.url, title = tab.displayTitle, folderId = null, createdAt = System.currentTimeMillis()))
        }
    }

    fun addBookmark(title: String, url: String, folderId: Long?) = viewModelScope.launch(Dispatchers.IO) {
        c.db.bookmarks().insert(Bookmark(url = url, title = title, folderId = folderId, createdAt = System.currentTimeMillis()))
    }

    fun updateBookmark(b: Bookmark, title: String, url: String, folderId: Long?) = viewModelScope.launch(Dispatchers.IO) {
        c.db.bookmarks().update(b.id, title, url, folderId)
    }

    fun deleteBookmark(b: Bookmark) = viewModelScope.launch(Dispatchers.IO) { c.db.bookmarks().delete(b.id) }
    fun addFolder(name: String) = viewModelScope.launch(Dispatchers.IO) { c.db.bookmarks().insertFolder(BookmarkFolder(name = name, createdAt = System.currentTimeMillis())) }
    fun deleteFolder(f: BookmarkFolder) = viewModelScope.launch(Dispatchers.IO) { c.db.bookmarks().deleteFolder(f.id) }

    fun addShortcut(title: String, url: String) = viewModelScope.launch(Dispatchers.IO) {
        val n = c.db.shortcuts().count()
        c.db.shortcuts().insert(Shortcut(title = title, url = url, position = n))
    }

    fun removeShortcut(s: Shortcut) = viewModelScope.launch(Dispatchers.IO) { c.db.shortcuts().delete(s.id) }
    fun deleteHistory(id: Long) = viewModelScope.launch(Dispatchers.IO) { c.db.history().delete(id) }
    fun deleteDownload(id: Long) = viewModelScope.launch(Dispatchers.IO) { c.db.downloads().delete(id) }

    /** Downloads a URL with the tab's engine networking (cookies included), via the download manager. */
    fun downloadUrl(url: String, tab: com.loxry.browser.engine.Tab) {
        val private = tab.isPrivate
        val wv = tab.webView
        if (tab.isChromium && wv != null) {
            c.downloads.onHttpDownload(url, wv.settings.userAgentString, null, null, -1, private, c.chromium.cookieManager(wv).getCookie(url))
            return
        }
        val executor = org.mozilla.geckoview.GeckoWebExecutor(c.runtime)
        val request = org.mozilla.geckoview.WebRequest(url)
        val result = if (private) executor.fetch(request, org.mozilla.geckoview.GeckoWebExecutor.FETCH_FLAGS_PRIVATE) else executor.fetch(request)
        result.accept({ response -> if (response != null) c.downloads.onExternalResponse(response, private) },
            { e -> tabs.emit(com.loxry.browser.engine.UiEvent.Message("Download failed: ${e?.message}")) })
    }

    fun viewModelScopeLaunch(block: suspend () -> Unit) = viewModelScope.launch(Dispatchers.IO) { block() }

    fun bookmarkCount(url: String) = c.db.bookmarks().countFor(url)

    fun clearData(o: com.loxry.browser.AppContainer.ClearOptions, done: () -> Unit) = viewModelScope.launch {
        c.clearData(o)
        done()
    }

    /** Called when the user quits from the menu. Honors "Clear on exit". */
    fun quit(finish: () -> Unit) = viewModelScope.launch {
        tabs.closeAll(private = true)
        if (settings.value.clearOnExit) {
            c.clearData(com.loxry.browser.AppContainer.ClearOptions(history = true, cookies = true, cache = true, tabs = true, downloads = false))
        } else {
            tabs.persistNow()
        }
        c.shield.flush()
        finish()
    }

    suspend fun firstSettings() = c.settingsRepo.settings.first()

    fun checkForUpdates(result: (String) -> Unit) = viewModelScope.launch {
        val msg = withContext(Dispatchers.IO) {
            runCatching {
                val conn = java.net.URL("https://api.github.com/repos/${com.loxry.browser.BuildConfig.UPDATE_REPO}/releases/latest")
                    .openConnection() as java.net.HttpURLConnection
                conn.connectTimeout = 5000
                conn.readTimeout = 5000
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val tag = org.json.JSONObject(body).optString("tag_name").removePrefix("v")
                if (tag.isBlank()) "No releases found"
                else if (compareVersions(tag, com.loxry.browser.BuildConfig.VERSION_NAME.removeSuffix("-debug")) > 0) "UPDATE:$tag"
                else "Loxry is up to date (${com.loxry.browser.BuildConfig.VERSION_NAME})"
            }.getOrElse { "Couldn't check for updates: ${it.message}" }
        }
        result(msg)
    }

    companion object {
        fun compareVersions(a: String, b: String): Int {
            val pa = a.split('.', '-').map { it.toIntOrNull() ?: 0 }
            val pb = b.split('.', '-').map { it.toIntOrNull() ?: 0 }
            for (i in 0 until maxOf(pa.size, pb.size)) {
                val d = (pa.getOrElse(i) { 0 }).compareTo(pb.getOrElse(i) { 0 })
                if (d != 0) return d
            }
            return 0
        }
    }
}
