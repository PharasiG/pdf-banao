package io.github.zav.pdfbanao.feature.tools.arrange

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.ArrangePdfPages
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPdf
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPhoto
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.FakePickedPhotoOrder
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArrangePdfViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val arrangePdfPages = FakeArrangePdfPages()
    private val photoOrder = FakePickedPhotoOrder()

    private val bills = pdf(1, pageCount = 4)

    /** A ViewModel for [document], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(document: PdfDocumentInfo = bills): ArrangePdfViewModel {
        repository.documents.value = listOf(document)
        val viewModel = ArrangePdfViewModel(
            documentId = document.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            arrangePdfPages = arrangePdfPages,
            photoOrder = photoOrder,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = object : StoragePermission {
                override fun missingPermission(): String? = null
            },
        )
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private fun ArrangePdfViewModel.pages(): List<ArrangedPage> = state.value.pages.map { it.page }

    private fun ArrangePdfViewModel.keys(): List<Long> = state.value.pages.map { it.key }

    @Test
    fun startsWithEveryPageAsItIsAndNothingToLose() = runTest {
        val state = viewModel().state.value

        assertEquals(bills, state.document)
        assertEquals((0..3).map { FromPdf(it) }, state.pages.map { it.page })
        assertTrue(state.canSave)
        assertFalse(state.hasChanges)
    }

    @Test
    fun aDraggedPageGoesWhereItIsDropped() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePdfEvent.MovePage(fromKey = 3, toKey = 0))
        runCurrent()

        assertEquals(listOf(FromPdf(3), FromPdf(0), FromPdf(1), FromPdf(2)), viewModel.pages())
        assertTrue(viewModel.state.value.hasChanges)
    }

    @Test
    fun severalChangesInARowAllCount() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePdfEvent.MovePage(fromKey = 0, toKey = 1))
        viewModel.onEvent(ArrangePdfEvent.MovePage(fromKey = 0, toKey = 2))
        viewModel.onEvent(ArrangePdfEvent.TurnRight(key = 0))
        runCurrent()

        assertEquals(
            listOf(FromPdf(1), FromPdf(2), FromPdf(0, turn = 90), FromPdf(3)),
            viewModel.pages(),
        )
    }

    @Test
    fun turnRightTurnsOnlyThatPageAndKeepsItsOptionsOpen() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.PageClick(key = 2))

        repeat(5) { viewModel.onEvent(ArrangePdfEvent.TurnRight(key = 2)) }
        runCurrent()

        assertEquals(
            listOf(FromPdf(0), FromPdf(1), FromPdf(2, turn = 90), FromPdf(3)),
            viewModel.pages(),
        )
        assertEquals(2L, viewModel.state.value.openPageKey)
    }

    @Test
    fun turningAPageAllTheWayRoundIsNoChange() = runTest {
        val viewModel = viewModel()

        repeat(4) { viewModel.onEvent(ArrangePdfEvent.TurnRight(key = 1)) }
        runCurrent()

        assertFalse(viewModel.state.value.hasChanges)
    }

    @Test
    fun deleteRemovesThePageClosesItsOptionsAndUndoPutsItBack() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.PageClick(key = 1))

        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 1))
        runCurrent()

        assertEquals(listOf(FromPdf(0), FromPdf(2), FromPdf(3)), viewModel.pages())
        assertNull(viewModel.state.value.openPageKey)
        assertEquals(2, viewModel.state.value.deletedPage?.number)
        viewModel.onEvent(ArrangePdfEvent.UndoDelete)
        runCurrent()

        assertEquals((0..3).map { FromPdf(it) }, viewModel.pages())
        assertNull(viewModel.state.value.deletedPage)
    }

    @Test
    fun afterTheNoteGoesAwayUndoDoesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 0))

        viewModel.onEvent(ArrangePdfEvent.DeletedNoteShown)
        viewModel.onEvent(ArrangePdfEvent.UndoDelete)
        runCurrent()

        assertEquals(listOf(FromPdf(1), FromPdf(2), FromPdf(3)), viewModel.pages())
    }

    @Test
    fun withEveryPageDeletedThereIsNothingToSave() = runTest {
        val viewModel = viewModel(pdf(2, pageCount = 1))

        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 0))
        runCurrent()
        assertFalse(viewModel.state.value.canSave)
        viewModel.onEvent(ArrangePdfEvent.SaveClick)
        runCurrent()

        assertNull(arrangePdfPages.asked)
    }

    @Test
    fun photosAreAddedAtTheEndAsPages() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(
            ArrangePdfEvent.PhotosPick(listOf("content://photo/1", "content://photo/2")),
        )
        runCurrent()

        assertEquals(
            (0..3).map { FromPdf(it) } +
                listOf(
                    FromPhoto(PageSource("content://photo/1")),
                    FromPhoto(PageSource("content://photo/2")),
                ),
            viewModel.pages(),
        )
        assertEquals(listOf(0L, 1, 2, 3, 4, 5), viewModel.keys())
    }

    @Test
    fun photosFromTheOlderFilePickerComeInTheOrderTheyWereTaken() = runTest {
        photoOrder.keepsTapOrder = false
        val viewModel = viewModel()

        viewModel.onEvent(
            ArrangePdfEvent.PhotosPick(listOf("content://photo/2", "content://photo/1")),
        )
        runCurrent()

        assertEquals(
            listOf(
                FromPhoto(PageSource("content://photo/1")),
                FromPhoto(PageSource("content://photo/2")),
            ),
            viewModel.pages().drop(4),
        )
    }

    @Test
    fun aPhotoAddedAfterADeleteNeverGetsTheDeletedPagesKey() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 3))

        viewModel.onEvent(ArrangePdfEvent.PhotosPick(listOf("content://photo/1")))
        viewModel.onEvent(ArrangePdfEvent.UndoDelete)
        runCurrent()

        val keys = viewModel.keys()
        assertEquals(keys.toSet().size, keys.size)
        assertEquals(5, keys.size)
    }

    @Test
    fun saveMakesTheNewPdfFromThePagesInOrderAndOpensDone() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.MovePage(fromKey = 2, toKey = 0))
        viewModel.onEvent(ArrangePdfEvent.TurnRight(key = 1))
        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 3))
        viewModel.onEvent(ArrangePdfEvent.PhotosPick(listOf("content://photo/1")))
        runCurrent()

        viewModel.onEvent(ArrangePdfEvent.SaveClick)
        runCurrent()

        val expected = listOf(
            FromPdf(2),
            FromPdf(0),
            FromPdf(1, turn = 90),
            FromPhoto(PageSource("content://photo/1")),
        )
        assertEquals(bills to expected, arrangePdfPages.asked)
        assertEquals(listOf(arrangePdfPages.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun backWithNothingChangedLeavesAtOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePdfEvent.BackClick)
        runCurrent()

        assertTrue(viewModel.state.value.leave)
        assertFalse(viewModel.state.value.showLeaveQuestion)
    }

    @Test
    fun backWithChangesAsksAndStayKeepsThem() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.TurnRight(key = 0))
        runCurrent()

        viewModel.onEvent(ArrangePdfEvent.BackClick)
        runCurrent()
        assertTrue(viewModel.state.value.showLeaveQuestion)
        assertFalse(viewModel.state.value.leave)
        viewModel.onEvent(ArrangePdfEvent.LeaveDismiss)
        runCurrent()

        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertFalse(viewModel.state.value.leave)
        assertEquals(FromPdf(0, turn = 90), viewModel.pages().first())
    }

    @Test
    fun leaveClosesTheScreen() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePdfEvent.DeletePage(key = 0))
        viewModel.onEvent(ArrangePdfEvent.BackClick)

        viewModel.onEvent(ArrangePdfEvent.LeaveConfirm)
        runCurrent()

        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertTrue(viewModel.state.value.leave)
    }

    @Test
    fun aPdfDeletedOutsideTheAppIsGone() = runTest {
        val viewModel = viewModel()

        repository.documents.value = emptyList()
        runCurrent()

        assertTrue(viewModel.state.value.isGone)
    }

    private fun pdf(
        id: Long,
        pageCount: Int,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = "Bills.pdf",
        sizeBytes = 900_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeArrangePdfPages : ArrangePdfPages {
        var asked: Pair<PdfDocumentInfo, List<ArrangedPage>>? = null
        val made = pdf(20, pageCount = 4)

        override suspend fun arrange(
            document: PdfDocumentInfo,
            pages: List<ArrangedPage>,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            asked = document to pages
            return made
        }
    }

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? =
            documents.value.firstOrNull { it.id == id }

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
            isLocked: Boolean,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun addOpened(uri: String): PdfDocumentInfo? =
            error("Not used by these tests")

        override suspend fun refresh() = Unit

        override suspend fun rename(
            id: Long,
            name: String,
        ): PdfDocumentInfo? = error("Not used by these tests")

        override suspend fun delete(ids: Collection<Long>) = error("Not used by these tests")
    }
}
