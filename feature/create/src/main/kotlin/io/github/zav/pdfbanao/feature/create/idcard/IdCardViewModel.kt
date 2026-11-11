package io.github.zav.pdfbanao.feature.create.idcard

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.IdCardToPdf
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PdfNames
import io.github.zav.pdfbanao.core.data.ScanFiles
import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.IdCard
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.create.arrange.MakePdfFlow
import io.github.zav.pdfbanao.feature.create.arrange.MakePdfState
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** A side of the ID card. */
@Serializable
enum class CardSide { Front, Back }

/** Everything the ID card screen shows (PRD F8). */
data class IdCardUiState(
    /** The front's photo, as the user turned and cut it. Null until the user adds it. */
    val front: PageSource? = null,
    /** The back's photo. Null until the user adds it; the PDF can be made without it. */
    val back: PageSource? = null,
    /** "Make bigger": the sides fill the page's width instead of being the card's real size. */
    val makeBigger: Boolean = false,
    /**
     * True when the photo picker should open for the side being added. [IdCardRoute] opens it,
     * then sends [IdCardEvent.PhotoPickerOpened].
     */
    val openPhotoPicker: Boolean = false,
    /**
     * True when the camera scanner should open for the side being added. [IdCardRoute] opens it,
     * then sends [IdCardEvent.ScannerOpened].
     */
    val openScanner: Boolean = false,
    /** True while the "Scanning isn't available" dialog is open (PRD F2). */
    val showScannerUnavailable: Boolean = false,
    /** The side being cut, while the crop screen is open. */
    val cropSide: CardSide? = null,
    /** See [io.github.zav.pdfbanao.feature.create.arrange.ArrangePagesUiState.suggestedName]. */
    val suggestedName: String? = null,
    /** The permission to ask for before saving (Android 8 and 9 only). */
    val permissionToAsk: String? = null,
    /** True after the user said no to the permission, until [IdCardEvent.NoteShown]. */
    val showPermissionNeeded: Boolean = false,
    /** True while the PDF is being made and saved. */
    val isMakingPdf: Boolean = false,
    /** Which side is being made. */
    val progress: JobProgress? = null,
    /**
     * The PDF that was just made and saved. [IdCardRoute] then opens the Done screen and sends
     * [IdCardEvent.DoneScreenOpen].
     */
    val savedPdf: PdfDocumentInfo? = null,
    /** A problem to tell the user about, until [IdCardEvent.ErrorShown]. */
    val error: AppError? = null,
    /**
     * True while "Leave without making the PDF?" is open: Back was pressed while there is work to
     * lose (PRD §3.6), until the user picks Stay or Leave.
     */
    val showLeaveQuestion: Boolean = false,
    /** True when the screen should close. [IdCardRoute] then goes back. */
    val leave: Boolean = false,
) {
    /** The PDF can be made once the front is there. */
    val canMakePdf: Boolean get() = front != null

    fun photoOf(side: CardSide): PageSource? = when (side) {
        CardSide.Front -> front
        CardSide.Back -> back
    }
}

/** Everything the user can do on the ID card screen. */
sealed interface IdCardEvent {
    /**
     * The back arrow or the phone's Back button. With nothing to lose the screen closes; otherwise
     * "Leave without making the PDF?" opens first.
     */
    data object BackClick : IdCardEvent

    /** "Leave" in "Leave without making the PDF?". */
    data object LeaveConfirm : IdCardEvent

    /** "Stay" (or Back) in "Leave without making the PDF?". */
    data object LeaveDismiss : IdCardEvent

    /** "Photo from gallery" for a side (also in its Change menu). */
    data class FromGalleryClick(
        val side: CardSide,
    ) : IdCardEvent

    /** "Scan with camera" for a side (also in its Change menu). */
    data class ScanClick(
        val side: CardSide,
    ) : IdCardEvent

    /** The photo picker was opened. */
    data object PhotoPickerOpened : IdCardEvent

    /** The camera scanner was opened. */
    data object ScannerOpened : IdCardEvent

    /** The photo picker or the scanner gave photos: the first one is the side being added. */
    data class PhotosAdd(
        val photoUris: List<String>,
    ) : IdCardEvent

    /** The camera scanner couldn't start (no or old Google Play services). */
    data object ScannerUnavailable : IdCardEvent

    /** "Pick from gallery" in the "Scanning isn't available" dialog. */
    data object PickFromGalleryClick : IdCardEvent

    /** The "Scanning isn't available" dialog was closed. */
    data object ScannerUnavailableDismiss : IdCardEvent

    /** "Turn right" for a side. */
    data class TurnRight(
        val side: CardSide,
    ) : IdCardEvent

    /** "Crop" for a side: the crop screen opens. */
    data class CropClick(
        val side: CardSide,
    ) : IdCardEvent

