package io.github.zav.pdfbanao.core.model

/**
 * How far a long job has got, shown as "Page 7 of 30" (docs/ARCHITECTURE.md §6).
 *
 * The text itself comes from strings.xml on screen, so there is no message here.
 *
 * @property current the page being worked on now, from 1 to [total].
 * @property total how many pages the job has in all.
 */
data class JobProgress(
    val current: Int,
    val total: Int,
) {
    init {
        require(total > 0) { "total must be more than 0, was $total" }
        require(current in 1..total) { "current must be 1 to $total, was $current" }
    }
}
