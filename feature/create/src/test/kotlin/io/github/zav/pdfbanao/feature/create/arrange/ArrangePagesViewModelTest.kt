package io.github.zav.pdfbanao.feature.create.arrange

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.ScanFiles
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.pdf.PdfSizeEstimator
import io.github.zav.pdfbanao.feature.create.FakeSettingsRepository
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ArrangePagesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val photosToPdf = FakePhotosToPdf()
    private val storagePermission = FakeStoragePermission()
    private val estimator = FakeEstimator()
    private val scanFiles = FakeScanFiles()
    private val settings = FakeSettingsRepository()

    // 16 Oct 2026, 14:30, in the phone's time zone (UTC here).
    private val clock = Clock.fixed(Instant.parse("2026-10-16T14:30:00Z"), ZoneOffset.UTC)

    private fun photos(count: Int) = List(count) { "content://media/picker/0/photo$it" }

    private fun TestScope.viewModel(
        photoUris: List<String> = photos(3),
        savedStateHandle: SavedStateHandle = SavedStateHandle(),
    ) = ArrangePagesViewModel(
        photoUris,
        savedStateHandle,
        JobRunner(backgroundScope),
        photosToPdf,
        estimator,
        scanFiles,
        storagePermission,
        clock,
        settings,
    )

    private val ArrangePagesViewModel.photoUris: List<String>
        get() = state.value.pages.map { it.source.photoUri }

    private fun ArrangePagesViewModel.keyOfPage(number: Int): Long =
        state.value.pages[number - 1].key

    /** Taps "Make PDF", then "Make PDF" in the name dialog with [name]. */
    private fun ArrangePagesViewModel.makePdf(name: String = DEFAULT_NAME) {
        onEvent(ArrangePagesEvent.MakePdfClick)
        onEvent(ArrangePagesEvent.NameConfirm(name))
    }

    @Test
    fun showsThePhotosInTheOrderTheyWerePicked() = runTest {
        val picked = listOf("content://photo/c", "content://photo/a", "content://photo/b")

        val viewModel = viewModel(picked)

        assertEquals(picked, viewModel.photoUris)
        assertFalse(viewModel.state.value.showPageLimit)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertNull(viewModel.state.value.suggestedName)
    }

    @Test
    fun newPagesStartWithTheDefaultOptionsFromSettings() = runTest {
        val defaults =
            PdfOptions(pageSize = PageSize.Letter, margin = Margin.None, quality = Quality.High)
        settings.defaultPdfOptions.value = defaults

        val viewModel = viewModel()
        runCurrent()

        assertEquals(defaults, viewModel.state.value.options)
    }

    @Test
    fun anOptionChangedBeforeTheDefaultsArriveIsKept() = runTest {
        settings.defaultPdfOptions.value = PdfOptions(quality = Quality.High)
        val viewModel = viewModel()
        val chosen = PdfOptions(quality = Quality.Small)

        viewModel.onEvent(ArrangePagesEvent.OptionsChange(chosen))
        runCurrent()

        assertEquals(chosen, viewModel.state.value.options)
    }

    @Test
    fun backWithPagesAsksBeforeLeaving() = runTest {
        val viewModel = viewModel(photos(2))

        viewModel.onEvent(ArrangePagesEvent.BackClick)

        assertTrue(viewModel.state.value.showLeaveQuestion)
        assertFalse(viewModel.state.value.leave)
    }

    @Test
    fun stayKeepsThePagesAndLeaveCloses() = runTest {
        val viewModel = viewModel(photos(2))
        viewModel.onEvent(ArrangePagesEvent.BackClick)

        viewModel.onEvent(ArrangePagesEvent.LeaveDismiss)
        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertEquals(photos(2), viewModel.photoUris)
        assertFalse(viewModel.state.value.leave)

        viewModel.onEvent(ArrangePagesEvent.BackClick)
        viewModel.onEvent(ArrangePagesEvent.LeaveConfirm)
        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertTrue(viewModel.state.value.leave)
    }

    @Test
    fun backWithNoPagesLeftLeavesAtOnce() = runTest {
        val viewModel = viewModel(photos(1))
        viewModel.onEvent(ArrangePagesEvent.DeletePage(viewModel.keyOfPage(1)))

        viewModel.onEvent(ArrangePagesEvent.BackClick)

        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertTrue(viewModel.state.value.leave)
    }

    @Test
    fun theSamePhotoTwiceIsTwoPages() = runTest {
        val viewModel = viewModel(listOf("content://photo/a", "content://photo/a"))

        val keys = viewModel.state.value.pages.map { it.key }

        assertEquals(2, keys.toSet().size)
    }

    @Test
    fun keepsAllPhotosUpToTheLimit() = runTest {
        val viewModel = viewModel(photos(MAX_PHOTOS))

        assertEquals(photos(MAX_PHOTOS), viewModel.photoUris)
        assertFalse(viewModel.state.value.showPageLimit)
    }

    @Test
    fun keepsOnlyTheFirstPhotosOverTheLimitAndSaysSo() = runTest {
        val viewModel = viewModel(photos(MAX_PHOTOS + 5))

        assertEquals(photos(MAX_PHOTOS), viewModel.photoUris)
        assertTrue(viewModel.state.value.showPageLimit)

        viewModel.onEvent(ArrangePagesEvent.NoteShown)

        assertFalse(viewModel.state.value.showPageLimit)
    }

    @Test
    fun limitIsOneHundredPhotos() {
        // PRD F1, and the most the Android photo picker allows.
        assertEquals(100, MAX_PHOTOS)
    }

    // Arranging the pages (PRD F3)

    @Test
    fun tappingAPageOpensItsOptions() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(ArrangePagesEvent.PageClick(viewModel.keyOfPage(2)))

        assertEquals(viewModel.keyOfPage(2), viewModel.state.value.openPageKey)

        viewModel.onEvent(ArrangePagesEvent.PageOptionsDismiss)

        assertNull(viewModel.state.value.openPageKey)
    }

    @Test
    fun draggingAPageMovesIt() = runTest {
        val viewModel = viewModel(photos(4))

        viewModel.onEvent(
            ArrangePagesEvent.MovePage(viewModel.keyOfPage(1), viewModel.keyOfPage(3)),
        )

        assertEquals(listOf(1, 2, 0, 3).map { photos(4)[it] }, viewModel.photoUris)
    }

    @Test
    fun deletingAPageClosesItsOptionsAndOffersUndo() = runTest {
        val viewModel = viewModel(photos(3))
        val key = viewModel.keyOfPage(2)
        viewModel.onEvent(ArrangePagesEvent.PageClick(key))

        viewModel.onEvent(ArrangePagesEvent.DeletePage(key))

        assertEquals(listOf(photos(3)[0], photos(3)[2]), viewModel.photoUris)
        assertNull(viewModel.state.value.openPageKey)
        assertEquals(2, viewModel.state.value.deletedPage?.number)
    }

    @Test
    fun undoPutsTheDeletedPageBack() = runTest {
        val viewModel = viewModel(photos(3))
        viewModel.onEvent(ArrangePagesEvent.DeletePage(viewModel.keyOfPage(2)))

        viewModel.onEvent(ArrangePagesEvent.UndoDelete)

        assertEquals(photos(3), viewModel.photoUris)
        assertNull(viewModel.state.value.deletedPage)
    }

    @Test
    fun onceTheNoteHasGoneThePageCantComeBack() = runTest {
        val viewModel = viewModel(photos(3))
        viewModel.onEvent(ArrangePagesEvent.DeletePage(viewModel.keyOfPage(2)))

        viewModel.onEvent(ArrangePagesEvent.DeletedNoteShown)
        viewModel.onEvent(ArrangePagesEvent.UndoDelete)

        assertEquals(listOf(photos(3)[0], photos(3)[2]), viewModel.photoUris)
    }

    @Test
    fun withNoPagesLeftMakePdfDoesNothing() = runTest {
        val viewModel = viewModel(photos(1))
        viewModel.onEvent(ArrangePagesEvent.DeletePage(viewModel.keyOfPage(1)))

        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)

        assertTrue(viewModel.state.value.pages.isEmpty())
        assertNull(viewModel.state.value.suggestedName)
    }

    @Test
    fun addMoreOffersTheGalleryOrTheCamera() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(ArrangePagesEvent.AddMoreClick)

        assertTrue(viewModel.state.value.showAddMoreChoice)

        viewModel.onEvent(ArrangePagesEvent.AddMoreDismiss)

        assertFalse(viewModel.state.value.showAddMoreChoice)
    }

    @Test
    fun addMoreFromTheGalleryOpensThePickerForThePagesThatFit() = runTest {
        val viewModel = viewModel(photos(90))
        viewModel.onEvent(ArrangePagesEvent.AddMoreClick)

        viewModel.onEvent(ArrangePagesEvent.AddFromGalleryClick)

        assertFalse(viewModel.state.value.showAddMoreChoice)
        assertEquals(10, viewModel.state.value.photoPickerLimit)

        viewModel.onEvent(ArrangePagesEvent.PhotoPickerOpened)

        assertNull(viewModel.state.value.photoPickerLimit)
    }

    @Test
    fun addMoreByScanningOpensTheScannerForThePagesThatFit() = runTest {
        val viewModel = viewModel(photos(95))
        viewModel.onEvent(ArrangePagesEvent.AddMoreClick)

        viewModel.onEvent(ArrangePagesEvent.AddByScanClick)

        assertFalse(viewModel.state.value.showAddMoreChoice)
        assertEquals(5, viewModel.state.value.scannerPageLimit)

        viewModel.onEvent(ArrangePagesEvent.ScannerOpened)

        assertNull(viewModel.state.value.scannerPageLimit)
    }

    @Test
    fun withoutTheScannerTheGalleryIsOffered() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(ArrangePagesEvent.ScannerUnavailable)

        assertTrue(viewModel.state.value.showScannerUnavailable)

        viewModel.onEvent(ArrangePagesEvent.AddFromGalleryClick)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertEquals(MAX_PHOTOS - 3, viewModel.state.value.photoPickerLimit)
    }

    @Test
    fun theScannedPicturesAreDeletedWhenTheScreenCloses() = runTest {
        val scans = listOf("file:///cache/mlkit_docscan_ui_client/1.jpg")
        val viewModel = viewModel(photos(2))
        viewModel.onEvent(ArrangePagesEvent.PhotosAdd(scans))
        // A deleted page's picture goes too.
        viewModel.onEvent(ArrangePagesEvent.DeletePage(viewModel.keyOfPage(3)))
        viewModel.onEvent(ArrangePagesEvent.DeletedNoteShown)

        ViewModelStore().apply { put("arrange", viewModel) }.clear()
        runCurrent()

        assertEquals((photos(2) + scans).toSet(), scanFiles.deleted.toSet())
    }

    @Test
    fun addMoreWithAFullPdfSaysSoInsteadOfOpeningThePicker() = runTest {
        val viewModel = viewModel(photos(MAX_PHOTOS))

        viewModel.onEvent(ArrangePagesEvent.AddMoreClick)

        assertNull(viewModel.state.value.photoPickerLimit)
        assertTrue(viewModel.state.value.showPageLimit)
    }

    @Test
    fun addedPhotosComeAtTheEnd() = runTest {
        val viewModel = viewModel(photos(2))

        viewModel.onEvent(ArrangePagesEvent.PhotosAdd(listOf("content://photo/new")))

        assertEquals(photos(2) + "content://photo/new", viewModel.photoUris)
        assertFalse(viewModel.state.value.showPageLimit)
    }

    @Test
    fun addedPhotosOverTheLimitAreLeftOutAndSaysSo() = runTest {
        // Old phones' file picker has no limit.
        val viewModel = viewModel(photos(99))

        viewModel.onEvent(ArrangePagesEvent.PhotosAdd(listOf("content://new/1", "content://new/2")))

        assertEquals(photos(99) + "content://new/1", viewModel.photoUris)
        assertTrue(viewModel.state.value.showPageLimit)
    }

    @Test
    fun pdfIsMadeFromThePagesInTheirNewOrder() = runTest {
        val viewModel = viewModel(photos(3))
        viewModel.onEvent(
            ArrangePagesEvent.MovePage(viewModel.keyOfPage(3), viewModel.keyOfPage(1)),
        )

        viewModel.makePdf()
        runCurrent()

        val expected = listOf(photos(3)[2], photos(3)[0], photos(3)[1]).map(::PageSource)
        assertEquals(listOf(expected), photosToPdf.calls)
    }

    // Turn, crop, colours and replace (PRD F3)

    private val ArrangePagesViewModel.sources: List<PageSource>
        get() = state.value.pages.map { it.source }

    @Test
    fun turnRightTurnsOnlyThatPageAndKeepsItsOptionsOpen() = runTest {
        val viewModel = viewModel(photos(3))
        val key = viewModel.keyOfPage(2)
        viewModel.onEvent(ArrangePagesEvent.PageClick(key))

        viewModel.onEvent(ArrangePagesEvent.TurnRight(key))
        viewModel.onEvent(ArrangePagesEvent.TurnRight(key))

        assertEquals(listOf(0, 180, 0), viewModel.sources.map { it.rotation })
        assertEquals(key, viewModel.state.value.openPageKey)
    }

    @Test
    fun cropOpensTheCropScreenAndDoneKeepsTheCrop() = runTest {
        val viewModel = viewModel(photos(3))
        val key = viewModel.keyOfPage(3)
        viewModel.onEvent(ArrangePagesEvent.PageClick(key))

        viewModel.onEvent(ArrangePagesEvent.CropClick(key))

        assertEquals(key, viewModel.state.value.cropPageKey)
        assertNull("The options close", viewModel.state.value.openPageKey)

        val crop = CropRect(0.1f, 0.2f, 0.8f, 0.9f)
        viewModel.onEvent(ArrangePagesEvent.CropDone(crop))

        assertEquals(crop, viewModel.sources[2].crop)
        assertNull(viewModel.state.value.cropPageKey)
    }

    @Test
    fun closingTheCropScreenKeepsThePageAsItWas() = runTest {
        val viewModel = viewModel(photos(2))
        viewModel.onEvent(ArrangePagesEvent.CropClick(viewModel.keyOfPage(1)))

        viewModel.onEvent(ArrangePagesEvent.CropDismiss)

        assertNull(viewModel.state.value.cropPageKey)
        assertNull(viewModel.sources[0].crop)
    }

    @Test
    fun aFilterIsForOnePageUnlessUsedForAll() = runTest {
        val viewModel = viewModel(photos(3))

        viewModel.onEvent(ArrangePagesEvent.FilterChange(viewModel.keyOfPage(1), BW))

        assertEquals(listOf(BW, ORIGINAL, ORIGINAL), viewModel.sources.map { it.filter })

        viewModel.onEvent(ArrangePagesEvent.FilterForAll(PageFilter.Grey))

        assertEquals(List(3) { PageFilter.Grey }, viewModel.sources.map { it.filter })
    }

    @Test
    fun replacePhotoGivesThePageANewUntouchedPhotoWithItsColours() = runTest {
        val viewModel = viewModel(photos(2))
        val key = viewModel.keyOfPage(2)
        viewModel.onEvent(ArrangePagesEvent.TurnRight(key))
        viewModel.onEvent(ArrangePagesEvent.FilterChange(key, BW))

        viewModel.onEvent(ArrangePagesEvent.ReplaceClick(key))

        assertTrue(viewModel.state.value.openReplacePicker)

        viewModel.onEvent(ArrangePagesEvent.ReplacePickerOpened)
        viewModel.onEvent(ArrangePagesEvent.PhotoReplace("content://photo/new"))

        assertFalse(viewModel.state.value.openReplacePicker)
        assertEquals(PageSource("content://photo/new", filter = BW), viewModel.sources[1])
        assertEquals(key, viewModel.keyOfPage(2))
    }

    @Test
    fun aReplacedPhotoWithoutAReplaceClickChangesNothing() = runTest {
        val viewModel = viewModel(photos(2))

        viewModel.onEvent(ArrangePagesEvent.PhotoReplace("content://photo/new"))

        assertEquals(photos(2), viewModel.photoUris)
    }

    @Test
    fun thePdfIsMadeWithThePagesChanges() = runTest {
        val viewModel = viewModel(photos(2))
        viewModel.onEvent(ArrangePagesEvent.TurnRight(viewModel.keyOfPage(1)))
        viewModel.onEvent(ArrangePagesEvent.FilterChange(viewModel.keyOfPage(2), BW))

        viewModel.makePdf()
        runCurrent()

        val expected = listOf(
            PageSource(photos(2)[0], rotation = 90),
            PageSource(photos(2)[1], filter = BW),
        )
        assertEquals(listOf(expected), photosToPdf.calls)
    }

    // PDF options (PRD F4)

    /**
     * Past the short wait before an estimate, then everything due. (advanceUntilIdle() would stop
     * before the JobRunner job, which runs in the test's background scope.)
     */
    private fun TestScope.letTheEstimateFinish() {
        advanceTimeBy(1_000)
        runCurrent()
    }

    @Test
    fun optionsOpenAndCloseWithTheDefaultsChosen() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePagesEvent.OptionsClick)

        assertTrue(viewModel.state.value.showOptions)
        assertEquals(PdfOptions(), viewModel.state.value.options)

        viewModel.onEvent(ArrangePagesEvent.OptionsDismiss)

        assertFalse(viewModel.state.value.showOptions)
    }

    @Test
    fun thePdfIsMadeWithTheChosenOptions() = runTest {
        val viewModel = viewModel()
        val chosen = PdfOptions(
            pageSize = PageSize.Letter,
            margin = Margin.None,
            quality = Quality.Small,
            targetSizeBytes = 200_000,
        )

        viewModel.onEvent(ArrangePagesEvent.OptionsChange(chosen))
        viewModel.makePdf()
        runCurrent()

        assertEquals(chosen, photosToPdf.options)
    }

    @Test
    fun theEstimateIsWorkedOutWhileTheOptionsAreOpen() = runTest {
        estimator.bytes = 2_400_000
        val viewModel = viewModel(photos(3))
        runCurrent()
        assertEquals("not while closed", 0, estimator.calls.size)

        viewModel.onEvent(ArrangePagesEvent.OptionsClick)
        runCurrent()

        assertTrue(viewModel.state.value.isEstimating)
        assertNull(viewModel.state.value.estimatedBytes)

        letTheEstimateFinish()

        assertFalse(viewModel.state.value.isEstimating)
        assertEquals(2_400_000L, viewModel.state.value.estimatedBytes)
        assertEquals(listOf(photos(3).map(::PageSource) to PdfOptions()), estimator.calls)
    }

    @Test
    fun theEstimateFollowsTheChoices() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePagesEvent.OptionsClick)
        letTheEstimateFinish()

        viewModel.onEvent(ArrangePagesEvent.OptionsChange(PdfOptions(quality = Quality.High)))
        letTheEstimateFinish()

        assertEquals(PdfOptions(quality = Quality.High), estimator.calls.last().second)
    }

    @Test
    fun quickChangesAreEstimatedOnceAtTheEnd() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePagesEvent.OptionsClick)

        viewModel.onEvent(ArrangePagesEvent.OptionsChange(PdfOptions(quality = Quality.High)))
        runCurrent()
        viewModel.onEvent(ArrangePagesEvent.OptionsChange(PdfOptions(quality = Quality.Small)))
        letTheEstimateFinish()

        assertEquals(listOf(PdfOptions(quality = Quality.Small)), estimator.calls.map { it.second })
    }

    @Test
    fun theSizeLimitDoesNotChangeTheEstimate() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePagesEvent.OptionsClick)
        letTheEstimateFinish()

        viewModel.onEvent(ArrangePagesEvent.OptionsChange(PdfOptions(targetSizeBytes = 200_000)))
        letTheEstimateFinish()

        assertEquals(1, estimator.calls.size)
        assertEquals(PdfOptions(), estimator.calls.single().second)
    }

    @Test
    fun anEstimateThatCantBeWorkedOutShowsNothing() = runTest {
        estimator.failure = FileNotFoundException("The photo is gone")
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePagesEvent.OptionsClick)
        letTheEstimateFinish()

        assertFalse(viewModel.state.value.isEstimating)
        assertNull(viewModel.state.value.estimatedBytes)
    }

    // The name dialog (PRD F5, §5: Name → Making… → Done)

    @Test
    fun makePdfOpensTheNameDialogWithTheDateAndTime() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)
        runCurrent()

        assertEquals("PDF_Banao_16-Oct-2026_14-30", viewModel.state.value.suggestedName)
        assertFalse(viewModel.state.value.isMakingPdf)
        assertTrue("Nothing is made before the name", photosToPdf.calls.isEmpty())
    }

    @Test
    fun closingTheNameDialogMakesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)

        viewModel.onEvent(ArrangePagesEvent.NameDismiss)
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

        viewModel.onEvent(ArrangePagesEvent.DoneScreenOpen)

        assertNull(viewModel.state.value.savedPdf)
    }

    @Test
    fun cancelGoesBackToTheListAndStopsTheJob() = runTest {
        photosToPdf.pauseAfterFirstPage = CompletableDeferred()
        val viewModel = viewModel(photos(3))
        viewModel.makePdf()
        runCurrent()

        viewModel.onEvent(ArrangePagesEvent.CancelClick)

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

        viewModel.onEvent(ArrangePagesEvent.ErrorShown)

        assertNull(viewModel.state.value.error)
    }

    @Test
    fun makePdfWhileMakingDoesNotOpenTheDialogOrStartASecondPdf() = runTest {
        val pause = CompletableDeferred<Unit>()
        photosToPdf.pauseAfterFirstPage = pause
        val viewModel = viewModel(photos(3))
        viewModel.makePdf()
        runCurrent()

        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)
        viewModel.onEvent(ArrangePagesEvent.NameConfirm("Again"))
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
        viewModel.onEvent(ArrangePagesEvent.CancelClick)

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

        viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)

        assertNull(viewModel.state.value.permissionToAsk)
    }

    @Test
    fun makesThePdfWithTheChosenNameOnceThePermissionIsGiven() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.makePdf("Bills")
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)

        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted = true))
        runCurrent()

        assertEquals(listOf("Bills"), photosToPdf.names)
        assertEquals(FakePhotosToPdf.saved("Bills", pageCount = 3), viewModel.state.value.savedPdf)
    }

    @Test
    fun saysWhyWhenThePermissionIsRefused() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.makePdf("Bills")
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)

        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted = false))
        runCurrent()

        assertTrue(viewModel.state.value.showPermissionNeeded)
        assertTrue(photosToPdf.calls.isEmpty())

        viewModel.onEvent(ArrangePagesEvent.NoteShown)

        assertFalse(viewModel.state.value.showPermissionNeeded)
    }

    @Test
    fun afterARefusalTheNameDialogSuggestsTheTypedNameAgain() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.makePdf("Electricity bill")
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted = false))

        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)

        assertEquals("Electricity bill", viewModel.state.value.suggestedName)

        // Allowed this time: the PDF is made, and the next one gets the date and time again.
        viewModel.onEvent(ArrangePagesEvent.NameConfirm("Electricity bill"))
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted = true))
        runCurrent()
        viewModel.onEvent(ArrangePagesEvent.MakePdfClick)

        assertEquals(listOf("Electricity bill"), photosToPdf.names)
        assertEquals("PDF_Banao_16-Oct-2026_14-30", viewModel.state.value.suggestedName)
    }

    @Test
    fun aPermissionAnswerWithoutAQuestionMakesNothing() = runTest {
        // For example after Android closed and reopened the app while the question was shown.
        val viewModel = viewModel()

        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted = true))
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

    private class FakeEstimator : PdfSizeEstimator {
        var bytes = 1_000_000L
        var failure: Exception? = null
        val calls = mutableListOf<Pair<List<PageSource>, PdfOptions>>()

        override suspend fun estimate(
            pages: List<PageSource>,
            options: PdfOptions,
        ): Long {
            calls += pages to options
            failure?.let { throw it }
            return bytes
        }
    }

    private class FakeScanFiles : ScanFiles {
        val deleted = mutableListOf<String>()

        override suspend fun deleteScans(photoUris: List<String>) {
            deleted += photoUris
        }
    }

    private class FakeStoragePermission : StoragePermission {
        var missing: String? = null

        override fun missingPermission(): String? = missing
    }

    private companion object {
        const val DEFAULT_NAME = "PDF_Banao_16-Oct-2026_14-30"
        const val WRITE_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE"
        val BW = PageFilter.BlackAndWhite
        val ORIGINAL = PageFilter.Original
    }
}
