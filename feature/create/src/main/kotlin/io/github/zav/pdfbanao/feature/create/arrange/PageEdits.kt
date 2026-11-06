package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource

// What the user's page changes do to the Arrange pages screen. Plain functions on the screen's
// state, so they are easy to test; ArrangePagesViewModel saves the pages after each one.

/** The page [key] changed by [edit]. Other pages stay as they are. */
internal fun ArrangePagesUiState.withPageEdited(
    key: Long,
    edit: (PageSource) -> PageSource,
): ArrangePagesUiState =
    copy(pages = pages.map { if (it.key == key) it.copy(source = edit(it.source)) else it })

/** The crop screen's page cut to [crop] (null: the whole page), and the crop screen closed. */
internal fun ArrangePagesUiState.withCrop(crop: CropRect?): ArrangePagesUiState {
    val key = cropPageKey ?: return this
    return withPageEdited(key) { it.copy(crop = crop) }.copy(cropPageKey = null)
}

/** Every page with [filter], and the page options closed, so the user sees all of them change. */
internal fun ArrangePagesUiState.withFilterForAll(filter: PageFilter): ArrangePagesUiState = copy(
    pages = pages.map { it.copy(source = it.source.copy(filter = filter)) },
    openPageKey = null,
)

/** The page [key] deleted, kept for Undo, and its options closed. */
internal fun ArrangePagesUiState.withPageDeleted(key: Long): ArrangePagesUiState {
    val (rest, deleted) = pages.withoutPage(key) ?: return this
    return copy(pages = rest, openPageKey = null, deletedPage = deleted)
}

/** The page deleted last, back where it was. */
internal fun ArrangePagesUiState.withDeletedPageBack(): ArrangePagesUiState {
    val deleted = deletedPage ?: return this
    return copy(pages = pages.withPageBack(deleted), deletedPage = null)
}

/** How many more pages fit in a PDF. */
internal val ArrangePagesUiState.room: Int
    get() = (MAX_PHOTOS - pages.size).coerceAtLeast(0)

/** "Add more": its choice (gallery or camera), or the page-limit note if no pages fit. */
internal fun ArrangePagesUiState.withAddMoreAsked(): ArrangePagesUiState =
    if (room > 0) copy(showAddMoreChoice = true) else copy(showPageLimit = true)

/** The photo picker for the pages that still fit, or the page-limit note if none do. */
internal fun ArrangePagesUiState.withPhotoPickerAsked(): ArrangePagesUiState =
    if (room > 0) copy(photoPickerLimit = room) else copy(showPageLimit = true)

/** [added] pages at the end. [someLeftOut]: more photos came in than fit, so say so. */
internal fun ArrangePagesUiState.withPagesAdded(
    added: List<PageItem>,
    someLeftOut: Boolean,
): ArrangePagesUiState = copy(pages = pages + added.take(room), showPageLimit = someLeftOut)
