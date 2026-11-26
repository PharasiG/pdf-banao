package io.github.zav.pdfbanao.feature.tools.join

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JoinItem
import io.github.zav.pdfbanao.core.data.JoinPdfs
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.FakePickedPhotoOrder
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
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
class JoinViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val joinPdfs = FakeJoinPdfs()
    private val photoOrder = FakePickedPhotoOrder()

    private val bills = pdf(1, "Bills.pdf", pageCount = 3)
    private val marksheet = pdf(2, "Marksheet.pdf", pageCount = 2)
    private val aadhaar = pdf(3, "Aadhaar.pdf", pageCount = 1)

    init {
        repository.documents.value = listOf(aadhaar, marksheet, bills)
    }

    /** A ViewModel for [ids], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(vararg ids: Long): JoinViewModel {
        val viewModel = JoinViewModel(
            documentIds = ids.toList(),
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            joinPdfs = joinPdfs,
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

    private val JoinViewModel.names: List<String>
        get() = state.value.items.map {
            when (it) {
                is JoinListItem.Pdf -> it.document.name
                is JoinListItem.Photo -> it.photoUri
            }
        }

    @Test
    fun showsThePickedPdfsInOrderWithAllTheirPages() = runTest {
        val viewModel = viewModel(bills.id, marksheet.id)

        assertEquals(listOf("Bills.pdf", "Marksheet.pdf"), viewModel.names)
        assertEquals(5, viewModel.state.value.pageCount)
        assertTrue(viewModel.state.value.canJoin)
    }

    @Test
    fun dragMovesAPdf() = runTest {
        val viewModel = viewModel(bills.id, marksheet.id, aadhaar.id)
        val keys = viewModel.state.value.items.map { it.key }

        viewModel.onEvent(JoinEvent.Move(fromKey = keys[2], toKey = keys[0]))
        runCurrent()

        assertEquals(listOf("Aadhaar.pdf", "Bills.pdf", "Marksheet.pdf"), viewModel.names)
    }

    @Test
    fun moveUpAndMoveDownSwapWithTheNeighbour() = runTest {
        val viewModel = viewModel(bills.id, marksheet.id, aadhaar.id)
        val keys = viewModel.state.value.items.map { it.key }

        viewModel.onEvent(JoinEvent.MoveUp(keys[1]))
        runCurrent()
        assertEquals(listOf("Marksheet.pdf", "Bills.pdf", "Aadhaar.pdf"), viewModel.names)
        viewModel.onEvent(JoinEvent.MoveDown(keys[1]))
        viewModel.onEvent(JoinEvent.MoveDown(keys[2]))
        runCurrent()

        // The last one can't go further down.
        assertEquals(listOf("Bills.pdf", "Marksheet.pdf", "Aadhaar.pdf"), viewModel.names)
    }

    @Test
    fun removeTakesItOffTheListAndOneIsNotEnough() = runTest {
        val viewModel = viewModel(bills.id, marksheet.id)

        viewModel.onEvent(JoinEvent.Remove(viewModel.state.value.items.first().key))
        runCurrent()

        assertEquals(listOf("Marksheet.pdf"), viewModel.names)
        assertFalse(viewModel.state.value.canJoin)
        viewModel.onEvent(JoinEvent.JoinClick)
        runCurrent()
        assertNull(joinPdfs.items)
    }

    @Test
    fun addedPdfsAndPhotosGoAtTheEnd() = runTest {
        val viewModel = viewModel(bills.id)

        viewModel.onEvent(JoinEvent.PhotosPick(listOf("content://photo/1", "content://photo/2")))
        viewModel.onEvent(JoinEvent.PdfsAdd(listOf(aadhaar.id)))
        runCurrent()

        assertEquals(
            listOf("Bills.pdf", "content://photo/1", "content://photo/2", "Aadhaar.pdf"),
            viewModel.names,
        )
        // 3 + 1 + 1 + 1
        assertEquals(6, viewModel.state.value.pageCount)
        assertEquals(4, viewModel.state.value.items.map { it.key }.distinct().size)
    }

    @Test
    fun photosFromThePhotoPickerKeepTheOrderTheyWereTapped() = runTest {
        val viewModel = viewModel(bills.id)

        viewModel.onEvent(JoinEvent.PhotosPick(listOf("content://photo/2", "content://photo/1")))
        runCurrent()

        assertEquals(listOf("Bills.pdf", "content://photo/2", "content://photo/1"), viewModel.names)
    }

    @Test
    fun photosFromTheOlderFilePickerComeInTheOrderTheyWereTaken() = runTest {
        photoOrder.keepsTapOrder = false
        val viewModel = viewModel(bills.id)

        viewModel.onEvent(JoinEvent.PhotosPick(listOf("content://photo/2", "content://photo/1")))
        runCurrent()

        assertEquals(listOf("Bills.pdf", "content://photo/1", "content://photo/2"), viewModel.names)
    }

    @Test
    fun aPdfDeletedOutsideTheAppLeavesTheList() = runTest {
        val viewModel = viewModel(bills.id, marksheet.id)

        repository.documents.value = listOf(bills)
        runCurrent()

        assertEquals(listOf("Bills.pdf"), viewModel.names)
    }

    @Test
    fun joinJoinsTheListInOrderAndOpensDone() = runTest {
        val viewModel = viewModel(marksheet.id, bills.id)
        viewModel.onEvent(JoinEvent.PhotosPick(listOf("content://photo/1")))
        runCurrent()

        viewModel.onEvent(JoinEvent.JoinClick)
        runCurrent()

        assertEquals(
            listOf(
                JoinItem.Pdf(marksheet),
                JoinItem.Pdf(bills),
                JoinItem.Photo(PageSource("content://photo/1")),
            ),
            joinPdfs.items,
        )
        assertEquals(listOf(joinPdfs.joined), viewModel.job.value.savedPdfs)
        viewModel.onEvent(JoinEvent.Job(ToolJobEvent.SavedPdfsOpened))
        assertNull(viewModel.job.value.savedPdfs)
    }

    private fun pdf(
        id: Long,
        name: String,
        pageCount: Int,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = 100_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-11-15T10:00:00Z").minusSeconds(id),
        isLocked = false,
    )

    private class FakeJoinPdfs : JoinPdfs {
        var items: List<JoinItem>? = null
        val joined = PdfDocumentInfo(
            id = 9,
            uri = "content://media/external_primary/file/9",
            name = "Marksheet_joined.pdf",
            sizeBytes = 300_000,
            pageCount = 6,
            createdAt = Instant.parse("2026-11-15T11:00:00Z"),
            isLocked = false,
        )

        override suspend fun join(
            items: List<JoinItem>,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            this.items = items
            return joined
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
