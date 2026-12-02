package io.github.zav.pdfbanao.core.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import io.github.zav.pdfbanao.core.image.ImageProcessor
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // Opening for the viewer (PRD F10)

    private val locked = File(testFolder, "locked.pdf")
    private val lockedUri: String get() = Uri.fromFile(locked).toString()

    /** The two-page PDF, locked with AES-256 and the password "test123" (as PRD F15 locks). */
    private fun makeLockedPdf() {
        PDDocument.load(pdf).use { document ->
            val policy = StandardProtectionPolicy("owner-$PASSWORD", PASSWORD, AccessPermission())
            policy.encryptionKeyLength = 256
            document.protect(policy)
            document.save(locked)
        }
    }

    /** The app's unlocked copies, in its work folders. */
    private fun unlockedCopies(): List<File> =
        File(context.cacheDir, "work").listFiles().orEmpty().filter { it.name.startsWith("view-") }

    @Test
    fun anOpenPdfKnowsItsPagesAndDrawsThem() = runBlocking {
        val opened = renderer.open(pdfUri)

        assertEquals(2, opened.pageCount)
        // A4: 842 ÷ 595.
        opened.pageShapes.forEach { assertEquals(1.414f, it, 0.01f) }
        assertNear(Color.BLUE, opened.render(1, widthPx = 100).let { it.getPixel(50, 70) })
        opened.close()
    }

    @Test
    fun aLockedPdfAsksForItsPassword() {
        makeLockedPdf()

        val error = assertThrows(PdfPasswordException::class.java) {
            runBlocking { renderer.open(lockedUri) }
        }

        assertFalse(error.wasWrong)
    }

    @Test
    fun aPdfInTheAppsOwnFolderOpensByJavasFileAddressToo() = runBlocking {
        // "Save to My PDFs" counts its copy's pages this way, "file:/data/…" (decision 041).
        makeLockedPdf()

        val opened = renderer.open(pdf.toURI().toString())
        assertEquals(2, opened.pageCount)
        opened.close()
        assertThrows(PdfPasswordException::class.java) {
            runBlocking { renderer.open(locked.toURI().toString()) }
        }
        Unit
    }

    @Test
    fun aWrongPasswordIsSaidSoAndLeavesNoCopy() {
        makeLockedPdf()
        PDFBoxResourceLoader.init(context)

        val error = assertThrows(PdfPasswordException::class.java) {
            runBlocking { renderer.open(lockedUri, password = "wrong") }
        }

        assertTrue(error.wasWrong)
        assertEquals(emptyList<File>(), unlockedCopies())
    }

    @Test
    fun theRightPasswordOpensItAndClosingDeletesTheUnlockedCopy() = runBlocking {
        makeLockedPdf()

        val opened = renderer.open(lockedUri, password = PASSWORD)

        assertEquals(2, opened.pageCount)
        assertNear(Color.RED, opened.render(0, widthPx = 100).let { it.getPixel(50, 70) })
        assertEquals(1, unlockedCopies().size)
        opened.close()
        assertEquals(emptyList<File>(), unlockedCopies())
    }

    @Test
    fun aFileThatIsNotAPdfIsSaidSo() {
        val text = File(testFolder, "notes.pdf").apply { writeText("Not a PDF at all") }

        assertThrows(UnreadablePdfException::class.java) {
            runBlocking { renderer.open(Uri.fromFile(text).toString()) }
        }
    }

    // Android 8.0 and 8.1 (decision 030)

    @Test
    fun afterALockedPdfAndAFileThatIsNotAPdfOtherPdfsStillOpen() = runBlocking {
        // On Android 8.0 and 8.1, one failed open left an error behind in Android's PDF code, and
        // every later open failed as "locked" until the app was closed.
        makeLockedPdf()
        val text = Uri.fromFile(
            File(testFolder, "notes.pdf").apply {
                writeText("Not a PDF at all")
            },
        )
        repeat(2) {
            assertThrows(PdfPasswordException::class.java) {
                runBlocking { renderer.open(lockedUri) }
            }
            assertThrows(SecurityException::class.java) {
                runBlocking { renderer.pageCount(lockedUri) }
            }
            assertThrows(UnreadablePdfException::class.java) {
                runBlocking { renderer.open(text.toString()) }
            }
            assertThrows(IOException::class.java) {
                runBlocking { renderer.renderPage(text.toString(), index = 0, widthPx = 100) }
            }
        }

        assertEquals(2, renderer.pageCount(pdfUri))
        assertNear(
            Color.RED,
            renderer.renderPage(pdfUri, index = 0, widthPx = 100).getPixel(50, 70),
        )
        val opened = renderer.open(pdfUri)
        assertNear(Color.BLUE, opened.render(1, widthPx = 100).getPixel(50, 70))
        opened.close()
        val unlocked = renderer.open(lockedUri, password = PASSWORD)
        assertEquals(2, unlocked.pageCount)
        assertNear(Color.RED, unlocked.render(0, widthPx = 100).getPixel(50, 70))
        unlocked.close()
    }

    @Test
    fun aPdfOnlyProtectedAgainstChangesOpensWithoutAPassword() = runBlocking {
        // Only an "owner" password (no printing, no changes): readers open it without asking.
        val protectedPdf = File(testFolder, "protected.pdf")
        PDDocument.load(pdf).use { document ->
            val permissions = AccessPermission().apply { setCanModify(false) }
            val policy = StandardProtectionPolicy("owner-$PASSWORD", "", permissions)
            policy.encryptionKeyLength = 256
            document.protect(policy)
            document.save(protectedPdf)
        }
        val uri = Uri.fromFile(protectedPdf).toString()

        assertEquals(2, renderer.pageCount(uri))
        val opened = renderer.open(uri)
        assertNear(Color.BLUE, opened.render(1, widthPx = 100).getPixel(50, 70))
        opened.close()
        assertEquals(2, renderer.pageCount(pdfUri))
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

    private companion object {
        const val PASSWORD = "test123"
    }
}
