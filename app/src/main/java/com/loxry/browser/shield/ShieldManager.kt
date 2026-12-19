package com.loxry.browser.shield

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.data.SettingsRepository
import com.loxry.browser.data.db.LoxryDatabase
import com.loxry.browser.data.db.SiteSetting
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.WebExtension
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class FilterListStatus(val id: String, val title: String, val rules: Int, val updated: Long, val error: String?)

/**
 * Loxry Shield combines two real blocking layers:
 *  1. Gecko's Enhanced Tracking Protection (configured in GeckoEngine), reported via ContentBlocking.Delegate.
 *  2. Loxry's own filter engine, a built-in WebExtension that applies EasyList-format lists with webRequest
 *     blocking and cosmetic CSS. It reports actual blocked request counts back over native messaging.
 */
class ShieldManager(
    private val context: android.content.Context,
    private val runtime: GeckoRuntime,
    private val settingsRepo: SettingsRepository,
    private val db: LoxryDatabase,
    private val scope: CoroutineScope,
) {
    var core: WebExtension? = null
        private set
    var onCoreReady: ((WebExtension) -> Unit)? = null
    var onFilterBlocked: ((pageHost: String, count: Int) -> Unit)? = null

    val lists = mutableStateListOf<FilterListStatus>()
    var engineRules by mutableIntStateOf(0)
        private set
    var cosmeticRules by mutableIntStateOf(0)
        private set
    var updating by mutableStateOf(false)
        private set
    var engineConnected by mutableStateOf(false)
        private set

    // ---- Chromium engine: the same rules evaluated in Kotlin (FilterEngine) inside shouldInterceptRequest.
    @Volatile private var native = FilterEngine()
    @Volatile private var nativeEnabled = false
    @Volatile private var nativeCosmetic = "off"
    @Volatile private var nativeAllow: Set<String> = emptySet()
    val nativeLists = mutableStateListOf<FilterListStatus>()
    var nativeRules by mutableIntStateOf(0)
        private set
    var nativeCosmeticRules by mutableIntStateOf(0)
        private set
    var nativeUpdating by mutableStateOf(false)
        private set
    private var nativeKey = ""
    private val nativePending = ConcurrentHashMap<String, java.util.concurrent.atomic.AtomicInteger>()
    private val listDir = java.io.File(context.filesDir, "filterlists").apply { mkdirs() }

    private var port: WebExtension.Port? = null
    private var lastConfig: JSONObject? = null
    private val pending = ConcurrentHashMap<String, Long>()
    private val dayFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val totals = db.shield().totals()
    fun daily(from: String) = db.shield().daily(from)
    val exceptions = db.siteSettings().shieldExceptions()

    init {
        runtime.webExtensionController.ensureBuiltIn(CORE_URL, CORE_ID).accept({ ext ->
            if (ext == null) return@accept
            core = ext
            ext.setMessageDelegate(backgroundDelegate, NATIVE_APP)
            runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
            onCoreReady?.invoke(ext)
        }, { e -> Log.e(TAG, "Failed to install Loxry core extension", e) })

        scope.launch {
            combine(settingsRepo.settings, exceptions) { s, ex -> buildConfig(s, ex) }.collect { cfg ->
                lastConfig = cfg
                port?.postMessage(cfg)
                applyNative(cfg, force = false)
            }
        }
        // Deliver Chromium-engine block counts to the UI once a second.
        scope.launch {
            while (true) {
                delay(1_000)
                if (nativePending.isEmpty()) continue
                nativePending.keys.toList().forEach { key ->
                    val n = nativePending.remove(key)?.get() ?: return@forEach
                    val (page, list) = key.split('\u0000').let { it[0] to it.getOrElse(1) { "easylist" } }
                    add(categoryForList(list), n.toLong())
                    onFilterBlocked?.invoke(page, n)
                }
            }
        }
        // Automatic list updates (lists older than 4 days are re-downloaded).
        scope.launch {
            while (true) {
                delay(6 * 60 * 60_000L)
                lastConfig?.let { applyNative(it, force = false, rebuildAlways = true) }
            }
        }
        // Flush block counters to the database in batches.
        scope.launch {
            while (true) {
                delay(5_000)
                flush()
            }
        }
    }

    fun recordEtpBlock(event: ContentBlocking.BlockEvent) {
        if (!event.isBlocking) return
        val at = event.antiTrackingCategory
        val cat = when {
            at and ContentBlocking.AntiTracking.CRYPTOMINING != 0 -> CAT_MINERS
            at and ContentBlocking.AntiTracking.FINGERPRINTING != 0 -> CAT_FINGERPRINTERS
            at and ContentBlocking.AntiTracking.SOCIAL != 0 -> CAT_SOCIAL
            at and ContentBlocking.AntiTracking.AD != 0 -> CAT_ETP_ADS
            at != 0 -> CAT_TRACKERS
            event.cookieBehaviorCategory != 0 -> CAT_COOKIES
            else -> CAT_TRACKERS
        }
        add(cat, 1)
    }

    fun recordPopupBlocked() = add(CAT_POPUPS, 1)

    private fun add(cat: String, n: Long) {
        pending.merge(cat, n, Long::plus)
    }

    suspend fun flush() {
        if (pending.isEmpty()) return
        val day = dayFormat.format(Date())
        val snapshot = HashMap<String, Long>()
        pending.keys.toList().forEach { k -> pending.remove(k)?.let { snapshot[k] = it } }
        withContext(Dispatchers.IO) { snapshot.forEach { (k, v) -> db.shield().add(day, k, v) } }
    }

    fun updateListsNow() {
        lastConfig?.let { applyNative(it, force = true, rebuildAlways = true) }
        val p = port ?: return
        updating = true
        p.postMessage(JSONObject().put("type", "update"))
    }

    /** Chromium engine: returns the matching list id when the request must be blocked. Thread-safe. */
    fun nativeBlock(url: String, typeBit: Int, pageUrl: String?): String? {
        if (!nativeEnabled) return null
        val top = FilterEngine.hostOf(pageUrl)
        if (top.isNotEmpty() && FilterEngine.suffixes(top).any { it in nativeAllow }) return null
        val list = native.match(url, typeBit, pageUrl, pageUrl) ?: return null
        nativePending.computeIfAbsent(top + "\u0000" + list) { java.util.concurrent.atomic.AtomicInteger() }.incrementAndGet()
        return list
    }

    fun nativeCss(host: String): String {
        if (!nativeEnabled || FilterEngine.suffixes(host).any { it in nativeAllow }) return ""
        return native.cssFor(host, nativeCosmetic)
    }

    private fun categoryForList(list: String) = when (list) {
        "easyprivacy" -> CAT_FILTER_TRACKERS
        "custom" -> CAT_CUSTOM
        else -> CAT_ADS
    }

    private fun applyNative(cfg: JSONObject, force: Boolean, rebuildAlways: Boolean = false) {
        nativeEnabled = cfg.optBoolean("enabled")
        nativeCosmetic = cfg.optString("cosmetic", "off")
        val allow = cfg.optJSONArray("allowlist") ?: JSONArray()
        nativeAllow = (0 until allow.length()).map { allow.getString(it).lowercase() }.toSet()
        val lists = cfg.optJSONArray("lists") ?: JSONArray()
        val ids = (0 until lists.length()).map { lists.getString(it) }
        val custom = cfg.optString("custom")
        val key = ids.joinToString("|") + "#" + custom.hashCode()
        if (key == nativeKey && !rebuildAlways) return
        nativeKey = key
        scope.launch {
            nativeUpdating = true
            val (engine, status) = withContext(Dispatchers.IO) {
                val e = FilterEngine()
                val st = ArrayList<FilterListStatus>()
                ids.forEach { id ->
                    val (text, updated, error) = loadList(id, force)
                    val n = if (text.isNotEmpty()) e.addList(text, if (id in BUILTIN_LISTS) id else "custom") else 0
                    st.add(FilterListStatus(id, BUILTIN_LISTS[id]?.first ?: id.removePrefix("https://").take(60), n, updated, error))
                }
                if (custom.isNotBlank()) st.add(FilterListStatus("custom", "Your custom rules", e.addList(custom, "custom"), System.currentTimeMillis(), null))
                e to st
            }
            native = engine
            nativeLists.clear(); nativeLists.addAll(status)
            nativeRules = engine.networkCount
            nativeCosmeticRules = engine.cosmeticCount
            nativeUpdating = false
        }
    }

    private fun loadList(id: String, force: Boolean): Triple<String, Long, String?> {
        val url = BUILTIN_LISTS[id]?.second ?: id
        val file = java.io.File(listDir, id.hashCode().toUInt().toString(16) + ".txt")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 4 * 24 * 60 * 60_000L
        if (fresh && !force) return Triple(file.readText(), file.lastModified(), null)
        return try {
            val conn = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply { connectTimeout = 15_000; readTimeout = 30_000 }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            if (conn.responseCode !in 200..299 || text.length < 100) error("HTTP ${conn.responseCode}")
            file.writeText(text)
            Triple(text, file.lastModified(), null)
        } catch (e: Exception) {
            if (file.exists()) Triple(file.readText(), file.lastModified(), "Update failed: ${e.message}")
            else Triple("", 0L, "Download failed: ${e.message}")
        }
    }

    suspend fun setSiteException(host: String, disabled: Boolean, session: GeckoSession?, privateMode: Boolean) {
        if (host.isBlank()) return
        withContext(Dispatchers.IO) {
            val cur = db.siteSettings().get(host) ?: SiteSetting(host)
            db.siteSettings().upsert(cur.copy(shieldDisabled = disabled))
        }
        // Also lift/restore Enhanced Tracking Protection for the site through Gecko's permission store.
        val uri = "https://$host"
        runtime.storageController.getPermissions(uri, privateMode).accept({ perms ->
            perms?.firstOrNull { it.permission == PermissionDelegate.PERMISSION_TRACKING }?.let {
                runtime.storageController.setPermission(it, if (disabled) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
            }
            session?.reload()
        }, { session?.reload() })
    }

    suspend fun resetStats() {
        pending.clear()
        withContext(Dispatchers.IO) { db.shield().clear() }
    }

    private fun buildConfig(s: BrowserSettings, exceptions: List<String>): JSONObject {
        val lists = JSONArray()
        var cosmetic = "off"
        if (s.shieldEnabled) {
            when (s.shieldLevel) {
                ShieldLevel.STANDARD -> {
                    lists.put("easylist"); cosmetic = "specific"
                }
                ShieldLevel.AGGRESSIVE -> {
                    lists.put("easylist"); lists.put("easyprivacy"); cosmetic = "all"
                }
                ShieldLevel.CUSTOM -> {
                    if (s.customEasyList) lists.put("easylist")
                    if (s.customEasyPrivacy) lists.put("easyprivacy")
                    cosmetic = if (s.customCosmetic) "all" else "off"
                }
            }
            s.extraFilterLists.lines().map { it.trim() }.filter { it.startsWith("https://") }.forEach { lists.put(it) }
        }
        return JSONObject()
            .put("type", "config")
            .put("enabled", s.shieldEnabled)
            .put("lists", lists)
            .put("cosmetic", cosmetic)
            .put("allowlist", JSONArray(exceptions))
            .put("custom", if (s.shieldEnabled) s.customFilterRules else "")
    }

    private val backgroundDelegate = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            this@ShieldManager.port = port
            engineConnected = true
            port.setDelegate(portDelegate)
            lastConfig?.let { port.postMessage(it) }
        }

        override fun onMessage(nativeApp: String, message: Any, sender: WebExtension.MessageSender): GeckoResult<Any>? = null
    }

    private val portDelegate = object : WebExtension.PortDelegate {
        override fun onPortMessage(message: Any, port: WebExtension.Port) {
            val json = message as? JSONObject ?: return
            when (json.optString("type")) {
                "stats" -> {
                    val items = json.optJSONArray("items") ?: return
                    for (i in 0 until items.length()) {
                        val it = items.getJSONObject(i)
                        val n = it.optInt("n")
                        val cat = when (it.optString("cat")) {
                            "easyprivacy" -> CAT_FILTER_TRACKERS
                            "custom" -> CAT_CUSTOM
                            "easylist" -> CAT_ADS
                            else -> CAT_ADS
                        }
                        add(cat, n.toLong())
                        onFilterBlocked?.invoke(it.optString("page"), n)
                    }
                }
                "lists" -> {
                    val arr = json.optJSONArray("lists") ?: JSONArray()
                    lists.clear()
                    for (i in 0 until arr.length()) {
                        val l = arr.getJSONObject(i)
                        lists.add(
                            FilterListStatus(
                                l.optString("id"), l.optString("title"), l.optInt("rules"), l.optLong("updated"),
                                l.optString("error").takeIf { it.isNotBlank() },
                            ),
                        )
                    }
                    engineRules = json.optInt("network")
                    cosmeticRules = json.optInt("cosmetic")
                    updating = json.optBoolean("updating")
                }
            }
        }

        override fun onDisconnect(port: WebExtension.Port) {
            if (this@ShieldManager.port === port) {
                this@ShieldManager.port = null
                engineConnected = false
            }
        }
    }

    companion object {
        private const val TAG = "Shield"
        val BUILTIN_LISTS = mapOf(
            "easylist" to ("EasyList" to "https://easylist.to/easylist/easylist.txt"),
            "easyprivacy" to ("EasyPrivacy" to "https://easylist.to/easylist/easyprivacy.txt"),
        )
        const val CORE_ID = "core@loxry.app"
        const val CORE_URL = "resource://android/assets/extensions/core/"
        const val NATIVE_APP = "loxry"

        const val CAT_ADS = "ads"
        const val CAT_FILTER_TRACKERS = "filter_trackers"
        const val CAT_CUSTOM = "custom"
        const val CAT_TRACKERS = "trackers"
        const val CAT_ETP_ADS = "etp_ads"
        const val CAT_SOCIAL = "social"
        const val CAT_MINERS = "cryptominers"
        const val CAT_FINGERPRINTERS = "fingerprinters"
        const val CAT_COOKIES = "cookies"
        const val CAT_POPUPS = "popups"

        fun label(cat: String) = when (cat) {
            CAT_ADS -> "Ads (filter lists)"
            CAT_FILTER_TRACKERS -> "Trackers (filter lists)"
            CAT_CUSTOM -> "Custom rules"
            CAT_TRACKERS -> "Tracking content"
            CAT_ETP_ADS -> "Advertising trackers"
            CAT_SOCIAL -> "Social trackers"
            CAT_MINERS -> "Cryptominers"
            CAT_FINGERPRINTERS -> "Fingerprinters"
            CAT_COOKIES -> "Tracking cookies"
            CAT_POPUPS -> "Pop-ups"
            else -> cat
        }
    }
}
