@file:OptIn(ExperimentalMaterial3Api::class)

package com.loxry.browser.ui.dialogs

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.loxry.browser.engine.PermissionController
import com.loxry.browser.engine.PermissionRequest
import com.loxry.browser.engine.PromptRequest
import com.loxry.browser.engine.UiEvent
import com.loxry.browser.extensions.ExtensionManager
import com.loxry.browser.search.UrlUtils
import com.loxry.browser.ui.BrowserViewModel
import com.loxry.browser.ui.theme.LoxryColors
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoView
import java.util.Calendar
import java.util.Locale

@Composable
fun BrowserDialogs(vm: BrowserViewModel) {
    val prompts = vm.c.prompts
    val perms = vm.c.permissions
    prompts.queue.firstOrNull()?.let { PromptDialog(it) { prompts.remove(it) } }
    if (prompts.queue.isEmpty()) perms.queue.firstOrNull()?.let { PermissionDialog(it, perms) }
    vm.c.downloads.pending?.let { DownloadConfirm(vm) }
    vm.c.extensions.installPrompt?.let { InstallDialog(vm) }
    vm.c.extensions.permissionPrompt?.let { p ->
        AlertDialog(
            onDismissRequest = { p.respond(false); vm.c.extensions.permissionPrompt = null },
            title = { Text(p.extension.metaData.name ?: "Extension") },
            text = {
                Column {
                    Text(p.title)
                    Spacer(Modifier.height(8.dp))
                    (p.permissions + p.origins).forEach { Text("• " + ExtensionManager.describePermission(it), style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { p.respond(true); vm.c.extensions.permissionPrompt = null }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { p.respond(false); vm.c.extensions.permissionPrompt = null }) { Text("Deny") } },
        )
    }
    vm.c.extensions.popup?.let { ExtensionPopupSheet(vm) }
    vm.tabs.contextMenu?.let { ContextMenuSheet(vm) }
}

@Composable
private fun PromptDialog(p: PromptRequest, remove: () -> Unit) {
    val context = LocalContext.current
    fun finish(block: () -> Unit) {
        block(); remove()
    }
    val origin = p.tab?.let { UrlUtils.displayHost(it.url) }.orEmpty()
    when (p) {
        is PromptRequest.Alert -> AlertDialog(
            onDismissRequest = { finish { p.dismiss() } },
            title = { Text(p.prompt.title?.takeIf { it.isNotBlank() } ?: origin) },
            text = { Text(p.prompt.message.orEmpty(), modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { finish { p.dismiss() } }) { Text("OK") } },
        )
        is PromptRequest.Button -> AlertDialog(
            onDismissRequest = { finish { p.respond(p.prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)) } },
            title = { Text(p.prompt.title?.takeIf { it.isNotBlank() } ?: origin) },
            text = { Text(p.prompt.message.orEmpty(), modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { finish { p.respond(p.prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE)) } }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { finish { p.respond(p.prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE)) } }) { Text("Cancel") } },
        )
        is PromptRequest.Text -> {
            var value by remember(p) { mutableStateOf(p.prompt.defaultValue.orEmpty()) }
            AlertDialog(
                onDismissRequest = { finish { p.dismiss() } },
                title = { Text(p.prompt.title?.takeIf { it.isNotBlank() } ?: origin) },
                text = {
                    Column {
                        p.prompt.message?.let { Text(it) }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value, { value = it }, singleLine = true)
                    }
                },
                confirmButton = { TextButton(onClick = { finish { p.respond(p.prompt.confirm(value)) } }) { Text("OK") } },
                dismissButton = { TextButton(onClick = { finish { p.dismiss() } }) { Text("Cancel") } },
            )
        }
        is PromptRequest.Auth -> {
            val onlyPassword = (p.prompt.authOptions.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0
            var user by remember(p) { mutableStateOf(p.prompt.authOptions.username.orEmpty()) }
            var pass by remember(p) { mutableStateOf(p.prompt.authOptions.password.orEmpty()) }
            AlertDialog(
                onDismissRequest = { finish { p.dismiss() } },
                title = { Text("Sign in to $origin") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.prompt.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        if (!onlyPassword) OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true)
                        OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true,
                            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    }
                },
                confirmButton = { TextButton(onClick = { finish { p.respond(if (onlyPassword) p.prompt.confirm(pass) else p.prompt.confirm(user, pass)) } }) { Text("Sign in") } },
                dismissButton = { TextButton(onClick = { finish { p.dismiss() } }) { Text("Cancel") } },
            )
        }
        is PromptRequest.Choice -> ChoiceDialog(p) { remove() }
        is PromptRequest.Confirm -> AlertDialog(
            onDismissRequest = { finish { p.respond(p.deny()) } },
            title = { Text(p.title) },
            text = { Text(p.message) },
            confirmButton = { TextButton(onClick = { finish { p.respond(p.accept()) } }) { Text("Continue") } },
            dismissButton = { TextButton(onClick = { finish { p.respond(p.deny()) } }) { Text("Stay") } },
        )
        is PromptRequest.Color -> {
            val palette = listOf("#000000", "#FFFFFF", "#8B5CF6", "#6366F1", "#0EA5E9", "#22D3EE", "#14B8A6", "#22C55E",
                "#EAB308", "#F59E0B", "#EF4444", "#EC4899", "#64748B", "#A16207", "#7C2D12", "#1E3A8A")
            var hex by remember(p) { mutableStateOf(p.prompt.defaultValue ?: "#8B5CF6") }
            AlertDialog(
                onDismissRequest = { finish { p.dismiss() } },
                title = { Text("Choose a color") },
                text = {
                    Column {
                        palette.chunked(4).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 5.dp)) {
                                row.forEach { c ->
                                    val color = Color(android.graphics.Color.parseColor(c))
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(color)
                                        .border(if (hex.equals(c, true)) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                        .clickable { hex = c })
                                }
                            }
                        }
                        OutlinedTextField(hex, { hex = it }, singleLine = true, label = { Text("Hex") })
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        val valid = Regex("^#[0-9a-fA-F]{6}$").matches(hex)
                        finish { if (valid) p.respond(p.prompt.confirm(hex.lowercase())) else p.dismiss() }
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { finish { p.dismiss() } }) { Text("Cancel") } },
            )
        }
        is PromptRequest.DateTime -> LaunchedEffect(p) { showDateTime(context, p) { remove() } }
        is PromptRequest.Js -> {
            var value by remember(p) { mutableStateOf(p.defaultValue.orEmpty()) }
            val title = when (p.kind) {
                PromptRequest.Js.Kind.BEFORE_UNLOAD -> "Leave this page?"
                else -> origin.ifBlank { "This page says" }
            }
            AlertDialog(
                onDismissRequest = { finish { p.dismiss() } },
                title = { Text(title) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(if (p.kind == PromptRequest.Js.Kind.BEFORE_UNLOAD) "Changes you made may not be saved." else p.message)
                        if (p.kind == PromptRequest.Js.Kind.PROMPT) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value, { value = it }, singleLine = true)
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { finish { p.confirm(value) } }) { Text(if (p.kind == PromptRequest.Js.Kind.BEFORE_UNLOAD) "Leave" else "OK") }
                },
                dismissButton = if (p.kind == PromptRequest.Js.Kind.ALERT) null else ({
                    TextButton(onClick = { finish { p.dismiss() } }) { Text(if (p.kind == PromptRequest.Js.Kind.BEFORE_UNLOAD) "Stay" else "Cancel") }
                }),
            )
        }
        is PromptRequest.File -> Unit
    }
}

