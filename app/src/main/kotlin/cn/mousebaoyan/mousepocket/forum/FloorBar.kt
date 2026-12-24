package cn.mousebaoyan.mousepocket.forum

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import cn.mousebaoyan.mousepocket.core.Block
import cn.mousebaoyan.mousepocket.core.Rich
import cn.mousebaoyan.mousepocket.core.beijingDay
import cn.mousebaoyan.mousepocket.core.moment
import cn.mousebaoyan.mousepocket.core.text
import cn.mousebaoyan.mousepocket.ui.EDGE
import cn.mousebaoyan.mousepocket.ui.Type
import cn.mousebaoyan.mousepocket.ui.Words
import cn.mousebaoyan.mousepocket.ui.colors
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private val THUMB = 46.dp

/**
 * How high each row is, for where the bar beside them goes: as it was when last in sight, or as high as
 * what it has to say would be. Only what is on the screen is ever laid out.
 */
private class Heights(private val rows: List<Piece>, private val seen: HashMap<Any, Int>, guess: (Piece) -> Int) {
    private val high = IntArray(rows.size) { seen[rows[it].key] ?: guess(rows[it]) }

    /** Takes in what is in sight, and gives how far down it is: 0 with nothing above, 1 with nothing below. */
    fun passed(info: LazyListLayoutInfo): Float {
        val shown = info.visibleItemsInfo
        if (shown.isEmpty() || shown.last().index >= high.size) return 0f
        for (item in shown) if (high[item.index] != item.size) {
            high[item.index] = item.size
            seen[rows[item.index].key] = item.size
        }
        var above = (info.viewportStartOffset - shown.first().offset).coerceAtLeast(0).toFloat()
        for (i in 0 until shown.first().index) above += high[i]
        var below = (shown.last().let { it.offset + it.size } - (info.viewportEndOffset - info.afterContentPadding)).coerceAtLeast(0).toFloat()
        for (i in shown.last().index + 1 until high.size) below += high[i]
        return if (above + below == 0f) 0f else above / (above + below)
    }

    /** The row to have at the top, and how far it goes above that, for so much of the way down. */
    fun at(share: Float, view: Int): Pair<Int, Int> {
        var left = share * (high.sumOf { it.toLong() } - view).coerceAtLeast(0)
        for (i in high.indices) {
            if (left < high[i]) return i to left.toInt()
            left -= high[i]
        }
        return high.lastIndex to 0
    }
}

/** What a text takes up in lines of [letters], by the kinds of what is in it. */
private fun List<Block>.lines(letters: Float): Float = sumOf { block ->
    when (block) {
        is Block.Paragraph -> block.text.lines(letters)
        is Block.Heading -> block.text.lines(letters) * 1.2f
        is Block.Items -> block.items.sumOf { it.blocks.lines(letters - 2).toDouble() }.toFloat()
        is Block.Quote -> block.blocks.lines(letters - 1)
        is Block.Callout -> 2f + if (block.folds && !block.open) 0f else block.blocks.lines(letters - 2)
        is Block.Code -> 3f + block.text.text.count { it == '\n' }.coerceAtMost(24)
        is Block.Table -> block.rows.size * 1.6f
        is Block.Image -> if (block.width > 0 && block.height > 0) (letters * 0.66f * block.height / block.width).coerceAtMost(19f) else 10f
        is Block.Rule -> 0.5f
        is Block.Formula -> 2f
    }.toDouble() + 0.35
}.toFloat()

private fun Rich.lines(letters: Float) = text.split('\n').sumOf { ceil(it.length / letters.coerceAtLeast(1f)).toDouble().coerceAtLeast(1.0) }.toFloat()

