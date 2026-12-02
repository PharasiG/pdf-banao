package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PagePlace
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pictures put on a real PDF's pages (decision 038): the page is drawn again with Android's own
 * PDF renderer, and the colours show where the picture landed.
 */
@RunWith(AndroidJUnit4::class)
class PdfStamperTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val stamper = PdfBoxStamper(context)
    private val testFolder = File(context.cacheDir, "pdf-stamper-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val output = File(testFolder, "stamped.pdf")
    private val red = File(testFolder, "red.png")
    private val progress = mutableListOf<JobProgress>()

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
        // Page 1 upright A4, page 2 the same page turned a quarter to the right (it shows sideways).
        PDDocument().use { document ->
            document.addPage(PDPage(PDRectangle.A4))
            document.addPage(PDPage(PDRectangle.A4).apply { rotation = 90 })
            document.save(source)
        }
        val picture = createBitmap(40, 20).apply { eraseColor(Color.RED) }
        red.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        picture.recycle()
    }

    @After
    fun tearDown() {
        testFolder.deleteRecursively()
    }

    private fun stamp(vararg stamps: PageStamp) = runBlocking {
        output.outputStream().use {
            stamper.stamp(
                Uri.fromFile(source).toString(),
                stamps.toList(),
                it,
                workFolder,
            ) { made ->
                progress += made
            }
        }
    }

    /** Page [index] of the stamped PDF as Android shows it, [longSide] pixels wide (or high). */
    private fun drawn(
        index: Int,
        longSide: Float = 200f,
    ): Bitmap = ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { file ->
        PdfRenderer(file).use { renderer ->
            renderer.openPage(index).use { page ->
                val scale = longSide / maxOf(page.width, page.height)
                val bitmap = createBitmap(
                    (page.width * scale).toInt(),
                    (page.height * scale).toInt(),
                )
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    private fun Bitmap.isRedAt(
        xShare: Float,
        yShare: Float,
    ): Boolean {
        val pixel = getPixel((width * xShare).toInt(), (height * yShare).toInt())
        return Color.red(pixel) > 200 && Color.green(pixel) < 80 && Color.blue(pixel) < 80
    }

    @Test
    fun thePictureLandsWhereAskedAndNowhereElse() {
        // The bottom right quarter of the page; the 2 : 1 picture fills its width, in the middle.
        stamp(PageStamp(0, red, PagePlace(left = 0.5f, top = 0.5f, width = 0.5f, height = 0.5f)))

        val page = drawn(0)
        assertTrue(page.isRedAt(0.75f, 0.75f))
        assertTrue(page.isRedAt(0.55f, 0.75f))
        assertTrue("not above the picture", !page.isRedAt(0.75f, 0.55f))
        assertTrue("not elsewhere", !page.isRedAt(0.25f, 0.25f))
        assertTrue("the other page has none", !drawn(1).isRedAt(0.5f, 0.5f))
        assertEquals(listOf(JobProgress(1, 1)), progress)
    }

    @Test
    fun onASidewaysPageItLandsWhereItShows() {
        // The top left of the page as it shows (sideways), not of the page as stored.
        stamp(PageStamp(1, red, PagePlace(left = 0f, top = 0f, width = 0.3f, height = 0.3f)))

        val page = drawn(1)
        assertTrue("shows sideways", page.width > page.height)
        assertTrue(page.isRedAt(0.15f, 0.1f))
        assertTrue(!page.isRedAt(0.85f, 0.9f))
        assertTrue(!page.isRedAt(0.85f, 0.1f))
    }

    @Test
    fun theSamePictureOnEveryPageAndThePagesStay() {
        stamp(
            PageStamp(0, red, PagePlace.middle(0.5f, 0.5f)),
            PageStamp(1, red, PagePlace.middle(0.5f, 0.5f)),
        )

        assertTrue(drawn(0).isRedAt(0.5f, 0.5f))
        assertTrue(drawn(1).isRedAt(0.5f, 0.5f))
        PDDocument.load(output).use { document ->
            assertEquals(2, document.numberOfPages)
            assertEquals(90, document.getPage(1).rotation)
            // One picture, used by both pages.
            val names = document.pages.flatMap { it.resources.xObjectNames.toList() }
            assertEquals(2, names.size)
        }
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun aSeeThroughPictureLetsThePageShow() {
        stamp(PageStamp(0, red, PagePlace.middle(0.5f, 0.5f), opacity = 0.3f))

        val pixel = drawn(0).let { it.getPixel(it.width / 2, it.height / 2) }
        // Light red: the white page shows through.
        assertTrue(Color.red(pixel) > 200)
        assertTrue(Color.green(pixel) in 120..230)
    }

    @Test
    fun theOriginalStaysAsItWas() {
        val before = source.readBytes()

        stamp(PageStamp(0, red, PagePlace.middle(0.5f, 0.5f)))

        assertTrue(before.contentEquals(source.readBytes()))
    }

    // Page numbers (decision 040)

    private fun number(place: PageNumberPlace) = runBlocking {
        output.outputStream().use {
            stamper.numberPages(Uri.fromFile(source).toString(), place, it, workFolder) { made ->
                progress += made
            }
        }
    }

    /** True if the part of [page] from [left] to [right] and [top] to [bottom] has dark ink. */
    private fun Bitmap.hasInkIn(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): Boolean {
        for (x in (width * left).toInt() until (width * right).toInt()) {
            for (y in (height * top).toInt() until (height * bottom).toInt()) {
                if (Color.red(getPixel(x, y)) < 100) return true
            }
        }
        return false
    }

    @Test
    fun eachPageGetsItsNumberAtTheBottomInTheMiddle() {
        number(PageNumberPlace.BottomMiddle)

        listOf(drawn(0, 800f), drawn(1, 800f)).forEach { page ->
            assertTrue(page.hasInkIn(0.4f, 0.9f, 0.6f, 1f))
            assertTrue(!page.hasInkIn(0f, 0f, 1f, 0.85f))
            assertTrue(!page.hasInkIn(0.75f, 0.9f, 1f, 1f))
        }
        PDDocument.load(output).use { document ->
            val text = PDFTextStripper().getText(document)
            assertTrue(text, text.contains("1") && text.contains("2"))
        }
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun onTheRightAndOnASidewaysPageAtTheBottomAsItShows() {
        number(PageNumberPlace.BottomRight)

        val sideways = drawn(1, 800f)
        assertTrue(sideways.width > sideways.height)
        assertTrue(sideways.hasInkIn(0.8f, 0.85f, 1f, 1f))
        assertTrue(!sideways.hasInkIn(0f, 0f, 1f, 0.8f))
        assertTrue(!sideways.hasInkIn(0f, 0.85f, 0.6f, 1f))
    }
}
