package io.github.zav.pdfbanao.feature.tools.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PdfPasswords
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * Everything the Remove password screen shows (PRD F15). The password is only in memory, never
 * saved with the screen or anywhere else, and [toString] hides it.
 */
data class UnlockUiState(
    /** The locked PDF. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** What is typed in the password box. */
    val password: String = "",
) {
    /** The big button works once a password is typed. */
    val canStart: Boolean get() = document != null && password.isNotEmpty()

    override fun toString(): String = "UnlockUiState(document=$document, isGone=$isGone)"
}

/** Everything the user can do on the Remove password screen. */
sealed interface UnlockEvent {
    /** The back arrow or the phone's Back. [UnlockRoute] goes back. */
    data object BackClick : UnlockEvent

    /** Typing in the password box. */
    data class PasswordChange(
        val text: String,
    ) : UnlockEvent {
        override fun toString(): String = "PasswordChange"
    }

    /** The big "Remove password" button, or the keyboard's Done key. */
    data object StartClick : UnlockEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : UnlockEvent
}

/**
 * "Remove password" (PRD F15, task 4.6): the picked locked PDF, its password, and one big button.
 * The copy without a password is made with [PdfPasswords]; the PDF itself keeps its password. A
 * wrong password says so under the box ([ToolJobState.fieldError]); the user fixes it and taps
 * the button again.
 *
 * The password stays in this ViewModel's memory only: not in its saved state, so it is gone when
 * Android closes the app in the background, and never written to a log.
 */
@HiltViewModel(assistedFactory = UnlockViewModel.Factory::class)
class UnlockViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    documents: DocumentRepository,
    private val pdfPasswords: PdfPasswords,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private val password = MutableStateFlow("")

    private val jobFlow = ToolJobFlow(
        scope = viewModelScope,
        jobRunner = jobRunner,
        storagePermission = storagePermission,
        // Shown under the password box: "That password isn't right…".
        fieldErrors = setOf(AppError.WrongPassword),
    )

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<UnlockUiState> =
        combine(documents.observeAll(), password) { all, password ->
            val document = all.firstOrNull { it.id == documentId }
            UnlockUiState(document = document, isGone = document == null, password = password)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = UnlockUiState(),
        )

    fun onEvent(event: UnlockEvent) {
        when (event) {
            is UnlockEvent.PasswordChange -> {
                password.value = event.text
                jobFlow.clearFieldError()
            }

            UnlockEvent.StartClick -> start()

            is UnlockEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by UnlockRoute.
            UnlockEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val document = state.value.document ?: return
        // From the box itself: the state may not show the latest typing yet.
        val typed = password.value
        if (typed.isEmpty()) return
        jobFlow.start { pdfPasswords.unlock(document, typed) }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): UnlockViewModel
    }

    private companion object {
        /** Keeps what is typed while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
