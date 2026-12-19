@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.loxry.browser.data.db.Bookmark
import com.loxry.browser.data.db.DownloadEntry
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.LocalBridge
import com.loxry.browser.ui.Screen
import com.loxry.browser.ui.components.SiteAvatar
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

@Composable
fun LibraryScaffold(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()) {
        CenterAlignedTopAppBar(
            title = { Text(title, style = MaterialTheme.typography.titleLarge) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { actions() },
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        )
        Box(Modifier.weight(1f)) { content() }
    }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value, onChange, singleLine = true, placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, "Clear") } },
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
    )
}

@Composable
private fun LinkRow(title: String, url: String, meta: String?, onClick: () -> Unit, trailing: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        SiteAvatar(UrlUtils.host(url), 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title.ifBlank { url }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(UrlUtils.displayHost(url), meta).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

private fun dayLabel(t: Long): String {
    val now = Calendar.getInstance()
    val c = Calendar.getInstance().apply { timeInMillis = t }
    val sameYear = now.get(Calendar.YEAR) == c.get(Calendar.YEAR)
    val diff = now.get(Calendar.DAY_OF_YEAR) - c.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && diff == 0 -> "Today"
        sameYear && diff == 1 -> "Yesterday"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(t))
    }
}

@Composable
fun HistoryScreen(vm: BrowserViewModel) {
    val history by vm.history.collectAsState()
    var q by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val filtered = if (q.isBlank()) history else history.filter { it.title.contains(q, true) || it.url.contains(q, true) }
    LibraryScaffold("History", { vm.screen = Screen.BROWSER }, actions = {
        IconButton(onClick = { confirmClear = true }, enabled = history.isNotEmpty()) { Icon(Icons.Default.Delete, "Clear history") }
    }) {
        Column {
            SearchField(q, { q = it }, "Search history")
            if (filtered.isEmpty()) Empty("No history yet. Pages you visit in normal tabs appear here.")
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                var last = ""
                filtered.forEach { h ->
                    val label = dayLabel(h.lastVisited)
                    if (label != last) {
                        last = label
                        item(key = "h-$label") { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 4.dp)) }
                    }
                    item(key = h.id) {
                        LinkRow(h.title, h.url, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(h.lastVisited)), onClick = { vm.openInNewTab(h.url, private = false) }) {
                            IconButton(onClick = { vm.deleteHistory(h.id) }) { Icon(Icons.Default.Close, "Delete", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }
    }
    if (confirmClear) {
        val ranges = listOf("Last hour" to 3_600_000L, "Today" to 86_400_000L, "All time" to Long.MAX_VALUE)
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear history") },
            text = {
                Column {
                    ranges.forEach { (label, span) ->
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                            confirmClear = false
                            val since = if (span == Long.MAX_VALUE) 0L else System.currentTimeMillis() - span
                            vm.viewModelScopeLaunch { vm.c.db.history().clearSince(since) }
                        }.padding(vertical = 14.dp, horizontal = 8.dp))
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(32.dp))
}

@Composable
fun BookmarksScreen(vm: BrowserViewModel) {
    val bookmarks by vm.bookmarks.collectAsState()
    val folders by vm.folders.collectAsState()
    var folder by remember { mutableStateOf<Long?>(null) }
    var q by remember { mutableStateOf("") }
    var edit by remember { mutableStateOf<Bookmark?>(null) }
    var newFolder by remember { mutableStateOf(false) }
    val list = bookmarks.filter { (folder == null || it.folderId == folder) && (q.isBlank() || it.title.contains(q, true) || it.url.contains(q, true)) }
    LibraryScaffold("Bookmarks", { vm.screen = Screen.BROWSER }, actions = {
        IconButton(onClick = { newFolder = true }) { Icon(Icons.Default.CreateNewFolder, "New folder") }
    }) {
        Column {
            SearchField(q, { q = it }, "Search bookmarks")
            if (folders.isNotEmpty()) {
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = folder == null, onClick = { folder = null }, label = { Text("All") })
                    folders.forEach { f ->
                        var confirm by remember { mutableStateOf(false) }
                        FilterChip(selected = folder == f.id, onClick = { folder = if (folder == f.id) null else f.id },
                            label = { Text(f.name) }, leadingIcon = { Icon(Icons.Default.Folder, null, Modifier.size(16.dp)) },
                            trailingIcon = if (folder == f.id) ({ Icon(Icons.Default.Delete, "Delete folder", Modifier.size(16.dp).clickable { confirm = true }) }) else null)
                        if (confirm) AlertDialog(
                            onDismissRequest = { confirm = false },
                            title = { Text("Delete “${f.name}”?") },
                            text = { Text("Bookmarks inside are kept and moved out of the folder.") },
                            confirmButton = { TextButton(onClick = { vm.deleteFolder(f); folder = null; confirm = false }) { Text("Delete") } },
                            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                        )
                    }
                }
            }
            if (list.isEmpty()) Empty("No bookmarks. Tap the star in the menu to save a page.")
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                items(list, key = { it.id }) { b ->
                    LinkRow(b.title, b.url, folders.firstOrNull { it.id == b.folderId }?.name, onClick = { vm.openInNewTab(b.url, private = false) }) {
                        IconButton(onClick = { edit = b }) { Icon(Icons.Default.Edit, "Edit", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
    edit?.let { b ->
        var title by remember(b) { mutableStateOf(b.title) }
        var url by remember(b) { mutableStateOf(b.url) }
        var fid by remember(b) { mutableStateOf(b.folderId) }
        AlertDialog(
            onDismissRequest = { edit = null },
            title = { Text("Edit bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Address") }, singleLine = true)
                    Text("Folder", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = fid == null, onClick = { fid = null }, label = { Text("None") })
                        folders.forEach { f -> FilterChip(selected = fid == f.id, onClick = { fid = f.id }, label = { Text(f.name) }) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { vm.updateBookmark(b, title, url, fid); edit = null }) { Text("Save") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.deleteBookmark(b); edit = null }) { Text("Delete") }
                    TextButton(onClick = { edit = null }) { Text("Cancel") }
                }
            },
        )
    }
    if (newFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newFolder = false },
            title = { Text("New folder") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.addFolder(name.trim()); newFolder = false }, enabled = name.isNotBlank()) { Text("Create") } },
            dismissButton = { TextButton(onClick = { newFolder = false }) { Text("Cancel") } },
        )
    }
}

