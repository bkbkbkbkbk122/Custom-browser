@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.loxry.browser.AppContainer
import com.loxry.browser.BuildConfig
import com.loxry.browser.data.AutoplayPolicy
import com.loxry.browser.data.CookiePolicy
import com.loxry.browser.data.DohMode
import com.loxry.browser.data.HttpsOnly
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ThemeMode
import com.loxry.browser.data.ToolbarPosition
import com.loxry.browser.data.ToolbarLayout
import com.loxry.browser.data.WallpaperRotation
import com.loxry.browser.data.EngineType
import com.loxry.browser.ui.theme.Accents
import androidx.compose.material.icons.filled.Memory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import com.loxry.browser.engine.GeckoEngine
import com.loxry.browser.engine.PermissionController
import com.loxry.browser.search.SearchEngines
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.SettingsPage
import com.loxry.browser.ui.components.BrandMark
import com.loxry.browser.ui.components.ChoiceRow
import com.loxry.browser.ui.components.SectionLabel
import com.loxry.browser.ui.components.SettingsGroup
import com.loxry.browser.ui.components.SettingRow
import com.loxry.browser.ui.components.SwitchRow
import com.loxry.browser.ui.components.WallpaperBackground
import com.loxry.browser.ui.components.Wallpapers
import com.loxry.browser.ui.library.LibraryScaffold
import com.loxry.browser.ui.shield.TextEditorDialog
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission

@Composable
fun SettingsScreen(vm: BrowserViewModel) {
    val page = vm.settingsPage
    LibraryScaffold(page.title, {
        when (page) {
            SettingsPage.ROOT -> vm.screen = Screen.BROWSER
            SettingsPage.LICENSES -> vm.settingsPage = SettingsPage.ABOUT
            else -> vm.settingsPage = SettingsPage.ROOT
        }
    }) {
        LazyColumn(contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                when (page) {
                    SettingsPage.ROOT -> Root(vm)
                    SettingsPage.ENGINE -> Engine(vm)
                    SettingsPage.APPEARANCE -> Appearance(vm)
                    SettingsPage.HOMEPAGE -> Homepage(vm)
                    SettingsPage.SEARCH -> Search(vm)
                    SettingsPage.PRIVACY -> Privacy(vm)
                    SettingsPage.DOWNLOADS -> Downloads(vm)
                    SettingsPage.ACCESSIBILITY -> Accessibility(vm)
                    SettingsPage.TABS -> Tabs(vm)
                    SettingsPage.PERMISSIONS -> Permissions(vm)
                    SettingsPage.ADVANCED -> Advanced(vm)
                    SettingsPage.DATA -> Data(vm)
                    SettingsPage.ABOUT -> About(vm)
                    SettingsPage.LICENSES -> Licenses()
                }
            }
        }
    }
}

@Composable
private fun Root(vm: BrowserViewModel) {
    val bridge = LocalBridge.current
    fun go(p: SettingsPage) { vm.settingsPage = p }
    if (bridge != null && !bridge.isDefaultBrowser()) {
        Spacer(Modifier.height(8.dp))
        SettingsGroup { SettingRow("Make Loxry your default browser", "Open links from other apps in Loxry", Icons.Default.Public, onClick = { bridge.requestDefaultBrowser() }) }
    }
    SectionLabel("General")
    val s by vm.settings.collectAsState()
    SettingsGroup {
        SettingRow("Browser engine", "${s.engine.label} — switch between Chromium and Gecko", Icons.Default.Memory, onClick = { go(SettingsPage.ENGINE) })
        SettingRow("Appearance", "Theme, colors, toolbar, wallpapers", Icons.Default.Palette, onClick = { go(SettingsPage.APPEARANCE) })
        SettingRow("Homepage", "Shortcuts and top sites", Icons.Default.Home, onClick = { go(SettingsPage.HOMEPAGE) })
        SettingRow("Search engines", vm.engineDescriptor.name, Icons.Default.Search, onClick = { go(SettingsPage.SEARCH) })
        SettingRow("Tab management", "Restore, suspension, gestures", Icons.Default.Tab, onClick = { go(SettingsPage.TABS) })
        SettingRow("Downloads", null, Icons.Default.Download, onClick = { go(SettingsPage.DOWNLOADS) })
        SettingRow("Accessibility", "Text size and zoom", Icons.Default.AccessibilityNew, onClick = { go(SettingsPage.ACCESSIBILITY) })
    }
    SectionLabel("Privacy")
    SettingsGroup {
        SettingRow("Privacy & security", "HTTPS-Only, cookies, DNS, app lock", Icons.Default.Lock, onClick = { go(SettingsPage.PRIVACY) })
        SettingRow("Loxry Shield", "Ad and tracker blocking", Icons.Default.Shield, onClick = { vm.screen = Screen.SHIELD })
        SettingRow("Extensions", "${vm.c.extensions.extensions.size} installed", Icons.Default.Extension, onClick = { vm.screen = Screen.EXTENSIONS })
        SettingRow("Website permissions", "Location, camera, notifications…", Icons.Default.Security, onClick = { go(SettingsPage.PERMISSIONS) })
        SettingRow("Browsing data", "Clear history, cookies and cache", Icons.Default.DeleteSweep, onClick = { go(SettingsPage.DATA) })
    }
    SectionLabel("More")
    SettingsGroup {
        SettingRow("Advanced", "JavaScript, desktop mode, picture-in-picture", Icons.Default.Tune, onClick = { go(SettingsPage.ADVANCED) })
        SettingRow("About Loxry", "Version ${BuildConfig.VERSION_NAME}", Icons.Default.Info, onClick = { go(SettingsPage.ABOUT) })
    }
}

