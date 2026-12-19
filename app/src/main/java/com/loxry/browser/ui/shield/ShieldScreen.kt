@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.shield

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.loxry.browser.data.SettingsRepository.K
import com.loxry.browser.data.ShieldLevel
import com.loxry.browser.shield.ShieldManager
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.components.SectionLabel
import com.loxry.browser.ui.components.SettingsGroup
import com.loxry.browser.ui.components.SettingRow
import com.loxry.browser.ui.components.SwitchRow
import com.loxry.browser.ui.library.LibraryScaffold
import com.loxry.browser.ui.theme.LocalLoxry
import com.loxry.browser.ui.theme.LoxryColors
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ShieldScreen(vm: BrowserViewModel) {
    val s by vm.settings.collectAsState()
    val totals by vm.shieldTotals.collectAsState()
    val shield = vm.c.shield
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val from = remember { fmt.format(Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }.time) }
    val daily by shield.daily(from).collectAsState(initial = emptyList())
    val exceptions by shield.exceptions.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editRules by remember { mutableStateOf(false) }
    var editLists by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    val x = LocalLoxry.current
    val total = totals.sumOf { it.total }

    LibraryScaffold("Loxry Shield", { vm.screen = Screen.BROWSER }) {
        LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = Color.Transparent, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.background(x.brand).padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Shield, null, tint = Color.White, modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(if (s.shieldEnabled) "Protection on" else "Protection off", color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Switch(checked = s.shieldEnabled, onCheckedChange = { vm.set(K.shieldEnabled, it) })
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("%,d".format(total), color = Color.White, style = MaterialTheme.typography.displaySmall)
                        Text("requests and pop-ups actually blocked on this device", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(16.dp))
                        WeekChart(daily.associate { it.day to it.total }, from)
                    }
                }
            }
            item { SectionLabel("Protection level") }
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LevelCard("Standard", "Ads + tracking protection, pages stay fast", s.shieldLevel == ShieldLevel.STANDARD, Modifier.weight(1f)) { vm.set(K.shieldLevel, ShieldLevel.STANDARD.name) }
                    LevelCard("Aggressive", "Strict tracking protection, trackers list, element hiding", s.shieldLevel == ShieldLevel.AGGRESSIVE, Modifier.weight(1f)) { vm.set(K.shieldLevel, ShieldLevel.AGGRESSIVE.name) }
                    LevelCard("Custom", "Choose each layer yourself", s.shieldLevel == ShieldLevel.CUSTOM, Modifier.weight(1f)) { vm.set(K.shieldLevel, ShieldLevel.CUSTOM.name) }
                }
            }
            if (s.shieldLevel == ShieldLevel.CUSTOM) item {
                Spacer(Modifier.height(12.dp))
                SettingsGroup {
                    SwitchRow("Strict tracking protection", "Gecko's strict list: blocks more trackers, may break some sites", s.customEtpStrict) { vm.set(K.customEtpStrict, it) }
                    SwitchRow("EasyList", "Blocks most advertisements", s.customEasyList) { vm.set(K.customEasyList, it) }
                    SwitchRow("EasyPrivacy", "Blocks analytics and tracking scripts", s.customEasyPrivacy) { vm.set(K.customEasyPrivacy, it) }
                    SwitchRow("Hide ad elements", "Cosmetic filtering removes empty ad boxes", s.customCosmetic) { vm.set(K.customCosmetic, it) }
                }
            }
            item { SectionLabel("Always blocked when Shield is on") }
            item {
                SettingsGroup {
                    SwitchRow("Cryptominers", "Scripts that use your device to mine cryptocurrency", s.blockCryptominers) { vm.set(K.blockCryptominers, it) }
                    SwitchRow("Fingerprinters", "Scripts that identify your device", s.blockFingerprinters) { vm.set(K.blockFingerprinters, it) }
                    SwitchRow("Pop-ups", "Windows opened without you tapping", s.blockPopups) { vm.set(K.blockPopups, it) }
                }
            }
            item { SectionLabel("What was blocked") }
            item {
                SettingsGroup {
                    if (totals.isEmpty()) SettingRow("Nothing blocked yet", "Counts appear as you browse. Loxry only counts what it really blocks.")
                    totals.sortedByDescending { it.total }.forEach { t ->
                        SettingRow(ShieldManager.label(t.category), trailing = { Text("%,d".format(t.total), style = MaterialTheme.typography.titleSmall) })
                    }
                    SettingRow("Reset statistics", onClick = { confirmReset = true })
                }
            }
            item { SectionLabel("Filter lists") }
            item {
                SettingsGroup {
                    SettingRow(
                        "Chromium engine",
                        "${"%,d".format(shield.nativeRules)} network rules · ${"%,d".format(shield.nativeCosmeticRules)} element rules" + if (shield.nativeUpdating) " · updating…" else "",
                        trailing = {
                            IconButton(onClick = { shield.updateListsNow() }, enabled = !shield.nativeUpdating) { Icon(Icons.Default.Refresh, "Update lists now") }
                        },
                    )
                    shield.nativeLists.forEach { l -> ListRow(l) }
                    SettingRow(
                        if (shield.engineConnected) "Gecko engine" else "Gecko engine (starting…)",
                        "${"%,d".format(shield.engineRules)} network rules · ${"%,d".format(shield.cosmeticRules)} element rules" + if (shield.updating) " · updating…" else "",
                    )
                    shield.lists.forEach { l -> ListRow(l) }
                    SettingRow("Extra filter lists", "Add list URLs in EasyList format (one per line)", onClick = { editLists = true })
                    SettingRow("Custom rules", if (s.customFilterRules.isBlank()) "Write your own rules, e.g. ||example.com^ or example.com##.banner" else "${s.customFilterRules.lines().count { it.isNotBlank() }} rules", onClick = { editRules = true })
                    SettingRow("Lists update automatically every 4 days while Loxry runs.")
                }
            }
            item { SectionLabel("Sites with Shield turned off") }
            item {
                SettingsGroup {
                    if (exceptions.isEmpty()) SettingRow("None", "Turn Shield off for a site from the lock icon in the address bar.")
                    exceptions.forEach { host ->
                        SettingRow(host, trailing = {
                            IconButton(onClick = { scope.launch { shield.setSiteException(host, false, null, false) } }) { Icon(Icons.Default.Close, "Remove exception") }
                        })
                    }
                }
            }
            item {
                Text(
                    "Loxry Shield blocks a large share of ads and trackers, but no blocker catches everything; some sites serve ads from their own servers.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp),
                )
            }
        }
    }

    if (editRules) TextEditorDialog("Custom rules", s.customFilterRules, "||ads.example.com^\nexample.com##.sponsored\n@@||example.com^\$document", onDismiss = { editRules = false }) {
        vm.set(K.customFilterRules, it); editRules = false
    }
    if (editLists) TextEditorDialog("Extra filter lists", s.extraFilterLists, "https://example.com/list.txt", onDismiss = { editLists = false }) {
        vm.set(K.extraFilterLists, it); editLists = false
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text("Reset statistics?") },
        confirmButton = { TextButton(onClick = { scope.launch { shield.resetStats() }; confirmReset = false }) { Text("Reset") } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ListRow(l: com.loxry.browser.shield.FilterListStatus) {
    SettingRow(
        "   " + l.title,
        buildString {
            append("%,d rules".format(l.rules))
            if (l.updated > 0) append(" · updated " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(l.updated)))
            l.error?.let { append(" · $it") }
        },
    )
}

