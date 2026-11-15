package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.Serializable

/**
 * How sharp the photos of "PDF to photos" are (PRD F16: normal / high, decision 027).
 *
 * @property dotsPerInch how many pixels each inch of the page gets. Very big pages (posters) get
 *   fewer, so a photo still fits in a cheap phone's memory.
 * @property jpegQuality how much detail the JPEG keeps, from 0 (smallest file) to 100.
 */
@Serializable
enum class PhotoQuality(
    val dotsPerInch: Int,
    val jpegQuality: Int,
) {
    /** Good for WhatsApp and reading on a phone: an A4 page is 1240 × 1754 pixels. */
    Normal(dotsPerInch = 150, jpegQuality = 85),

    /** For printing or zooming in: an A4 page is 2480 × 3508 pixels. */
    High(dotsPerInch = 300, jpegQuality = 90),
}
