package io.github.zav.pdfbanao.core.ui.photo

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The crop screen's frame and a page's look on screen (moved from `:feature:create`, task 5b.6). */
class PageLookTest {
    // The crop screen's frame, in pixels of its picture, as fractions

    @Test
    fun theFrameBecomesFractions() {
        val crop = cropOf(Rect(100f, 50f, 300f, 150f), IntSize(400, 200))

        assertEquals(CropRect(0.25f, 0.25f, 0.75f, 0.75f), crop)
    }

    @Test
    fun aFrameAroundTheWholePictureIsNoCrop() {
        assertNull(cropOf(Rect(0f, 0f, 400f, 200f), IntSize(400, 200)))
    }

    @Test
    fun aFrameJustOutsideThePictureIsKeptInside() {
        val crop = cropOf(Rect(-2f, 50f, 403f, 150f), IntSize(400, 200))

        assertEquals(CropRect(0f, 0.25f, 1f, 0.75f), crop)
    }

    @Test
    fun aTinyFrameIsASlipOfTheFinger() {
        assertNull(cropOf(Rect(100f, 100f, 101f, 101f), IntSize(400, 200)))
    }

    @Test
    fun theFrameStartsAtThePagesCrop() {
        val size = IntSize(400, 200)

        assertEquals(Rect(0f, 0f, 400f, 200f), regionOf(null, size))
        assertEquals(
            Rect(100f, 50f, 300f, 150f),
            regionOf(CropRect(0.25f, 0.25f, 0.75f, 0.75f), size),
        )
    }

    @Test
    fun anUntouchedPageNeedsNoTransformation() {
        assertTrue(pageLookOf(PageSource("content://photo/1")).isEmpty())
        assertEquals(1, pageLookOf(PageSource("content://photo/1", rotation = 90)).size)
        assertEquals(1, pageLookOf(PageSource("content://photo/1", filter = PageFilter.Grey)).size)
    }
}
