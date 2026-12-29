package io.github.derlocke_ng.kiwi.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import io.github.derlocke_ng.kiwi.core.AgeKey
import io.github.derlocke_ng.kiwi.core.Recovery
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A recovery key's paper: what is printed is read back whole, on a big sheet and on a small one. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecoveryPaperTest {
    private val words = PaperWords("Kiwi recovery key", "What it opens.", "Where to keep it.", "Who can open it.", "Printed on 29 December 2026", "Network:", "An older one opens less.")

    /**
     * The code on a sheet of [width] by [height] points, as a camera sees it: one of its pictures, each a little nearer or
     * more turned than the last. The reader stumbles over about one straight picture in 200, whatever the key; of 4000 keys
     * (29 Dec 2026) each one was read from another picture.
     */
    private fun readBack(secret: String, width: Int, height: Int): String {
        for ((dots, turned) in listOf(150f to 0f, 146f to 1.5f, 153f to -2f, 167f to -4f, 190f to -1f)) {
            return try { read(secret, width, height, dots / 72f, turned) } catch (e: ReaderException) { continue }
        }
        throw AssertionError("not read from any picture")
    }

    private fun read(secret: String, width: Int, height: Int, scale: Float, turned: Float): String {
        val sheet = Bitmap.createBitmap((width * scale).toInt(), (height * scale).toInt(), Bitmap.Config.ARGB_8888)
        drawRecoveryPaper(Canvas(sheet).apply { drawColor(android.graphics.Color.WHITE); rotate(turned, sheet.width / 2f, sheet.height / 2f); scale(scale, scale) }, width.toFloat(), height.toFloat(), secret, words)
        val dots = IntArray(sheet.width * sheet.height).also { sheet.getPixels(it, 0, sheet.width, 0, 0, sheet.width, sheet.height) }
        val seen = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(sheet.width, sheet.height, dots)))
        return QRCodeReader().decode(seen, mapOf(DecodeHintType.TRY_HARDER to true)).text
    }

    @Test
    fun whatIsPrintedIsReadBack() {
        for (key in listOf(AgeKey.new().secret, AgeKey.new(true).secret)) {
            // A4, and a photo printer's 10 by 15 cm
            assertEquals(key, Recovery.scanned(readBack(key, 595, 842)))
            assertEquals(key, Recovery.scanned(readBack(key, 283, 425)))
        }
    }
}
