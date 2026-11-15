package io.github.zav.pdfbanao.core.pdf

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import io.github.zav.pdfbanao.core.model.JobProgress
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Taking pages out of a real PDF (PRD F13). Pages of different sizes show which page is which. */
@RunWith(AndroidJUnit4::class)
class PdfSplitterTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val splitter = PdfBoxSplitter(context)
    private val testFolder = File(context.cacheDir, "pdf-splitter-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val sourceUri: String get() = Uri.fromFile(source).toString()
    private val progress = mutableListOf<JobProgress>()

    /** The source PDF's pages, by their sizes: page 1 is A4, page 2 Letter, page 3 A5, page 4 A3. */
    private val sizes = listOf(PDRectangle.A4, PDRectangle.LETTER, PDRectangle.A5, PDRectangle.A3)

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
        PDDocument().use { document ->
            sizes.forEach { document.addPage(PDPage(it)) }
            document.save(source)
        }
    }

    @After
    fun tearDown() {
        testFolder.deleteRecursively()
    }

    private fun split(vararg parts: List<Int>): List<File> = runBlocking {
        splitter.split(sourceUri, parts.toList(), workFolder) { progress += it }
    }

    private fun widths(file: File): List<Int> = PDDocument.load(file).use { document ->
        document.pages.map { it.mediaBox.width.toInt() }
    }

    private fun width(page: Int) = sizes[page].width.toInt()

    @Test
    fun theChosenPagesGoIntoOneNewPdfInTheOrderGiven() {
        val files = split(listOf(2, 0))

        assertEquals(1, files.size)
        assertEquals(listOf(width(2), width(0)), widths(files.single()))
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun eachPartBecomesItsOwnPdf() {
        val files = split(listOf(0, 1), listOf(2, 3))

        assertEquals(listOf(width(0), width(1)), widths(files[0]))
        assertEquals(listOf(width(2), width(3)), widths(files[1]))
        assertEquals((1..4).map { JobProgress(it, 4) }, progress)
    }

    @Test
    fun aPageKeepsWhatItTookFromItsGroupOfPages() {
        // Page 1 is in a group of its own that gives it its size, turn and font.
        PDDocument().use { document ->
            sizes.forEach { document.addPage(PDPage(it)) }
            putFirstPageInAGroup(document)
            document.save(source)
        }

        val files = split(listOf(1, 0))

        PDDocument.load(files.single()).use { document ->
            val page = document.getPage(1)
            assertEquals(GROUP_PAGE_SIZE.width.toInt(), page.mediaBox.width.toInt())
            assertEquals(GROUP_PAGE_TURN, page.rotation)
            // Without its font, the page's text would be missing.
            assertTrue(page.resources?.fontNames?.any() == true)
        }
    }

    @Test
    fun thePdfItselfDoesNotChange() {
        val before = source.readBytes()

        split(listOf(0), listOf(1), listOf(2), listOf(3))

        assertEquals(before.toList(), source.readBytes().toList())
    }

    @Test
    fun aPageThatIsNotInThePdfIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) { split(listOf(0, 4)) }
    }

    @Test
    fun aLockedPdfIsAProblem() {
        // PdfBox can't save over the file it is reading, so the locked copy is made beside it.
        val locked = File(testFolder, "locked.pdf")
        PDDocument.load(source).use { document ->
            val policy = StandardProtectionPolicy("owner", "test123", AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
            document.save(locked)
        }
        locked.copyTo(source, overwrite = true)

        assertThrows(PdfPasswordException::class.java) { split(listOf(0)) }
    }
}
