package io.github.zav.pdfbanao.feature.create.idcard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import io.github.zav.pdfbanao.core.data.IdCardToPdf
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.ScanFiles
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.feature.create.FakeSettingsRepository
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
class IdCardViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val idCardToPdf = FakeIdCardToPdf()
    private val storagePermission = FakeStoragePermission()
    private val scanFiles = FakeScanFiles()
    private val settings = FakeSettingsRepository()

    // 16 Oct 2026, 14:30, in the phone's time zone (UTC here).
    private val clock = Clock.fixed(Instant.parse("2026-10-16T14:30:00Z"), ZoneOffset.UTC)

    private val frontPhoto = "content://media/picker/0/front"
    private val backPhoto = "content://media/picker/0/back"
    private val scan = "file:///cache/mlkit_docscan_ui_client/1.jpg"

    private fun TestScope.viewModel() = IdCardViewModel(
        SavedStateHandle(),
        JobRunner(backgroundScope),
        idCardToPdf,
        scanFiles,
        storagePermission,
        clock,
        settings,
    )

    /** "Photo from gallery" for [side], and the user picks [photo]. */
    private fun IdCardViewModel.pick(
        side: CardSide,
        photo: String,
    ) {
        onEvent(IdCardEvent.FromGalleryClick(side))
        onEvent(IdCardEvent.PhotoPickerOpened)
        onEvent(IdCardEvent.PhotosAdd(listOf(photo)))
    }

    /** Taps "Make PDF", then "Make PDF" in the name dialog with [name]. */
    private fun IdCardViewModel.makePdf(name: String = DEFAULT_NAME) {
        onEvent(IdCardEvent.MakePdfClick)
        onEvent(IdCardEvent.NameConfirm(name))
    }

    // Adding the sides

    @Test
    fun startsEmptyAndThePdfCantBeMadeYet() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(IdCardEvent.MakePdfClick)

        val state = viewModel.state.value
        assertNull(state.front)
        assertNull(state.back)
        assertFalse(state.canMakePdf)
        assertNull(state.suggestedName)
    }

    @Test
    fun theGalleryOpensOnceAndItsPhotoGoesToThatSide() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(IdCardEvent.FromGalleryClick(CardSide.Back))
        assertTrue(viewModel.state.value.openPhotoPicker)
        viewModel.onEvent(IdCardEvent.PhotoPickerOpened)
        assertFalse(viewModel.state.value.openPhotoPicker)
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(backPhoto)))

        assertNull(viewModel.state.value.front)
        assertEquals(PageSource(backPhoto), viewModel.state.value.back)
    }

    @Test
    fun theScannerOpensForOnePageAndItsPictureGoesToThatSide() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(IdCardEvent.ScanClick(CardSide.Front))
        assertTrue(viewModel.state.value.openScanner)
        viewModel.onEvent(IdCardEvent.ScannerOpened)
        assertFalse(viewModel.state.value.openScanner)
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(scan, "file:///cache/other.jpg")))

        assertEquals(PageSource(scan), viewModel.state.value.front)
        assertTrue(viewModel.state.value.canMakePdf)
    }

    @Test
    fun aPhotoNobodyAskedForIsLeftOut() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        // For example a second result after the first one was used.
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(backPhoto)))

        assertEquals(PageSource(frontPhoto), viewModel.state.value.front)
        assertNull(viewModel.state.value.back)
    }

    @Test
    fun withoutTheScannerTheGalleryIsOfferedForTheSameSide() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(IdCardEvent.ScanClick(CardSide.Back))
        viewModel.onEvent(IdCardEvent.ScannerOpened)

        viewModel.onEvent(IdCardEvent.ScannerUnavailable)
        assertTrue(viewModel.state.value.showScannerUnavailable)
        viewModel.onEvent(IdCardEvent.PickFromGalleryClick)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertTrue(viewModel.state.value.openPhotoPicker)
        viewModel.onEvent(IdCardEvent.PhotoPickerOpened)
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(backPhoto)))
        assertEquals(PageSource(backPhoto), viewModel.state.value.back)
    }

    @Test
    fun closingTheScannerDialogAddsNothing() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(IdCardEvent.ScanClick(CardSide.Front))
        viewModel.onEvent(IdCardEvent.ScannerUnavailable)

        viewModel.onEvent(IdCardEvent.ScannerUnavailableDismiss)
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(frontPhoto)))

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertNull(viewModel.state.value.front)
    }

    @Test
    fun backWithNothingAddedLeavesAtOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(IdCardEvent.BackClick)

        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertTrue(viewModel.state.value.leave)
    }

    @Test
    fun backWithASideAsksBeforeLeaving() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Back, backPhoto)

        viewModel.onEvent(IdCardEvent.BackClick)
        assertTrue(viewModel.state.value.showLeaveQuestion)
        viewModel.onEvent(IdCardEvent.LeaveDismiss)
        assertFalse(viewModel.state.value.showLeaveQuestion)
        assertFalse(viewModel.state.value.leave)
        assertEquals(PageSource(backPhoto), viewModel.state.value.back)

        viewModel.onEvent(IdCardEvent.BackClick)
        viewModel.onEvent(IdCardEvent.LeaveConfirm)
        assertTrue(viewModel.state.value.leave)
    }

    // Turn, crop, change, remove

    @Test
    fun turnAndCropChangeOnlyThatSide() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.pick(CardSide.Back, backPhoto)
        val crop = CropRect(0.1f, 0.2f, 0.9f, 0.8f)

        viewModel.onEvent(IdCardEvent.TurnRight(CardSide.Back))
        viewModel.onEvent(IdCardEvent.CropClick(CardSide.Front))
        assertEquals(CardSide.Front, viewModel.state.value.cropSide)
        viewModel.onEvent(IdCardEvent.CropDone(crop))

        val state = viewModel.state.value
        assertNull(state.cropSide)
        assertEquals(PageSource(frontPhoto, crop = crop), state.front)
        assertEquals(PageSource(backPhoto, rotation = 90), state.back)
    }

    @Test
    fun closingTheCropScreenChangesNothing() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.onEvent(IdCardEvent.CropClick(CardSide.Front))
        viewModel.onEvent(IdCardEvent.CropDismiss)

        assertNull(viewModel.state.value.cropSide)
        assertEquals(PageSource(frontPhoto), viewModel.state.value.front)
    }

    @Test
    fun changeGivesTheSideANewPhoto() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.onEvent(IdCardEvent.TurnRight(CardSide.Front))

        viewModel.pick(CardSide.Front, backPhoto)

        assertEquals(PageSource(backPhoto), viewModel.state.value.front)
    }

    @Test
    fun removeTakesTheSideOff() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.pick(CardSide.Back, backPhoto)

        viewModel.onEvent(IdCardEvent.RemoveClick(CardSide.Back))

        assertEquals(PageSource(frontPhoto), viewModel.state.value.front)
        assertNull(viewModel.state.value.back)
    }

    @Test
    fun makeBiggerCanBeTurnedOnAndOff() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(IdCardEvent.MakeBiggerChange(true))
        assertTrue(viewModel.state.value.makeBigger)
        viewModel.onEvent(IdCardEvent.MakeBiggerChange(false))
        assertFalse(viewModel.state.value.makeBigger)
    }

    // Making and saving

    @Test
    fun theNameDialogSuggestsAnIdCardName() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.onEvent(IdCardEvent.MakePdfClick)

        assertEquals(DEFAULT_NAME, viewModel.state.value.suggestedName)
        viewModel.onEvent(IdCardEvent.NameDismiss)
        assertNull(viewModel.state.value.suggestedName)
    }

    @Test
    fun makesThePdfOfTheCardAsItIsOnScreen() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.pick(CardSide.Back, backPhoto)
        viewModel.onEvent(IdCardEvent.TurnRight(CardSide.Back))
        viewModel.onEvent(IdCardEvent.MakeBiggerChange(true))

        viewModel.makePdf("Aadhaar")
        runCurrent()

        val card = IdCard(
            front = PageSource(frontPhoto),
            back = PageSource(backPhoto, rotation = 90),
            makeBigger = true,
        )
        assertEquals(listOf(card), idCardToPdf.cards)
        assertEquals(listOf("Aadhaar"), idCardToPdf.names)
        // The default quality from Settings: Medium until the user changes it.
        assertEquals(Quality.Medium, idCardToPdf.quality)
        assertEquals(FakeIdCardToPdf.saved("Aadhaar"), viewModel.state.value.savedPdf)
        viewModel.onEvent(IdCardEvent.DoneScreenOpen)
        assertNull(viewModel.state.value.savedPdf)
    }

    @Test
    fun theQualityIsTheDefaultFromSettings() = runTest {
        settings.defaultPdfOptions.value = PdfOptions(quality = Quality.High)
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.makePdf()
        runCurrent()

        assertEquals(Quality.High, idCardToPdf.quality)
    }

    @Test
    fun theFrontAloneIsEnough() = runTest {
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.makePdf()
        runCurrent()

        assertEquals(listOf(IdCard(front = PageSource(frontPhoto))), idCardToPdf.cards)
    }

    @Test
    fun whileMakingTheScreenShowsItAndEditsAreIgnored() = runTest {
        idCardToPdf.pause = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.makePdf()
        runCurrent()
        viewModel.onEvent(IdCardEvent.TurnRight(CardSide.Front))
        viewModel.onEvent(IdCardEvent.RemoveClick(CardSide.Front))

        assertTrue(viewModel.state.value.isMakingPdf)
        assertEquals(PageSource(frontPhoto), viewModel.state.value.front)
    }

    @Test
    fun cancelGoesBackAndStopsTheJob() = runTest {
        idCardToPdf.pause = CompletableDeferred()
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.makePdf()
        runCurrent()

        viewModel.onEvent(IdCardEvent.CancelClick)
        runCurrent()

        assertFalse(viewModel.state.value.isMakingPdf)
        assertTrue("The job should be stopped", idCardToPdf.wasStopped)
        assertNull(viewModel.state.value.savedPdf)
    }

    @Test
    fun aProblemIsShownUntilTheMessageGoesAway() = runTest {
        idCardToPdf.failure = FileNotFoundException("The photo is gone")
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.makePdf()
        runCurrent()

        assertEquals(AppError.FileNotFound, viewModel.state.value.error)
        viewModel.onEvent(IdCardEvent.ErrorShown)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun onAndroid8And9ThePermissionIsAskedFirst() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)

        viewModel.makePdf()
        assertEquals(WRITE_STORAGE, viewModel.state.value.permissionToAsk)
        viewModel.onEvent(IdCardEvent.StoragePermissionAsked)
        assertNull(viewModel.state.value.permissionToAsk)
        assertTrue(idCardToPdf.cards.isEmpty())

        viewModel.onEvent(IdCardEvent.StoragePermissionResult(isGranted = true))
        runCurrent()

        assertEquals(1, idCardToPdf.cards.size)
    }

    @Test
    fun withoutThePermissionItSaysWhy() = runTest {
        storagePermission.missing = WRITE_STORAGE
        val viewModel = viewModel()
        viewModel.pick(CardSide.Front, frontPhoto)
        viewModel.makePdf()

        viewModel.onEvent(IdCardEvent.StoragePermissionResult(isGranted = false))
        runCurrent()

        assertTrue(viewModel.state.value.showPermissionNeeded)
        assertTrue(idCardToPdf.cards.isEmpty())
        viewModel.onEvent(IdCardEvent.NoteShown)
        assertFalse(viewModel.state.value.showPermissionNeeded)
    }

    @Test
    fun theScannedPicturesAreDeletedWhenTheScreenCloses() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(IdCardEvent.ScanClick(CardSide.Front))
        viewModel.onEvent(IdCardEvent.PhotosAdd(listOf(scan)))
        // A scan that was changed for another photo goes too.
        viewModel.pick(CardSide.Front, frontPhoto)

        ViewModelStore().apply { put("id-card", viewModel) }.clear()
        runCurrent()

        assertEquals(setOf(scan, frontPhoto), scanFiles.deleted.toSet())
    }

    /** Pretends to make and save the PDF, and remembers what it was asked to do. */
    private class FakeIdCardToPdf : IdCardToPdf {
        /** When set, the job waits after the first side until this is completed. */
        var pause: CompletableDeferred<Unit>? = null
        var failure: Exception? = null
        val cards = mutableListOf<IdCard>()
        val names = mutableListOf<String>()
        var quality: Quality? = null
        var wasStopped = false

        override suspend fun makePdf(
            card: IdCard,
            quality: Quality,
            name: String,
            onProgress: (JobProgress) -> Unit,
        ): PdfDocumentInfo {
            cards += card
            names += name
            this.quality = quality
            var isFinished = false
            try {
                onProgress(JobProgress(1, card.sides.size))
                pause?.await()
                failure?.let { throw it }
                isFinished = true
            } finally {
                if (!isFinished && failure == null) wasStopped = true
            }
            return saved(name)
        }

        companion object {
            fun saved(name: String) = PdfDocumentInfo(
                id = 1,
                uri = "content://media/external_primary/file/8",
                name = "$name.pdf",
                sizeBytes = 98_765,
                pageCount = 1,
                createdAt = Instant.EPOCH,
                isLocked = false,
            )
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
        const val DEFAULT_NAME = "ID_card_16-Oct-2026_14-30"
        const val WRITE_STORAGE = "android.permission.WRITE_EXTERNAL_STORAGE"
    }
}
