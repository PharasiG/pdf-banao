package io.github.zav.pdfbanao.core.model

/**
 * How far a long job has got, shown as "Page 7 of 30" (docs/ARCHITECTURE.md §6).
 *
 * The text itself comes from strings.xml on screen, so there is no message here.
 *
 * @property current the page being worked on now, from 1 to [total].
 * @property total how many pages the job has in all.
 * @property attempt which try this is, from 1. A PDF with a size limit may be made again, smaller,
 *   until it fits (decision 011); the pages then start again from 1.
 */
data class JobProgress(
    val current: Int,
    val total: Int,
    val attempt: Int = 1,
) {
    init {
        require(total > 0) { "total must be more than 0, was $total" }
        require(current in 1..total) { "current must be 1 to $total, was $current" }
        require(attempt >= 1) { "attempt must be 1 or more, was $attempt" }
    }
}
