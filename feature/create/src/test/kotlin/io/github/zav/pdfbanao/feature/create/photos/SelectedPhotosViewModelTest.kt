package io.github.zav.pdfbanao.feature.create.photos

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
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
    private val storagePermission = FakeStoragePermission()

    // 16 Oct 2026, 14:30, in the phone's time zone (UTC here).
    private val clock = Clock.fixed(Instant.parse("2026-10-16T14:30:00Z"), ZoneOffset.UTC)

    private fun photos(count: Int) = List(count) { "content://media/picker/0/photo$it" }

    private fun TestScope.viewModel(photoUris: List<String> = photos(3)) = SelectedPhotosViewModel(
        photoUris,
        JobRunner(backgroundScope),
        photosToPdf,
        storagePermission,
        clock,
    )

    /** Taps "Make PDF", then "Make PDF" in the name dialog with [name]. */
    private fun SelectedPhotosViewModel.makePdf(name: String = DEFAULT_NAME) {
        onEvent(SelectedPhotosEvent.MakePdfClick)
        onEvent(SelectedPhotosEvent.NameConfirm(name))
    }

    @Test
    fun showsThePhotosInTheOrderTheyWerePicked() = runTest {
        val picked = listOf("content://photo/c", "content://photo/a", "content://photo/b")

        val viewModel = viewModel(picked)

        assertEquals(picked, viewModel.state.value.photoUris)
        assertFalse(viewModel.state.value.someLeftOut)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertNull(viewModel.state.value.suggestedName)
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

    // The name dialog (PRD F5, §5: Name → Making… → Done)

    @Test
    fun makePdfOpensTheNameDialogWithTheDateAndTime() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        runCurrent()

        assertEquals("PDF_Banao_16-Oct-2026_14-30", viewModel.state.value.suggestedName)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertTrue("Nothing is made before the name", photosToPdf.calls.isEmpty())
    }

    @Test
    fun closingTheNameDialogMakesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)

        viewModel.onEvent(SelectedPhotosEvent.NameDismiss)
        runCurrent()

        assertNull(viewModel.state.value.suggestedName)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertTrue(photosToPdf.calls.isEmpty())
    }

    @Test
    fun confirmingTheNameClosesTheDialogAndMakesThePdfWithThatName() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.makePdf("School form")
        runCurrent()

        assertNull(viewModel.state.value.suggestedName)
        assertEquals(listOf("School form"), photosToPdf.names)
        assertEquals(listOf(photos(3).map(::PageSource)), photosToPdf.calls)
        assertEquals(PdfOptions(), photosToPdf.options)
    }

    @Test
    fun charactersFilesCannotHaveAreRemoved() = runTest {
        val viewModel = viewModel()

        viewModel.makePdf("Marksheet 12/10/2026?")
        runCurrent()

        assertEquals(listOf("Marksheet 12102026"), photosToPdf.names)
    }

    @Test
    fun anEmptyNameUsesTheSuggestedName() = runTest {
        val viewModel = viewModel()

        viewModel.makePdf("  ")
        runCurrent()

        assertEquals(listOf("PDF_Banao_16-Oct-2026_14-30"), photosToPdf.names)
    }

    // Making and saving

    @Test
    fun makingThePdfShowsWhichPageIsBeingMade() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(3))

        viewModel.makePdf()
        runCurrent()

        assertTrue(viewModel.state.value.isMakingPdf)
        assertEquals(JobProgress(1, 3), viewModel.state.value.progress)
    }

    @Test
    fun savedPdfIsGivenOnceToOpenTheDoneScreen() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.makePdf("Bills")
        runCurrent()

        val state = viewModel.state.value
        assertFalse(state.isMakingPdf)
        assertNull(state.progress)
        assertEquals(FakePhotosToPdf.saved("Bills", pageCount = 3), state.savedPdf)

        viewModel.onEvent(SelectedPhotosEvent.DoneScreenOpen)

        assertNull(viewModel.state.value.savedPdf)
    }

    @Test
    fun cancelGoesBackToTheListAndStopsTheJob() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(3))
        viewModel.makePdf()
        runCurrent()

        viewModel.onEvent(SelectedPhotosEvent.CancelClick)

        assertFalse(viewModel.state.value.isMakingPdf)
        assertNull(viewModel.state.value.progress)
        runCurrent()
        assertTrue("The job should be stopped", photosToPdf.wasStopped)
        assertNull(viewModel.state.value.savedPdf)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun problemIsShownUntilTheMessageGoesAway() = runTest {
        photosToPdf.failure = FileNotFoundException("The photo is gone")
        val viewModel = viewModel(photos(3))

        viewModel.makePdf()
        runCurrent()

        assertFalse(viewModel.state.value.isMakingPdf)
        assertEquals(AppError.FileNotFound, viewModel.state.value.error)

        viewModel.onEvent(SelectedPhotosEvent.ErrorShown)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun makePdfWhileMakingDoesNotOpenTheDialogOrStartASecondPdf() = runTest {
        val pause = CompletableDeferred<Unit>()
        photosToPdf.pauseAfterFirstPage = pause
        val viewModel = viewModel(photos(3))
        viewModel.makePdf()
        runCurrent()

        viewModel.onEvent(SelectedPhotosEvent.MakePdfClick)
        viewModel.onEvent(SelectedPhotosEvent.NameConfirm("Again"))
        pause.complete(Unit)
        runCurrent()

        assertNull(viewModel.state.value.suggestedName)
        assertEquals(1, photosToPdf.calls.size)
    }

    @Test
    fun canMakeThePdfAgainAfterCancelling() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(2))
        viewModel.makePdf()
        runCurrent()
        viewModel.onEvent(SelectedPhotosEvent.CancelClick)

        photosToPdf.pauseAfterFirstPage = null
        viewModel.makePdf("Second try")
        runCurrent()

        assertEquals(
            FakePhotosToPdf.saved("Second try", pageCount = 2),
            viewModel.state.value.savedPdf,
        )
    }

    // The storage permission (Android 8 and 9 only)

    @Test
    fun asksForThePermissionBeforeMakingWhenItIsMissing() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()

        viewModel.makePdf("Bills")
        runCurrent()

        assertEquals(WRITE_STORAGE, viewModel.state.value.permissionToAsk)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertTrue(photosToPdf.calls.isEmpty())

        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionAsked)

        assertNull(viewModel.state.value.permissionToAsk)
    }

    @Test
    fun makesThePdfWithTheChosenNameOnceThePermissionIsGiven() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.makePdf("Bills")
        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionAsked)

        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionResult(isGranted = true))
        runCurrent()

        assertEquals(listOf("Bills"), photosToPdf.names)
        assertEquals(FakePhotosToPdf.saved("Bills", pageCount = 3), viewModel.state.value.savedPdf)
    }

    @Test
    fun saysWhyWhenThePermissionIsRefused() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.makePdf("Bills")
        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionAsked)

        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionResult(isGranted = false))
        runCurrent()

        assertTrue(viewModel.state.value.showPermissionNeeded)
        assertTrue(photosToPdf.calls.isEmpty())

        viewModel.onEvent(SelectedPhotosEvent.NoteShown)

        assertFalse(viewModel.state.value.showPermissionNeeded)
    }

    @Test
    fun aPermissionAnswerWithoutAQuestionMakesNothing() = runTest {
        // For example after Android closed and reopened the app while the question was shown.
        val viewModel = viewModel()

        viewModel.onEvent(SelectedPhotosEvent.StoragePermissionResult(isGranted = true))
        runCurrent()

        assertTrue(photosToPdf.calls.isEmpty())
    }

    /** Pretends to make and save a PDF, and remembers what it was asked to do. */
    private class FakePhotosToPdf : PhotosToPdf {
        /** When set, the job waits after page 1 until this is completed. */
        var pauseAfterFirstPage: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val calls = mutableListOf<List<PageSource>>()
        val names = mutableListOf<String>()
        var options: PdfOptions? = null
        var wasStopped = false

        override suspend fun makePdf(
            pages: List<PageSource>,
            options: PdfOptions,
            name: String,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            calls += pages
            names += name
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
            return saved(name, pages.size)
        }

        companion object {
            fun saved(
                name: String,
                pageCount: Int,
            ) = PdfDocumentInfo(
                id = 1,
                uri = "content://media/external_primary/file/7",
                name = "$name.pdf",
                sizeBytes = 123_456,
                pageCount = pageCount,
                createdAt = Instant.EPOCH,
                isLocked = false,
            )
        }
    }

    private class FakeStoragePermission : StoragePermission {
        var missing: String? = null

        override fun missingPermission(): String? = missing
    }

    private companion object {
        const val DEFAULT_NAME = "PDF_Banao_16-Oct-2026_14-30"
        const val WRITE_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE"
    }
}
