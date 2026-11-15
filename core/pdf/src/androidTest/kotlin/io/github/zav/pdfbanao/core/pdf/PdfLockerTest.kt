package io.github.zav.pdfbanao.core.pdf

import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Lock with password and Remove password (PRD F15) on real PDFs. `locked_test123.pdf` (assets) was
 * locked by another program, not PdfBox: RC4 128-bit, password `test123` (SOURCES.md).
 */
@RunWith(AndroidJUnit4::class)
class PdfLockerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val locker = PdfBoxLocker(context)
    private val testFolder = File(context.cacheDir, "pdf-locker-test")
    private val workFolder = File(testFolder, "work")
    private val source = File(testFolder, "source.pdf")
    private val sample = File(testFolder, "locked_test123.pdf")
    private val output = File(testFolder, "output.pdf")

    @Before
    fun setUp() {
        workFolder.mkdirs()
        PDFBoxResourceLoader.init(context)
        PDDocument().use { document ->
            (1..3).forEach { document.addPage(textPage(document, "Page $it of 3")) }
            document.save(source)
        }
        instrumentation.context.assets.open(SAMPLE).use { input ->
            sample.outputStream().use { input.copyTo(it) }
        }
    }

    @After
    fun tearDown() {
        testFolder.deleteRecursively()
    }

    private fun textPage(
        document: PDDocument,
        text: String,
    ): PDPage {
        val page = PDPage()
        PDPageContentStream(document, page).use {
            it.beginText()
            it.setFont(PDType1Font.HELVETICA, 24f)
            it.newLineAtOffset(72f, 700f)
            it.showText(text)
            it.endText()
        }
        return page
    }

    private fun lock(
        file: File,
        password: String,
    ): Int = runBlocking {
        output.outputStream().use { locker.lock(uriOf(file), password, it, workFolder) }
    }

    private fun unlock(
        file: File,
        password: String,
    ): Int = runBlocking {
        output.outputStream().use { locker.unlock(uriOf(file), password, it, workFolder) }
    }

    private fun uriOf(file: File): String = Uri.fromFile(file).toString()

    private fun textOf(document: PDDocument): String = PDFTextStripper().getText(document)

    // Lock with password

    @Test
    fun aLockedPdfOpensOnlyWithItsPassword() {
        val pages = lock(source, "test123")

        assertEquals(3, pages)
        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(output).close() }
        assertThrows(InvalidPasswordException::class.java) {
            PDDocument.load(output, "test12").close()
        }
        PDDocument.load(output, "test123").use { document ->
            assertEquals(3, document.numberOfPages)
            assertTrue(textOf(document).contains("Page 2 of 3"))
        }
    }

    @Test
    fun theLockIsAes256AndThePasswordAllowsEverything() {
        lock(source, "test123")

        PDDocument.load(output, "test123").use { document ->
            val encryption = document.encryption
            // AES with a 256-bit key: version 5, revision 6, the strongest a PDF has.
            assertEquals(5, encryption.version)
            assertEquals(6, encryption.revision)
            assertEquals(256, encryption.length)
            assertTrue(document.currentAccessPermission.isOwnerPermission)
        }
    }

    @Test
    fun theLockedPdfOpensInTheAppsViewerWithThePassword() = runBlocking {
        lock(source, "test123")
        val viewer = AndroidPdfRendererService(context)

        assertThrows(PdfPasswordException::class.java) {
            runBlocking { viewer.open(uriOf(output)).close() }
        }
        val opened = viewer.open(uriOf(output), "test123")
        try {
            assertEquals(3, opened.pageCount)
            val picture = opened.render(0, 200)
            assertEquals(200, picture.width)
            picture.recycle()
        } finally {
            opened.close()
        }
    }

    @Test
    fun aHindiPasswordWorksToo() {
        lock(source, "पासवर्ड १२३")

        PDDocument.load(output, "पासवर्ड १२३").use { assertEquals(3, it.numberOfPages) }
    }

    @Test
    fun thePdfItselfDoesNotChange() {
        val before = source.readBytes()

        lock(source, "test123")

        assertArrayEquals(before, source.readBytes())
    }

    @Test
    fun aPdfThatIsAlreadyLockedIsNotLockedAgain() {
        val error = assertThrows(PdfPasswordException::class.java) { lock(sample, "new-password") }

        assertFalse(error.wasWrong)
    }

    @Test
    fun aPdfWithOnlyOwnerRestrictionsGetsAFreshLock() {
        // Opens without a password, but printing isn't allowed.
        val restricted = File(testFolder, "restricted.pdf")
        PDDocument.load(source).use { document ->
            val noPrinting = AccessPermission().apply { setCanPrint(false) }
            document.protect(StandardProtectionPolicy("owner456", "", noPrinting))
            document.save(restricted)
        }

        lock(restricted, "test123")

        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(output).close() }
        PDDocument.load(output, "test123").use { document ->
            assertEquals(6, document.encryption.revision)
            assertTrue(document.currentAccessPermission.canPrint())
            assertTrue(textOf(document).contains("Page 3 of 3"))
        }
    }

    @Test
    fun aPasswordAPdfCanNotHaveIsRefusedBeforeThePdfIsRead() {
        // A control character, and Urdu letters mixed with English ones.
        listOf("pass\u0007word", "abc پاس").forEach { password ->
            assertThrows(PdfPasswordNotUsableException::class.java) { lock(sample, password) }
        }
    }

    @Test
    fun anEmptyPasswordIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) { lock(source, "") }
    }

    @Test
    fun aFileThatIsNotAPdfIsUnreadable() {
        val notPdf = File(testFolder, "note.pdf").apply { writeText("Not a PDF") }

        assertThrows(UnreadablePdfException::class.java) { lock(notPdf, "test123") }
    }

    // Remove password

    @Test
    fun theSamplePdfIsUnlockedWithItsPassword() {
        val pages = unlock(sample, "test123")

        assertEquals(3, pages)
        PDDocument.load(output).use { document ->
            assertFalse(document.isEncrypted)
            assertEquals(3, document.numberOfPages)
            assertTrue(textOf(document).contains("Page 1 of 3 - Bank statement"))
            assertEquals("Locked sample", document.documentInformation.title)
        }
    }

    @Test
    fun theUnlockedPdfOpensInTheAppsViewerWithoutAPassword() = runBlocking {
        unlock(sample, "test123")

        val opened = AndroidPdfRendererService(context).open(uriOf(output))
        try {
            assertEquals(3, opened.pageCount)
        } finally {
            opened.close()
        }
    }

    @Test
    fun theOwnerPasswordUnlocksItToo() {
        unlock(sample, "owner456")

        PDDocument.load(output).use { assertFalse(it.isEncrypted) }
    }

    @Test
    fun aWrongPasswordIsSaidToBeWrongAndTheLockedPdfStaysAsItWas() {
        val before = sample.readBytes()

        listOf("test12", "Test123", "").forEach { password ->
            val error = assertThrows(PdfPasswordException::class.java) { unlock(sample, password) }
            assertTrue(error.wasWrong)
        }
        assertArrayEquals(before, sample.readBytes())
    }

    @Test
    fun aPdfLockedByTheAppIsUnlockedAgain() {
        lock(source, "test123")
        val locked = File(testFolder, "locked.pdf")
        output.copyTo(locked)

        unlock(locked, "test123")

        PDDocument.load(output).use { document ->
            assertFalse(document.isEncrypted)
            assertTrue(textOf(document).contains("Page 2 of 3"))
        }
    }

    private companion object {
        const val SAMPLE = "locked_test123.pdf"
    }
}
