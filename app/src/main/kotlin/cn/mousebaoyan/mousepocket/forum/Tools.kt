package cn.mousebaoyan.mousepocket.forum

import android.graphics.Paint
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import cn.mousebaoyan.mousepocket.core.EMOJI
import cn.mousebaoyan.mousepocket.core.Format
import cn.mousebaoyan.mousepocket.core.Written
import cn.mousebaoyan.mousepocket.pocket
import cn.mousebaoyan.mousepocket.ui.Icons
import cn.mousebaoyan.mousepocket.ui.Press
import cn.mousebaoyan.mousepocket.ui.Tap
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.clickable
import cn.mousebaoyan.mousepocket.ui.colors
import cn.mousebaoyan.mousepocket.ui.quick
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// What helps with writing, the same wherever something is written (docs/experience.md §8.1): a row over the keyboard,
// and what stands in the keyboard's place.

enum class Panel { EMOJI, FORMATS }

/** How high the keyboard was last, in pixels. */
private var keys by mutableIntStateOf(0)

/**
 * What is under what is being written: the phone's keyboard, or a [panel] in its place. [onText] is told before anything goes into the
 * text itself, for where something else may be written on: only emoji go wherever the cursor is.
 */
@Stable
class KeyboardPlace(private val scope: CoroutineScope, private val keyboard: SoftwareKeyboardController?, private val focus: () -> Unit, val onText: () -> Unit) {
    var panel by mutableStateOf<Panel?>(null)
        private set
    /** The keyboard stood there as the panel came. */
    var instead by mutableStateOf(false)
        private set
    internal var standing by mutableStateOf(false)
    private var turning: Job? = null

    fun open(new: Panel) {
        turning?.cancel()
        instead = standing || panel != null
        panel = new
        keyboard?.hide()
    }

    /** Back to the keyboard. The panel stays until that is in its place, for nothing above them to move. */
    fun type() {
        focus()
        keyboard?.show()
        turning?.cancel()
        if (panel != null) turning = scope.launch {
            // One that floats never is.
            withTimeoutOrNull(700) { snapshotFlow { standing }.first { it } }
            close()
        }
    }

    fun close() {
        turning?.cancel()
        instead = false
        panel = null
    }
}

/** [focus] has the cursor where typing goes on. */
@Composable
fun rememberKeyboardPlace(onText: () -> Unit = {}, focus: () -> Unit): KeyboardPlace {
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current
    val latest by rememberUpdatedState(focus)
    val told by rememberUpdatedState(onText)
    return remember(keyboard) { KeyboardPlace(scope, keyboard, { latest() }) { told() } }
}

/** The keyboard leaves hardly a line to see, as on a phone on its side, and what is being written needs that. */
@Composable
fun isCramped(): Boolean {
    val density = LocalDensity.current
    return with(density) { (LocalWindowInfo.current.containerSize.height - WindowInsets.imeAnimationTarget.getBottom(density)).toDp() } < 200.dp
}

/** The room under a page one writes on: as high as the keyboard, or the panel in its place. [leaves]: with the keyboard put away, writing is over. */
@Composable
fun KeyboardRoom(place: KeyboardPlace, composer: Composer, into: TextFieldState = composer.text, leaves: Boolean = false) {
    val density = LocalDensity.current
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    val window = LocalWindowInfo.current
    val focused = LocalFocusManager.current
    val ends by rememberUpdatedState(leaves)
    LaunchedEffect(place) {
        snapshotFlow { target.getBottom(density) }.collect { if (it > 0) keys = it }
    }
    LaunchedEffect(place) {
        snapshotFlow { target.getBottom(density).let { it > 0 && ime.getBottom(density) >= it } }.collect { place.standing = it }
    }
    LaunchedEffect(place) {
        // It comes for a tap on what is written, too, and then goes only by the phone's own way of putting it away.
        snapshotFlow { place.standing }.drop(1).collect { if (it) place.close() else if (ends && place.panel == null && window.isWindowFocused) focused.clearFocus() }
    }
    BackHandler(place.panel != null) {
        place.close()
        if (leaves) focused.clearFocus()
    }
    val room = with(density) { min(if (keys > 0) keys.toDp() else 290.dp, (window.containerSize.height / 2).toDp()) }
    val up by animateDpAsState(if (place.panel != null) room else 0.dp, if (place.instead || place.standing) snap() else quick(), label = "panel")
    var last by remember { mutableStateOf(Panel.EMOJI) }
    place.panel?.let { last = it }
    Box(Modifier.fillMaxWidth().clipToBounds().windowInsetsBottomHeight(ime.union(WindowInsets.navigationBars).union(WindowInsets(bottom = up))), Alignment.TopCenter) {
        if (up > 0.dp) Box(Modifier.fillMaxWidth().wrapContentHeight(Alignment.Top, unbounded = true).height(room)) {
            when (last) {
                Panel.EMOJI -> Faces(into)
                Panel.FORMATS -> Formats { place.onText(); composer.format(it); place.type() }
            }
        }
    }
}

/** For most of what anyone writes. */
private val COMMON = Format.entries.take(5)

