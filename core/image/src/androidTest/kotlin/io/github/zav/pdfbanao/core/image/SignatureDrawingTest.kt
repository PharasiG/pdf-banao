package io.github.zav.pdfbanao.core.image

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.model.SignatureStroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A signature drawn with a finger becomes a see-through picture of the ink (decision 038). */
@RunWith(AndroidJUnit4::class)
class SignatureDrawingTest {
    @Test
    fun theInkIsCutOutWithASmallMarginOnAClearBackground() {
        // A line from (100, 100) to (300, 150) on a big pad, 10 pixels wide.
        val bitmap = SignatureDrawing.draw(
            listOf(SignatureStroke(listOf(100f, 100f, 300f, 150f))),
            inkWidth = 10f,
        )!!

        // 200 × 50 of ink, plus a margin of twice the ink's width on each side.
        assertEquals(240, bitmap.width)
        assertEquals(90, bitmap.height)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(2, bitmap.height - 2))
        val middle = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
        assertEquals(SignatureDrawing.INK_COLOR, middle)
        bitmap.recycle()
    }

    @Test
    fun aTapIsADot() {
        val bitmap = SignatureDrawing.draw(
            listOf(SignatureStroke(listOf(50f, 50f))),
            inkWidth = 8f,
        )!!

        assertEquals(
            SignatureDrawing.INK_COLOR,
            bitmap.getPixel(bitmap.width / 2, bitmap.height / 2),
        )
        bitmap.recycle()
    }

    @Test
    fun aBigSignatureIsMadeSmaller() {
        val bitmap = SignatureDrawing.draw(
            listOf(SignatureStroke(listOf(0f, 0f, 5000f, 1000f))),
            inkWidth = 10f,
            maxLongSide = 1200,
        )!!

        assertTrue(bitmap.width <= 1200)
        bitmap.recycle()
    }

    @Test
    fun nothingDrawnIsNoPicture() {
        assertNull(SignatureDrawing.draw(emptyList(), inkWidth = 10f))
    }
}
