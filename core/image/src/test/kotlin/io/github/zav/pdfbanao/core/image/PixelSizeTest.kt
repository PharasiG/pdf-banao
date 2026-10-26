package io.github.zav.pdfbanao.core.image

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PixelSizeTest {
    /** A4 at Medium quality, 200 DPI (docs/ARCHITECTURE.md §6). */
    private val medium = SizeLimit(longSide = 2339, shortSide = 1654)

    @Test
    fun photoThatFitsKeepsItsSize() {
        assertEquals(PixelSize(1125, 1500), PixelSize(1125, 1500).fitInside(medium))
    }

    @Test
    fun smallPhotoIsNeverMadeBigger() {
        assertEquals(PixelSize(40, 30), PixelSize(40, 30).fitInside(medium))
    }

    @Test
    fun landscapePhonePhotoShrinksToMedium() {
        // 12 MP, 4:3. The short side is the tighter fit: 1654 / 3000 is smaller than 2339 / 4000.
        assertEquals(PixelSize(2205, 1654), PixelSize(4000, 3000).fitInside(medium))
    }

    @Test
    fun portraitPhonePhotoShrinksToTheSameSizeTurned() {
        assertEquals(PixelSize(1654, 2205), PixelSize(3000, 4000).fitInside(medium))
    }

    @Test
    fun longPhotoIsLimitedByItsLongSide() {
        // A screenshot: the long side is the tighter fit.
        assertEquals(PixelSize(1080, 2339), PixelSize(1080, 2340).fitInside(medium))
        assertEquals(PixelSize(780, 2339), PixelSize(1440, 4320).fitInside(medium))
    }

    @Test
    fun photoWithExactlyTheLimitKeepsItsSize() {
        assertEquals(PixelSize(2339, 1654), PixelSize(2339, 1654).fitInside(medium))
    }

    @Test
    fun shrunkSizeIsNeverOverTheLimitOrZero() {
        val limit = SizeLimit(longSide = 300, shortSide = 200)
        for (width in listOf(1, 7, 199, 201, 333, 1001, 4000, 12_345)) {
            for (height in listOf(1, 3, 250, 999, 3000, 9_999)) {
                val fitted = PixelSize(width, height).fitInside(limit)
                val message = "$width × $height became $fitted"
                assertTrue(message, maxOf(fitted.width, fitted.height) <= limit.longSide)
                assertTrue(message, minOf(fitted.width, fitted.height) <= limit.shortSide)
                assertTrue(message, fitted.width >= 1 && fitted.height >= 1)
            }
        }
    }

    @Test
    fun veryThinPanoramaKeepsAtLeastOnePixel() {
        assertEquals(PixelSize(2339, 1), PixelSize(20_000, 2).fitInside(medium))
    }

    @Test
    fun sampleSizeIsOneWhenPhotoIsLessThanTwiceTheTarget() {
        assertEquals(1, PixelSize(4000, 3000).sampleSizeFor(PixelSize(2205, 1654)))
        assertEquals(1, PixelSize(1125, 1500).sampleSizeFor(PixelSize(1125, 1500)))
    }

    @Test
    fun sampleSizeIsTwoWhenPhotoIsExactlyTwiceTheTarget() {
        assertEquals(2, PixelSize(4000, 3000).sampleSizeFor(PixelSize(2000, 1500)))
    }

    @Test
    fun sampleSizeNeverLeavesFewerPixelsThanTheTarget() {
        // 50 MP photo to Medium: halving once gives 4080 × 3060, twice gives 2040 × 1530 (too small).
        assertEquals(2, PixelSize(8160, 6120).sampleSizeFor(PixelSize(2205, 1654)))
    }

    @Test
    fun sampleSizeIsAPowerOfTwoForTinyTargets() {
        assertEquals(64, PixelSize(4000, 3000).sampleSizeFor(PixelSize(40, 30)))
        assertEquals(4096, PixelSize(4096, 4096).sampleSizeFor(PixelSize(1, 1)))
    }

    @Test
    fun swappedTurnsWidthAndHeight() {
        assertEquals(PixelSize(933, 1400), PixelSize(1400, 933).swapped())
    }

    @Test
    fun sizeMustBeMoreThanZero() {
        assertThrows(IllegalArgumentException::class.java) { PixelSize(0, 10) }
        assertThrows(IllegalArgumentException::class.java) { PixelSize(10, -1) }
    }
}
