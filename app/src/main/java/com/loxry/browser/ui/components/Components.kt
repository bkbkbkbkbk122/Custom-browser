package com.loxry.browser.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loxry.browser.ui.theme.LocalLoxry
import com.loxry.browser.ui.theme.LoxryColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Translucent "glass" container with a hairline border, used for floating chrome. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    val x = LocalLoxry.current
    Box(
        modifier
            .shadow(elevation, shape, ambientColor = Color.Black.copy(alpha = 0.4f), spotColor = Color.Black.copy(alpha = 0.4f))
            .clip(shape)
            .background(x.glass)
            .border(1.dp, x.glassBorder, shape),
        content = content,
    )
}

/** Built-in wallpapers: original artwork rendered by tools/generate_wallpapers.py, bundled as WebP. */
data class WallpaperStyle(val id: String, val name: String, val dark: Boolean = true) {
    val asset: String? get() = if (id == "none") null else "wallpapers/$id.webp"
}

val Wallpapers = listOf(
    WallpaperStyle("none", "None"),
    WallpaperStyle("aurora", "Aurora"),
    WallpaperStyle("nebula", "Nebula"),
    WallpaperStyle("dunes", "Dunes"),
    WallpaperStyle("mountains", "Mountains"),
    WallpaperStyle("liquid", "Liquid"),
    WallpaperStyle("ocean", "Deep sea"),
    WallpaperStyle("ember", "Ember"),
    WallpaperStyle("glacier", "Glacier", dark = false),
)

/** Decoded wallpapers, kept small in memory. */
object WallpaperImages {
    private val cache = android.util.LruCache<String, ImageBitmap>(4)

    suspend fun load(context: android.content.Context, id: String): ImageBitmap? {
        cache.get(id)?.let { return it }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.RGB_565 }
                when {
                    id.startsWith("content://") || id.startsWith("file://") -> {
                        val uri = Uri.parse(id)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                        var sample = 1
                        while (bounds.outWidth / sample > 1600) sample *= 2
                        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts.apply { inSampleSize = sample }) }
                    }
                    else -> Wallpapers.firstOrNull { it.id == id }?.asset?.let { a -> context.assets.open(a).use { BitmapFactory.decodeStream(it, null, opts) } }
                }?.asImageBitmap()
            }.getOrNull()
        }
        if (bmp != null) cache.put(id, bmp)
        return bmp
    }
}

fun wallpaperIsDark(id: String) = id.startsWith("content://") || id.startsWith("file://") || (Wallpapers.firstOrNull { it.id == id }?.dark ?: true)

@Composable
fun WallpaperBackground(id: String, modifier: Modifier = Modifier, scrim: Boolean = true) {
    if (id == "none" || id.isBlank()) return
    val context = LocalContext.current
    var bmp by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(id) { bmp = WallpaperImages.load(context, id) }
    val alpha by animateFloatAsState(if (bmp != null) 1f else 0f, androidx.compose.animation.core.tween(450), label = "wp")
    Box(modifier.fillMaxSize()) {
        bmp?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }, contentScale = ContentScale.Crop) }
        if (scrim && wallpaperIsDark(id)) Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.45f))),
            ),
        )
    }
}

private val avatarPalette = listOf(
    Color(0xFF8B5CF6), Color(0xFF6366F1), Color(0xFF0EA5E9), Color(0xFF14B8A6),
    Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFFEF4444), Color(0xFF22C55E),
)

/** Site icon: the favicon when the engine reported one, otherwise a monogram tile. */
@Composable
fun SiteAvatar(host: String, size: Dp = 48.dp, modifier: Modifier = Modifier, icon: ImageBitmap? = null) {
    val clean = host.removePrefix("www.").removePrefix("m.")
    val favicon = icon ?: remember(clean) { com.loxry.browser.ui.Favicons.get(clean) }
    if (favicon != null) {
        Box(modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Color.White), contentAlignment = Alignment.Center) {
            Image(favicon, null, Modifier.size(size * 0.72f))
        }
        return
    }
    val letter = clean.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar() ?: '•'
    val color = avatarPalette[abs(clean.hashCode()) % avatarPalette.size]
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.32f))
            .background(Brush.linearGradient(listOf(color, color.copy(alpha = 0.65f)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(letter.toString(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.42f).sp)
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
fun SettingsGroup(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) { Column { content() } }
}

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable (RowScope.() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, icon: ImageVector? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    SettingRow(title, subtitle, icon, onClick = if (enabled) ({ onChange(!checked) }) else null) {
        Switch(
            checked = checked, onCheckedChange = if (enabled) onChange else null, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, selected: T, subtitle: String? = null, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    SettingRow(title, subtitle ?: options.firstOrNull { it.first == selected }?.second, onClick = { open = !open })
    if (open) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (value, label) ->
                val active = value == selected
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onSelect(value); open = false }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(if (active) MaterialTheme.colorScheme.primary else Color.Transparent).border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape))
                    Spacer(Modifier.width(12.dp))
                    Text(label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun PressScale(pressed: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val s by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    Box(modifier.scale(s)) { content() }
}

@Composable
fun BrandMark(size: Dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val stroke = w * 0.11f
        drawCircle(
            Brush.linearGradient(listOf(LoxryColors.VioletBright, LoxryColors.Indigo, LoxryColors.Cyan)),
            radius = w * 0.40f, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke * 0.55f),
        )
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.40f, w * 0.30f)
            lineTo(w * 0.40f, w * 0.66f)
            lineTo(w * 0.66f, w * 0.66f)
        }
        drawPath(
            path, Brush.linearGradient(listOf(LoxryColors.VioletBright, LoxryColors.Cyan)),
            style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
        )
        drawCircle(LoxryColors.Cyan, radius = stroke * 0.55f, center = Offset(w * 0.70f, w * 0.30f))
    }
}
