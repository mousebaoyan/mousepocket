package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** One line unless [lines] allows more. [onGo] is what the keyboard's own button does. */
@Composable
fun Field(
    state: TextFieldState, hint: String, modifier: Modifier = Modifier,
    style: TextStyle = Type.body, lines: Int = 1, minHeight: Dp = 44.dp, shape: Shape = RoundedCornerShape(22.dp),
    filled: Boolean = true, back: Color = colors.bubble, keys: KeyboardOptions = KeyboardOptions.Default, only: InputTransformation? = null,
    onGo: (() -> Unit)? = null, trail: @Composable RowScope.() -> Unit = {},
) {
    BasicTextField(
        state, modifier, !LocalStill.current, inputTransformation = only,
        textStyle = LocalTextStyle.current.merge(style).copy(color = colors.ink), cursorBrush = SolidColor(colors.teal), keyboardOptions = keys,
        onKeyboardAction = onGo?.let { go -> { go() } },
        lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(1, lines),
        decorator = { inner ->
            Row(
                (if (filled) Modifier.background(back, shape).padding(start = 16.dp, end = 8.dp) else Modifier).heightIn(min = minHeight),
                verticalAlignment = if (lines == 1) Alignment.CenterVertically else Alignment.Bottom,
            ) {
                Box(Modifier.weight(1f).align(if (filled) Alignment.CenterVertically else Alignment.Top).padding(vertical = if (filled) 10.dp else 0.dp)) {
                    if (state.text.isEmpty()) Words(hint, style = style, color = colors.soft, lines = if (lines == 1) 1 else 3)
                    inner()
                }
                trail()
            }
        },
    )
}
