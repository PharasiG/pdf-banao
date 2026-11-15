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
import kotlinx.coroutines.flow.update

/**
 * Everything the Lock with password screen shows (PRD F15). The passwords are only in memory, never
 * saved with the screen or anywhere else, and [toString] hides them.
 */
data class LockUiState(
    /** The PDF to lock. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** What is typed in the "New password" box. */
    val password: String = "",
    /** What is typed in the "Type the password again" box. */
    val passwordAgain: String = "",
    /** True after the big button when the two passwords are different: a note under the second box. */
    val showPasswordsDiffer: Boolean = false,
) {
    /** The big button works once both boxes have something in them. */
    val canStart: Boolean get() = document != null && password.isNotEmpty() &&
        passwordAgain.isNotEmpty()

    override fun toString(): String =
        "LockUiState(document=$document, isGone=$isGone, showPasswordsDiffer=$showPasswordsDiffer)"
}

/** Everything the user can do on the Lock with password screen. */
sealed interface LockEvent {
    /** The back arrow or the phone's Back. [LockRoute] goes back. */
    data object BackClick : LockEvent

    /** Typing in the "New password" box. */
    data class PasswordChange(
        val text: String,
    ) : LockEvent {
        override fun toString(): String = "PasswordChange"
    }

    /** Typing in the "Type the password again" box. */
    data class PasswordAgainChange(
        val text: String,
    ) : LockEvent {
        override fun toString(): String = "PasswordAgainChange"
    }

    /** The big "Lock with password" button, or the keyboard's Done key in the second box. */
    data object StartClick : LockEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : LockEvent
}

/**
 * "Lock with password" (PRD F15, task 4.6): the picked PDF, a new password typed twice, the warning
 * that a forgotten password can't be got back, and one big button. The locked copy is made with
 * [PdfPasswords]; the PDF itself doesn't change.
 *
 * The passwords stay in this ViewModel's memory only: not in its saved state, so they are gone
 * when Android closes the app in the background, and never written to a log.
 */
@HiltViewModel(assistedFactory = LockViewModel.Factory::class)
class LockViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    documents: DocumentRepository,
    private val pdfPasswords: PdfPasswords,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private val form = MutableStateFlow(LockForm())

    private val jobFlow = ToolJobFlow(
        scope = viewModelScope,
        jobRunner = jobRunner,
        storagePermission = storagePermission,
        // Shown under the "New password" box.
        fieldErrors = setOf(AppError.PasswordNotUsable),
    )

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<LockUiState> =
        combine(documents.observeAll(), form) { all, form ->
            val document = all.firstOrNull { it.id == documentId }
            LockUiState(
                document = document,
                isGone = document == null,
                password = form.password,
                passwordAgain = form.passwordAgain,
                showPasswordsDiffer = form.showPasswordsDiffer,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = LockUiState(),
        )

    fun onEvent(event: LockEvent) {
        when (event) {
            is LockEvent.PasswordChange -> {
                form.update { it.copy(password = event.text, showPasswordsDiffer = false) }
                jobFlow.clearFieldError()
            }

            is LockEvent.PasswordAgainChange ->
                form.update { it.copy(passwordAgain = event.text, showPasswordsDiffer = false) }

            LockEvent.StartClick -> start()

            is LockEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by LockRoute.
            LockEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val document = state.value.document ?: return
        // From the form itself: the state may not show the latest typing yet.
        val typed = form.value
        if (typed.password != typed.passwordAgain) {
            form.update { it.copy(showPasswordsDiffer = true) }
        } else if (typed.password.isNotEmpty()) {
            val password = typed.password
            jobFlow.start { pdfPasswords.lock(document, password) }
        }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    /** What is typed, in memory only. */
    private data class LockForm(
        val password: String = "",
        val passwordAgain: String = "",
        val showPasswordsDiffer: Boolean = false,
    ) {
        override fun toString(): String = "LockForm(showPasswordsDiffer=$showPasswordsDiffer)"
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): LockViewModel
    }

    private companion object {
        /** Keeps what is typed while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
