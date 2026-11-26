package io.github.zav.pdfbanao.feature.tools.removepages

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.RemovePages
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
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
class RemovePagesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val removePages = FakeRemovePages()

    private val bills = pdf(1, pageCount = 5)

    /** A ViewModel for [document], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(document: PdfDocumentInfo = bills): RemovePagesViewModel {
        repository.documents.value = listOf(document)
        val viewModel = RemovePagesViewModel(
            documentId = document.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            removePages = removePages,
            jobRunner = JobRunner(backgroundScope),
            storagePermission = object : StoragePermission {
                override fun missingPermission(): String? = null
            },
        )
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun startsWithNothingTappedAndAGreyedButton() = runTest {
        val state = viewModel().state.value

        assertEquals(bills, state.document)
        assertTrue(state.chosenPages.isEmpty())
        assertFalse(state.canStart)
    }

    @Test
    fun tapsMarkAndUnmarkPagesToRemove() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(RemovePagesEvent.PageClick(3))
        viewModel.onEvent(RemovePagesEvent.PageClick(0))
        viewModel.onEvent(RemovePagesEvent.PageClick(3))
        runCurrent()

        assertEquals(setOf(0), viewModel.state.value.chosenPages)
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun startSavesANewPdfWithoutTheTappedPages() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(RemovePagesEvent.PageClick(4))
        viewModel.onEvent(RemovePagesEvent.PageClick(1))
        runCurrent()

        viewModel.onEvent(RemovePagesEvent.StartClick)
        runCurrent()

        assertEquals(bills to setOf(1, 4), removePages.asked)
        assertEquals(listOf(removePages.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun everyPageCantBeRemoved() = runTest {
        val viewModel = viewModel(pdf(2, pageCount = 2))
        viewModel.onEvent(RemovePagesEvent.PageClick(0))
        viewModel.onEvent(RemovePagesEvent.PageClick(1))
        runCurrent()

        assertTrue(viewModel.state.value.allChosen)
        assertFalse(viewModel.state.value.canStart)
        viewModel.onEvent(RemovePagesEvent.StartClick)
        runCurrent()
        assertNull(removePages.asked)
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
        createdAt = Instant.parse("2026-11-27T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeRemovePages : RemovePages {
        var asked: Pair<PdfDocumentInfo, Set<Int>>? = null
        val made = pdf(20, pageCount = 3)

        override suspend fun remove(
            document: PdfDocumentInfo,
            pageIndexes: Set<Int>,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            asked = document to pageIndexes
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
