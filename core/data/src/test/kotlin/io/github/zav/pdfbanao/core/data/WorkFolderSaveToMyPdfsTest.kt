package io.github.zav.pdfbanao.core.data

import android.graphics.Bitmap
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.OpenedPdf
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.URI
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderSaveToMyPdfsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val saver = FakeSaver()
    private val files = FakeFiles()
    private val renderer = FakeRenderer()
    private val clock = Clock.fixed(Instant.parse("2026-12-02T10:30:00Z"), ZoneOffset.UTC)
    private val saveToMyPdfs = WorkFolderSaveToMyPdfs(saver, files, renderer, clock)

    private val uri = "content://com.whatsapp.provider.media/item/42"

    @Test
    fun copiesThePdfUnderItsOwnNameAndCountsItsPages() = runTest {
        files.name = "Admission form.pdf"

        val saved = saveToMyPdfs.save(uri)

        assertEquals("Admission form", saver.name)
        val made = saver.made!!
        assertEquals("%PDF-from-whatsapp", made.file.readText())
        assertEquals(3, made.pageCount)
        assertFalse(made.isLocked)
        assertEquals(listOf(uri), files.copied)
        // The copy is counted, not the other app's file.
        assertEquals(made.file, File(URI(renderer.opened.single())))
        assertEquals("Admission form.pdf", saved.name)
    }

    @Test
    fun aNameWithCharactersFilesCannotHaveIsCleaned() = runTest {
        files.name = "Fee: Class 5?.PDF"

        saveToMyPdfs.save(uri)

        assertEquals("Fee Class 5", saver.name)
    }

    @Test
    fun withoutANameItGetsADatedOne() = runTest {
        files.name = null

        saveToMyPdfs.save(uri)

        assertEquals("PDF_Banao_02-Dec-2026_10-30", saver.name)
    }

    @Test
    fun aLockedPdfIsCopiedAsItIsAndStaysLocked() = runTest {
        renderer.isLocked = true

        saveToMyPdfs.save(uri)

        val made = saver.made!!
        assertTrue(made.isLocked)
        assertEquals(0, made.pageCount)
        assertEquals("%PDF-from-whatsapp", made.file.readText())
    }

    @Test
    fun aFileThatIsNotAPdfIsNotSaved() = runTest {
        renderer.failure = UnreadablePdfException(IOException("Not a PDF"))

        try {
            saveToMyPdfs.save(uri)
            fail("A file that isn't a PDF must not be saved")
        } catch (_: UnreadablePdfException) {
            // Expected.
        }

        assertNull(saver.made)
    }

    @Test
    fun aGoneFileSaysSo() = runTest {
        files.isGone = true

        try {
            saveToMyPdfs.save(uri)
            fail("A gone file can't be copied")
        } catch (_: FileNotFoundException) {
            // Expected.
        }

        assertNull(saver.made)
    }

    /** Runs `make` in a new folder and keeps what it made, like [WorkFolderNewPdfSaver]. */
    private inner class FakeSaver : NewPdfSaver {
        var name: String? = null
        var made: MadePdf? = null

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo {
            this.name = name
            val result = make(folder.newFolder())
            made = result
            return PdfDocumentInfo(
                id = 7,
                uri = "content://media/external_primary/file/7",
                name = "$name.pdf",
                sizeBytes = result.file.length(),
                pageCount = result.pageCount,
                createdAt = Instant.now(clock),
                isLocked = result.isLocked,
                isImported = false,
            )
        }

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> = error("Not used by these tests")
    }

    /** The other app's file: [name], and "%PDF-from-whatsapp" in it, unless it [isGone]. */
    private class FakeFiles : PdfFiles {
        var name: String? = "Bill.pdf"
        var isGone = false
        val copied = mutableListOf<String>()

        override suspend fun stateOf(uri: String): PdfFileState? =
            if (isGone) null else name?.let { PdfFileState(it, 18) }

        override fun keep(uri: String): Boolean = error("Not used by these tests")

        override fun letGo(uri: String) = error("Not used by these tests")

        override suspend fun copy(
            uri: String,
            to: File,
        ) {
            if (isGone) throw FileNotFoundException("Could not open the PDF")
            copied += uri
            to.writeText("%PDF-from-whatsapp")
        }
    }

    /** Opens a 3-page PDF, or one that [isLocked], or fails with [failure]. */
    private class FakeRenderer : PdfRendererService {
        var isLocked = false
        var failure: Exception? = null
        val opened = mutableListOf<String>()

        override suspend fun pageCount(uri: String): Int = error("Not used by these tests")

        override suspend fun renderPage(
            uri: String,
            index: Int,
            widthPx: Int,
        ): Bitmap = error("Not used by these tests")

        override suspend fun open(
            uri: String,
            password: String?,
        ): OpenedPdf {
            opened += uri
            failure?.let { throw it }
            if (isLocked) throw PdfPasswordException(wasWrong = false)
            return object : OpenedPdf {
                override val pageCount = 3
                override val pageShapes = List(3) { 1.414f }

                override suspend fun render(
                    index: Int,
                    widthPx: Int,
                ): Bitmap = error("Not used by these tests")

                override suspend fun close() = Unit
            }
        }
    }
}
