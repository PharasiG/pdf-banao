package io.github.zav.pdfbanao.core.pdf

import io.github.zav.pdfbanao.core.image.SizeLimit
import io.github.zav.pdfbanao.core.model.PageEncoding
import io.github.zav.pdfbanao.core.model.PageSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** An ID card's real size (ISO/IEC 7810 ID-1: Aadhaar, PAN, driving licence, bank cards). */
const val ID_CARD_LONG_SIDE_MM = 85.6f
const val ID_CARD_SHORT_SIDE_MM = 54f

/** The space between the front and the back on the page. */
const val ID_CARD_GAP_MM = 20f

/** With "Make bigger", the space kept free around the page's edge. */
const val ID_CARD_BIGGER_MARGIN_MM = 15f

private const val MM_PER_INCH = 25.4f

/** [millimetres] in points, the unit PDFs use. */
internal fun mmToPoints(millimetres: Float): Float = millimetres / MM_PER_INCH * POINTS_PER_INCH

/**
 * Where an ID card's sides go on its page (PRD F8). All values are in points (1/72 inch).
 *
 * @property sides each side's photo, in the order given to [layoutIdCard] (front first).
 */
data class IdCardLayout(
    val pageWidth: Float,
    val pageHeight: Float,
    val sides: List<SidePlace>,
)

/** One side's photo on the page, measured from the page's top-left corner, in points. */
data class SidePlace(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    /** The most pixels this photo needs at [encoding]'s DPI. More would not look sharper. */
    internal fun sizeLimit(encoding: PageEncoding): SizeLimit {
        fun pixels(points: Float): Int =
            (points / POINTS_PER_INCH * encoding.dotsPerInch).roundToInt().coerceAtLeast(1)
        return SizeLimit(
            longSide = pixels(max(width, height)),
            shortSide = pixels(min(width, height)),
        )
    }
}

/**
 * Lays out an ID card's sides on a portrait A4 page, one above the other, front first.
 * [sideAspectRatios] is each side's photo width ÷ height, as the user turned and cut it.
 *
 * Each side gets a card-shaped frame of the card's real size, 85.6 × 54 mm: lying down for a wide
 * photo, standing up for a tall one (some cards are upright). The photo is made as big as fits in
 * its frame, keeping its shape, so a photo cut to the card's edges prints at the card's real size.
 * The frames are centred on the page, [ID_CARD_GAP_MM] apart.
 *
 * With [makeBigger], all frames are made bigger by the same amount, as much as fits inside a
 * [ID_CARD_BIGGER_MARGIN_MM] margin (about twice the real size for two lying cards).
 */
fun layoutIdCard(
    sideAspectRatios: List<Float>,
    makeBigger: Boolean,
): IdCardLayout {
    require(sideAspectRatios.size in 1..2) {
        "An ID card has 1 or 2 sides, not ${sideAspectRatios.size}"
    }
    require(sideAspectRatios.all { it > 0f }) { "Empty photo: $sideAspectRatios" }
    val pageWidth = PageSize.A4.shortSidePoints
    val pageHeight = PageSize.A4.longSidePoints
    val longSide = mmToPoints(ID_CARD_LONG_SIDE_MM)
    val shortSide = mmToPoints(ID_CARD_SHORT_SIDE_MM)
    val gap = mmToPoints(ID_CARD_GAP_MM)

    // Frame sizes at the real size: (width, height).
    val frames = sideAspectRatios.map { ratio ->
        if (ratio >= 1f) longSide to shortSide else shortSide to longSide
    }
    val gaps = gap * (frames.size - 1)
    val framesHeight = frames.map { it.second }.sum()
    val scale = if (makeBigger) {
        val margin = mmToPoints(ID_CARD_BIGGER_MARGIN_MM)
        min(
            (pageWidth - 2 * margin) / frames.maxOf { it.first },
            (pageHeight - 2 * margin - gaps) / framesHeight,
        )
    } else {
        1f
    }

    var frameTop = (pageHeight - framesHeight * scale - gaps) / 2
    val sides = frames.zip(sideAspectRatios) { (frameWidth, frameHeight), ratio ->
        val width = min(frameWidth * scale, frameHeight * scale * ratio)
        val height = width / ratio
        val place = SidePlace(
            left = (pageWidth - width) / 2,
            top = frameTop + (frameHeight * scale - height) / 2,
            width = width,
            height = height,
        )
        frameTop += frameHeight * scale + gap
        place
    }
    return IdCardLayout(pageWidth = pageWidth, pageHeight = pageHeight, sides = sides)
}
