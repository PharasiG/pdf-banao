package io.github.zav.pdfbanao.core.image

/**
 * The biggest a decoded photo may be, in pixels.
 *
 * It is given as the long side and the short side, not as width × height, so the same limit works
 * for upright and sideways photos (a landscape photo gets a landscape page, PRD F4).
 * Example: an A4 page at Medium quality (200 DPI, docs/ARCHITECTURE.md §6) is
 * `SizeLimit(longSide = 2339, shortSide = 1654)`.
 */
data class SizeLimit(
    val longSide: Int,
    val shortSide: Int,
) {
    init {
        require(shortSide > 0) { "shortSide must be more than 0, was $shortSide" }
        require(longSide >= shortSide) {
            "longSide ($longSide) must not be smaller than shortSide ($shortSide)"
        }
    }
}
