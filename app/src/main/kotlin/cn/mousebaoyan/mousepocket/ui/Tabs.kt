package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.launch

/** Names over pages that are swiped between: the line under the one in sight goes along with the finger. */
@Composable
fun Tabs(labels: List<String>, pager: PagerState, modifier: Modifier = Modifier, space: Dp = 24.dp, ground: Color = colors.ground) {
    val scope = rememberCoroutineScope()
    Names(labels, { pager.currentPage + pager.currentPageOffsetFraction }, pager.currentPage, pager.targetPage, { scope.launch { pager.animateScrollToPage(it) } }, modifier, space, ground)
}

/** Names over the parts of a list, of which one is [picked]. */
@Composable
fun Tabs(labels: List<String>, picked: Int, onPick: (Int) -> Unit, modifier: Modifier = Modifier, space: Dp = 24.dp, ground: Color = colors.ground) {
    val at by animateFloatAsState(picked.toFloat(), quick(), label = "tab")
    Names(labels, { at }, picked, picked, onPick, modifier, space, ground)
}

/** [at] is where the line is, which may be between two; [current] stands out, and [target] is brought into sight. */
@Composable
private fun Names(labels: List<String>, at: () -> Float, current: Int, target: Int, onPick: (Int) -> Unit, modifier: Modifier, space: Dp, ground: Color) {
    val scroll = rememberScrollState()
    val places = remember(labels) { mutableStateMapOf<Int, IntRange>() }
    KeepInSight(scroll, places, target)
    val teal = colors.teal
    Row(
        modifier.drawWithContent {
            drawContent()
            // What goes on to the right fades rather than being cut through.
            if (!scroll.canScrollForward) return@drawWithContent
            val fade = 26.dp.toPx()
            drawRect(Brush.horizontalGradient(listOf(ground.copy(alpha = 0f), ground), size.width - fade, size.width), Offset(size.width - fade, 0f), Size(fade, size.height))
        }.horizontalScroll(scroll).padding(horizontal = 24.dp).drawWithContent {
            drawContent()
            val from = places[floor(at()).toInt()] ?: return@drawWithContent
            val to = places[floor(at()).toInt() + 1] ?: from
            val part = at() - floor(at())
            val middle = (from.first + from.last) / 2f * (1 - part) + (to.first + to.last) / 2f * part
            val wide = (from.last - from.first) * (1 - part) + (to.last - to.first) * part
            val high = 3.dp.toPx()
            drawRoundRect(teal, Offset(middle - wide / 2, size.height - high), Size(wide, high), CornerRadius(high))
        },
        Arrangement.spacedBy(space), Alignment.CenterVertically,
    ) {
        labels.forEachIndexed { i, label ->
            Box(
                Modifier.onPlaced { val x = it.positionInParent().x.toInt(); places[i] = x..x + it.size.width }
                    .clickable(shows = false) { onPick(i) }.heightIn(min = 48.dp).semantics { role = Role.Tab; selected = i == current },
                Alignment.Center,
            ) {
                val near = (1 - abs(at() - i)).coerceIn(0f, 1f)
                Words(label, style = Type.body.copy(fontSize = 15.sp), color = lerp(colors.soft, colors.ink, near), weight = if (i == current) FontWeight.SemiBold else FontWeight.Medium, lines = 1)
            }
        }
    }
}

/** The one whose page is open is brought to where it can be seen, with what is beside it. */
@Composable
private fun KeepInSight(scroll: ScrollState, places: Map<Int, IntRange>, target: Int) {
    LaunchedEffect(target, places.size, scroll.viewportSize) {
        val place = places[target] ?: return@LaunchedEffect
        if (scroll.viewportSize > 0) scroll.animateScrollTo((place.first + place.last) / 2 - scroll.viewportSize / 2)
    }
}
