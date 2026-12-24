package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.data.now
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The room on both sides of a page. */
val EDGE = 18.dp

/** Words in this app are always one of [Type], in ink unless said otherwise. */
@Composable
fun Words(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = LocalContentColor.current,
    lines: Int = Int.MAX_VALUE,
    weight: FontWeight? = null,
    align: TextAlign? = null,
) = Text(
    text, modifier, color = color, style = style, maxLines = lines, fontWeight = weight,
    overflow = TextOverflow.Ellipsis, textAlign = align,
)

@Composable
fun Mark(icon: ImageVector, size: Dp, color: Color = LocalContentColor.current, label: String? = null) =
    Icon(icon, label, Modifier.size(size), tint = color)

/** An icon that does something, with room around it for a finger. */
@Composable
fun Tap(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalContentColor.current, size: Dp = 22.dp, enabled: Boolean = true, dot: Boolean = false) {
    Box(
        modifier.size(48.dp).clickable(
            remember { MutableInteractionSource() }, ripple(bounded = false, radius = 22.dp), enabled = enabled, role = Role.Button, onClick = onClick,
        ).semantics { contentDescription = label },
        Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(size), tint = if (enabled) color else color.copy(alpha = 0.4f))
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 11.dp).size(8.dp).background(colors.sun, CircleShape))
    }
}

enum class Look { FILLED, QUIET, PICKED, CLAY }

/** A short button; [Look.PICKED] says it is already so. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.FILLED, icon: ImageVector? = null, enabled: Boolean = true, wide: Boolean = false) {
    val (back, front) = when (look) {
        Look.FILLED -> colors.teal to colors.onTeal
        Look.QUIET -> Color.Transparent to colors.ink
        Look.PICKED -> colors.tealWash to colors.teal
        Look.CLAY -> colors.clay to colors.paper
    }
    val shape = CircleShape
    // Small to look at; a finger gets 48 dp of it.
    Box(
        modifier.defaultMinSize(minHeight = 48.dp).clickable(remember { MutableInteractionSource() }, null, enabled = enabled, role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) {
        Row(
            Modifier.then(if (wide) Modifier.fillMaxWidth() else Modifier).clip(shape).background(if (enabled) back else back.copy(alpha = back.alpha * 0.45f))
                .then(if (look == Look.QUIET) Modifier.border(1.dp, colors.line, shape) else Modifier)
                .padding(horizontal = if (wide) 20.dp else 14.dp, vertical = if (wide) 12.dp else 6.dp),
            Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
        ) {
            val words = if (enabled || look != Look.QUIET) front else colors.soft
            icon?.let { Mark(it, 16.dp, words) }
            Words(text, style = if (wide) Type.button.copy(fontSize = 15.sp) else Type.button.copy(fontSize = 13.sp), color = words, lines = 1)
        }
    }
}

/** Words that do something: 展开其余 18 个. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = colors.teal) {
    Box(modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick), Alignment.CenterStart) {
        Words(text, style = Type.button, color = color)
    }
}

/** What a page is, with the way back; the page's own title scrolls under it. */
@Composable
fun TopBar(title: String = "", back: Boolean = true, titleShown: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().background(colors.paper).statusBarsPadding().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (back) Tap(Icons.Back, "返回", { navigator.back() }) else Spacer(Modifier.width(EDGE - 4.dp))
        // Shown once the page's own title has scrolled away, and not said twice before that.
        Box(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            // By its whole name, or it is taken for the row's own.
            androidx.compose.animation.AnimatedVisibility(titleShown, enter = fadeIn(), exit = fadeOut()) { Words(title, Modifier.semantics { heading() }, Type.title.copy(fontSize = 17.sp), lines = 1) }
        }
        actions()
    }
}

@Composable
fun Rule(modifier: Modifier = Modifier) = HorizontalDivider(modifier, 1.dp, colors.line)

/** What the lines under it are, quieter than they are. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 22.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Words(text, Modifier.weight(1f).semantics { heading() }, Type.section, colors.soft)
        action?.let { TextAction(it, onAction) }
    }
}

private val TINTS = listOf(
    Color(0xFFD98C5F), Color(0xFF6F8FB8), Color(0xFF8F7FB5), Color(0xFF5FA08F), Color(0xFFB8799A),
    Color(0xFF8A9A5B), Color(0xFFA3785A), Color(0xFF5F7FA0), Color(0xFFCF8A4A), Color(0xFF7B8794),
)

/** The copy of someone's QQ avatar, or a letter of their name; someone anonymous is a mouse. */
@Composable
fun Avatar(writer: Writer, size: Dp, modifier: Modifier = Modifier, seed: Int = 0) =
    Avatar(writer.display_name, writer.avatar_url, writer.id, size, modifier, anonymous = writer.anonymous, seed = writer.number + seed)

@Composable
fun Avatar(name: String, url: String?, id: Int, size: Dp, modifier: Modifier = Modifier, anonymous: Boolean = false, seed: Int = 0) {
    val tint = TINTS[(if (anonymous) seed * 7 else id).mod(TINTS.size)]
    Box(modifier.size(size).clip(CircleShape).background(tint.copy(alpha = if (url == null || anonymous) 1f else 0.25f)), Alignment.Center) {
        when {
            anonymous -> Mark(Icons.me(null), size * 0.72f, Color.White)
            url != null -> AsyncImage(siteUrl(BuildConfig.FORUM, url), null, Modifier.size(size), contentScale = ContentScale.Crop)
            else -> Words(initial(name), style = Type.small.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp), color = Color.White, weight = FontWeight.SemiBold)
        }
    }
}

