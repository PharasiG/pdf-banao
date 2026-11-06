package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfCreator
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Makes a PDF file from the user's photos ("Photos to PDF", PRD F1). */
interface PhotosToPdf {
    /**
     * Makes one PDF from [pages], one page at a time, saves it in `Documents/PDF Banao` as
     * "[name].pdf" ([PdfFolder]) and adds it to My PDFs ([DocumentRepository]).
     * [onProgress] is called before each page.
     *
     * [name] is cleaned with [PdfNames.clean]. If nothing is left, the PDF gets
     * [PdfNames.defaultName]. If the job fails or is cancelled before the PDF is saved, nothing is
     * left behind. Run it with [JobRunner], which turns errors into simple messages.
     *
     * @return the saved PDF, as it is in My PDFs. Its name may end in " (1)" if [name] was taken.
     */
    suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/**
 * [PhotosToPdf] that makes the PDF in a new work folder from [FileStore], then copies it into the
 * [PdfFolder]. The work folder is deleted at the end, whatever happens.
 */
internal class WorkFolderPhotosToPdf @Inject constructor(
    private val fileStore: FileStore,
    private val pdfCreator: PdfCreator,
    private val pdfFolder: PdfFolder,
    private val documents: DocumentRepository,
    private val clock: Clock,
) : PhotosToPdf {
    override suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo = withContext(Dispatchers.IO) {
        val fileName = PdfNames.clean(name).ifEmpty {
            PdfNames.defaultName(LocalDateTime.now(clock))
        }
        val folder = fileStore.newWorkFolder()
        try {
            val pdf = File(folder, PDF_FILE_NAME)
            pdf.outputStream().buffered().use {
                pdfCreator.createFromImages(pages, options, it, folder, onProgress)
            }
            val saved = pdfFolder.save(pdf, fileName)
            // The PDF is in the folder now, so it goes into My PDFs even if Cancel comes now.
            withContext(NonCancellable) { documents.addCreated(saved, pageCount = pages.size) }
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            // NonCancellable: after Cancel, this clean-up must still run.
            withContext(NonCancellable) { fileStore.deleteWorkFolder(folder) }
        }
    }

    private companion object {
        const val PDF_FILE_NAME = "output.pdf"
    }
}
