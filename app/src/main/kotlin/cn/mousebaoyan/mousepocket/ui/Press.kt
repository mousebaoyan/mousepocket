package cn.mousebaoyan.mousepocket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable as clicked
import androidx.compose.foundation.combinedClickable as clickedOrHeld
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable as selected
import androidx.compose.foundation.selection.toggleable as toggled
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.SuspendingPointerInputModifierNode
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// What is pressed darkens at once, and clears as soon as the finger is gone. Compose waits a tenth of a
// second first wherever something scrolls, which is nearly everywhere here, and what it draws then takes
// most of another second. So pages use these in place of its own by the same names (LooksTest).

/** How long a finger may have come only to scroll, which isn't to darken all it touches on the way. */
private const val WAIT = 40L
/** Longer than a tap, where only a long press does something. */
private const val HOLD = 160L
private val ON = tween<Float>(50, easing = LinearEasing)
private val OFF = tween<Float>(130)

/** How much of the ink lies over what is pressed. */
private const val DEPTH = 0.09f

/** [shows] is whether a press darkens it, and [shade] is for something else that is to darken instead. */
fun Modifier.clickable(enabled: Boolean = true, onClickLabel: String? = null, role: Role? = null, shows: Boolean = true, shade: Shade? = null, onClick: () -> Unit) =
    clicked(null, if (shows) Focused(shade) else null, enabled, onClickLabel, role, onClick = onClick).pressed(enabled, shows, shade)

/** With no [onClick] a tap does nothing, and shows nothing. */
fun Modifier.combinedClickable(
    shows: Boolean = true, onClickLabel: String? = null, onLongClickLabel: String? = null, onLongClick: (() -> Unit)? = null, onDoubleClick: (() -> Unit)? = null, onClick: (() -> Unit)? = null,
) = clickedOrHeld(null, if (shows) Focused(null) else null, onClickLabel = onClickLabel, onLongClickLabel = onLongClickLabel, onLongClick = onLongClick, onDoubleClick = onDoubleClick, onClick = onClick ?: {})
    .pressed(true, shows, taps = onClick != null)

fun Modifier.toggleable(value: Boolean, enabled: Boolean = true, role: Role? = null, onValueChange: (Boolean) -> Unit) =
    toggled(value, null, Focused(null), enabled, role, onValueChange).pressed(enabled)

fun Modifier.selectable(selected: Boolean, enabled: Boolean = true, role: Role? = null, onClick: () -> Unit) =
    selected(selected, null, Focused(null), enabled, role, onClick).pressed(enabled)

/** How far something is darkened by a press on it, from 0 to 1; what the keys of a keyboard are on is as dark as if it were pressed. */
@Stable
class Shade {
    internal val dark = Animatable(0f)
    internal var focused by mutableStateOf(false)
}

private fun DrawScope.darken(shade: Shade, ink: Color, depth: Float) {
    val dark = if (shade.focused) 1f else shade.dark.value
    if (dark > 0f) drawRect(ink, alpha = dark * depth)
}

/** After what takes the press, for it to be told of a finger before that is. */
private fun Modifier.pressed(enabled: Boolean, shows: Boolean = true, shade: Shade? = null, taps: Boolean = true) = if (shows) then(PressedElement(enabled, shade, taps)) else this

private data class PressedElement(val enabled: Boolean, val shade: Shade?, val taps: Boolean) : ModifierNodeElement<PressedNode>() {
    override fun create() = PressedNode(enabled, shade, taps)

    override fun update(node: PressedNode) {
        node.enabled = enabled
        node.taps = taps
    }
}

private class PressedNode(var enabled: Boolean, private val elsewhere: Shade?, var taps: Boolean) : DelegatingNode(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val shade = elsewhere ?: Shade()

    init {
        delegate(
            SuspendingPointerInputModifierNode {
                awaitEachGesture {
                    // Something in it that takes presses of its own has taken those already.
                    awaitFirstDown()
                    if (!enabled) return@awaitEachGesture
                    val coming = coroutineScope.launch {
                        delay(if (taps) WAIT else HOLD)
                        shade.dark.animateTo(1f, ON)
                    }
                    val tapped = waitForUpOrCancellation() != null && taps
                    coming.cancel()
                    coroutineScope.launch {
                        // However short the tap, it is seen.
                        if (tapped) shade.dark.snapTo(1f)
                        shade.dark.animateTo(0f, OFF)
                    }
                }
            },
        )
    }

    /** One taken away in the middle of a press isn't to come back dark. */
    override fun onAttach() {
        if (shade.dark.value > 0f) coroutineScope.launch { shade.dark.snapTo(0f) }
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (elsewhere == null) darken(shade, currentValueOf(LocalPalette).ink, DEPTH)
    }
}

/** Has a keyboard's focus seen, on what [elsewhere] is of where there is one. */
private data class Focused(val elsewhere: Shade?) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = FocusedNode(interactionSource, elsewhere)
}

private class FocusedNode(private val source: InteractionSource, private val elsewhere: Shade?) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
    private val shade = elsewhere ?: Shade()

    override fun onAttach() {
        coroutineScope.launch {
            source.interactions.collect {
                if (it is FocusInteraction.Focus) shade.focused = true else if (it is FocusInteraction.Unfocus) shade.focused = false
            }
        }
    }

    override fun onDetach() {
        shade.focused = false
    }

    override fun ContentDrawScope.draw() {
        drawContent()
        if (elsewhere == null) darken(shade, currentValueOf(LocalPalette).ink, DEPTH)
    }
}

/**
 * Something to press. A finger gets 48 dp of it, while the press shows in its [shape], which may be smaller:
 * nothing in this app lights up as a square.
 */
@Composable
fun Press(
    onClick: () -> Unit, shape: Shape, modifier: Modifier = Modifier, enabled: Boolean = true, role: Role = Role.Button, height: Dp = 48.dp, inside: Modifier = Modifier, bleed: Dp = 0.dp, depth: Float = DEPTH,
    content: @Composable RowScope.() -> Unit,
) {
    val shade = remember { Shade() }
    val ink = colors.ink
    Box(modifier.defaultMinSize(minHeight = height).clickable(enabled, role = role, shade = shade, onClick = onClick), Alignment.Center) {
        Row(
            (if (bleed > 0.dp) Modifier.bleed(bleed) else Modifier).clip(shape).drawWithContent { drawContent(); darken(shade, ink, depth) }.then(inside),
            Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally), Alignment.CenterVertically, content = content,
        )
    }
}

/** Takes [by] more on both sides than it says it does. */
private fun Modifier.bleed(by: Dp) = layout { measurable, constraints ->
    val more = by.roundToPx() * 2
    val placed = measurable.measure(constraints.offset(horizontal = more))
    layout((placed.width - more).coerceAtLeast(0), placed.height) { placed.place(-more / 2, 0) }
}

/** An icon that does something, with room around it for a finger. */
@Composable
fun Tap(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalContentColor.current, size: Dp = 22.dp, enabled: Boolean = true, dot: Boolean = false) {
    Box(modifier.size(48.dp).clip(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) {
        Icon(icon, null, Modifier.size(size), tint = if (enabled) color else color.copy(alpha = 0.4f))
        if (dot) Box(Modifier.align(Alignment.TopEnd).padding(top = 11.dp, end = 11.dp).size(8.dp).background(colors.sun, CircleShape))
    }
}
