package cn.mousebaoyan.mousepocket.ui

import android.os.SystemClock
import androidx.compose.animation.Animatable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.mousebaoyan.mousepocket.BuildConfig
import cn.mousebaoyan.mousepocket.Pocket
import cn.mousebaoyan.mousepocket.core.Writer
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.data.now
import cn.mousebaoyan.mousepocket.pocket
import coil3.compose.AsyncImage
import java.time.LocalDate
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The room on both sides of a page. */
val EDGE = 16.dp
/** Between the page's edge and what lies on its ground. */
val SIDE = 12.dp

/** The corners of what has a ground of its own. */
val CARD = RoundedCornerShape(20.dp)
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
    text, modifier.middle(style.fontSize), color = color, style = style, maxLines = lines, fontWeight = weight,
    overflow = TextOverflow.Ellipsis, textAlign = align,
)

/**
 * Puts words in the middle of their own height by what is seen of them, beside icons and in buttons. Each phone's font leaves other room over and
 * under them, Android's own so much over Chinese that it all stood a dp too low.
 */
fun Modifier.middle(size: TextUnit): Modifier = this then Middle(size)

private data class Middle(val size: TextUnit) : ModifierNodeElement<MiddleNode>() {
    override fun create() = MiddleNode(size)

    override fun update(node: MiddleNode) {
        node.size = size
    }
}

/** The middle of a character, and of a figure, is so much of their size over the line they stand on. */
private const val MIDDLE = 0.37f

private class MiddleNode(var size: TextUnit) : Modifier.Node(), LayoutModifierNode {
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val words = measurable.measure(constraints)
        val down = toMiddle(words.height, words[FirstBaseline].toFloat(), words[LastBaseline].toFloat(), size)
        return layout(words.width, words.height) { words.place(0, down) }
    }
}

/** How far down words go for what is seen of them to be in the middle of [height], with their lines standing on [first] to [last]. */
fun Density.toMiddle(height: Int, first: Float, last: Float, size: TextUnit) = (height / 2f - (first + last) / 2f + size.toPx() * MIDDLE).roundToInt()

@Composable
fun Mark(icon: ImageVector, size: Dp, color: Color = LocalContentColor.current, label: String? = null) =
    Icon(icon, label, Modifier.size(size), tint = color)

/** [FILLED] is the one thing a page is for, [TONAL] what a row offers, [QUIET] the other choice, and [DONE] says that it is already so, in a card. */
enum class Look { FILLED, TONAL, QUIET, DONE, CLAY }

/** How what someone taps goes over to what it is then: seen to move, and over before the next tap. */
fun <T> quick() = spring<T>(stiffness = 1600f)

/** [to], by way of what it was before. Nothing is kept going for the many that never change. */
@Composable
private fun turned(to: Color): Color {
    val now = remember { Animatable(to) }
    if (now.targetValue != to) LaunchedEffect(to) { now.animateTo(to, quick()) }
    return now.value
}

/** A button. [wide] ones stand by themselves, the others in a line of something. */
@Composable
fun Pill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, look: Look = Look.FILLED, icon: ImageVector? = null, enabled: Boolean = true, wide: Boolean = false) {
    val back = turned(when (look) { Look.FILLED -> colors.teal; Look.TONAL -> colors.tealWash; Look.QUIET -> colors.teal.copy(alpha = 0f); Look.DONE -> colors.bubble; Look.CLAY -> colors.clay })
    val front = turned(when (look) { Look.FILLED -> colors.onTeal; Look.TONAL -> colors.teal; Look.QUIET -> if (enabled) colors.ink else colors.soft; Look.DONE -> colors.soft; Look.CLAY -> colors.paper })
    val line = turned(if (look == Look.QUIET) colors.edge else colors.edge.copy(alpha = 0f))
    Press(
        onClick, CircleShape, modifier, enabled,
        // On a strong colour as much ink is hardly seen.
        depth = if (look == Look.FILLED || look == Look.CLAY) 0.2f else 0.09f,
        inside = (if (wide) Modifier.fillMaxWidth().heightIn(min = 50.dp) else Modifier.heightIn(min = 34.dp)).background(if (enabled) back else back.copy(alpha = back.alpha * 0.45f)).border(1.dp, line, CircleShape)
            .padding(horizontal = if (wide) 12.dp else 15.dp, vertical = 5.dp),
    ) {
        (icon ?: Icons.Check.takeIf { look == Look.DONE })?.let { Mark(it, if (wide) 20.dp else 16.dp, front) }
        // With large letters one of two side by side takes two lines.
        Words(text, style = Type.button.copy(fontSize = if (wide) 16.sp else 14.sp, lineBreak = LineBreak.Heading), color = front, lines = if (wide) 2 else 1, align = TextAlign.Center)
    }
}

