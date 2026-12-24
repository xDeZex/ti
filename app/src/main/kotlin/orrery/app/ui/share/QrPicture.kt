package orrery.app.ui.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.nayuki.qrcodegen.QrCode

/** The light margin a scanner needs around the symbol, in modules. */
private const val QUIET = 4

/** On a tablet; a phone's width holds less. */
private val LargestSide = 440.dp

/** What the window keeps for other things, so that the whole symbol can be in sight on a phone on its side. */
private val Around = 112.dp

/**
 * [text] as a QR code. Black on white in every theme: many scanners read nothing else. The modules are whole pixels, so
 * that no edge between them is blurred.
 */
@Composable
internal fun QrPicture(text: String, description: String) {
    val symbol = remember(text) { QrCode.encodeText(text, QrCode.Ecc.MEDIUM) }
    val window = LocalWindowInfo.current.containerDpSize
    val side = minOf(LargestSide, window.height - Around)
    val square = Modifier.fillMaxWidth().wrapContentWidth().widthIn(max = side).aspectRatio(1f)
    Canvas(square.semantics { contentDescription = description }) {
        drawRect(Color.White)
        val across = symbol.size + 2 * QUIET
        val module = (size.minDimension / across).toInt()
        val margin = ((size.minDimension - module * symbol.size) / 2).toInt()
        for (y in 0 until symbol.size) {
            for (x in 0 until symbol.size) {
                if (!symbol.getModule(x, y)) continue
                val at = Offset((margin + x * module).toFloat(), (margin + y * module).toFloat())
                drawRect(Color.Black, at, Size(module.toFloat(), module.toFloat()))
            }
        }
    }
}
