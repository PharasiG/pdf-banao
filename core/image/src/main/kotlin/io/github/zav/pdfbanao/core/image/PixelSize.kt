package io.github.zav.pdfbanao.core.image

import kotlin.math.roundToInt

/** A picture's width and height in pixels. */
internal data class PixelSize(
    val width: Int,
    val height: Int,
) {
    init {
        require(width > 0 && height > 0) { "Size must be more than 0, was $width × $height" }
    }

    /** The size after a quarter turn: width and height change places. */
    fun swapped(): PixelSize = PixelSize(width = height, height = width)

    /**
     * This size made just small enough to fit inside [limit], keeping its shape.
     * A picture that already fits keeps its size: it is never made bigger.
     */
    fun fitInside(limit: SizeLimit): PixelSize {
        val scale = minOf(
            limit.longSide.toDouble() / maxOf(width, height),
            limit.shortSide.toDouble() / minOf(width, height),
            1.0,
        )
        // Rounding can't go over the limit, because the limit is a whole number of pixels.
        return PixelSize(
            width = (width * scale).roundToInt().coerceIn(1, width),
            height = (height * scale).roundToInt().coerceIn(1, height),
        )
    }

    /**
     * How much to shrink this picture while reading it (BitmapFactory's `inSampleSize`): the biggest
     * power of 2 that still leaves at least [target] pixels both ways. Reading a photo at half size
     * needs a quarter of the memory. The last small step down to [target] is done afterwards, so the
     * picture never ends up with fewer pixels than asked for.
     */
    fun sampleSizeFor(target: PixelSize): Int {
        var sampleSize = 1
        while (width / (sampleSize * 2) >= target.width &&
            height / (sampleSize * 2) >= target.height
        ) {
            sampleSize *= 2
        }
        return sampleSize
    }
}