private fun showDateTime(context: Context, p: PromptRequest.DateTime, done: () -> Unit) {
    val cal = Calendar.getInstance()
    val type = p.prompt.type
    fun pad(n: Int) = n.toString().padStart(2, '0')
    val pickTime = { y: Int?, m: Int?, d: Int? ->
        TimePickerDialog(context, { _, h, min ->
            val time = "${pad(h)}:${pad(min)}"
            val value = if (y != null) "$y-${pad(m!! + 1)}-${pad(d!!)}T$time" else time
            p.respond(p.prompt.confirm(value)); done()
        }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), true).apply {
            setOnCancelListener { p.dismiss(); done() }
        }.show()
    }
    if (type == PromptDelegate.DateTimePrompt.Type.TIME) {
        pickTime(null, null, null); return
    }
    DatePickerDialog(context, { _, y, m, d ->
        when (type) {
            PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> pickTime(y, m, d)
            PromptDelegate.DateTimePrompt.Type.MONTH -> { p.respond(p.prompt.confirm("$y-${pad(m + 1)}")); done() }
            PromptDelegate.DateTimePrompt.Type.WEEK -> {
                val c = Calendar.getInstance(Locale.UK).apply { set(y, m, d); minimalDaysInFirstWeek = 4; firstDayOfWeek = Calendar.MONDAY }
                p.respond(p.prompt.confirm("${c.getWeekYear()}-W${pad(c.get(Calendar.WEEK_OF_YEAR))}")); done()
            }
            else -> { p.respond(p.prompt.confirm("$y-${pad(m + 1)}-${pad(d)}")); done() }
        }
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).apply {
        setOnCancelListener { p.dismiss(); done() }
    }.show()
}

private data class FlatChoice(val choice: PromptDelegate.ChoicePrompt.Choice, val header: Boolean)

