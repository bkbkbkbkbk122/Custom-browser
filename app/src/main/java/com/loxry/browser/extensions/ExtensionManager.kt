package com.loxry.browser.extensions

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController
import java.io.File

data class RecommendedExtension(val name: String, val slug: String, val description: String) {
    val installUrl get() = "https://addons.mozilla.org/firefox/downloads/latest/$slug/latest.xpi"
    val listingUrl get() = "https://addons.mozilla.org/android/addon/$slug/"
}

class InstallPrompt(
    val extension: WebExtension,
    val permissions: List<String>,
    val origins: List<String>,
    val dataCollection: List<String>,
    private val result: GeckoResult<WebExtension.PermissionPromptResponse>,
) {
    fun respond(allow: Boolean, allowPrivate: Boolean) {
        result.complete(WebExtension.PermissionPromptResponse(allow, allowPrivate, false))
    }
}

class PermissionChangePrompt(
    val extension: WebExtension,
    val title: String,
    val permissions: List<String>,
    val origins: List<String>,
    private val result: GeckoResult<AllowOrDeny>,
) {
    fun respond(allow: Boolean) = result.complete(if (allow) AllowOrDeny.ALLOW else AllowOrDeny.DENY)
}

data class ExtensionPopup(val extension: WebExtension, val session: GeckoSession)

