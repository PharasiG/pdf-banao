package io.github.zav.pdfbanao.core.pdf

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The PDF options on real photos (PRD F4): quality and file size, the settings the size-limit
 * search tries, "Same as photo" pages, and the size estimate. The sizes are logged with the tag
 * PdfOptionsTest.
 */
@RunWith(AndroidJUnit4::class)
class PdfOptionsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val imageProcessor = ImageProcessor(context)
    private val creator = PdfBoxCreator(context, imageProcessor)
    private val estimator = SamplePagesEstimator(imageProcessor)
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "pdf-options-test")
    private val workFolder = File(testFolder, "work")

    /**
     * 10 pages, like PRD F4's "10-photo PDF", from 12 MP camera-like photos (the 4 sample photos made
     * big, with a little noise): small photos would keep their size at every quality.
     */
    private val tenPages by lazy {
        val big = SAMPLES.mapIndexed { index, name -> photos.bigCameraPhoto(name, seed = index) }
        List(10) { PageSource(big[it % big.size]) }
    }

    @Before
    fun setUp() {
        workFolder.mkdirs()
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    private fun bytesOf(
        pages: List<PageSource>,
        options: PdfOptions,
        encoding: PageEncoding = options.quality.encoding,
    ): Long {
        val output = File(testFolder, "made.pdf")
        output.outputStream().buffered().use {
            runBlocking { creator.createFromImages(pages, options, it, workFolder, encoding) {} }
        }
        return output.length().also { Log.i(TAG, "$options $encoding: $it bytes") }
    }

    @Test
    fun smallFileIsClearlySmallerThanHigh() {
        // PRD F4: "Small file" makes a 10-photo PDF clearly smaller than "High".
        val high = bytesOf(tenPages, PdfOptions(quality = Quality.High))
        val medium = bytesOf(tenPages, PdfOptions(quality = Quality.Medium))
        val small = bytesOf(tenPages, PdfOptions(quality = Quality.Small))

        assertTrue("High $high > Medium $medium", high > medium)
        assertTrue("Medium $medium > Small $small", medium > small)
        assertTrue("Small $small is less than half of High $high", small * 2 < high)
    }

    @Test
    fun eachSmallerSettingMakesASmallerPdf() {
        // The size-limit search counts on this (decision 011). The steps after Medium:
        val steps = listOf(
            PageEncoding(200, 75),
            PageEncoding(200, 60),
            PageEncoding(150, 60),
            PageEncoding(150, 45),
            PageEncoding(120, 40),
            PageEncoding(100, 35),
            PageEncoding(72, 30),
        )
        val pages = tenPages.take(4)

        val sizes = steps.map { bytesOf(pages, PdfOptions(), it) }

        sizes.zipWithNext().forEachIndexed { index, (before, after) ->
            assertTrue("${steps[index]} $before → ${steps[index + 1]} $after", after < before)
        }
    }

    @Test
    fun sameAsPhotoPagesHaveThePhotosShape() {
        val pages = listOf(PageSource(photos.sample("photo_landscape.jpg")))
        val options = PdfOptions(pageSize = PageSize.SameAsPhoto, margin = Margin.None)

        bytesOf(pages, options)

        val (width, height) = PDDocument.load(File(testFolder, "made.pdf")).use { document ->
            document.pages.single().mediaBox.let { it.width to it.height }
        }
        // The landscape photo is 1100 × 825 pixels: 4 : 3.
        assertEquals(1100f / 825f, width / height, 0.01f)
    }

    @Test
    fun theEstimateIsCloseToTheRealSize() {
        for (quality in Quality.entries) {
            val options = PdfOptions(quality = quality)

            val estimate = runBlocking { estimator.estimate(tenPages, options) }
            val real = bytesOf(tenPages, options)

            val off = abs(estimate - real).toDouble() / real
            Log.i(TAG, "$quality: estimate $estimate, real $real, off by ${(off * 100).toInt()}%")
            assertTrue("$quality: estimate $estimate, real $real", off < 0.25)
        }
    }

    private companion object {
        const val TAG = "PdfOptionsTest"
        val SAMPLES = listOf(
            "photo_portrait.jpg",
            "photo_landscape.jpg",
            "photo_exif_rotate90.jpg",
            "photo_document.jpg",
        )
    }
}
