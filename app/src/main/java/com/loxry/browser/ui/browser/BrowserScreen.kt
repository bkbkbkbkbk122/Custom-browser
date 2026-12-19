@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.loxry.browser.ui.browser

import android.content.Context
import android.graphics.Color as AColor
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ChromeReaderMode
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddHome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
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
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.drawToBitmap
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.loxry.browser.data.EngineType
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.data.ToolbarLayout
import com.loxry.browser.data.ToolbarPosition
import com.loxry.browser.engine.PermissionController
import com.loxry.browser.engine.Tab
import com.loxry.browser.engine.UiEvent
import com.loxry.browser.search.Suggestion
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.shield.ShieldManager
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.SettingsPage
import com.loxry.browser.ui.components.BrandMark
import com.loxry.browser.ui.components.GlassSurface
import com.loxry.browser.ui.components.SiteAvatar
import com.loxry.browser.ui.components.WallpaperBackground
import com.loxry.browser.ui.components.Wallpapers
import com.loxry.browser.ui.components.wallpaperIsDark
import com.loxry.browser.ui.theme.LocalLoxry
import com.loxry.browser.ui.theme.LoxryColors
import com.loxry.browser.ui.theme.accentFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoView
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

/** Holder so non-composable callbacks (BackHandler lambdas) can reach the Activity bridge. */
object LocalBridgeHolder {
    var bridge: com.loxry.browser.ui.ActivityBridge? = null
}

