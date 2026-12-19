@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.browser

import android.content.Context
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ToolbarPosition
import com.loxry.browser.engine.PermissionController
import com.loxry.browser.engine.Tab
import com.loxry.browser.search.Suggestion
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.components.BrandMark
import com.loxry.browser.ui.components.GlassSurface
import com.loxry.browser.ui.components.SiteAvatar
import com.loxry.browser.ui.components.WallpaperBackground
import com.loxry.browser.ui.theme.LocalLoxry
import com.loxry.browser.ui.theme.LoxryColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import java.text.DateFormat
import java.util.Date
import kotlin.math.abs

@Composable
fun BrowserChrome(vm: BrowserViewModel) {
    val settings by vm.settings.collectAsState()
    val tab = vm.tabs.selected
    val haptics = LocalHapticFeedback.current
    val hideChrome = vm.tabs.fullscreen || vm.immersive
    val topBar = settings.toolbarPosition == ToolbarPosition.TOP

    BackHandler(enabled = vm.screen == Screen.BROWSER && !vm.editing) {
        when {
            vm.findInPage -> vm.findInPage = false
            vm.tabs.fullscreen -> tab?.session?.exitFullScreen()
            vm.immersive -> vm.immersive = false
            !vm.goBack() -> LocalBridgeHolder.bridge?.moveToBack()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (hideChrome) Modifier else Modifier.statusBarsPadding())
            .then(if (hideChrome) Modifier else Modifier.navigationBarsPadding())
            .imePadding(),
    ) {
        if (topBar && !hideChrome) Toolbar(vm, tab, settings.swipeToSwitchTabs, settings.haptics, top = true)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            GeckoHost(vm, tab, settings.pullToRefresh)
            if (tab != null && tab.showHome) HomePage(vm)
            if (vm.findInPage && tab != null) FindBar(tab, onClose = { vm.findInPage = false }, modifier = Modifier.align(Alignment.TopCenter))
            if (vm.immersive && !vm.tabs.fullscreen) {
                Surface(
                    onClick = { vm.immersive = false; if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                    shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).navigationBarsPadding(),
                ) { Text("Exit immersive", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) }
            }
        }
        if (!topBar && !hideChrome) Toolbar(vm, tab, settings.swipeToSwitchTabs, settings.haptics, top = false)
    }

    if (vm.showMenu && tab != null) MenuSheet(vm, tab, onDismiss = { vm.showMenu = false })
    if (vm.showSiteInfo && tab != null) SiteInfoSheet(vm, tab, onDismiss = { vm.showSiteInfo = false })
    AnimatedVisibility(vm.editing, enter = fadeIn(), exit = fadeOut()) { SearchOverlay(vm) }
}

/** Holder so non-composable callbacks (BackHandler lambdas) can reach the Activity bridge. */
object LocalBridgeHolder {
    var bridge: com.loxry.browser.ui.ActivityBridge? = null
}

@Composable
private fun GeckoHost(vm: BrowserViewModel, tab: Tab?, pullToRefresh: Boolean) {
    val bg = MaterialTheme.colorScheme.background.toArgb()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val context = LocalContext.current
    val holder = remember { GeckoHolder(context) }
    DisposableEffect(Unit) {
        vm.geckoView = holder.gecko
        onDispose {
            vm.geckoView = null
            holder.gecko.releaseSession()
        }
    }
    LaunchedEffect(bg) { holder.gecko.coverUntilFirstPaint(bg) }
    holder.refresh.isEnabled = pullToRefresh
    holder.refresh.setColorSchemeColors(accent)
    holder.refresh.setProgressBackgroundColorSchemeColor(surface)
    holder.refresh.setOnChildScrollUpCallback { _, _ -> (vm.tabs.selected?.scrollY ?: 0) > 0 }
    holder.refresh.setOnRefreshListener {
        vm.tabs.selected?.session?.reload()
        holder.refresh.postDelayed({ holder.refresh.isRefreshing = false }, 700)
    }

    LaunchedEffect(tab?.id) {
        val t = tab ?: return@LaunchedEffect
        val session: GeckoSession = t.session ?: vm.tabs.ensureSession(t)
        var tries = 0
        while (!session.isOpen && tries++ < 150) delay(16)
        if (!session.isOpen) return@LaunchedEffect
        if (holder.gecko.session !== session) {
            val outgoing = vm.tabs.tabs.firstOrNull { it.session === holder.gecko.session }
            if (outgoing != null && !outgoing.showHome && holder.gecko.session != null) {
                // Live preview for the tab overview, taken before the view switches away from it.
                val shot = kotlinx.coroutines.withTimeoutOrNull(400) { holder.gecko.capturePixels().awaitValue() }
                if (shot != null) vm.tabs.setThumbnail(outgoing, shot)
            }
            holder.gecko.releaseSession()
            holder.gecko.setSession(session)
        }
    }
    AndroidView(factory = { holder.root }, modifier = Modifier.fillMaxSize())
}