/** Where words that can be pressed lead: on in the app, or [OUT] of it, which an arrow beside them says. */
enum class To { ON, OUT }

/** Words that do something, or with [to] lead somewhere. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = colors.teal, to: To? = null) {
    // The press reaches a little beyond the words, which stay in line with what is above them.
    Press(onClick, RoundedCornerShape(9.dp), modifier, height = 40.dp, inside = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), bleed = 8.dp) {
        Words(text, style = Type.button, color = color)
        when (to) {
            To.ON -> Mark(Icons.Next, 15.dp, color)
            To.OUT -> Mark(Icons.Out, 15.dp, color)
            null -> Unit
        }
    }
}

/** The first [few] of them, or all where only one would be left to ask for. */
fun <T> List<T>.upTo(few: Int): List<T> = if (size <= few + 1) this else take(few)

/** At the foot of what goes on further: 展开其余 18 个. */
@Composable
fun Unfold(text: String, open: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = colors.teal) {
    Row(modifier.fillMaxWidth().cell().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp), Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Words(text, style = Type.button, color = color)
        Turning(open, color)
    }
}

/** Points down where something opens under it, and up once it is open. */
@Composable
fun Turning(open: Boolean, color: Color = colors.soft) {
    val turn by animateFloatAsState(if (open) 180f else 0f, quick(), label = "turn")
    Icon(Icons.Down, null, Modifier.size(17.dp).rotate(turn), tint = color)
}

/** What opens under something and closes again, pushing what follows. */
@Composable
fun Folds(open: Boolean, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = AnimatedVisibility(
    open, modifier, enter = expandVertically(quick(), Alignment.Top) + fadeIn(quick()), exit = shrinkVertically(quick(), Alignment.Top) + fadeOut(quick()),
) { Column(content = content) }

/** Whether rows are the cells of a card, or lie straight on the page. */
private val LocalCells = staticCompositionLocalOf { false }

private val CELL = RoundedCornerShape(5.dp)

/** One of a card's cells, where it is in one. */
@Composable
fun Modifier.cell() = if (LocalCells.current) clip(CELL).background(colors.card) else this

/**
 * What belongs together: cells one under another with a hair between them, round only where the card ends.
 * What it is stands over it, on the page's own ground (docs/experience.md §14).
 */
@Composable
fun Card(modifier: Modifier = Modifier, title: String? = null, note: String? = null, action: String? = null, onAction: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = SIDE).padding(top = if (title == null) 6.dp else 0.dp, bottom = 6.dp)) {
        title?.let { Heading(it, Modifier.padding(start = 12.dp, end = 4.dp), action, onAction, note = note) }
        CompositionLocalProvider(LocalCells provides true) { Column(Modifier.fillMaxWidth().clip(CARD), Arrangement.spacedBy(2.dp), content = content) }
    }
}

/** A cell with something of its own in it, rather than one of the rows below. */
@Composable
fun Cell(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, label: String? = null, color: Color = colors.card, space: Dp = 6.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(CELL).background(color).then(if (onClick != null) Modifier.clickable(onClickLabel = label, onClick = onClick) else Modifier).padding(horizontal = EDGE, vertical = 14.dp),
        Arrangement.spacedBy(space), content = content,
    )
}

/** What leads a row that has no face or emblem of its own. */
@Composable
fun Lead(icon: ImageVector, tone: Tone = Tone.TEAL, size: Dp = 40.dp, ground: Color = tone.ground) =
    Box(Modifier.size(size).background(ground, RoundedCornerShape(size * 0.32f)), Alignment.Center) { Mark(icon, size * 0.54f, tone.ink) }

/**
 * A row: what leads it, what it is, more about it, and what is at its end. 40 dp lead it and 16 are between,
 * as in Material's lists, so that rows of every kind line up.
 */
@Composable
fun Item(
    title: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, about: String? = null, lead: (@Composable () -> Unit)? = null,
    lines: Int = 2, aboutLines: Int = 2, color: Color = colors.ink, aboutColor: Color = colors.soft, label: String? = null, trail: (@Composable RowScope.() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().cell().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick) else Modifier).heightIn(min = if (about == null) 56.dp else 68.dp).padding(horizontal = EDGE, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Words(title, style = Type.item, color = color, lines = lines)
            about?.let { Words(it, style = Type.small, color = aboutColor, lines = aboutLines) }
        }
        trail?.invoke(this)
    }
}

