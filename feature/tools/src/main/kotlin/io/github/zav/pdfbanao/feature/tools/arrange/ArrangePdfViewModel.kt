package io.github.zav.pdfbanao.feature.tools.arrange

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.ArrangePdfPages
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PickedPhotoOrder
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Arrange PDF pages screen shows (PRD F14). */
data class ArrangePdfUiState(
    /** The PDF being arranged. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** The new PDF's pages, in order. */
    val pages: List<ArrangePdfPage> = emptyList(),
    /** The page whose options are open, or null. */
    val openPageKey: Long? = null,
    /** The page deleted last, until its "Page 3 deleted · Undo" note goes away. */
    val deletedPage: DeletedPdfPage? = null,
    /** True while "Leave without saving?" is asked. */
    val showLeaveQuestion: Boolean = false,
    /** True once the screen should close (Back, with nothing to lose or after "Leave"). */
    val leave: Boolean = false,
) {
    /** True once there is a page to save. */
    val canSave: Boolean get() = document != null && pages.isNotEmpty()

    /** True if the pages are no longer the PDF's own, as they are: Back asks first. */
    val hasChanges: Boolean
        get() = document != null && pages.map { it.page } != ArrangedPage.allOf(document.pageCount)
}

/** Everything the user can do on the Arrange PDF pages screen. */
sealed interface ArrangePdfEvent {
    /** The back arrow or the phone's Back: asks first if there are changes to lose. */
    data object BackClick : ArrangePdfEvent

    /** "Leave" in "Leave without saving?". */
    data object LeaveConfirm : ArrangePdfEvent

    /** "Stay", Back or a tap outside "Leave without saving?". */
    data object LeaveDismiss : ArrangePdfEvent

    /** A tap on a page: its options open. */
    data class PageClick(
        val key: Long,
    ) : ArrangePdfEvent

    data object PageOptionsDismiss : ArrangePdfEvent

    /** "Turn right" in a page's options. */
    data class TurnRight(
        val key: Long,
    ) : ArrangePdfEvent

    /**
     * A dragged page dropped on another one's place, "Move to page 2" in a page's options, or
     * TalkBack's move action: the page [fromKey] goes to where [toKey] is.
     */
    data class MovePage(
        val fromKey: Long,
        val toKey: Long,
    ) : ArrangePdfEvent

    /** "Delete page" in a page's options. */
    data class DeletePage(
        val key: Long,
    ) : ArrangePdfEvent

    /** "Undo" on the "Page 3 deleted" note. */
    data object UndoDelete : ArrangePdfEvent

    /** The "Page 3 deleted" note has gone away. */
    data object DeletedNoteShown : ArrangePdfEvent

    /** "Add photos". [ArrangePdfRoute] opens the photo picker; the ViewModel isn't told. */
    data object AddPhotosClick : ArrangePdfEvent

    /**
     * The photos picked after "Add photos": added at the end, one page each. On phones with
     * Android's older file picker, in the order they were taken (question 11).
     */
    data class PhotosPick(
        val photoUris: List<String>,
    ) : ArrangePdfEvent

    /** The big "Save as a new PDF" button. */
    data object SaveClick : ArrangePdfEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : ArrangePdfEvent
}

/** What the screen shows besides the pages: the open sheet, the Undo note, the leave question. */
private data class ArrangePdfSheets(
    val openPageKey: Long? = null,
    val deletedPage: DeletedPdfPage? = null,
    val showLeaveQuestion: Boolean = false,
    val leave: Boolean = false,
)

/**
 * "Arrange PDF pages" (PRD F14, task 4.4): a PDF's pages as small pictures, like the Arrange pages
 * screen for photos (PRD F3). The user moves pages (drag, or "Move to page 2"), turns them,
 * deletes them (with Undo) and adds photos as pages; then one new PDF is made ([ArrangePdfPages]).
 * The PDF itself doesn't change. The pages are saved in [savedStateHandle], so they come back after
 * Android closes the app in the background.
 */
