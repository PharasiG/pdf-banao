package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject

/**
 * "Save to My PDFs" (question 14, decision 041): keeps a copy of a PDF another app sent, like
 * WhatsApp or the Files app, which let PDF Banao open it only while it is shown (decision 020).
 * Only when the user asks for it: no copy is made by itself (question 6).
 */
interface SaveToMyPdfs {
    /**
     * Copies the PDF at [uri] into `Documents/PDF Banao` under its own name ("Bill.pdf", or
     * "Bill (1).pdf" if that is taken; a dated name if the other app gave none) and adds the copy to
     * My PDFs, like a PDF the app made ([NewPdfSaver]). The other app's file is only read, never
     * changed. A PDF locked with a password stays locked. Run it with [JobRunner], which turns
     * errors into simple messages.
     *
     * @return the copy, as it is in My PDFs.
     * @throws io.github.zav.pdfbanao.core.pdf.UnreadablePdfException if it is not a PDF this phone
     *   can read: nothing is saved.
     * @throws java.io.FileNotFoundException if it is gone or can no longer be opened.
     */
    suspend fun save(uri: String): PdfDocumentInfo
}

/** [SaveToMyPdfs] with [NewPdfSaver]: the copy is made in a work folder, then saved. */
internal class WorkFolderSaveToMyPdfs @Inject constructor(
    private val saver: NewPdfSaver,
    private val files: PdfFiles,
    private val renderer: PdfRendererService,
    private val clock: Clock,
) : SaveToMyPdfs {
    override suspend fun save(uri: String): PdfDocumentInfo {
        val name = files.stateOf(uri)?.name?.let(PdfNames::clean).orEmpty()
            .ifEmpty { PdfNames.defaultName(LocalDateTime.now(clock)) }
        return saver.makeAndSave(name) { folder ->
            val copy = File(folder, COPY_FILE_NAME)
            files.copy(uri, copy)
            // Counted on the copy, which is the file My PDFs will have. A file that isn't a PDF
            // fails here, before anything is saved.
            val pages = renderer.pagesUnlessLocked(copy.toURI().toString())
            MadePdf(copy, pageCount = pages ?: 0, isLocked = pages == null)
        }
    }

    private companion object {
        const val COPY_FILE_NAME = "copy.pdf"
    }
}
