package com.loxry.browser.engine

import android.app.Application
import android.util.Log
import com.loxry.browser.BuildConfig
import com.loxry.browser.data.BrowserSettings
import com.loxry.browser.data.CookiePolicy
import com.loxry.browser.data.DohMode
import com.loxry.browser.data.HttpsOnly
import com.loxry.browser.data.SettingsRepository
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.data.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

/** Owns the single GeckoRuntime for the process and keeps its settings in sync with the user's settings. */
class GeckoEngine(app: Application, settingsRepo: SettingsRepository, scope: CoroutineScope) {

    val runtime: GeckoRuntime
    @Volatile var current: BrowserSettings
        private set

    init {
        current = runBlocking { settingsRepo.settings.first() }
        val builder = GeckoRuntimeSettings.Builder()
            .consoleOutput(BuildConfig.DEBUG)
            .aboutConfigEnabled(false)
            // Lets addons.mozilla.org's "Add to Firefox" button install extensions through our install prompt.
            .extensionsWebAPIEnabled(true)
            .loginAutofillEnabled(true)
            .javaScriptEnabled(current.javascript)
            .remoteDebuggingEnabled(current.developerMode && current.remoteDebugging)
            .globalPrivacyControlEnabled(current.gpc)
            .allowInsecureConnections(httpsMode(current))
            .trustedRecursiveResolverMode(trrMode(current))
            .preferredColorScheme(colorScheme(current))
            .lowMemoryDetection(true)
        dohUri(current)?.let { builder.trustedRecursiveResolverUri(it) }
        runtime = GeckoRuntime.create(app, builder.build())
        apply(current)
        scope.launch {
            settingsRepo.settings.collect { s ->
                if (s != current) {
                    current = s
                    runCatching { apply(s) }.onFailure { Log.w(TAG, "Failed to apply settings", it) }
                }
            }
        }
    }

    private fun apply(s: BrowserSettings) {
        val rs = runtime.settings
        val cb = rs.contentBlocking

        val strict = when (s.shieldLevel) {
            ShieldLevel.STANDARD -> false
            ShieldLevel.AGGRESSIVE -> true
            ShieldLevel.CUSTOM -> s.customEtpStrict
        }
        if (s.shieldEnabled) {
            cb.setEnhancedTrackingProtectionLevel(if (strict) ContentBlocking.EtpLevel.STRICT else ContentBlocking.EtpLevel.DEFAULT)
            var categories = if (strict) ContentBlocking.AntiTracking.STRICT else ContentBlocking.AntiTracking.DEFAULT
            categories = if (s.blockCryptominers) categories or ContentBlocking.AntiTracking.CRYPTOMINING
            else categories and ContentBlocking.AntiTracking.CRYPTOMINING.inv()
            categories = if (s.blockFingerprinters) categories or ContentBlocking.AntiTracking.FINGERPRINTING
            else categories and ContentBlocking.AntiTracking.FINGERPRINTING.inv()
            cb.setAntiTracking(categories)
            cb.setStrictSocialTrackingProtection(strict)
        } else {
            cb.setEnhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.NONE)
            cb.setAntiTracking(ContentBlocking.AntiTracking.NONE)
            cb.setStrictSocialTrackingProtection(false)
        }

        val cookie = when (s.cookiePolicy) {
            CookiePolicy.CROSS_SITE_ISOLATED -> ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
            CookiePolicy.BLOCK_THIRD_PARTY -> ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
            CookiePolicy.BLOCK_ALL -> ContentBlocking.CookieBehavior.ACCEPT_NONE
            CookiePolicy.ALLOW_ALL -> ContentBlocking.CookieBehavior.ACCEPT_ALL
        }
        cb.setCookieBehavior(cookie)
        cb.setCookieBehaviorPrivateMode(
            if (s.cookiePolicy == CookiePolicy.ALLOW_ALL) ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS else cookie
        )
        cb.setSafeBrowsing(if (s.safeBrowsing) ContentBlocking.SafeBrowsing.DEFAULT else ContentBlocking.SafeBrowsing.NONE)
        cb.setQueryParameterStrippingEnabled(s.stripTrackingParams)
        cb.setQueryParameterStrippingPrivateBrowsingEnabled(true)

        rs.setAllowInsecureConnections(httpsMode(s))
        rs.setTrustedRecursiveResolverMode(trrMode(s))
        dohUri(s)?.let { rs.setTrustedRecursiveResolverUri(it) }
        rs.setJavaScriptEnabled(s.javascript)
        rs.setRemoteDebuggingEnabled(s.developerMode && s.remoteDebugging)
        rs.setGlobalPrivacyControl(s.gpc)
        rs.setFingerprintingProtection(s.fingerprintProtection)
        rs.setFingerprintingProtectionPrivateBrowsing(true)
        rs.setAutomaticFontSizeAdjustment(false)
        rs.setFontSizeFactor(s.fontScale)
        rs.setForceUserScalableEnabled(s.forceZoom)
        rs.setPreferredColorScheme(colorScheme(s))
    }

    companion object {
        private const val TAG = "GeckoEngine"

        val DOH_PROVIDERS = linkedMapOf(
            "cloudflare" to ("Cloudflare" to "https://mozilla.cloudflare-dns.com/dns-query"),
            "nextdns" to ("NextDNS" to "https://firefox.dns.nextdns.io/"),
            "quad9" to ("Quad9" to "https://dns.quad9.net/dns-query"),
            "mullvad" to ("Mullvad" to "https://dns.mullvad.net/dns-query"),
        )

        fun httpsMode(s: BrowserSettings) = when (s.httpsOnly) {
            HttpsOnly.OFF -> GeckoRuntimeSettings.ALLOW_ALL
            HttpsOnly.PRIVATE_ONLY -> GeckoRuntimeSettings.HTTPS_ONLY_PRIVATE
            HttpsOnly.ALWAYS -> GeckoRuntimeSettings.HTTPS_ONLY
        }

        fun trrMode(s: BrowserSettings) = when (s.dohMode) {
            DohMode.OFF -> GeckoRuntimeSettings.TRR_MODE_OFF
            DohMode.INCREASED -> GeckoRuntimeSettings.TRR_MODE_FIRST
            DohMode.MAX -> GeckoRuntimeSettings.TRR_MODE_ONLY
        }

        fun dohUri(s: BrowserSettings): String? = when {
            s.dohMode == DohMode.OFF -> null
            s.dohProvider == "custom" && s.dohCustomUri.startsWith("https://") -> s.dohCustomUri
            else -> DOH_PROVIDERS[s.dohProvider]?.second ?: DOH_PROVIDERS.values.first().second
        }

        fun colorScheme(s: BrowserSettings) = when (s.theme) {
            ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
            ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            ThemeMode.DARK, ThemeMode.OLED -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
        }
    }
}