@Composable
fun BrowserChrome(vm: BrowserViewModel) {
    val settings by vm.settings.collectAsState()
    val tab = vm.tabs.selected
    val haptics = LocalHapticFeedback.current
    val hideChrome = vm.tabs.fullscreen || vm.immersive
    val brave = settings.toolbarLayout == ToolbarLayout.BRAVE
    val home = tab == null || tab.showHome
    val barsHidden = vm.tabs.barsHidden && !home && !vm.findInPage
    // On the homepage the wallpaper runs edge to edge, behind transparent bars.
    val homeWallpaper = if (home && tab != null) (if (tab.isPrivate) "nebula" else vm.wallpaperFor(tab, settings)) else "none"
    val onWallpaper = homeWallpaper != "none"
    val lightContent = onWallpaper && wallpaperIsDark(homeWallpaper)
    val view = androidx.compose.ui.platform.LocalView.current
    val darkTheme = LocalLoxry.current.isDark
    val overlayScreen = vm.screen != Screen.BROWSER || vm.editing
    androidx.compose.runtime.SideEffect {
        val window = (view.context as? android.app.Activity)?.window ?: return@SideEffect
        val lightIcons = if (overlayScreen) darkTheme else if (onWallpaper) lightContent else darkTheme
        androidx.core.view.WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !lightIcons
            isAppearanceLightNavigationBars = !lightIcons
        }
    }

    BackHandler(enabled = vm.screen == Screen.BROWSER && !vm.editing) {
        when {
            vm.findInPage -> vm.findInPage = false
            vm.tabs.fullscreen && tab != null -> vm.tabs.exitFullscreen(tab)
            vm.immersive -> vm.immersive = false
            !vm.goBack() -> LocalBridgeHolder.bridge?.moveToBack()
        }
    }

    Box(Modifier.fillMaxSize().background(if (tab?.isPrivate == true && home) Color.Black else MaterialTheme.colorScheme.background)) {
        if (onWallpaper) WallpaperBackground(homeWallpaper)
        Column(
            Modifier
                .fillMaxSize()
                .then(if (hideChrome) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
                .imePadding(),
        ) {
            if (!hideChrome) {
                if (brave) {
                    AnimatedVisibility(!barsHidden, enter = expandVertically(), exit = shrinkVertically()) { BarColors(onWallpaper, lightContent) { TopBar(vm, tab, settings.swipeToSwitchTabs, onWallpaper, lightContent) } }
                } else if (settings.toolbarPosition == ToolbarPosition.TOP) {
                    CompactBar(vm, tab, settings.swipeToSwitchTabs, settings.haptics, top = true)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                EngineHost(vm, tab, settings.pullToRefresh, visible = !home)
                if (tab != null && tab.showHome) HomePage(vm, homeWallpaper)
                if (vm.findInPage && tab != null) FindBar(vm, tab, onClose = { vm.findInPage = false }, modifier = Modifier.align(Alignment.TopCenter))
                if (vm.immersive && !vm.tabs.fullscreen) {
                    Surface(
                        onClick = { vm.immersive = false; if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
                        shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp).navigationBarsPadding(),
                    ) { Text("Exit immersive", color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) }
                }
            }
            if (!hideChrome) {
                if (brave) {
                    AnimatedVisibility(!barsHidden, enter = expandVertically(), exit = shrinkVertically()) { BarColors(onWallpaper, lightContent) { BottomNav(vm, tab, settings.haptics, onWallpaper) } }
                } else if (settings.toolbarPosition != ToolbarPosition.TOP) {
                    CompactBar(vm, tab, settings.swipeToSwitchTabs, settings.haptics, top = false)
                }
            }
        }
        vm.tabs.customView?.let { CustomViewOverlay(it) }
    }

    if (vm.showMenu && tab != null) MenuSheet(vm, tab, onDismiss = { vm.showMenu = false })
    if (vm.showSiteInfo && tab != null) SiteInfoSheet(vm, tab, onDismiss = { vm.showSiteInfo = false })
    if (vm.showShields && tab != null) ShieldsPanel(vm, tab, onDismiss = { vm.showShields = false })
    AnimatedVisibility(vm.editing, enter = fadeIn(), exit = fadeOut()) { SearchOverlay(vm) }
}

// ------------------------------------------------------------------------------------------- engine host

@Composable
private fun EngineHost(vm: BrowserViewModel, tab: Tab?, pullToRefresh: Boolean, visible: Boolean) {
    val bg = MaterialTheme.colorScheme.background.toArgb()
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val surface = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
    val context = LocalContext.current
    val holder = remember { EngineViews(context) }
    DisposableEffect(Unit) {
        vm.geckoView = holder.gecko
        vm.webContainer = holder.web
        onDispose {
            vm.geckoView = null
            vm.webContainer = null
            holder.gecko.releaseSession()
            holder.web.removeAllViews()
        }
    }
    LaunchedEffect(bg) {
        holder.gecko.coverUntilFirstPaint(bg)
        holder.web.setBackgroundColor(bg)
    }
    listOf(holder.geckoRefresh, holder.webRefresh).forEach { r ->
        r.isEnabled = pullToRefresh
        r.setColorSchemeColors(accent)
        r.setProgressBackgroundColorSchemeColor(surface)
        r.setOnRefreshListener {
            vm.tabs.selected?.let { vm.tabs.reload(it) }
            r.postDelayed({ r.isRefreshing = false }, 700)
        }
    }
    holder.geckoRefresh.setOnChildScrollUpCallback { _, _ -> (vm.tabs.selected?.scrollY ?: 0) > 0 }
    holder.webRefresh.setOnChildScrollUpCallback { _, _ -> vm.tabs.selected?.webView?.canScrollVertically(-1) == true }

    LaunchedEffect(tab?.id) {
        val t = tab ?: return@LaunchedEffect
        // Live preview of the outgoing tab for the tab overview (covers tabs opened by pages, too).
        val outgoingWeb = holder.web.getChildAt(0) as? WebView
        val outgoing = vm.tabs.tabs.firstOrNull {
            (outgoingWeb != null && it.webView === outgoingWeb) ||
                (holder.geckoRefresh.visibility == android.view.View.VISIBLE && holder.gecko.session != null && it.session === holder.gecko.session)
        }
        if (outgoing != null && outgoing !== t && !outgoing.showHome) {
            if (outgoing.isChromium && outgoingWeb != null && outgoingWeb.width > 0 && outgoingWeb.height > 0) {
                runCatching { vm.tabs.setThumbnail(outgoing, outgoingWeb.drawToBitmap()) }
            } else if (!outgoing.isChromium) {
                kotlinx.coroutines.withTimeoutOrNull(400) { holder.gecko.capturePixels().awaitValue() }?.let { vm.tabs.setThumbnail(outgoing, it) }
            }
        }
        if (t.isChromium) {
            vm.tabs.ensureLive(t)
            val wv = t.webView ?: return@LaunchedEffect
            holder.geckoRefresh.visibility = android.view.View.GONE
            holder.webRefresh.visibility = android.view.View.VISIBLE
            if (wv.parent !== holder.web) {
                holder.web.removeAllViews()
                (wv.parent as? ViewGroup)?.removeView(wv)
                holder.web.addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
            if (holder.gecko.session != null) holder.gecko.releaseSession()
        } else {
            val session: GeckoSession = t.session ?: vm.tabs.ensureSession(t)
            var tries = 0
            while (!session.isOpen && tries++ < 150) delay(16)
            if (!session.isOpen) return@LaunchedEffect
            holder.web.removeAllViews()
            holder.webRefresh.visibility = android.view.View.GONE
            holder.geckoRefresh.visibility = android.view.View.VISIBLE
            if (holder.gecko.session !== session) {
                holder.gecko.releaseSession()
                holder.gecko.setSession(session)
            }
        }
    }
    AndroidView(
        factory = { holder.root },
        update = { it.visibility = if (visible) android.view.View.VISIBLE else android.view.View.INVISIBLE },
        modifier = Modifier.fillMaxSize(),
    )
}

/** Content colors for bars drawn over the homepage wallpaper. */
@Composable
private fun BarColors(onWallpaper: Boolean, light: Boolean, content: @Composable () -> Unit) {
    if (!onWallpaper) { content(); return }
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides if (light) Color.White else Color(0xFF141320),
        content = content,
    )
}

private suspend fun <T> org.mozilla.geckoview.GeckoResult<T>.awaitValue(): T? =
    kotlinx.coroutines.suspendCancellableCoroutine { cont ->
        accept({ v -> if (cont.isActive) cont.resumeWith(Result.success(v)) }, { if (cont.isActive) cont.resumeWith(Result.success(null)) })
    }

private class EngineViews(context: Context) {
    val gecko = GeckoView(context).apply {
        layoutParams = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
    val geckoRefresh = SwipeRefreshLayout(context).apply { addView(gecko) }
    val web = FrameLayout(context)
    val webRefresh = SwipeRefreshLayout(context).apply { addView(web); visibility = android.view.View.GONE }
    val root = FrameLayout(context).apply {
        addView(geckoRefresh, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        addView(webRefresh, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}

/** Grabs a preview of the page currently on screen (either engine) for the tab overview. */
fun captureVisible(vm: BrowserViewModel, done: () -> Unit) {
    val tab = vm.tabs.selected
    if (tab == null || tab.showHome) { done(); return }
    val wv = vm.webContainer?.getChildAt(0) as? WebView
    if (tab.isChromium && wv != null && wv === tab.webView && wv.width > 0 && wv.height > 0) {
        runCatching { vm.tabs.setThumbnail(tab, wv.drawToBitmap()) }
        done(); return
    }
    val g = vm.geckoView
    if (!tab.isChromium && g != null && g.session != null && g.session === tab.session) {
        g.capturePixels().accept({ bmp -> if (bmp != null) vm.tabs.setThumbnail(tab, bmp); done() }, { done() })
        return
    }
    done()
}

@Composable
private fun CustomViewOverlay(view: android.view.View) {
    AndroidView(
        factory = { ctx -> FrameLayout(ctx).apply { setBackgroundColor(AColor.BLACK) } },
        update = { fl ->
            if (fl.childCount == 0 || fl.getChildAt(0) !== view) {
                fl.removeAllViews()
                (view.parent as? ViewGroup)?.removeView(view)
                fl.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

// ------------------------------------------------------------------------------------------- bars

@Composable
private fun SecurityIcon(tab: Tab?, onClick: () -> Unit) {
    val x = LocalLoxry.current
    val home = tab == null || tab.showHome
    IconButton(onClick = onClick, enabled = !home || tab?.isPrivate == true) {
        when {
            tab?.isPrivate == true && home -> Icon(Icons.Outlined.VisibilityOff, "Private", tint = LoxryColors.VioletBright)
            home -> Icon(Icons.Default.Search, null, tint = androidx.compose.material3.LocalContentColor.current.copy(alpha = 0.8f))
            tab?.security?.secure == true -> Icon(Icons.Default.Lock, "Connection is secure", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(19.dp))
            else -> Icon(Icons.Default.LockOpen, "Not secure", tint = LoxryColors.Warning, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun TopBar(vm: BrowserViewModel, tab: Tab?, swipeTabs: Boolean, onWallpaper: Boolean = false, light: Boolean = false) {
    val x = LocalLoxry.current
    val home = tab == null || tab.showHome
    val progress by animateFloatAsState((tab?.progress ?: 0) / 100f, label = "progress")
    val siteSettings by vm.siteSettings.collectAsState()
    val settings by vm.settings.collectAsState()
    val shieldOff = tab != null && siteSettings.any { it.host == tab.host && it.shieldDisabled }
    val pill = when {
        onWallpaper && light -> Color.White.copy(alpha = 0.18f)
        onWallpaper -> Color.White.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val hintColor = if (onWallpaper && light) Color.White.copy(alpha = 0.8f) else x.subtle
    Column(Modifier.fillMaxWidth().background(if (onWallpaper) Color.Transparent else MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f)
                    .height(46.dp)
                    .clip(RoundedCornerShape(23.dp))
                    .background(pill)
                    .swipeTabs(vm, tab, swipeTabs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SecurityIcon(tab) { if (!home) vm.showSiteInfo = true }
                Text(
                    if (home) "Search or type a URL" else UrlUtils.displayHost(tab?.url).ifBlank { tab?.url.orEmpty() },
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (home) FontWeight.Normal else FontWeight.Medium),
                    color = if (home) hintColor else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clickable { vm.startEditing() }.padding(vertical = 12.dp),
                )
                if (!home && tab != null) IconButton(onClick = { if (tab.loading) vm.tabs.stop(tab) else vm.tabs.reload(tab) }) {
                    Icon(if (tab.loading) Icons.Default.Close else Icons.Default.Refresh, if (tab.loading) "Stop" else "Reload", modifier = Modifier.size(20.dp))
                }
            }
            ShieldButton(
                count = if (home) 0 else (tab?.trackersBlocked ?: 0) + (tab?.filterBlocked ?: 0),
                active = settings.shieldEnabled && !shieldOff,
            ) { if (tab != null) vm.showShields = true }
        }
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (tab?.loading == true) Box(Modifier.fillMaxWidth(progress).height(2.dp).background(x.brand))
        }
    }
}

@Composable
private fun ShieldButton(count: Int, active: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(
            if (active) Icons.Default.Shield else Icons.Outlined.Shield, "Loxry Shields",
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(26.dp),
        )
        if (count > 0 && active) {
            Text(
                if (count > 99) "99+" else count.toString(),
                fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 2.dp).clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
private fun BottomNav(vm: BrowserViewModel, tab: Tab?, hapticsOn: Boolean, onWallpaper: Boolean = false) {
    val haptics = LocalHapticFeedback.current
    val x = LocalLoxry.current
    val home = tab == null || tab.showHome
    val private = tab?.isPrivate == true
    Column(Modifier.fillMaxWidth().background(if (onWallpaper) Color.Transparent else MaterialTheme.colorScheme.background)) {
        if (!onWallpaper) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        Row(Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.goBack() }, enabled = !home) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            IconButton(onClick = { tab?.let { vm.tabs.goForward(it) } }, enabled = tab?.canGoForward == true && !home) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward") }
            Box(
                Modifier.size(46.dp).clip(CircleShape).background(x.brand)
                    .combinedClickable(
                        onClick = { if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); vm.newTab(private) },
                        onLongClick = { if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.LongPress); vm.newTab(!private) },
                    ),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Add, "New tab", tint = Color.White) }
            TabCountButton(vm.tabs.tabs.count { it.isPrivate == private }, private) {
                if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                vm.openTabs()
            }
            IconButton(onClick = { vm.showMenu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
        }
    }
}

private fun Modifier.swipeTabs(vm: BrowserViewModel, tab: Tab?, enabled: Boolean): Modifier = if (!enabled) this else pointerInput(tab?.id) {
    var total = 0f
    detectHorizontalDragGestures(
        onDragStart = { total = 0f },
        onDragEnd = {
            val list = vm.tabs.tabs.filter { it.isPrivate == (tab?.isPrivate == true) }
            val i = list.indexOf(tab)
            val target = when {
                total < -120 -> list.getOrNull(i + 1)
                total > 120 -> list.getOrNull(i - 1)
                else -> null
            }
            if (target != null) vm.selectTab(target)
        },
        onHorizontalDrag = { _, d -> total += d },
    )
}

@Composable
private fun CompactBar(vm: BrowserViewModel, tab: Tab?, swipeTabs: Boolean, hapticsOn: Boolean, top: Boolean) {
    val haptics = LocalHapticFeedback.current
    val x = LocalLoxry.current
    val progress by animateFloatAsState(((tab?.progress ?: 0) / 100f), label = "progress")
    val home = tab == null || tab.showHome
    Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
        GlassSurface(Modifier.fillMaxWidth().height(54.dp).swipeTabs(vm, tab, swipeTabs), shape = RoundedCornerShape(27.dp)) {
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SecurityIcon(tab) { if (!home) vm.showSiteInfo = true }
                Text(
                    if (home) "Search or type a URL" else UrlUtils.displayHost(tab?.url).ifBlank { tab?.url.orEmpty() },
                    style = MaterialTheme.typography.bodyLarge, color = if (home) x.subtle else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { vm.startEditing() }.padding(vertical = 12.dp, horizontal = 4.dp),
                )
                val blocked = (tab?.trackersBlocked ?: 0) + (tab?.filterBlocked ?: 0)
                if (!home) ShieldButton(blocked, true) { vm.showShields = true }
                TabCountButton(vm.tabs.tabs.count { it.isPrivate == (tab?.isPrivate == true) }, tab?.isPrivate == true) {
                    if (hapticsOn) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    vm.openTabs()
                }
                IconButton(onClick = { vm.showMenu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
            }
            if (tab?.loading == true) Box(Modifier.align(if (top) Alignment.BottomStart else Alignment.TopStart).fillMaxWidth(progress).height(2.dp).background(x.brand))
        }
    }
}

@Composable
private fun TabCountButton(count: Int, private: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                .border(1.8.dp, if (private) LoxryColors.VioletBright else androidx.compose.material3.LocalContentColor.current, RoundedCornerShape(7.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (count > 99) ":D" else count.toString(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = if (private) LoxryColors.VioletBright else androidx.compose.material3.LocalContentColor.current)
        }
    }
}

@Composable
private fun FindBar(vm: BrowserViewModel, tab: Tab, onClose: () -> Unit, modifier: Modifier) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    DisposableEffect(Unit) { onDispose { vm.tabs.clearFind(tab) } }
    GlassSurface(modifier.fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(20.dp)) {
        Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = text,
                onValueChange = { text = it; vm.tabs.find(tab, it, backwards = false, newSearch = true) },
                placeholder = { Text("Find in page") },
                singleLine = true,
                colors = TextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.tabs.find(tab, text, backwards = false, newSearch = false) }),
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
            Text(if (tab.findTotal > 0) "${tab.findCurrent}/${tab.findTotal}" else if (text.isNotEmpty()) "0/0" else "", style = MaterialTheme.typography.labelMedium)
            IconButton(onClick = { vm.tabs.find(tab, text, backwards = true, newSearch = false) }) { Icon(Icons.Default.KeyboardArrowUp, "Previous") }
            IconButton(onClick = { vm.tabs.find(tab, text, backwards = false, newSearch = false) }) { Icon(Icons.Default.KeyboardArrowDown, "Next") }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close find") }
        }
    }
}

// ------------------------------------------------------------------------------------------- search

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
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.editing = false }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Cancel") }
            Row(
                Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(25.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextField(
                    value = field,
                    onValueChange = { field = it; vm.onQueryChange(it.text) },
                    placeholder = { Text("Search ${vm.engineDescriptor.name} or type a URL", maxLines = 1, overflow = TextOverflow.Ellipsis) },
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
            if (field.text.isNotBlank()) item {
                SuggestionRow(Icons.Default.Search, field.text, "Search ${vm.engineDescriptor.name}", onFill = null) { vm.submit(field.text) }
            }
            items(vm.suggestions) { s ->
                when (s) {
                    is Suggestion.Search -> SuggestionRow(Icons.Default.Search, s.title, null, onFill = { field = TextFieldValue(s.title, TextRange(s.title.length)); vm.onQueryChange(s.title) }) { vm.submit(s.title) }
                    is Suggestion.BookmarkItem -> SuggestionRow(Icons.Default.Bookmark, s.title, s.url, onFill = null) { vm.submit(s.url) }
                    is Suggestion.History -> SuggestionRow(Icons.Default.History, s.title, s.url, onFill = null) { vm.submit(s.url) }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(icon: ImageVector, title: String, subtitle: String?, onFill: (() -> Unit)?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onFill != null) IconButton(onClick = onFill) { Icon(Icons.Default.NorthWest, "Edit suggestion", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

// ------------------------------------------------------------------------------------------- homepage

@Composable
private fun HomePage(vm: BrowserViewModel, wallpaper: String) {
    val settings by vm.settings.collectAsState()
    val shortcuts by vm.shortcuts.collectAsState()
    val topSites by vm.topSites.collectAsState()
    val totals by vm.shieldTotals.collectAsState()
    val today by vm.shieldToday.collectAsState()
    val tab = vm.tabs.selected
    val private = tab?.isPrivate == true
    val bridge = LocalBridge.current
    val onImage = private || (wallpaper != "none" && wallpaperIsDark(wallpaper))
    val fg = if (onImage) Color.White else if (wallpaper == "none") MaterialTheme.colorScheme.onBackground else Color(0xFF141320)
    val shadow = if (onImage) Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 12f) else null
    val statAccent = if (onImage) accentFor(settings.accent).dark else MaterialTheme.colorScheme.primary
    val now by produceState(Calendar.getInstance()) { while (true) { value = Calendar.getInstance(); delay(15_000) } }

    Box(Modifier.fillMaxSize().background(if (wallpaper != "none") Color.Transparent else MaterialTheme.colorScheme.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!private && settings.showShieldCard) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { vm.screen = Screen.SHIELD }.padding(vertical = 6.dp)) {
                    Stat("%,d".format(totals.filter { it.category != ShieldManager.CAT_POPUPS }.sumOf { it.total }), "Ads & trackers\nblocked", statAccent, fg, shadow, Modifier.weight(1f))
                    Stat("%,d".format(today), "Blocked\ntoday", fg, fg, shadow, Modifier.weight(1f))
                    Stat("%,d".format(totals.firstOrNull { it.category == ShieldManager.CAT_POPUPS }?.total ?: 0L), "Pop-ups\nblocked", fg, fg, shadow, Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(if (private) 80.dp else 40.dp))
            if (private) {
                BrandMark(72.dp)
                Spacer(Modifier.height(14.dp))
                Text("Private browsing", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Loxry won't save history, cookies or site data from private tabs. Downloads and bookmarks are kept. Websites and your network can still see your activity.",
                    style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center,
                )
            } else {
                val hour = now.get(Calendar.HOUR_OF_DAY)
                Text(
                    DateFormat.getTimeInstance(DateFormat.SHORT).format(now.time),
                    style = TextStyle(fontSize = 64.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp, color = fg, shadow = shadow),
                )
                Text(
                    when (hour) { in 5..11 -> "Good morning"; in 12..17 -> "Good afternoon"; in 18..22 -> "Good evening"; else -> "Good night" },
                    style = MaterialTheme.typography.titleMedium.copy(shadow = shadow), color = fg.copy(alpha = 0.85f),
                )
            }
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth().widthIn(max = 640.dp).height(54.dp).clip(RoundedCornerShape(27.dp))
                    .background(if (onImage) Color.White.copy(alpha = 0.94f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { vm.startEditing("") }.padding(start = 18.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrandMark(24.dp)
                Spacer(Modifier.width(12.dp))
                val hint = if (onImage) Color(0xFF55536A) else LocalLoxry.current.subtle
                Text("Search ${vm.engineDescriptor.name} or type a URL", color = hint, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                IconButton(onClick = { bridge?.scanQr() }) { Icon(Icons.Default.QrCodeScanner, "Scan QR code", tint = hint) }
            }
            Spacer(Modifier.height(30.dp))
            if (!private) {
                val tiles = buildList<Triple<String, String, com.loxry.browser.data.db.Shortcut?>> {
                    if (settings.showShortcuts) shortcuts.forEach { add(Triple(it.title, it.url, it)) }
                    if (settings.showTopSites) topSites.filter { t -> none { UrlUtils.host(it.second) == UrlUtils.host(t.url) } }
                        .distinctBy { UrlUtils.host(it.url) }.forEach { add(Triple(it.title.ifBlank { UrlUtils.displayHost(it.url) }, it.url, null)) }
                }.take(8)
                tiles.chunked(4).forEach { row ->
                    Row(Modifier.fillMaxWidth().widthIn(max = 640.dp).padding(bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { (title, url, shortcut) -> HomeTile(vm, title, url, shortcut, fg, onImage) }
                        repeat(4 - row.size) { Spacer(Modifier.width(72.dp)) }
                    }
                }
            }
            Spacer(Modifier.height(64.dp))
        }
        if (!private) Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val credit = when {
                wallpaper.startsWith("file://") && vm.dailyCredit != null -> vm.dailyCredit!!
                wallpaper == "none" -> ""
                else -> Wallpapers.firstOrNull { it.id == wallpaper }?.let { "${it.name} · Loxry original" } ?: "Your photo"
            }
            Text(credit, style = MaterialTheme.typography.labelSmall.copy(shadow = shadow), color = fg.copy(alpha = 0.8f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (wallpaper != "none") HomeChip(Icons.Default.Shuffle, "Shuffle wallpaper", onImage) { vm.shuffleWallpaper(tab) }
            Spacer(Modifier.width(8.dp))
            HomeChip(Icons.Default.Palette, "Customize", onImage) { vm.settingsPage = SettingsPage.APPEARANCE; vm.screen = Screen.SETTINGS }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, valueColor: Color, fg: Color, shadow: Shadow?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, shadow = shadow, letterSpacing = (-0.5).sp), color = valueColor)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(shadow = shadow), color = fg.copy(alpha = 0.8f), textAlign = TextAlign.Center)
    }
}

@Composable
private fun HomeChip(icon: ImageVector, desc: String, onImage: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).clip(CircleShape)
            .background(if (onImage) Color.Black.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, desc, tint = if (onImage) Color.White else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(19.dp)) }
}

@Composable
private fun HomeTile(vm: BrowserViewModel, title: String, url: String, shortcut: com.loxry.browser.data.db.Shortcut?, fg: Color, onImage: Boolean) {
    var confirm by remember { mutableStateOf(false) }
    Column(
        Modifier.width(72.dp).clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = { vm.submit(url) }, onLongClick = { if (shortcut != null) confirm = true })
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(58.dp).clip(RoundedCornerShape(18.dp))
                .background(if (onImage) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, if (onImage) Color.White.copy(alpha = 0.18f) else Color.Transparent, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { SiteAvatar(UrlUtils.host(url), 36.dp) }
        Spacer(Modifier.height(6.dp))
        Text(title, style = MaterialTheme.typography.labelMedium.copy(shadow = if (onImage) Shadow(Color.Black.copy(alpha = 0.5f), blurRadius = 8f) else null),
            color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

// ------------------------------------------------------------------------------------------- menu

@Composable
private fun MenuSheet(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val bookmarked by vm.bookmarkCount(tab.url).collectAsState(initial = 0)
    val settings by vm.settings.collectAsState()
    val bridge = LocalBridge.current
    val x = LocalLoxry.current
    val ext = vm.c.extensions
    val home = tab.showHome
    val other = if (tab.isChromium) EngineType.GECKO else EngineType.CHROMIUM
    fun act(block: () -> Unit) {
        onDismiss(); block()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                IconButton(onClick = { act { vm.tabs.goBack(tab) } }, enabled = tab.canGoBack && !home) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                IconButton(onClick = { act { vm.tabs.goForward(tab) } }, enabled = tab.canGoForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Forward") }
                IconButton(onClick = { act { if (tab.loading) vm.tabs.stop(tab) else vm.tabs.reload(tab) } }, enabled = !home) {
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
                MenuItem(if (tab.desktopMode) "Mobile site" else "Desktop site", Icons.Default.DesktopWindows, enabled = !home, active = tab.desktopMode) {
                    act { vm.tabs.setDesktopMode(tab, !tab.desktopMode) }
                },
                MenuItem("Reader view", Icons.AutoMirrored.Filled.ChromeReaderMode, enabled = tab.readerable || tab.readerActive, active = tab.readerActive) {
                    act { vm.tabs.toggleReader(tab, x.isDark) }
                },
                MenuItem("Translate", Icons.Default.Translate, enabled = !home && UrlUtils.isHttp(tab.url)) { act { vm.translate(tab) } },
                MenuItem("Save PDF", Icons.Default.PictureAsPdf, enabled = !home) { act { bridge?.printPage(tab) } },
                MenuItem("Dark sites", Icons.Default.DarkMode, enabled = tab.isChromium, active = settings.webDarkMode && tab.isChromium) {
                    act { vm.set(K.webDarkMode, !settings.webDarkMode) }
                },
                MenuItem("Use ${other.label}", Icons.Default.SwapHoriz, enabled = !home) { act { vm.tabs.switchEngine(tab, other) } },
                MenuItem("Add to home", Icons.Default.AddHome, enabled = !home && !tab.isPrivate) {
                    act { vm.addShortcut(tab.displayTitle.take(40), tab.url); vm.tabs.emit(UiEvent.Message("Added to your homepage")) }
                },
                MenuItem("Scan QR", Icons.Default.QrCodeScanner) { act { bridge?.scanQr() } },
                MenuItem("Immersive", Icons.Default.Fullscreen, enabled = !home) { act { vm.immersive = true } },
                MenuItem("Settings", Icons.Default.Settings) { act { vm.settingsPage = SettingsPage.ROOT; vm.screen = Screen.SETTINGS } },
                MenuItem("Quit", Icons.AutoMirrored.Filled.ExitToApp) { act { vm.quit { bridge?.finishApp() } } },
            )
            items.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { MenuTile(it, Modifier.weight(1f)) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Text(
                "This tab runs on ${tab.engine.label}" + if (tab.isChromium) " · extensions need Gecko" else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp), textAlign = TextAlign.Center,
            )
            val actionable = if (tab.isChromium) emptyList() else ext.extensions.filter { it.metaData.enabled && ext.actions.containsKey(it.id) }
            if (actionable.isNotEmpty()) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Text("Extensions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp))
                actionable.forEach { e ->
                    val action = ext.actions[e.id]
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { act { ext.clickAction(e) } }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val icon = ext.icons["action:" + e.id] ?: ext.icons[e.id]
                        if (icon != null) androidx.compose.foundation.Image(icon, null, Modifier.size(28.dp)) else Icon(Icons.Default.Extension, null, Modifier.size(28.dp))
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

// ------------------------------------------------------------------------------------------- shields & site info

@Composable
private fun ShieldsPanel(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val siteSettings by vm.siteSettings.collectAsState()
    val host = tab.host
    val off = siteSettings.any { it.host == host && it.shieldDisabled }
    val up = settings.shieldEnabled && !off
    val x = LocalLoxry.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 18.dp).padding(bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SiteAvatar(host, 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(UrlUtils.displayHost(tab.url).ifBlank { "This page" }, style = MaterialTheme.typography.titleMedium)
                    Text("Running on ${tab.engine.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(if (up) x.brand else SolidColor(MaterialTheme.colorScheme.surfaceContainerHighest))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (up) Icons.Default.Shield else Icons.Outlined.Shield, null, tint = if (up) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (up) "Shields are UP" else "Shields are DOWN", style = MaterialTheme.typography.titleLarge, color = if (up) Color.White else MaterialTheme.colorScheme.onSurface)
                        Text(if (up) "for $host" else if (!settings.shieldEnabled) "Loxry Shield is off everywhere" else "Ads and trackers allowed on $host",
                            style = MaterialTheme.typography.bodySmall, color = if (up) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = up, enabled = settings.shieldEnabled && host.isNotBlank(),
                        onCheckedChange = { on -> scope.launch { vm.c.shield.setSiteException(host, !on, tab.session, tab.isPrivate); tab.webView?.reload() } },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color.White.copy(alpha = 0.35f), checkedThumbColor = Color.White),
                    )
                }
                if (up) {
                    Spacer(Modifier.height(16.dp))
                    Text("${tab.trackersBlocked + tab.filterBlocked}", style = TextStyle(fontSize = 44.sp, fontWeight = FontWeight.Bold, color = Color.White))
                    Text("ads, trackers and requests blocked on this page", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
                }
            }
            Spacer(Modifier.height(14.dp))
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    PanelRow("Ads & trackers (filter lists)", tab.filterBlocked.toString())
                    if (!tab.isChromium) PanelRow("Tracking protection (Gecko)", tab.trackersBlocked.toString())
                    PanelRow("Pop-ups blocked", tab.popupsBlocked.toString())
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("Protection level", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(ShieldLevel.STANDARD to "Standard", ShieldLevel.AGGRESSIVE to "Aggressive", ShieldLevel.CUSTOM to "Custom").forEach { (lvl, label) ->
                    val sel = settings.shieldLevel == lvl
                    Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { vm.set(K.shieldLevel, lvl.name) }.padding(horizontal = 16.dp, vertical = 10.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = { onDismiss(); vm.screen = Screen.SHIELD }) { Text("Open Shield dashboard") }
        }
    }
}

@Composable
private fun PanelRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun SiteInfoSheet(vm: BrowserViewModel, tab: Tab, onDismiss: () -> Unit) {
    val host = tab.host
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
                Column(Modifier.padding(16.dp).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (sec?.secure == true) Icons.Default.Lock else Icons.Default.LockOpen, null, tint = if (sec?.secure == true) LoxryColors.Success else LoxryColors.Warning)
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
            val shown = tab.permissions.filter {
                it.permission != GeckoSession.PermissionDelegate.PERMISSION_TRACKING && it.value != ContentPermission.VALUE_PROMPT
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
                TextButton(onClick = { vm.clearSiteData(tab); onDismiss() }) { Text("Clear cookies & site data") }
                TextButton(onClick = { vm.tabs.setDesktopMode(tab, !tab.desktopMode); onDismiss() }) {
                    Icon(Icons.Default.Public, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
                    Text(if (tab.desktopMode) "Use mobile site" else "Always desktop site")
                }
            }
        }
    }
}
