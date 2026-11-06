package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.pdf.PdfCreator
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderPhotosToPdfTest {
    @get:Rule
    val cacheDir = TemporaryFolder()

    private val pages = listOf(PageSource("content://photo/1"), PageSource("content://photo/2"))
    private val pdfCreator = FakePdfCreator()
    private val pdfFolder = FakePdfFolder()
    private val documents = FakeDocumentRepository()

    // 16 Oct 2026, 14:30, in the phone's time zone (UTC here).
    private val clock = Clock.fixed(Instant.parse("2026-10-16T14:30:00Z"), ZoneOffset.UTC)

    private val photosToPdf by lazy {
        WorkFolderPhotosToPdf(FileStore(cacheDir.root), pdfCreator, pdfFolder, documents, clock)
    }

    private fun workFolders(): List<File> =
        File(cacheDir.root, "work").listFiles().orEmpty().toList()

    @Test
    fun savesThePdfWithTheNameAndAddsItToMyPdfs() = runTest {
        val made = photosToPdf.makePdf(pages, PdfOptions(), "Bills") {}

        assertEquals("Bills", pdfFolder.savedName)
        assertEquals(FakePdfCreator.CONTENT, pdfFolder.savedContent)
        assertEquals(listOf(FakePdfFolder.saved("Bills.pdf") to 2), documents.added)
        assertEquals(FakeDocumentRepository.info("Bills.pdf", pageCount = 2), made)
    }

    @Test
    fun givesThePagesOptionsAndWorkFolderToTheCreator() = runTest {
        val options = PdfOptions(quality = Quality.High)

        photosToPdf.makePdf(pages, options, "Bills") {}

        assertEquals(pages, pdfCreator.pages)
        assertEquals(options, pdfCreator.options)
        assertEquals(File(cacheDir.root, "work"), pdfCreator.workFolder?.parentFile)
    }

    @Test
    fun passesProgressOn() = runTest {
        val progress = mutableListOf<JobProgress>()

        photosToPdf.makePdf(pages, PdfOptions(), "Bills") { progress += it }

        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun deletesTheWorkFolderOnceThePdfIsSaved() = runTest {
        photosToPdf.makePdf(pages, PdfOptions(), "Bills") {}

        assertTrue(pdfFolder.workFolderExistedWhileSaving)
        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun eachPdfIsMadeInANewFolder() = runTest {
        photosToPdf.makePdf(pages, PdfOptions(), "First") {}
        val first = pdfCreator.workFolder
        photosToPdf.makePdf(pages, PdfOptions(), "Second") {}

        assertNotEquals(first, pdfCreator.workFolder)
    }

    @Test
    fun removesCharactersFilesCannotHave() = runTest {
        photosToPdf.makePdf(pages, PdfOptions(), " Bill 12/10/2026.pdf ") {}

        assertEquals("Bill 12102026", pdfFolder.savedName)
    }

    @Test
    fun anEmptyNameBecomesTheDefaultName() = runTest {
        photosToPdf.makePdf(pages, PdfOptions(), "???") {}

        assertEquals("PDF_Banao_16-Oct-2026_14-30", pdfFolder.savedName)
    }

    @Test
    fun failureWhileMakingLeavesNothingBehind() = runTest {
        pdfCreator.failure = IOException("write failed: ENOSPC")

        val result = runCatching { photosToPdf.makePdf(pages, PdfOptions(), "Bills") {} }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(emptyList<File>(), workFolders())
        assertNull(pdfFolder.savedName)
        assertTrue(documents.added.isEmpty())
    }

    @Test
    fun failureWhileSavingLeavesNothingBehind() = runTest {
        pdfFolder.failure = IOException("write failed: ENOSPC")

        val result = runCatching { photosToPdf.makePdf(pages, PdfOptions(), "Bills") {} }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(emptyList<File>(), workFolders())
        assertTrue(documents.added.isEmpty())
    }

    @Test
    fun cancelWhileMakingLeavesNothingBehind() = runTest {
        pdfCreator.waitForCancel = true
        val job = launch { photosToPdf.makePdf(pages, PdfOptions(), "Bills") {} }
        pdfCreator.started.await()
        assertEquals(1, workFolders().size)

        job.cancel()
        job.join()

        assertEquals(emptyList<File>(), workFolders())
        assertNull(pdfFolder.savedName)
        assertTrue(documents.added.isEmpty())
    }

    @Test
    fun cancelRightAfterSavingStillAddsThePdfToMyPdfs() = runTest {
        // The PDF is already in the folder, so My PDFs must know about it.
        pdfFolder.cancelWhileSaving = true
        val job = launch { photosToPdf.makePdf(pages, PdfOptions(), "Bills") {} }

        job.join()

        assertTrue(job.isCancelled)
        assertEquals(1, documents.added.size)
        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun cleanUpDeletesEveryWorkFolder() = runTest {
        val fileStore = FileStore(cacheDir.root)
        fileStore.newWorkFolder()
        fileStore.newWorkFolder()

        fileStore.deleteAllWorkFolders()

        assertTrue(workFolders().isEmpty())
    }

    /** Writes a few bytes instead of a real PDF, and remembers what it was asked to do. */
    private class FakePdfCreator : PdfCreator {
        var failure: Exception? = null
        var waitForCancel = false
        val started = CompletableDeferred<Unit>()
        var pages: List<PageSource>? = null
        var options: PdfOptions? = null
        var workFolder: File? = null

        override suspend fun createFromImages(
            pages: List<PageSource>,
            options: PdfOptions,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ) {
            this.pages = pages
            this.options = options
            this.workFolder = workFolder
            started.complete(Unit)
            failure?.let { throw it }
            if (waitForCancel) awaitCancellation()
            pages.indices.forEach { onProgress(JobProgress(it + 1, pages.size)) }
            output.write(CONTENT.toByteArray())
        }

        companion object {
            const val CONTENT = "%PDF-fake"
        }
    }

    /** Remembers the PDF it was given instead of saving it. */
    private class FakePdfFolder : PdfFolder {
        var failure: Exception? = null
        var cancelWhileSaving = false
        var savedName: String? = null
        var savedContent: String? = null
        var workFolderExistedWhileSaving = false

        override suspend fun save(
            file: File,
            name: String,
        ): SavedPdf {
            failure?.let { throw it }
            savedName = name
            savedContent = file.readText()
            workFolderExistedWhileSaving = file.parentFile?.isDirectory == true
            if (cancelWhileSaving) currentCoroutineContext().cancel()
            return saved("$name.pdf")
        }

        companion object {
            fun saved(fileName: String) = SavedPdf(
                uri = "content://media/external_primary/file/7",
                fileName = fileName,
                sizeBytes = 9,
            )
        }
    }

    private class FakeDocumentRepository : DocumentRepository {
        val added = mutableListOf<Pair<SavedPdf, Int>>()

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = emptyFlow()

        override suspend fun get(id: Long): PdfDocumentInfo? = null

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
        ): PdfDocumentInfo {
            added += saved to pageCount
            return info(saved.fileName, pageCount)
        }

        companion object {
            fun info(
                name: String,
                pageCount: Int,
            ) = PdfDocumentInfo(
                id = 1,
                uri = "content://media/external_primary/file/7",
                name = name,
                sizeBytes = 9,
                pageCount = pageCount,
                createdAt = Instant.EPOCH,
                isLocked = false,
            )
        }
    }
}
