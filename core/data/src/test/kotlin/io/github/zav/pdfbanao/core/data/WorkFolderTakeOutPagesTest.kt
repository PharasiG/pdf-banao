package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfSplitter
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderTakeOutPagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val splitter = FakeSplitter()
    private val saver = FakeSaver()
    private val clock = Clock.fixed(Instant.parse("2026-11-15T10:30:00Z"), ZoneOffset.UTC)
    private val takeOutPages = WorkFolderTakeOutPages(saver, splitter, clock)

    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://media/external_primary/file/1",
        name = "Bills.pdf",
        sizeBytes = 900_000,
        pageCount = 5,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    @Test
    fun theChosenPagesBecomeOnePdfInPageOrder() = runTest {
        val made = takeOutPages.takeOut(bills, PagesToTakeOut.Chosen(setOf(4, 1, 2))) {}

        assertEquals(listOf(listOf(1, 2, 4)), splitter.parts)
        assertEquals(listOf("Bills_pages"), saver.names)
        assertEquals(listOf(3), saver.made.map { it.pageCount })
        assertEquals(listOf("Bills_pages.pdf"), made.map { it.name })
    }

    @Test
    fun oneChosenPageIsNamedAfterIt() = runTest {
        takeOutPages.takeOut(bills, PagesToTakeOut.Chosen(setOf(2))) {}

        assertEquals(listOf("Bills_page_3"), saver.names)
    }

    @Test
    fun eachPageBecomesItsOwnPdf() = runTest {
        takeOutPages.takeOut(bills, PagesToTakeOut.EachPage) {}

        assertEquals((0..4).map { listOf(it) }, splitter.parts)
        assertEquals((1..5).map { "Bills_page_$it" }, saver.names)
    }

    @Test
    fun everyFewPagesMakeParts() = runTest {
        takeOutPages.takeOut(bills, PagesToTakeOut.EveryFew(pagesEach = 2)) {}

        assertEquals(listOf(listOf(0, 1), listOf(2, 3), listOf(4)), splitter.parts)
        assertEquals(listOf("Bills_part_1", "Bills_part_2", "Bills_part_3"), saver.names)
        assertEquals(listOf(2, 2, 1), saver.made.map { it.pageCount })
    }

    @Test
    fun noChosenPagesIsAProblem() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                takeOutPages.takeOut(bills, PagesToTakeOut.Chosen(emptySet())) {}
            }
        }
    }

    @Test
    fun theProgressComesFromTheSplitter() = runTest {
        val progress = mutableListOf<JobProgress>()

        takeOutPages.takeOut(bills, PagesToTakeOut.Chosen(setOf(0, 1))) { progress += it }

        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun partsLeaveOutPagesThePdfDoesNotHave() {
        assertEquals(
            listOf(listOf(0, 1)),
            PagesToTakeOut.Chosen(setOf(0, 1, 7)).parts(pageCount = 5),
        )
        assertEquals(emptyList<List<Int>>(), PagesToTakeOut.Chosen(emptySet()).parts(pageCount = 5))
    }

    /** Writes a small file per part and reports each page. */
    private class FakeSplitter : PdfSplitter {
        var parts: List<List<Int>> = emptyList()

        override suspend fun split(
            uri: String,
            parts: List<List<Int>>,
            workFolder: File,
            onProgress: (JobProgress) -> Unit,
        ): List<File> {
            this.parts = parts
            val total = parts.sumOf { it.size }
            var done = 0
            return parts.mapIndexed { index, pages ->
                pages.forEach { _ -> onProgress(JobProgress(++done, total)) }
                File(workFolder, "part-$index.pdf").apply { writeText("%PDF-$index") }
            }
        }
    }

    /** Calls `make` with a real folder and remembers the names and what was made. */
    private inner class FakeSaver : NewPdfSaver {
        var names: List<String> = emptyList()
        var made: List<MadePdf> = emptyList()

        override suspend fun makeAndSave(
            name: String,
            make: suspend (workFolder: File) -> MadePdf,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun makeAndSaveSeveral(
            names: List<String>,
            make: suspend (workFolder: File) -> List<MadePdf>,
        ): List<PdfDocumentInfo> {
            this.names = names
            made = make(folder.newFolder())
            return names.zip(made) { name, pdf ->
                bills.copy(name = "$name.pdf", pageCount = pdf.pageCount)
            }
        }
    }
}
