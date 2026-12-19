package com.loxry.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "loxry_settings")

enum class ThemeMode { SYSTEM, LIGHT, DARK, OLED }
enum class ToolbarPosition { BOTTOM, TOP }
enum class ShieldLevel { STANDARD, AGGRESSIVE, CUSTOM }
enum class CookiePolicy { CROSS_SITE_ISOLATED, BLOCK_THIRD_PARTY, BLOCK_ALL, ALLOW_ALL }
enum class HttpsOnly { OFF, PRIVATE_ONLY, ALWAYS }
enum class DohMode { OFF, INCREASED, MAX }
enum class AutoplayPolicy { BLOCK_AUDIBLE, BLOCK_ALL, ALLOW_ALL }
enum class EngineType(val label: String) { CHROMIUM("Chromium"), GECKO("Gecko") }
enum class WallpaperRotation { EVERY_TAB, DAILY, FIXED }
enum class ToolbarLayout { BRAVE, COMPACT }

data class BrowserSettings(
    val onboardingDone: Boolean = false,
    // Engine
    val engine: EngineType = EngineType.CHROMIUM,
    val webDarkMode: Boolean = false,
    // Appearance
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val toolbarPosition: ToolbarPosition = ToolbarPosition.BOTTOM,
    val wallpaper: String = "aurora",
    val wallpaperRotation: WallpaperRotation = WallpaperRotation.EVERY_TAB,
    val dailyPhoto: Boolean = false,
    val accent: String = "violet",
    val toolbarLayout: ToolbarLayout = ToolbarLayout.BRAVE,
    val hideBarsOnScroll: Boolean = true,
    val haptics: Boolean = true,
    // Homepage
    val showTopSites: Boolean = true,
    val showShortcuts: Boolean = true,
    val showShieldCard: Boolean = true,
    // Search
    val searchEngine: String = "duckduckgo",
    val customSearchName: String = "",
    val customSearchUrl: String = "",
    val searchSuggestions: Boolean = false,
    // Privacy & security
    val httpsOnly: HttpsOnly = HttpsOnly.PRIVATE_ONLY,
    val cookiePolicy: CookiePolicy = CookiePolicy.CROSS_SITE_ISOLATED,
    val dohMode: DohMode = DohMode.OFF,
    val dohProvider: String = "cloudflare",
    val dohCustomUri: String = "",
    val gpc: Boolean = true,
    val safeBrowsing: Boolean = true,
    val fingerprintProtection: Boolean = false,
    val stripTrackingParams: Boolean = true,
    val biometricLock: Boolean = false,
    val privateTabLock: Boolean = false,
    val secureScreenPrivate: Boolean = true,
    val clearOnExit: Boolean = false,
    val autoplay: AutoplayPolicy = AutoplayPolicy.BLOCK_AUDIBLE,
    // Shield
    val shieldEnabled: Boolean = true,
    val shieldLevel: ShieldLevel = ShieldLevel.STANDARD,
    val customEtpStrict: Boolean = false,
    val customEasyList: Boolean = true,
    val customEasyPrivacy: Boolean = true,
    val customCosmetic: Boolean = true,
    val blockCryptominers: Boolean = true,
    val blockFingerprinters: Boolean = true,
    val blockPopups: Boolean = true,
    val customFilterRules: String = "",
    val extraFilterLists: String = "",
    // Downloads
    val askBeforeDownload: Boolean = true,
    // Accessibility
    val fontScale: Float = 1.0f,
    val forceZoom: Boolean = false,
    // Tabs
    val restoreTabs: Boolean = true,
    val suspendBackgroundTabs: Boolean = true,
    val pullToRefresh: Boolean = true,
    val swipeToSwitchTabs: Boolean = true,
    val tabGridColumns: Int = 2,
    // Advanced
    val javascript: Boolean = true,
    val developerMode: Boolean = false,
    val remoteDebugging: Boolean = false,
    val desktopModeDefault: Boolean = false,
    val pictureInPicture: Boolean = true,
)

