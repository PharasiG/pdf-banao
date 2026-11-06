package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The user's changes to a page (PRD F3): turn, crop and filter, on real decoded photos. Uses the
 * four-colour test pictures ([Quarters]): red, green on top, blue, yellow below.
 */
@RunWith(AndroidJUnit4::class)
class PageLookTest {
    private val processor =
        ImageProcessor(InstrumentationRegistry.getInstrumentation().targetContext)
    private val photos = TestPhotos()
    private val bitmaps = mutableListOf<Bitmap>()
    private val big = SizeLimit(longSide = 4000, shortSide = 4000)

    @After
    fun tearDown() {
        bitmaps.forEach(Bitmap::recycle)
        photos.deleteAll()
    }

    /** An upright 400 × 300 quarters photo, stored with the EXIF orientation [tag]. */
    private fun quarters(tag: Int = ExifInterface.ORIENTATION_NORMAL): String {
        val stored = Quarters.stored(shownWidth = 400, shownHeight = 300, tag = tag)
        return photos.write("quarters-$tag.jpg", stored, orientationTag = tag)
            .also { stored.recycle() }
    }

    private fun decode(
        page: PageSource,
        limit: SizeLimit = big,
    ) = processor.decode(page, limit).also { bitmaps += it }

    private fun assertSize(
        width: Int,
        height: Int,
        bitmap: Bitmap,
    ) = assertEquals("size", "$width × $height", "${bitmap.width} × ${bitmap.height}")

    @Test
    fun turningRightMovesTheTopLeftQuarterToTheTopRight() {
        val page = decode(PageSource(quarters(), rotation = 90))

        assertSize(300, 400, page)
        assertEquals(listOf("blue", "red", "yellow", "green"), Quarters.of(page))
    }

    @Test
    fun turningUpsideDown() {
        val page = decode(PageSource(quarters(), rotation = 180))

        assertSize(400, 300, page)
        assertEquals(listOf("yellow", "blue", "green", "red"), Quarters.of(page))
    }

    @Test
    fun theUsersTurnComesAfterTheExifTurn() {
        // Stored sideways (EXIF 6), shown upright, then turned right by the user.
        val page = decode(PageSource(quarters(ExifInterface.ORIENTATION_ROTATE_90), rotation = 90))

        assertSize(300, 400, page)
        assertEquals(listOf("blue", "red", "yellow", "green"), Quarters.of(page))
    }

    @Test
    fun cropKeepsOnlyThatPart() {
        val page = decode(PageSource(quarters(), crop = CropRect(0f, 0f, 0.5f, 0.5f)))

        assertSize(200, 150, page)
        assertEquals(List(4) { "red" }, Quarters.of(page))
    }

    @Test
    fun cropIsOfTheTurnedPage() {
        // After a right turn, the top-left quarter is blue.
        val page = decode(
            PageSource(quarters(), rotation = 90, crop = CropRect(0f, 0f, 0.5f, 0.5f)),
        )

        assertSize(150, 200, page)
        assertEquals(List(4) { "blue" }, Quarters.of(page))
    }

    @Test
    fun theKeptPartIsMadeSmallerToFitThePage() {
        val page = decode(
            PageSource(quarters(), crop = CropRect(0.5f, 0.5f, 1f, 1f)),
            limit = SizeLimit(longSide = 100, shortSide = 75),
        )

        assertSize(100, 75, page)
        assertEquals(List(4) { "yellow" }, Quarters.of(page))
    }

    @Test
    fun aSmallCropOfABigPhotoStaysSharp() {
        // A 12 MP photo; its top-left quarter is 2000 × 1500, which fits a Medium page as it is.
        val stored = Quarters.stored(shownWidth = 4000, shownHeight = 3000, tag = 1)
        val address = photos.write("big.jpg", stored).also { stored.recycle() }

        val page = decode(
            PageSource(address, crop = CropRect(0f, 0f, 0.5f, 0.5f)),
            limit = SizeLimit(longSide = 2339, shortSide = 1654),
        )

        assertSize(2000, 1500, page)
    }

    @Test
    fun greyHasNoColour() {
        val page = decode(PageSource(quarters(), filter = PageFilter.Grey))

        for (point in listOf(100 to 75, 300 to 75, 100 to 225, 300 to 225)) {
            val pixel = page.getPixel(point.first, point.second)
            assertEquals(Color.red(pixel), Color.green(pixel))
            assertEquals(Color.green(pixel), Color.blue(pixel))
        }
    }

    @Test
    fun blackAndWhiteHasOnlyBlackAndWhite() {
        val page = decode(PageSource(photos.sample("photo_document.jpg"), filter = BW))

        val pixels = IntArray(page.width * page.height)
        page.getPixels(pixels, 0, page.width, 0, 0, page.width, page.height)
        assertEquals(setOf(Color.BLACK, Color.WHITE), pixels.toSet())
        // A page of text is mostly paper.
        val whiteShare = pixels.count { it == Color.WHITE }.toDouble() / pixels.size
        assertTrue("white share $whiteShare", whiteShare > 0.6)
    }

    @Test
    fun smallPicturesOnScreenGetTheSameLook() {
        val upright = Quarters.stored(shownWidth = 80, shownHeight = 60, tag = 1).also {
            bitmaps +=
                it
        }

        val look = PageLook.applyTo(
            upright,
            PageSource("content://not/read", rotation = 90, crop = CropRect(0f, 0f, 0.5f, 1f)),
        ).also { bitmaps += it }

        // Turned right, the page is blue, red / yellow, green, 60 × 80. Its left half is the
        // blue and yellow column, 30 × 80.
        assertSize(30, 80, look)
        assertEquals(listOf("blue", "blue", "yellow", "yellow"), Quarters.of(look))
        assertFalse("Coil still uses the picture it gave", upright.isRecycled)
    }

    private companion object {
        val BW = PageFilter.BlackAndWhite
    }
}