@HiltViewModel(assistedFactory = ArrangePdfViewModel.Factory::class)
class ArrangePdfViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val arrangePdfPages: ArrangePdfPages,
    private val photoOrder: PickedPhotoOrder,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    /** The pages as Android saves them; null until the user changes something. */
    private var savedPages: List<ArrangePdfPage>? by savedStateHandle.saved(key = PAGES_KEY) {
        null
    }
    private val pages = MutableStateFlow(savedPages)
    private val sheets = MutableStateFlow(ArrangePdfSheets())

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<ArrangePdfUiState> =
        combine(documents.observeAll(), pages, sheets) { all, pages, sheets ->
            val document = all.firstOrNull { it.id == documentId }
            ArrangePdfUiState(
                document = document,
                isGone = document == null,
                pages = pages ?: document?.let { pagesOf(it) }.orEmpty(),
                openPageKey = sheets.openPageKey,
                deletedPage = sheets.deletedPage,
                showLeaveQuestion = sheets.showLeaveQuestion,
                leave = sheets.leave,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = ArrangePdfUiState(),
        )

    fun onEvent(event: ArrangePdfEvent) {
        when (event) {
            ArrangePdfEvent.BackClick -> sheets.update {
                if (state.value.hasChanges) {
                    it.copy(showLeaveQuestion = true)
                } else {
                    it.copy(leave = true)
                }
            }

            ArrangePdfEvent.LeaveConfirm ->
                sheets.update { it.copy(showLeaveQuestion = false, leave = true) }

            ArrangePdfEvent.LeaveDismiss -> sheets.update { it.copy(showLeaveQuestion = false) }

            is ArrangePdfEvent.PageClick -> sheets.update { it.copy(openPageKey = event.key) }

            ArrangePdfEvent.PageOptionsDismiss -> sheets.update { it.copy(openPageKey = null) }

            // The options stay open, so the page can be turned or moved again.
            is ArrangePdfEvent.TurnRight -> change { it.turnedRight(event.key) }

            is ArrangePdfEvent.MovePage -> change { it.moved(event.fromKey, event.toKey) }

            is ArrangePdfEvent.DeletePage -> delete(event.key)

            ArrangePdfEvent.UndoDelete -> undoDelete()

            ArrangePdfEvent.DeletedNoteShown -> sheets.update { it.copy(deletedPage = null) }

            // At once when the picker kept the tap order; after sorting them otherwise.
            is ArrangePdfEvent.PhotosPick -> viewModelScope.launch(
                start = CoroutineStart.UNDISPATCHED,
            ) {
                val photos = photoOrder.inPageOrder(event.photoUris)
                    .map { ArrangedPage.FromPhoto(PageSource(it)) }
                change { list -> list.withPagesAdded(photos, deleted = sheets.value.deletedPage) }
            }

            ArrangePdfEvent.SaveClick -> save()

            is ArrangePdfEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by ArrangePdfRoute.
            ArrangePdfEvent.AddPhotosClick -> Unit
        }
    }

    private fun save() {
        val current = state.value
        val document = current.document ?: return
        if (!current.canSave) return
        val toSave = current.pages.map { it.page }
        jobFlow.start { onProgress -> arrangePdfPages.arrange(document, toSave, onProgress) }
    }

    private fun delete(key: Long) {
        val (rest, deleted) = currentPages().withoutPage(key) ?: return
        change { rest }
        sheets.update { it.copy(openPageKey = null, deletedPage = deleted) }
    }

    private fun undoDelete() {
        val deleted = sheets.value.deletedPage ?: return
        change { it.withPageBack(deleted) }
        sheets.update { it.copy(deletedPage = null) }
    }

    /** The pages now: the PDF's own until the user first changes them. */
    private fun currentPages(): List<ArrangePdfPage> =
        pages.value ?: state.value.document?.let { pagesOf(it) }.orEmpty()

    private fun change(transform: (List<ArrangePdfPage>) -> List<ArrangePdfPage>) {
        val changed = transform(currentPages())
        pages.value = changed
        savedPages = changed
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): ArrangePdfViewModel
    }

    private companion object {
        const val PAGES_KEY = "arrange_pdf_pages"

        /** Keeps the pages while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}

/** Every page of [document], as it is, keyed by its page index. */
private fun pagesOf(document: PdfDocumentInfo): List<ArrangePdfPage> =
    ArrangedPage.allOf(document.pageCount).mapIndexed { index, page ->
        ArrangePdfPage(key = index.toLong(), page = page)
    }
