package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import javax.inject.Inject

/** "Remove pages" (task 5b.4, PRD F13): a new PDF without the pages the user doesn't want. */
interface RemovePages {
    /**
     * Makes a new PDF with every page of [document] except [pageIndexes] (from 0), in order and as
     * they are. The PDF itself doesn't change (PRD §3.6). The new PDF is named after it, like
     * "Bills_pages_removed.pdf", and saved like every new PDF ([NewPdfSaver]). Run it with
     * [JobRunner] as a long job.
     *
     * @return the new PDF, as it is in My PDFs.
     * @throws IllegalArgumentException if no page is removed, every page is, or a page isn't in
     *   the PDF.
     */
    suspend fun remove(
        document: PdfDocumentInfo,
        pageIndexes: Set<Int>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/**
 * [RemovePages] with "Arrange PDF pages" given only the pages that stay, so the new PDF keeps
 * everything those pages have (bookmarks and links too, decision 024).
 */
internal class ArrangerRemovePages @Inject constructor(
    private val arrange: WorkFolderArrangePdfPages,
) : RemovePages {
    override suspend fun remove(
        document: PdfDocumentInfo,
        pageIndexes: Set<Int>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        require(pageIndexes.isNotEmpty()) { "No page to remove" }
        require(pageIndexes.all { it in 0 until document.pageCount }) {
            "Pages $pageIndexes are not all in a PDF of ${document.pageCount} pages"
        }
        val kept = (0 until document.pageCount).filterNot { it in pageIndexes }
        require(kept.isNotEmpty()) { "A PDF needs a page" }
        return arrange.arrange(
            document = document,
            pages = kept.map { ArrangedPage.FromPdf(it) },
            nameEnding = REMOVED_ENDING,
            onProgress = onProgress,
        )
    }

    private companion object {
        /** Not translated: it is part of a file name, like "_arranged" (decision 022). */
        const val REMOVED_ENDING = "_pages_removed"
    }
}
