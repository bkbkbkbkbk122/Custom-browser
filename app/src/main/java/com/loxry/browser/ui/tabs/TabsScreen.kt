@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.loxry.browser.ui.tabs

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.loxry.browser.engine.Tab
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.components.SiteAvatar
import com.loxry.browser.ui.theme.LocalLoxry
import com.loxry.browser.ui.theme.LoxryColors

@Composable
fun TabsScreen(vm: BrowserViewModel) {
    val settings by vm.settings.collectAsState()
    val closed by vm.recentlyClosed.collectAsState()
    val bridge = LocalBridge.current
    val haptics = LocalHapticFeedback.current
    var group by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<Tab?>(null) }
    var showClosed by remember { mutableStateOf(false) }
    val private = vm.showTabsPrivate
    val locked = private && settings.privateTabLock && !vm.privateUnlocked
    val all = vm.tabs.tabs.filter { it.isPrivate == private }
    val groups = all.mapNotNull { it.groupName }.distinct()
    val shown = if (group == null) all else all.filter { it.groupName == group }
    val wide = LocalConfiguration.current.screenWidthDp
    val columns = when {
        wide >= 900 -> 4
        wide >= 600 -> 3
        else -> settings.tabGridColumns.coerceIn(1, 3)
    }
    BackHandler { vm.screen = Screen.BROWSER }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SegmentedToggle(private) { p ->
                vm.showTabsPrivate = p
                group = null
            }
            Spacer(Modifier.weight(1f))
            if (!private) IconButton(onClick = { showClosed = true }) { Icon(Icons.Default.History, "Recently closed") }
            TextButton(onClick = { vm.tabs.closeAll(private); if (private) vm.privateUnlocked = false }, enabled = all.isNotEmpty() && !locked) { Text("Close all") }
        }
        if (groups.isNotEmpty() && !locked) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = group == null, onClick = { group = null }, label = { Text("All ${all.size}") }) }
                items(groups) { g ->
                    FilterChip(selected = group == g, onClick = { group = g }, label = { Text("$g ${all.count { it.groupName == g }}") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)))
                }
            }
        }
        Box(Modifier.weight(1f)) {
            when {
                locked -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Lock, null, Modifier.size(48.dp), tint = LoxryColors.VioletBright)
                    Spacer(Modifier.height(12.dp))
                    Text("Private tabs are locked", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { bridge?.authenticate("Unlock private tabs") { vm.privateUnlocked = true } }) { Text("Unlock") }
                }
                shown.isEmpty() -> Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(if (private) Icons.Outlined.VisibilityOff else Icons.Outlined.Tab, null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Text(if (private) "No private tabs" else "No open tabs", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(shown, key = { it.id }) { t ->
                        TabCard(
                            tab = t,
                            selected = t.id == vm.tabs.selectedId,
                            onClick = { vm.selectTab(t) },
                            onClose = {
                                if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                vm.tabs.close(t)
                            },
                            onLongPress = {
                                if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuFor = t
                            },
                            modifier = Modifier.animateItem(),
                        )
                    }
                    item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(80.dp)) }
                }
            }
            Surface(
                onClick = {
                    if (private && settings.privateTabLock && !vm.privateUnlocked) bridge?.authenticate("Open a private tab") { vm.privateUnlocked = true; vm.newTab(true) }
                    else vm.newTab(private)
                },
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                Row(
                    Modifier.background(LocalLoxry.current.brand).padding(horizontal = 22.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Add, null, tint = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(if (private) "New private tab" else "New tab", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    menuFor?.let { t -> TabMenu(vm, t, groups) { menuFor = null } }
    if (showClosed) {
        ModalBottomSheet(onDismissRequest = { showClosed = false }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            Text("Recently closed", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            if (closed.isEmpty()) Text("Nothing here yet", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(20.dp))
            closed.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clickable { showClosed = false; vm.tabs.reopen(c); vm.screen = Screen.BROWSER }.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SiteAvatar(UrlUtils.host(c.url), 32.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(c.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(UrlUtils.displayHost(c.url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SegmentedToggle(private: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(4.dp)) {
        listOf(false to "Tabs", true to "Private").forEach { (p, label) ->
            val active = p == private
            Box(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(if (active) (if (p) LoxryColors.VioletDeep else MaterialTheme.colorScheme.surfaceContainerHighest) else Color.Transparent)
                    .clickable { onChange(p) }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (active && p) Color.White else MaterialTheme.colorScheme.onSurface) }
        }
    }
}

@Composable
private fun TabCard(tab: Tab, selected: Boolean, onClick: () -> Unit, onClose: () -> Unit, onLongPress: () -> Unit, modifier: Modifier) {
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SiteAvatar(tab.host.ifBlank { "loxry" }, 20.dp, icon = tab.favicon)
            Spacer(Modifier.width(8.dp))
            Text(tab.displayTitle, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Close, "Close tab", Modifier.size(16.dp)) }
        }
        Box(Modifier.fillMaxWidth().aspectRatio(0.78f).background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            val thumb = tab.thumbnail
            if (thumb != null && !tab.showHome) {
                Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alignment = Alignment.TopCenter)
            } else {
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    com.loxry.browser.ui.components.BrandMark(40.dp)
                    if (!tab.showHome) {
                        Spacer(Modifier.height(8.dp))
                        Text(UrlUtils.displayHost(tab.url), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            tab.groupName?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(LoxryColors.VioletDeep.copy(alpha = 0.85f)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
            Text(
                if (tab.isChromium) "Chromium" else "Gecko", style = MaterialTheme.typography.labelSmall, color = Color.White,
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.5f)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (!tab.isLive && !tab.showHome) {
                Text("Sleeping", style = MaterialTheme.typography.labelSmall, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
}

@Composable
private fun TabMenu(vm: BrowserViewModel, tab: Tab, groups: List<String>, onDismiss: () -> Unit) {
    var newGroup by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(tab.displayTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            @Composable
            fun row(label: String, action: () -> Unit) = Text(label, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().clickable { action() }.padding(horizontal = 20.dp, vertical = 14.dp))
            row("New group…") { newGroup = true }
            groups.filter { it != tab.groupName }.forEach { g -> row("Move to “$g”") { vm.tabs.moveToGroup(tab, g); onDismiss() } }
            if (tab.groupName != null) row("Remove from group") { vm.tabs.moveToGroup(tab, null); onDismiss() }
            if (!tab.showHome) row("Duplicate tab") { vm.tabs.newTab(tab.url, tab.isPrivate, select = false, parent = tab); onDismiss() }
            val other = if (tab.isChromium) com.loxry.browser.data.EngineType.GECKO else com.loxry.browser.data.EngineType.CHROMIUM
            if (!tab.showHome) row("Open in ${other.label}") { vm.tabs.switchEngine(tab, other); onDismiss() }
            row("Close tab") { vm.tabs.close(tab); onDismiss() }
        }
    }
    if (newGroup) {
        AlertDialog(
            onDismissRequest = { newGroup = false },
            title = { Text("New tab group") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true, placeholder = { Text("e.g. Research") }) },
            confirmButton = { TextButton(onClick = { vm.tabs.moveToGroup(tab, name); newGroup = false; onDismiss() }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newGroup = false }) { Text("Cancel") } },
        )
    }
}