/** Real WebExtension support through GeckoView's WebExtensionController. */
class ExtensionManager(
    private val context: Context,
    private val runtime: GeckoRuntime,
    private val scope: CoroutineScope,
) {
    private val controller get() = runtime.webExtensionController

    val extensions = mutableStateListOf<WebExtension>()
    val actions = mutableStateMapOf<String, WebExtension.Action>()
    val icons = mutableStateMapOf<String, ImageBitmap>()
    var installPrompt by mutableStateOf<InstallPrompt?>(null)
    var permissionPrompt by mutableStateOf<PermissionChangePrompt?>(null)
    var popup by mutableStateOf<ExtensionPopup?>(null)
    var busy by mutableStateOf(false)

    var onMessage: ((String) -> Unit)? = null
    var onExtensionsChanged: (() -> Unit)? = null
    var newTabFromExtension: ((url: String?, active: Boolean) -> GeckoSession?)? = null
    var openUrlInNewTab: ((String) -> Unit)? = null

    init {
        controller.promptDelegate = object : WebExtensionController.PromptDelegate {
            override fun onInstallPromptRequest(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>,
                dataCollectionPermissions: Array<out String>,
            ): GeckoResult<WebExtension.PermissionPromptResponse> {
                val r = GeckoResult<WebExtension.PermissionPromptResponse>()
                installPrompt = InstallPrompt(extension, permissions.toList(), origins.toList(), dataCollectionPermissions.toList(), r)
                return r
            }

            override fun onUpdatePrompt(
                extension: WebExtension,
                newPermissions: Array<out String>,
                newOrigins: Array<out String>,
                newDataCollectionPermissions: Array<out String>,
            ): GeckoResult<AllowOrDeny> {
                val r = GeckoResult<AllowOrDeny>()
                permissionPrompt = PermissionChangePrompt(extension, "Update requests new permissions", newPermissions.toList(), newOrigins.toList(), r)
                return r
            }

            override fun onOptionalPrompt(
                extension: WebExtension,
                permissions: Array<out String>,
                origins: Array<out String>,
                dataCollectionPermissions: Array<out String>,
            ): GeckoResult<AllowOrDeny> {
                val r = GeckoResult<AllowOrDeny>()
                permissionPrompt = PermissionChangePrompt(extension, "Extension requests extra permissions", permissions.toList(), origins.toList(), r)
                return r
            }
        }
        controller.setAddonManagerDelegate(object : WebExtensionController.AddonManagerDelegate {
            override fun onInstalled(extension: WebExtension) = refresh()
            override fun onUninstalled(extension: WebExtension) = refresh()
            override fun onEnabled(extension: WebExtension) = refresh()
            override fun onDisabled(extension: WebExtension) = refresh()
            override fun onReady(extension: WebExtension) = refresh()
        })
        refresh()
    }

    fun refresh() {
        controller.list().accept({ list ->
            val user = list.orEmpty().filter { !it.isBuiltIn }
            extensions.clear()
            extensions.addAll(user.sortedBy { it.metaData.name?.lowercase() ?: it.id })
            user.forEach { attach(it) }
            actions.keys.retainAll(user.map { it.id }.toSet())
            onExtensionsChanged?.invoke()
        }, { e -> Log.w(TAG, "list failed", e) })
    }

    private fun attach(ext: WebExtension) {
        ext.setActionDelegate(object : WebExtension.ActionDelegate {
            override fun onBrowserAction(extension: WebExtension, session: GeckoSession?, action: WebExtension.Action) {
                if (session == null) {
                    actions[extension.id] = action
                    action.icon?.getBitmap(96)?.accept({ b -> if (b != null) icons["action:" + extension.id] = b.asImageBitmap() }, { })
                }
            }

            override fun onPageAction(extension: WebExtension, session: GeckoSession?, action: WebExtension.Action) {
                if (session == null && !actions.containsKey(extension.id)) actions[extension.id] = action
            }

            override fun onTogglePopup(extension: WebExtension, action: WebExtension.Action): GeckoResult<GeckoSession>? =
                openPopup(extension)

            override fun onOpenPopup(extension: WebExtension, action: WebExtension.Action): GeckoResult<GeckoSession>? =
                openPopup(extension)
        })
        ext.setTabDelegate(object : WebExtension.TabDelegate {
            override fun onNewTab(source: WebExtension, createDetails: WebExtension.CreateTabDetails): GeckoResult<GeckoSession>? {
                val session = newTabFromExtension?.invoke(createDetails.url, createDetails.active != false) ?: return null
                return GeckoResult.fromValue(session)
            }

            override fun onOpenOptionsPage(source: WebExtension) {
                source.metaData.optionsPageUrl?.let { openUrlInNewTab?.invoke(it) }
            }
        })
        ext.metaData.icon.getBitmap(96).accept({ b -> if (b != null) icons[ext.id] = b.asImageBitmap() }, { })
    }

    private fun openPopup(extension: WebExtension): GeckoResult<GeckoSession> {
        popup?.session?.close()
        val session = GeckoSession()
        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) = closePopup()
        }
        session.open(runtime)
        popup = ExtensionPopup(extension, session)
        return GeckoResult.fromValue(session)
    }

    fun closePopup() {
        popup?.session?.close()
        popup = null
    }

    fun clickAction(ext: WebExtension) {
        actions[ext.id]?.click()
    }

    fun install(url: String) {
        busy = true
        controller.install(url).accept({ ext ->
            busy = false
            onMessage?.invoke("Installed ${ext?.metaData?.name ?: "extension"}")
            refresh()
        }, { e ->
            busy = false
            val reason = e?.message?.takeIf { it.isNotBlank() } ?: e?.javaClass?.simpleName ?: "unknown error"
            onMessage?.invoke("Extension was not installed: $reason")
        })
    }

    /** Installs a signed .xpi picked by the user (developer mode). */
    fun installFromFile(uri: Uri) {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "xpi").apply { mkdirs() }
                    val f = File(dir, "picked-${System.currentTimeMillis()}.xpi")
                    context.contentResolver.openInputStream(uri)!!.use { input -> f.outputStream().use { input.copyTo(it) } }
                    f
                }.getOrNull()
            }
            if (file == null) onMessage?.invoke("Couldn't read that file") else install(Uri.fromFile(file).toString())
        }
    }

    fun uninstall(ext: WebExtension) {
        controller.uninstall(ext).accept({ refresh() }, { e -> onMessage?.invoke("Couldn't remove: ${e?.message}") })
    }

    fun setEnabled(ext: WebExtension, enabled: Boolean) {
        val r = if (enabled) controller.enable(ext, WebExtensionController.EnableSource.USER)
        else controller.disable(ext, WebExtensionController.EnableSource.USER)
        r.accept({ refresh() }, { e -> onMessage?.invoke("Couldn't change state: ${e?.message}") })
    }

    fun setAllowedInPrivate(ext: WebExtension, allowed: Boolean) {
        controller.setAllowedInPrivateBrowsing(ext, allowed).accept({ refresh() }, { })
    }

    fun update(ext: WebExtension) {
        busy = true
        controller.update(ext).accept({ updated ->
            busy = false
            onMessage?.invoke(if (updated == null) "${ext.metaData.name} is up to date" else "Updated ${updated.metaData.name} to ${updated.metaData.version}")
            refresh()
        }, { e ->
            busy = false
            onMessage?.invoke("Update failed: ${e?.message}")
        })
    }

    fun updateAll() = extensions.toList().forEach { update(it) }

    companion object {
        private const val TAG = "Extensions"

        val recommended = listOf(
            RecommendedExtension("uBlock Origin", "ublock-origin", "Efficient wide-spectrum content blocker."),
            RecommendedExtension("Dark Reader", "darkreader", "Dark mode for every website."),
            RecommendedExtension("Privacy Badger", "privacy-badger17", "Learns to block invisible trackers."),
            RecommendedExtension("SponsorBlock", "sponsorblock", "Skip sponsor segments in YouTube videos."),
            RecommendedExtension("Bitwarden", "bitwarden-password-manager", "Open-source password manager."),
        )

        /** Human readable explanation of risky permissions shown before install. */
        fun describePermission(p: String): String = when (p) {
            "<all_urls>", "*://*/*", "http://*/*", "https://*/*" -> "Access your data for all websites"
            "tabs" -> "Access browser tabs"
            "webRequest", "webRequestBlocking" -> "Monitor and block network requests"
            "storage", "unlimitedStorage" -> "Store data locally"
            "cookies" -> "Read and modify cookies"
            "history" -> "Access browsing history"
            "bookmarks" -> "Read and modify bookmarks"
            "downloads" -> "Download files and manage downloads"
            "nativeMessaging" -> "Exchange messages with other apps"
            "privacy" -> "Read and modify privacy settings"
            "proxy" -> "Control proxy settings"
            "clipboardRead" -> "Read clipboard data"
            "clipboardWrite" -> "Write to the clipboard"
            "notifications" -> "Display notifications"
            "webNavigation" -> "Access browser activity during navigation"
            "scripting" -> "Run scripts on websites"
            "declarativeNetRequest", "declarativeNetRequestWithHostAccess" -> "Block content on any page"
            else -> if (p.contains("://")) "Access your data for $p" else p
        }
    }
}
