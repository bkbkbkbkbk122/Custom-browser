package com.loxry.browser.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.loxry.browser.ui.components.BrandMark
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.loxry.browser.engine.UiEvent
import com.loxry.browser.ui.browser.BrowserChrome
import com.loxry.browser.ui.browser.LocalBridgeHolder
import com.loxry.browser.ui.dialogs.BrowserDialogs
import com.loxry.browser.ui.extensions.ExtensionsScreen
import com.loxry.browser.ui.library.BookmarksScreen
import com.loxry.browser.ui.library.DownloadsScreen
import com.loxry.browser.ui.library.HistoryScreen
import com.loxry.browser.ui.onboarding.Onboarding
import com.loxry.browser.ui.settings.SettingsScreen
import com.loxry.browser.ui.shield.ShieldScreen
import com.loxry.browser.ui.tabs.TabsScreen
import com.loxry.browser.ui.theme.LoxryTheme
import kotlinx.coroutines.launch

/** What the UI needs from the hosting Activity. */
interface ActivityBridge {
    fun openExternal(uri: String)
    fun scanQr()
    fun share(url: String, title: String)
    fun finishApp()
    fun moveToBack()
    fun pickWallpaper()
    fun pickXpi()
    fun requestDefaultBrowser()
    fun isDefaultBrowser(): Boolean
    fun authenticate(reason: String, onSuccess: () -> Unit)
    fun openUri(uri: android.net.Uri, mime: String)
    fun printPage(tab: com.loxry.browser.engine.Tab)
}

val LocalBridge = staticCompositionLocalOf<ActivityBridge?> { null }

@Composable
fun LoxryRoot(vm: BrowserViewModel, bridge: ActivityBridge) {
    val settings by vm.settings.collectAsState()
    val privateChrome = vm.tabs.selected?.isPrivate == true && vm.screen == Screen.BROWSER
    LocalBridgeHolder.bridge = bridge
    LoxryTheme(settings.theme, settings.dynamicColor, privateMode = privateChrome, accentId = settings.accent) {
        CompositionLocalProvider(LocalBridge provides bridge) {
            val snackbar = remember { SnackbarHostState() }
            LaunchedEffect(Unit) {
                vm.tabs.events.collect { e ->
                    when (e) {
                        is UiEvent.Message -> launch {
                            snackbar.currentSnackbarData?.dismiss()
                            val r = snackbar.showSnackbar(e.text, e.actionLabel, duration = SnackbarDuration.Short)
                            if (r == SnackbarResult.ActionPerformed) e.action?.invoke()
                        }
                        is UiEvent.OpenExternal -> bridge.openExternal(e.uri)
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                if (!settings.onboardingDone) {
                    Onboarding(vm)
                } else {
                    BrowserChrome(vm)
                    AnimatedVisibility(vm.screen == Screen.TABS, enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.94f), exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f)) { TabsScreen(vm) }
                    Overlay(vm.screen == Screen.HISTORY) { HistoryScreen(vm) }
                    Overlay(vm.screen == Screen.BOOKMARKS) { BookmarksScreen(vm) }
                    Overlay(vm.screen == Screen.DOWNLOADS) { DownloadsScreen(vm) }
                    Overlay(vm.screen == Screen.SHIELD) { ShieldScreen(vm) }
                    Overlay(vm.screen == Screen.EXTENSIONS) { ExtensionsScreen(vm) }
                    Overlay(vm.screen == Screen.SETTINGS) { SettingsScreen(vm) }
                    BrowserDialogs(vm)
                }
                if (vm.appLocked) LockOverlay { bridge.authenticate("Unlock Loxry") { vm.appLocked = false } }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 76.dp))
            }
        }
    }
}

@Composable
private fun LockOverlay(onUnlock: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BrandMark(88.dp)
        Spacer(Modifier.height(20.dp))
        Text("Loxry is locked", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onUnlock) { Text("Unlock") }
    }
}

@Composable
private fun Overlay(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible,
        enter = slideInHorizontally(tween(260)) { it / 3 } + fadeIn(tween(200)),
        exit = slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(180)),
    ) { content() }
}
