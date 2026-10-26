package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Every one of the 8 EXIF orientations comes out the right way up, mirrored ones included.
 * Each test makes a picture with four coloured quarters, stores it the way a camera would for that
 * orientation, and checks the quarters after decoding.
 */
@RunWith(Parameterized::class)
class ExifOrientationDecodeTest(
    private val tag: Int,
) {
    private val processor =
        ImageProcessor(InstrumentationRegistry.getInstrumentation().targetContext)
    private val photos = TestPhotos()
    private val bitmaps = mutableListOf<Bitmap>()

    @After
    fun tearDown() {
        bitmaps.forEach(Bitmap::recycle)
        photos.deleteAll()
    }

    @Test
    fun photoIsShownTheRightWayUp() {
        val upright = decode(SizeLimit(longSide = 1000, shortSide = 1000))

        assertEquals(SHOWN_WIDTH to SHOWN_HEIGHT, upright.width to upright.height)
        assertEquals(Quarters.UPRIGHT, Quarters.of(upright))
    }

    @Test
    fun photoIsShownTheRightWayUpWhenMadeSmaller() {
        val upright = decode(SizeLimit(longSide = 60, shortSide = 40))

        assertEquals(60 to 40, upright.width to upright.height)
        assertEquals(Quarters.UPRIGHT, Quarters.of(upright))
    }

    private fun decode(limit: SizeLimit): Bitmap {
        val stored = Quarters.stored(SHOWN_WIDTH, SHOWN_HEIGHT, tag)
        val address = photos.write("quarters_$tag.jpg", stored, orientationTag = tag)
        stored.recycle()
        return processor.decode(address, limit).also { bitmaps += it }
    }

    companion object {
        const val SHOWN_WIDTH = 120
        const val SHOWN_HEIGHT = 80

        @JvmStatic
        @Parameterized.Parameters(name = "EXIF orientation {0}")
        fun tags(): List<Int> = (1..8).toList()
    }
}
