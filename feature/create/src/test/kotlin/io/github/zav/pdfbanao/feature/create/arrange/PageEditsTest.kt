package io.github.zav.pdfbanao.feature.create.arrange

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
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

    // The crop screen's frame, in pixels of its picture, as fractions

    @Test
    fun theFrameBecomesFractions() {
        val crop = cropOf(Rect(100f, 50f, 300f, 150f), IntSize(400, 200))

        assertEquals(CropRect(0.25f, 0.25f, 0.75f, 0.75f), crop)
    }

    @Test
    fun aFrameAroundTheWholePictureIsNoCrop() {
        assertNull(cropOf(Rect(0f, 0f, 400f, 200f), IntSize(400, 200)))
    }

    @Test
    fun aFrameJustOutsideThePictureIsKeptInside() {
        val crop = cropOf(Rect(-2f, 50f, 403f, 150f), IntSize(400, 200))

        assertEquals(CropRect(0f, 0.25f, 1f, 0.75f), crop)
    }

    @Test
    fun aTinyFrameIsASlipOfTheFinger() {
        assertNull(cropOf(Rect(100f, 100f, 101f, 101f), IntSize(400, 200)))
    }

    @Test
    fun theFrameStartsAtThePagesCrop() {
        val size = IntSize(400, 200)

        assertEquals(Rect(0f, 0f, 400f, 200f), regionOf(null, size))
        assertEquals(
            Rect(100f, 50f, 300f, 150f),
            regionOf(CropRect(0.25f, 0.25f, 0.75f, 0.75f), size),
        )
    }

    @Test
    fun anUntouchedPageNeedsNoTransformation() {
        assertTrue(pageLookOf(PageSource("content://photo/1")).isEmpty())
        assertEquals(1, pageLookOf(PageSource("content://photo/1", rotation = 90)).size)
        assertEquals(1, pageLookOf(PageSource("content://photo/1", filter = PageFilter.Grey)).size)
    }
}