@Composable
private fun LevelCard(title: String, desc: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainer,
        border = androidx.compose.foundation.BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.height(132.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(6.dp))
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeekChart(values: Map<String, Long>, from: String) {
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayName = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val days = remember(from) {
        val c = Calendar.getInstance().apply { time = fmt.parse(from)!! }
        (0 until 7).map { val d = c.time; c.add(Calendar.DAY_OF_YEAR, 1); d }
    }
    val max = (days.maxOfOrNull { values[fmt.format(it)] ?: 0L } ?: 0L).coerceAtLeast(1L)
    Column {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val slot = size.width / 7f
            val barW = slot * 0.5f
            days.forEachIndexed { i, d ->
                val v = values[fmt.format(d)] ?: 0L
                val h = (v.toFloat() / max) * size.height
                drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(i * slot + (slot - barW) / 2, 0f), Size(barW, size.height), CornerRadius(8f, 8f))
                if (v > 0) drawRoundRect(Color.White, Offset(i * slot + (slot - barW) / 2, size.height - h), Size(barW, h), CornerRadius(8f, 8f))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            days.forEach { Text(dayName.format(it), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center) }
        }
    }
}

@Composable
fun TextEditorDialog(title: String, initial: String, placeholder: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(text, { text = it }, placeholder = { Text(placeholder, fontFamily = FontFamily.Monospace) },
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                modifier = Modifier.fillMaxWidth().height(260.dp))
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
