package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfCreator
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Makes a PDF file from the user's photos ("Photos to PDF", PRD F1). */
interface PhotosToPdf {
    /**
     * Makes one PDF from [pages], one page at a time. [onProgress] is called before each page.
     *
     * The PDF stays in its job's work folder for now; task 1.4 saves it with a name.
     * If the job fails or is cancelled, nothing is left behind.
     * Run it with [JobRunner], which turns errors into simple messages.
     */
    suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        onProgress: (JobProgress) -> Unit,
    ): MadePdf
}

/** A finished PDF. */
data class MadePdf(
    val file: File,
    val pageCount: Int,
    val sizeBytes: Long,
)

/** [PhotosToPdf] that writes into a new work folder from [FileStore]. */
internal class WorkFolderPhotosToPdf @Inject constructor(
    private val fileStore: FileStore,
    private val pdfCreator: PdfCreator,
) : PhotosToPdf {
    override suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        onProgress: (JobProgress) -> Unit,
    ): MadePdf = withContext(Dispatchers.IO) {
        val folder = fileStore.newWorkFolder()
        var isFinished = false
        try {
            val pdf = File(folder, PDF_FILE_NAME)
            pdf.outputStream().buffered().use {
                pdfCreator.createFromImages(pages, options, it, folder, onProgress)
            }
            isFinished = true
            MadePdf(file = pdf, pageCount = pages.size, sizeBytes = pdf.length())
        } finally {
            // A failed or cancelled job leaves no half-made PDF behind (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            if (!isFinished) withContext(NonCancellable) { fileStore.deleteWorkFolder(folder) }
        }
    }

    private companion object {
        const val PDF_FILE_NAME = "output.pdf"
    }
}
