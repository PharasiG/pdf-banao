package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.Quality
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The ID card page (PRD F8). "Printing at 100% gives cards about real size" is checked by drawing
 * the page the way a printer would and measuring the cards in millimetres.
 */
@RunWith(AndroidJUnit4::class)
class IdCardPdfTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val creator = PdfBoxCreator(context, ImageProcessor(context))
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "id-card-test")
    private val workFolder = File(testFolder, "work")
    private val output = File(testFolder, "id-card.pdf")

    @Before
    fun setUp() {
        workFolder.mkdirs()
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    private fun cardPhoto(
        name: String,
        color: Int,
        width: Int = 856,
        height: Int = 540,
    ) = PageSource(photos.write(name, solid(color, width, height)))

    @Test
    fun printedAt100PercentTheSidesAreTheCardsRealSize() {
        create(
            IdCard(
                front = cardPhoto("front.jpg", Color.RED),
                back = cardPhoto("back.jpg", Color.BLUE),
            ),
        )

        assertEquals(1, pageCount())
        val (width, height) = pageSize()
        assertEquals(PageSize.A4.shortSidePoints, width, 0.01f)
        assertEquals(PageSize.A4.longSidePoints, height, 0.01f)
        val page = renderPage()
        val front = page.boundsOf(Color.RED)
        val back = page.boundsOf(Color.BLUE)
        assertEquals(85.6f, front.width().toMm(), MM_DELTA)
        assertEquals(54f, front.height().toMm(), MM_DELTA)
        assertEquals(85.6f, back.width().toMm(), MM_DELTA)
        assertEquals(54f, back.height().toMm(), MM_DELTA)
        // The front is above the back, 20 mm apart, and both are in the middle across.
        assertEquals(20f, (back.top - front.bottom).toMm(), MM_DELTA)
        assertEquals(page.width / 2f, front.exactCenterX(), 2f)
        assertEquals(page.width / 2f, back.exactCenterX(), 2f)
    }

    @Test
    fun makeBiggerFillsThePageWidthInsideTheMargin() {
        val card = IdCard(
            front = cardPhoto("front.jpg", Color.RED),
            back = cardPhoto("back.jpg", Color.BLUE),
            makeBigger = true,
        )

        create(card)

        val page = renderPage()
        val front = page.boundsOf(Color.RED)
        val back = page.boundsOf(Color.BLUE)
        // A4 is 210 mm wide; 15 mm stays free on each side.
        assertEquals(180f, front.width().toMm(), MM_DELTA)
        assertEquals(180f, back.width().toMm(), MM_DELTA)
        assertEquals(180f * 54f / 85.6f, front.height().toMm(), MM_DELTA)
        assertTrue(front.bottom < back.top)
        assertTrue(back.bottom < page.height)
    }

    @Test
    fun onlyTheFrontIsInTheMiddleOfThePage() {
        create(IdCard(front = cardPhoto("front.jpg", Color.RED)))

        val page = renderPage()
        val front = page.boundsOf(Color.RED)
        assertEquals(85.6f, front.width().toMm(), MM_DELTA)
        assertEquals(page.height / 2f, front.exactCenterY(), 2f)
        assertEquals(1, imageSizes().size)
    }

    @Test
    fun anUprightCardStaysUpright() {
        create(IdCard(front = cardPhoto("upright.jpg", Color.RED, width = 540, height = 856)))

        val front = renderPage().boundsOf(Color.RED)
        assertEquals(54f, front.width().toMm(), MM_DELTA)
        assertEquals(85.6f, front.height().toMm(), MM_DELTA)
    }

    @Test
    fun eachSideHasOnlyThePixelsItsPrintedSizeNeeds() {
        // A big camera photo of the card: at Medium (200 DPI), 85.6 × 54 mm is 674 × 425 pixels.
        val big = cardPhoto("big.jpg", Color.RED, width = 4000, height = 2523)

        create(IdCard(front = big, back = big), quality = Quality.Medium)

        assertEquals(listOf(674 to 425, 674 to 425), imageSizes())
    }

    @Test
    fun progressCountsTheSides() {
        val progress = mutableListOf<JobProgress>()

        create(
            IdCard(
                front = cardPhoto("front.jpg", Color.RED),
                back = cardPhoto("back.jpg", Color.BLUE),
            ),
            onProgress = { progress += it },
        )

        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    private fun create(
        card: IdCard,
        quality: Quality = Quality.Medium,
        onProgress: (JobProgress) -> Unit = {},
    ) = runBlocking {
        output.outputStream().buffered().use {
            creator.createIdCard(card, it, workFolder, quality.encoding, onProgress)
        }
    }

    private fun solid(
        color: Int,
        width: Int,
        height: Int,
    ): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        eraseColor(color)
    }

    private fun pageCount(): Int = PDDocument.load(output).use { it.numberOfPages }

    private fun pageSize(): Pair<Float, Float> = PDDocument.load(output).use { document ->
        val box = document.getPage(0).mediaBox
        box.width to box.height
    }

    private fun imageSizes(): List<Pair<Int, Int>> = PDDocument.load(output).use { document ->
        val resources = document.getPage(0).resources
        resources.xObjectNames.map { name ->
            val image = resources.getXObject(name) as PDImageXObject
            image.width to image.height
        }
    }

    /** Draws the page like a printer at 144 DPI ([PIXELS_PER_POINT]), on white paper. */
    private fun renderPage(): Bitmap =
        ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(
                        page.width * PIXELS_PER_POINT,
                        page.height * PIXELS_PER_POINT,
                        Bitmap.Config.ARGB_8888,
                    )
                    bitmap.eraseColor(Color.WHITE)
                    val scale = Matrix().apply {
                        setScale(PIXELS_PER_POINT.toFloat(), PIXELS_PER_POINT.toFloat())
                    }
                    page.render(bitmap, null, scale, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                    bitmap
                }
            }
        }

    /** The smallest rectangle around the pixels of about [color]. */
    private fun Bitmap.boundsOf(color: Int): Rect {
        val bounds = Rect(width, height, 0, 0)
        val row = IntArray(width)
        for (y in 0 until height) {
            getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                if (isNear(color, row[x])) {
                    bounds.left = minOf(bounds.left, x)
                    bounds.top = minOf(bounds.top, y)
                    bounds.right = maxOf(bounds.right, x + 1)
                    bounds.bottom = maxOf(bounds.bottom, y + 1)
                }
            }
        }
        return bounds
    }

    private fun isNear(
        expected: Int,
        actual: Int,
    ): Boolean = listOf(
        Color.red(expected) - Color.red(actual),
        Color.green(expected) - Color.green(actual),
        Color.blue(expected) - Color.blue(actual),
    ).all { kotlin.math.abs(it) <= COLOR_TOLERANCE }

    private fun Int.toMm(): Float = this / PIXELS_PER_POINT.toFloat() / 72f * 25.4f

    private companion object {
        const val PIXELS_PER_POINT = 2
        const val COLOR_TOLERANCE = 40

        /** Half a millimetre: well under what anyone sees on a printed card. */
        const val MM_DELTA = 0.5f
    }
}
