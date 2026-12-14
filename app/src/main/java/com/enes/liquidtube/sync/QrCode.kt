package com.enes.liquidtube.sync

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.google.zxing.common.BitMatrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** A QR code for [text], drawn in black on white so every scanner reads it. Made off the main thread; until then its square shimmers. */
@Composable
fun QrCode(text: String, size: Dp = 200.dp) {
    val matrix by produceState<BitMatrix?>(null, text) {
        value = withContext(Dispatchers.Default) { qrMatrix(text) }
    }
    androidx.compose.animation.Crossfade(matrix, animationSpec = androidx.compose.animation.core.tween(400, easing = SocialEasing), label = "qr") { m ->
        if (m == null) QrPlaceholder(size)
        else Canvas(Modifier.size(size).background(Color.White).padding(10.dp)) {
            val cell = this.size.width / m.width
            for (x in 0 until m.width) for (y in 0 until m.height) {
                if (m[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

/** The code's cells for [text]; null when it cannot be made. */
internal fun qrMatrix(text: String): BitMatrix? =
    runCatching { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }.getOrNull()
