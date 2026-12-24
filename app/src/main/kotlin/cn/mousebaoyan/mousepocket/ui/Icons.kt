package cn.mousebaoyan.mousepocket.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Ink lines, filled with apricot where picked: drawn the way the mascot is (docs/experience.md §14).

private fun icon(vararg lines: String, weight: Float = 1.8f, dots: String? = null, fill: String? = null, fillColor: Color? = null, ink: Color = Color.Black): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        fun stroke(path: String, width: Float, inside: Color? = null) = addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = inside?.let(::SolidColor), stroke = SolidColor(ink),
            strokeLineWidth = width, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
        )
        fill?.let { stroke(it, weight, fillColor) }
        lines.forEach { stroke(it, weight) }
        dots?.let { stroke(it, weight * 1.5f) }
    }.build()

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

object Icons {
    val Search = icon(circle(10.8f, 10.8f, 6.3f), "m20 20-4.6-4.6")
    val Bell = icon("M6 10a6 6 0 0 1 12 0c0 5 2 6 2 7H4c0-1 2-2 2-7M10 20.3h4")
    val Back = icon("M14.5 5 8 12l6.500 7")
    val Close = icon("M6 6l12 12M18 6 6 18")
    val Check = icon("m5 12.5 4.5 4.500L19 7.500", weight = 2.2f)
    val Down = icon("m7 10 5 5 5-5")
    val Next = icon("m9.500 6 6 6-6 6")
    val Filter = icon("M4 7h16M7 12h10M10 17h4")
    val More = icon(dots = "M5.5 12h.01M12 12h.01M18.5 12h.01")
    val Send = icon("M12 19V5M6 11l6-6 6 6", weight = 2f)
    val Pin = icon("M9 4h6l-1 6 3 3H7l3-3zM12 13v7")
    val Plus = icon("M12 5v14M5 12h14")
    val Image = icon("M5 5h14a1.500 1.500 0 0 1 1.500 1.500v11A1.500 1.500 0 0 1 19 19H5a1.500 1.500 0 0 1-1.500-1.500v-11A1.500 1.500 0 0 1 5 5zM4 16l4.500-4.500 4 4L15.500 12.500l4.500 4", dots = "M15.500 8.800h.01")
    val Camera = icon("M4 8.500h3.500L9 5.500h6l1.500 3H20v10.500H4z", circle(12f, 13.4f, 3.2f))
    val Heart = icon("M12 19.500S4 14.800 4 9.300A4.300 4.300 0 0 1 12 7.200a4.300 4.300 0 0 1 8 2.100c0 5.500-8 10.200-8 10.200z")
    val Star = icon("m12 4 2.500 5.200 5.700.8-4.100 4 1 5.600L12 16.900l-5.100 2.700 1-5.600-4.100-4 5.700-.8z")
    val StarFilled = icon(fill = "m12 4 2.500 5.200 5.700.8-4.100 4 1 5.600L12 16.900l-5.100 2.700 1-5.600-4.100-4 5.700-.8z", fillColor = Color(0xFFF6BD94))
    val Share = icon("M12 15V4M8 7.500 12 3.500l4 4M6 11.500H5V20h14v-8.500h-1")
    val Copy = icon("M9 9h10v11H9zM15 6V4H5v11h2")
    val Reply = icon("M10 6 4.500 11.500 10 17M5 11.500h8.500a6 6 0 0 1 6 6V19")
    val Edit = icon("M5 19h3.500L19 8.500 15.500 5 5 15.500zM13.500 7l3.500 3.500")
    val Trash = icon("M5 7h14M10 7V4.500h4V7M7 7l.8 12.500h8.400L17 7M10.300 10.500v5.500M13.700 10.500v5.500")
    val Flag = icon("M6 20V4.500M6 5h11.500l-2.500 4 2.500 4H6")
    val Eye = icon("M3 12s3.300-6 9-6 9 6 9 6-3.300 6-9 6-9-6-9-6z", circle(12f, 12f, 2.6f))
    val EyeOff = icon("M4 4l16 16M9.900 6.300A9.600 9.600 0 0 1 12 6c5.700 0 9 6 9 6a15 15 0 0 1-2.800 3.400M6.500 7.800A15 15 0 0 0 3 12s3.300 6 9 6a9.300 9.300 0 0 0 4-.9")
    val Gear = icon(
        circle(12f, 12f, 2.9f),
        "M10.500 3.500h3l.5 2.400 1.700.9 2.300-.8 1.500 2.600-1.800 1.600v1.900l1.800 1.600-1.500 2.600-2.300-.8-1.700.9-.5 2.400h-3l-.5-2.400-1.700-.9-2.300.8-1.500-2.600 1.800-1.600v-1.900L4.500 8.600 6 6l2.300.8 1.700-.9z",
    )
    val Calendar = icon("M4.500 6.500h15v13h-15zM4.500 10.500h15M8.500 4v4M15.500 4v4")
    val Clock = icon(circle(12f, 12f, 8.3f), "M12 7.500V12l3 2")
    val Link = icon("M10 14a4 4 0 0 0 6 0l2.500-2.500a4 4 0 0 0-5.700-5.700L11.500 7M14 10a4 4 0 0 0-6 0l-2.500 2.500a4 4 0 0 0 5.700 5.700L12.500 17")
    val Open = icon("M13 5h6v6M19 5l-8.500 8.500M10 6.500H5V19h12.500v-5")
    val Bubble = icon("M4 7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6.500a3 3 0 0 1-3 3h-5.500L7 20.500v-4a3 3 0 0 1-3-3z")
    val Draft = icon("M6 3.500h8l4 4v13H6zM14 3.500v4h4M9 12h6M9 15.500h4")
    val Person = icon(circle(12f, 8.2f, 3.7f), "M4.800 20a7.200 7.200 0 0 1 14.400 0")
    val Download = icon("M12 4v11M7.500 11l4.500 4.500 4.500-4.500M5 19.500h14")
    val Refresh = icon("M19 12a7 7 0 1 1-2.100-5M19 4v4h-4")
    val Drag = icon("M5 9.500h14M5 14.500h14")
    val Quote = icon("M5 7h14M5 12h14M5 17h8")
    val Trophy = icon("M8 4.500h8v5a4 4 0 0 1-8 0zM8 6H5a3 3 0 0 0 3 4M16 6h3a3 3 0 0 1-3 4M12 13.500V17M8.500 20h7l-.8-3H9.300z")

