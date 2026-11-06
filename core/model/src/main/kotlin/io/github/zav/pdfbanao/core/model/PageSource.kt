package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.Serializable

/**
 * One page of a PDF that will be made from a photo, with the user's changes (PRD F3).
 *
 * The changes are applied in this order: the photo is turned the right way up (EXIF), then turned
 * by [rotation], then cut to [crop], then [filter] is applied.
 *
 * Serializable, so the Arrange pages screen can save its pages when Android closes the app in the
 * background (decision 009).
 */
@Serializable
data class PageSource(
    /** The photo's address (a `content://` or `file://` URI, as text). See decision 004. */
    val photoUri: String,
    /** How far the user turned the page, clockwise: 0, 90, 180 or 270 degrees. */
    val rotation: Int = 0,
    /** The part of the (turned) photo to keep, or null for all of it. */
    val crop: CropRect? = null,
    val filter: PageFilter = PageFilter.Original,
) {
    init {
        require(rotation in ROTATIONS) { "rotation must be 0, 90, 180 or 270, was $rotation" }
    }

    /** This page turned a quarter to the right. The crop turns with it, so it keeps the same part. */
    fun turnedRight(): PageSource =
        copy(rotation = (rotation + 90) % 360, crop = crop?.turnedRight())
}

private val ROTATIONS = setOf(0, 90, 180, 270)

/**
 * A part of a picture, as fractions of its width and height: 0 is the left or top edge, 1 the right
 * or bottom edge. Fractions, not pixels, so the same crop works for a small picture on screen and
 * the big one in the PDF.
 */
@Serializable
data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) {
            "a crop must be inside the picture: $this"
        }
        require(left < right && top < bottom) { "a crop must not be empty: $this" }
    }

    val width: Float get() = right - left
    val height: Float get() = bottom - top

    /** True if this keeps (nearly) the whole picture, so there is nothing to cut. */
    val isWhole: Boolean
        get() = left <= EDGE && top <= EDGE && right >= 1 - EDGE && bottom >= 1 - EDGE

    /** The same part of the picture after the picture is turned a quarter to the right. */
    fun turnedRight(): CropRect =
        CropRect(left = 1 - bottom, top = left, right = 1 - top, bottom = right)
}

/** Less than this from an edge counts as the edge (a finger isn't exact). */
private const val EDGE = 0.001f

/** How the page's colours look in the PDF (PRD F3). */
@Serializable
enum class PageFilter {
    /** The photo's own colours. */
    Original,

    /**
     * Only black and white, like a photocopy. Text is easy to read, and shadows on the paper go
     * away.
     */
    BlackAndWhite,

    /** Shades of grey, without colour. */
    Grey,
}
