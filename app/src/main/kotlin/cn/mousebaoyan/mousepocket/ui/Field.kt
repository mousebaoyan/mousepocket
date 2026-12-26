package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/** Letters stand in the middle of their line whatever font the phone has, so the hint is where what is typed will be. */
private val EVEN = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None)

/** One line unless [lines] allows more. [onGo] is what the keyboard's own button does. */
@Composable
fun Field(
    state: TextFieldState, hint: String, modifier: Modifier = Modifier,
    style: TextStyle = Type.body, lines: Int = 1, minHeight: Dp = 44.dp, shape: Shape = RoundedCornerShape(22.dp),
    filled: Boolean = true, back: Color = colors.bubble, keys: KeyboardOptions = KeyboardOptions.Default, only: InputTransformation? = null,
    onGo: (() -> Unit)? = null, trail: @Composable RowScope.() -> Unit = {},
) {
    val even = style.copy(lineHeightStyle = EVEN)
    var laid by remember { mutableStateOf<() -> TextLayoutResult?>({ null }) }
    BasicTextField(
        state, modifier, !LocalStill.current, inputTransformation = only,
        textStyle = LocalTextStyle.current.merge(even).copy(color = colors.ink), cursorBrush = SolidColor(colors.teal), keyboardOptions = keys,
        onKeyboardAction = onGo?.let { go -> { go() } }, onTextLayout = { laid = it },
        lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, lines),
        decorator = { inner ->
            Row(
                (if (filled) Modifier.background(back, shape).padding(start = 16.dp, end = 8.dp) else Modifier).heightIn(min = minHeight),
                verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Bottom,
            ) {
                Box(Modifier.weight(1f).align(if (filled) Alignment.CenterVertically else Alignment.Top).padding(vertical = if (filled) 10.dp else 0.dp), if (lines == 1) Alignment.CenterStart else Alignment.TopStart) {
                    if (state.text.isEmpty()) Words(hint, style = even, color = colors.soft, lines = if (lines == 1) 1 else 3)
                    // As the hint is, but by the whole of the text: what is seen of it may have been scrolled.
                    Box(Modifier.offset { IntOffset(0, laid()?.let { toMiddle(it.size.height, it.firstBaseline, it.lastBaseline, style.fontSize) } ?: 0) }) { inner() }
                }
                trail()
            }
        },
    )
}

/** What a field is for, over it, and whether it may be left empty. */
@Composable
fun Labelled(label: String, optional: Boolean = false, field: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(Modifier.padding(start = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Words(label, style = Type.small, weight = FontWeight.Medium)
        if (optional) Words("非必填", style = Type.tiny, color = colors.soft)
    }
    field()
}
