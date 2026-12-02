package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.Serializable

/**
 * A part of a page as it shows on screen (turned as the page is turned), in fractions of its width
 * and height: 0 is the left or top edge, 1 the right or bottom edge. Fractions, so a place chosen on
 * a small picture of the page is the same place on the real page ("Sign a PDF", decision 038).
 */
@Serializable
data class PagePlace(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    init {
        require(width > 0f && height > 0f) { "A place needs a size, was $width × $height" }
    }

    companion object {
        /** The middle of the page, [widthShare] and [heightShare] of it. */
        fun middle(
            widthShare: Float,
            heightShare: Float,
        ) = PagePlace(
            left = (1f - widthShare) / 2f,
            top = (1f - heightShare) / 2f,
            width = widthShare,
            height = heightShare,
        )
    }
}

/**
 * One line of a signature drawn with a finger (decision 038): its points, as x and y in turn, in
 * pixels of the pad it was drawn on. A line of one point is a dot.
 */
data class SignatureStroke(
    val points: List<Float>,
) {
    init {
        require(points.size >= 2 && points.size % 2 == 0) { "Points come as x and y pairs" }
    }
}

/** Where "Add page numbers" writes each page's number (task 5b.9, decision 040). */
@Serializable
enum class PageNumberPlace {
    /** At the bottom, in the middle: how most documents are numbered. */
    BottomMiddle,

    /** At the bottom, on the right. */
    BottomRight,
}
