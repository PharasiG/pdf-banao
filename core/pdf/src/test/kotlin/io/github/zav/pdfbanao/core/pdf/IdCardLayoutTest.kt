package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.Quality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Where an ID card's sides go on the A4 page (PRD F8). */
class IdCardLayoutTest {
    private val card = ID_CARD_LONG_SIDE_MM / ID_CARD_SHORT_SIDE_MM
    private val a4Width = 595.28f
    private val a4Height = 841.89f

    /** 85.6 mm and 54 mm in points. */
    private val cardLong = 85.6f / 25.4f * 72f
    private val cardShort = 54f / 25.4f * 72f
    private val gap = 20f / 25.4f * 72f
    private val biggerMargin = 15f / 25.4f * 72f

    private fun assertNear(
        expected: Float,
        actual: Float,
    ) = assertEquals(expected, actual, 0.01f)

    @Test
    fun theSidesAreAtTheCardsRealSizeOnA4() {
        val layout = layoutIdCard(listOf(card, card), makeBigger = false)

        assertNear(a4Width, layout.pageWidth)
        assertNear(a4Height, layout.pageHeight)
        layout.sides.forEach {
            // 85.6 × 54 mm is 242.65 × 153.07 points.
            assertNear(242.65f, it.width)
            assertNear(153.07f, it.height)
        }
    }

    @Test
    fun theFrontIsAboveTheBackAndBothAreCentred() {
        val (front, back) = layoutIdCard(listOf(card, card), makeBigger = false).sides

        val top = (a4Height - (2 * cardShort + gap)) / 2
        assertNear(top, front.top)
        assertNear(top + cardShort + gap, back.top)
        assertNear((a4Width - cardLong) / 2, front.left)
        assertNear(front.left, back.left)
    }

    @Test
    fun aPhotoOfAnotherShapeFitsInsideTheCardKeepingItsShape() {
        val (wide, narrow) = layoutIdCard(listOf(2f, 1.2f), makeBigger = false).sides

        assertNear(cardLong, wide.width)
        assertNear(cardLong / 2, wide.height)
        assertNear(cardShort, narrow.height)
        assertNear(cardShort * 1.2f, narrow.width)
        // Each one is centred in its frame.
        val top = (a4Height - (2 * cardShort + gap)) / 2
        assertNear(top + (cardShort - cardLong / 2) / 2, wide.top)
        assertNear((a4Width - cardShort * 1.2f) / 2, narrow.left)
    }

    @Test
    fun aTallPhotoIsAnUprightCard() {
        val upright = layoutIdCard(listOf(1 / card), makeBigger = false).sides.single()

        assertNear(cardShort, upright.width)
        assertNear(cardLong, upright.height)
    }

    @Test
    fun onlyTheFrontIsInTheMiddleOfThePage() {
        val front = layoutIdCard(listOf(card), makeBigger = false).sides.single()

        assertNear((a4Height - cardShort) / 2, front.top)
        assertNear((a4Width - cardLong) / 2, front.left)
    }

    @Test
    fun makeBiggerFillsTheWidthInsideTheMargin() {
        val layout = layoutIdCard(listOf(card, card), makeBigger = true)

        layout.sides.forEach {
            assertNear(a4Width - 2 * biggerMargin, it.width)
            assertNear(biggerMargin, it.left)
        }
        // About twice the real size, and still with the gap and inside the page.
        assertTrue(layout.sides[0].width / cardLong > 2f)
        val (front, back) = layout.sides
        assertNear(front.top + front.height + gap, back.top)
        assertTrue(front.top >= biggerMargin)
        assertTrue(back.top + back.height <= a4Height - biggerMargin)
    }

    @Test
    fun makeBiggerWithTwoUprightCardsIsAsTallAsFits() {
        val (front, back) = layoutIdCard(listOf(1 / card, 1 / card), makeBigger = true).sides

        val height = (a4Height - 2 * biggerMargin - gap) / 2
        assertNear(height, front.height)
        assertNear(height, back.height)
        assertNear(biggerMargin, front.top)
        assertNear(a4Height - biggerMargin, back.top + back.height)
    }

    @Test
    fun aSideNeedsOnlyThePixelsOfItsPrintedSize() {
        val front = layoutIdCard(listOf(card), makeBigger = false).sides.single()

        // 85.6 mm at 200 DPI is 674 pixels, 54 mm is 425.
        assertEquals(
            SizeLimit(longSide = 674, shortSide = 425),
            front.sizeLimit(Quality.Medium.encoding),
        )
    }
}
