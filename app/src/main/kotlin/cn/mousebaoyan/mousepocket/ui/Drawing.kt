package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.toColorInt
import cn.mousebaoyan.mousepocket.core.Element
import cn.mousebaoyan.mousepocket.core.parseHtml

/** One of the drawings scripts/looks.mjs took from 鼠洞: of SVG they use little, and only that is here. */
@Composable
fun Drawing(file: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val drawing = remember(file) { Drawn(parseHtml(context.assets.open(file).bufferedReader().use { it.readText() }).elements.first()) }
    Canvas(modifier) { drawing.on(this) }
}

private val NUMBER = Regex("""-?[\d.]+""")
private fun numbers(text: String?): List<Float> = NUMBER.findAll(text.orEmpty()).map { it.value.toFloat() }.toList()

private class Drawn(private val svg: Element) {
    private val named = listOf("lineargradient", "radialgradient", "path", "g").flatMap(svg::all).filter { it["id"] != null }.associateBy { "#${it["id"]}" }

    fun on(scope: DrawScope) = with(scope) {
        val (left, top, width) = numbers(svg["viewbox"])
        withTransform({
            scale(size.width / width, size.width / width, Offset.Zero)
            translate(-left, -top)
        }) { paint(svg) { null } }
    }

    /** What an element doesn't say of itself is as [around] it. */
    private fun DrawScope.paint(element: Element, around: (String) -> String?) {
        val said = { name: String -> element[name] ?: around(name) }
        withTransform({ place(element["transform"]) }) {
            when (element.name) {
                "svg", "g" -> for (one in element.elements) paint(one, said)
                "use" -> named[element["href"]]?.let { paint(it, said) }
                else -> outline(element)?.let { path ->
                    brush(said("fill") ?: "#000", said("fill-opacity"), path)?.let { drawPath(path, it, element.alpha) }
                    brush(said("stroke") ?: "none", said("stroke-opacity"), path)?.let {
                        val dashes = numbers(said("stroke-dasharray")).takeIf { all -> all.size == 2 }?.toFloatArray()
                        val stroke = Stroke(
                            said("stroke-width")?.toFloat() ?: 1f, cap = if (said("stroke-linecap") == "round") StrokeCap.Round else StrokeCap.Butt,
                            pathEffect = dashes?.let { all -> PathEffect.dashPathEffect(all, said("stroke-dashoffset")?.toFloat() ?: 0f) },
                        )
                        drawPath(path, it, element.alpha, stroke)
                    }
                }
            }
        }
    }

    private val Element.alpha get() = this["opacity"]?.toFloat() ?: 1f

    /** translate(1 2) rotate(30 -5 18) scale(.8), the last of them first. */
    private fun DrawTransform.place(transform: String?) {
        for (one in transform.orEmpty().split(')')) {
            val by = numbers(one).ifEmpty { continue }
            when (one.substringBefore('(').trim()) {
                "translate" -> translate(by[0], by.getOrElse(1) { 0f })
                "rotate" -> rotate(by[0], if (by.size == 3) Offset(by[1], by[2]) else Offset.Zero)
                "scale" -> scale(by[0], by.getOrElse(1) { by[0] }, Offset.Zero)
            }
        }
    }

    private fun outline(element: Element): Path? {
        fun at(name: String) = element[name]?.toFloat() ?: 0f
        return when (element.name) {
            "path" -> PathParser().parsePathString(element["d"].orEmpty()).toPath()
            "circle" -> Path().apply { addOval(Rect(Offset(at("cx"), at("cy")), at("r")), Path.Direction.Clockwise) }
            "line" -> Path().apply { moveTo(at("x1"), at("y1")); lineTo(at("x2"), at("y2")) }
            "rect" -> Path().apply { addRoundRect(RoundRect(Rect(at("x"), at("y"), at("x") + at("width"), at("y") + at("height")), CornerRadius(at("rx")))) }
            else -> null
        }
    }

    private fun brush(paint: String, opacity: String?, path: Path): Brush? {
        if (paint == "none") return null
        val alpha = opacity?.toFloat() ?: 1f
        if (!paint.startsWith("url(")) return SolidColor(color(paint, alpha))
        val gradient = named.getValue(paint.removeSurrounding("url(", ")"))
        val stops = gradient.elements.map { it["offset"].orEmpty().toFloat() to color(it["stop-color"].orEmpty(), alpha * (it["stop-opacity"]?.toFloat() ?: 1f)) }.toTypedArray()
        // In parts of the shape's own box, unless it says otherwise.
        val box = if (gradient["gradientunits"] == "userSpaceOnUse") Rect(0f, 0f, 1f, 1f) else path.getBounds()
        fun at(name: String) = gradient[name]?.toFloat() ?: 0.5f
        fun point(x: String, y: String) = Offset(box.left + box.width * at(x), box.top + box.height * at(y))
        return if (gradient.name == "lineargradient") Brush.linearGradient(*stops, start = point("x1", "y1"), end = point("x2", "y2"))
        else Brush.radialGradient(*stops, center = point("cx", "cy"), radius = box.width * at("r"))
    }

    private fun color(hex: String, alpha: Float) = Color((if (hex.length == 4) "#" + hex.drop(1).map { "$it$it" }.joinToString("") else hex).toColorInt()).let { it.copy(alpha = it.alpha * alpha) }
}
