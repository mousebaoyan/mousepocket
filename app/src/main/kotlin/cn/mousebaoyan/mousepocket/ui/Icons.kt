package cn.mousebaoyan.mousepocket.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Ink lines, filled with apricot where picked: drawn the way the mascot is, each in the middle of its square (docs/experience.md §14).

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
    val BellFilled = icon("M10 20.3h4", fill = "M6 10a6 6 0 0 1 12 0c0 5 2 6 2 7H4c0-1 2-2 2-7z", fillColor = Color.Black)
    val Back = icon("M14.5 5 8 12l6.500 7")
    val Close = icon("M6 6l12 12M18 6 6 18")
    val Check = icon("m5 12.5 4.5 4.500L19 7.500", weight = 2.2f)
    val Down = icon("m7 9.500 5 5 5-5")
    val Next = icon("m9 6 6 6-6 6")
    val Filter = icon("M4 7h16M7 12h10M10 17h4")
    val More = icon(dots = "M5.5 12h.01M12 12h.01M18.5 12h.01")
    val Send = icon("M12 19V5M6 11l6-6 6 6", weight = 2f)
    val Pin = icon("M9 4h6l-1 6 3 3H7l3-3zM12 13v7")
    val Plus = icon("M12 5v14M5 12h14")
    val Image = icon("M5 5h14a1.500 1.500 0 0 1 1.500 1.500v11A1.500 1.500 0 0 1 19 19H5a1.500 1.500 0 0 1-1.500-1.500v-11A1.500 1.500 0 0 1 5 5zM4 16l4.500-4.500 4 4L15.500 12.500l4.500 4", dots = "M15.500 8.800h.01")
    val Camera = icon("M5.800 8.500h1.300a1.300 1.300 0 0 0 1.150-.7l.700-1.350A1.800 1.800 0 0 1 10.550 5.500h2.900a1.800 1.800 0 0 1 1.600.950l.700 1.350a1.300 1.300 0 0 0 1.150.7h1.300A1.800 1.800 0 0 1 20 10.300v6.900A1.800 1.800 0 0 1 18.200 19H5.800A1.800 1.800 0 0 1 4 17.200v-6.900A1.800 1.800 0 0 1 5.800 8.500z", circle(12f, 13.4f, 3.1f))
    val Heart = icon("M12 19.500S4 14.800 4 9.300A4.300 4.300 0 0 1 12 7.200a4.300 4.300 0 0 1 8 2.100c0 5.500-8 10.200-8 10.200z")
    val HeartFilled = icon(fill = "M12 19.500S4 14.800 4 9.300A4.300 4.300 0 0 1 12 7.200a4.300 4.300 0 0 1 8 2.100c0 5.500-8 10.200-8 10.200z", fillColor = Color.Black)
    val Star = icon("m12 4 2.500 5.200 5.700.8-4.100 4 1 5.600L12 16.900l-5.100 2.700 1-5.600-4.100-4 5.700-.8z")
    val StarFilled = icon(fill = "m12 4 2.500 5.200 5.700.8-4.100 4 1 5.600L12 16.900l-5.100 2.700 1-5.600-4.100-4 5.700-.8z", fillColor = Color(0xFFF6BD94))
    val Share = icon("M12 15V4M8 7.500 12 3.500l4 4M6.800 11.500A1.800 1.800 0 0 0 5 13.300v4.900A1.800 1.800 0 0 0 6.800 20h10.400a1.800 1.800 0 0 0 1.800-1.800v-4.900a1.800 1.800 0 0 0-1.800-1.800")
    val Copy = icon("M10.800 9h6.400A1.800 1.800 0 0 1 19 10.800v7.400a1.800 1.800 0 0 1-1.800 1.800h-6.400A1.800 1.800 0 0 1 9 18.200v-7.400A1.800 1.800 0 0 1 10.800 9zM15 5.800A1.800 1.800 0 0 0 13.200 4H6.800A1.800 1.800 0 0 0 5 5.800v7.400a1.800 1.800 0 0 0 .9 1.560")
    val Reply = icon("M10 5.500 4.500 11 10 16.500M5 11h8.500a6 6 0 0 1 6 6v1.500")
    val Edit = icon("M5 19h3.500L19 8.500 15.500 5 5 15.500zM13.500 7l3.500 3.500")
    val Trash = icon("M5 7h14M9.500 7V5.700A1.300 1.300 0 0 1 10.800 4.400h2.400a1.300 1.300 0 0 1 1.300 1.300V7M7 7l.7 10.800a1.800 1.800 0 0 0 1.800 1.700h5a1.800 1.800 0 0 0 1.800-1.700L17 7M10.300 10.500v5.500M13.700 10.500v5.500")
    val Flag = icon("M6 20V4.500M6 5h11.500l-2.500 4 2.500 4H6")
    val Eye = icon("M3 12s3.300-6 9-6 9 6 9 6-3.300 6-9 6-9-6-9-6z", circle(12f, 12f, 2.6f))
    val EyeOff = icon("M4 4l16 16M9.900 6.300A9.600 9.600 0 0 1 12 6c5.700 0 9 6 9 6a15 15 0 0 1-2.800 3.400M6.500 7.800A15 15 0 0 0 3 12s3.300 6 9 6a9.300 9.300 0 0 0 4-.9")
    val Gear = icon(
        circle(12f, 12f, 2.8f),
        "M10.39 5.29L10.63 2.80A9.3 9.3 0 0 1 13.37 2.80L13.61 5.29A6.9 6.9 0 0 1 15.61 6.12L17.53 4.52A9.3 9.3 0 0 1 19.48 6.47L17.88 8.39A6.9 6.9 0 0 1 18.71 10.39L21.20 10.63A9.3 9.3 0 0 1 21.20 13.37L18.71 13.61A6.9 6.9 0 0 1 17.88 15.61L19.48 17.53A9.3 9.3 0 0 1 17.53 19.48L15.61 17.88A6.9 6.9 0 0 1 13.61 18.71L13.37 21.20A9.3 9.3 0 0 1 10.63 21.20L10.39 18.71A6.9 6.9 0 0 1 8.39 17.88L6.47 19.48A9.3 9.3 0 0 1 4.52 17.53L6.12 15.61A6.9 6.9 0 0 1 5.29 13.61L2.80 13.37A9.3 9.3 0 0 1 2.80 10.63L5.29 10.39A6.9 6.9 0 0 1 6.12 8.39L4.52 6.47A9.3 9.3 0 0 1 6.47 4.52L8.39 6.12A6.9 6.9 0 0 1 10.39 5.29z",
        weight = 1.7f,
    )
    val Leave = icon("M10 4.500H5.500A1 1 0 0 0 4.500 5.500v13a1 1 0 0 0 1 1H10M15 8l4 4-4 4M19 12H9.500")
    val Code = icon("M8.500 7.500 4 12l4.500 4.500M15.500 7.500 20 12l-4.500 4.500M13.500 5.500l-3 13")
    val Lock = icon("M8.200 11h7.600a1.800 1.800 0 0 1 1.800 1.800v4.900a1.800 1.800 0 0 1-1.800 1.800H8.200a1.800 1.800 0 0 1-1.800-1.800v-4.900A1.800 1.800 0 0 1 8.200 11zM9 11V8a3 3 0 0 1 6 0v3")
    val Phone = icon("M8.500 3.500h7A1.500 1.500 0 0 1 17 5v14a1.500 1.500 0 0 1-1.500 1.500h-7A1.500 1.500 0 0 1 7 19V5a1.500 1.500 0 0 1 1.500-1.500zM11 17.500h2")
    val Contrast = icon(circle(12f, 12f, 8.2f), "M12 3.800v16.400M12 8h7M12 12h8.200M12 16h7")
    val Info = icon(circle(12f, 12f, 8.3f), "M12 11.500v4.800", dots = "M12 8.200h.01")
    val Cap = icon("M2.500 9.850 12 5.350l9.500 4.500L12 14.350zM6.500 11.850v4.500c1.500 1.600 3.300 2.300 5.500 2.300s4-.7 5.500-2.300v-4.500")
    val Sprout = icon("M12.250 18.750v-8.500M12.250 11.250c0-3.600-2.300-6-6.500-6 0 3.600 2.300 6 6.500 6zM12.250 13.750c0-2.900 1.900-4.800 6-4.800 0 3.200-1.900 4.800-6 4.800")
    val Coin = icon(circle(12f, 12f, 8.3f), "M9 8.500l3 3.500 3-3.500M12 12v4.500M9.500 13h5")
    val Play = icon("M5 5.500h14a1.500 1.500 0 0 1 1.500 1.500v10a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 17V7A1.500 1.500 0 0 1 5 5.500zM10.300 9.300l4.400 2.700-4.400 2.700z")
    val Pack = icon("M4.500 8 12 4.300 19.500 8v8L12 19.700 4.500 16zM4.500 8l7.500 3.700L19.500 8M12 11.700v8")
    val Calendar = icon("M6.400 6.200h11.200a1.900 1.900 0 0 1 1.900 1.900v9.500a1.900 1.900 0 0 1-1.900 1.900H6.400a1.900 1.900 0 0 1-1.900-1.900V8.100a1.900 1.900 0 0 1 1.900-1.900zM4.500 10.500h15M8.500 4v4M15.500 4v4")
    val Clock = icon(circle(12f, 12f, 8.3f), "M12 7.500V12l3 2")
    val Link = icon("M10 14a4 4 0 0 0 6 0l2.500-2.500a4 4 0 0 0-5.700-5.700L11.500 7M14 10a4 4 0 0 0-6 0l-2.500 2.500a4 4 0 0 0 5.700 5.700L12.500 17")
    val Open = icon("M13 5h6v6M19 5l-8.500 8.500M10 6.500H6.800A1.800 1.800 0 0 0 5 8.300v8.900A1.800 1.800 0 0 0 6.800 19h8.900a1.800 1.800 0 0 0 1.800-1.800V14")
    /** Out of the app; [Next] stays in it. */
    val Out = icon("M7.500 16.500l8.500-8.500M9 7.500h7.500v7.500")
    val Book = icon("M12 6.500C10.500 5.300 8.300 4.900 5.800 4.950A1.300 1.300 0 0 0 4.500 6.250v10.500a1.200 1.200 0 0 0 1.250 1.200C8.300 17.900 10.500 18.300 12 19.500c1.500-1.200 3.700-1.600 6.250-1.550a1.200 1.200 0 0 0 1.250-1.200V6.250a1.300 1.300 0 0 0-1.300-1.300C15.700 4.900 13.500 5.300 12 6.500zM12 6.500v13")
    val Bubble = icon("M4 7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6.500a3 3 0 0 1-3 3h-5.500L7 20.500v-4a3 3 0 0 1-3-3z")
    val Draft = icon("M7.800 3.500h5.700L18 8v10.700a1.800 1.800 0 0 1-1.800 1.800H7.800A1.800 1.800 0 0 1 6 18.700V5.300A1.800 1.800 0 0 1 7.800 3.500zM13.500 3.700v2.900A1.400 1.400 0 0 0 14.900 8h2.900M9 12.300h6M9 15.800h4")
    val Person = icon(circle(12f, 8.2f, 3.7f), "M4.800 20a7.200 7.200 0 0 1 14.400 0")
    val Download = icon("M12 4v11M7.500 11l4.500 4.500 4.500-4.500M5 19.500h14")
    val Refresh = icon("M19 12a7 7 0 1 1-2.100-5M19 4v4h-4")
    val Gift = icon("M5.200 9h13.600a.7.7 0 0 1 .7.7v2.100a.7.7 0 0 1-.7.7H5.200a.7.7 0 0 1-.7-.7V9.700a.7.7 0 0 1 .7-.7zM6 12.500v6A1.500 1.500 0 0 0 7.500 20h9a1.500 1.500 0 0 0 1.500-1.500v-6M12 9v11M12 9C10.800 5.800 9.300 4 7.800 4.300 5.800 4.800 6.300 8.800 12 9c5.700-.2 6.200-4.200 4.200-4.700C14.700 4 13.200 5.800 12 9")
    val Rise = icon("m4 16.500 5.500-5.500 3.500 3.500 7-7M15 7.500h5v5")
    val Wrench = icon("M14.150 6.650a1 1 0 0 0 0 1.400l1.600 1.600a1 1 0 0 0 1.400 0l3-3a5.500 5.500 0 0 1-7.300 7.300l-6.300 6.300a2 2 0 0 1-2.800-2.800l6.300-6.300a5.500 5.500 0 0 1 7.300-7.300z")
    val Quote = icon("M5 7h14M5 12h14M5 17h8")
    val Smile = icon(circle(12f, 12f, 8.3f), "M8.500 14.200a4.300 4.300 0 0 0 7 0", dots = "M9.200 9.800h.01M14.800 9.800h.01")
    val At = icon(circle(12f, 12f, 3.4f), "M15.400 8.600v4.600a2.500 2.500 0 0 0 5 0V12a8.400 8.400 0 1 0-3.300 6.700")
    val Letters = icon("M3.500 18.500 8.500 5.500l5 13M5.200 14h6.600M20.500 11.500v7", circle(17.5f, 15f, 3f))
    val Keyboard = icon("M5 6.500h14a1.500 1.500 0 0 1 1.500 1.500v8a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 16V8A1.500 1.500 0 0 1 5 6.500zM9 14.300h6", dots = "M7 10.300h.01M10.300 10.300h.01M13.700 10.300h.01M17 10.300h.01")
    val Erase = icon("M9.500 6h9A1.500 1.500 0 0 1 20 7.500v9a1.500 1.500 0 0 1-1.500 1.500h-9L3.500 12zM11 9.700l4.600 4.600M15.600 9.700 11 14.300")
    val Grow = icon("M14 5h5v5M19 5l-5.500 5.500M10 19H5v-5M5 19l5.500-5.500")
    val Shrink = icon("M19 10.500h-5.500V5M13.500 10.500 19 5M5 13.500h5.500V19M10.500 13.500 5 19")
    val Swap = icon("M5 8.500h13.500M15 5l3.500 3.500L15 12M19 15.500H5.500M9 12l-3.500 3.500L9 19")
    val Merge = icon("M5.500 5.500c0 4.500 2.300 6.500 6 6.500h7M15 8.500l3.500 3.500-3.500 3.500M5.500 18.500c0-3 1.200-5 3.500-6")
    val Shield = icon("M12 3.800 5.200 6.300v5c0 4.200 2.700 7.300 6.800 9 4.100-1.700 6.800-4.800 6.800-9v-5zM9 12l2.200 2.200 4-4.200")
    /** A badge, as the forum draws one; its colour says of what metal it is. */
    val Medal = icon(circle(12f, 9.2f, 5.7f), "M8.500 13.900 7.300 20.300l4.700-2.600 4.700 2.600-1.200-6.400")
    val Trophy = icon("M8 4.500h8v5a4 4 0 0 1-8 0zM8 6H5a3 3 0 0 0 3 4M16 6h3a3 3 0 0 1-3 4M12 13.500V17M8.500 20h7l-.8-3H9.300z")

    // The four at the bottom, with the part that fills when picked. Two colours, so they are drawn in
    // both rather than tinted.
    fun today(on: Color?, ink: Color = Color.Black) = icon("M2.5 16h19M7 19.500h10M12 4.500V7M5 7.700l1.600 1.600M19 7.700l-1.600 1.600", weight = 1.7f, fill = "M6.500 16a5.500 5.500 0 0 1 11 0z", fillColor = on, ink = ink)
    fun forum(on: Color?, ink: Color = Color.Black) = icon("M8.500 9h7M8.500 12.300h4", weight = 1.7f, fill = "M4 7a3 3 0 0 1 3-3h10a3 3 0 0 1 3 3v6.500a3 3 0 0 1-3 3h-5.500L7 20.500v-4a3 3 0 0 1-3-3z", fillColor = on, ink = ink)
    fun schools(on: Color?, ink: Color = Color.Black) = icon("M6 12v4.500c1.500 1.700 3.500 2.500 6 2.500s4.500-.8 6-2.500V12M21.500 9.700v5.800", weight = 1.7f, fill = "M12 5 2.500 9.700l9.500 4.800 9.500-4.800z", fillColor = on, ink = ink)
    fun me(on: Color?, ink: Color = Color.Black) = icon(
        "M6.52 10.14A2.7 2.7 0 1 1 9.70 8.24M14.30 8.24A2.7 2.7 0 1 1 17.48 10.14", weight = 1.7f, dots = "M9.500 14.300h.01M14.500 14.300h.01",
        fill = "M4.700 14.500a7.300 6.600 0 0 1 14.600 0c0 3-2.100 4.500-4.900 4.500H9.600c-2.800 0-4.900-1.500-4.900-4.500z", fillColor = on, ink = ink,
    )
}