    /** Done on the crop screen, with the part to keep (null: the whole photo). */
    data class CropDone(
        val crop: CropRect?,
    ) : IdCardEvent

    /** The crop screen was closed without a change. */
    data object CropDismiss : IdCardEvent

    /** "Remove" in a side's Change menu. */
    data class RemoveClick(
        val side: CardSide,
    ) : IdCardEvent

    /** The "Make bigger" switch. */
    data class MakeBiggerChange(
        val makeBigger: Boolean,
    ) : IdCardEvent

    /** "Make PDF": the name dialog opens. */
    data object MakePdfClick : IdCardEvent

    /** "Make PDF" in the name dialog, with the name in the box. */
    data class NameConfirm(
        val name: String,
    ) : IdCardEvent

    /** The name dialog was closed. */
    data object NameDismiss : IdCardEvent

    /** [IdCardRoute] has asked Android for the permission. */
    data object StoragePermissionAsked : IdCardEvent

    /** The user answered Android's permission question. */
    data class StoragePermissionResult(
        val isGranted: Boolean,
    ) : IdCardEvent

    /** "Settings" in the "permission needed" note. [IdCardRoute] opens the app's settings. */
    data object AppSettingsClick : IdCardEvent

    /** Cancel (or Back) while the PDF is being made. */
    data object CancelClick : IdCardEvent

    /** [IdCardRoute] has opened the Done screen for the saved PDF. */
    data object DoneScreenOpen : IdCardEvent

    /** The "permission needed" note has gone away. */
    data object NoteShown : IdCardEvent

    /** The problem message has gone away. */
    data object ErrorShown : IdCardEvent
}

/**
 * The ID card screen (PRD F8): the user adds the card's front and back (gallery or camera), turns
 * and cuts them, and makes a one-page A4 PDF of them at the card's real size, or bigger.
 *
 * The sides are saved in [savedStateHandle], so they come back after Android closes the app in the
 * background, also while the photo picker or the camera is open (decision 014). "Make PDF" and what
 * follows is in [MakePdfFlow].
 */
