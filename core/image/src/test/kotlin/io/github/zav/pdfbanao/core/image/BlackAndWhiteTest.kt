package io.github.zav.pdfbanao.core.image

import org.junit.Assert.assertEquals
import org.junit.Test

class BlackAndWhiteTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private fun grey(level: Int) = (0xFF shl 24) or (level shl 16) or (level shl 8) or level

    /** A [width] × [height] page of [paper] brightness with [ink] where [isInk] says. */
    private fun page(
        width: Int,
        height: Int,
        paper: (x: Int, y: Int) -> Int,
        ink: Int = 40,
        isInk: (x: Int, y: Int) -> Boolean,
    ) = IntArray(width * height) { index ->
        val x = index % width
        val y = index / width
        grey(if (isInk(x, y)) ink else paper(x, y))
    }

    @Test
    fun brightnessFollowsTheEye() {
        assertEquals(0, BlackAndWhite.brightness(black))
        assertEquals(255, BlackAndWhite.brightness(white))
        // Green looks much brighter than blue.
        assertEquals(149, BlackAndWhite.brightness(0xFF00FF00.toInt()))
        assertEquals(29, BlackAndWhite.brightness(0xFF0000FF.toInt()))
    }

    @Test
    fun inkBecomesBlackAndPaperWhite() {
        val pixels = page(100, 100, paper = { _, _ -> 220 }) { x, _ -> x in 40..44 }

        BlackAndWhite.apply(pixels, 100, 100)

        assertEquals(black, pixels[50 * 100 + 42])
        assertEquals(white, pixels[50 * 100 + 10])
        assertEquals(white, pixels[50 * 100 + 90])
    }

    @Test
    fun everyPixelIsBlackOrWhite() {
        val pixels = IntArray(64 * 48) { grey(it % 256) }

        BlackAndWhite.apply(pixels, 64, 48)

        assertEquals(setOf(black, white), pixels.toSet())
    }

    @Test
    fun aShadowOnThePaperStaysWhite() {
        // Paper that goes from bright (230) on the left to dark (110) on the right, like a photo
        // with a shadow. With one fixed level, the dark side would turn black.
        val width = 400
        val pixels = page(width, 100, paper = { x, _ -> 230 - x * 120 / width }) { x, _ ->
            x in 300..303
        }

        BlackAndWhite.apply(pixels, width, 100)

        val middleRow = 50 * width
        assertEquals("paper in the shadow", white, pixels[middleRow + 350])
        assertEquals("paper in the light", white, pixels[middleRow + 20])
        // Ink in the shadow (40) is still much darker than the paper around it (about 140).
        assertEquals("ink in the shadow", black, pixels[middleRow + 301])
    }

    @Test
    fun aBlankPageStaysWhite() {
        val pixels = IntArray(80 * 80) { grey(200) }

        BlackAndWhite.apply(pixels, 80, 80)

        assertEquals(setOf(white), pixels.toSet())
    }

    @Test
    fun worksForTinyPictures() {
        val pixels = intArrayOf(grey(30), grey(240), grey(240), grey(240))

        BlackAndWhite.apply(pixels, 2, 2)

        assertEquals(listOf(black, white, white, white), pixels.toList())
    }
}
