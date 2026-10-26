package io.github.zav.pdfbanao.core.image

import org.junit.Assert.assertThrows
import org.junit.Test

class SizeLimitTest {
    @Test
    fun squareLimitIsAllowed() {
        SizeLimit(longSide = 300, shortSide = 300)
    }

    @Test
    fun shortSideMustBeMoreThanZero() {
        assertThrows(IllegalArgumentException::class.java) {
            SizeLimit(longSide = 100, shortSide = 0)
        }
    }

    @Test
    fun longSideMustNotBeSmallerThanShortSide() {
        // Easy to mix up width and height of a portrait page.
        assertThrows(IllegalArgumentException::class.java) {
            SizeLimit(longSide = 1654, shortSide = 2339)
        }
    }
}