@HiltViewModel
class IdCardViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val jobRunner: JobRunner,
    idCardToPdf: IdCardToPdf,
    private val scanFiles: ScanFiles,
    storagePermission: StoragePermission,
    clock: Clock,
    settings: SettingsRepository,
) : ViewModel() {
    /** What Android saves. Kept the same as [state]. */
    private var saved: SavedIdCard by savedStateHandle.saved(key = CARD_KEY) { SavedIdCard() }

    /** Every photo this screen had, so the scanner's pictures can be deleted at the end. */
    private val photosSeen = listOfNotNull(saved.front, saved.back)
        .map { it.photoUri }
        .toMutableSet()

    private val _state = MutableStateFlow(
        IdCardUiState(front = saved.front, back = saved.back, makeBigger = saved.makeBigger),
    )
    val state: StateFlow<IdCardUiState> = _state.asStateFlow()

    /** "Make PDF" → name → (permission) → making and saving. */
    private val making = MakePdfFlow(
        state = _state,
        read = IdCardUiState::making,
        write = IdCardUiState::withMaking,
        scope = viewModelScope,
        jobRunner = jobRunner,
        storagePermission = storagePermission,
        clock = clock,
        canMake = IdCardUiState::canMakePdf,
        defaultName = PdfNames::defaultIdCardName,
        makePdf = { from, name, onProgress ->
            val card = IdCard(
                front = checkNotNull(from.front),
                back = from.back,
                makeBigger = from.makeBigger,
            )
            // The default quality from Settings (PRD F18).
            val quality = settings.defaultPdfOptions.first().quality
            idCardToPdf.makePdf(card, quality, name, onProgress)
        },
    )

    fun onEvent(event: IdCardEvent) {
        when (event) {
            is IdCardEvent.FromGalleryClick -> {
                saved = saved.copy(addingTo = event.side)
                _state.update { it.copy(openPhotoPicker = true) }
            }

            is IdCardEvent.ScanClick -> {
                saved = saved.copy(addingTo = event.side)
                _state.update { it.copy(openScanner = true) }
            }

            IdCardEvent.PhotoPickerOpened -> _state.update { it.copy(openPhotoPicker = false) }

            IdCardEvent.ScannerOpened -> _state.update { it.copy(openScanner = false) }

            is IdCardEvent.PhotosAdd -> addPhoto(event.photoUris)

            IdCardEvent.ScannerUnavailable -> _state.update {
                it.copy(showScannerUnavailable = true)
            }

            IdCardEvent.PickFromGalleryClick ->
                _state.update { it.copy(showScannerUnavailable = false, openPhotoPicker = true) }

            IdCardEvent.ScannerUnavailableDismiss -> {
                saved = saved.copy(addingTo = null)
                _state.update { it.copy(showScannerUnavailable = false) }
            }

            is IdCardEvent.TurnRight -> editSide(event.side) { it.turnedRight() }

            is IdCardEvent.CropClick -> _state.update { it.copy(cropSide = event.side) }

            is IdCardEvent.CropDone -> {
                val side = _state.value.cropSide ?: return
                _state.update { it.copy(cropSide = null) }
                editSide(side) { it.copy(crop = event.crop) }
            }

            IdCardEvent.CropDismiss -> _state.update { it.copy(cropSide = null) }

            is IdCardEvent.RemoveClick -> edit { it.withSide(event.side, null) }

            is IdCardEvent.MakeBiggerChange -> edit { it.copy(makeBigger = event.makeBigger) }

            IdCardEvent.MakePdfClick -> making.openNameDialog()

            is IdCardEvent.NameConfirm -> making.confirmName(event.name)

            IdCardEvent.NameDismiss -> _state.update { it.copy(suggestedName = null) }

            IdCardEvent.StoragePermissionAsked -> _state.update { it.copy(permissionToAsk = null) }

            is IdCardEvent.StoragePermissionResult -> making.permissionAnswered(event.isGranted)

            IdCardEvent.CancelClick -> making.cancel()

            IdCardEvent.DoneScreenOpen -> _state.update { it.copy(savedPdf = null) }

            IdCardEvent.NoteShown -> _state.update { it.copy(showPermissionNeeded = false) }

            IdCardEvent.ErrorShown -> _state.update { it.copy(error = null) }

            IdCardEvent.BackClick ->
                _state.update {
                    val isEmpty = it.front == null && it.back == null
                    if (isEmpty) it.copy(leave = true) else it.copy(showLeaveQuestion = true)
                }

            IdCardEvent.LeaveConfirm ->
                _state.update { it.copy(showLeaveQuestion = false, leave = true) }

            IdCardEvent.LeaveDismiss -> _state.update { it.copy(showLeaveQuestion = false) }

            // Handled by IdCardRoute.
            IdCardEvent.AppSettingsClick -> Unit
        }
    }

    /** The picker or scanner gave photos for the side being added. Only the first one is used. */
    private fun addPhoto(photoUris: List<String>) {
        val side = saved.addingTo ?: return
        val photoUri = photoUris.firstOrNull() ?: return
        saved = saved.copy(addingTo = null)
        photosSeen += photoUris
        edit { it.withSide(side, PageSource(photoUri)) }
    }

    private fun editSide(
        side: CardSide,
        change: (PageSource) -> PageSource,
    ) {
        if (_state.value.isMakingPdf) return
        edit { state -> state.photoOf(side)?.let { state.withSide(side, change(it)) } ?: state }
    }

    /** Changes the card, and saves it for Android. */
    private fun edit(change: (IdCardUiState) -> IdCardUiState) {
        if (_state.value.isMakingPdf) return
        _state.update(change)
        val state = _state.value
        saved = saved.copy(front = state.front, back = state.back, makeBigger = state.makeBigger)
    }

    override fun onCleared() {
        // Nobody can see the result any more (the screen is gone), so don't keep the phone busy.
        making.stop()
        // The scanner's pictures are photos of the user's card: don't leave them behind
        // (decision 012). A JobRunner job, because the screen's own scope is ending.
        val photos = photosSeen.toList()
        jobRunner.start { scanFiles.deleteScans(photos) }
    }

    private companion object {
        const val CARD_KEY = "id_card"
    }
}

/** The card as Android saves it, and the side being added while the picker or camera is open. */
@Serializable
private data class SavedIdCard(
    val front: PageSource? = null,
    val back: PageSource? = null,
    val makeBigger: Boolean = false,
    val addingTo: CardSide? = null,
)

private fun IdCardUiState.withSide(
    side: CardSide,
    photo: PageSource?,
) = when (side) {
    CardSide.Front -> copy(front = photo)
    CardSide.Back -> copy(back = photo)
}

internal fun IdCardUiState.making() = MakePdfState(
    suggestedName = suggestedName,
    permissionToAsk = permissionToAsk,
    showPermissionNeeded = showPermissionNeeded,
    isMakingPdf = isMakingPdf,
    progress = progress,
    savedPdf = savedPdf,
    error = error,
)

internal fun IdCardUiState.withMaking(making: MakePdfState) = copy(
    suggestedName = making.suggestedName,
    permissionToAsk = making.permissionToAsk,
    showPermissionNeeded = making.showPermissionNeeded,
    isMakingPdf = making.isMakingPdf,
    progress = making.progress,
    savedPdf = making.savedPdf,
    error = making.error,
)
