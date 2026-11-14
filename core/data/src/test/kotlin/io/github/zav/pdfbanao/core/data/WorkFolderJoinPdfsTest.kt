package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.JoinPart
import io.github.zav.pdfbanao.core.pdf.PdfJoiner
import java.io.File
import java.io.OutputStream
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderJoinPdfsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val joiner = FakeJoiner()
    private val saver = FakeSaver()
    private val defaults = PdfOptions(pageSize = PageSize.Letter, targetSizeBytes = 200_000)
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)

    private val joinPdfs: JoinPdfs
        get() = WorkFolderJoinPdfs(saver, joiner, FakeSettings(defaults), clock)

    private val bills = pdf(1, "Bills.pdf", pageCount = 3)
    private val marksheet = pdf(2, "Marksheet.PDF", pageCount = 2)
    private val photo1 = PageSource("content://media/photo/1")
    private val photo2 = PageSource("content://media/photo/2")

    @Test
    fun joinsThePdfsInOrderAndSavesTheResult() = runTest {
        val joined = joinPdfs.join(listOf(JoinItem.Pdf(marksheet), JoinItem.Pdf(bills))) {}

        assertEquals(
            listOf(JoinPart.Pdf(marksheet.uri, 2), JoinPart.Pdf(bills.uri, 3)),
            joiner.parts,
        )
        assertEquals("Marksheet_joined", saver.name)
        assertEquals(5, saver.made?.pageCount)
        assertEquals("Marksheet_joined.pdf", joined.name)
    }

    @Test
    fun photosNextToEachOtherBecomeOnePartWithTheDefaultsButNoSizeLimit() = runTest {
        val items = listOf(
            JoinItem.Photo(photo1),
            JoinItem.Photo(photo2),
            JoinItem.Pdf(bills),
            JoinItem.Photo(photo1),
        )

        joinPdfs.join(items) {}

        val photoOptions = defaults.copy(targetSizeBytes = null)
        assertEquals(
            listOf(
                JoinPart.Photos(listOf(photo1, photo2), photoOptions),
                JoinPart.Pdf(bills.uri, 3),
                JoinPart.Photos(listOf(photo1), photoOptions),
            ),
            joiner.parts,
        )
        // Named after the first PDF, even when photos come first.
        assertEquals("Bills_joined", saver.name)
    }

    @Test
    fun onlyPhotosGetADatedName() = runTest {
        joinPdfs.join(listOf(JoinItem.Photo(photo1), JoinItem.Photo(photo2))) {}

        assertEquals(PdfNames.defaultName(LocalDateTime.now(clock)), saver.name)
    }

    @Test
    fun theProgressComesFromTheJoiner() = runTest {
        val progress = mutableListOf<JobProgress>()

        joinPdfs.join(listOf(JoinItem.Pdf(bills), JoinItem.Pdf(marksheet))) { progress += it }

        assertEquals(listOf(JobProgress(1, 5), JobProgress(4, 5)), progress)
    }

    @Test
    fun theJoinedFileIsMadeInTheWorkFolder() = runTest {
        joinPdfs.join(listOf(JoinItem.Pdf(bills), JoinItem.Pdf(marksheet))) {}

        val made = checkNotNull(saver.made)
        assertEquals(saver.workFolder, made.file.parentFile)
        assertTrue(made.file.length() > 0)
    }

    private fun pdf(
        id: Long,
        name: String,
        pageCount: Int,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = 100_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    /** Writes a few bytes and reports a page before each PDF part. */
    private class FakeJoiner : PdfJoiner {
        var parts: List<JoinPart> = emptyList()

        override suspend fun join(
            parts: List<JoinPart>,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ): Int {
            this.parts = parts
            val total = parts.sumOf { it.pageCount }
            var done = 0
            parts.forEach {
                if (it is JoinPart.Pdf) onProgress(JobProgress(done + 1, total))
                done += it.pageCount
            }
            output.write("%PDF-joined".toByteArray())
            return total
        }
    }

    /** Calls `make` with a real folder and remembers what it made. */
    private inner class FakeSaver : NewPdfSaver {
        var name: String? = null
        var made: MadePdf? = null
        var workFolder: File? = null

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo {
            this.name = name
            val work = folder.newFolder()
            workFolder = work
            val result = make(work)
            made = result
            return pdf(9, "$name.pdf", result.pageCount)
        }

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> = error("Not used by these tests")
    }

    private class FakeSettings(
        options: PdfOptions,
    ) : SettingsRepository {
        override val theme: Flow<AppTheme> = flowOf(AppTheme.FollowPhone)
        override val defaultPdfOptions: Flow<PdfOptions> = flowOf(options)

        override suspend fun setTheme(theme: AppTheme) = Unit

        override suspend fun updateDefaultPdfOptions(change: (PdfOptions) -> PdfOptions) = Unit
    }
}
