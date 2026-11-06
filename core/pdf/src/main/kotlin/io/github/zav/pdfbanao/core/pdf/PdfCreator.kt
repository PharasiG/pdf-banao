package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.File
import java.io.OutputStream

/** Makes new PDFs (docs/ARCHITECTURE.md §3). The PdfBox version is [PdfBoxCreator]. */
interface PdfCreator {
    /**
     * Makes a PDF with one page per photo in [pages], in the same order, and writes it to [output].
     *
     * Pages are made one at a time, so only one photo is in memory at once (ARCHITECTURE §6).
     * [onProgress] is called just before each page is made. Unfinished pages are kept in a
     * temporary file in [workFolder], not in memory, and that file is deleted at the end.
     *
     * To stop, cancel the coroutine. It stops before the next page and writes nothing to [output].
     * Runs off the main thread by itself.
     *
     * @param encoding how the photos are stored: the quality's own, unless the target-size search
     *   tries another (decision 011).
     *
     * @throws java.io.FileNotFoundException if a photo is gone or can no longer be opened.
     * @throws SecurityException if the app is no longer allowed to open a photo.
     * @throws io.github.zav.pdfbanao.core.image.UnreadablePhotoException if a file is not a
     *   photo this phone can read.
     * @throws java.io.IOException if the PDF can't be written (for example, the phone is full).
     */
    suspend fun createFromImages(
        pages: List<PageSource>,
        options: PdfOptions,
        output: OutputStream,
        workFolder: File,
        encoding: PageEncoding = options.quality.encoding,
        onProgress: (JobProgress) -> Unit,
    )

    /**
     * Makes a one-page A4 PDF of [card] (PRD F8): the front above the back, at the card's real
     * size, or bigger with [IdCard.makeBigger]. See [layoutIdCard].
     *
     * The sides are made one at a time, and [onProgress] is called just before each one.
     * [encoding] sets the photos' DPI on the printed page and their JPEG quality. Otherwise the
     * same as [createFromImages], with the same exceptions.
     */
    suspend fun createIdCard(
        card: IdCard,
        output: OutputStream,
        workFolder: File,
        encoding: PageEncoding,
        onProgress: (JobProgress) -> Unit,
    )
}
