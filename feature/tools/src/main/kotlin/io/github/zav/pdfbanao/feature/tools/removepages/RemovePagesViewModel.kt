package io.github.zav.pdfbanao.feature.tools.removepages

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.RemovePages
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Remove pages screen shows. */
data class RemovePagesUiState(
    /** The PDF to remove pages from. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** The tapped pages (from 0): they are left out of the new PDF. */
    val chosenPages: Set<Int> = emptySet(),
) {
    val pageCount: Int get() = document?.pageCount ?: 0

    /** True when every page is tapped: a PDF needs at least one page. */
    val allChosen: Boolean get() = pageCount > 0 && chosenPages.size >= pageCount

    val canStart: Boolean get() = document != null && chosenPages.isNotEmpty() && !allChosen
}

/** Everything the user can do on the Remove pages screen. */
sealed interface RemovePagesEvent {
    /** The back arrow. [RemovePagesRoute] goes back; the ViewModel isn't told. */
    data object BackClick : RemovePagesEvent

    /** A tap on a page: it will be removed, or kept again. */
    data class PageClick(
        val pageIndex: Int,
    ) : RemovePagesEvent

    /** The big button: "Save PDF without 2 pages". */
    data object StartClick : RemovePagesEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : RemovePagesEvent
}

/**
 * "Remove pages" (task 5b.4, PRD F13): the PDF's pages as small pictures; tapping a page marks it
 * to be removed. The big button saves a new PDF without those pages ([RemovePages]); the PDF
 * itself doesn't change. Every page can't be removed: a PDF needs one.
 */
@HiltViewModel(assistedFactory = RemovePagesViewModel.Factory::class)
class RemovePagesViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val removePages: RemovePages,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    // A List, which Android can save: the tapped pages, kept when Android closes the app.
    private var savedPages: List<Int> by savedStateHandle.saved(key = CHOSEN_KEY) { emptyList() }
    private val chosenPages = MutableStateFlow(savedPages.toSet())

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<RemovePagesUiState> =
        combine(documents.observeAll(), chosenPages) { all, chosen ->
            val document = all.firstOrNull { it.id == documentId }
            RemovePagesUiState(document = document, isGone = document == null, chosenPages = chosen)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = RemovePagesUiState(),
        )

    fun onEvent(event: RemovePagesEvent) {
        when (event) {
            is RemovePagesEvent.PageClick -> {
                val pages = chosenPages.value
                val page = event.pageIndex
                chosenPages.value = if (page in pages) pages - page else pages + page
                savedPages = chosenPages.value.sorted()
            }

            RemovePagesEvent.StartClick -> start()

            is RemovePagesEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by RemovePagesRoute.
            RemovePagesEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        if (!current.canStart) return
        val pages = current.chosenPages
        jobFlow.start { onProgress -> removePages.remove(document, pages, onProgress) }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): RemovePagesViewModel
    }

    private companion object {
        const val CHOSEN_KEY = "pages_to_remove"

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
