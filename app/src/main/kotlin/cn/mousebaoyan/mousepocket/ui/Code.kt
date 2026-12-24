package cn.mousebaoyan.mousepocket.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.BarcodeFormat

/** A QR code, for a phone that only has the picture. */
@Composable
fun Code(text: String, modifier: Modifier = Modifier) {
    if (text.isEmpty()) return
    val bits = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    val ink = colors.ink
    Canvas(modifier) {
        val cell = size.width / bits.width
        for (x in 0 until bits.width) for (y in 0 until bits.height) {
            // A hair wider than it is, so that no light shows between two of them.
            if (bits[x, y]) drawRect(ink, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
