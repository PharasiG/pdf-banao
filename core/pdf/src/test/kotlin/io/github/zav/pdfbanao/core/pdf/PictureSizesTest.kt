package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureSizesTest {
    @Test
    fun aPictureNeedsAtMostTheWholePageAtTheDpi() {
        // A4 at 150 DPI.
        assertEquals(
            SizeLimit(longSide = 1754, shortSide = 1240),
            pictureLimit(595.28f, 841.89f, 150),
        )
        // A landscape page: the same sides.
        assertEquals(
            SizeLimit(longSide = 1754, shortSide = 1240),
            pictureLimit(841.89f, 595.28f, 150),
        )
    }

    @Test
    fun veryBigPagesAreLimitedSoThePictureFitsInMemory() {
        // A0 (841 × 1189 mm) at 300 DPI would be 140 million pixels.
        val limit = pictureLimit(2383.94f, 3370.39f, 300)

        assertTrue(limit.longSide.toDouble() * limit.shortSide <= MAX_PICTURE_PIXELS)
        // Still the page's shape.
        assertEquals(3370.39f / 2383.94f, limit.longSide.toFloat() / limit.shortSide, 0.01f)
    }

    @Test
    fun aPageIsRedrawnAtTheDpiInItsOwnShape() {
        assertEquals(PixelSize(width = 1240, height = 1754), redrawSize(595.28f, 841.89f, 150))
        assertEquals(PixelSize(width = 1754, height = 1240), redrawSize(841.89f, 595.28f, 150))
        val poster = redrawSize(2383.94f, 3370.39f, 150)
        assertTrue(poster.width.toDouble() * poster.height <= MAX_PICTURE_PIXELS)
    }

    @Test
    fun aPictureShrinksOnlyIfItIsBiggerThanTheLimit() {
        val limit = SizeLimit(longSide = 2000, shortSide = 1000)

        assertEquals(1f, scaleToFit(1500, 800, limit))
        assertEquals(0.5f, scaleToFit(4000, 1500, limit))
        // Its short side is too long: 3000 × 2000 → 1500 × 1000.
        assertEquals(0.5f, scaleToFit(2000, 3000, limit))
    }

    @Test
    fun jpegsAreReadAtThePowerOfTwoThatIsStillBigEnough() {
        assertEquals(1, jpegSampleSize(1f))
        assertEquals(1, jpegSampleSize(0.6f))
        assertEquals(2, jpegSampleSize(0.5f))
        assertEquals(2, jpegSampleSize(0.3f))
        assertEquals(4, jpegSampleSize(0.25f))
        assertEquals(8, jpegSampleSize(0.1f))
    }

    @Test
    fun otherPicturesAverageWholeBlocksThatStillLeaveEnoughPixels() {
        assertEquals(1, averagingStep(1f))
        assertEquals(1, averagingStep(0.6f))
        assertEquals(3, averagingStep(0.3f))
        assertEquals(10, averagingStep(0.1f))
    }

    @Test
    fun scaledSizesAreAtLeastOnePixel() {
        assertEquals(PixelSize(width = 50, height = 1), scaled(100, 1, 0.5f))
    }
}
