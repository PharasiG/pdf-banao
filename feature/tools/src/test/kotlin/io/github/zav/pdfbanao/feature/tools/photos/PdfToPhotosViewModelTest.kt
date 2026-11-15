package io.github.zav.pdfbanao.feature.tools.photos

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.PdfToPhotos
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.navigation.SavedPhotosDestination
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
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
class PdfToPhotosViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeDocumentRepository()
    private val pdfToPhotos = FakePdfToPhotos()

    private val bills = pdf(1, pageCount = 5)

    /** A ViewModel for [document], whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(document: PdfDocumentInfo = bills): PdfToPhotosViewModel {
        repository.documents.value = listOf(document)
        val viewModel = PdfToPhotosViewModel(
            documentId = document.id,
            savedStateHandle = SavedStateHandle(),
            documents = repository,
            pdfToPhotos = pdfToPhotos,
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
    fun startsWithEveryPageAtNormalQuality() = runTest {
        val state = viewModel().state.value

        assertEquals(bills, state.document)
        assertEquals(listOf(0, 1, 2, 3, 4), state.pagesToMake)
        assertFalse(state.isChoosing)
        assertEquals(PhotoQuality.Normal, state.quality)
        assertTrue(state.canStart)
    }

    @Test
    fun theBigButtonMakesPhotosOfEveryPageAndOpensThePhotosSavedScreen() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(PdfToPhotosEvent.StartClick)
        runCurrent()

        assertEquals(Asked(bills, listOf(0, 1, 2, 3, 4), PhotoQuality.Normal), pdfToPhotos.asked)
        assertEquals(pdfToPhotos.made, viewModel.job.value.savedPhotos)
        assertFalse(viewModel.job.value.isWorking)
        viewModel.onEvent(PdfToPhotosEvent.Job(ToolJobEvent.SavedPhotosOpened))
        assertNull(viewModel.job.value.savedPhotos)
    }

    @Test
    fun tappedPagesAreTheOnlyOnesInPageOrder() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(PdfToPhotosEvent.PageClick(3))
        viewModel.onEvent(PdfToPhotosEvent.PageClick(0))
        viewModel.onEvent(PdfToPhotosEvent.PageClick(4))
        viewModel.onEvent(PdfToPhotosEvent.PageClick(4))
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.isChoosing)
        assertEquals(listOf(0, 3), state.pagesToMake)
        viewModel.onEvent(PdfToPhotosEvent.StartClick)
        runCurrent()
        assertEquals(listOf(0, 3), pdfToPhotos.asked?.pages)
    }

    @Test
    fun useAllPagesUnticksEveryPage() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(PdfToPhotosEvent.PageClick(1))
        viewModel.onEvent(PdfToPhotosEvent.PageClick(2))

        viewModel.onEvent(PdfToPhotosEvent.AllPagesClick)
        runCurrent()

        assertFalse(viewModel.state.value.isChoosing)
        assertEquals(5, viewModel.state.value.pagesToMake.size)
    }

    @Test
    fun aOnePagePdfHasNothingToChoose() = runTest {
        val viewModel = viewModel(pdf(2, pageCount = 1))

        viewModel.onEvent(PdfToPhotosEvent.PageClick(0))
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.canChoose)
        assertFalse(state.isChoosing)
        assertEquals(listOf(0), state.pagesToMake)
    }

    @Test
    fun highQualityIsChosenInOptions() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(PdfToPhotosEvent.OptionsClick)
        runCurrent()
        assertTrue(viewModel.state.value.showOptions)
        viewModel.onEvent(PdfToPhotosEvent.QualityChange(PhotoQuality.High))
        viewModel.onEvent(PdfToPhotosEvent.OptionsDismiss)
        runCurrent()

        assertFalse(viewModel.state.value.showOptions)
        assertEquals(PhotoQuality.High, viewModel.state.value.quality)
        viewModel.onEvent(PdfToPhotosEvent.StartClick)
        runCurrent()
        assertEquals(PhotoQuality.High, pdfToPhotos.asked?.quality)
    }

    @Test
    fun progressShowsWhileWorkingAndCancelGoesBack() = runTest {
        val viewModel = viewModel()
        val gate = CompletableDeferred<Unit>()
        pdfToPhotos.work = { onProgress ->
            onProgress(JobProgress(2, 5))
            gate.await()
        }

        viewModel.onEvent(PdfToPhotosEvent.StartClick)
        runCurrent()
        assertTrue(viewModel.job.value.isWorking)
        assertEquals(JobProgress(2, 5), viewModel.job.value.progress)
        viewModel.onEvent(PdfToPhotosEvent.Job(ToolJobEvent.CancelClick))
        runCurrent()

        assertFalse(viewModel.job.value.isWorking)
        assertNull(viewModel.job.value.savedPhotos)
        assertTrue(pdfToPhotos.wasCancelled)
    }

    @Test
    fun aProblemIsToldInSimpleWords() = runTest {
        val viewModel = viewModel()
        pdfToPhotos.work = { throw PdfPasswordException(wasWrong = false) }

        viewModel.onEvent(PdfToPhotosEvent.StartClick)
        runCurrent()

        assertEquals(AppError.PdfLocked, viewModel.job.value.error)
        assertNull(viewModel.job.value.savedPhotos)
    }

    // The choices coming back after Android closed the app (SavedStateHandle `saved()`) need
    // Android's Bundle, so they can't be tested on the computer (decision 025).

    @Test
    fun aPdfDeletedOutsideTheAppIsGone() = runTest {
        val viewModel = viewModel()

        repository.documents.value = emptyList()
        runCurrent()

        assertTrue(viewModel.state.value.isGone)
    }

    @Test
    fun thePhotosSavedAddressKeepsEveryPhotoAndPage() {
        val photos = PagePhotos(
            folderName = "Bills (1)",
            photos = listOf(PagePhoto("content://media/7", 0), PagePhoto("content://media/8", 3)),
        )

        assertEquals(photos, SavedPhotosDestination(photos).photos)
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

    private data class Asked(
        val document: PdfDocumentInfo,
        val pages: List<Int>,
        val quality: PhotoQuality,
    )

    private class FakePdfToPhotos : PdfToPhotos {
        var asked: Asked? = null
        var work: suspend (onProgress: (JobProgress) -> Unit) -> Unit = {}
        var wasCancelled = false
        val made = PagePhotos("Bills", listOf(PagePhoto("content://media/1", 0)))

        override suspend fun makePhotos(
            document: PdfDocumentInfo,
            pages: List<Int>,
            quality: PhotoQuality,
            onProgress: (JobProgress) -> Unit,
        ): PagePhotos {
            asked = Asked(document, pages, quality)
            try {
                work(onProgress)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                wasCancelled = true
                throw cancelled
            }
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
