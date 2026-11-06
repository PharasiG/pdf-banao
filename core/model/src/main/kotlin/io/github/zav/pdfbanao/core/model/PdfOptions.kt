package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.Serializable

/**
 * How a PDF made from photos looks (PRD F4). The defaults are the ones PRD F4 asks for:
 * A4, small margin, medium quality, no size limit.
 *
 * Serializable, so the Arrange pages screen can save the user's choice (decision 011).
 */
@Serializable
data class PdfOptions(
    val pageSize: PageSize = PageSize.A4,
    val margin: Margin = Margin.Small,
    val quality: Quality = Quality.Medium,
    /**
     * The biggest the PDF may be, in bytes (1 KB = 1000 bytes), like "under 200 KB" for an upload
     * form. Null: no limit. The app lowers the quality until the PDF fits (decision 011).
     */
    val targetSizeBytes: Long? = null,
) {
    init {
        require(targetSizeBytes == null || targetSizeBytes > 0) {
            "targetSizeBytes must be more than 0, was $targetSizeBytes"
        }
    }
}

/**
 * How a photo is stored on a page: how many pixels per inch of the page it keeps, and how much
 * detail its JPEG keeps (0 to 100). Each [Quality] has one; the target-size search tries others.
 */
data class PageEncoding(
    val dotsPerInch: Int,
    val jpegQuality: Int,
) {
    init {
        require(dotsPerInch > 0) { "dotsPerInch must be more than 0, was $dotsPerInch" }
        require(jpegQuality in 0..MAX_JPEG_QUALITY) {
            "jpegQuality must be 0 to $MAX_JPEG_QUALITY, was $jpegQuality"
        }
    }
}

/** The best JPEG quality: keeps the most detail. */
private const val MAX_JPEG_QUALITY = 100

/**
 * The paper size, in points (1/72 inch, the unit PDFs use). Each page turns by itself: a
 * landscape photo gets a landscape page (PRD F4), so only the short and long sides are given.
 */
@Serializable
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

    /**
     * Each page has the shape of its photo, with the margin around it. The photo is made as big as
     * it would be on A4 (the sides here), so the file is about as big as with A4.
     */
    SameAsPhoto(shortSidePoints = 595.28f, longSidePoints = 841.89f),
}

/** The empty space around the photo on each side of the page, in points (1/72 inch). */
@Serializable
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
@Serializable
enum class Quality(
    val dotsPerInch: Int,
    val jpegQuality: Int,
) {
    High(dotsPerInch = 300, jpegQuality = 85),
    Medium(dotsPerInch = 200, jpegQuality = 75),

    /** "Small file" on screen (PRD F4). */
    Small(dotsPerInch = 150, jpegQuality = 60),
    ;

    val encoding: PageEncoding get() = PageEncoding(dotsPerInch, jpegQuality)
}
