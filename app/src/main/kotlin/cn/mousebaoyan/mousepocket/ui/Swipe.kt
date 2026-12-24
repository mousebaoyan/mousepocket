package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** What sliding something to the left does once let go. */
class Slide(val label: String, val icon: ImageVector, val act: () -> Unit)

/**
 * [slide] is under the right edge. Past the mark, felt as a tick, letting go does it; what slid comes back
 * either way. [ground] is what it lies on, and hides what is under it.
 */
@Composable
fun Slidable(slide: Slide?, modifier: Modifier = Modifier, ground: Color = colors.paper, content: @Composable () -> Unit) {
    // Done, there may be nothing more to do, while it is still on its way back.
    val last = remember { arrayOf(slide) }
    if (slide != null) last[0] = slide
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val mark = with(LocalDensity.current) { 76.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var past by remember { mutableStateOf(false) }
    val moved by remember { derivedStateOf { offset.value < 0 } }
    Box(modifier.semantics { if (slide != null) customActions = listOf(CustomAccessibilityAction(slide.label) { slide.act(); true }) }) {
        if (moved) last[0]?.let { slide -> Row(Modifier.matchParentSize().background(if (past) colors.tealWash else colors.bubble).padding(horizontal = EDGE), Arrangement.spacedBy(6.dp, Alignment.End), Alignment.CenterVertically) {
            Mark(slide.icon, 20.dp, if (past) colors.teal else colors.soft)
            Words(slide.label, style = Type.small, color = if (past) colors.teal else colors.soft)
        } }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.draggable(
                rememberDraggableState { by ->
                    // It gives no more past a little beyond the mark, and nothing to the right.
                    val to = (offset.value + by).coerceIn(-mark * 1.25f, 0f)
                    scope.launch { offset.snapTo(to) }
                    if ((-to > mark) != past) {
                        past = !past
                        haptics.performHapticFeedback(if (past) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick)
                    }
                },
                Orientation.Horizontal, enabled = slide != null,
                onDragStopped = {
                    if (past) slide?.act()
                    past = false
                    scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                },
            ).background(ground),
        ) { content() }
    }
}
