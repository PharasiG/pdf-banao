package io.github.zav.pdfbanao.core.model

/**
 * The small picture of a PDF's page: its first page, as in My PDFs (PRD F9), or any page, as in
 * "Take out pages" (PRD F13). Screens give this to the image loader (Coil), and the app draws the
 * page with `PdfRendererService`.
 *
 * @param sizeBytes the PDF's size, so a changed file gets a new picture instead of an old one.
 * @param pageIndex which page, from 0.
 */
data class PdfThumbnail(
    val pdfUri: String,
    val sizeBytes: Long,
    val pageIndex: Int = 0,
)
