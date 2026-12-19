package com.loxry.browser

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import android.content.Intent
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.data.EngineType
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.shield.ShieldManager
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.SettingsPage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.FixMethodOrder
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import org.mozilla.geckoview.GeckoSession
import java.io.File

/**
 * End-to-end tests against the real GeckoView engine and real websites.
 * Requires network access on the device/emulator.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class BrowserInstrumentedTest {
    private val app get() = ApplicationProvider.getApplicationContext<LoxryApp>()
    private val c get() = app.container
    private val instr get() = InstrumentationRegistry.getInstrumentation()

    private fun <T> main(block: () -> T): T {
        var r: T? = null
        instr.runOnMainSync { r = block() }
        @Suppress("UNCHECKED_CAST")
        return r as T
    }

    private fun waitFor(what: String, timeoutMs: Long = 60_000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (main(cond)) return
            Thread.sleep(250)
        }
        throw AssertionError("Timed out waiting for: $what")
    }

    private fun screenshot(name: String) {
        Thread.sleep(2500)
        val bmp: Bitmap = instr.uiAutomation.takeScreenshot() ?: return
        val dir = File(app.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i("LoxryTest", "Saved screenshot $name")
    }

    /**
     * MainActivity is singleTask, which ActivityScenario cannot launch/close reliably, so tests start it
     * with a normal intent (like the launcher does) and find the resumed instance.
     */
    private fun launch(): MainActivity {
        val intent = Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        app.startActivity(intent)
        var activity: MainActivity? = null
        waitFor("MainActivity resumed", 60_000) {
            activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                .filterIsInstance<MainActivity>().firstOrNull()
            activity != null
        }
        return activity!!
    }

    @Before
    fun setUp() = runBlocking {
        c.settingsRepo.set(K.onboardingDone, true)
        c.settingsRepo.set(K.secureScreenPrivate, false)
    }

    @Test
    fun a1_chromiumLoadsRealWebsite() {
        launch().let {
            waitFor("tabs restored") { c.tabs.ready }
            main { c.tabs.newTab("https://example.com/", private = false, engine = EngineType.CHROMIUM) }
            waitFor("Chromium: example.com title") { c.tabs.selected?.title?.contains("Example Domain") == true }
            waitFor("Chromium: secure connection info") { c.tabs.selected?.security?.secure == true }
            assertTrue(main { c.tabs.selected?.webView != null })
            waitFor("history recorded", 20_000) { runBlocking { c.db.history().search("example.com", 5).isNotEmpty() } }
        }
    }

    @Test
    fun a2_geckoLoadsRealWebsite() {
        launch().let {
            waitFor("tabs restored") { c.tabs.ready }
            main { c.tabs.newTab("https://example.org/", private = false, engine = EngineType.GECKO) }
            waitFor("Gecko: example.org title") { c.tabs.selected?.title?.contains("Example Domain") == true }
            waitFor("Gecko: secure connection info") { c.tabs.selected?.security?.secure == true }
            assertTrue(main { c.tabs.selected?.session != null })
        }
    }

    @Test
    fun a3_switchesTabBetweenEngines() {
        launch().let {
            waitFor("ready") { c.tabs.ready }
            main { c.tabs.newTab("https://example.com/?switch", private = false, engine = EngineType.CHROMIUM) }
            waitFor("loaded in Chromium") { c.tabs.selected?.title?.contains("Example") == true }
            main { c.tabs.switchEngine(c.tabs.selected!!, EngineType.GECKO) }
            waitFor("reloaded in Gecko") { c.tabs.selected?.engine == EngineType.GECKO && c.tabs.selected?.title?.contains("Example") == true }
            main { c.tabs.switchEngine(c.tabs.selected!!, EngineType.CHROMIUM) }
            waitFor("back in Chromium") { c.tabs.selected?.engine == EngineType.CHROMIUM && c.tabs.selected?.title?.contains("Example") == true }
        }
    }

    @Test
    fun b_privateTabsDoNotRecordHistory() {
        launch().let {
            waitFor("ready") { c.tabs.ready }
            main { c.tabs.newTab("https://www.iana.org/help/example-domains", private = true) }
            waitFor("private page loaded") { c.tabs.selected?.title?.isNotBlank() == true && c.tabs.selected?.loading == false }
            Thread.sleep(2000)
            val recorded = runBlocking { c.db.history().search("iana.org", 5) }
            assertTrue("private visit must not be in history", recorded.isEmpty())
            main { c.tabs.closeAll(private = true) }
        }
    }

    @Test
    fun c1_shieldBlocksInGecko() {
        runBlocking {
            c.settingsRepo.set(K.shieldEnabled, true)
            c.settingsRepo.set(K.customFilterRules, "||example.org^")
        }
        launch().let {
            waitFor("ready") { c.tabs.ready }
            waitFor("filter engine connected", 90_000) { c.shield.engineConnected }
            waitFor("custom rules compiled", 90_000) { c.shield.lists.any { it.id == "custom" && it.rules > 0 } }
            runBlocking { c.shield.resetStats() }
            main {
                val tab = c.tabs.newTab(null, private = false, engine = EngineType.GECKO)
                tab.showHome = false
                c.tabs.ensureSession(tab).load(GeckoSession.Loader().uri(SHIELD_PAGE).flags(GeckoSession.LOAD_FLAGS_FORCE_ALLOW_DATA_URI))
            }
            waitFor("Gecko: blocked request counted", 30_000) {
                runBlocking { c.shield.flush() }
                runBlocking { c.shield.totals.first().any { it.category == ShieldManager.CAT_CUSTOM && it.total > 0 } }
            }
        }
    }

    @Test
    fun c2_shieldBlocksInChromium() {
        runBlocking {
            c.settingsRepo.set(K.shieldEnabled, true)
            c.settingsRepo.set(K.customFilterRules, "||example.org^")
        }
        launch().let {
            waitFor("ready") { c.tabs.ready }
            waitFor("native custom rules compiled", 90_000) { c.shield.nativeLists.any { it.id == "custom" && it.rules > 0 } }
            runBlocking { c.shield.resetStats() }
            main { c.tabs.newTab(SHIELD_PAGE, private = false, engine = EngineType.CHROMIUM) }
            waitFor("Chromium: blocked request counted", 30_000) {
                runBlocking { c.shield.flush() }
                runBlocking { c.shield.totals.first().any { it.category == ShieldManager.CAT_CUSTOM && it.total > 0 } }
            }
        }
        runBlocking { c.settingsRepo.set(K.customFilterRules, "") }
    }

    @Test
    fun d_tabsArePersistedForRestore() {
        launch().let {
            waitFor("ready") { c.tabs.ready }
            main { c.tabs.newTab("https://example.com/?restore-gecko", private = false, engine = EngineType.GECKO) }
            waitFor("gecko loaded") { c.tabs.selected?.title?.contains("Example") == true }
            waitFor("session state captured") { c.tabs.tabs.any { it.url.contains("restore-gecko") && !it.sessionState.isNullOrBlank() } }
            main { c.tabs.newTab("https://example.com/?restore-chromium", private = false, engine = EngineType.CHROMIUM) }
            waitFor("chromium loaded") { c.tabs.selected?.title?.contains("Example") == true }
            runBlocking { c.tabs.persistNow() }
            val saved = runBlocking { c.db.tabs().all() }
            assertTrue(saved.any { it.url.contains("restore-gecko") && !it.sessionState.isNullOrBlank() && it.engine == "GECKO" })
            assertTrue(saved.any { it.url.contains("restore-chromium") && it.engine == "CHROMIUM" })
        }
    }

    @Test
    fun e_screenshotTour() {
        runBlocking {
            c.settingsRepo.set(K.shieldLevel, ShieldLevel.STANDARD.name)
            c.settingsRepo.set(K.customFilterRules, "")
            c.settingsRepo.set(K.engine, EngineType.CHROMIUM.name)
        }
        launch().let { activity ->
            waitFor("ready") { c.tabs.ready }
            lateinit var vm: BrowserViewModel
            main { vm = ViewModelProvider(activity)[BrowserViewModel::class.java] }
            main {
                c.tabs.closeAll(private = false)
                c.tabs.selected?.let { c.tabs.goHome(it) }
                vm.screen = Screen.BROWSER
            }
            Thread.sleep(1500)
            screenshot("01-homepage")
            main { c.tabs.newTab("https://en.wikipedia.org/wiki/Web_browser", private = false) }
            waitFor("wikipedia") { c.tabs.selected?.title?.contains("Wikipedia") == true && c.tabs.selected?.loading == false }
            screenshot("02-website")
            main { vm.showShields = true }
            screenshot("03-shields")
            main { vm.showShields = false; c.tabs.newTab("https://www.mozilla.org/", private = false, engine = EngineType.GECKO) }
            waitFor("mozilla") { c.tabs.selected?.loading == false && c.tabs.selected?.title?.isNotBlank() == true }
            Thread.sleep(2500)
            main { vm.showMenu = true }
            screenshot("04-menu")
            main { vm.showMenu = false; vm.openTabs() }
            screenshot("05-tabs")
            main { vm.screen = Screen.SHIELD }
            screenshot("06-shield")
            main { vm.settingsPage = SettingsPage.ENGINE; vm.screen = Screen.SETTINGS }
            screenshot("07-engine")
            main { vm.settingsPage = SettingsPage.APPEARANCE }
            screenshot("08-appearance")
            main { vm.screen = Screen.BROWSER; vm.newTab(false); vm.editing = false }
            Thread.sleep(1000)
            screenshot("09-new-tab")
            main { vm.newTab(true); vm.editing = false }
            screenshot("10-private")
            main { c.tabs.closeAll(private = true) }
        }
    }

    companion object {
        private const val SHIELD_PAGE = "data:text/html,<html><body><h1>Shield test</h1><img src='https://example.org/loxry-shield-test.png'></body></html>"
    }
}