@Composable
private fun Engine(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    var confirm by remember { mutableStateOf<EngineType?>(null) }
    SectionLabel("Default engine for new tabs")
    SettingsGroup {
        listOf(
            EngineType.CHROMIUM to "Chromium (Blink) — the engine behind Chrome and Brave. Sites look and work exactly like in Chrome. Uses your phone's Android System WebView, updated through Google Play.",
            EngineType.GECKO to "Gecko — Mozilla's engine (Firefox). Runs real Firefox extensions like uBlock Origin, plus DNS over HTTPS and fingerprinting protection.",
        ).forEach { (e, desc) ->
            SettingRow(e.label, desc, onClick = { if (s.engine != e) confirm = e }, trailing = {
                androidx.compose.material3.RadioButton(selected = s.engine == e, onClick = { if (s.engine != e) confirm = e })
            })
        }
    }
    SectionLabel("Compare")
    SettingsGroup {
        SettingRow("Ad & tracker blocking", "Both: Loxry Shield with EasyList/EasyPrivacy. Gecko adds Firefox's Enhanced Tracking Protection.")
        SettingRow("Extensions", "Gecko only (Firefox add-ons). Chromium on Android has no extension support.")
        SettingRow("Private tabs", if (vm.c.chromium.privateProfileSupported) "Both engines keep private storage separate and delete it when private tabs close."
            else "Your WebView version can't isolate private storage, so private tabs always use Gecko.")
        SettingRow("DNS over HTTPS & fingerprinting protection", "Gecko only. Chromium uses Android's Private DNS setting.")
        SettingRow("Dark mode for websites", "Chromium only (Settings › Advanced). On Gecko, use the Dark Reader extension.")
        SettingRow("App size", "Both engines are built in, so switching needs no download.")
    }
    Text("Tip: any tab can be moved to the other engine from the menu (“Use Gecko/Chromium”) if a site misbehaves.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
    confirm?.let { e ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Switch to ${e.label}?") },
            text = { Text("New tabs will use ${e.label}. Do you also want to move your open tabs? Pages reload in the new engine; back/forward history of those tabs is not carried over.") },
            confirmButton = { TextButton(onClick = { vm.set(K.engine, e.name); vm.tabs.convertAll(e); confirm = null }) { Text("Move open tabs too") } },
            dismissButton = { TextButton(onClick = { vm.set(K.engine, e.name); confirm = null }) { Text("New tabs only") } },
        )
    }
}