@Composable
private fun ChoiceDialog(p: PromptRequest.Choice, remove: () -> Unit) {
    val multiple = p.prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
    val flat = remember(p) {
        buildList {
            fun walk(list: Array<out PromptDelegate.ChoicePrompt.Choice>?) {
                list?.forEach { c ->
                    if (c.items != null) {
                        add(FlatChoice(c, true)); walk(c.items)
                    } else if (!c.separator) add(FlatChoice(c, false))
                }
            }
            walk(p.prompt.choices)
        }
    }
    var selected by remember(p) { mutableStateOf(flat.filter { !it.header && it.choice.selected }.map { it.choice.id }.toSet()) }
    AlertDialog(
        onDismissRequest = { p.dismiss(); remove() },
        title = { Text(p.prompt.title?.takeIf { it.isNotBlank() } ?: "Select") },
        text = {
            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                items(flat) { f ->
                    if (f.header) {
                        Text(f.choice.label.orEmpty(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
                    } else {
                        val isSel = f.choice.id in selected
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !f.choice.disabled) {
                                    if (multiple) selected = if (isSel) selected - f.choice.id else selected + f.choice.id
                                    else {
                                        p.respond(p.prompt.confirm(f.choice)); remove()
                                    }
                                }
                                .padding(vertical = 12.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(f.choice.label.orEmpty(), modifier = Modifier.weight(1f),
                                color = if (f.choice.disabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
                            if (isSel) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (multiple) TextButton(onClick = { p.respond(p.prompt.confirm(selected.toTypedArray())); remove() }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = { p.dismiss(); remove() }) { Text("Cancel") } },
    )
}

@Composable
private fun PermissionDialog(req: PermissionRequest, perms: PermissionController) {
    val host = UrlUtils.displayHost(req.tab.url)
    when (req) {
        is PermissionRequest.Content -> AlertDialog(
            onDismissRequest = { perms.answerContent(req, false) },
            title = { Text(PermissionController.label(req.permission.permission)) },
            text = { Text(PermissionController.question(req.permission.permission, host.ifBlank { "this site" })) },
            confirmButton = { TextButton(onClick = { perms.answerContent(req, true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { perms.answerContent(req, false) }) { Text("Block") } },
        )
        is PermissionRequest.WebMedia -> {
            val what = listOfNotNull(if (req.wantsVideo) "camera" else null, if (req.wantsAudio) "microphone" else null).joinToString(" and ")
            AlertDialog(
                onDismissRequest = { perms.answerWebMedia(req, false) },
                title = { Text(if (what.isNotEmpty()) "Use your $what?" else "Play protected content?") },
                text = { Text(if (what.isNotEmpty()) "${req.origin} wants to use your $what." else "${req.origin} wants to play DRM-protected media.") },
                confirmButton = { TextButton(onClick = { perms.answerWebMedia(req, true) }) { Text("Allow") } },
                dismissButton = { TextButton(onClick = { perms.answerWebMedia(req, false) }) { Text("Block") } },
            )
        }
        is PermissionRequest.WebGeo -> AlertDialog(
            onDismissRequest = { perms.answerWebGeo(req, false) },
            title = { Text("Location") },
            text = { Text("Allow ${UrlUtils.host(req.origin).ifBlank { req.origin }} to access your location?") },
            confirmButton = { TextButton(onClick = { perms.answerWebGeo(req, true) }) { Text("Allow") } },
            dismissButton = { TextButton(onClick = { perms.answerWebGeo(req, false) }) { Text("Block") } },
        )
        is PermissionRequest.Media -> {
            var video by remember(req) { mutableStateOf(req.video.firstOrNull { it.source == MediaSource.SOURCE_CAMERA } ?: req.video.firstOrNull()) }
            val audio = req.audio.firstOrNull()
            val what = listOfNotNull(if (req.video.isNotEmpty()) "camera" else null, if (req.audio.isNotEmpty()) "microphone" else null).joinToString(" and ")
            AlertDialog(
                onDismissRequest = { perms.answerMedia(req, null, null) },
                title = { Text("Use your $what?") },
                text = {
                    Column {
                        Text("$host wants to use your $what.")
                        if (req.video.size > 1) {
                            Spacer(Modifier.height(10.dp))
                            req.video.forEach { s ->
                                Row(Modifier.fillMaxWidth().clickable { video = s }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = video == s, onCheckedChange = { video = s })
                                    Text(s.name ?: "Camera")
                                }
                            }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { perms.answerMedia(req, video, audio) }) { Text("Allow") } },
                dismissButton = { TextButton(onClick = { perms.answerMedia(req, null, null) }) { Text("Block") } },
            )
        }
    }
}

@Composable
private fun DownloadConfirm(vm: BrowserViewModel) {
    val d = vm.c.downloads.pending ?: return
    AlertDialog(
        onDismissRequest = { vm.c.downloads.cancelPending() },
        icon = if (d.dangerous) ({ Icon(Icons.Default.Warning, null, tint = LoxryColors.Warning) }) else null,
        title = { Text(if (d.dangerous) "This file could harm your device" else "Download file?") },
        text = {
            Column {
                Text(d.fileName, style = MaterialTheme.typography.titleSmall)
                Text(
                    listOfNotNull(d.mimeType, if (d.size > 0) android.text.format.Formatter.formatShortFileSize(LocalContext.current, d.size) else null,
                        UrlUtils.displayHost(d.url).takeIf { it.isNotBlank() }).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (d.dangerous) {
                    Spacer(Modifier.height(10.dp))
                    Text("Apps and scripts from unknown sources can install malware. Only download it if you trust ${UrlUtils.displayHost(d.url).ifBlank { "the source" }}.",
                        style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(6.dp))
                Text("Saved to Download/Loxry", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { vm.c.downloads.confirmPending() }) { Text(if (d.dangerous) "Download anyway" else "Download") } },
        dismissButton = { TextButton(onClick = { vm.c.downloads.cancelPending() }) { Text("Cancel") } },
    )
}

@Composable
private fun InstallDialog(vm: BrowserViewModel) {
    val ext = vm.c.extensions
    val p = ext.installPrompt ?: return
    var allowPrivate by remember(p) { mutableStateOf(false) }
    val described = (p.permissions + p.origins).map { ExtensionManager.describePermission(it) }.distinct()
    AlertDialog(
        onDismissRequest = { p.respond(false, false); ext.installPrompt = null },
        icon = { Icon(Icons.Default.Extension, null) },
        title = { Text("Add ${p.extension.metaData.name ?: "extension"}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                p.extension.metaData.creatorName?.let { Text("by $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Spacer(Modifier.height(10.dp))
                if (described.isEmpty()) Text("This extension requests no special permissions.")
                else {
                    Text("It will be able to:", style = MaterialTheme.typography.titleSmall)
                    described.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (p.dataCollection.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Data the developer says it collects: " + p.dataCollection.joinToString(), style = MaterialTheme.typography.bodySmall)
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { allowPrivate = !allowPrivate }) {
                    Checkbox(allowPrivate, { allowPrivate = it })
                    Text("Allow in private tabs", style = MaterialTheme.typography.bodyMedium)
                }
                Text("Only install extensions you trust. Extensions with access to all websites can read everything you do in Loxry.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { p.respond(true, allowPrivate); ext.installPrompt = null }) { Text("Add") } },
        dismissButton = { TextButton(onClick = { p.respond(false, false); ext.installPrompt = null }) { Text("Cancel") } },
    )
}

@Composable
private fun ExtensionPopupSheet(vm: BrowserViewModel) {
    val ext = vm.c.extensions
    val popup = ext.popup ?: return
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = { ext.closePopup() }, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Text(popup.extension.metaData.name ?: "Extension", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        val view = remember(popup) {
            GeckoView(context).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                setSession(popup.session)
            }
        }
        DisposableEffect(popup) { onDispose { view.releaseSession() } }
        AndroidView({ view }, Modifier.fillMaxWidth().height(520.dp))
    }
}

@Composable
private fun ContextMenuSheet(vm: BrowserViewModel) {
    val req = vm.tabs.contextMenu ?: return
    val context = LocalContext.current
    val link = req.linkUri
    val src = req.srcUri
    fun close() {
        vm.tabs.contextMenu = null
    }
    fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("link", text))
        vm.tabs.emit(UiEvent.Message("Copied"))
    }
    ModalBottomSheet(onDismissRequest = ::close, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(bottom = 20.dp)) {
            Text((link ?: src).orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            @Composable
            fun item(label: String, action: () -> Unit) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().clickable { close(); action() }.padding(horizontal = 20.dp, vertical = 14.dp))
            }
            if (link != null) {
                item("Open in new tab") { vm.openInNewTab(link, private = req.tab.isPrivate, background = true); vm.tabs.emit(UiEvent.Message("Opened in background tab")) }
                if (!req.tab.isPrivate) item("Open in private tab") { vm.openInNewTab(link, private = true) }
                item("Copy link") { copy(link) }
                item("Share link") { com.loxry.browser.ui.browser.LocalBridgeHolder.bridge?.share(link, req.title ?: link) }
            }
            if (src != null) {
                item("Open image in new tab") { vm.openInNewTab(src, private = req.tab.isPrivate) }
                item("Copy image address") { copy(src) }
                if (UrlUtils.isHttp(src)) item("Download image") { vm.downloadUrl(src, req.tab) }
            }
        }
    }
}
