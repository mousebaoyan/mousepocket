package cn.mousebaoyan.mousepocket.ui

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The forum's paper and sea teal, with 鼠钟's clay for what runs out of time (docs/experience.md §14). */
@Immutable
class Palette(
    val paper: Color,
    val ink: Color,
    /** Second to what matters: times, names. */
    val soft: Color,
    val bubble: Color,
    val line: Color,
    val teal: Color,
    val onTeal: Color,
    val tealWash: Color,
    /** Only for deadlines and countdowns. */
    val clay: Color,
    val clayWash: Color,
    /** Unread, and what is picked. */
    val sun: Color,
    val apricot: Color,
    val dark: Boolean,
)

private val Light = Palette(
    paper = Color(0xFFFEFDFB), ink = Color(0xFF1F2A28), soft = Color(0xFF686D66), bubble = Color(0xFFF5F2EC),
    line = Color(0xFFEEE9E0), teal = Color(0xFF2B7A6B), onTeal = Color.White, tealWash = Color(0xFFE3EFEB),
    clay = Color(0xFFA64E2A), clayWash = Color(0xFFFCEFE6), sun = Color(0xFFEF9F70), apricot = Color(0xFFF6BD94), dark = false,
)

private val Dark = Palette(
    paper = Color(0xFF161B1A), ink = Color(0xFFECE7DC), soft = Color(0xFFA09F96), bubble = Color(0xFF222927),
    line = Color(0xFF29312F), teal = Color(0xFF7CC4B8), onTeal = Color(0xFF10201D), tealWash = Color(0xFF20332F),
    clay = Color(0xFFFFB59A), clayWash = Color(0xFF33261F), sun = Color(0xFFC9845F), apricot = Color(0xFFA8694A), dark = true,
)

/** The phone's own colours, except clay: running out of time looks the same on every phone. */
private fun Palette.on(scheme: ColorScheme) = Palette(
    paper = scheme.surface, ink = scheme.onSurface, soft = scheme.onSurfaceVariant, bubble = scheme.surfaceContainer,
    line = scheme.outlineVariant, teal = scheme.primary, onTeal = scheme.onPrimary, tealWash = scheme.primaryContainer,
    clay = clay, clayWash = clayWash, sun = sun, apricot = scheme.tertiaryContainer, dark = dark,
)

val LocalPalette = staticCompositionLocalOf { Light }

val colors: Palette @Composable get() = LocalPalette.current

/** Text by what it is for. Headings of a section are smaller than what they head, and quieter. */
object Type {
    private val base = TextStyle(
        fontSize = 16.sp, lineHeight = 1.5.em,
        lineBreak = LineBreak.Paragraph,
    )
    val body = base
    val page = base.copy(fontSize = 23.sp, lineHeight = 1.35.em, fontWeight = FontWeight.Bold)
    val title = base.copy(fontSize = 18.sp, lineHeight = 1.4.em, fontWeight = FontWeight.SemiBold)
    val item = base.copy(lineHeight = 1.45.em)
    val section = base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    val small = base.copy(fontSize = 13.sp, lineHeight = 1.45.em)
    val tiny = base.copy(fontSize = 12.sp, lineHeight = 1.4.em)
    val button = base.copy(fontSize = 14.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold)
}

private fun scheme(p: Palette): ColorScheme {
    val base = if (p.dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = p.teal, onPrimary = p.onTeal, primaryContainer = p.tealWash, onPrimaryContainer = p.teal,
        secondary = p.teal, onSecondary = p.onTeal, secondaryContainer = p.tealWash, onSecondaryContainer = p.teal,
        tertiary = p.clay, tertiaryContainer = p.clayWash, onTertiaryContainer = p.clay,
        background = p.paper, onBackground = p.ink, surface = p.paper, onSurface = p.ink,
        surfaceVariant = p.bubble, onSurfaceVariant = p.soft, surfaceTint = p.paper,
        surfaceContainerLowest = p.paper, surfaceContainerLow = p.paper, surfaceContainer = p.bubble,
        surfaceContainerHigh = p.bubble, surfaceContainerHighest = p.bubble,
        outline = p.soft, outlineVariant = p.line, error = p.clay, inverseSurface = p.ink, inverseOnSurface = p.paper, inversePrimary = p.apricot,
    )
}

private val typography = Typography(
    bodyLarge = Type.body, bodyMedium = Type.body.copy(fontSize = 15.sp), bodySmall = Type.small,
    titleLarge = Type.title, titleMedium = Type.item, titleSmall = Type.section,
    labelLarge = Type.button, labelMedium = Type.small, labelSmall = Type.tiny,
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp), medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun PocketTheme(dark: Boolean = isSystemInDarkTheme(), wallpaper: Boolean = false, content: @Composable () -> Unit) {
    val own = if (dark) Dark else Light
    val context = LocalContext.current
    val palette = if (wallpaper && Build.VERSION.SDK_INT >= 31) {
        own.on(if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
    } else {
        own
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme(palette), typography = typography, shapes = shapes, content = content)
    }
}
