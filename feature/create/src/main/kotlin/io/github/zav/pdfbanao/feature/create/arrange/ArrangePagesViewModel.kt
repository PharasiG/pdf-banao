package io.github.zav.pdfbanao.feature.create.arrange

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.PickedPhotoOrder
import io.github.zav.pdfbanao.core.data.ScanFiles
import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfSizeEstimator
import java.time.Clock
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch

/** Everything the Arrange pages screen shows (PRD F3). */
data class ArrangePagesUiState(
    /** The pages, in order. At most [MAX_PHOTOS]. */
    val pages: List<PageItem> = emptyList(),
    /**
     * True for the moment it takes to put photos from Android's older file picker in the order they
     * were taken (question 11). The screen then shows "Putting your photos in order…".
     */
    val isOrderingPhotos: Boolean = false,
    /** The PDF options (PRD F4): page size, margin, quality and size limit. */
    val options: PdfOptions = PdfOptions(),
    /** True while the PDF options sheet is open. */
    val showOptions: Boolean = false,
    /** About how big the PDF will be with [options] (without the size limit), while known. */
    val estimatedBytes: Long? = null,
    /** True while [estimatedBytes] is being worked out. */
    val isEstimating: Boolean = false,
    /** The page whose options are open (its [PageItem.key]), or null. */
    val openPageKey: Long? = null,
    /** The page being cropped (its [PageItem.key]): the crop screen is open. Null when closed. */
    val cropPageKey: Long? = null,
    /**
     * True when [ArrangePagesRoute] should open the photo picker for "Replace photo", until
     * [ArrangePagesEvent.ReplacePickerOpened].
     */
    val openReplacePicker: Boolean = false,
    /** True while "Add more" shows its choice: photos from the gallery or the camera scanner. */
    val showAddMoreChoice: Boolean = false,
    /**
     * When not null, [ArrangePagesRoute] opens the photo picker for at most this many photos, then
     * sends [ArrangePagesEvent.PhotoPickerOpened].
     */
    val photoPickerLimit: Int? = null,
    /**
     * When not null, [ArrangePagesRoute] opens the camera scanner for at most this many pages, then
     * sends [ArrangePagesEvent.ScannerOpened].
     */
    val scannerPageLimit: Int? = null,
    /** True while the "Scanning isn't available" dialog is open (PRD F2). */
    val showScannerUnavailable: Boolean = false,
    /**
     * True if some photos were not added because a PDF can have at most [MAX_PHOTOS] pages, until
     * [ArrangePagesEvent.NoteShown].
     */
    val showPageLimit: Boolean = false,
    /** The page just deleted, for the "Page 3 deleted · Undo" note, until it goes away. */
    val deletedPage: DeletedPage? = null,
    /**
     * While the name dialog is open: the name it starts with, like `PDF_Banao_16-Oct-2026_14-30`.
     * Null when the dialog is closed.
     */
    val suggestedName: String? = null,
    /**
     * The permission to ask for before the PDF can be saved (Android 8 and 9 only), until
     * [ArrangePagesEvent.StoragePermissionAsked]. Null when there is nothing to ask.
     */
    val permissionToAsk: String? = null,
    /** True after the user said no to the permission, until [ArrangePagesEvent.NoteShown]. */
    val showPermissionNeeded: Boolean = false,
    /** True while the PDF is being made and saved. The screen then shows the progress screen. */
    val isMakingPdf: Boolean = false,
    /** Which page is being made. Null until the first page starts. */
    val progress: JobProgress? = null,
    /**
     * The PDF that was just made and saved. [ArrangePagesRoute] then opens the Done screen and
     * sends [ArrangePagesEvent.DoneScreenOpen].
     */
    val savedPdf: PdfDocumentInfo? = null,
    /** A problem to tell the user about, until [ArrangePagesEvent.ErrorShown]. */
    val error: AppError? = null,
    /**
     * True while "Leave without making the PDF?" is open: Back was pressed while there is work to
     * lose (PRD §3.6), until the user picks Stay or Leave.
     */
    val showLeaveQuestion: Boolean = false,
    /** True when the screen should close. [ArrangePagesRoute] then goes back. */
    val leave: Boolean = false,
)

