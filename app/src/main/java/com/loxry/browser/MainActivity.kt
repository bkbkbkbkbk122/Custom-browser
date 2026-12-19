package com.loxry.browser

import android.Manifest
import android.app.PictureInPictureParams
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Rational
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.downloads.DownloadController
import com.loxry.browser.engine.PromptRequest
import com.loxry.browser.engine.UiEvent
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.ActivityBridge
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LoxryRoot
import com.loxry.browser.ui.Screen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity(), ActivityBridge {

    companion object {
        const val ACTION_NEW_TAB = "com.loxry.browser.action.NEW_TAB"
        const val ACTION_NEW_PRIVATE_TAB = "com.loxry.browser.action.NEW_PRIVATE_TAB"
        const val ACTION_SCAN_QR = "com.loxry.browser.action.SCAN_QR"
    }

    private val vm: BrowserViewModel by viewModels()
    private val container get() = (application as LoxryApp).container

    private var pendingFileResult: ((List<Uri>) -> Unit)? = null
    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null
    private var backgroundedAt = 0L
    private var askedNotifications = false

    private val openDocument = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingFileResult?.invoke(listOfNotNull(uri)); pendingFileResult = null
    }
    private val openDocuments = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        pendingFileResult?.invoke(uris); pendingFileResult = null
    }
    private val requestPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        pendingPermissionCallback?.invoke(result.values.all { it }); pendingPermissionCallback = null
    }
    private val requestNotification = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val scanQrLauncher = registerForActivityResult(ScanContract()) { result ->
        val text = result.contents?.trim() ?: return@registerForActivityResult
        vm.openInNewTab(UrlUtils.toLoadableUrl(text, vm.engineDescriptor), private = vm.tabs.selected?.isPrivate == true)
    }
    private val pickWallpaperLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            vm.set(K.wallpaper, uri.toString())
        }
    }
    private val pickXpiLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) container.extensions.installFromFile(uri)
    }
    private val roleLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { !container.tabs.ready }
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        container.prompts.filePicker = { mimes, multiple, onResult -> launchFilePicker(mimes, multiple, onResult) }
        container.chromium.activity = this
        publishShortcuts()
        container.permissions.androidPermissionRequester = { perms, cb -> requestAndroidPermissions(perms, cb) }
        container.downloads.notificationPermissionRequester = { maybeAskNotifications() }

        lifecycleScope.launch {
            if (!container.tabs.ready) container.tabs.restore()
            handleIntent(intent, coldStart = savedInstanceState == null)
            val s = vm.firstSettings()
            if (s.biometricLock && savedInstanceState == null) lockApp()
        }

        setContent { LoxryRoot(vm, this) }
        observeWindowState()
    }

    private fun observeWindowState() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    snapshotFlow { container.tabs.fullscreen || vm.immersive }.distinctUntilChanged().collect { hide ->
                        val c = WindowInsetsControllerCompat(window, window.decorView)
                        if (hide) {
                            c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                            c.hide(WindowInsetsCompat.Type.systemBars())
                        } else c.show(WindowInsetsCompat.Type.systemBars())
                    }
                }
                launch {
                    combine(snapshotFlow { container.tabs.selected?.isPrivate == true || (vm.screen == Screen.TABS && vm.showTabsPrivate) }, vm.settings) { p, s ->
                        p && s.secureScreenPrivate
                    }.distinctUntilChanged().collect { secure ->
                        if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                launch {
                    snapshotFlow { container.tabs.mediaFullscreen }.collect { updatePipParams() }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        lifecycleScope.launch { handleIntent(intent, coldStart = false) }
    }

    private fun handleIntent(intent: Intent?, coldStart: Boolean) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.takeIf { UrlUtils.isHttp(it) }?.let { openFromOutside(it) }
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)?.let { text ->
                val url = Regex("https?://\\S+").find(text)?.value ?: UrlUtils.searchUrl(text, vm.engineDescriptor)
                openFromOutside(url)
            }
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra("query")?.let { openFromOutside(UrlUtils.searchUrl(it, vm.engineDescriptor)) }
            WebNotifications.ACTION_CLICK -> container.notifications.handleClick(intent.getStringExtra(WebNotifications.EXTRA_TAG))
            ACTION_NEW_TAB -> { vm.screen = Screen.BROWSER; vm.newTab(false) }
            ACTION_NEW_PRIVATE_TAB -> { vm.screen = Screen.BROWSER; vm.newTab(true) }
            ACTION_SCAN_QR -> scanQr()
        }
        // Consume so configuration changes don't reopen it.
        setIntent(Intent())
    }

    private fun openFromOutside(url: String) {
        vm.screen = Screen.BROWSER
        vm.editing = false
        val current = container.tabs.selected
        if (current != null && current.showHome && !current.isPrivate) container.tabs.load(current, url)
        else container.tabs.newTab(url, private = false)
    }

    override fun onStart() {
        super.onStart()
        container.tabs.selected?.webView?.onResume()
        if (vm.settings.value.biometricLock && backgroundedAt != 0L && SystemClock.elapsedRealtime() - backgroundedAt > 60_000) lockApp()
    }

    override fun onStop() {
        super.onStop()
        if (!isInPictureInPictureMode) container.tabs.selected?.webView?.onPause()
        backgroundedAt = SystemClock.elapsedRealtime()
        vm.privateUnlocked = false
        lifecycleScope.launch {
            container.tabs.persistNow()
            container.shield.flush()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (com.loxry.browser.ui.browser.LocalBridgeHolder.bridge === this) com.loxry.browser.ui.browser.LocalBridgeHolder.bridge = null
        if (container.chromium.activity === this) container.chromium.activity = null
        if (isFinishing) {
            container.prompts.filePicker = null
            container.permissions.androidPermissionRequester = null
            container.downloads.notificationPermissionRequester = null
        }
    }

    // ------------------------------------------------------------------ PiP

    private fun pipParams(): PictureInPictureParams {
        val b = PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            b.setAutoEnterEnabled(container.tabs.mediaFullscreen && vm.settings.value.pictureInPicture)
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun updatePipParams() {
        if (packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) runCatching { setPictureInPictureParams(pipParams()) }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && container.tabs.mediaFullscreen && vm.settings.value.pictureInPicture &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) runCatching { enterPictureInPictureMode(pipParams()) }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        vm.immersive = isInPictureInPictureMode && !container.tabs.fullscreen
    }

    // ------------------------------------------------------------------ helpers

    private fun launchFilePicker(types: Array<String>, multiple: Boolean, onResult: (List<Uri>) -> Unit) {
        pendingFileResult?.invoke(emptyList())
        pendingFileResult = onResult
        try {
            if (multiple) openDocuments.launch(types) else openDocument.launch(types)
        } catch (e: ActivityNotFoundException) {
            onResult(emptyList()); pendingFileResult = null
        }
    }

    private fun publishShortcuts() {
        fun shortcut(id: String, label: String, action: String) =
            androidx.core.content.pm.ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(label)
                .setIcon(androidx.core.graphics.drawable.IconCompat.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(Intent(this, MainActivity::class.java).setAction(action))
                .build()
        runCatching {
            androidx.core.content.pm.ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(
                    shortcut("new_tab", "New tab", ACTION_NEW_TAB),
                    shortcut("private_tab", "New private tab", ACTION_NEW_PRIVATE_TAB),
                    shortcut("scan_qr", "Scan QR code", ACTION_SCAN_QR),
                ),
            )
        }
    }

    private fun requestAndroidPermissions(perms: Array<String>, cb: (Boolean) -> Unit) {
        val missing = perms.filter { ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            cb(true); return
        }
        pendingPermissionCallback?.invoke(false)
        pendingPermissionCallback = cb
        requestPermissions.launch(missing.toTypedArray())
    }

    private fun maybeAskNotifications() {
        if (askedNotifications || Build.VERSION.SDK_INT < 33) return
        askedNotifications = true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun lockApp() {
        vm.appLocked = true
        authenticate("Unlock Loxry") { vm.appLocked = false }
    }

    // ------------------------------------------------------------------ ActivityBridge

    override fun authenticate(reason: String, onSuccess: () -> Unit) {
        val can = BiometricManager.from(this).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(this, "Set up a screen lock to use Loxry's lock", Toast.LENGTH_LONG).show()
            onSuccess(); return
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
        })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(reason)
                .setAllowedAuthenticators(BIOMETRIC_WEAK or DEVICE_CREDENTIAL)
                .build(),
        )
    }

    override fun openExternal(uri: String) {
        try {
            val intent = if (uri.startsWith("intent:", ignoreCase = true)) {
                Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).apply {
                    // Never let web content start a specific (possibly private) component.
                    component = null
                    selector = null
                    addCategory(Intent.CATEGORY_BROWSABLE)
                }
            } else {
                Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addCategory(Intent.CATEGORY_BROWSABLE)
            }
            if (intent.`package` == packageName) return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                val fallback = intent.getStringExtra("browser_fallback_url")
                if (fallback != null && UrlUtils.isHttp(fallback)) container.tabs.selected?.let { container.tabs.load(it, fallback) }
                else container.tabs.emit(UiEvent.Message("No app can open this link"))
            }
        } catch (e: Exception) {
            container.tabs.emit(UiEvent.Message("Couldn't open link"))
        }
    }

    override fun scanQr() {
        scanQrLauncher.launch(ScanOptions().setPrompt("Point at a QR code").setBeepEnabled(false).setOrientationLocked(false).setDesiredBarcodeFormats(ScanOptions.QR_CODE))
    }

    override fun share(url: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, url)
            putExtra(Intent.EXTRA_SUBJECT, title)
        }
        startActivity(Intent.createChooser(send, null))
    }

    override fun finishApp() = finishAndRemoveTask()

    override fun moveToBack() {
        moveTaskToBack(true)
    }

    override fun pickWallpaper() = pickWallpaperLauncher.launch(arrayOf("image/*"))

    override fun pickXpi() = pickXpiLauncher.launch(arrayOf("application/x-xpinstall", "application/zip", "application/octet-stream"))

    override fun requestDefaultBrowser() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_BROWSER) && !rm.isRoleHeld(RoleManager.ROLE_BROWSER)) {
            roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_BROWSER))
        } else {
            runCatching { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) }
        }
    }

    override fun isDefaultBrowser(): Boolean =
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_BROWSER) == true

    override fun printPage(tab: com.loxry.browser.engine.Tab) {
        val name = tab.displayTitle.take(60).ifBlank { "Loxry page" }
        val wv = tab.webView
        if (tab.isChromium && wv != null) {
            // System print dialog; "Save as PDF" is one of its printers.
            val pm = getSystemService(android.print.PrintManager::class.java)
            pm.print(name, wv.createPrintDocumentAdapter(name), android.print.PrintAttributes.Builder().build())
            return
        }
        val session = tab.session ?: return
        container.tabs.emit(UiEvent.Message("Saving PDF…"))
        session.saveAsPdf().accept({ input ->
            if (input != null) container.downloads.saveStream(UrlUtils.sanitizeFileName(name) + ".pdf", "application/pdf", input, tab.isPrivate)
        }, { e -> container.tabs.emit(UiEvent.Message("Couldn't save PDF: ${e?.message}")) })
    }

    override fun openUri(uri: Uri, mime: String) {
        try {
            startActivity(DownloadController.openIntent(uri, mime))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "No app can open this file", Toast.LENGTH_SHORT).show()
        }
    }
}
