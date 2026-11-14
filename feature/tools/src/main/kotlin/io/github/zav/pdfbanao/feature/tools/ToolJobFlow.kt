package io.github.zav.pdfbanao.feature.tools

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What a tool's screen shows about its work: the progress screen, notes, and the saved PDF. */
data class ToolJobState(
    /** True while the tool works: the screen shows the progress screen with Cancel. */
    val isWorking: Boolean = false,
    /** "Page 7 of 30", once the work has counted its pages. */
    val progress: JobProgress? = null,
    /** The new PDF, once it is saved: the screen opens the Done screen, then [ToolJobEvent.SavedPdfOpened]. */
    val savedPdf: PdfDocumentInfo? = null,
    /** Android 8 and 9: the storage permission to ask for before the work starts. */
    val permissionToAsk: String? = null,
    /** True after the storage permission was refused: a note says why it is needed. */
    val showPermissionNeeded: Boolean = false,
    /** A problem to tell the user about, until [ToolJobEvent.ErrorShown]. */
    val error: AppError? = null,
)

/** What the user (or the screen) does about a tool's work. Each tool's screen passes them on. */
sealed interface ToolJobEvent {
    /** Cancel on the progress screen, or Back while it shows. */
    data object CancelClick : ToolJobEvent

    /** The screen has asked Android for [ToolJobState.permissionToAsk]. */
    data object PermissionAsked : ToolJobEvent

    data class PermissionResult(
        val isGranted: Boolean,
    ) : ToolJobEvent

    /** The screen has opened the Done screen for [ToolJobState.savedPdf]. */
    data object SavedPdfOpened : ToolJobEvent

    /** The note about the refused permission has gone away. */
    data object PermissionNoteShown : ToolJobEvent

    data object ErrorShown : ToolJobEvent
}

/**
 * The part every tool shares (PRD §5): from the big start button to the saved PDF. It asks for the
 * storage permission first on Android 8 and 9, runs the work with [JobRunner] as a long job (it
 * keeps going when the user switches apps, decision 021), shows its progress, and ends with the
 * saved PDF (then the Done screen) or a simple message. A tool's ViewModel makes one and passes its
 * [ToolJobEvent]s on.
 *
 * @param scope the ViewModel's scope, for following the work.
 */
class ToolJobFlow(
    private val scope: CoroutineScope,
    private val jobRunner: JobRunner,
    private val storagePermission: StoragePermission,
) {
    private val _state = MutableStateFlow(ToolJobState())
    val state: StateFlow<ToolJobState> = _state.asStateFlow()

    private var job: RunningJob<PdfDocumentInfo>? = null
    private var following: Job? = null

    /** The work waiting while Android asks for the storage permission. */
    private var waitingWork: (
        suspend (
            onProgress: (JobProgress) -> Unit,
        ) -> PdfDocumentInfo
    )? = null

    /**
     * The big start button: runs [work], which makes and saves the new PDF
     * ([io.github.zav.pdfbanao.core.data.NewPdfSaver]),
     * reporting each page. Nothing happens while a tool already works.
     */
    fun start(work: suspend (onProgress: (JobProgress) -> Unit) -> PdfDocumentInfo) {
        if (_state.value.isWorking) return
        val permission = storagePermission.missingPermission()
        if (permission == null) {
            run(work)
        } else {
            waitingWork = work
            _state.update { it.copy(permissionToAsk = permission) }
        }
    }

    fun onEvent(event: ToolJobEvent) {
        when (event) {
            ToolJobEvent.CancelClick -> cancel()

            ToolJobEvent.PermissionAsked -> _state.update { it.copy(permissionToAsk = null) }

            is ToolJobEvent.PermissionResult -> permissionAnswered(event.isGranted)

            ToolJobEvent.SavedPdfOpened -> _state.update { it.copy(savedPdf = null) }

            ToolJobEvent.PermissionNoteShown ->
                _state.update { it.copy(showPermissionNeeded = false) }

            ToolJobEvent.ErrorShown -> _state.update { it.copy(error = null) }
        }
    }

    /** Stops the work, if it runs, without changing the screen (the screen is gone). */
    fun stop() {
        job?.cancel()
        job = null
    }

    private fun permissionAnswered(isGranted: Boolean) {
        val work = waitingWork ?: return
        waitingWork = null
        if (isGranted) {
            run(work)
        } else {
            _state.update { it.copy(showPermissionNeeded = true) }
        }
    }

    /**
     * Cancel: back to the tool's screen at once. The work stops in the background before its next
     * page and deletes what it made so far.
     */
    private fun cancel() {
        following?.cancel()
        following = null
        stop()
        _state.update { it.copy(isWorking = false, progress = null) }
    }

    private fun run(work: suspend (onProgress: (JobProgress) -> Unit) -> PdfDocumentInfo) {
        val started = jobRunner.start(keepGoingInBackground = true, work = work)
        job = started
        _state.update { it.copy(isWorking = true, progress = null, savedPdf = null, error = null) }
        following = scope.launch { follow(started) }
    }

    /** Shows the work's progress until it ends, then its result. */
    private suspend fun follow(started: RunningJob<PdfDocumentInfo>) {
        val end = started.status
            .onEach { status ->
                if (status is JobStatus.Running) {
                    _state.update {
                        it.copy(progress = status.progress)
                    }
                }
            }
            .first { it !is JobStatus.Running }
        job = null
        _state.update {
            val stopped = it.copy(isWorking = false, progress = null)
            when (end) {
                is JobStatus.Done -> stopped.copy(savedPdf = end.result)
                is JobStatus.Failed -> stopped.copy(error = end.error)
                else -> stopped
            }
        }
    }
}
