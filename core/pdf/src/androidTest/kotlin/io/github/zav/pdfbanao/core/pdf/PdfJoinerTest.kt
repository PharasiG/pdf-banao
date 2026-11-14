package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Joining real PDFs (PRD F12). Pages of different sizes show the order. */
@RunWith(AndroidJUnit4::class)
class PdfJoinerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val joiner = PdfBoxJoiner(context, PdfBoxCreator(context, ImageProcessor(context)))
    private val photos = TestPhotos()
    private val testFolder = File(context.cacheDir, "pdf-joiner-test")
    private val workFolder = File(testFolder, "work")
    private val output = File(testFolder, "joined.pdf")
    private val progress = mutableListOf<JobProgress>()

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
    }

    @After
    fun tearDown() {
        photos.deleteAll()
        testFolder.deleteRecursively()
    }

    /** A PDF of blank pages, one per size in [sizes], saved as [name]. */
    private fun pdf(
        name: String,
        vararg sizes: PDRectangle,
    ): JoinPart.Pdf {
        val file = File(testFolder, name)
        PDDocument().use { document ->
            sizes.forEach { document.addPage(PDPage(it)) }
            document.save(file)
        }
        return JoinPart.Pdf(Uri.fromFile(file).toString(), pageCount = sizes.size)
    }

    private fun join(vararg parts: JoinPart): Int = runBlocking {
        output.outputStream().use {
            joiner.join(parts.toList(), it, workFolder) { p -> progress += p }
        }
    }

    private fun pageWidths(): List<Int> = PDDocument.load(output).use { document ->
        document.pages.map { it.mediaBox.width.toInt() }
    }

    @Test
    fun joinsEveryPageOfEachPdfInTheOrderGiven() {
        val first = pdf("first.pdf", PDRectangle.A4, PDRectangle.A4)
        val second = pdf("second.pdf", PDRectangle.LETTER)

        val pages = join(second, first)

        assertEquals(3, pages)
        assertEquals(listOf(LETTER_WIDTH, A4_WIDTH, A4_WIDTH), pageWidths())
        // Before each PDF: page 1, then page 2 (the first PDF had 1 page).
        assertEquals(listOf(JobProgress(1, 3), JobProgress(2, 3)), progress)
    }

    @Test
    fun photosBecomePagesWhereTheyAreInTheOrder() {
        val photo = photos.write("photo.jpg", solid(Color.RED))
        val photoParts = JoinPart.Photos(
            pages = listOf(PageSource(photo), PageSource(photo)),
            options = PdfOptions(pageSize = PageSize.A4),
        )

        val pages =
            join(pdf("letter.pdf", PDRectangle.LETTER), photoParts, pdf("a5.pdf", PDRectangle.A5))

        assertEquals(4, pages)
        assertEquals(listOf(LETTER_WIDTH, A4_WIDTH, A4_WIDTH, A5_WIDTH), pageWidths())
        assertEquals((1..4).map { JobProgress(it, 4) }, progress)
    }

    @Test
    fun aLockedPdfIsAProblemAndNothingIsWritten() {
        val locked = pdf("locked.pdf", PDRectangle.A4)
        val file = File(Uri.parse(locked.uri).path!!)
        PDDocument.load(file).use { document ->
            val policy = StandardProtectionPolicy("owner", "test123", AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
            document.save(file)
        }

        assertThrows(PdfPasswordException::class.java) {
            join(pdf("first.pdf", PDRectangle.A4), locked)
        }
        assertEquals(0L, output.length())
    }

    @Test
    fun aFileThatIsNotAPdfIsAProblem() {
        val notPdf = JoinPart.Pdf(photos.writeText("notes.pdf", "Not a PDF"), pageCount = 1)

        assertThrows(UnreadablePdfException::class.java) {
            join(pdf("first.pdf", PDRectangle.A4), notPdf)
        }
    }

    @Test
    fun aMissingPdfIsAProblem() {
        val missing = JoinPart.Pdf(photos.missing("gone.pdf"), pageCount = 1)

        assertThrows(FileNotFoundException::class.java) {
            join(pdf("first.pdf", PDRectangle.A4), missing)
        }
        assertFalse(output.length() > 0)
    }

    private fun solid(color: Int): Bitmap = createBitmap(300, 400).apply { eraseColor(color) }

    private companion object {
        val A4_WIDTH = PDRectangle.A4.width.toInt()
        val LETTER_WIDTH = PDRectangle.LETTER.width.toInt()
        val A5_WIDTH = PDRectangle.A5.width.toInt()
    }
}
