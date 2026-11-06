package io.github.zav.pdfbanao.core.image

import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PagePlanTest {
    private val photo = "content://photo/1"
    private val stored = PixelSize(4000, 3000)

    // A4 at Medium quality (decision 005).
    private val medium = SizeLimit(longSide = 2339, shortSide = 1654)

    private fun plan(
        page: PageSource = PageSource(photo),
        orientation: ExifOrientation = ExifOrientation.NORMAL,
        limit: SizeLimit? = medium,
    ) = PagePlan.of(stored, orientation, page, limit)

    @Test
    fun untouchedPhotoIsOnlyMadeSmaller() {
        val plan = plan()

        assertTrue(plan.keepsPhotoAsIs)
        assertEquals(0, plan.turn)
        assertEquals(PixelSize(2205, 1654), plan.outputSize)
        assertEquals(1, plan.sampleSize)
    }

    @Test
    fun theUsersTurnAddsToTheExifTurn() {
        val plan = plan(PageSource(photo, rotation = 180), ExifOrientation.ROTATE_90)

        assertEquals(270, plan.turn)
        assertFalse(plan.keepsPhotoAsIs)
    }

    @Test
    fun aQuarterTurnSwapsWidthAndHeight() {
        val plan = plan(PageSource(photo, rotation = 90))

        assertEquals(PixelSize(3000, 4000), plan.turnedSize)
        assertEquals(PixelSize(1654, 2205), plan.outputSize)
    }

    @Test
    fun twoQuarterTurnsMakeAWholeTurn() {
        val plan = plan(PageSource(photo, rotation = 270), ExifOrientation.ROTATE_90)

        assertEquals(0, plan.turn)
        assertTrue(plan.keepsPhotoAsIs)
    }

    @Test
    fun mirroredExifValuesStayMirrored() {
        assertTrue(plan(orientation = ExifOrientation.TRANSPOSE).mirrored)
        assertFalse(plan(orientation = ExifOrientation.ROTATE_90).mirrored)
    }

    @Test
    fun theKeptPartIsTheCropOfTheTurnedPhoto() {
        // The left half of the turned (portrait, 3000 × 4000) photo.
        val page = PageSource(photo, rotation = 90, crop = CropRect(0f, 0f, 0.5f, 1f))

        val plan = plan(page, limit = null)

        assertEquals(PixelSize(1500, 4000), plan.outputSize)
    }

    @Test
    fun aCroppedPhotoIsReadWithMorePixels() {
        // A quarter of the photo, 1000 × 750, needs the photo at full size to stay sharp.
        val page = PageSource(photo, crop = CropRect(0f, 0f, 0.25f, 0.25f))

        val plan = plan(page)

        assertEquals(PixelSize(1000, 750), plan.outputSize)
        assertEquals(1, plan.sampleSize)
    }

    @Test
    fun anUncroppedSmallPageReadsThePhotoAtReducedSize() {
        val small = SizeLimit(longSide = 1000, shortSide = 750)

        assertEquals(4, plan(limit = small).sampleSize)
    }

    @Test
    fun aCropOfTheWholePhotoIsNoCrop() {
        val plan = plan(PageSource(photo, crop = CropRect(0f, 0f, 1f, 1f)))

        assertTrue(plan.keepsPhotoAsIs)
        assertEquals(CropRect(0f, 0f, 1f, 1f), plan.crop)
    }
}
