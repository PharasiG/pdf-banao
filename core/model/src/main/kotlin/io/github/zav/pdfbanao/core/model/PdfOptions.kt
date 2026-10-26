package io.github.zav.pdfbanao.core.model

/**
 * How a PDF made from photos looks (PRD F4). The defaults are the ones PRD F4 asks for:
 * A4, small margin, medium quality. Task 2.3 adds the options sheet and the target size.
 */
data class PdfOptions(
    val pageSize: PageSize = PageSize.A4,
    val margin: Margin = Margin.Small,
    val quality: Quality = Quality.Medium,
)

/**
 * The paper size, in points (1/72 inch, the unit PDFs use). Each page turns by itself: a
 * landscape photo gets a landscape page (PRD F4), so only the short and long sides are given.
 */
enum class PageSize(
    val shortSidePoints: Float,
    val longSidePoints: Float,
) {
    /** 210 × 297 mm. */
    A4(shortSidePoints = 595.28f, longSidePoints = 841.89f),

    /** 8.5 × 11 inches. */
    Letter(shortSidePoints = 612f, longSidePoints = 792f),

    /** 8.5 × 14 inches. */
    Legal(shortSidePoints = 612f, longSidePoints = 1008f),
}

/** The empty space around the photo on each side of the page, in points (1/72 inch). */
enum class Margin(
    val points: Float,
) {
    None(points = 0f),

    /** About 6 mm. */
    Small(points = 18f),

    /** About 13 mm (half an inch). */
    Big(points = 36f),
}

/**
 * How sharp the photos are in the PDF, and so how big the file is (docs/ARCHITECTURE.md §6).
 *
 * @property dotsPerInch how many pixels of the photo are kept per inch of printed photo.
 * @property jpegQuality how much detail the JPEG keeps, from 0 (smallest file) to 100.
 */
enum class Quality(
    val dotsPerInch: Int,
    val jpegQuality: Int,
) {
    High(dotsPerInch = 300, jpegQuality = 85),
    Medium(dotsPerInch = 200, jpegQuality = 75),

    /** "Small file" on screen (PRD F4). */
    Small(dotsPerInch = 150, jpegQuality = 60),
}