internal fun ArrangePagesUiState.making() = MakePdfState(
    suggestedName = suggestedName,
    permissionToAsk = permissionToAsk,
    showPermissionNeeded = showPermissionNeeded,
    isMakingPdf = isMakingPdf,
    progress = progress,
    savedPdf = savedPdf,
    error = error,
)

internal fun ArrangePagesUiState.withMaking(making: MakePdfState) = copy(
    suggestedName = making.suggestedName,
    permissionToAsk = making.permissionToAsk,
    showPermissionNeeded = making.showPermissionNeeded,
    isMakingPdf = making.isMakingPdf,
    progress = making.progress,
    savedPdf = making.savedPdf,
    error = making.error,
)

/** Everything the user can do on the Arrange pages screen. */
sealed interface ArrangePagesEvent {
    /**
     * The back arrow or the phone's Back button. With nothing to lose the screen closes; otherwise
     * "Leave without making the PDF?" opens first.
     */
    data object BackClick : ArrangePagesEvent

    /** "Leave" in "Leave without making the PDF?". */
    data object LeaveConfirm : ArrangePagesEvent

    /** "Stay" (or Back) in "Leave without making the PDF?". */
    data object LeaveDismiss : ArrangePagesEvent

    /** "Options" in the top bar: the PDF options sheet opens. */
    data object OptionsClick : ArrangePagesEvent

    /** The PDF options sheet was closed. */
    data object OptionsDismiss : ArrangePagesEvent

    /** The user changed a PDF option. */
    data class OptionsChange(
        val options: PdfOptions,
    ) : ArrangePagesEvent

    /** The user tapped a page: its options open. */
    data class PageClick(
        val key: Long,
    ) : ArrangePagesEvent

    /** The page options were closed. */
    data object PageOptionsDismiss : ArrangePagesEvent

    /** The user dragged the page [fromKey] to where the page [toKey] was (or used "Move to page"). */
    data class MovePage(
        val fromKey: Long,
        val toKey: Long,
    ) : ArrangePagesEvent

    /** "Turn right" in the page options: the page turns a quarter clockwise. */
    data class TurnRight(
        val key: Long,
    ) : ArrangePagesEvent

    /** "Crop" in the page options: the crop screen opens. */
    data class CropClick(
        val key: Long,
    ) : ArrangePagesEvent

    /** "Done" on the crop screen, with the part to keep (null for the whole page). */
    data class CropDone(
        val crop: CropRect?,
    ) : ArrangePagesEvent

    /** The crop screen was closed without Done. */
    data object CropDismiss : ArrangePagesEvent

    /** The user chose a colour filter for one page. */
    data class FilterChange(
        val key: Long,
        val filter: PageFilter,
    ) : ArrangePagesEvent

    /** "Use for all pages": every page gets this filter. */
    data class FilterForAll(
        val filter: PageFilter,
    ) : ArrangePagesEvent

    /** "Replace photo" in the page options. */
    data class ReplaceClick(
        val key: Long,
    ) : ArrangePagesEvent

    /** [ArrangePagesRoute] has opened the photo picker for "Replace photo". */
    data object ReplacePickerOpened : ArrangePagesEvent

    /** The user picked the new photo for the page being replaced. */
    data class PhotoReplace(
        val photoUri: String,
    ) : ArrangePagesEvent

    /** "Delete page" in the page options. */
    data class DeletePage(
        val key: Long,
    ) : ArrangePagesEvent

    /** "Undo" on the "Page 3 deleted" note. */
    data object UndoDelete : ArrangePagesEvent

    /** The "Page 3 deleted" note has gone away: the page can't come back any more. */
    data object DeletedNoteShown : ArrangePagesEvent

    /** The user tapped "Add more". Its choice opens: gallery or camera. */
    data object AddMoreClick : ArrangePagesEvent

    /** "Add more"'s choice was closed. */
    data object AddMoreDismiss : ArrangePagesEvent

    /** "Photos from gallery" in "Add more" (or "Pick from gallery" when scanning isn't available). */
    data object AddFromGalleryClick : ArrangePagesEvent

