package io.github.zav.pdfbanao.feature.tools.arrange

import io.github.zav.pdfbanao.core.model.ArrangedPage
import kotlinx.serialization.Serializable

/**
 * One page on the Arrange PDF pages screen: a page of the PDF, or an added photo.
 *
 * @property key tells the pages apart while they move around. It is only for this screen.
 */
@Serializable
data class ArrangePdfPage(
    val key: Long,
    val page: ArrangedPage,
)

/** A page the user just deleted, kept so that Undo can put it back where it was. */
data class DeletedPdfPage(
    val item: ArrangePdfPage,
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
internal fun List<ArrangePdfPage>.moved(
    fromKey: Long,
    toKey: Long,
): List<ArrangePdfPage> {
    val from = indexOfFirst { it.key == fromKey }
    val to = indexOfFirst { it.key == toKey }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

/** The page [key] turned a quarter to the right. Other pages stay as they are. */
internal fun List<ArrangePdfPage>.turnedRight(key: Long): List<ArrangePdfPage> =
    map { if (it.key == key) it.copy(page = it.page.turnedRight()) else it }

/** The list without the page [key], and that page for Undo. Null if there is no such page. */
internal fun List<ArrangePdfPage>.withoutPage(
    key: Long,
): Pair<List<ArrangePdfPage>, DeletedPdfPage>? {
    val index = indexOfFirst { it.key == key }
    if (index < 0) return null
    return (take(index) + drop(index + 1)) to DeletedPdfPage(this[index], index)
}

/** Puts a [deleted] page back where it was (or at the end, if the list got shorter since). */
internal fun List<ArrangePdfPage>.withPageBack(deleted: DeletedPdfPage): List<ArrangePdfPage> =
    toMutableList().apply { add(deleted.index.coerceAtMost(size), deleted.item) }

/**
 * [added] pages at the end, each with a key no other page has, nor [deleted] (Undo may bring it
 * back, and two pages with one key would mix them up).
 */
internal fun List<ArrangePdfPage>.withPagesAdded(
    added: List<ArrangedPage>,
    deleted: DeletedPdfPage? = null,
): List<ArrangePdfPage> {
    val usedKeys = map { it.key } + listOfNotNull(deleted?.item?.key)
    val firstKey = (usedKeys.maxOrNull() ?: -1) + 1
    return this + added.mapIndexed { index, page -> ArrangePdfPage(firstKey + index, page) }
}
