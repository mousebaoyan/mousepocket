package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
private val SUN = Brush.verticalGradient(listOf(Color(0xFFF9CDA8), Color(0xFFEF9466)), 29f, 56f)
private val LIGHT = Color(0xFFF0A277)

/**
 * The mouse of the app, in the measures of its icon (res/drawable/icon_mouse.xml), coming out of its hole in front of the sun:
 * [out] is how far, from 0, nothing but ground, to 1. [asleep] closes its eyes.
 */
@Composable
fun Mouse(modifier: Modifier = Modifier, size: Dp = 72.dp, out: Float = 1f, asleep: Boolean = true) {
    val ground = if (colors.dark) colors.soft else INK
    Canvas(modifier.size(size)) {
        scale(this.size.width / 60f, Offset.Zero) {
            translate(-24f, -24f) { mouse(out, asleep, ground) }
        }
    }
}

private fun DrawScope.mouse(out: Float, asleep: Boolean, ground: Color) {
    val line = Stroke(3.12f)
    clipRect(0f, 0f, 108f, 56f) {
        translate(top = (1 - out) * 28f) {
            drawArc(SUN, 180f, 180f, true, Offset(27f, 29f), Size(54f, 54f))
        }
        translate(top = (1 - out) * 24f) {
            for (x in listOf(44.4f, 63.6f)) {
                val ear = Offset(x, 42.2f)
                drawCircle(FUR, 6.72f, ear)
                drawCircle(INK, 6.72f, ear, style = line)
                drawCircle(PINK, 3.36f, ear)
            }
            // In front of the ears and what is in them.
            drawArc(FUR, 180f, 180f, true, Offset(40.8f, 42.8f), Size(26.4f, 26.4f))
            drawArc(INK, 180f, 180f, false, Offset(40.8f, 42.8f), Size(26.4f, 26.4f), style = line)
            drawOval(PINK, Offset(52.08f, 51.08f), Size(3.84f, 2.76f))
            for (x in listOf(49.68f, 58.32f)) {
                if (asleep) drawArc(INK, 28f, 124f, false, Offset(x - 2.38f, 46.02f), Size(4.76f, 4.76f), style = Stroke(1.62f, cap = StrokeCap.Round))
                else drawCircle(INK, 1.75f, Offset(x, 49.3f))
            }
        }
    }
    drawLine(ground, Offset(25f, 56f), Offset(83f, 56f), 3.12f, StrokeCap.Round)
    for ((y, half, alpha) in listOf(Triple(62.8f, 19.9f, 1f), Triple(69.3f, 12.8f, 0.75f), Triple(75.5f, 5.7f, 0.5f))) {
        drawLine(LIGHT, Offset(54 - half, y), Offset(54 + half, y), 3.12f, StrokeCap.Round, alpha = alpha)
    }
}
