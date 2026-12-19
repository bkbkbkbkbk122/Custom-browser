package com.loxry.browser.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.loxry.browser.R
import com.loxry.browser.data.ThemeMode

object LoxryColors {
    val Violet = Color(0xFF8B5CF6)
    val VioletBright = Color(0xFFA78BFA)
    val VioletDeep = Color(0xFF6D3EF0)
    val Indigo = Color(0xFF6366F1)
    val Cyan = Color(0xFF22D3EE)
    val Black = Color(0xFF000000)
    val Charcoal = Color(0xFF0E0E13)
    val Graphite = Color(0xFF16161D)
    val Slate = Color(0xFF1F1F29)
    val Mist = Color(0xFFECEBF5)
    val Success = Color(0xFF34D399)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

/** Selectable accent colors: (id, name, dark-theme accent, light-theme accent, gradient end). */
data class Accent(val id: String, val name: String, val dark: Color, val light: Color, val end: Color)

val Accents = listOf(
    Accent("violet", "Electric violet", Color(0xFFA78BFA), Color(0xFF6D3EF0), Color(0xFF22D3EE)),
    Accent("ember", "Ember", Color(0xFFFF8A5B), Color(0xFFE5532B), Color(0xFFFFC44D)),
    Accent("ocean", "Ocean", Color(0xFF60A5FA), Color(0xFF2563EB), Color(0xFF22D3EE)),
    Accent("mint", "Mint", Color(0xFF4ADE80), Color(0xFF15A34A), Color(0xFF2DD4BF)),
    Accent("rose", "Rose", Color(0xFFF472B6), Color(0xFFDB2777), Color(0xFFA78BFA)),
    Accent("gold", "Gold", Color(0xFFFBBF24), Color(0xFFB7791F), Color(0xFFF97316)),
)

fun accentFor(id: String) = Accents.firstOrNull { it.id == id } ?: Accents.first()

@Immutable
data class LoxryExtras(
    val isDark: Boolean,
    val glass: Color,
    val glassBorder: Color,
    val brand: Brush,
    val subtle: Color,
)

val LocalLoxry = staticCompositionLocalOf {
    LoxryExtras(true, Color(0xCC16161D), Color(0x14FFFFFF), Brush.linearGradient(listOf(LoxryColors.Violet, LoxryColors.Cyan)), Color(0xFF9A98AD))
}

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)
private val InterDisplay = FontFamily(
    Font(R.font.inter_display_semibold, FontWeight.SemiBold),
    Font(R.font.inter_display_bold, FontWeight.Bold),
)

private val LoxryTypography = Typography(
    displaySmall = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.4.sp),
)

private val LoxryShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun oledScheme() = darkColorScheme(
    primary = LoxryColors.VioletBright, onPrimary = Color(0xFF15062F), primaryContainer = Color(0xFF2A1A55), onPrimaryContainer = Color(0xFFE7DEFF),
    secondary = LoxryColors.Cyan, onSecondary = Color(0xFF00242B),
    background = LoxryColors.Black, onBackground = LoxryColors.Mist,
    surface = LoxryColors.Black, onSurface = LoxryColors.Mist,
    surfaceVariant = LoxryColors.Graphite, onSurfaceVariant = Color(0xFFA9A7BB),
    surfaceContainerLowest = LoxryColors.Black, surfaceContainerLow = Color(0xFF0A0A0E), surfaceContainer = Color(0xFF111117),
    surfaceContainerHigh = LoxryColors.Graphite, surfaceContainerHighest = LoxryColors.Slate,
    outline = Color(0xFF34343F), outlineVariant = Color(0xFF24242D), error = LoxryColors.Danger,
)

private fun darkScheme() = darkColorScheme(
    primary = LoxryColors.VioletBright, onPrimary = Color(0xFF15062F), primaryContainer = Color(0xFF2E1D5C), onPrimaryContainer = Color(0xFFE7DEFF),
    secondary = LoxryColors.Cyan, onSecondary = Color(0xFF00242B),
    background = LoxryColors.Charcoal, onBackground = LoxryColors.Mist,
    surface = LoxryColors.Charcoal, onSurface = LoxryColors.Mist,
    surfaceVariant = LoxryColors.Slate, onSurfaceVariant = Color(0xFFA9A7BB),
    surfaceContainerLowest = Color(0xFF09090C), surfaceContainerLow = Color(0xFF121218), surfaceContainer = LoxryColors.Graphite,
    surfaceContainerHigh = LoxryColors.Slate, surfaceContainerHighest = Color(0xFF292935),
    outline = Color(0xFF3A3A47), outlineVariant = Color(0xFF2A2A34), error = LoxryColors.Danger,
)

private fun lightScheme() = lightColorScheme(
    primary = LoxryColors.VioletDeep, onPrimary = Color.White, primaryContainer = Color(0xFFE9E1FF), onPrimaryContainer = Color(0xFF22105A),
    secondary = Color(0xFF0891B2), onSecondary = Color.White,
    background = Color(0xFFF7F6FB), onBackground = Color(0xFF141320),
    surface = Color(0xFFF7F6FB), onSurface = Color(0xFF141320),
    surfaceVariant = Color(0xFFEDEBF4), onSurfaceVariant = Color(0xFF55536A),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF2F0F8), surfaceContainer = Color(0xFFEDEBF4),
    surfaceContainerHigh = Color(0xFFE6E4EF), surfaceContainerHighest = Color(0xFFDFDCEA),
    outline = Color(0xFFC9C6D6), outlineVariant = Color(0xFFDEDBE8), error = Color(0xFFDC2626),
)

fun resolveDark(mode: ThemeMode, system: Boolean) = when (mode) {
    ThemeMode.SYSTEM -> system
    ThemeMode.LIGHT -> false
    ThemeMode.DARK, ThemeMode.OLED -> true
}

@Composable
fun LoxryTheme(mode: ThemeMode, dynamicColor: Boolean, privateMode: Boolean = false, accentId: String = "violet", content: @Composable () -> Unit) {
    val accent = accentFor(if (privateMode) "violet" else accentId)
    val dark = resolveDark(mode, isSystemInDarkTheme()) || privateMode
    val context = LocalContext.current
    val oled = mode == ThemeMode.OLED || (mode == ThemeMode.SYSTEM && dark) || privateMode
    var scheme: ColorScheme = when {
        dynamicColor && !privateMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark && oled -> oledScheme()
        dark -> darkScheme()
        else -> lightScheme()
    }
    if (dynamicColor && dark && oled && !privateMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        scheme = scheme.copy(background = Color.Black, surface = Color.Black)
    }
    if (!(dynamicColor && !privateMode && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)) {
        val a = if (dark) accent.dark else accent.light
        scheme = scheme.copy(
            primary = a,
            primaryContainer = a.copy(alpha = 0.22f).compositeOver(scheme.surface),
            onPrimaryContainer = if (dark) Color.White else Color(0xFF141320),
        )
    }
    val extras = LoxryExtras(
        isDark = dark,
        glass = if (dark) scheme.surfaceContainerHigh.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.9f),
        glassBorder = if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f),
        brand = Brush.linearGradient(listOf(if (dark) accent.dark else accent.light, accent.end)),
        subtle = scheme.onSurfaceVariant,
    )
    CompositionLocalProvider(LocalLoxry provides extras) {
        MaterialTheme(colorScheme = scheme, typography = LoxryTypography, shapes = LoxryShapes, content = content)
    }
}
