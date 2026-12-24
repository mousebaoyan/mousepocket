package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val INK = Color(0xFF2F403D)
private val FUR = Color(0xFFFFFAF2)
private val PINK = Color(0xFFF6B48C)
private val SUN = Color(0xFFF3B083)

/**
 * The mouse of the app, coming out of its hole in front of the sun: [out] is how far, from 0, nothing
 * but ground, to 1. [asleep] closes its eyes.
 */
@Composable
fun Mouse(modifier: Modifier = Modifier, size: Dp = 72.dp, out: Float = 1f, asleep: Boolean = true) {
    val ground = colors.soft.copy(alpha = 0.7f)
    Canvas(modifier.size(size)) {
        scale(this.size.width / 60f, Offset.Zero) {
            translate(-2f, -10f) { mouse(out, asleep, ground) }
        }
    }
}

private fun DrawScope.mouse(out: Float, asleep: Boolean, ground: Color) {
    val line = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    clipRect(0f, 0f, 64f, 42f) {
        translate(top = (1 - out) * 22f) {
            drawArc(SUN, 180f, 180f, true, Offset(10f, 20f), Size(44f, 44f))
        }
        translate(top = (1 - out) * 20f) {
            for (x in listOf(24f, 40f)) {
                drawCircle(FUR, 5.6f, Offset(x, 30.5f))
                drawCircle(INK, 5.6f, Offset(x, 30.5f), style = line)
                drawCircle(PINK, 2.2f, Offset(x, 30.5f))
            }
            drawArc(FUR, 180f, 180f, true, Offset(21f, 31f), Size(22f, 22f))
            drawArc(INK, 180f, 180f, false, Offset(21f, 31f), Size(22f, 22f), style = line)
            drawOval(PINK, Offset(30.1f, 38.9f), Size(3.8f, 2.8f))
            for (x in listOf(26.5f, 33.7f)) {
                if (asleep) {
                    val eye = Path().apply { moveTo(x, 36.8f); quadraticTo(x + 1.9f, 38.3f, x + 3.8f, 36.8f) }
                    drawPath(eye, INK, style = Stroke(1.6f, cap = StrokeCap.Round))
                } else {
                    drawOval(INK, Rect(Offset(x + 1.9f, 36.6f), 1.3f).topLeft, Size(2.6f, 2.6f))
                }
            }
        }
    }
    for ((y, half) in listOf(42f to 28f, 48.5f to 20f, 54.5f to 13f, 60f to 6f)) {
        drawLine(ground, Offset(32f - half, y), Offset(32f + half, y), 2.6f, StrokeCap.Round)
    }
}
