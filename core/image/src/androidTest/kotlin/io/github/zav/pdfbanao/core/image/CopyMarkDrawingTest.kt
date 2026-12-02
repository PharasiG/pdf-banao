package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The words written across a copy (decision 039). */
@RunWith(AndroidJUnit4::class)
class CopyMarkDrawingTest {
    private fun Bitmap.inkPixels(): Int {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.count { Color.alpha(it) > 0 }
    }

    @Test
    fun theWordsAreSlantedInkOnAClearBackground() {
        val bitmap = CopyMarkDrawing.draw("For SBI KYC only · 02-12-2026", textSizePx = 60f)

        // Slanted up 30°: the picture is much higher than one line of letters.
        assertTrue(bitmap.height > 60 * 3)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(0, 0))
        assertTrue(bitmap.inkPixels() > 1_000)
        bitmap.recycle()
    }

    @Test
    fun hindiIsDrawnToo() {
        val bitmap = CopyMarkDrawing.draw("केवल SBI KYC के लिए", textSizePx = 60f)

        assertTrue(bitmap.inkPixels() > 1_000)
        bitmap.recycle()
    }

    @Test
    fun longWordsWrapInsteadOfGettingTiny() {
        val short = CopyMarkDrawing.draw("Only for the bank", textSizePx = 60f)
        val long = CopyMarkDrawing.draw(
            "Only for the State Bank of India account opening, Nagpur branch",
            textSizePx = 60f,
        )

        // Wrapped onto more lines: not much wider than a line of about 24 letters.
        assertTrue(long.width < short.width * 3)
        short.recycle()
        long.recycle()
    }
}
