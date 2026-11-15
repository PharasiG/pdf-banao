package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

// Sizes for "Make PDF smaller" (PRD F11) and "PDF to photos" (PRD F16): how many pixels a
// picture or a redrawn page needs.

/**
 * The most pixels a picture on a [widthPoints] × [heightPoints] page needs at [dotsPerInch]: as
 * if it filled the whole page. A picture drawn smaller keeps a few more pixels than it needs,
 * which is safe. Very big pages (posters) get at most [MAX_PICTURE_PIXELS], so the picture still
 * fits in a cheap phone's memory.
 */
internal fun pictureLimit(
    widthPoints: Float,
    heightPoints: Float,
    dotsPerInch: Int,
): SizeLimit {
    val longPixels = pixels(max(widthPoints, heightPoints), dotsPerInch)
    val shortPixels = pixels(min(widthPoints, heightPoints), dotsPerInch)
    val area = longPixels.toDouble() * shortPixels
    if (area <= MAX_PICTURE_PIXELS) return SizeLimit(longPixels, shortPixels)
    val factor = sqrt(MAX_PICTURE_PIXELS / area)
    return SizeLimit(
        longSide = (longPixels * factor).toInt().coerceAtLeast(1),
        shortSide = (shortPixels * factor).toInt().coerceAtLeast(1),
    )
}

/** The size, in pixels, to draw a [widthPoints] × [heightPoints] page as one picture. */
internal fun redrawSize(
    widthPoints: Float,
    heightPoints: Float,
    dotsPerInch: Int,
): PixelSize {
    val width = pixels(widthPoints, dotsPerInch)
    val height = pixels(heightPoints, dotsPerInch)
    val area = width.toDouble() * height
    if (area <= MAX_PICTURE_PIXELS) return PixelSize(width, height)
    val factor = sqrt(MAX_PICTURE_PIXELS / area)
    return PixelSize(
        width = (width * factor).toInt().coerceAtLeast(1),
        height = (height * factor).toInt().coerceAtLeast(1),
    )
}

/** A picture's width and height in pixels. */
internal data class PixelSize(
    val width: Int,
    val height: Int,
)

/**
 * How much a [width] × [height] picture must shrink to fit inside [limit] (its long side within
 * the long side, its short side within the short side): 1 if it already fits.
 */
internal fun scaleToFit(
    width: Int,
    height: Int,
    limit: SizeLimit,
): Float {
    require(width > 0 && height > 0) { "Empty picture: $width × $height" }
    val scale = min(
        limit.longSide.toFloat() / max(width, height),
        limit.shortSide.toFloat() / min(width, height),
    )
    return min(scale, 1f)
}

/** [width] × [height] made [scale] times as big, at least 1 pixel each way. */
internal fun scaled(
    width: Int,
    height: Int,
    scale: Float,
): PixelSize = PixelSize(
    width = (width * scale).roundToInt().coerceAtLeast(1),
    height = (height * scale).roundToInt().coerceAtLeast(1),
)

/**
 * For Android's JPEG reader: the biggest power of 2 to read only every so many pixels, so that
 * a picture that must shrink by [scale] is read still at least as big as it needs to be.
 */
internal fun jpegSampleSize(scale: Float): Int {
    var sample = 1
    while (sample * 2 * scale <= 1f) sample *= 2
    return sample
}

/**
 * For pictures the app reads itself: how many pixels each way go into one, so that a picture
 * that must shrink by [scale] is still at least as big as it needs to be.
 */
internal fun averagingStep(scale: Float): Int = (1f / scale).toInt().coerceAtLeast(1)

private fun pixels(
    points: Float,
    dotsPerInch: Int,
): Int = (points / POINTS_PER_INCH * dotsPerInch).roundToInt().coerceAtLeast(1)

/**
 * About 8.8 million pixels (35 MB in memory): what A4 needs at 300 DPI, the most the app ever
 * uses (2480 × 3508), so only pages bigger than A4 are limited.
 */
internal const val MAX_PICTURE_PIXELS = 8_800_000.0