/** Wider than the padding around it, by [by] on both sides. */
fun Modifier.outset(by: Dp) = layout { measurable, constraints ->
    val more = by.roundToPx() * 2
    val placed = measurable.measure(constraints.copy(minWidth = constraints.minWidth + more, maxWidth = constraints.maxWidth + more))
    layout(placed.width - more, placed.height) { placed.place(-more / 2, 0) }
}

private val REACH = Regex("""(?<mail>[\w.+-]+@[\w-]+(?:\.[\w-]+)+)|(?<![\d-])(?<phone>0\d{2,3}[-—–]?\d{7,8}|1[3-9]\d{9})(?!\d)|(?<url>https?://[^\s，。；、）)]+)""")

/** Words whose addresses, telephone numbers and links can be tapped. */
@Composable
fun Reachable(text: String, modifier: Modifier = Modifier, style: TextStyle = Type.body) {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val look = TextLinkStyles(SpanStyle(colors.teal))
    val words = remember(text, look) {
        buildAnnotatedString {
            append(text)
            for (found in REACH.findAll(text)) {
                val at = found.groups.let { it["mail"]?.let { m -> "mailto:${m.value}" } ?: it["phone"]?.let { p -> "tel:${p.value}" } ?: found.value }
                addLink(LinkAnnotation.Clickable(at, look) { navigator.openLink(context, at) }, found.range.first, found.range.last + 1)
            }
        }
    }
    Text(words, modifier, colors.ink, style = style)
}

/** Letters rather than characters, as names often start with a year: 26-南京大学-CV. */
private fun initial(name: String) = (name.firstOrNull { it.isLetter() } ?: name.firstOrNull() ?: '鼠').uppercase()

/** The sites write their own addresses without where they are. */
fun siteUrl(origin: String, path: String) = if (path.startsWith("/")) origin + path else path

@Composable
fun SchoolLogo(name: String, logo: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(if (logo == null) TINTS[name.first().code % TINTS.size] else colors.bubble), Alignment.Center) {
        // Emblems are drawn on white.
        if (logo != null) AsyncImage(siteUrl(BuildConfig.CLOCK, logo), null, Modifier.size(size).background(Color.White), contentScale = ContentScale.Fit)
        else Words(name.take(1), style = Type.small.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp), color = Color.White, weight = FontWeight.Bold)
    }
}

/** Nothing to show, and what to do about it. */
@Composable
fun Blank(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, mouse: Boolean = true) {
    Column(modifier.fillMaxWidth().padding(horizontal = 40.dp, vertical = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        if (mouse) Mouse()
        // Balanced, so no single character is left on a line.
        Words(text, style = Type.small.copy(lineBreak = LineBreak.Heading), color = colors.soft, align = TextAlign.Center)
        action?.let { Pill(it, onAction, look = Look.QUIET) }
    }
}

/** Grey shapes where the words will be, the first time a page has nothing kept. */
@Composable
fun Loading(modifier: Modifier = Modifier, rows: Int = 7) {
    Column(modifier.fillMaxWidth().semantics { contentDescription = "正在加载" }.padding(EDGE), Arrangement.spacedBy(26.dp)) {
        repeat(rows) { row ->
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.fillMaxWidth(if (row % 3 == 1) 0.7f else 0.9f).height(16.dp).background(colors.bubble, RoundedCornerShape(5.dp)))
                Box(Modifier.fillMaxWidth(if (row % 2 == 0) 0.55f else 0.65f).height(12.dp).background(colors.bubble, RoundedCornerShape(5.dp)))
            }
        }
    }
}

@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.defaultMinSize(minHeight = 40.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Checkbox, onClick = onClick),
        Alignment.Center,
    ) {
        Words(
            text,
            Modifier.clip(CircleShape).background(if (on) colors.tealWash else Color.Transparent)
                .border(1.dp, if (on) Color.Transparent else colors.line, CircleShape).padding(horizontal = 13.dp, vertical = 6.dp),
            Type.small, if (on) colors.teal else colors.ink, lines = 1, weight = if (on) FontWeight.SemiBold else null,
        )
    }
}

/** A line of a list: [content] beside what leads it and what follows. */
@Composable
fun Line(
    onClick: () -> Unit, modifier: Modifier = Modifier,
    lead: (@Composable () -> Unit)? = null, trail: (@Composable RowScope.() -> Unit)? = null,
    padding: PaddingValues = PaddingValues(horizontal = EDGE, vertical = 11.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(padding), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        lead?.invoke()
        Column(Modifier.weight(1f), content = content)
        trail?.invoke(this)
    }
}

/** Another each time the page is in front again, to ask once more for what the system's own pages may have changed. */
@Composable
fun rememberLook(): Int {
    var look by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        look++
        onPauseOrDispose { }
    }
    return look
}

/** Unix seconds, moving on by the minute while the page is looked at. */
@Composable
fun rememberNow(): Long {
    var time by remember { mutableLongStateOf(now()) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        time = now()
        val ticking = scope.launch {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000)
                time = now()
            }
        }
        onPauseOrDispose { ticking.cancel() }
    }
    return time
}

/** Lets a screen reader take these as one thing said in [words]. */
fun Modifier.said(words: String) = semantics(mergeDescendants = true) { contentDescription = words }