/** A row that leads somewhere, and how things stand there. */
@Composable
fun Go(title: String, onClick: () -> Unit, icon: ImageVector? = null, tone: Tone = Tone.TEAL, note: String? = null, noteColor: Color = colors.soft, about: String? = null, to: To = To.ON) =
    Item(title, onClick = onClick, about = about, lead = icon?.let { { Lead(it, tone) } }) {
        note?.let { Words(it, Modifier.widthIn(max = 160.dp), Type.small, noteColor, lines = 1) }
        Mark(if (to == To.OUT) Icons.Out else Icons.Next, 17.dp, colors.soft.copy(alpha = 0.65f))
    }

/** Around what a list has, so that its end isn't under the phone's own bar. */
@Composable
fun listPadding(sides: Dp = 0.dp, top: Dp = 0.dp, bottom: Dp = 20.dp) =
    // Some phones on Android 11 say less than nothing while they turn.
    PaddingValues(sides, top, sides, (bottom + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()).coerceAtLeast(0.dp))

/** A cell of a card that goes on for too long to be one item of a list; not [whole] where the next is part of it. */
@Composable
fun Modifier.slice(first: Boolean = false, last: Boolean = false, whole: Boolean = true): Modifier {
    val shape = RoundedCornerShape(if (first) 20.dp else 5.dp, if (first) 20.dp else 5.dp, if (last) 20.dp else 5.dp, if (last) 20.dp else 5.dp)
    // Between the ends the corners are too small for a press to be seen past them, and not cutting it off is cheaper.
    return fillMaxWidth().padding(start = SIDE, end = SIDE, bottom = if (last) 6.dp else if (whole) 2.dp else 0.dp).then(if (first || last) Modifier.clip(shape) else Modifier).background(colors.card, shape)
}

/** [all] as the cells of one card in a list. */
fun <T> LazyListScope.sliced(all: List<T>, key: (T) -> Any, row: @Composable (T) -> Unit) =
    itemsIndexed(all, { _, it -> key(it) }) { i, it -> Box(Modifier.animateItem().slice(i == 0, i == all.lastIndex)) { row(it) } }

/** A ring that fills as it is ticked. What it stands in says what for, and takes the press. */
@Composable
fun Tick(on: Boolean, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    val full by animateFloatAsState(if (on) 1f else 0f, spring(0.62f, 900f), label = "tick")
    Box(modifier.size(size), Alignment.Center) {
        Box(Modifier.fillMaxSize().border(1.6.dp, colors.soft.copy(alpha = 0.5f), CircleShape))
        Box(Modifier.fillMaxSize().graphicsLayer { scaleX = full; scaleY = full; alpha = full.coerceIn(0f, 1f) }.background(colors.teal, CircleShape), Alignment.Center) {
            Mark(Icons.Check, size * 0.66f, colors.onTeal, if (on) "已选" else null)
        }
    }
}

/** One of several that can all be picked, or a thing to have done. */
@Composable
fun TickRow(title: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, note: String? = null, about: String? = null, padding: Dp = 22.dp) {
    Row(
        modifier.fillMaxWidth().cell().toggleable(on, role = Role.Checkbox) { onClick() }.heightIn(min = 56.dp).padding(horizontal = padding, vertical = 9.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Tick(on)
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Words(title, style = Type.item)
            note?.let { Words(it, style = Type.small, color = colors.soft) }
        }
        about?.let { Words(it, style = Type.small, color = colors.soft) }
    }
}

/** One of several of which only one can be picked. */
@Composable
fun PickRow(title: String, on: Boolean, onClick: () -> Unit, note: String? = null, icon: ImageVector? = null, tone: Tone = Tone.TEAL) {
    val back by animateColorAsState(if (on) colors.tealWash else colors.card, quick(), label = "picked")
    Row(
        Modifier.fillMaxWidth().clip(CELL).background(back).selectable(on, role = Role.RadioButton, onClick = onClick).heightIn(min = if (note == null) 56.dp else 68.dp).padding(horizontal = EDGE, vertical = 10.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        icon?.let { Lead(it, tone, ground = if (on) colors.card else tone.ground) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
            Words(title, style = Type.item)
            note?.let { Words(it, style = Type.small, color = colors.soft) }
        }
        Tick(on)
    }
}
/** What a page is for, always at hand under it. */
@Composable
fun Foot(content: @Composable RowScope.() -> Unit) {
    Rule()
    Row(Modifier.fillMaxWidth().background(colors.paper).navigationBarsPadding().padding(horizontal = EDGE, vertical = 6.dp), Arrangement.spacedBy(10.dp), content = content)
}

/** What one of the four at the bottom is, and what can be done there. */
@Composable
fun RootBar(title: String, modifier: Modifier = Modifier, about: String? = null, actions: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 68.dp).padding(start = 24.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(9.dp)) {
            Words(title, Modifier.alignByBaseline(), Type.hero.copy(fontSize = 26.sp), lines = 1)
            about?.let { Words(it, Modifier.alignByBaseline(), Type.small, colors.soft, lines = 1) }
        }
        actions()
    }
}