/** What can be put into what is being written, in a row; [roomy] where that is all the page is for. */
@Composable
fun Tools(composer: Composer, place: KeyboardPlace, roomy: Boolean, modifier: Modifier = Modifier, trail: @Composable RowScope.() -> Unit = {}) {
    val pick = rememberPicturePicker(composer)
    val shoot = rememberCamera(composer)
    @Composable
    fun Turn(panel: Panel, icon: ImageVector, label: String) {
        val open = place.panel == panel
        Tap(if (open) Icons.Keyboard else icon, if (open) "键盘" else label, { if (open) place.type() else place.open(panel) }, color = colors.soft)
    }
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
            Tap(Icons.Image, "添加图片", pick, color = colors.soft)
            if (roomy) Tap(Icons.Camera, "拍照", shoot, color = colors.soft)
            Turn(Panel.EMOJI, Icons.Smile, "表情")
            Tap(Icons.At, "提及他人", { place.onText(); composer.callOut(); place.type() }, color = colors.soft)
            Turn(Panel.FORMATS, Icons.Letters, "格式")
            if (roomy) for (format in COMMON) Press({ place.onText(); composer.format(format) }, RoundedCornerShape(10.dp), inside = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)) { Words(format.label, style = Type.small, color = colors.soft) }
        }
        trail()
    }
}

/** One stands in a place of its own, and doesn't grow out of it with the letters. */
@Composable
fun Emoji(face: String, size: Dp) = Words(face, style = Type.title.copy(fontSize = with(LocalDensity.current) { size.toSp() }))

/** Two rows of them. */
private const val RECENT = 16

/** Those used lately, then all of them by kind. */
@Composable
private fun Faces(into: TextFieldState) {
    val pocket = LocalContext.current.pocket
    val all = remember {
        val paint = Paint()
        // As they were when this opened, or they would move under the finger.
        (mapOf("最近使用" to pocket.choices.now.emoji) + EMOJI).mapValues { (_, some) -> some.filter(paint::hasGlyph) }.filterValues { it.isNotEmpty() }
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(44.dp), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 84.dp)) {
            for ((kind, some) in all) {
                item(kind, { GridItemSpan(maxLineSpan) }) { Words(kind, Modifier.padding(start = 4.dp, top = 10.dp, bottom = 2.dp).semantics { heading() }, Type.tiny, colors.soft) }
                items(some, { "$kind $it" }) { face ->
                    Box(Modifier.height(44.dp).clip(CircleShape).clickable(role = Role.Button) {
                        into.change { put(face) }
                        pocket.choices.change { copy(emoji = (listOf(face) + (emoji - face)).take(RECENT)) }
                        pocket.usage.count("use.emoji")
                    }, Alignment.Center) { Emoji(face, 24.dp) }
                }
            }
        }
        // The keyboard's own key for that is away.
        Tap(
            Icons.Erase, "删除", { into.change(Written::erased) },
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(12.dp).shadow(3.dp, CircleShape).background(colors.card, CircleShape),
        )
    }
}

/** A line of them, for a field with only a few words in a box of its own. */
@Composable
fun SomeFaces(into: TextFieldState) {
    val pocket = LocalContext.current.pocket
    val some = remember { (pocket.choices.now.emoji + EMOJI.values.take(2).flatMap { it.take(24) }).distinct().filter(Paint()::hasGlyph) }
    LazyRow(Modifier.padding(top = 6.dp)) {
        items(some) { face -> Box(Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button) { into.change { put(face) } }, Alignment.Center) { Emoji(face, 22.dp) } }
    }
}

private fun sample(format: Format): TextStyle = when (format) {
    Format.BOLD -> TextStyle(fontWeight = FontWeight.Bold)
    Format.HEADING -> TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
    Format.ITALIC -> TextStyle(fontStyle = FontStyle.Italic)
    Format.STRIKE -> TextStyle(textDecoration = TextDecoration.LineThrough)
    Format.CODE -> TextStyle(fontFamily = FontFamily.Monospace)
    else -> TextStyle()
}

/** Each is written as it makes what it is used on. */
@Composable
private fun Formats(onPick: (Format) -> Unit) {
    // Four names have room side by side, and fewer as they grow.
    val across = (4.6f / LocalDensity.current.fontScale).toInt().coerceIn(2, 4)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp).navigationBarsPadding(), Arrangement.spacedBy(8.dp)) {
        for (row in Format.entries.chunked(across)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            for (format in row) Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(colors.bubble).clickable(role = Role.Button) { onPick(format) }, Alignment.Center) {
                val ground = when (format) {
                    Format.MARK -> colors.apricot.copy(alpha = 0.55f)
                    Format.SPOILER -> colors.ink.copy(alpha = 0.85f)
                    else -> colors.bubble
                }
                Words(format.label, Modifier.background(ground, RoundedCornerShape(3.dp)).padding(horizontal = 3.dp), Type.small.merge(sample(format)), if (format == Format.SPOILER) colors.paper else colors.ink, lines = 1)
            }
            repeat(across - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}
