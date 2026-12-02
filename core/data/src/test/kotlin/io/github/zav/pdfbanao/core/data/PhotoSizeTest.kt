package io.github.zav.pdfbanao.core.data

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The exact sizes forms ask for (decision 037). */
class PhotoSizeTest {
    @Test
    fun pixelsStayPixels() {
        val size = PhotoSize(200f, 230f, PhotoSizeUnit.Pixels)

        assertEquals(200, size.widthPx)
        assertEquals(230, size.heightPx)
        assertTrue(size.isValid)
    }

    @Test
    fun centimetresBecomePixelsAt300DotsPerInch() {
        val size = PhotoSize(3.5f, 4.5f, PhotoSizeUnit.Centimetres)

        assertEquals(413, size.widthPx)
        assertEquals(531, size.heightPx)
    }

    @Test
    fun nothingOrTooMuchIsNotASize() {
        assertFalse(PhotoSize(0f, 230f, PhotoSizeUnit.Pixels).isValid)
        assertFalse(PhotoSize(200f, 9_000f, PhotoSizeUnit.Pixels).isValid)
        assertFalse(PhotoSize(0.001f, 4f, PhotoSizeUnit.Centimetres).isValid)
    }

    @Test
    fun aPhotoGetsADatedName() {
        assertEquals(
            "Photo_02-Dec-2026_09-05",
            PdfNames.defaultPhotoName(LocalDateTime.of(2026, 12, 2, 9, 5)),
        )
    }
}
