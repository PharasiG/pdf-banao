package io.github.zav.pdfbanao.core.image

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** "Make photo smaller" (decision 037) with real photos from `androidTest/assets`. */
@RunWith(AndroidJUnit4::class)
class PhotoShrinkerTest {
    private val photos = TestPhotos()
    private val shrinker =
        PhotoShrinker(ImageProcessor(InstrumentationRegistry.getInstrumentation().targetContext))

    private fun ShrinkResult.fits() = this as ShrinkResult.Fits

    @Test
    fun aPhotoBecomesAJpegUnderTheSize() {
        val photo = PageSource(photos.sample("photo_portrait.jpg"))

        listOf(10_000L, 20_000L, 50_000L).forEach { maxBytes ->
            val made = shrinker.shrink(photo, maxBytes).fits()

            assertTrue("$maxBytes: ${made.jpeg.size}", made.jpeg.size <= maxBytes)
            val decoded = BitmapFactory.decodeByteArray(made.jpeg, 0, made.jpeg.size)
            assertEquals(made.width, decoded.width)
            assertEquals(made.height, decoded.height)
            // The photo keeps its upright shape.
            assertTrue(made.height > made.width)
            decoded.recycle()
        }
    }

    @Test
    fun aBiggerLimitKeepsMorePixels() {
        val photo = PageSource(photos.sample("photo_landscape.jpg"))

        val small = shrinker.shrink(photo, 10_000).fits()
        val big = shrinker.shrink(photo, 200_000).fits()

        assertTrue(big.width >= small.width)
    }

    @Test
    fun anExactSizeIsCutFromTheMiddleAtExactlyThatSize() {
        val photo = PageSource(photos.sample("photo_landscape.jpg"))

        val made = shrinker.shrink(photo, 50_000, exactWidth = 200, exactHeight = 230).fits()

        assertEquals(200, made.width)
        assertEquals(230, made.height)
        assertTrue(made.jpeg.size <= 50_000)
    }

    @Test
    fun aSizeInCmSaysItsDotsPerInch() {
        val photo = PageSource(photos.sample("photo_portrait.jpg"))

        val jpeg = shrinker.shrink(photo, 50_000, 413, 531, dotsPerInch = 300).fits().jpeg

        // JFIF: units 1 (dots per inch), then 300 across and down.
        assertEquals(1, jpeg[13].toInt())
        assertEquals(300, (jpeg[14].toInt() and 0xFF shl 8) or (jpeg[15].toInt() and 0xFF))
        assertEquals(300, (jpeg[16].toInt() and 0xFF shl 8) or (jpeg[17].toInt() and 0xFF))
    }

    @Test
    fun aSignatureOnWhitePaperGetsSmallEasily() {
        val photo =
            PageSource(photos.sample("photo_document.jpg"), filter = PageFilter.BlackAndWhite)

        val made = shrinker.shrink(photo, 10_000).fits()

        assertTrue(made.jpeg.size <= 10_000)
    }

    @Test
    fun aSizeThatCantBeReachedSaysTheSmallestPossible() {
        val photo = PageSource(photos.sample("photo_portrait.jpg"))

        val result = shrinker.shrink(photo, 200, exactWidth = 1000, exactHeight = 1000)

        assertTrue(result is ShrinkResult.TooBig)
        assertTrue((result as ShrinkResult.TooBig).smallestBytes > 200)
    }
}
