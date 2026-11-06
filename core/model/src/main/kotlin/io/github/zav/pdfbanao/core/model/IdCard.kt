package io.github.zav.pdfbanao.core.model

/**
 * An ID card for "ID card" (PRD F8): its sides go on one A4 page, the front above the back.
 *
 * @param back null for a card with nothing on the back: only the front goes on the page.
 * @param makeBigger "Make bigger": the sides as big as fit the page, for easier reading, instead of
 *   the card's real size.
 */
data class IdCard(
    val front: PageSource,
    val back: PageSource? = null,
    val makeBigger: Boolean = false,
) {
    /** The sides on the page, from the top. */
    val sides: List<PageSource> get() = listOfNotNull(front, back)
}
