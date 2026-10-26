package io.github.zav.pdfbanao.feature.create.photos

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.MadePdf
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class SelectedPhotosViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val photosToPdf = FakePhotosToPdf()

    private fun photos(count: Int) = List(count) { "content://media/picker/0/photo$it" }

    private fun TestScope.viewModel(photoUris: List<String> = photos(3)) =
        SelectedPhotosViewModel(photoUris, JobRunner(backgroundScope), photosToPdf)

    @Test
    fun showsThePhotosInTheOrderTheyWerePicked() = runTest {
        val picked = listOf("content://photo/c", "content://photo/a", "content://photo/b")

        val viewModel = viewModel(picked)

        assertEquals(picked, viewModel.state.value.photoUris)
        assertFalse(viewModel.state.value.someLeftOut)
        assertFalse(viewModel.state.value.isMakingPdf)
    }

    @Test
    fun keepsAllPhotosUpToTheLimit() = runTest {
        val viewModel = viewModel(photos(MAX_PHOTOS))

        assertEquals(photos(MAX_PHOTOS), viewModel.state.value.photoUris)
        assertFalse(viewModel.state.value.someLeftOut)
    }

    @Test
    fun keepsOnlyTheFirstPhotosOverTheLimitAndSaysSo() = runTest {
        val viewModel = viewModel(photos(MAX_PHOTOS + 5))

        assertEquals(photos(MAX_PHOTOS), viewModel.state.value.photoUris)
        assertTrue(viewModel.state.value.someLeftOut)
    }

    @Test
    fun limitIsOneHundredPhotos() {
        // PRD F1, and the most the Android photo picker allows.
        assertEquals(100, MAX_PHOTOS)
    }

    @Test
    fun makingThePdfShowsWhichPageIsBeingMade() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        assertTrue(viewModel.state.value.isMakingPdf)
        assertEquals(JobProgress(1, 3), viewModel.state.value.progress)
    }

    @Test
    fun pdfIsMadeFromAllPhotosInOrderWithTheDefaultOptions() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        assertEquals(listOf(photos(3).map(::PageSource)), photosToPdf.calls)
        assertEquals(PdfOptions(), photosToPdf.options)
    }

    @Test
    fun finishedPdfIsShownUntilTheNoteGoesAway() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.isMakingPdf)
        assertNull(state.progress)
        assertEquals(FakePhotosToPdf.madePdf(pageCount = 3), state.madePdf)

        viewModel.onEvent(SelectedPhotosEvent.PdfReadyShown)

        assertNull(viewModel.state.value.madePdf)
    }

    @Test
    fun cancelGoesBackToTheListAndStopsTheJob() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(3))
        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        viewModel.onEvent(SelectedPhotosEvent.CancelClick)

        assertFalse(viewModel.state.value.isMakingPdf)
        assertNull(viewModel.state.value.progress)
        runCurrent()
        assertTrue("The job should be stopped", photosToPdf.wasStopped)
        assertNull(viewModel.state.value.madePdf)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun problemIsShownUntilTheMessageGoesAway() = runTest {
        photosToPdf.failure = FileNotFoundException("The photo is gone")
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        assertFalse(viewModel.state.value.isMakingPdf)
        assertEquals(AppError.FileNotFound, viewModel.state.value.error)

        viewModel.onEvent(SelectedPhotosEvent.ErrorShown)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun secondTapWhileMakingDoesNotStartASecondPdf() = runTest {
        val pause = CompletableDeferred<Unit>()
        photosToPdf.pauseAfterFirstPage = pause
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()
        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        pause.complete(Unit)
        runCurrent()

        assertEquals(1, photosToPdf.calls.size)
    }

    @Test
    fun canMakeThePdfAgainAfterCancelling() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(2))
        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()
        viewModel.onEvent(SelectedPhotosEvent.CancelClick)

        photosToPdf.pauseAfterFirstPage = null
        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        assertEquals(FakePhotosToPdf.madePdf(pageCount = 2), viewModel.state.value.madePdf)
    }

    /** Pretends to make a PDF, and remembers what it was asked to do. */
    private class FakePhotosToPdf : PhotosToPdf {
        /** When set, the job waits after page 1 until this is completed. */
        var pauseAfterFirstPage: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val calls = mutableListOf<List<PageSource>>()
        var options: PdfOptions? = null
        var wasStopped = false

        override suspend fun makePdf(
            pages: List<PageSource>,
            options: PdfOptions,
            onProgress: (JobProgress) -> Unit,
        ): MadePdf {
            calls += pages
            this.options = options
            val pause = pauseAfterFirstPage
            var isFinished = false
            try {
                pages.indices.forEach { index ->
                    onProgress(JobProgress(index + 1, pages.size))
                    if (index == 0) pause?.await()
                }
                failure?.let { throw it }
                isFinished = true
            } finally {
                if (!isFinished && failure == null) wasStopped = true
            }
            return madePdf(pages.size)
        }

        companion object {
            fun madePdf(pageCount: Int) = MadePdf(
                file = File("output.pdf"),
                pageCount = pageCount,
                sizeBytes = 123_456,
            )
        }
    }
}
