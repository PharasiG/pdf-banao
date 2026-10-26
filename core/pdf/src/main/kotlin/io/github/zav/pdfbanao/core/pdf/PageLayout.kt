package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.PdfOptions
import kotlin.math.min
import kotlin.math.roundToInt

/** Points (the unit PDFs use) in one inch. */
private const val POINTS_PER_INCH = 72f

/**
 * The biggest a photo needs to be for these options: the space inside the margins, at the
 * quality's DPI. More pixels would only make the file bigger without looking sharper.
 *
 * Example: A4 with the small margin at Medium (200 DPI) is 1554 × 2239 pixels.
 * See docs/decisions/006-making-the-pdf.md.
 */
internal fun PdfOptions.photoSizeLimit(): SizeLimit {
    fun pixels(sidePoints: Float): Int =
        ((sidePoints - 2 * margin.points) / POINTS_PER_INCH * quality.dotsPerInch).roundToInt()
    return SizeLimit(
        longSide = pixels(pageSize.longSidePoints),
        shortSide = pixels(pageSize.shortSidePoints),
    )
}

/**
 * Where a photo goes on its page. All values are in points. PDF pages count from the bottom-left
 * corner, so [photoBottom] is the space below the photo.
 */
internal data class PageLayout(
    val pageWidth: Float,
    val pageHeight: Float,
    val photoLeft: Float,
    val photoBottom: Float,
    val photoWidth: Float,
    val photoHeight: Float,
)

/**
 * Lays out a [photoWidth] × [photoHeight] photo (any unit, only the shape matters) on a page.
 *
 * A landscape photo gets a landscape page, any other photo a portrait page (PRD F4). The photo is
 * made as big as fits inside the margins, keeping its shape, and is centred on the page.
 */
internal fun layoutPage(
    photoWidth: Int,
    photoHeight: Int,
    options: PdfOptions,
): PageLayout {
    require(photoWidth > 0 && photoHeight > 0) { "Empty photo: $photoWidth × $photoHeight" }
    val isLandscape = photoWidth > photoHeight
    val size = options.pageSize
    val pageWidth = if (isLandscape) size.longSidePoints else size.shortSidePoints
    val pageHeight = if (isLandscape) size.shortSidePoints else size.longSidePoints

    val margin = options.margin.points
    val scale = min(
        (pageWidth - 2 * margin) / photoWidth,
        (pageHeight - 2 * margin) / photoHeight,
    )
    val width = photoWidth * scale
    val height = photoHeight * scale
    return PageLayout(
        pageWidth = pageWidth,
        pageHeight = pageHeight,
        photoLeft = (pageWidth - width) / 2,
        photoBottom = (pageHeight - height) / 2,
        photoWidth = width,
        photoHeight = height,
    )
}