/** At the top of a page people come to for finding something: it looks like where to type, and opens that. */
@Composable
fun SearchBar(hint: String, onClick: () -> Unit, modifier: Modifier = Modifier, trail: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().statusBarsPadding().padding(start = SIDE, end = SIDE, top = 10.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(50.dp).clip(CircleShape).background(colors.card).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Mark(Icons.Search, 21.dp, colors.teal)
            Words(hint, style = Type.small.copy(fontSize = 15.sp), color = colors.soft, lines = 1)
        }
        trail()
    }
}

/** An icon on a ground of its own, beside a bar to search; [on] says that it changes what is shown. */
@Composable
fun Round(icon: ImageVector, label: String, onClick: () -> Unit, on: Boolean = false) {
    Box(
        Modifier.size(50.dp).clip(CircleShape).background(if (on) colors.tealWash else colors.card).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center,
    ) { Mark(icon, 21.dp, if (on) colors.teal else colors.ink) }
}

/** What a page is there to do, over its corner where a thumb is; its word goes once it was read. */
@Composable
fun Fab(text: String, icon: ImageVector, onClick: () -> Unit, wordy: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.shadow(5.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)).background(colors.teal).clickable(role = Role.Button, onClickLabel = text, onClick = onClick).height(56.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(icon, 24.dp, colors.onTeal, text)
        AnimatedVisibility(wordy, enter = expandHorizontally() + fadeIn(), exit = shrinkHorizontally() + fadeOut()) { Words(text, Modifier.padding(start = 9.dp, end = 3.dp), Type.button.copy(fontSize = 16.sp), colors.onTeal, lines = 1) }
    }
}

