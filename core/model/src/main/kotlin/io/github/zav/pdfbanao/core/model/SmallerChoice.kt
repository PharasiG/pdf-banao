package io.github.zav.pdfbanao.core.model

/** How much smaller "Make PDF smaller" makes a PDF (PRD F11). */
sealed interface SmallerChoice {
    /** "Less smaller (best quality)", "Medium" or "Much smaller". */
    data class Level(
        val level: SmallerLevel,
    ) : SmallerChoice

    /**
     * "Under 200 KB": the new PDF is at most [targetBytes] (1 KB = 1000 bytes, decision 011), for
     * upload forms with a size limit.
     */
    data class UnderSize(
        val targetBytes: Long,
    ) : SmallerChoice {
        init {
            require(targetBytes > 0) { "targetBytes must be more than 0, was $targetBytes" }
        }
    }
}

/** The three levels of [SmallerChoice.Level], from the best quality to the smallest file. */
enum class SmallerLevel {
    /** "Less smaller (best quality)". */
    Less,
    Medium,

    /** "Much smaller": the smallest file; photos look less sharp. */
    Much,
}
