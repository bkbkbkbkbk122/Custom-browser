@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.extensions

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.extensions.ExtensionManager
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.components.SectionLabel
import com.loxry.browser.ui.components.SettingsGroup
import com.loxry.browser.ui.components.SettingRow
import com.loxry.browser.ui.components.SwitchRow
import com.loxry.browser.ui.library.LibraryScaffold
import com.loxry.browser.ui.theme.LoxryColors
import org.mozilla.geckoview.WebExtension

@Composable
fun ExtensionsScreen(vm: BrowserViewModel) {
    val ext = vm.c.extensions
    val s by vm.settings.collectAsState()
    val bridge = LocalBridge.current
    var details by remember { mutableStateOf<WebExtension?>(null) }
    var confirmRemove by remember { mutableStateOf<WebExtension?>(null) }
    var confirmDev by remember { mutableStateOf(false) }
    val installedIds = ext.extensions.map { it.metaData.amoListingUrl.orEmpty() + it.id }

    LibraryScaffold("Extensions", { vm.screen = Screen.BROWSER }, actions = {
        IconButton(onClick = { ext.updateAll() }, enabled = ext.extensions.isNotEmpty() && !ext.busy) { Icon(Icons.Default.SystemUpdateAlt, "Check for updates") }
    }) {
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            if (ext.busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            if (s.engine == com.loxry.browser.data.EngineType.CHROMIUM) item {
                Spacer(Modifier.height(8.dp))
                SettingsGroup {
                    SettingRow(
                        "Extensions run in Gecko tabs",
                        "Your default engine is Chromium, which has no extension support on Android. Use “Use Gecko” in the menu for a tab, or make Gecko the default.",
                        onClick = { vm.settingsPage = com.loxry.browser.ui.SettingsPage.ENGINE; vm.screen = Screen.SETTINGS },
                    )
                }
            }
            item { SectionLabel("Installed") }
            if (ext.extensions.isEmpty()) item {
                SettingsGroup { SettingRow("No extensions yet", "Install Firefox add-ons that support Android from the list below or from addons.mozilla.org.") }
            }
            items(ext.extensions, key = { it.id }) { e ->
                Surface(
                    onClick = { details = e }, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                ) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        ExtIcon(ext, e.id)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.metaData.name ?: e.id, style = MaterialTheme.typography.titleSmall)
                            Text("Version ${e.metaData.version}" + if (e.metaData.allowedInPrivateBrowsing) " · allowed in private" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = e.metaData.enabled, onCheckedChange = { ext.setEnabled(e, it) })
                    }
                }
            }
            item { SectionLabel("Recommended for Android") }
            item {
                SettingsGroup {
                    ExtensionManager.recommended.forEach { r ->
                        val installed = ext.extensions.any { it.metaData.name.equals(r.name, true) || it.metaData.amoListingUrl?.contains(r.slug) == true }
                        SettingRow(r.name, r.description, trailing = {
                            if (installed) Text("Installed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            else FilledTonalButton(onClick = { ext.install(r.installUrl) }, enabled = !ext.busy) { Text("Add") }
                        })
                    }
                }
            }
            item { SectionLabel("Get more") }
            item {
                SettingsGroup {
                    SettingRow("Browse Firefox Add-ons", "Opens addons.mozilla.org. Tap “Add to Firefox” to install through Loxry.", icon = Icons.Default.Extension,
                        onClick = { vm.openInNewTab("https://addons.mozilla.org/android/", private = false) })
                    SwitchRow("Developer mode", "Install signed .xpi files from storage and enable remote debugging", s.developerMode) { on ->
                        if (on) confirmDev = true else vm.set(K.developerMode, false)
                    }
                    if (s.developerMode) {
                        SettingRow("Install from file (.xpi)", "The package must be signed by Mozilla", onClick = { bridge?.pickXpi() })
                        SwitchRow("Remote debugging via USB", "Lets Firefox on a computer inspect pages (about:debugging)", s.remoteDebugging) { vm.set(K.remoteDebugging, it) }
                    }
                }
            }
            item {
                Text(
                    "Loxry runs Firefox WebExtensions through GeckoView. Chrome Web Store extensions are not supported, and some desktop-only add-ons don't work on Android.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
                )
            }
        }
    }

    details?.let { e ->
        val current = ext.extensions.firstOrNull { it.id == e.id } ?: e
        AlertDialog(
            onDismissRequest = { details = null },
            icon = { ExtIcon(ext, current.id) },
            title = { Text(current.metaData.name ?: current.id) },
            text = {
                LazyColumn(Modifier.height(380.dp)) {
                    item {
                        current.metaData.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Spacer(Modifier.height(10.dp))
                        Text("Version ${current.metaData.version}" + (current.metaData.creatorName?.let { " · by $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                        if (s.developerMode) Text("ID: ${current.id}", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Allow in private tabs", modifier = Modifier.weight(1f))
                            Switch(checked = current.metaData.allowedInPrivateBrowsing, onCheckedChange = { ext.setAllowedInPrivate(current, it) })
                        }
                        Spacer(Modifier.height(10.dp))
                        Text("Permissions", style = MaterialTheme.typography.titleSmall)
                        val perms = (current.metaData.requiredPermissions.orEmpty().toList() + current.metaData.requiredOrigins.orEmpty().toList() +
                            current.metaData.grantedOptionalPermissions.orEmpty().toList() + current.metaData.grantedOptionalOrigins.orEmpty().toList())
                            .map { ExtensionManager.describePermission(it) }.distinct()
                        if (perms.isEmpty()) Text("No special permissions", style = MaterialTheme.typography.bodySmall)
                        perms.forEach { p ->
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (p.startsWith("Access your data for all")) Icon(Icons.Default.Warning, null, Modifier.size(14.dp), tint = LoxryColors.Warning)
                                Text(" $p", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (current.metaData.optionsPageUrl != null) OutlinedButton(onClick = { details = null; vm.openInNewTab(current.metaData.optionsPageUrl!!, private = false) }) { Text("Settings") }
                            OutlinedButton(onClick = { ext.update(current) }) { Text("Update") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { details = null }) { Text("Close") } },
            dismissButton = { TextButton(onClick = { confirmRemove = current; details = null }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
        )
    }
    confirmRemove?.let { e ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            title = { Text("Remove ${e.metaData.name}?") },
            text = { Text("Its settings and data will be deleted.") },
            confirmButton = { TextButton(onClick = { ext.uninstall(e); confirmRemove = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { confirmRemove = null }) { Text("Cancel") } },
        )
    }
    if (confirmDev) AlertDialog(
        onDismissRequest = { confirmDev = false },
        icon = { Icon(Icons.Default.Warning, null, tint = LoxryColors.Warning) },
        title = { Text("Turn on developer mode?") },
        text = { Text("Developer mode lets you install extension files from storage and connect a computer for remote debugging. Anyone with access to your unlocked phone and a USB cable could then inspect your browsing. Only enable this if you know what you're doing.") },
        confirmButton = { TextButton(onClick = { vm.set(K.developerMode, true); confirmDev = false }) { Text("Enable") } },
        dismissButton = { TextButton(onClick = { confirmDev = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ExtIcon(ext: ExtensionManager, id: String) {
    val icon = ext.icons[id]
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.size(32.dp)) else Icon(Icons.Default.Extension, null, tint = MaterialTheme.colorScheme.primary)
    }
}
