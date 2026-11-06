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
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Everything the Arrange pages screen shows (PRD F3). */
data class ArrangePagesUiState(
    /** The pages, in order. At most [MAX_PHOTOS]. */
    val pages: List<PageItem> = emptyList(),
    /** The page whose options are open (its [PageItem.key]), or null. */
    val openPageKey: Long? = null,
    /**
     * When not null, [ArrangePagesRoute] opens the photo picker for at most this many photos, then
     * sends [ArrangePagesEvent.PhotoPickerOpened].
     */
    val photoPickerLimit: Int? = null,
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
)

/** Everything the user can do on the Arrange pages screen. */
sealed interface ArrangePagesEvent {
    /** The user tapped the back arrow. [ArrangePagesRoute] goes back, the ViewModel isn't told. */
    data object BackClick : ArrangePagesEvent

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

    /** "Delete page" in the page options. */
    data class DeletePage(
        val key: Long,
    ) : ArrangePagesEvent

    /** "Undo" on the "Page 3 deleted" note. */
    data object UndoDelete : ArrangePagesEvent

    /** The "Page 3 deleted" note has gone away: the page can't come back any more. */
    data object DeletedNoteShown : ArrangePagesEvent

    /** The user tapped "Add more". */
    data object AddMoreClick : ArrangePagesEvent

    /** [ArrangePagesRoute] has opened the photo picker. */
    data object PhotoPickerOpened : ArrangePagesEvent

    /** The user picked more photos, to add at the end. */
    data class PhotosAdd(
        val photoUris: List<String>,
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
 * Hilt gives it the picked [photoUris] from the navigation route ("assisted injection"). The pages
 * are saved in [savedStateHandle], so the user's changes come back after Android closes the app in
 * the background (decision 009). The PDF is made by [JobRunner], off the main thread.
 */
@HiltViewModel(assistedFactory = ArrangePagesViewModel.Factory::class)
class ArrangePagesViewModel @AssistedInject constructor(
    @Assisted photoUris: List<String>,
    savedStateHandle: SavedStateHandle,
    jobRunner: JobRunner,
    photosToPdf: PhotosToPdf,
    storagePermission: StoragePermission,
    clock: Clock,
) : ViewModel() {
    private val isRestored = savedStateHandle.contains(PAGES_KEY)

    /** The pages as Android saves them. Kept the same as the pages in [state]. */
    private var savedPages: List<PageSource> by savedStateHandle.saved(key = PAGES_KEY) {
        // The newer photo pickers stop at MAX_PHOTOS. Older phones fall back to Android's file
        // picker, which has no limit, so keep the first MAX_PHOTOS and tell the user.
        photoUris.take(MAX_PHOTOS).map(::PageSource)
    }

    /** The next [PageItem.key]. */
    private var nextKey = 0L

    private val _state = MutableStateFlow(
        ArrangePagesUiState(
            pages = savedPages.map(::newPage),
            showPageLimit = !isRestored && photoUris.size > MAX_PHOTOS,
        ),
    )
    val state: StateFlow<ArrangePagesUiState> = _state.asStateFlow()

    /** "Make PDF" → name → (permission) → making and saving. */
    private val making = MakePdfFlow(
        state = _state,
        scope = viewModelScope,
        jobRunner = jobRunner,
        photosToPdf = photosToPdf,
        storagePermission = storagePermission,
        clock = clock,
    )

    fun onEvent(event: ArrangePagesEvent) {
        when (event) {
            is ArrangePagesEvent.PageClick -> _state.update { it.copy(openPageKey = event.key) }

            ArrangePagesEvent.PageOptionsDismiss -> _state.update { it.copy(openPageKey = null) }

            is ArrangePagesEvent.MovePage -> editPages { it.moved(event.fromKey, event.toKey) }

            is ArrangePagesEvent.DeletePage -> deletePage(event.key)

            ArrangePagesEvent.UndoDelete -> undoDelete()

            ArrangePagesEvent.DeletedNoteShown -> _state.update { it.copy(deletedPage = null) }

            ArrangePagesEvent.AddMoreClick -> openPhotoPicker()

            ArrangePagesEvent.PhotoPickerOpened -> _state.update {
                it.copy(photoPickerLimit = null)
            }

            is ArrangePagesEvent.PhotosAdd -> addPhotos(event.photoUris)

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

            // Handled by ArrangePagesRoute.
            ArrangePagesEvent.BackClick, ArrangePagesEvent.AppSettingsClick -> Unit
        }
    }

    private fun newPage(source: PageSource) = PageItem(key = nextKey++, source = source)

    /** Changes the pages on screen, and the saved copy with them. */
    private fun editPages(
        change: (ArrangePagesUiState) -> ArrangePagesUiState = { it },
        edit: (List<PageItem>) -> List<PageItem>,
    ) {
        val edited = _state.updateAndGet { change(it).copy(pages = edit(it.pages)) }
        savedPages = edited.pages.map { it.source }
    }

    private fun deletePage(key: Long) {
        val (rest, deleted) = _state.value.pages.withoutPage(key) ?: return
        editPages(change = { it.copy(openPageKey = null, deletedPage = deleted) }) { rest }
    }

    private fun undoDelete() {
        val deleted = _state.value.deletedPage ?: return
        editPages(change = { it.copy(deletedPage = null) }) { it.withPageBack(deleted) }
    }

    private fun openPhotoPicker() {
        val room = MAX_PHOTOS - _state.value.pages.size
        _state.update {
            if (room > 0) it.copy(photoPickerLimit = room) else it.copy(showPageLimit = true)
        }
    }

    /** Adds the photos at the end, as many as fit. Says so if some don't. */
    private fun addPhotos(photoUris: List<String>) {
        val room = MAX_PHOTOS - _state.value.pages.size
        val added = photoUris.take(room.coerceAtLeast(0)).map { newPage(PageSource(it)) }
        editPages(change = { it.copy(showPageLimit = photoUris.size > added.size) }) { it + added }
    }

    override fun onCleared() {
        // Nobody can see the result any more (the screen is gone), so don't keep the phone busy.
        making.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(photoUris: List<String>): ArrangePagesViewModel
    }

    private companion object {
        const val PAGES_KEY = "pages"
    }
}