class SettingsRepository(private val context: Context) {
    object K {
        val onboardingDone = booleanPreferencesKey("onboarding_done")
        val engine = stringPreferencesKey("engine")
        val webDarkMode = booleanPreferencesKey("web_dark_mode")
        val wallpaperRotation = stringPreferencesKey("wallpaper_rotation")
        val dailyPhoto = booleanPreferencesKey("daily_photo")
        val accent = stringPreferencesKey("accent")
        val toolbarLayout = stringPreferencesKey("toolbar_layout")
        val hideBarsOnScroll = booleanPreferencesKey("hide_bars_on_scroll")
        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val toolbarPosition = stringPreferencesKey("toolbar_position")
        val wallpaper = stringPreferencesKey("wallpaper")
        val haptics = booleanPreferencesKey("haptics")
        val showTopSites = booleanPreferencesKey("show_top_sites")
        val showShortcuts = booleanPreferencesKey("show_shortcuts")
        val showShieldCard = booleanPreferencesKey("show_shield_card")
        val searchEngine = stringPreferencesKey("search_engine")
        val customSearchName = stringPreferencesKey("custom_search_name")
        val customSearchUrl = stringPreferencesKey("custom_search_url")
        val searchSuggestions = booleanPreferencesKey("search_suggestions")
        val httpsOnly = stringPreferencesKey("https_only")
        val cookiePolicy = stringPreferencesKey("cookie_policy")
        val dohMode = stringPreferencesKey("doh_mode")
        val dohProvider = stringPreferencesKey("doh_provider")
        val dohCustomUri = stringPreferencesKey("doh_custom_uri")
        val gpc = booleanPreferencesKey("gpc")
        val safeBrowsing = booleanPreferencesKey("safe_browsing")
        val fingerprintProtection = booleanPreferencesKey("fingerprint_protection")
        val stripTrackingParams = booleanPreferencesKey("strip_tracking_params")
        val biometricLock = booleanPreferencesKey("biometric_lock")
        val privateTabLock = booleanPreferencesKey("private_tab_lock")
        val secureScreenPrivate = booleanPreferencesKey("secure_screen_private")
        val clearOnExit = booleanPreferencesKey("clear_on_exit")
        val autoplay = stringPreferencesKey("autoplay")
        val shieldEnabled = booleanPreferencesKey("shield_enabled")
        val shieldLevel = stringPreferencesKey("shield_level")
        val customEtpStrict = booleanPreferencesKey("custom_etp_strict")
        val customEasyList = booleanPreferencesKey("custom_easylist")
        val customEasyPrivacy = booleanPreferencesKey("custom_easyprivacy")
        val customCosmetic = booleanPreferencesKey("custom_cosmetic")
        val blockCryptominers = booleanPreferencesKey("block_cryptominers")
        val blockFingerprinters = booleanPreferencesKey("block_fingerprinters")
        val blockPopups = booleanPreferencesKey("block_popups")
        val customFilterRules = stringPreferencesKey("custom_filter_rules")
        val extraFilterLists = stringPreferencesKey("extra_filter_lists")
        val askBeforeDownload = booleanPreferencesKey("ask_before_download")
        val fontScale = floatPreferencesKey("font_scale")
        val forceZoom = booleanPreferencesKey("force_zoom")
        val restoreTabs = booleanPreferencesKey("restore_tabs")
        val suspendBackgroundTabs = booleanPreferencesKey("suspend_background_tabs")
        val pullToRefresh = booleanPreferencesKey("pull_to_refresh")
        val swipeToSwitchTabs = booleanPreferencesKey("swipe_to_switch_tabs")
        val tabGridColumns = intPreferencesKey("tab_grid_columns")
        val javascript = booleanPreferencesKey("javascript")
        val developerMode = booleanPreferencesKey("developer_mode")
        val remoteDebugging = booleanPreferencesKey("remote_debugging")
        val desktopModeDefault = booleanPreferencesKey("desktop_mode_default")
        val pictureInPicture = booleanPreferencesKey("picture_in_picture")
    }

    val settings: Flow<BrowserSettings> = context.dataStore.data.map { p -> p.toSettings() }.distinctUntilChanged()

    suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun update(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.dataStore.edit { block(it) }
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    private fun Preferences.toSettings(): BrowserSettings {
        val d = BrowserSettings()
        return BrowserSettings(
            onboardingDone = this[K.onboardingDone] ?: d.onboardingDone,
            engine = enum(K.engine, d.engine),
            webDarkMode = this[K.webDarkMode] ?: d.webDarkMode,
            wallpaperRotation = enum(K.wallpaperRotation, d.wallpaperRotation),
            dailyPhoto = this[K.dailyPhoto] ?: d.dailyPhoto,
            accent = this[K.accent] ?: d.accent,
            toolbarLayout = enum(K.toolbarLayout, d.toolbarLayout),
            hideBarsOnScroll = this[K.hideBarsOnScroll] ?: d.hideBarsOnScroll,
            theme = enum(K.theme, d.theme),
            dynamicColor = this[K.dynamicColor] ?: d.dynamicColor,
            toolbarPosition = enum(K.toolbarPosition, d.toolbarPosition),
            wallpaper = this[K.wallpaper] ?: d.wallpaper,
            haptics = this[K.haptics] ?: d.haptics,
            showTopSites = this[K.showTopSites] ?: d.showTopSites,
            showShortcuts = this[K.showShortcuts] ?: d.showShortcuts,
            showShieldCard = this[K.showShieldCard] ?: d.showShieldCard,
            searchEngine = this[K.searchEngine] ?: d.searchEngine,
            customSearchName = this[K.customSearchName] ?: d.customSearchName,
            customSearchUrl = this[K.customSearchUrl] ?: d.customSearchUrl,
            searchSuggestions = this[K.searchSuggestions] ?: d.searchSuggestions,
            httpsOnly = enum(K.httpsOnly, d.httpsOnly),
            cookiePolicy = enum(K.cookiePolicy, d.cookiePolicy),
            dohMode = enum(K.dohMode, d.dohMode),
            dohProvider = this[K.dohProvider] ?: d.dohProvider,
            dohCustomUri = this[K.dohCustomUri] ?: d.dohCustomUri,
            gpc = this[K.gpc] ?: d.gpc,
            safeBrowsing = this[K.safeBrowsing] ?: d.safeBrowsing,
            fingerprintProtection = this[K.fingerprintProtection] ?: d.fingerprintProtection,
            stripTrackingParams = this[K.stripTrackingParams] ?: d.stripTrackingParams,
            biometricLock = this[K.biometricLock] ?: d.biometricLock,
            privateTabLock = this[K.privateTabLock] ?: d.privateTabLock,
            secureScreenPrivate = this[K.secureScreenPrivate] ?: d.secureScreenPrivate,
            clearOnExit = this[K.clearOnExit] ?: d.clearOnExit,
            autoplay = enum(K.autoplay, d.autoplay),
            shieldEnabled = this[K.shieldEnabled] ?: d.shieldEnabled,
            shieldLevel = enum(K.shieldLevel, d.shieldLevel),
            customEtpStrict = this[K.customEtpStrict] ?: d.customEtpStrict,
            customEasyList = this[K.customEasyList] ?: d.customEasyList,
            customEasyPrivacy = this[K.customEasyPrivacy] ?: d.customEasyPrivacy,
            customCosmetic = this[K.customCosmetic] ?: d.customCosmetic,
            blockCryptominers = this[K.blockCryptominers] ?: d.blockCryptominers,
            blockFingerprinters = this[K.blockFingerprinters] ?: d.blockFingerprinters,
            blockPopups = this[K.blockPopups] ?: d.blockPopups,
            customFilterRules = this[K.customFilterRules] ?: d.customFilterRules,
            extraFilterLists = this[K.extraFilterLists] ?: d.extraFilterLists,
            askBeforeDownload = this[K.askBeforeDownload] ?: d.askBeforeDownload,
            fontScale = this[K.fontScale] ?: d.fontScale,
            forceZoom = this[K.forceZoom] ?: d.forceZoom,
            restoreTabs = this[K.restoreTabs] ?: d.restoreTabs,
            suspendBackgroundTabs = this[K.suspendBackgroundTabs] ?: d.suspendBackgroundTabs,
            pullToRefresh = this[K.pullToRefresh] ?: d.pullToRefresh,
            swipeToSwitchTabs = this[K.swipeToSwitchTabs] ?: d.swipeToSwitchTabs,
            tabGridColumns = this[K.tabGridColumns] ?: d.tabGridColumns,
            javascript = this[K.javascript] ?: d.javascript,
            developerMode = this[K.developerMode] ?: d.developerMode,
            remoteDebugging = this[K.remoteDebugging] ?: d.remoteDebugging,
            desktopModeDefault = this[K.desktopModeDefault] ?: d.desktopModeDefault,
            pictureInPicture = this[K.pictureInPicture] ?: d.pictureInPicture,
        )
    }
}
