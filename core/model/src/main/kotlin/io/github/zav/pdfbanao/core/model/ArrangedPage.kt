package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One page of the new PDF that "Arrange PDF pages" makes (PRD F14), in the order the user chose: a
 * page of the PDF being arranged, or a photo added as a page.
 *
 * Serializable, so the screen can save its pages when Android closes the app in the background.
 */
@Serializable
sealed interface ArrangedPage {
    /** This page turned a quarter to the right. */
    fun turnedRight(): ArrangedPage

    /**
     * Page [pageIndex] (from 0) of the PDF, turned [turn] degrees clockwise more than it already
     * is: 0, 90, 180 or 270.
     */
    @Serializable
    @SerialName("pdf_page")
    data class FromPdf(
        val pageIndex: Int,
        val turn: Int = 0,
    ) : ArrangedPage {
        init {
            require(pageIndex >= 0) { "pageIndex must be 0 or more, was $pageIndex" }
            require(turn in TURNS) { "turn must be 0, 90, 180 or 270, was $turn" }
        }

        override fun turnedRight(): FromPdf = copy(turn = (turn + QUARTER_TURN) % FULL_TURN)
    }

    /** A photo as a page, made like "Photos to PDF" makes one. Its turn is the [photo]'s. */
    @Serializable
    @SerialName("photo")
    data class FromPhoto(
        val photo: PageSource,
    ) : ArrangedPage {
        override fun turnedRight(): FromPhoto = copy(photo = photo.turnedRight())
    }

    companion object {
        /** Every page of a PDF of [pageCount] pages, in order and as they are. */
        fun allOf(pageCount: Int): List<ArrangedPage> = List(pageCount) { FromPdf(it) }
    }
}

private const val QUARTER_TURN = 90
private const val FULL_TURN = 360
private val TURNS = setOf(0, 90, 180, 270)
