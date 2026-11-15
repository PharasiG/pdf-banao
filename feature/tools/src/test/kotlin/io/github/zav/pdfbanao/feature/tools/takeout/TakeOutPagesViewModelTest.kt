package io.github.zav.pdfbanao.feature.tools.takeout

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PagesToTakeOut
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.data.TakeOutPages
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TakeOutPagesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val takeOutPages = FakeTakeOutPages()

    private val bills = pdf(1, pageCount = 7)

    init {
        repository.documents.value = listOf(bills)
    }

    /** A ViewModel for [document], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(document: PdfDocumentInfo = bills): TakeOutPagesViewModel {
        repository.documents.value = listOf(document)
        val viewModel = TakeOutPagesViewModel(
            documentId = document.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            takeOutPages = takeOutPages,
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
    fun startsWithTappingPagesAndNothingTapped() = runTest {
        val state = viewModel().state.value

        assertEquals(bills, state.document)
        assertEquals(TakeOutWay.ChosenPages, state.way)
        assertTrue(state.chosenPages.isEmpty())
        assertFalse(state.canStart)
    }

    @Test
    fun tapsChooseAndUnchoosePages() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(TakeOutEvent.PageClick(4))
        viewModel.onEvent(TakeOutEvent.PageClick(1))
        viewModel.onEvent(TakeOutEvent.PageClick(4))
        runCurrent()

        assertEquals(setOf(1), viewModel.state.value.chosenPages)
        assertEquals(1, viewModel.state.value.newPdfCount)
        assertTrue(viewModel.state.value.canStart)
    }

    @Test
    fun startTakesOutTheChosenPagesAndOpensDone() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(TakeOutEvent.PageClick(2))
        viewModel.onEvent(TakeOutEvent.PageClick(0))
        runCurrent()

        viewModel.onEvent(TakeOutEvent.StartClick)
        runCurrent()

        assertEquals(bills to PagesToTakeOut.Chosen(setOf(0, 2)), takeOutPages.asked)
        assertEquals(takeOutPages.made, viewModel.job.value.savedPdfs)
    }

    @Test
    fun eachPageMakesAPdfPerPageAndPageTapsDoNothing() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(TakeOutEvent.WayChange(TakeOutWay.EachPage))
        viewModel.onEvent(TakeOutEvent.PageClick(3))
        runCurrent()

        val state = viewModel.state.value
        assertEquals(7, state.newPdfCount)
        assertTrue(state.chosenPages.isEmpty())
        viewModel.onEvent(TakeOutEvent.StartClick)
        runCurrent()
        assertEquals(bills to PagesToTakeOut.EachPage, takeOutPages.asked)
    }

    @Test
    fun everyFewPagesStaysBetweenTwoAndOneLessThanThePdf() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(TakeOutEvent.WayChange(TakeOutWay.EveryFew))

        viewModel.onEvent(TakeOutEvent.PagesEachChange(3))
        runCurrent()
        assertEquals(3, viewModel.state.value.pagesEach)
        // 7 pages, 3 in each: 3 + 3 + 1.
        assertEquals(3, viewModel.state.value.newPdfCount)
        viewModel.onEvent(TakeOutEvent.PagesEachChange(1))
        runCurrent()
        assertEquals(2, viewModel.state.value.pagesEach)
        viewModel.onEvent(TakeOutEvent.PagesEachChange(9))
        runCurrent()

        assertEquals(6, viewModel.state.value.pagesEach)
    }

    @Test
    fun aShortPdfOffersOnlyTheWaysThatMakeSense() = runTest {
        assertEquals(
            listOf(TakeOutWay.ChosenPages),
            viewModel(pdf(2, pageCount = 1)).state.value.ways,
        )
        assertEquals(
            listOf(TakeOutWay.ChosenPages, TakeOutWay.EachPage),
            viewModel(pdf(3, pageCount = 2)).state.value.ways,
        )
    }

    @Test
    fun optionsOpenAndClose() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(TakeOutEvent.OptionsClick)
        runCurrent()
        assertTrue(viewModel.state.value.showOptions)
        viewModel.onEvent(TakeOutEvent.OptionsDismiss)
        runCurrent()

        assertFalse(viewModel.state.value.showOptions)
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

    private inner class FakeTakeOutPages : TakeOutPages {
        var asked: Pair<PdfDocumentInfo, PagesToTakeOut>? = null
        val made = listOf(pdf(20, pageCount = 2))

        override suspend fun takeOut(
            document: PdfDocumentInfo,
            what: PagesToTakeOut,
            onProgress: (JobProgress) -> Unit,
        ): List<PdfDocumentInfo> {
            asked = document to what
            return made
        }
    }

    private class FakeDocumentRepository : DocumentRepository {
        val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())

        override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

        override suspend fun get(id: Long): PdfDocumentInfo? = documents.value.firstOrNull {
            it.id ==
                id
        }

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