    // The four at the bottom, with the part that fills when picked. Two colours, so they are drawn in
    // both rather than tinted.
    fun today(on: Color?, ink: Color = Color.Black) = icon("M2.5 17h19M7 20.500h10M12 5.500V8M5 8.700l1.600 1.600M19 8.700l-1.600 1.600", weight = 1.7f, fill = "M6.500 17a5.500 5.500 0 0 1 11 0z", fillColor = on, ink = ink)
    fun forum(on: Color?, ink: Color = Color.Black) = icon("M8.500 9h7M8.500 12.300h4", weight = 1.7f, fill = "M4 7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6.500a3 3 0 0 1-3 3h-5.500L7 20.500v-4a3 3 0 0 1-3-3z", fillColor = on, ink = ink)
    fun schools(on: Color?, ink: Color = Color.Black) = icon("M6 11.500V16c1.500 1.700 3.500 2.500 6 2.500s4.500-.8 6-2.500v-4.500M21.500 9.200V15", weight = 1.7f, fill = "M12 4.500 2.500 9.200 12 14l9.500-4.800z", fillColor = on, ink = ink)
    fun me(on: Color?, ink: Color = Color.Black) = icon(
        weight = 1.7f, fill = circle(7f, 8.3f, 3.2f) + circle(17f, 8.3f, 3.2f) + "M4.500 19.500a7.500 7.500 0 0 1 15 0z", fillColor = on, ink = ink,
        dots = "M9.700 15.600h.01M14.300 15.600h.01",
    )
}
