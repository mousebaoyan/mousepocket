package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** What sliding something sideways does once let go. */
class Slide(val label: String, val icon: ImageVector, val act: () -> Unit)

/**
 * [toRight] is under the left edge and [toLeft] under the right. Past the mark, felt as a tick, letting
 * go does it; what slid comes back either way.
 */
@Composable
fun Slidable(toRight: Slide?, toLeft: Slide?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val mark = with(LocalDensity.current) { 76.dp.toPx() }
    val offset = remember { Animatable(0f) }
    var past by remember { mutableStateOf(false) }
    val slides = listOfNotNull(toRight, toLeft)
    Box(modifier.semantics { customActions = slides.map { CustomAccessibilityAction(it.label) { it.act(); true } } }) {
        val at = offset.value
        val slide = if (at > 0) toRight else if (at < 0) toLeft else null
        if (slide != null) {
            Row(
                Modifier.matchParentSize().background(if (past) colors.tealWash else colors.bubble).padding(horizontal = EDGE),
                if (at > 0) Arrangement.Start else Arrangement.End, Alignment.CenterVertically,
            ) {
                Mark(slide.icon, 20.dp, if (past) colors.teal else colors.soft)
                Words(slide.label, Modifier.padding(start = 6.dp), Type.small, if (past) colors.teal else colors.soft)
            }
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }.draggable(
                rememberDraggableState { by ->
                    val to = offset.value + by
                    val allowed = if (to > 0) toRight != null else toLeft != null
                    // It gives less the further it goes, and not at all towards nothing.
                    val eased = if (!allowed) 0f else sign(to) * minOf(abs(to), mark * 1.25f)
                    scope.launch { offset.snapTo(eased) }
                    if ((abs(eased) > mark) != past) {
                        past = !past
                        haptics.performHapticFeedback(if (past) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.SegmentTick)
                    }
                },
                Orientation.Horizontal,
                onDragStopped = {
                    val done = if (!past) null else if (offset.value > 0) toRight else toLeft
                    past = false
                    done?.act()
                    scope.launch { offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f)) }
                },
            ).background(colors.paper),
        ) { content() }
    }
}
