package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.model.PageSource

/**
 * One page on the Arrange pages screen.
 *
 * @property key tells the pages apart while they move around, even two pages of the same photo.
 *   It is only for this screen, not saved.
 */
data class PageItem(
    val key: Long,
    val source: PageSource,
)

/** A page the user just deleted, kept so that Undo can put it back where it was. */
data class DeletedPage(
    val item: PageItem,
    /** Where it was, from 0. */
    val index: Int,
) {
    /** Its page number, as the user saw it ("Page 3"). */
    val number: Int get() = index + 1
}

// Changes to the page list. Plain functions on the list, so they are easy to test.

/**
 * Moves the page [fromKey] to where the page [toKey] is now, like dragging it there: the pages in
 * between move up or down by one. Unknown keys change nothing.
 */
internal fun List<PageItem>.moved(
    fromKey: Long,
    toKey: Long,
): List<PageItem> {
    val from = indexOfFirst { it.key == fromKey }
    val to = indexOfFirst { it.key == toKey }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** The list without the page [key], and that page for Undo. Null if there is no such page. */
internal fun List<PageItem>.withoutPage(key: Long): Pair<List<PageItem>, DeletedPage>? {
    val index = indexOfFirst { it.key == key }
    if (index < 0) return null
    return (take(index) + drop(index + 1)) to DeletedPage(this[index], index)
}

/** Puts a [deleted] page back where it was (or at the end, if the list got shorter since). */
internal fun List<PageItem>.withPageBack(deleted: DeletedPage): List<PageItem> =
    toMutableList().apply { add(deleted.index.coerceAtMost(size), deleted.item) }
