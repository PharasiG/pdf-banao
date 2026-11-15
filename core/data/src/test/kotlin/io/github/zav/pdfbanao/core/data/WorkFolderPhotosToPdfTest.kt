package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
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
        WorkFolderPhotosToPdf(
            WorkFolderNewPdfSaver(FileStore(cacheDir.root), pdfFolder, documents),
            pdfCreator,
            clock,
        )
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
    fun anIdCardIsOnePageWithItsOwnDefaultName() = runTest {
        val card = IdCard(front = pages[0], back = pages[1], makeBigger = true)
        val progress = mutableListOf<JobProgress>()

        val made = photosToPdf.makePdf(card, Quality.High, "  ") { progress += it }

        assertEquals(card, pdfCreator.idCard)
        assertEquals(listOf(Quality.High.encoding), pdfCreator.encodings)
        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
        assertEquals("ID_card_16-Oct-2026_14-30", pdfFolder.savedName)
        assertEquals(FakePdfCreator.CONTENT, pdfFolder.savedContent)
        assertEquals(
            FakeDocumentRepository.info("ID_card_16-Oct-2026_14-30.pdf", pageCount = 1),
            made,
        )
        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun aFailedIdCardLeavesNothingBehind() = runTest {
        pdfCreator.failure = IOException("Phone is full")

        val result = runCatching {
            photosToPdf.makePdf(IdCard(front = pages[0]), Quality.Medium, "Aadhaar") {}
        }

        assertTrue(result.exceptionOrNull() is IOException)
        assertNull(pdfFolder.savedName)
        assertTrue(documents.added.isEmpty())
        assertEquals(emptyList<File>(), workFolders())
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

    // A size limit (PRD F4: "under 200 KB")

    /** Each step's "PDF" is 10 bytes per JPEG quality point: Medium (75) is 750 bytes. */
    private fun sizedByQuality() {
        pdfCreator.sizeFor = { it.jpegQuality * 10 }
    }

    @Test
    fun withoutALimitThePdfIsMadeOnceWithTheQualitysSettings() = runTest {
        photosToPdf.makePdf(pages, PdfOptions(quality = Quality.High), "Bills") {}

        assertEquals(listOf(Quality.High.encoding), pdfCreator.encodings)
    }

    @Test
    fun aPdfThatFitsTheLimitIsMadeOnce() = runTest {
        sizedByQuality()

        photosToPdf.makePdf(pages, PdfOptions(targetSizeBytes = 1_000), "Bills") {}

        assertEquals(listOf(Quality.Medium.encoding), pdfCreator.encodings)
        assertEquals(750L, pdfFolder.savedBytes)
    }

    @Test
    fun aPdfThatIsTooBigIsMadeSmallerUntilItFits() = runTest {
        sizedByQuality()

        photosToPdf.makePdf(pages, PdfOptions(targetSizeBytes = 500), "Bills") {}

        // The best step that fits: JPEG quality 45 (450 bytes).
        assertEquals(450L, pdfFolder.savedBytes)
        assertEquals(45, pdfFolder.savedFirstByte)
        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun progressSaysWhichTryItIs() = runTest {
        sizedByQuality()
        val attempts = mutableListOf<Int>()

        photosToPdf.makePdf(pages, PdfOptions(targetSizeBytes = 500), "Bills") {
            attempts += it.attempt
        }

        assertEquals(1, attempts.first())
        assertEquals(pdfCreator.encodings.size, attempts.last())
        assertTrue(attempts.zipWithNext().all { (a, b) -> b == a || b == a + 1 })
    }

    @Test
    fun aLimitTooSmallSavesNothingAndSaysHowSmallItCanGet() = runTest {
        sizedByQuality()

        val result = runCatching {
            photosToPdf.makePdf(pages, PdfOptions(targetSizeBytes = 100), "Bills") {}
        }

        val error = result.exceptionOrNull() as TargetSizeNotReachedException
        assertEquals(100, error.targetBytes)
        // The smallest step is JPEG quality 30.
        assertEquals(300, error.smallestBytes)
        assertNull(pdfFolder.savedName)
        assertTrue(documents.added.isEmpty())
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
        val encodings = mutableListOf<PageEncoding>()

        /** When set, the "PDF" is this many bytes for an encoding, instead of [CONTENT]. */
        var sizeFor: ((PageEncoding) -> Int)? = null

        override suspend fun createFromImages(
            pages: List<PageSource>,
            options: PdfOptions,
            output: OutputStream,
            workFolder: File,
            encoding: PageEncoding,
            onProgress: (JobProgress) -> Unit,
        ) {
            this.pages = pages
            this.options = options
            this.workFolder = workFolder
            encodings += encoding
            started.complete(Unit)
            failure?.let { throw it }
            if (waitForCancel) awaitCancellation()
            pages.indices.forEach { onProgress(JobProgress(it + 1, pages.size)) }
            val size = sizeFor
            if (size == null) {
                output.write(CONTENT.toByteArray())
            } else {
                // The JPEG quality as the first byte, so the test can tell the tries apart.
                output.write(ByteArray(size(encoding)) { encoding.jpegQuality.toByte() })
            }
        }

        var idCard: IdCard? = null

        override suspend fun createIdCard(
            card: IdCard,
            output: OutputStream,
            workFolder: File,
            encoding: PageEncoding,
            onProgress: (JobProgress) -> Unit,
        ) {
            idCard = card
            this.workFolder = workFolder
            encodings += encoding
            failure?.let { throw it }
            card.sides.indices.forEach { onProgress(JobProgress(it + 1, card.sides.size)) }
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
        var savedBytes: Long? = null
        var savedFirstByte: Int? = null
        var workFolderExistedWhileSaving = false

        override suspend fun save(
            file: File,
            name: String,
        ): SavedPdf {
            failure?.let { throw it }
            savedName = name
            savedContent = file.readText()
            savedBytes = file.length()
            savedFirstByte = file.readBytes().firstOrNull()?.toInt()
            workFolderExistedWhileSaving = file.parentFile?.isDirectory == true
            if (cancelWhileSaving) currentCoroutineContext().cancel()
            return saved("$name.pdf")
        }

        override suspend fun rename(
            uri: String,
            name: String,
        ): SavedPdf = error("Not used by these tests")

        override suspend fun delete(uri: String) = error("Not used by these tests")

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

        override suspend fun addOpened(uri: String): PdfDocumentInfo? =
            error("Not used by these tests")

        override suspend fun refresh() = Unit

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = null

        override suspend fun delete(ids: Collection<Long>) = Unit

        override suspend fun get(id: Long): PdfDocumentInfo? = null

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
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
