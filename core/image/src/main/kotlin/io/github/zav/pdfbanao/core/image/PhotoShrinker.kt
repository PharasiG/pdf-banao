package io.github.zav.pdfbanao.core.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.annotation.WorkerThread
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import io.github.zav.pdfbanao.core.model.PageSource
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.roundToInt

/** What [PhotoShrinker.shrink] made. */
sealed interface ShrinkResult {
    /** A JPEG of at most the bytes asked for, [width] × [height] pixels. */
    class Fits(
        val jpeg: ByteArray,
        val width: Int,
        val height: Int,
    ) : ShrinkResult

    /** Even the smallest try was bigger than asked: [smallestBytes]. */
    data class TooBig(
        val smallestBytes: Long,
    ) : ShrinkResult
}

/**
 * "Make photo smaller" (task 5b.6, decision 037): a photo as a JPEG under a size, like the "photo
 * under 50 KB" that exam and job websites ask for.
 *
 * It keeps the picture as clear as it can: first the best JPEG quality that fits (from 92 down to
 * 50), and only if even 50 is too big, fewer pixels (a quarter less each time) and then lower
 * qualities, down to a photo 160 pixels long. Each try is made in memory; the photo is read from
 * its file only once.
 */
class PhotoShrinker @Inject constructor(
    private val images: ImageProcessor,
) {
    /**
     * Makes [photo] (turned, cut and coloured as the user chose; Black & white makes a signature's
     * paper white) a JPEG of at most [maxBytes].
     *
     * @param exactWidth with [exactHeight]: exactly this many pixels, the photo cut to that shape
     *   from its middle (forms that ask for "200 × 230 pixels"). Null: the photo keeps its shape.
     * @param dotsPerInch written into the JPEG, for a size asked in cm; null to leave it out.
     * @throws java.io.FileNotFoundException if the photo is gone.
     * @throws UnreadablePhotoException if the file is not a photo this phone can read.
     */
    @WorkerThread
    fun shrink(
        photo: PageSource,
        maxBytes: Long,
        exactWidth: Int? = null,
        exactHeight: Int? = null,
        dotsPerInch: Int? = null,
    ): ShrinkResult {
        require(maxBytes > 0) { "maxBytes must be more than 0, was $maxBytes" }
        require((exactWidth == null) == (exactHeight == null)) { "Give both sides or neither" }
        val longest = if (exactWidth != null && exactHeight != null) {
            // Enough pixels to cut the exact size from, even from a photo of another shape.
            (max(exactWidth, exactHeight) * EXACT_READ_FACTOR).coerceAtMost(MAX_LONG_SIDE)
        } else {
            MAX_LONG_SIDE
        }
        val decoded = images.decode(photo, SizeLimit(longSide = longest, shortSide = longest))
        return try {
            if (exactWidth != null && exactHeight != null) {
                val exact = decoded.cutTo(exactWidth, exactHeight)
                try {
                    fitExact(exact, maxBytes, dotsPerInch)
                } finally {
                    if (exact !== decoded) exact.recycle()
                }
            } else {
                fitFree(decoded, maxBytes, dotsPerInch)
            }
        } finally {
            decoded.recycle()
        }
    }

    /** The best quality that fits at exactly this size, or how small the lowest quality got. */
    private fun fitExact(
        bitmap: Bitmap,
        maxBytes: Long,
        dotsPerInch: Int?,
    ): ShrinkResult {
        val jpeg = bestQuality(bitmap, maxBytes, LOWEST_QUALITY, dotsPerInch)
            ?: return ShrinkResult.TooBig(encode(bitmap, LOWEST_QUALITY, dotsPerInch).size.toLong())
        return ShrinkResult.Fits(jpeg, bitmap.width, bitmap.height)
    }

    /** Good quality with fewer pixels first; low quality only at the smallest size. */
    private fun fitFree(
        decoded: Bitmap,
        maxBytes: Long,
        dotsPerInch: Int?,
    ): ShrinkResult {
        var current = decoded
        try {
            while (true) {
                val isSmallest = max(current.width, current.height) <= MIN_LONG_SIDE
                val lowest = if (isSmallest) LOWEST_QUALITY else GOOD_QUALITY
                bestQuality(current, maxBytes, lowest, dotsPerInch)?.let {
                    return ShrinkResult.Fits(it, current.width, current.height)
                }
                if (isSmallest) {
                    return ShrinkResult.TooBig(
                        encode(current, LOWEST_QUALITY, dotsPerInch).size.toLong(),
                    )
                }
                val scale = max(
                    SCALE_STEP,
                    MIN_LONG_SIDE / max(current.width, current.height).toFloat(),
                )
                val smaller = current.scale(
                    (current.width * scale).roundToInt().coerceAtLeast(1),
                    (current.height * scale).roundToInt().coerceAtLeast(1),
                )
                if (current !== decoded) current.recycle()
                current = smaller
            }
        } finally {
            if (current !== decoded) current.recycle()
        }
    }

    /**
     * The JPEG at the best quality between [lowest] and [HIGHEST_QUALITY] that is at most
     * [maxBytes], found by halving the range ("binary search": about 6 tries); null if even
     * [lowest] is too big.
     */
    private fun bestQuality(
        bitmap: Bitmap,
        maxBytes: Long,
        lowest: Int,
        dotsPerInch: Int?,
    ): ByteArray? {
        val best = encode(bitmap, HIGHEST_QUALITY, dotsPerInch)
        var fits = if (best.size <= maxBytes) {
            best
        } else {
            encode(bitmap, lowest, dotsPerInch).takeIf { it.size <= maxBytes } ?: return null
        }
        var low = if (fits === best) HIGHEST_QUALITY else lowest
        var high = HIGHEST_QUALITY
        while (high - low > 1) {
            val middle = (low + high) / 2
            val tried = encode(bitmap, middle, dotsPerInch)
            if (tried.size <= maxBytes) {
                fits = tried
                low = middle
            } else {
                high = middle
            }
        }
        return fits
    }

    private fun encode(
        bitmap: Bitmap,
        quality: Int,
        dotsPerInch: Int?,
    ): ByteArray {
        val output = ByteArrayOutputStream()
        images.encodeJpeg(bitmap, quality, output)
        val jpeg = output.toByteArray()
        if (dotsPerInch != null) setDotsPerInch(jpeg, dotsPerInch)
        return jpeg
    }

    private companion object {
        /** The longest side a photo starts at: sharp enough for any form, small enough for memory. */
        const val MAX_LONG_SIDE = 2048

        /** The smallest it gets: about a stamp-sized photo on a form. */
        const val MIN_LONG_SIDE = 160

        /** Each smaller try has a quarter fewer pixels on each side. */
        const val SCALE_STEP = 0.75f

        /** For an exact size, the photo is read up to 4 times as big, then made smaller. */
        const val EXACT_READ_FACTOR = 4

        const val HIGHEST_QUALITY = 92
        const val GOOD_QUALITY = 50
        const val LOWEST_QUALITY = 10
    }
}