private suspend fun <T> org.mozilla.geckoview.GeckoResult<T>.awaitValue(): T? =
    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        accept({ v -> if (cont.isActive) cont.resumeWith(Result.success(v)) }, { if (cont.isActive) cont.resumeWith(Result.success(null)) })
    }

private class GeckoHolder(context: Context) {
    val gecko = GeckoView(context).apply {
        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    val refresh = SwipeRefreshLayout(context).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        addView(gecko)
    }
    val root: SwipeRefreshLayout get() = refresh
}

@Composable
private fun Toolbar(vm: BrowserViewModel, tab: Tab?, swipeTabs: Boolean, hapticsOn: Boolean, top: Boolean) {
    val haptics = LocalHapticFeedback.current
    val x = LocalLoxry.current
    var dragTotal by remember { mutableStateOf(0f) }
    val progress by animateFloatAsState(((tab?.progress ?: 0) / 100f), label = "progress")
    val loading = tab?.loading == true
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        GlassSurface(
            Modifier
                .fillMaxWidth()
                .height(54.dp)
                .pointerInput(swipeTabs, tab?.id) {
                    if (!swipeTabs) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragTotal = 0f },
                        onDragEnd = {
                            val list = vm.tabs.tabs.filter { it.isPrivate == (tab?.isPrivate == true) }
                            val i = list.indexOf(tab)
                            val target = when {
                                dragTotal < -120 -> list.getOrNull(i + 1)
                                dragTotal > 120 -> list.getOrNull(i - 1)
                                else -> null
                            }
                            if (target != null) {
                                if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.selectTab(target)
                            }
                        },
                        onHorizontalDrag = { _, d -> dragTotal += d },
                    )
                },
            shape = RoundedCornerShape(27.dp),
        ) {
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                val secure = tab?.security?.secure == true
                val home = tab == null || tab.showHome
                IconButton(onClick = { if (!home) vm.showSiteInfo = true }) {
                    when {
                        tab?.isPrivate == true && home -> Icon(Icons.Outlined.VisibilityOff, "Private", tint = LoxryColors.VioletBright)
                        home -> Icon(Icons.Default.Search, null, tint = x.subtle)
                        secure -> Icon(Icons.Default.Lock, "Secure connection", tint = MaterialTheme.colorScheme.onSurface)
                        else -> Icon(Icons.Default.LockOpen, "Not secure", tint = LoxryColors.Warning)
                    }
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { vm.startEditing() }.padding(vertical = 6.dp, horizontal = 4.dp),
                ) {
                    Text(
                        if (home) "Search or enter address" else UrlUtils.displayHost(tab?.url).ifBlank { tab?.url.orEmpty() },
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (home) FontWeight.Normal else FontWeight.Medium),
                        color = if (home) x.subtle else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                val blocked = (tab?.trackersBlocked ?: 0) + (tab?.filterBlocked ?: 0)
                if (!home && blocked > 0) {
                    Row(
                        Modifier.clip(RoundedCornerShape(10.dp)).clickable { vm.showSiteInfo = true }.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text(" $blocked", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                TabCountButton(vm.tabs.tabs.count { it.isPrivate == (tab?.isPrivate == true) }, tab?.isPrivate == true) {
                    if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.openTabs()
                }
                IconButton(onClick = { vm.showMenu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
            }
            if (loading) {
                Box(
                    Modifier.align(if (top) Alignment.BottomStart else Alignment.TopStart).fillMaxWidth(progress).height(2.dp)
                        .background(x.brand),
                )
            }
        }
    }
}

@Composable
private fun TabCountButton(count: Int, private: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                .border(1.8.dp, if (private) LoxryColors.VioletBright else MaterialTheme.colorScheme.onSurface, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) ":D" else count.toString(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = if (private) LoxryColors.VioletBright else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun FindBar(tab: Tab, onClose: () -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    var current by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    fun find(backwards: Boolean = false) {
        val finder = tab.session?.finder ?: return
        if (text.isEmpty()) {
            finder.clear(); current = 0; total = 0; return
        }
        finder.setDisplayFlags(GeckoSession.FINDER_DISPLAY_HIGHLIGHT_ALL)
        finder.find(text, if (backwards) GeckoSession.FINDER_FIND_BACKWARDS else 0).accept({ r ->
            if (r != null) { current = r.current; total = r.total }
        }, { })
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    DisposableEffect(Unit) { onDispose { tab.session?.finder?.clear() } }
    GlassSurface(modifier.fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = { text = it; find() },
                placeholder = { Text("Find in page") },
                singleLine = true,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { find() }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Text(if (total > 0) "$current/$total" else if (text.isNotEmpty()) "0/0" else "", style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { find(backwards = true) }) { Icon(Icons.Default.KeyboardArrowUp, "Previous") }
            IconButton(onClick = { find() }) { Icon(Icons.Default.KeyboardArrowDown, "Next") }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close find") }
        }
    }
}

@Composable
private fun SearchOverlay(vm: BrowserViewModel) {
    val focus = remember { FocusRequester() }
    var field by remember { mutableStateOf(TextFieldValue(vm.query, TextRange(0, vm.query.length))) }
    val bridge = LocalBridge.current
    BackHandler { vm.editing = false }
    LaunchedEffect(Unit) {
        delay(60)
        focus.requestFocus()
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().imePadding(),
    ) {
        GlassSurface(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(27.dp)) {
            Row(Modifier.padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { vm.editing = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel") }
                TextField(
                    value = field,
                    onValueChange = { field = it; vm.onQueryChange(it.text) },
                    placeholder = { Text("Search with ${vm.engineDescriptor.name} or enter address") },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    keyboardActions = KeyboardActions(onGo = { vm.submit(field.text) }),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                if (field.text.isNotEmpty()) IconButton(onClick = { field = TextFieldValue(""); vm.onQueryChange("") }) { Icon(Icons.Default.Close, "Clear") }
                else IconButton(onClick = { vm.editing = false; bridge?.scanQr() }) { Icon(Icons.Default.QrCodeScanner, "Scan QR code") }
            }
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (field.text.isNotBlank()) {
                item {
                    SuggestionRow(Icons.Default.Search, field.text, "Search ${vm.engineDescriptor.name}", onFill = null) { vm.submit(field.text) }
                }
            }
            items(vm.suggestions) { s ->
                when (s) {
                    is Suggestion.Search -> SuggestionRow(Icons.Default.Search, s.title, null, onFill = { field = TextFieldValue(s.title, TextRange(s.title.length)); vm.onQueryChange(s.title) }) {
                        vm.submit(s.title)
                    }
                    is Suggestion.BookmarkItem -> SuggestionRow(Icons.Default.Bookmark, s.title, s.url, onFill = null) { vm.submit(s.url) }
                    is Suggestion.History -> SuggestionRow(Icons.Default.History, s.title, s.url, onFill = null) { vm.submit(s.url) }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, title: String, subtitle: String?, onFill: (() -> Unit)?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onFill != null) IconButton(onClick = onFill) { Icon(Icons.Default.NorthWest, "Edit suggestion", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun HomePage(vm: BrowserViewModel) {
    val settings by vm.settings.collectAsState()
    val shortcuts by vm.shortcuts.collectAsState()
    val topSites by vm.topSites.collectAsState()
    val totals by vm.shieldTotals.collectAsState()
    val tab = vm.tabs.selected
    val private = tab?.isPrivate == true
    val x = LocalLoxry.current
    val wallpaperOn = !private && settings.wallpaper != "none"
    // Text sits directly on the wallpaper, so its color follows the wallpaper rather than the app theme.
    val wallpaperIsDark = settings.wallpaper.startsWith("content") ||
        (com.loxry.browser.ui.components.Wallpapers.firstOrNull { it.id == settings.wallpaper }?.dark ?: x.isDark)
    val onWallpaper = if (wallpaperOn && wallpaperIsDark) Color.White
        else if (wallpaperOn) Color(0xFF141320) else MaterialTheme.colorScheme.onBackground
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (wallpaperOn) WallpaperBackground(settings.wallpaper)
        if (private) WallpaperBackground("nebula")
        LazyColumn(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(top = 56.dp, bottom = 32.dp, start = 20.dp, end = 20.dp),
        ) {
            item {
                BrandMark(64.dp)
                Spacer(Modifier.height(14.dp))
                Text(if (private) "Private browsing" else "Loxry", style = MaterialTheme.typography.headlineMedium, color = if (private) Color.White else onWallpaper)
                if (private) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Loxry won't save history, cookies or site data from private tabs. Your downloads and bookmarks are kept. Websites and your network can still see your activity.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(26.dp))
                GlassSurface(Modifier.fillMaxWidth().height(54.dp).clickable { vm.startEditing("") }, shape = RoundedCornerShape(27.dp)) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Search, null, tint = x.subtle)
                        Spacer(Modifier.width(12.dp))
                        Text("Search or enter address", color = x.subtle, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(28.dp))
            }
            if (!private) {
                val tiles = buildList<Triple<String, String, com.loxry.browser.data.db.Shortcut?>> {
                    if (settings.showShortcuts) shortcuts.forEach { add(Triple(it.title, it.url, it)) }
                    if (settings.showTopSites) topSites.filter { t -> none { it.second == t.url } }
                        .distinctBy { UrlUtils.host(it.url) }.forEach { add(Triple(it.title.ifBlank { UrlUtils.displayHost(it.url) }, it.url, null)) }
                }.take(8)
                if (tiles.isNotEmpty()) item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        tiles.chunked(4).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                row.forEach { (title, url, shortcut) ->
                                    var confirm by remember { mutableStateOf(false) }
                                    Column(
                                        Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).clickable { vm.submit(url) }.padding(vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        SiteAvatar(UrlUtils.host(url), 52.dp)
                                        Spacer(Modifier.height(6.dp))
                                        Text(title, style = MaterialTheme.typography.labelMedium, color = onWallpaper, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (shortcut != null) Text("Remove", style = MaterialTheme.typography.labelSmall, color = onWallpaper.copy(alpha = 0.5f),
                                            modifier = Modifier.clickable { confirm = true })
                                    }
                                    if (confirm && shortcut != null) {
                                        androidx.compose.material3.AlertDialog(
                                            onDismissRequest = { confirm = false },
                                            title = { Text("Remove shortcut?") },
                                            text = { Text(title) },
                                            confirmButton = { TextButton(onClick = { vm.removeShortcut(shortcut); confirm = false }) { Text("Remove") } },
                                            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                                        )
                                    }
                                }
                                repeat(4 - row.size) { Spacer(Modifier.width(76.dp)) }
                            }
                        }
                    }
                }
                if (settings.showShieldCard) item {
                    val total = totals.sumOf { it.total }
                    Spacer(Modifier.height(26.dp))
                    GlassSurface(Modifier.fillMaxWidth().clickable { vm.screen = Screen.SHIELD }, shape = RoundedCornerShape(24.dp), elevation = 4.dp) {
                        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(x.brand), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Shield, null, tint = Color.White)
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Loxry Shield", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (!settings.shieldEnabled) "Protection is off" else if (total == 0L) "Ready — blocked requests will be counted here"
                                    else "%,d ads, trackers and pop-ups blocked".format(total),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuSheet(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bookmarked by vm.bookmarkCount(tab.url).collectAsState(initial = 0)
    val bridge = LocalBridge.current
    val x = LocalLoxry.current
    val ext = vm.c.extensions
    val home = tab.showHome
    fun act(block: () -> Unit) {
        onDismiss(); block()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { act { tab.session?.goBack() } }, enabled = tab.canGoBack && !home) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                IconButton(onClick = { act { tab.session?.goForward() } }, enabled = tab.canGoForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward") }
                IconButton(onClick = { act { if (tab.loading) tab.session?.stop() else tab.session?.reload() } }, enabled = !home) {
                    Icon(if (tab.loading) Icons.Default.Close else Icons.Default.Refresh, if (tab.loading) "Stop" else "Reload")
                }
                IconButton(onClick = { vm.toggleBookmark(tab, bookmarked > 0) }, enabled = !home && UrlUtils.isHttp(tab.url)) {
                    Icon(if (bookmarked > 0) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Bookmark",
                        tint = if (bookmarked > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
                IconButton(onClick = { act { bridge?.share(tab.url, tab.displayTitle) } }, enabled = !home) { Icon(Icons.Default.Share, "Share") }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val items = listOf(
                MenuItem("New tab", Icons.Default.Add) { act { vm.newTab(false) } },
                MenuItem("Private tab", Icons.Outlined.VisibilityOff) { act { vm.newTab(true) } },
                MenuItem("Bookmarks", Icons.Default.Bookmark) { act { vm.screen = Screen.BOOKMARKS } },
                MenuItem("History", Icons.Default.History) { act { vm.screen = Screen.HISTORY } },
                MenuItem("Downloads", Icons.Default.Download) { act { vm.screen = Screen.DOWNLOADS } },
                MenuItem("Shield", Icons.Default.Shield) { act { vm.screen = Screen.SHIELD } },
                MenuItem("Extensions", Icons.Default.Extension) { act { vm.screen = Screen.EXTENSIONS } },
                MenuItem("Find in page", Icons.Outlined.FindInPage, enabled = !home) { act { vm.findInPage = true } },
                MenuItem(if (tab.desktopMode) "Mobile site" else "Desktop site", Icons.Default.DesktopWindows, active = tab.desktopMode) {
                    act { vm.tabs.setDesktopMode(tab, !tab.desktopMode) }
                },
                MenuItem("Reader view", Icons.AutoMirrored.Filled.ChromeReaderMode, enabled = tab.readerable || tab.readerActive, active = tab.readerActive) {
                    act { vm.tabs.toggleReader(tab, x.isDark) }
                },
                MenuItem("Add to home", Icons.Default.AddHome, enabled = !home && !tab.isPrivate) {
                    act { vm.addShortcut(tab.displayTitle.take(40), tab.url); vm.tabs.emit(com.loxry.browser.engine.UiEvent.Message("Added to your homepage")) }
                },
                MenuItem("Scan QR", Icons.Default.QrCodeScanner) { act { bridge?.scanQr() } },
                MenuItem("Immersive", Icons.Default.Fullscreen, enabled = !home) { act { vm.immersive = true } },
                MenuItem("Settings", Icons.Default.Settings) { act { vm.settingsPage = com.loxry.browser.ui.SettingsPage.ROOT; vm.screen = Screen.SETTINGS } },
                MenuItem("Quit", Icons.AutoMirrored.Filled.ExitToApp) { act { vm.quit { bridge?.finishApp() } } },
            )
            items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { MenuTile(it, Modifier.weight(1f)) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            val actionable = ext.extensions.filter { it.metaData.enabled && ext.actions.containsKey(it.id) }
            if (actionable.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text("Extensions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
                actionable.forEach { e ->
                    val action = ext.actions[e.id]
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { act { ext.clickAction(e) } }.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val icon = ext.icons["action:" + e.id] ?: ext.icons[e.id]
                        if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(28.dp))
                        else Icon(Icons.Default.Extension, null, Modifier.size(28.dp))
                        Spacer(Modifier.width(14.dp))
                        Text(action?.title ?: e.metaData.name ?: e.id, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        action?.badgeText?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color(action.badgeBackgroundColor ?: 0xFF8B5CF6.toInt())).padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

private data class MenuItem(val label: String, val icon: ImageVector, val enabled: Boolean = true, val active: Boolean = false, val onClick: () -> Unit)

@Composable
private fun MenuTile(item: MenuItem, modifier: Modifier) {
    val alpha = if (item.enabled) 1f else 0.35f
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled = item.enabled, onClick = item.onClick).padding(vertical = 10.dp).graphicsLayer { this.alpha = alpha },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                .background(if (item.active) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(item.icon, null, tint = if (item.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(item.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

@Composable
private fun SiteInfoSheet(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val siteSettings by vm.siteSettings.collectAsState()
    val host = tab.host
    val shieldOffHere = siteSettings.any { it.host == host && it.shieldDisabled }
    val sec = tab.security
    val runtime = vm.c.runtime
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SiteAvatar(host, 44.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(UrlUtils.displayHost(tab.url), style = MaterialTheme.typography.titleMedium)
                    Text(tab.url, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(18.dp))
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (sec?.secure == true) Icons.Default.Lock else Icons.Default.LockOpen, null,
                            tint = if (sec?.secure == true) LoxryColors.Success else LoxryColors.Warning)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when {
                                sec == null -> "Connection details unavailable"
                                sec.secure && !sec.mixedContentLoaded -> "Connection is secure"
                                sec.secure -> "Secure, but parts of this page are not"
                                else -> "Connection is not secure"
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    if (sec?.secure == true) {
                        Spacer(Modifier.height(6.dp))
                        sec.subject?.let { Text("Issued to: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        sec.issuer?.let { Text("Verified by: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        sec.validUntil?.let { Text("Valid until: ${DateFormat.getDateInstance().format(Date(it))}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    } else if (sec != null) {
                        Spacer(Modifier.height(6.dp))
                        Text("Don't enter passwords or payment details on this site.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Loxry Shield on this site", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (shieldOffHere) "Off — ads and trackers are allowed here"
                                else "${tab.trackersBlocked} trackers · ${tab.filterBlocked} ads/requests · ${tab.popupsBlocked} pop-ups blocked on this page",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = !shieldOffHere, onCheckedChange = { on ->
                            scope.launch { vm.c.shield.setSiteException(host, !on, tab.session, tab.isPrivate) }
                        })
                    }
                }
            }
            val shown = tab.permissions.filter {
                it.permission != org.mozilla.geckoview.GeckoSession.PermissionDelegate.PERMISSION_TRACKING &&
                    it.value != ContentPermission.VALUE_PROMPT
            }
            if (shown.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text("Permissions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                        shown.forEach { p ->
                            var allowed by remember(p) { mutableStateOf(p.value == ContentPermission.VALUE_ALLOW) }
                            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(PermissionController.label(p.permission), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                Switch(checked = allowed, onCheckedChange = {
                                    allowed = it
                                    runtime.storageController.setPermission(p, if (it) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
                                })
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    runtime.storageController.clearDataFromBaseDomain(UrlUtils.baseDomain(host), org.mozilla.geckoview.StorageController.ClearFlags.ALL)
                    vm.tabs.emit(com.loxry.browser.engine.UiEvent.Message("Cookies and site data cleared for ${UrlUtils.baseDomain(host)}"))
                    onDismiss()
                }) { Text("Clear cookies & site data") }
                TextButton(onClick = { vm.tabs.setDesktopMode(tab, !tab.desktopMode); onDismiss() }) {
                    Icon(Icons.Default.Public, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (tab.desktopMode) "Use mobile site" else "Always desktop site")
                }
            }
        }
    }
}
