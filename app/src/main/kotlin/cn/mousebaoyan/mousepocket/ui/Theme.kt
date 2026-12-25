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
    /** Behind lists and what is read. */
    val paper: Color,
    /** Behind pages made up of parts, each on a [card]. */
    val ground: Color,
    val card: Color,
    val ink: Color,
    /** Second to what matters: times, names. */
    val soft: Color,
    val bubble: Color,
    val line: Color,
    /** Around a button, which has to be seen on any ground. */
    val edge: Color,
    val teal: Color,
    val onTeal: Color,
    val tealWash: Color,
    /** Only for deadlines and countdowns. */
    val clay: Color,
    val clayWash: Color,
    /** What went wrong, isn't allowed, or can't be taken back. */
    val red: Color,
    /** Unread, and what is picked. */
    val sun: Color,
    val apricot: Color,
    val dark: Boolean,
)

private val Light = Palette(
    paper = Color(0xFFFFFEFC), ground = Color(0xFFF5F1EA), card = Color(0xFFFFFFFF), ink = Color(0xFF1F2A28), soft = Color(0xFF686D66), bubble = Color(0xFFF5F2EC),
    line = Color(0xFFEEE9E0), edge = Color(0xFFDDD7CC), teal = Color(0xFF2B7A6B), onTeal = Color.White, tealWash = Color(0xFFE3EFEB),
    clay = Color(0xFFA64E2A), clayWash = Color(0xFFFCEFE6), red = Color(0xFFC62F26), sun = Color(0xFFEF9F70), apricot = Color(0xFFF6BD94), dark = false,
)

private val Dark = Palette(
    paper = Color(0xFF161B1A), ground = Color(0xFF101413), card = Color(0xFF1B2120), ink = Color(0xFFECE7DC), soft = Color(0xFFA09F96), bubble = Color(0xFF222927),
    line = Color(0xFF29312F), edge = Color(0xFF3A4441), teal = Color(0xFF7CC4B8), onTeal = Color(0xFF10201D), tealWash = Color(0xFF20332F),
    clay = Color(0xFFFFB59A), clayWash = Color(0xFF33261F), red = Color(0xFFFF8A7E), sun = Color(0xFFC9845F), apricot = Color(0xFFA8694A), dark = true,
)

/** The phone's own colours, except clay: running out of time looks the same on every phone. */
private fun Palette.on(scheme: ColorScheme) = Palette(
    paper = scheme.surface, ground = scheme.surfaceContainerLow, card = if (dark) scheme.surfaceContainer else scheme.surfaceContainerLowest, ink = scheme.onSurface, soft = scheme.onSurfaceVariant, bubble = scheme.surfaceContainerHigh,
    line = scheme.outlineVariant, edge = scheme.outlineVariant, teal = scheme.primary, onTeal = scheme.onPrimary, tealWash = scheme.primaryContainer,
    clay = clay, clayWash = clayWash, red = red, sun = sun, apricot = scheme.tertiaryContainer, dark = dark,
)

val LocalPalette = staticCompositionLocalOf { Light }

val colors: Palette @Composable get() = LocalPalette.current

/** Text by what it is for. */
object Type {
    private val base = TextStyle(fontSize = 16.sp, lineHeight = 1.6.em, lineBreak = LineBreak.Paragraph)

    /** Read, rather than looked at. */
    val body = base

    /** The one thing a page opens with: the day, a welcome, how much is left. */
    val hero = base.copy(fontSize = 28.sp, lineHeight = 1.3.em, fontWeight = FontWeight.SemiBold)
    val page = base.copy(fontSize = 22.sp, lineHeight = 1.35.em, fontWeight = FontWeight.SemiBold)
    val title = base.copy(fontSize = 18.sp, lineHeight = 1.42.em, fontWeight = FontWeight.SemiBold)

    /** Over a group of what goes together. */
    val section = base.copy(lineHeight = 1.5.em, fontWeight = FontWeight.SemiBold)

    /** What a row is; [small] under it says more, and [tiny] is for times and counts. */
    val item = base.copy(lineHeight = 1.5.em, fontWeight = FontWeight.Medium)
    val small = base.copy(fontSize = 14.sp, lineHeight = 1.43.em)
    val tiny = base.copy(fontSize = 12.sp, lineHeight = 1.34.em)
    val button = base.copy(fontSize = 14.sp, lineHeight = 1.43.em, fontWeight = FontWeight.SemiBold)
}

/** The grounds and inks of the marks that lead rows, so that rows are told apart at a glance. */
enum class Tone(private val light: Pair<Long, Long>, private val dark: Pair<Long, Long>) {
    TEAL(0xFFE1EFEA to 0xFF2B7A6B, 0xFF20362F to 0xFF7CC4B8),
    SUN(0xFFFDEBDD to 0xFFB4602C, 0xFF3A2A20 to 0xFFF0B48F),
    SKY(0xFFE5EDF6 to 0xFF3D6A9C, 0xFF202C39 to 0xFF9CC0E8),
    PLUM(0xFFEFE9F5 to 0xFF77609F, 0xFF2D2638 to 0xFFC5B2E4),
    ROSE(0xFFFBE7E8 to 0xFFB04A57, 0xFF3A2427 to 0xFFF0A7AF),
    // What badges are made of, in the forum's colours for them.
    GOLD(0xFFF6EBD2 to 0xFFB07A12, 0xFF3A3424 to 0xFFE9B860),
    SILVER(0xFFE7EAEE to 0xFF64707D, 0xFF2D3438 to 0xFFAAB4BF),
    BRONZE(0xFFF1E3D6 to 0xFFA35A33, 0xFF382C25 to 0xFFDD9A6E),
    ;

    val ground: Color @Composable get() = Color((if (colors.dark) dark else light).first)
    val ink: Color @Composable get() = Color((if (colors.dark) dark else light).second)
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
        outline = p.soft, outlineVariant = p.line, error = p.red, inverseSurface = p.ink, inverseOnSurface = p.paper, inversePrimary = p.apricot,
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
