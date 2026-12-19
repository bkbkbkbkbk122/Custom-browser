package com.loxry.browser

import android.app.Application
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.SettingsRepository
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.downloads.DownloadController
import com.loxry.browser.engine.GeckoEngine
import com.loxry.browser.engine.PermissionController
import com.loxry.browser.engine.PromptController
import com.loxry.browser.engine.TabManager
import com.loxry.browser.engine.UiEvent
import com.loxry.browser.extensions.ExtensionManager
import com.loxry.browser.search.SuggestionRepository
import com.loxry.browser.shield.ShieldManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.StorageController

/** Manual dependency injection: one place that wires the app's singletons together. */
class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val db = LoxryDatabase.create(app)
    val settingsRepo = SettingsRepository(app)
    val engine = GeckoEngine(app, settingsRepo, scope)
    val runtime get() = engine.runtime
    private val currentSettings: () -> BrowserSettings = { engine.current }

    val shield = ShieldManager(engine.runtime, settingsRepo, db, scope)
    val downloads = DownloadController(app, db, scope, currentSettings)
    val prompts = PromptController()
    val permissions = PermissionController(currentSettings)
    val extensions = ExtensionManager(app, engine.runtime, scope)
    val tabs = TabManager(app, engine.runtime, db, currentSettings, shield, downloads, prompts, permissions, extensions, scope)
    val suggestions = SuggestionRepository(db)
    val notifications = WebNotifications(app, engine.runtime) { url -> tabs.newTab(url, private = false) }

    init {
        downloads.onMessage = { tabs.emit(UiEvent.Message(it)) }
        extensions.onMessage = { tabs.emit(UiEvent.Message(it)) }
    }

    data class ClearOptions(
        val history: Boolean = true,
        val cookies: Boolean = true,
        val cache: Boolean = true,
        val tabs: Boolean = false,
        val downloads: Boolean = false,
        val sitePermissions: Boolean = false,
    )

    /** Deletes browsing data. Used by Settings › Browsing data and "Clear on exit". */
    suspend fun clearData(o: ClearOptions) {
        var flags = 0L
        if (o.cookies) flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.SITE_DATA or
            StorageController.ClearFlags.DOM_STORAGES or StorageController.ClearFlags.AUTH_SESSIONS
        if (o.cache) flags = flags or StorageController.ClearFlags.ALL_CACHES
        if (o.sitePermissions) flags = flags or StorageController.ClearFlags.PERMISSIONS or StorageController.ClearFlags.SITE_SETTINGS
        if (flags != 0L) runtime.storageController.clearData(flags)
        if (o.tabs) {
            tabs.closeAll(private = true)
            tabs.closeAll(private = false)
        }
        withContext(Dispatchers.IO) {
            if (o.history) {
                db.history().clear()
                db.tabs().clearClosed()
            }
            if (o.downloads) db.downloads().clear()
            if (o.tabs) db.tabs().clear()
            if (o.sitePermissions) db.siteSettings().clear()
        }
        if (o.history) tabs.tabs.forEach { it.session?.purgeHistory() }
    }
}