/** What a page is, with the way back; the page's own title scrolls under it. */
@Composable
fun TopBar(title: String = "", back: Boolean = true, titleShown: Boolean = true, actions: @Composable RowScope.() -> Unit = {}) {
    val navigator = LocalNavigator.current
    Row(Modifier.fillMaxWidth().statusBarsPadding().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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

/** Over what belongs together; the room above it tells one group from the next. */
@Composable
fun Heading(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, top: Dp = 18.dp, note: String? = null) {
    Row(modifier.fillMaxWidth().padding(top = top, bottom = 2.dp).heightIn(min = 38.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Words(text, Modifier.weight(1f).semantics { heading() }, Type.section)
        note?.let { Words(it, Modifier.padding(end = 8.dp), Type.small, colors.soft, lines = 1) }
        action?.let { TextAction(it, onAction, Modifier.padding(end = 6.dp), to = To.ON, color = colors.soft) }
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
    Text(words, modifier.middle(style.fontSize), colors.ink, style = style)
}

/** Letters rather than characters, as names often start with a year: 26-南京大学-CV. */
private fun initial(name: String) = (name.firstOrNull { it.isLetter() } ?: name.firstOrNull() ?: '鼠').uppercase()

/** The sites write their own addresses without where they are. */
fun siteUrl(origin: String, path: String) = if (path.startsWith("/")) origin + path else path

private val EMBLEM = Regex("""/api/v1/schools/(\d+)/logo\?v=(\d+)""")

/** The emblems 鼠钟 had as the app was built come with it, by the school's ID and their version (scripts/bundle.sh). */
private fun Pocket.emblem(logo: String): String {
    val name = EMBLEM.matchEntire(logo)?.destructured?.let { (id, version) -> "$id-$version.webp" }
    return if (name in emblems) "file:///android_asset/logos/$name" else siteUrl(BuildConfig.CLOCK, logo)
}

@Composable
fun SchoolLogo(name: String, logo: String?, size: Dp, modifier: Modifier = Modifier) {
    val pocket = LocalContext.current.pocket
    Box(modifier.size(size).clip(CircleShape).background(if (logo == null) TINTS[name.first().code % TINTS.size] else colors.bubble), Alignment.Center) {
        // Emblems are drawn on white.
        if (logo != null) AsyncImage(remember(logo) { pocket.emblem(logo) }, null, Modifier.size(size).background(Color.White), contentScale = ContentScale.Fit)
        else Words(name.take(1), style = Type.small.copy(fontSize = (size.value * 0.42f).sp, lineHeight = (size.value * 0.5f).sp), color = Color.White, weight = FontWeight.Bold)
    }
}

/** Words at the two ends of a line, or one under the other where they don't fit. */
@Composable
fun Ends(modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    FlowRow(modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) { content() }

/** Nothing to show, and what to do about it. Alone on a page it scrolls, so that all of it can be reached and the page pulled at; in a list that is the list's. */
@Composable
fun Blank(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}, mouse: Boolean = true) = BoxWithConstraints(modifier) {
    val alone = if (constraints.hasBoundedHeight) Modifier.fillMaxSize().verticalScroll(rememberScrollState()) else Modifier
    Column(alone.fillMaxWidth().padding(horizontal = 40.dp, vertical = 44.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        if (mouse) Mouse()
        // Balanced, so no single character is left on a line.
        Words(text, style = Type.small.copy(lineBreak = LineBreak.Heading), color = colors.soft, align = TextAlign.Center)
        action?.let { Pill(it, onAction, look = Look.QUIET) }
    }
}

/**
 * Grey shapes where the words will be, the first time a page has nothing kept. How long someone looks at them until
 * the words come is how long that page kept them waiting; [failed] says that something else came.
 */
@Composable
fun Loading(modifier: Modifier = Modifier, rows: Int = 7, failed: () -> Boolean = { false }) {
    val usage = LocalContext.current.pocket.usage
    val navigator = LocalNavigator.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LifecycleResumeEffect(Unit) {
        val page = navigator.here.page
        val since = SystemClock.elapsedRealtime()
        // Not of someone who went elsewhere meanwhile.
        onPauseOrDispose { if (lifecycle.currentState == Lifecycle.State.RESUMED && navigator.here.page == page && !failed()) usage.took("wait.${navigator.here.kind}", SystemClock.elapsedRealtime() - since) }
    }
    Column(modifier.fillMaxWidth().semantics { contentDescription = "正在加载" }.padding(EDGE), Arrangement.spacedBy(26.dp)) {
        repeat(rows) { row ->
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(Modifier.fillMaxWidth(if (row % 3 == 1) 0.7f else 0.9f).height(16.dp).background(colors.bubble, RoundedCornerShape(5.dp)))
                Box(Modifier.fillMaxWidth(if (row % 2 == 0) 0.55f else 0.65f).height(12.dp).background(colors.bubble, RoundedCornerShape(5.dp)))
            }
        }
    }
}

/** One of several to pick from; less round than a button, and with a tick once picked, as it does nothing by itself. */
@Composable
fun Chip(text: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val back by animateColorAsState(if (on) colors.tealWash else colors.tealWash.copy(alpha = 0f), quick(), label = "back")
    val line by animateColorAsState(if (on) colors.edge.copy(alpha = 0f) else colors.edge, quick(), label = "line")
    val shape = RoundedCornerShape(11.dp)
    Press(onClick, shape, modifier.semantics { toggleableState = ToggleableState(on) }, role = Role.Checkbox, height = 44.dp, inside = Modifier.background(back).border(1.dp, line, shape).heightIn(min = 34.dp).padding(horizontal = 13.dp, vertical = 5.dp)) {
        // One of its own says what it does, in place of the tick.
        if (icon != null) Mark(icon, 16.dp, if (on) colors.teal else colors.soft)
        else AnimatedVisibility(on, enter = expandHorizontally(quick()) + fadeIn(quick()), exit = shrinkHorizontally(quick()) + fadeOut(quick())) { Mark(Icons.Check, 16.dp, colors.teal) }
        Words(text, style = Type.small, color = if (on) colors.teal else colors.ink, lines = 1, weight = FontWeight.Medium)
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
fun rememberNow(): Long = rememberOf { it }

/** The day it is, for what stays as it is until the next. */
@Composable
fun rememberToday(): LocalDate = rememberOf { it.beijingDay() }

@Composable
private fun <T> rememberOf(what: (now: Long) -> T): T {
    var told by remember { mutableStateOf(what(now())) }
    val scope = rememberCoroutineScope()
    LifecycleResumeEffect(Unit) {
        told = what(now())
        val ticking = scope.launch {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000)
                told = what(now())
            }
        }
        onPauseOrDispose { ticking.cancel() }
    }
    return told
}

/** Lets a screen reader take these as one thing said in [words]. */
fun Modifier.said(words: String) = semantics(mergeDescendants = true) { contentDescription = words }
