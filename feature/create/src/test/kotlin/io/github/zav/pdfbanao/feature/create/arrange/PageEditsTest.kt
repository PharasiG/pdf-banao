package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageEditsTest {
    private val pages = List(3) { PageItem(key = it.toLong(), PageSource("content://photo/$it")) }
    private val state = ArrangePagesUiState(pages = pages)

    private fun ArrangePagesUiState.source(key: Long) = pages.first { it.key == key }.source

    @Test
    fun editingOnePageLeavesTheOthers() {
        val edited = state.withPageEdited(key = 1) { it.turnedRight() }

        assertEquals(90, edited.source(1).rotation)
        assertEquals(0, edited.source(0).rotation)
        assertEquals(0, edited.source(2).rotation)
    }

    @Test
    fun cropGoesToTheCropScreensPageAndClosesIt() {
        val crop = CropRect(0.1f, 0.1f, 0.9f, 0.9f)

        val edited = state.copy(cropPageKey = 2).withCrop(crop)

        assertEquals(crop, edited.source(2).crop)
        assertNull(edited.cropPageKey)
    }

    @Test
    fun cropWithoutACropScreenChangesNothing() {
        assertEquals(state, state.withCrop(CropRect(0f, 0f, 0.5f, 0.5f)))
    }

    @Test
    fun aFilterForAllPagesReachesEveryPageAndClosesTheOptions() {
        val edited = state.copy(openPageKey = 0).withFilterForAll(PageFilter.Grey)

        assertTrue(edited.pages.all { it.source.filter == PageFilter.Grey })
        assertNull(edited.openPageKey)
    }

    @Test
    fun deletingAndUndoing() {
        val deleted = state.copy(openPageKey = 1).withPageDeleted(key = 1)

        assertEquals(listOf(0L, 2L), deleted.pages.map { it.key })
        assertEquals(2, deleted.deletedPage?.number)
        assertNull(deleted.openPageKey)

        val back = deleted.withDeletedPageBack()

        assertEquals(pages, back.pages)
        assertNull(back.deletedPage)
    }

    @Test
    fun addMoreOffersTheRoomLeft() {
        assertEquals(97, state.withPhotoPickerAsked().photoPickerLimit)
    }

    @Test
    fun addedPagesStopAtTheLimit() {
        val full = ArrangePagesUiState(
            pages = List(MAX_PHOTOS - 1) { PageItem(it.toLong(), PageSource("content://p/$it")) },
        )
        val added = List(2) { PageItem(1000L + it, PageSource("content://new/$it")) }

        val edited = full.withPagesAdded(added, someLeftOut = true)

        assertEquals(MAX_PHOTOS, edited.pages.size)
        assertTrue(edited.showPageLimit)
    }
}
