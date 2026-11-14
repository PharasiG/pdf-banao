package io.github.zav.pdfbanao.core.model

/**
 * The small picture of a PDF's first page, as in My PDFs (PRD F9). Screens give this to the image
 * loader (Coil), and the app draws the page with `PdfRendererService`.
 *
 * @param sizeBytes the PDF's size, so a changed file gets a new picture instead of an old one.
 */
data class PdfThumbnail(
    val pdfUri: String,
    val sizeBytes: Long,
)
