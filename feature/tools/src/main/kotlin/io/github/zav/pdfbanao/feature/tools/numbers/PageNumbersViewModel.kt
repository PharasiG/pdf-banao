package io.github.zav.pdfbanao.feature.tools.numbers

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.AddPageNumbers
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Add page numbers screen shows. */
data class PageNumbersUiState(
    /** The PDF to number. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    val place: PageNumberPlace = PageNumberPlace.BottomMiddle,
) {
    val canStart: Boolean get() = document != null
}

/** Everything the user can do on the Add page numbers screen. */
sealed interface PageNumbersEvent {
    /** The back arrow. [PageNumbersRoute] goes back; the ViewModel isn't told. */
    data object BackClick : PageNumbersEvent

    data class PlaceChange(
        val place: PageNumberPlace,
    ) : PageNumbersEvent

    /** The big button: "Add page numbers". */
    data object StartClick : PageNumbersEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : PageNumbersEvent
}

/**
 * "Add page numbers" (task 5b.9, PRD F22): "1, 2, 3…" at the bottom of every page of a new PDF
 * ([AddPageNumbers]), in the middle or on the right. The PDF itself doesn't change.
 */
@HiltViewModel(assistedFactory = PageNumbersViewModel.Factory::class)
class PageNumbersViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    private val savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val addPageNumbers: AddPageNumbers,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<PageNumbersUiState> = combine(
        documents.observeAll(),
        savedStateHandle.getStateFlow(PLACE_KEY, PageNumberPlace.BottomMiddle),
    ) { all, place ->
        val document = all.firstOrNull { it.id == documentId }
        PageNumbersUiState(document = document, isGone = document == null, place = place)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
        initialValue = PageNumbersUiState(),
    )

    fun onEvent(event: PageNumbersEvent) {
        when (event) {
            is PageNumbersEvent.PlaceChange -> savedStateHandle[PLACE_KEY] = event.place

            PageNumbersEvent.StartClick -> start()

            is PageNumbersEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by PageNumbersRoute.
            PageNumbersEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        val place = current.place
        jobFlow.start { onProgress -> addPageNumbers.add(document, place, onProgress) }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): PageNumbersViewModel
    }

    private companion object {
        const val PLACE_KEY = "page_number_place"

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
