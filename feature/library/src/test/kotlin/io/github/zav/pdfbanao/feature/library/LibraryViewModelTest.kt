package io.github.zav.pdfbanao.feature.library

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()

    private val bills = pdf(1, "Bijli bill.pdf", sizeBytes = 300_000, secondsOld = 30)
    private val aadhaar = pdf(2, "aadhaar card.pdf", sizeBytes = 900_000, secondsOld = 20)
    private val marksheet = pdf(3, "Marksheet 2026.pdf", sizeBytes = 100_000, secondsOld = 10)

    /** A ViewModel whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(): LibraryViewModel {
        val viewModel = LibraryViewModel(repository)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    private val LibraryViewModel.names get() = state.value.documents.map { it.name }

    @Test
    fun showsEveryPdfNewestFirst() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)

        val viewModel = viewModel()

        val state = viewModel.state.value
        assertFalse(state.isLoading)
        assertEquals(3, state.totalCount)
        assertEquals(
            listOf("Marksheet 2026.pdf", "aadhaar card.pdf", "Bijli bill.pdf"),
            viewModel.names,
        )
    }

    @Test
    fun anEmptyListIsNotLoadingAnyMore() = runTest {
        val state = viewModel().state.value

        assertFalse(state.isLoading)
        assertEquals(0, state.totalCount)
    }

    @Test
    fun searchKeepsTheNamesWithTheWordsInAnyCapitals() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.QueryChange(" BILL "))
        runCurrent()

        assertEquals(listOf("Bijli bill.pdf"), viewModel.names)
        assertEquals(3, viewModel.state.value.totalCount)
        assertEquals(" BILL ", viewModel.state.value.query)
    }

    @Test
    fun sortByNameOrSize() = runTest {
        repository.documents.value = listOf(bills, aadhaar, marksheet)
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.SortChange(PdfSort.Name))
        runCurrent()
        assertEquals(
            listOf("aadhaar card.pdf", "Bijli bill.pdf", "Marksheet 2026.pdf"),
            viewModel.names,
        )

        viewModel.onEvent(LibraryEvent.SortChange(PdfSort.Biggest))
        runCurrent()
        assertEquals(
            listOf("aadhaar card.pdf", "Bijli bill.pdf", "Marksheet 2026.pdf"),
            viewModel.names,
        )
        assertEquals(PdfSort.Biggest, viewModel.state.value.sort)
    }

    @Test
    fun theListFollowsChanges() = runTest {
        val viewModel = viewModel()

        repository.documents.value = listOf(bills)
        runCurrent()

        assertEquals(listOf("Bijli bill.pdf"), viewModel.names)
    }

    @Test
    fun eachTimeTheScreenShowsTheListIsCheckedAgainstThePhone() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.Resumed)
        runCurrent()

        assertEquals(1, repository.refreshCount)
    }

    @Test
    fun withoutAnAppToOpenPdfsItSaysSo() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(LibraryEvent.NoAppToOpen)
        runCurrent()
        assertTrue(viewModel.state.value.showNoAppToOpen)

        viewModel.onEvent(LibraryEvent.NoteShown)
        runCurrent()
        assertFalse(viewModel.state.value.showNoAppToOpen)
    }

    private fun pdf(
        id: Long,
        name: String,
        sizeBytes: Long,
        secondsOld: Long,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = name,
        sizeBytes = sizeBytes,
        pageCount = 1,
        createdAt = Instant.parse("2026-11-14T10:00:00Z").minusSeconds(secondsOld),
        isLocked = false,
    )

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())
        var refreshCount = 0

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? = null

        override suspend fun addCreated(
            saved: SavedPdf,
            pageCount: Int,
        ): PdfDocumentInfo = error("Not used by these tests")

        override suspend fun refresh() {
            refreshCount++
        }
    }
}