@Composable
fun DownloadsScreen(vm: BrowserViewModel) {
    val downloads by vm.downloads.collectAsState()
    val context = LocalContext.current
    val bridge = LocalBridge.current
    val progress = vm.c.downloads.progress
    LibraryScaffold("Downloads", { vm.screen = Screen.BROWSER }) {
        if (downloads.isEmpty()) Empty("Files you download are saved to Download/Loxry and listed here.")
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(downloads, key = { it.id }) { d ->
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = d.status == DownloadEntry.STATUS_DONE && d.contentUri != null) {
                        bridge?.openUri(Uri.parse(d.contentUri), d.mimeType)
                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.fileName, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val size = if (d.totalBytes > 0) android.text.format.Formatter.formatShortFileSize(context, d.totalBytes) else null
                        val status = when (d.status) {
                            DownloadEntry.STATUS_RUNNING -> "Downloading"
                            DownloadEntry.STATUS_DONE -> "Done"
                            DownloadEntry.STATUS_CANCELLED -> "Cancelled"
                            else -> "Failed"
                        }
                        Text(listOfNotNull(status, size, UrlUtils.displayHost(d.url).takeIf { it.isNotBlank() }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (d.status == DownloadEntry.STATUS_RUNNING) {
                            Spacer(Modifier.height(6.dp))
                            val p = progress[d.id]
                            if (p == null || p < 0f) LinearProgressIndicator(Modifier.fillMaxWidth()) else LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (d.status == DownloadEntry.STATUS_RUNNING) IconButton(onClick = { vm.c.downloads.cancel(d.id) }) { Icon(Icons.Default.Close, "Cancel") }
                    else IconButton(onClick = { vm.deleteDownload(d.id) }) { Icon(Icons.Default.Delete, "Remove from list", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            }
        }
    }
}
