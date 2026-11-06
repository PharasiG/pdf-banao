package io.github.zav.pdfbanao.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageSourceTest {
    private val photo = "content://photo/1"

    @Test
    fun aNewPageIsTheWholeUntouchedPhoto() {
        val page = PageSource(photo)

        assertEquals(0, page.rotation)
        assertNull(page.crop)
        assertEquals(PageFilter.Original, page.filter)
    }

    @Test
    fun turningRightGoesAllTheWayRound() {
        val turns = generateSequence(PageSource(photo)) { it.turnedRight() }
            .take(5)
            .map { it.rotation }
            .toList()

        assertEquals(listOf(0, 90, 180, 270, 0), turns)
    }

    @Test
    fun onlyQuarterTurnsAreAllowed() {
        val result = runCatching { PageSource(photo, rotation = 45) }

        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun theCropTurnsWithThePage() {
        // The top-left quarter of a page is its top-right quarter after a quarter turn right.
        val page = PageSource(photo, crop = CropRect(0f, 0f, 0.5f, 0.5f))

        assertEquals(CropRect(0.5f, 0f, 1f, 0.5f), page.turnedRight().crop)
    }

    @Test
    fun fourTurnsBringTheCropBack() {
        val crop = CropRect(0.1f, 0.2f, 0.7f, 0.9f)

        val turned = crop.turnedRight().turnedRight().turnedRight().turnedRight()

        assertEquals(crop.left, turned.left, 1e-6f)
        assertEquals(crop.top, turned.top, 1e-6f)
        assertEquals(crop.right, turned.right, 1e-6f)
        assertEquals(crop.bottom, turned.bottom, 1e-6f)
    }

    @Test
    fun turningKeepsTheCropsSizeButSwapsItsSides() {
        val crop = CropRect(0.1f, 0.2f, 0.4f, 0.9f)

        val turned = crop.turnedRight()

        assertEquals(crop.width, turned.height, 1e-6f)
        assertEquals(crop.height, turned.width, 1e-6f)
    }

    @Test
    fun theWholePictureIsNoCrop() {
        assertTrue(CropRect(0f, 0f, 1f, 1f).isWhole)
        assertFalse(CropRect(0f, 0f, 0.9f, 1f).isWhole)
    }

    @Test
    fun aCropMustBeInsideThePictureAndNotEmpty() {
        assertTrue(runCatching { CropRect(-0.1f, 0f, 1f, 1f) }.isFailure)
        assertTrue(runCatching { CropRect(0.5f, 0f, 0.5f, 1f) }.isFailure)
        assertTrue(runCatching { CropRect(0f, 0.6f, 1f, 0.4f) }.isFailure)
    }
}
