package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.pdf.PdfCreator
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkFolderPhotosToPdfTest {
    @get:Rule
    val cacheDir = TemporaryFolder()

    private val pages = listOf(PageSource("content://photo/1"), PageSource("content://photo/2"))
    private val pdfCreator = FakePdfCreator()
    private val photosToPdf by lazy { WorkFolderPhotosToPdf(FileStore(cacheDir.root), pdfCreator) }

    private fun workFolders(): List<File> =
        File(cacheDir.root, "work").listFiles().orEmpty().toList()

    @Test
    fun makesThePdfInItsOwnWorkFolder() = runTest {
        val made = photosToPdf.makePdf(pages, PdfOptions()) {}

        assertEquals(listOf(made.file.parentFile), workFolders())
        assertEquals(FakePdfCreator.CONTENT, made.file.readText())
        assertEquals(2, made.pageCount)
        assertEquals(FakePdfCreator.CONTENT.length.toLong(), made.sizeBytes)
    }

    @Test
    fun givesThePagesOptionsAndWorkFolderToTheCreator() = runTest {
        val options = PdfOptions(quality = Quality.High)

        val made = photosToPdf.makePdf(pages, options) {}

        assertEquals(pages, pdfCreator.pages)
        assertEquals(options, pdfCreator.options)
        assertEquals(made.file.parentFile, pdfCreator.workFolder)
    }

    @Test
    fun passesProgressOn() = runTest {
        val progress = mutableListOf<JobProgress>()

        photosToPdf.makePdf(pages, PdfOptions()) { progress += it }

        assertEquals(listOf(JobProgress(1, 2), JobProgress(2, 2)), progress)
    }

    @Test
    fun eachPdfGetsANewFolder() = runTest {
        val first = photosToPdf.makePdf(pages, PdfOptions()) {}
        val second = photosToPdf.makePdf(pages, PdfOptions()) {}

        assertNotEquals(first.file.parentFile, second.file.parentFile)
    }

    @Test
    fun failureLeavesNothingBehind() = runTest {
        pdfCreator.failure = IOException("write failed: ENOSPC")

        val result = runCatching { photosToPdf.makePdf(pages, PdfOptions()) {} }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun cancelLeavesNothingBehind() = runTest {
        pdfCreator.waitForCancel = true
        val job = launch { photosToPdf.makePdf(pages, PdfOptions()) {} }
        pdfCreator.started.await()
        assertEquals(1, workFolders().size)

        job.cancel()
        job.join()

        assertEquals(emptyList<File>(), workFolders())
    }

    @Test
    fun cleanUpDeletesEveryWorkFolder() = runTest {
        photosToPdf.makePdf(pages, PdfOptions()) {}
        photosToPdf.makePdf(pages, PdfOptions()) {}

        FileStore(cacheDir.root).deleteAllWorkFolders()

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
}
