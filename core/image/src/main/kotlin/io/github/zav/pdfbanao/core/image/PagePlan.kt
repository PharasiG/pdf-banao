package io.github.zav.pdfbanao.core.image

import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageSource
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * How a stored photo becomes a page: how far to turn it, which part to keep, and how big the result
 * is. Plain numbers, so they are tested on the computer; `drawPage` does the drawing.
 *
 * @property mirrored mirror the stored photo left-to-right first (rare EXIF values).
 * @property turn then turn it this far clockwise: the EXIF turn plus the user's turn.
 * @property turnedSize the whole photo after turning, at its stored resolution.
 * @property crop the part of the turned photo to keep.
 * @property outputSize the size of the finished page picture.
 */
internal data class PagePlan(
    val mirrored: Boolean,
    val turn: Int,
    val turnedSize: PixelSize,
    val crop: CropRect,
    val outputSize: PixelSize,
) {
    /**
     * How much to shrink the photo while reading it (`inSampleSize`), so that the kept part still
     * has at least [outputSize] pixels. A small crop needs more of the photo's pixels.
     */
    val sampleSize: Int
        get() {
            val needed = PixelSize(
                width = ceil(outputSize.width / crop.width).toInt().coerceAtMost(turnedSize.width),
                height = ceil(outputSize.height / crop.height).toInt()
                    .coerceAtMost(turnedSize.height),
            )
            return turnedSize.sampleSizeFor(needed)
        }

    /** True if the stored photo is already the finished page: nothing to turn or cut. */
    val keepsPhotoAsIs: Boolean
        get() = !mirrored && turn == 0 && crop.isWhole

    companion object {
        private val WHOLE = CropRect(0f, 0f, 1f, 1f)

        /**
         * The plan for [page], whose photo is stored [stored] big with EXIF [orientation].
         * The kept part is made just small enough to fit [limit], or keeps its size if [limit] is
         * null.
         */
        fun of(
            stored: PixelSize,
            orientation: ExifOrientation,
            page: PageSource,
            limit: SizeLimit?,
        ): PagePlan {
            val turn = (orientation.clockwiseDegrees + page.rotation) % FULL_TURN
            val turnedSize = if (turn % HALF_TURN != 0) stored.swapped() else stored
            val crop = page.crop?.takeUnless { it.isWhole } ?: WHOLE
            val kept = PixelSize(
                width = (turnedSize.width * crop.width).roundToInt().coerceAtLeast(1),
                height = (turnedSize.height * crop.height).roundToInt().coerceAtLeast(1),
            )
            return PagePlan(
                mirrored = orientation.mirrored,
                turn = turn,
                turnedSize = turnedSize,
                crop = crop,
                outputSize = if (limit == null) kept else kept.fitInside(limit),
            )
        }

        private const val FULL_TURN = 360
        private const val HALF_TURN = 180
    }
}
