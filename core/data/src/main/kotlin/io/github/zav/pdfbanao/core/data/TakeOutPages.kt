package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfSplitter
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject

/** What "Take out pages" makes from a PDF (PRD F13). */
sealed interface PagesToTakeOut {
    /** The pages the user tapped (from 0), in page order, as one new PDF. */
    data class Chosen(
        val pages: Set<Int>,
    ) : PagesToTakeOut

    /** Every page as its own PDF. */
    data object EachPage : PagesToTakeOut

    /** One PDF for every [pagesEach] pages, in order; the last one may have fewer. */
    data class EveryFew(
        val pagesEach: Int,
    ) : PagesToTakeOut

    /** The pages (from 0) of each new PDF, for a PDF of [pageCount] pages. */
    fun parts(pageCount: Int): List<List<Int>> = when (this) {
        is Chosen -> listOf(
            pages.filter {
                it in 0 until pageCount
            }.sorted(),
        ).filter { it.isNotEmpty() }

        EachPage -> (0 until pageCount).map { listOf(it) }

        is EveryFew -> (0 until pageCount).chunked(pagesEach.coerceAtLeast(1))
    }
}

/** "Take out pages" (PRD F13): new PDFs with some of a PDF's pages. */
interface TakeOutPages {
    /**
     * Makes the new PDFs [what] asks for from [document]'s pages, and saves them like every new
     * PDF ([NewPdfSaver]). The PDF itself doesn't change (PRD §3.6). They are named after it:
     * "Bills_pages.pdf" (the chosen pages; "Bills_page_3.pdf" for one page), "Bills_page_1.pdf"…
     * (each page), "Bills_part_1.pdf"… (every few pages). Run it with [JobRunner] as a long job.
     *
     * @return the new PDFs, as they are in My PDFs, in page order.
     * @throws IllegalArgumentException if there are no pages to take out.
     */
    suspend fun takeOut(
        document: PdfDocumentInfo,
        what: PagesToTakeOut,
        onProgress: (JobProgress) -> Unit,
    ): List<PdfDocumentInfo>
}

/** [TakeOutPages] with [PdfSplitter], saved by [NewPdfSaver]. */
internal class WorkFolderTakeOutPages @Inject constructor(
    private val saver: NewPdfSaver,
    private val splitter: PdfSplitter,
    private val clock: Clock,
) : TakeOutPages {
    override suspend fun takeOut(
        document: PdfDocumentInfo,
        what: PagesToTakeOut,
        onProgress: (JobProgress) -> Unit,
    ): List<PdfDocumentInfo> {
        val parts = what.parts(document.pageCount)
        require(parts.isNotEmpty()) { "No pages to take out" }
        return saver.makeAndSaveSeveral(names(document, what, parts)) { folder ->
            val files = splitter.split(document.uri, parts, folder, onProgress)
            files.zip(parts) { file, pages -> MadePdf(file, pages.size) }
        }
    }

    private fun names(
        document: PdfDocumentInfo,
        what: PagesToTakeOut,
        parts: List<List<Int>>,
    ): List<String> {
        val base = PdfNames.clean(document.name.withoutPdfEnding())
            .ifEmpty { PdfNames.defaultName(LocalDateTime.now(clock)) }
        // Not translated: they are part of file names, like "_joined" (decision 022).
        val endings = when (what) {
            is PagesToTakeOut.Chosen -> {
                val pages = parts.single()
                listOf(if (pages.size == 1) "_page_${pages.single() + 1}" else "_pages")
            }

            PagesToTakeOut.EachPage -> parts.map { "_page_${it.single() + 1}" }

            is PagesToTakeOut.EveryFew -> parts.indices.map { "_part_${it + 1}" }
        }
        return endings.map { PdfNames.clean(base + it) }
    }
}
