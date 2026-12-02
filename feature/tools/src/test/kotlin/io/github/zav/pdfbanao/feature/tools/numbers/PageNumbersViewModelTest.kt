package io.github.zav.pdfbanao.feature.tools.numbers

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.AddPageNumbers
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PageNumbersViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val adder = FakeAddPageNumbers()
    private val report = pdf(1)

    private fun TestScope.viewModel(): PageNumbersViewModel {
        repository.documents.value = listOf(report)
        val viewModel = PageNumbersViewModel(
            documentId = report.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            addPageNumbers = adder,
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
    fun startsAtTheBottomInTheMiddle() = runTest {
        val state = viewModel().state.value

        assertEquals(PageNumberPlace.BottomMiddle, state.place)
        assertTrue(state.canStart)
    }

    @Test
    fun startNumbersThePagesWhereChosenAndOpensDone() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PageNumbersEvent.PlaceChange(PageNumberPlace.BottomRight))
        runCurrent()

        viewModel.onEvent(PageNumbersEvent.StartClick)
        runCurrent()

        assertEquals(report to PageNumberPlace.BottomRight, adder.asked)
        assertEquals(listOf(adder.made), viewModel.job.value.savedPdfs)
    }

    @Test
    fun aPdfDeletedOutsideTheAppIsGone() = runTest {
        val viewModel = viewModel()

        repository.documents.value = emptyList()
        runCurrent()

        assertTrue(viewModel.state.value.isGone)
    }

    private fun pdf(id: Long) = PdfDocumentInfo(
        id = id,
        uri = "content://media/external_primary/file/$id",
        name = "Report.pdf",
        sizeBytes = 900_000,
        pageCount = 12,
        createdAt = Instant.parse("2026-12-02T10:00:00Z"),
        isLocked = false,
    )

    private inner class FakeAddPageNumbers : AddPageNumbers {
        var asked: Pair<PdfDocumentInfo, PageNumberPlace>? = null
        val made = pdf(20)

        override suspend fun add(
            document: PdfDocumentInfo,
            place: PageNumberPlace,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            asked = document to place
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