@Composable
private fun Appearance(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    val bridge = LocalBridge.current
    SectionLabel("Theme")
    SettingsGroup {
        ChoiceRow("Theme", listOf(ThemeMode.SYSTEM to "Follow system (OLED black when dark)", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark (charcoal)", ThemeMode.OLED to "OLED black"), s.theme) {
            vm.set(K.theme, it.name)
        }
        SwitchRow("Dynamic colors", "Use your wallpaper's accent colors (Android 12+)", s.dynamicColor, enabled = android.os.Build.VERSION.SDK_INT >= 31) { vm.set(K.dynamicColor, it) }
    }
    SectionLabel("Accent color")
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(Accents) { a ->
            val selected = s.accent == a.id
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { vm.set(K.accent, a.id) }) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(a.dark, a.end)))
                        .border(if (selected) 3.dp else 0.dp, MaterialTheme.colorScheme.onSurface, CircleShape),
                )
                Text(a.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    SectionLabel("Layout")
    SettingsGroup {
        ChoiceRow("Toolbar style", listOf(ToolbarLayout.BRAVE to "Address bar on top + navigation bar below", ToolbarLayout.COMPACT to "Single floating bar"), s.toolbarLayout) {
            vm.set(K.toolbarLayout, it.name)
        }
        if (s.toolbarLayout == ToolbarLayout.COMPACT) {
            ChoiceRow("Floating bar position", listOf(ToolbarPosition.BOTTOM to "Bottom", ToolbarPosition.TOP to "Top"), s.toolbarPosition) { vm.set(K.toolbarPosition, it.name) }
        } else {
            SwitchRow("Hide bars while scrolling", "More room for pages; scroll up to bring them back", s.hideBarsOnScroll) { vm.set(K.hideBarsOnScroll, it) }
        }
        SwitchRow("Haptic feedback", "Subtle vibration for gestures and actions", s.haptics) { vm.set(K.haptics, it) }
    }
    SectionLabel("Homepage wallpaper")
    SettingsGroup {
        ChoiceRow("Change wallpaper", listOf(WallpaperRotation.EVERY_TAB to "Every new tab", WallpaperRotation.DAILY to "Once a day", WallpaperRotation.FIXED to "Keep the one I pick"), s.wallpaperRotation) {
            vm.set(K.wallpaperRotation, it.name)
        }
        SwitchRow("Photo of the day", "A new photo every day from Bing's image of the day. Loxry contacts bing.com once a day when this is on.", s.dailyPhoto) { vm.set(K.dailyPhoto, it) }
    }
    Text("Pick a wallpaper (sets “Keep the one I pick”):", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 12.dp, bottom = 8.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(Wallpapers) { w ->
            val selected = s.wallpaper == w.id
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(76.dp, 120.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .clickable { vm.set(K.wallpaper, w.id); vm.set(K.wallpaperRotation, WallpaperRotation.FIXED.name) },
                ) {
                    if (w.id == "none") Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh))
                    WallpaperBackground(w.id, scrim = false)
                }
                Text(w.name, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(76.dp, 120.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (s.wallpaper.startsWith("content")) 2.5.dp else 1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp))
                        .clickable { bridge?.pickWallpaper(); vm.set(K.wallpaperRotation, WallpaperRotation.FIXED.name) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (s.wallpaper.startsWith("content")) WallpaperBackground(s.wallpaper) else Text("+", style = MaterialTheme.typography.headlineMedium)
                }
                Text("Your photo", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Homepage(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    val shortcuts by vm.shortcuts.collectAsState()
    var add by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        SwitchRow("Show shortcuts", "Sites you pinned with “Add to home”", s.showShortcuts) { vm.set(K.showShortcuts, it) }
        SwitchRow("Show frequently visited", "Built from your local history", s.showTopSites) { vm.set(K.showTopSites, it) }
        SwitchRow("Show Shield card", "Your blocking statistics", s.showShieldCard) { vm.set(K.showShieldCard, it) }
    }
    SectionLabel("Shortcuts")
    SettingsGroup {
        shortcuts.forEach { sc ->
            SettingRow(sc.title, sc.url, trailing = { IconButton(onClick = { vm.removeShortcut(sc) }) { Icon(Icons.Default.Close, "Remove") } })
        }
        SettingRow("Add shortcut", onClick = { add = true })
    }
    if (add) {
        var title by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("https://") }
        AlertDialog(
            onDismissRequest = { add = false },
            title = { Text("Add shortcut") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Address") }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { vm.addShortcut(title.ifBlank { url }, url.trim()); add = false }, enabled = url.startsWith("http") && url.length > 10) { Text("Add") } },
            dismissButton = { TextButton(onClick = { add = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Search(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    var custom by remember { mutableStateOf(false) }
    SectionLabel("Default search engine")
    SettingsGroup {
        (SearchEngines.builtIn.map { it.id to it.name } + ("custom" to if (s.customSearchUrl.isNotBlank()) "Custom: ${s.customSearchName.ifBlank { s.customSearchUrl }}" else "Custom…")).forEach { (id, name) ->
            val selected = s.searchEngine == id
            SettingRow(name, onClick = { if (id == "custom" && s.customSearchUrl.isBlank()) custom = true else vm.set(K.searchEngine, id) }, trailing = {
                if (selected) Text("Selected", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                else if (id == "custom" && s.customSearchUrl.isNotBlank()) TextButton(onClick = { custom = true }) { Text("Edit") }
            })
        }
    }
    SectionLabel("Suggestions")
    SettingsGroup {
        SwitchRow("Search suggestions", "Sends what you type to ${vm.engineDescriptor.name} to suggest searches. Never in private tabs. History and bookmark suggestions stay on your device.", s.searchSuggestions) {
            vm.set(K.searchSuggestions, it)
        }
    }
    if (custom) {
        var name by remember { mutableStateOf(s.customSearchName) }
        var url by remember { mutableStateOf(s.customSearchUrl.ifBlank { "https://example.com/search?q=%s" }) }
        AlertDialog(
            onDismissRequest = { custom = false },
            title = { Text("Custom search engine") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("URL with %s for the query") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(enabled = url.startsWith("https://") && url.contains("%s"), onClick = {
                    vm.set(K.customSearchName, name); vm.set(K.customSearchUrl, url); vm.set(K.searchEngine, "custom"); custom = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { custom = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Privacy(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    var customDoh by remember { mutableStateOf(false) }
    SectionLabel("Connections")
    SettingsGroup {
        ChoiceRow("HTTPS-Only Mode", listOf(HttpsOnly.ALWAYS to "On in all tabs", HttpsOnly.PRIVATE_ONLY to "On in private tabs", HttpsOnly.OFF to "Off"), s.httpsOnly) { vm.set(K.httpsOnly, it.name) }
        ChoiceRow("DNS over HTTPS", listOf(DohMode.OFF to "Off (use system DNS)", DohMode.INCREASED to "Increased protection (fall back to system DNS)", DohMode.MAX to "Max protection (DoH only)"), s.dohMode) {
            vm.set(K.dohMode, it.name)
        }
        if (s.dohMode != DohMode.OFF) {
            ChoiceRow("DoH provider", GeckoEngine.DOH_PROVIDERS.map { it.key to it.value.first } + ("custom" to if (s.dohCustomUri.isBlank()) "Custom…" else s.dohCustomUri), s.dohProvider) {
                if (it == "custom") customDoh = true else vm.set(K.dohProvider, it)
            }
        }
    }
    SectionLabel("Tracking")
    SettingsGroup {
        ChoiceRow("Cookies", listOf(
            CookiePolicy.CROSS_SITE_ISOLATED to "Isolate cross-site cookies (recommended)",
            CookiePolicy.BLOCK_THIRD_PARTY to "Block all third-party cookies",
            CookiePolicy.BLOCK_ALL to "Block all cookies (breaks many sites)",
            CookiePolicy.ALLOW_ALL to "Allow all cookies",
        ), s.cookiePolicy) { vm.set(K.cookiePolicy, it.name) }
        SwitchRow("Global Privacy Control", "Tells sites not to sell or share your data", s.gpc) { vm.set(K.gpc, it) }
        SwitchRow("Strip tracking parameters", "Removes known tracking codes from links", s.stripTrackingParams) { vm.set(K.stripTrackingParams, it) }
        SwitchRow("Fingerprinting resistance", "Reduces the information sites can use to identify your device. May affect some sites.", s.fingerprintProtection) { vm.set(K.fingerprintProtection, it) }
        SwitchRow("Safe Browsing", "Warns about known dangerous and deceptive sites using Gecko's Safe Browsing lists", s.safeBrowsing) { vm.set(K.safeBrowsing, it) }
        ChoiceRow("Autoplay", listOf(AutoplayPolicy.BLOCK_AUDIBLE to "Block audio and video with sound", AutoplayPolicy.BLOCK_ALL to "Block all autoplay", AutoplayPolicy.ALLOW_ALL to "Allow autoplay"), s.autoplay) {
            vm.set(K.autoplay, it.name)
        }
    }
    SectionLabel("App security")
    SettingsGroup {
        SwitchRow("Lock Loxry", "Require fingerprint, face or device PIN when opening the app", s.biometricLock) { vm.set(K.biometricLock, it) }
        SwitchRow("Lock private tabs", "Require authentication to view private tabs", s.privateTabLock) { vm.set(K.privateTabLock, it) }
        SwitchRow("Block screenshots in private tabs", "Also hides private tabs in the recent-apps screen", s.secureScreenPrivate) { vm.set(K.secureScreenPrivate, it) }
        SwitchRow("Clear data when quitting", "When you choose Quit: deletes history, cookies, cache and tabs", s.clearOnExit) { vm.set(K.clearOnExit, it) }
    }
    Text(
        "Loxry has no analytics or telemetry. History, bookmarks and settings stay on this device.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
    )
    if (customDoh) TextEditorDialog("Custom DoH URL", s.dohCustomUri, "https://dns.example/dns-query", onDismiss = { customDoh = false }) {
        val v = it.trim()
        if (v.startsWith("https://")) { vm.set(K.dohCustomUri, v); vm.set(K.dohProvider, "custom") }
        customDoh = false
    }
}

@Composable
private fun Downloads(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        SwitchRow("Ask before downloading", "Confirm each file. Potentially dangerous files always ask.", s.askBeforeDownload) { vm.set(K.askBeforeDownload, it) }
        SettingRow("Download location", "Internal storage › Download › Loxry")
        SettingRow("View downloads", onClick = { vm.screen = Screen.DOWNLOADS })
    }
}

@Composable
private fun Accessibility(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    var scale by remember(s.fontScale) { mutableStateOf(s.fontScale) }
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        SettingRow("Text size for websites", "${(scale * 100).toInt()}%")
        Slider(value = scale, onValueChange = { scale = it }, onValueChangeFinished = { vm.set(K.fontScale, (Math.round(scale * 20) / 20f)) },
            valueRange = 0.5f..2.0f, steps = 29, modifier = Modifier.padding(horizontal = 18.dp))
        Text("The quick brown fox jumps over the lazy dog.", style = MaterialTheme.typography.bodyLarge.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize * scale),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp))
        SwitchRow("Force enable zoom", "Allow pinch-zoom even on sites that disable it", s.forceZoom) { vm.set(K.forceZoom, it) }
    }
}

@Composable
private fun Tabs(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        SwitchRow("Restore tabs on start", "Reopen your tabs after closing Loxry or a crash", s.restoreTabs) { vm.set(K.restoreTabs, it) }
        SwitchRow("Suspend background tabs", "Tabs unused for 10 minutes release memory and reload when opened", s.suspendBackgroundTabs) { vm.set(K.suspendBackgroundTabs, it) }
        SwitchRow("Pull to refresh", "Swipe down at the top of a page to reload", s.pullToRefresh) { vm.set(K.pullToRefresh, it) }
        SwitchRow("Swipe address bar to switch tabs", "Swipe left or right on the address bar", s.swipeToSwitchTabs) { vm.set(K.swipeToSwitchTabs, it) }
        ChoiceRow("Tab grid on phones", listOf(1 to "1 column", 2 to "2 columns", 3 to "3 columns"), s.tabGridColumns) { vm.set(K.tabGridColumns, it) }
    }
}

@Composable
private fun Permissions(vm: BrowserViewModel) {
    val perms = remember { mutableStateListOf<ContentPermission>() }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        vm.c.runtime.storageController.allPermissions.accept({ list ->
            perms.clear()
            perms.addAll(list.orEmpty().filter {
                it.value != ContentPermission.VALUE_PROMPT &&
                    it.permission != org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING
            })
            loaded = true
        }, { loaded = true })
    }
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        if (loaded && perms.isEmpty()) SettingRow("No site permissions saved", "When you allow or block a permission, it appears here.")
        perms.groupBy { com.loxry.browser.search.UrlUtils.displayHost(it.uri) }.forEach { (host, list) ->
            SettingRow(host.ifBlank { list.first().uri }, list.joinToString { "${PermissionController.label(it.permission)}: ${if (it.value == ContentPermission.VALUE_ALLOW) "allowed" else "blocked"}" },
                trailing = {
                    TextButton(onClick = {
                        list.forEach { p -> vm.c.runtime.storageController.setPermission(p, ContentPermission.VALUE_PROMPT) }
                        perms.removeAll(list)
                    }) { Text("Reset") }
                })
        }
    }
}

@Composable
private fun Advanced(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        SwitchRow("JavaScript", "Most modern sites need JavaScript", s.javascript) { vm.set(K.javascript, it) }
        SwitchRow("Dark mode for websites (Chromium)", "Darkens light websites automatically", s.webDarkMode) { vm.set(K.webDarkMode, it) }
        SwitchRow("Request desktop sites by default", "New tabs load desktop versions of sites", s.desktopModeDefault) { vm.set(K.desktopModeDefault, it) }
        SwitchRow("Picture-in-picture", "Keep fullscreen videos playing in a small window when you leave Loxry", s.pictureInPicture) { vm.set(K.pictureInPicture, it) }
        SwitchRow("Developer mode", "Extension file install and remote debugging (see Extensions)", s.developerMode) { vm.set(K.developerMode, it) }
        if (s.developerMode) SwitchRow("Remote debugging via USB", null, s.remoteDebugging) { vm.set(K.remoteDebugging, it) }
    }
}

@Composable
private fun Data(vm: BrowserViewModel) {
    var history by remember { mutableStateOf(true) }
    var cookies by remember { mutableStateOf(true) }
    var cache by remember { mutableStateOf(true) }
    var tabs by remember { mutableStateOf(false) }
    var downloads by remember { mutableStateOf(false) }
    var permissions by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    Spacer(Modifier.height(8.dp))
    SettingsGroup {
        @Composable
        fun check(label: String, sub: String, v: Boolean, set: (Boolean) -> Unit) =
            SettingRow(label, sub, onClick = { set(!v) }, trailing = { Checkbox(v, set) })
        check("Browsing history", "Visited pages and recently closed tabs", history) { history = it }
        check("Cookies and site data", "Signs you out of most sites", cookies) { cookies = it }
        check("Cached images and files", "Frees space; sites may load slower next time", cache) { cache = it }
        check("Open tabs", "Closes all tabs", tabs) { tabs = it }
        check("Download list", "Files stay in your Download folder", downloads) { downloads = it }
        check("Site permissions", "Location, camera, notifications and site settings", permissions) { permissions = it }
        SettingRow("Delete selected data", onClick = { confirm = true })
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete browsing data?") },
        text = { Text("This can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                vm.clearData(AppContainer.ClearOptions(history, cookies, cache, tabs, downloads, permissions)) {
                    vm.tabs.emit(com.loxry.browser.engine.UiEvent.Message("Browsing data deleted"))
                }
            }) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
private fun About(vm: BrowserViewModel) {
    val context = LocalContext.current
    var updateMsg by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        BrandMark(72.dp)
        Spacer(Modifier.height(10.dp))
        Text("Loxry Browser", style = MaterialTheme.typography.headlineSmall)
        Text("Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("GeckoView ${BuildConfig.GECKOVIEW_VERSION}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    SettingsGroup {
        SettingRow("Check for updates", updateMsg?.removePrefix("UPDATE:")?.let { if (updateMsg!!.startsWith("UPDATE:")) "Version $it is available — tap to open" else it }
            ?: "Asks GitHub for the latest release when you tap", Icons.Default.SystemUpdate, onClick = {
            if (updateMsg?.startsWith("UPDATE:") == true) {
                vm.openInNewTab("https://github.com/${BuildConfig.UPDATE_REPO}/releases/latest", private = false)
            } else {
                updateMsg = "Checking…"
                vm.checkForUpdates { updateMsg = it }
            }
        })
        SettingRow("Source code", "github.com/${BuildConfig.UPDATE_REPO}", Icons.Default.Code, onClick = {
            vm.openInNewTab("https://github.com/${BuildConfig.UPDATE_REPO}", private = false)
        })
        SettingRow("Open-source licenses", "GeckoView, AndroidX, Kotlin, ZXing, Inter", Icons.Default.Info, onClick = { vm.settingsPage = SettingsPage.LICENSES })
    }
    Text(
        "Loxry is an independent browser built on Mozilla GeckoView. It is not affiliated with Mozilla.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
    )
}

@Composable
private fun Licenses() {
    val context = LocalContext.current
    val text = remember { runCatching { context.assets.open("licenses.txt").bufferedReader().use { it.readText() } }.getOrDefault("") }
    Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(20.dp))
}