/**
 * This bitmap scaled to cover [width] × [height] and cut to it from the middle. The same bitmap
 * if it already is that size.
 */
private fun Bitmap.cutTo(
    width: Int,
    height: Int,
): Bitmap {
    if (this.width == width && this.height == height) return this
    val scale = max(width / this.width.toFloat(), height / this.height.toFloat())
    val matrix = Matrix().apply {
        postScale(scale, scale)
        postTranslate(
            (width - this@cutTo.width * scale) / 2,
            (height - this@cutTo.height * scale) / 2,
        )
    }
    val cut = createBitmap(width, height, Bitmap.Config.ARGB_8888)
    Canvas(cut).drawBitmap(this, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
    cut.setHasAlpha(false)
    return cut
}

/**
 * Writes [dotsPerInch] into a JPEG's JFIF header, so a printer or website that reads it sees the
 * photo at its size in cm. Android's JPEGs start with that header; a JPEG without one is left as
 * it is.
 */
internal fun setDotsPerInch(
    jpeg: ByteArray,
    dotsPerInch: Int,
) {
    val hasJfif = jpeg.size > JFIF_DENSITY_END &&
        jpeg[0] == 0xFF.toByte() && jpeg[1] == 0xD8.toByte() &&
        jpeg[2] == 0xFF.toByte() && jpeg[3] == 0xE0.toByte() &&
        String(jpeg, JFIF_NAME_START, JFIF_NAME.length, Charsets.US_ASCII) == JFIF_NAME
    if (!hasJfif) return
    jpeg[JFIF_UNITS] = 1 // Dots per inch.
    for (start in listOf(JFIF_X_DENSITY, JFIF_Y_DENSITY)) {
        jpeg[start] = (dotsPerInch shr BITS_IN_BYTE).toByte()
        jpeg[start + 1] = dotsPerInch.toByte()
    }
}

private const val JFIF_NAME = "JFIF"
private const val JFIF_NAME_START = 6
private const val JFIF_UNITS = 13
private const val JFIF_X_DENSITY = 14
private const val JFIF_Y_DENSITY = 16
private const val JFIF_DENSITY_END = 17
private const val BITS_IN_BYTE = 8