    /** "Scan with camera" in "Add more". */
    data object AddByScanClick : ArrangePagesEvent

    /** [ArrangePagesRoute] has opened the camera scanner. */
    data object ScannerOpened : ArrangePagesEvent

    /** The camera scanner couldn't start (no or old Google Play services). */
    data object ScannerUnavailable : ArrangePagesEvent

    /** The "Scanning isn't available" dialog was closed. */
    data object ScannerUnavailableDismiss : ArrangePagesEvent

    /** [ArrangePagesRoute] has opened the photo picker. */
    data object PhotoPickerOpened : ArrangePagesEvent

    /**
     * The user picked more photos (or scanned more pages), to add at the end. [fromPhotoPicker] is
     * true for photos from the photo picker, which may need putting in order first (question 11).
     */
    data class PhotosAdd(
        val photoUris: List<String>,
        val fromPhotoPicker: Boolean = false,
    ) : ArrangePagesEvent

    /** The user tapped "Make PDF". The name dialog opens. */
    data object MakePdfClick : ArrangePagesEvent

    /** The user tapped "Make PDF" in the name dialog, with the [name] in the box. */
    data class NameConfirm(
        val name: String,
    ) : ArrangePagesEvent

    /** The user closed the name dialog without making the PDF. */
    data object NameDismiss : ArrangePagesEvent

    /** [ArrangePagesRoute] has shown Android's permission question. */
    data object StoragePermissionAsked : ArrangePagesEvent

    /** The user answered Android's permission question. */
    data class StoragePermissionResult(
        val isGranted: Boolean,
    ) : ArrangePagesEvent

    /**
     * The user tapped "Settings" on the permission note. [ArrangePagesRoute] opens the app's page
     * in the phone's Settings; the ViewModel isn't told.
     */
    data object AppSettingsClick : ArrangePagesEvent

    /** The user tapped Cancel (or Back) while the PDF was being made. */
    data object CancelClick : ArrangePagesEvent

    /** [ArrangePagesRoute] has opened the Done screen for the saved PDF. */
    data object DoneScreenOpen : ArrangePagesEvent

    /** The page-limit or permission note was shown and has gone away. */
    data object NoteShown : ArrangePagesEvent

    /** The problem message was shown and has gone away. */
    data object ErrorShown : ArrangePagesEvent
}

/**
 * Holds the pages of the PDF to be made and lets the user arrange them: reorder, delete (with
 * Undo) and add more. "Make PDF" and what follows is in [MakePdfFlow].
 *
 * Hilt gives it the picked [photoUris] from the navigation route ("assisted injection"), and
 * whether they came [fromPhotoPicker]: on phones with Android's older file picker, [photoOrder] puts
 * those in the order they were taken first (question 11). The pages are saved in
 * [savedStateHandle], so the user's changes come back after Android closes the app in the
 * background (decision 009). The PDF is made by [JobRunner], off the main thread.
 */
