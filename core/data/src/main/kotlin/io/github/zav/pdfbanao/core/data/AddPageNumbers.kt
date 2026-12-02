package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfStamper
import java.io.File
import java.time.Clock
import javax.inject.Inject

/** "Add page numbers" (task 5b.9, PRD F22): "1, 2, 3…" on every page. */
interface AddPageNumbers {
    /**
     * Makes a new PDF from [document] with each page's number at [place]. The PDF itself doesn't
     * change. The new PDF is named after it, like "Report_numbered.pdf", and saved like every new
     * PDF ([NewPdfSaver]). Run it with [JobRunner].
     */
    suspend fun add(
        document: PdfDocumentInfo,
        place: PageNumberPlace,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/** [AddPageNumbers] with [PdfStamper], saved by [NewPdfSaver]. */
internal class StamperAddPageNumbers @Inject constructor(
    private val saver: NewPdfSaver,
    private val stamper: PdfStamper,
    private val clock: Clock,
) : AddPageNumbers {
    override suspend fun add(
        document: PdfDocumentInfo,
        place: PageNumberPlace,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo = saver.makeAndSave(nameAfter(document, NUMBERED_ENDING, clock)) { folder ->
        val file = File(folder, NUMBERED_FILE_NAME)
        file.outputStream().buffered().use {
            stamper.numberPages(document.uri, place, it, folder, onProgress)
        }
        MadePdf(file, document.pageCount)
    }

    private companion object {
        const val NUMBERED_FILE_NAME = "numbered.pdf"

        /** Not translated: it is part of a file name, like "_arranged" (decision 022). */
        const val NUMBERED_ENDING = "_numbered"
    }
}
