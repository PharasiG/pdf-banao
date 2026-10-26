package io.github.zav.pdfbanao.core.image

/**
 * How to turn a stored photo to show it the right way up, from its EXIF "Orientation" tag.
 *
 * When a phone is held sideways, many cameras save the pixels as the sensor saw them and add this
 * tag instead of turning the pixels. The app must then turn the photo itself (PRD F1).
 * To show the photo: first mirror it left-to-right if [mirrored], then turn it [clockwiseDegrees]
 * clockwise. The names are the ones in the EXIF standard and in `ExifInterface`.
 */
internal enum class ExifOrientation(
    val tag: Int,
    val mirrored: Boolean,
    val clockwiseDegrees: Int,
) {
    NORMAL(tag = 1, mirrored = false, clockwiseDegrees = 0),
    FLIP_HORIZONTAL(tag = 2, mirrored = true, clockwiseDegrees = 0),
    ROTATE_180(tag = 3, mirrored = false, clockwiseDegrees = 180),

    /** Mirrored top-to-bottom, which is the same as mirrored left-to-right and turned upside down. */
    FLIP_VERTICAL(tag = 4, mirrored = true, clockwiseDegrees = 180),

    /** Mirrored along the line from the top-left to the bottom-right corner. */
    TRANSPOSE(tag = 5, mirrored = true, clockwiseDegrees = 270),

    /**
     * The most common one. A phone camera sees the world sideways (in landscape), so a photo taken
     * with the phone held upright is often stored like this.
     */
    ROTATE_90(tag = 6, mirrored = false, clockwiseDegrees = 90),

    /** Mirrored along the line from the top-right to the bottom-left corner. */
    TRANSVERSE(tag = 7, mirrored = true, clockwiseDegrees = 90),
    ROTATE_270(tag = 8, mirrored = false, clockwiseDegrees = 270),
    ;

    /** True for a quarter turn: the upright photo's width and height swap places. */
    val swapsSides: Boolean
        get() = clockwiseDegrees % HALF_TURN != 0

    companion object {
        private const val HALF_TURN = 180

        /** A missing tag (0) or an unknown value means the photo is already the right way up. */
        fun fromTag(tag: Int): ExifOrientation = entries.firstOrNull { it.tag == tag } ?: NORMAL
    }
}
