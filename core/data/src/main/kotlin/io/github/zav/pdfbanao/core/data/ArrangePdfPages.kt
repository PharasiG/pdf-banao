package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfArranger
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** "Arrange PDF pages" (PRD F14): a new PDF with a PDF's pages arranged the way the user chose. */
interface ArrangePdfPages {
    /**
     * Makes a new PDF with [pages], in order: [document]'s pages (turned as asked; the ones left
     * out are not in it) and photos as pages, made with the default page size, margin and quality
     * from Settings. The PDF itself doesn't change (PRD §3.6). The new PDF is named after it, like
     * "Bills_arranged.pdf", and saved like every new PDF ([NewPdfSaver]). Run it with [JobRunner]
     * as a long job.
     *
     * @return the new PDF, as it is in My PDFs.
     * @throws IllegalArgumentException if there are no pages.
     */
    suspend fun arrange(
        document: PdfDocumentInfo,
        pages: List<ArrangedPage>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/** [ArrangePdfPages] with [PdfArranger], saved by [NewPdfSaver]. */
internal class WorkFolderArrangePdfPages @Inject constructor(
    private val saver: NewPdfSaver,
    private val arranger: PdfArranger,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : ArrangePdfPages {
    override suspend fun arrange(
        document: PdfDocumentInfo,
        pages: List<ArrangedPage>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        require(pages.isNotEmpty()) { "A PDF needs a page" }
        // Photos are made like "Photos to PDF" with the user's defaults, but never squeezed to a size.
        val photoOptions = settings.defaultPdfOptions.first().copy(targetSizeBytes = null)
        return saver.makeAndSave(arrangedName(document)) { folder ->
            val file = File(folder, ARRANGED_FILE_NAME)
            file.outputStream().buffered().use {
                arranger.arrange(document.uri, pages, photoOptions, it, folder, onProgress)
            }
            MadePdf(file, pages.size)
        }
    }

    /** "Bills_arranged" after the PDF, or a dated name if its name has nothing usable. */
    private fun arrangedName(document: PdfDocumentInfo): String {
        val base = PdfNames.clean(document.name.withoutPdfEnding())
        return if (base.isEmpty()) {
            PdfNames.defaultName(LocalDateTime.now(clock))
        } else {
            PdfNames.clean(base + ARRANGED_ENDING)
        }
    }

    private companion object {
        const val ARRANGED_FILE_NAME = "arranged.pdf"

        /** Not translated: it is part of a file name, like "_joined" (decision 022). */
        const val ARRANGED_ENDING = "_arranged"
    }
}