@HiltViewModel(assistedFactory = ArrangePagesViewModel.Factory::class)
class ArrangePagesViewModel @AssistedInject constructor(
    @Assisted photoUris: List<String>,
    @Assisted fromPhotoPicker: Boolean,
    savedStateHandle: SavedStateHandle,
    private val jobRunner: JobRunner,
    photosToPdf: PhotosToPdf,
    private val estimator: PdfSizeEstimator,
    private val scanFiles: ScanFiles,
    private val photoOrder: PickedPhotoOrder,
    storagePermission: StoragePermission,
    clock: Clock,
    settings: SettingsRepository,
) : ViewModel() {
    private val isRestored = savedStateHandle.contains(PAGES_KEY)

    /** True if the first photos still need putting in the order they were taken (question 11). */
    private val ordersFirstPhotos = fromPhotoPicker && !isRestored && !photoOrder.keepsTapOrder

    /** The pages as Android saves them. Kept the same as the pages in [state]. */
    private var savedPages: List<PageSource> by savedStateHandle.saved(key = PAGES_KEY) {
        // The newer photo pickers stop at MAX_PHOTOS. Older phones fall back to Android's file
        // picker, which has no limit, so keep the first MAX_PHOTOS and tell the user.
        photoUris.take(MAX_PHOTOS).map(::PageSource)
    }

    /**
     * The PDF options as Android saves them. Kept the same as the options in [state]. They start as
     * the defaults from Settings, which come in a moment after the screen opens.
     */
    private var savedOptions: PdfOptions by savedStateHandle.saved(key = OPTIONS_KEY) {
        PdfOptions()
    }

    /** True once the user changed an option here, so the defaults from Settings don't undo it. */
    private var optionsChanged = isRestored

    /** The next [PageItem.key]. */
    private var nextKey = 0L

    /** The page whose photo is being replaced, while the photo picker is open. */
    private var replacingKey: Long? = null

    /** Every photo this screen had, so the scanner's pictures can be deleted at the end. */
    private val photosSeen = photoUris.toMutableSet()

    private val _state = MutableStateFlow(
        ArrangePagesUiState(
            pages = savedPages.map(::newPage),
            isOrderingPhotos = ordersFirstPhotos,
            options = savedOptions,
            showPageLimit = !isRestored && photoUris.size > MAX_PHOTOS,
        ),
    )
    val state: StateFlow<ArrangePagesUiState> = _state.asStateFlow()

    /** "Make PDF" → name → (permission) → making and saving. */
    private val making = MakePdfFlow(
        state = _state,
        read = ArrangePagesUiState::making,
        write = ArrangePagesUiState::withMaking,
        scope = viewModelScope,
        jobRunner = jobRunner,
        storagePermission = storagePermission,
        clock = clock,
        canMake = { it.pages.isNotEmpty() },
        makePdf = { from, name, onProgress ->
            photosToPdf.makePdf(from.pages.map { it.source }, from.options, name, onProgress)
        },
    )

    init {
        if (ordersFirstPhotos) {
            // The screen shows "Putting your photos in order…" over the pages until then.
            inPageOrder(savedPages.map { it.photoUri }) { ordered ->
                edit { it.copy(pages = ordered.map { photoUri -> newPage(PageSource(photoUri)) }) }
            }
        }
        // New pages start with the defaults the user chose in Settings (PRD F18).
        if (!isRestored) {
            viewModelScope.launch {
                val defaults = settings.defaultPdfOptions.first()
                if (!optionsChanged) {
                    savedOptions = defaults
                    _state.update { it.copy(options = defaults) }
                }
            }
        }
        // Works out the estimate again whenever the sheet is open and the pages or options change.
        // A newer change cancels the estimate that is still being worked out.
        viewModelScope.launch {
            _state
                .map { state ->
                    EstimateInput(
                        isNeeded = state.showOptions && state.pages.isNotEmpty(),
                        pages = state.pages.map { it.source },
                        // The size limit doesn't change the estimate.
                        options = state.options.copy(targetSizeBytes = null),
                    )
                }
                .distinctUntilChanged()
                .collectLatest { input -> if (input.isNeeded) estimate(input) }
        }
    }

    fun onEvent(event: ArrangePagesEvent) {
        when (event) {
            ArrangePagesEvent.OptionsClick -> _state.update { it.copy(showOptions = true) }

            ArrangePagesEvent.OptionsDismiss -> _state.update { it.copy(showOptions = false) }

            is ArrangePagesEvent.OptionsChange -> {
                optionsChanged = true
                savedOptions = event.options
                _state.update { it.copy(options = event.options) }
            }

            is ArrangePagesEvent.PageClick -> _state.update { it.copy(openPageKey = event.key) }

            ArrangePagesEvent.PageOptionsDismiss -> _state.update { it.copy(openPageKey = null) }

            is ArrangePagesEvent.MovePage ->
                edit { it.copy(pages = it.pages.moved(event.fromKey, event.toKey)) }

            is ArrangePagesEvent.TurnRight ->
                edit { state -> state.withPageEdited(event.key) { it.turnedRight() } }

            is ArrangePagesEvent.CropClick ->
                _state.update { it.copy(cropPageKey = event.key, openPageKey = null) }

            is ArrangePagesEvent.CropDone -> edit { it.withCrop(event.crop) }

            ArrangePagesEvent.CropDismiss -> _state.update { it.copy(cropPageKey = null) }

            is ArrangePagesEvent.FilterChange ->
                edit { state -> state.withPageEdited(event.key) { it.copy(filter = event.filter) } }

            is ArrangePagesEvent.FilterForAll -> edit { it.withFilterForAll(event.filter) }

            is ArrangePagesEvent.ReplaceClick -> {
                replacingKey = event.key
                _state.update { it.copy(openReplacePicker = true, openPageKey = null) }
            }

            ArrangePagesEvent.ReplacePickerOpened ->
                _state.update { it.copy(openReplacePicker = false) }

            is ArrangePagesEvent.PhotoReplace -> replacePhoto(event.photoUri)

            is ArrangePagesEvent.DeletePage -> edit { it.withPageDeleted(event.key) }

            ArrangePagesEvent.UndoDelete -> edit { it.withDeletedPageBack() }

            ArrangePagesEvent.DeletedNoteShown -> _state.update { it.copy(deletedPage = null) }

            ArrangePagesEvent.AddMoreClick, ArrangePagesEvent.AddMoreDismiss,
            ArrangePagesEvent.AddFromGalleryClick, ArrangePagesEvent.AddByScanClick,
            ArrangePagesEvent.ScannerOpened, ArrangePagesEvent.ScannerUnavailable,
            ArrangePagesEvent.ScannerUnavailableDismiss, ArrangePagesEvent.PhotoPickerOpened,
            is ArrangePagesEvent.PhotosAdd,
            -> onAddEvent(event)

            ArrangePagesEvent.MakePdfClick -> making.openNameDialog()

            is ArrangePagesEvent.NameConfirm -> making.confirmName(event.name)

            ArrangePagesEvent.NameDismiss -> _state.update { it.copy(suggestedName = null) }

            ArrangePagesEvent.StoragePermissionAsked ->
                _state.update { it.copy(permissionToAsk = null) }

            is ArrangePagesEvent.StoragePermissionResult ->
                making.permissionAnswered(event.isGranted)

            ArrangePagesEvent.CancelClick -> making.cancel()

            ArrangePagesEvent.DoneScreenOpen -> _state.update { it.copy(savedPdf = null) }

            ArrangePagesEvent.NoteShown ->
                _state.update { it.copy(showPageLimit = false, showPermissionNeeded = false) }

            ArrangePagesEvent.ErrorShown -> _state.update { it.copy(error = null) }

            ArrangePagesEvent.BackClick, ArrangePagesEvent.LeaveConfirm,
            ArrangePagesEvent.LeaveDismiss,
            -> onLeaveEvent(event)

            // Handled by ArrangePagesRoute.
            ArrangePagesEvent.AppSettingsClick -> Unit
        }
    }

    /** Back, and "Leave without making the PDF?" when there are pages to lose. */
    private fun onLeaveEvent(event: ArrangePagesEvent) {
        _state.update {
            when (event) {
                ArrangePagesEvent.BackClick ->
                    if (it.pages.isEmpty()) {
                        it.copy(
                            leave = true,
                        )
                    } else {
                        it.copy(showLeaveQuestion = true)
                    }

                ArrangePagesEvent.LeaveConfirm -> it.copy(showLeaveQuestion = false, leave = true)

                else -> it.copy(showLeaveQuestion = false)
            }
        }
    }

    /** "Add more": the choice, the photo picker, the camera scanner, and the pages they give. */
    private fun onAddEvent(event: ArrangePagesEvent) {
        when (event) {
            ArrangePagesEvent.AddMoreClick -> _state.update { it.withAddMoreAsked() }

            ArrangePagesEvent.AddMoreDismiss -> _state.update {
                it.copy(showAddMoreChoice = false)
            }

            ArrangePagesEvent.AddFromGalleryClick -> _state.update {
                it.copy(showAddMoreChoice = false, showScannerUnavailable = false)
                    .withPhotoPickerAsked()
            }

            ArrangePagesEvent.AddByScanClick ->
                _state.update { it.copy(showAddMoreChoice = false, scannerPageLimit = it.room) }

            ArrangePagesEvent.ScannerOpened -> _state.update {
                it.copy(scannerPageLimit = null)
            }

            ArrangePagesEvent.ScannerUnavailable ->
                _state.update { it.copy(showScannerUnavailable = true) }

            ArrangePagesEvent.ScannerUnavailableDismiss ->
                _state.update { it.copy(showScannerUnavailable = false) }

            ArrangePagesEvent.PhotoPickerOpened -> _state.update {
                it.copy(photoPickerLimit = null)
            }

            is ArrangePagesEvent.PhotosAdd ->
                if (event.fromPhotoPicker) {
                    inPageOrder(event.photoUris, ::addPhotos)
                } else {
                    addPhotos(event.photoUris)
                }

            else -> Unit
        }
    }

    private fun newPage(source: PageSource) = PageItem(key = nextKey++, source = source)

    /** Changes the screen's state, and saves its pages with it. */
    private fun edit(change: (ArrangePagesUiState) -> ArrangePagesUiState) {
        val edited = _state.updateAndGet(change)
        savedPages = edited.pages.map { it.source }
    }

    /** A new photo for the page: it starts untouched, but keeps the page's colour filter. */
    private fun replacePhoto(photoUri: String) {
        val key = replacingKey ?: return
        replacingKey = null
        photosSeen += photoUri
        edit { state -> state.withPageEdited(key) { PageSource(photoUri, filter = it.filter) } }
    }

    /**
     * Gives picked photos to [use] in page order: at once if the phone's picker kept the tap order,
     * otherwise once [photoOrder] has put them in the order they were taken, while the screen says
     * so (question 11).
     */
    private fun inPageOrder(
        photoUris: List<String>,
        use: (List<String>) -> Unit,
    ) {
        if (photoOrder.keepsTapOrder) {
            use(photoUris)
            return
        }
        _state.update { it.copy(isOrderingPhotos = true) }
        viewModelScope.launch {
            val ordered = photoOrder.inPageOrder(photoUris)
            use(ordered)
            _state.update { it.copy(isOrderingPhotos = false) }
        }
    }

    /** Adds the photos at the end, as many as fit. Says so if some don't. */
    private fun addPhotos(photoUris: List<String>) {
        photosSeen += photoUris
        val added = photoUris.take(_state.value.room).map { newPage(PageSource(it)) }
        edit { it.withPagesAdded(added, someLeftOut = photoUris.size > added.size) }
    }

    /**
     * Works out the estimate as a [JobRunner] job (it reads a few photos), after a short wait: the
     * user may still be tapping choices.
     */
    private suspend fun estimate(input: EstimateInput) {
        _state.update { it.copy(estimatedBytes = null, isEstimating = true) }
        delay(ESTIMATE_DELAY_MS)
        val job = jobRunner.start { estimator.estimate(input.pages, input.options) }
        try {
            val end = job.status.first { it !is JobStatus.Running }
            val bytes = (end as? JobStatus.Done)?.result
            _state.update { it.copy(estimatedBytes = bytes, isEstimating = false) }
        } finally {
            job.cancel()
        }
    }

    /** What the estimate depends on. */
    private data class EstimateInput(
        val isNeeded: Boolean,
        val pages: List<PageSource>,
        val options: PdfOptions,
    )

    override fun onCleared() {
        // Nobody can see the result any more (the screen is gone), so don't keep the phone busy.
        making.stop()
        // The scanner's pictures are photos of the user's papers: don't leave them behind
        // (decision 012). A JobRunner job, because the screen's own scope is ending.
        val photos = photosSeen.toList()
        jobRunner.start { scanFiles.deleteScans(photos) }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            photoUris: List<String>,
            fromPhotoPicker: Boolean,
        ): ArrangePagesViewModel
    }

    private companion object {
        const val PAGES_KEY = "pages"
        const val OPTIONS_KEY = "options"

        /** How long to wait after a change before working out the estimate. */
        const val ESTIMATE_DELAY_MS = 300L
    }
}
