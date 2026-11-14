package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Drawing PDF pages as pictures, as My PDFs does for each PDF's first page (PRD F9). */
@RunWith(AndroidJUnit4::class)
class AndroidPdfRendererServiceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val renderer = AndroidPdfRendererService(context)
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "renderer-test")
    private val pdf = File(testFolder, "two-pages.pdf")
    private val pdfUri: String get() = Uri.fromFile(pdf).toString()

    @Before
    fun makePdf() = runBlocking {
        testFolder.mkdirs()
        val pages = listOf(Color.RED, Color.BLUE).mapIndexed { index, color ->
            val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply {
                eraseColor(color)
            }
            PageSource(photos.write("page$index.jpg", bitmap))
        }
        pdf.outputStream().buffered().use {
            PdfBoxCreator(context, ImageProcessor(context))
                .createFromImages(pages, PdfOptions(margin = Margin.None), it, testFolder) {}
        }
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    @Test
    fun countsThePages() = runBlocking {
        assertEquals(2, renderer.pageCount(pdfUri))
    }

    @Test
    fun drawsAPageAsWideAsAskedWithTheShapeOfTheA4Page() = runBlocking {
        val page = renderer.renderPage(pdfUri, index = 0, widthPx = 300)

        assertEquals(300, page.width)
        // A4 is 595 × 842 points.
        assertEquals(424, page.height)
        assertNear(Color.RED, page.getPixel(150, 212))
    }

    @Test
    fun drawsTheAskedPage() = runBlocking {
        val page = renderer.renderPage(pdfUri, index = 1, widthPx = 120)

        assertNear(Color.BLUE, page.getPixel(60, 85))
    }

    @Test
    fun aMissingPdfIsAProblem() {
        assertThrows(FileNotFoundException::class.java) {
            runBlocking {
                renderer.renderPage(Uri.fromFile(File(testFolder, "gone.pdf")).toString(), 0, 100)
            }
        }
    }

    /** JPEG changes colours a little, so allow a small difference. */
    private fun assertNear(
        expected: Int,
        actual: Int,
    ) {
        val difference = listOf(
            Color.red(expected) - Color.red(actual),
            Color.green(expected) - Color.green(actual),
            Color.blue(expected) - Color.blue(actual),
        ).maxOf { abs(it) }
        assertTrue(
            "Expected about #${Integer.toHexString(expected)}, was #${Integer.toHexString(actual)}",
            difference < 40,
        )
    }
}