/** Where one is in a thread, and a way to anywhere else in it: beside the list while it moves, to be dragged, saying which floor is passing. */
@Composable
fun FloorBar(list: LazyListState, rows: List<Piece>, count: Int, now: Long, onHold: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val scale = LocalTextScale.current
    val view = LocalWindowInfo.current.containerSize.width
    val seen = remember(view, scale) { HashMap<Any, Int>() }
    val heights = remember(rows, seen) {
        with(density) {
            val letter = Type.body.fontSize.toPx() * scale
            // The column a thread is in may be only part of a wide screen.
            val wide = minOf(view.toFloat(), 620.dp.toPx())
            Heights(rows, seen) { row ->
                when (row) {
                    is Piece.Said -> {
                        val article = row.floor.post.floor == 1
                        val letters = (wide - (if (article) 32 else 108).dp.toPx()) / letter
                        (row.floor.blocks.lines(letters) * letter * 1.5f + (if (article) 118 else if (row.floor.follows) 20 else 49).dp.toPx()).toInt()
                    }
                    is Piece.Missing -> MISSING.roundToPx()
                    Piece.Head -> 92.dp.roundToPx()
                    Piece.Card -> 260.dp.roundToPx()
                    Piece.Top -> 84.dp.roundToPx()
                    Piece.Strip, is Piece.Unsent -> 60.dp.roundToPx()
                    is Piece.Replies, Piece.New, is Piece.Time -> 42.dp.roundToPx()
                }
            }
        }
    }
    var held by remember { mutableStateOf(false) }
    var dragged by remember { mutableFloatStateOf(0f) }
    val scrolls by remember { derivedStateOf { list.canScrollForward || list.canScrollBackward } }
    val moving by remember { derivedStateOf { list.isScrollInProgress } }
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(moving, held) {
        if (moving || held) shown = true else {
            delay(1600)
            shown = false
        }
    }
    val seenBy by animateFloatAsState(if (shown && scrolls) 1f else 0f, tween(if (shown) 90 else 320), label = "bar")
    val width by animateDpAsState(if (held) 7.dp else 4.dp, label = "width")
    // The floor as far down the screen as the bar is down its way: the first at the top, and the last at the end.
    val passing by remember(rows, heights) {
        derivedStateOf {
            val info = list.layoutInfo
            val at = info.viewportStartOffset + heights.passed(info) * (info.viewportEndOffset - info.afterContentPadding - info.viewportStartOffset)
            (info.visibleItemsInfo.filter { it.key is Int }.let { all -> all.firstOrNull { it.offset + it.size >= at } ?: all.lastOrNull() })?.index?.let(rows::getOrNull)
        }
    }
    BoxWithConstraints(modifier.fillMaxHeight()) {
        val way = with(density) { (maxHeight - THUMB - 12.dp).toPx() }
        Row(
            Modifier.align(Alignment.TopEnd).offset { IntOffset(0, (6.dp.toPx() + (if (held) dragged else heights.passed(list.layoutInfo)) * way).roundToInt()) }.graphicsLayer { alpha = seenBy },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            passing?.let { row -> Passing(row, count, now, held) }
            Box(
                Modifier.then(if (shown) Modifier.systemGestureExclusion() else Modifier).size(30.dp, THUMB).draggable(
                    rememberDraggableState { by ->
                        dragged = (dragged + by / way).coerceIn(0f, 1f)
                        val (row, over) = heights.at(dragged, list.layoutInfo.viewportSize.height - list.layoutInfo.afterContentPadding)
                        list.requestScrollToItem(row, over)
                    },
                    Orientation.Vertical, enabled = shown,
                    onDragStarted = { dragged = heights.passed(list.layoutInfo); held = true; onHold(true) },
                    onDragStopped = { held = false; onHold(false) },
                ),
                Alignment.CenterEnd,
            ) { Box(Modifier.padding(end = 3.dp).size(width, THUMB).background(if (held) colors.teal else colors.soft.copy(alpha = 0.45f), CircleShape)) }
        }
    }
}

/** The floor passing by, of how many; held, also when it was said, with a tick when a new day begins. */
@Composable
private fun Passing(row: Piece, count: Int, now: Long, held: Boolean) {
    val haptics = LocalHapticFeedback.current
    val post = (row as? Piece.Said)?.floor?.post
    val floor = post?.floor ?: (row as? Piece.Missing)?.floor ?: return
    if (held) LaunchedEffect(post?.created_at?.beijingDay()) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick) }
    Words(
        if (held) "$floor 楼" + post?.let { "，${moment(it.created_at, now)}" }.orEmpty() else "$floor / $count",
        Modifier.background(if (held) colors.ink else colors.card, RoundedCornerShape(9.dp)).then(if (held) Modifier else Modifier.border(1.dp, colors.line, RoundedCornerShape(9.dp))).padding(horizontal = 9.dp, vertical = if (held) 6.dp else 3.dp),
        Type.tiny.copy(fontFeatureSettings = "tnum"), if (held) colors.paper else colors.soft, lines = 1,
    )
}

private val MISSING = 88.dp

/** Where a floor will be once it is fetched. */
@Composable
fun MissingFloor() {
    Row(Modifier.fillMaxWidth().height(MISSING).padding(horizontal = EDGE).padding(top = 12.dp), Arrangement.spacedBy(9.dp)) {
        Box(Modifier.size(34.dp).background(colors.bubble, CircleShape))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(84.dp, 10.dp).background(colors.bubble, CircleShape))
            Box(Modifier.fillMaxWidth(0.72f).height(46.dp).background(colors.bubble, RoundedCornerShape(5.dp, 16.dp, 16.dp, 16.dp)))
        }
    }
}
