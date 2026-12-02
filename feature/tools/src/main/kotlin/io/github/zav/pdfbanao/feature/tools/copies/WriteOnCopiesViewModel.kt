package io.github.zav.pdfbanao.feature.tools.copies

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.data.WriteOnCopies
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.time.Clock
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Everything the Write on copies screen shows. */
data class WriteOnCopiesUiState(
    /** The PDF to write on. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** What the user typed, like "For SBI KYC only". */
    val text: String = "",
    /** True: today's date goes after the words (it starts on). */
    val addDate: Boolean = true,
    /** Today, as it is written: "02-12-2026". */
    val today: String = "",
) {
    /** What is written on every page: "For SBI KYC only · 02-12-2026". */
    val words: String
        get() = if (addDate && text.isNotBlank()) "${text.trim()} · $today" else text.trim()

    val canStart: Boolean get() = document != null && text.isNotBlank()
}

/** Everything the user can do on the Write on copies screen. */
sealed interface WriteOnCopiesEvent {
    /** The back arrow. [WriteOnCopiesRoute] goes back; the ViewModel isn't told. */
    data object BackClick : WriteOnCopiesEvent

    data class TextChange(
        val text: String,
    ) : WriteOnCopiesEvent

    data class AddDateChange(
        val isOn: Boolean,
    ) : WriteOnCopiesEvent

    /** The big button: "Write on every page". */
    data object StartClick : WriteOnCopiesEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : WriteOnCopiesEvent
}

/**
 * "Write on copies" (task 5b.8, PRD F21): words like "For SBI KYC only", and today's date, across
 * every page of a new PDF ([WriteOnCopies]), so a copy of an ID can't be used for anything else.
 * The PDF itself doesn't change.
 */
@HiltViewModel(assistedFactory = WriteOnCopiesViewModel.Factory::class)
class WriteOnCopiesViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    private val savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val writeOnCopies: WriteOnCopies,
    clock: Clock,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    /** Indian style, with numbers only, so it reads the same in every language. */
    private val today = LocalDate.now(
        clock,
    ).format(DateTimeFormatter.ofPattern(DATE_PATTERN, Locale.ROOT))

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<WriteOnCopiesUiState> = combine(
        documents.observeAll(),
        savedStateHandle.getStateFlow(TEXT_KEY, ""),
        savedStateHandle.getStateFlow(ADD_DATE_KEY, true),
    ) { all, text, addDate ->
        val document = all.firstOrNull { it.id == documentId }
        WriteOnCopiesUiState(
            document = document,
            isGone = document == null,
            text = text,
            addDate = addDate,
            today = today,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
        initialValue = WriteOnCopiesUiState(today = today),
    )

    fun onEvent(event: WriteOnCopiesEvent) {
        when (event) {
            is WriteOnCopiesEvent.TextChange ->
                savedStateHandle[TEXT_KEY] = event.text.take(MAX_LETTERS)

            is WriteOnCopiesEvent.AddDateChange -> savedStateHandle[ADD_DATE_KEY] = event.isOn

            WriteOnCopiesEvent.StartClick -> start()

            is WriteOnCopiesEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by WriteOnCopiesRoute.
            WriteOnCopiesEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        if (!current.canStart) return
        val words = current.words
        jobFlow.start { onProgress -> writeOnCopies.write(document, words, onProgress) }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): WriteOnCopiesViewModel
    }

    private companion object {
        const val TEXT_KEY = "copy_text"
        const val ADD_DATE_KEY = "copy_add_date"
        const val DATE_PATTERN = "dd-MM-yyyy"

        /** About two lines across a page: longer words would be too small to read. */
        const val MAX_LETTERS = 60

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
