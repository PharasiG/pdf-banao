package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfArranger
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderArrangePdfPagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val arranger = FakeArranger()
    private val saver = FakeSaver()
    private val defaults = PdfOptions(pageSize = PageSize.Legal, targetSizeBytes = 500_000)
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)

    private val arrangePdfPages: ArrangePdfPages
        get() = WorkFolderArrangePdfPages(saver, arranger, FakeSettings(defaults), clock)

    private val bills = pdf(1, "Bills.pdf", pageCount = 3)
    private val photo = PageSource("content://media/photo/1", rotation = 90)
    private val pages = listOf(
        ArrangedPage.FromPdf(2),
        ArrangedPage.FromPhoto(photo),
        ArrangedPage.FromPdf(0, turn = 270),
    )

    @Test
    fun makesTheNewPdfFromThePagesAndNamesItAfterThePdf() = runTest {
        val arranged = arrangePdfPages.arrange(bills, pages) {}

        assertEquals(bills.uri, arranger.uri)
        assertEquals(pages, arranger.pages)
        assertEquals("Bills_arranged", saver.name)
        assertEquals(3, saver.made?.pageCount)
        assertEquals("Bills_arranged.pdf", arranged.name)
    }

    @Test
    fun photosGetTheDefaultsButNoSizeLimit() = runTest {
        arrangePdfPages.arrange(bills, pages) {}

        assertEquals(defaults.copy(targetSizeBytes = null), arranger.photoOptions)
    }

    @Test
    fun aPdfWithoutAUsableNameGetsADatedName() = runTest {
        arrangePdfPages.arrange(pdf(2, "???.pdf", pageCount = 3), pages) {}

        assertEquals(PdfNames.defaultName(LocalDateTime.now(clock)), saver.name)
    }

    @Test
    fun theNewFileIsMadeInTheWorkFolderWithTheProgressFromTheArranger() = runTest {
        val progress = mutableListOf<JobProgress>()

        arrangePdfPages.arrange(bills, pages) { progress += it }

        val made = checkNotNull(saver.made)
        assertEquals(saver.workFolder, made.file.parentFile)
        assertTrue(made.file.length() > 0)
        assertEquals(arranger.workFolder, saver.workFolder)
        assertEquals((1..3).map { JobProgress(it, 3) }, progress)
    }

    @Test
    fun noPagesIsAProblemAndNothingIsSaved() = runTest {
        val error = runCatching { arrangePdfPages.arrange(bills, emptyList()) {} }.exceptionOrNull()

        assertTrue(error is IllegalArgumentException)
        assertNull(saver.name)
    }

    // Remove pages (task 5b.4) arranges the pages that stay.

    private val removePages: RemovePages
        get() = ArrangerRemovePages(
            WorkFolderArrangePdfPages(saver, arranger, FakeSettings(defaults), clock),
        )

    @Test
    fun removePagesKeepsTheOtherPagesInOrderAsTheyAre() = runTest {
        val five = pdf(3, "Bills.pdf", pageCount = 5)

        val made = removePages.remove(five, setOf(1, 3)) {}

        assertEquals(listOf(0, 2, 4).map { ArrangedPage.FromPdf(it) }, arranger.pages)
        assertEquals("Bills_pages_removed", saver.name)
        assertEquals("Bills_pages_removed.pdf", made.name)
        assertEquals(3, saver.made?.pageCount)
    }

    @Test
    fun removePagesNeedsAPageToRemoveAndAPageToKeep() = runTest {
        val two = pdf(4, "Bills.pdf", pageCount = 2)
        listOf(emptySet(), setOf(0, 1), setOf(2), setOf(-1)).forEach { pages ->
            val error = runCatching { removePages.remove(two, pages) {} }.exceptionOrNull()

            assertTrue("$pages", error is IllegalArgumentException)
        }
        assertNull(saver.name)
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

    /** Remembers what it was asked, writes a few bytes and reports each page. */
    private class FakeArranger : PdfArranger {
        var uri: String? = null
        var pages: List<ArrangedPage> = emptyList()
        var photoOptions: PdfOptions? = null
        var workFolder: File? = null

        override suspend fun arrange(
            uri: String,
            pages: List<ArrangedPage>,
            photoOptions: PdfOptions,
            output: OutputStream,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ) {
            this.uri = uri
            this.pages = pages
            this.photoOptions = photoOptions
            this.workFolder = workFolder
            pages.indices.forEach { onProgress(JobProgress(it + 1, pages.size)) }
            output.write("%PDF-arranged".toByteArray())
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
