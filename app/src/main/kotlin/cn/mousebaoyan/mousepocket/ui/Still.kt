package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription

/** Whether the fields around take no typing. */
val LocalStill = compositionLocalOf { false }

/** Nothing in it can be changed while [on], by touch, a screen reader or a keyboard, as what it holds is on its way. */
@Composable
fun Still(on: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) = CompositionLocalProvider(LocalStill provides on) {
    val still = if (!on) Modifier else Modifier.clearAndSetSemantics { contentDescription = "正在提交" }.onPreviewKeyEvent { it.key != Key.Back }.untouched()
    Box(modifier.then(still), propagateMinConstraints = true) { content() }
}

/** Touches end here and do nothing. */
fun Modifier.untouched() = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() } }
}
