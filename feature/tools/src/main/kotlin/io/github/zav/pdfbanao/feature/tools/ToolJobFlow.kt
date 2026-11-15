package io.github.zav.pdfbanao.feature.tools

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PagePhotos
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

/** What a tool's screen shows about its work: the progress screen, notes, and the saved PDFs. */
data class ToolJobState(
    /** True while the tool works: the screen shows the progress screen with Cancel. */
    val isWorking: Boolean = false,
    /** "Page 7 of 30", once the work has counted its pages. */
    val progress: JobProgress? = null,
    /**
     * The new PDFs (usually one), once they are saved: the screen opens the Done screen, then
     * [ToolJobEvent.SavedPdfsOpened].
     */
    val savedPdfs: List<PdfDocumentInfo>? = null,
    /**
     * The saved photos ("PDF to photos"), once they are saved: the screen opens the "photos
     * saved" screen, then [ToolJobEvent.SavedPhotosOpened].
     */
    val savedPhotos: PagePhotos? = null,
    /** Android 8 and 9: the storage permission to ask for before the work starts. */
    val permissionToAsk: String? = null,
    /** True after the storage permission was refused: a note says why it is needed. */
    val showPermissionNeeded: Boolean = false,
    /** A problem to tell the user about, until [ToolJobEvent.ErrorShown]. */
    val error: AppError? = null,
    /**
     * A problem with what the user typed, like a wrong password: the screen shows it under the
     * box, not as a note at the bottom ([ToolJobFlow]'s `fieldErrors`). It stays until the user
     * types again ([ToolJobFlow.clearFieldError]) or starts again.
     */
    val fieldError: AppError? = null,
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

    /** The screen has opened the Done screen for [ToolJobState.savedPdfs]. */
    data object SavedPdfsOpened : ToolJobEvent

    /** The screen has opened the "photos saved" screen for [ToolJobState.savedPhotos]. */
    data object SavedPhotosOpened : ToolJobEvent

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
 * @param fieldErrors the problems the tool's screen shows under a box the user typed in, like
 *   [AppError.WrongPassword]: they become [ToolJobState.fieldError] instead of
 *   [ToolJobState.error].
 */
class ToolJobFlow(
    private val scope: CoroutineScope,
    private val jobRunner: JobRunner,
    private val storagePermission: StoragePermission,
    private val fieldErrors: Set<AppError> = emptySet(),
) {
    private val _state = MutableStateFlow(ToolJobState())
    val state: StateFlow<ToolJobState> = _state.asStateFlow()

    private var job: RunningJob<ToolResult>? = null
    private var following: Job? = null

    /** The work waiting while Android asks for the storage permission. */
    private var waitingWork: (suspend (onProgress: (JobProgress) -> Unit) -> ToolResult)? = null

    /**
     * The big start button: runs [work], which makes and saves the new PDF
     * ([io.github.zav.pdfbanao.core.data.NewPdfSaver]), reporting each page. Nothing happens while
     * a tool already works.
     */
    fun start(work: suspend (onProgress: (JobProgress) -> Unit) -> PdfDocumentInfo) {
        startSeveral { onProgress -> listOf(work(onProgress)) }
    }

    /** Like [start], for work that saves several new PDFs ("Take out pages", each page). */
    fun startSeveral(work: ToolWork) {
        startWork { onProgress -> ToolResult.Pdfs(work(onProgress)) }
    }

    /**
     * Like [start], for work that saves photos instead of PDFs ("PDF to photos"): it ends with
     * [ToolJobState.savedPhotos].
     */
    fun startPhotos(work: suspend (onProgress: (JobProgress) -> Unit) -> PagePhotos) {
        startWork { onProgress -> ToolResult.Photos(work(onProgress)) }
    }

    private fun startWork(work: suspend (onProgress: (JobProgress) -> Unit) -> ToolResult) {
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

            ToolJobEvent.SavedPdfsOpened -> _state.update { it.copy(savedPdfs = null) }

            ToolJobEvent.SavedPhotosOpened -> _state.update { it.copy(savedPhotos = null) }

            ToolJobEvent.PermissionNoteShown ->
                _state.update { it.copy(showPermissionNeeded = false) }

            ToolJobEvent.ErrorShown -> _state.update { it.copy(error = null) }
        }
    }

    /** The user typed in the box again: [ToolJobState.fieldError] goes away. */
    fun clearFieldError() {
        _state.update { it.copy(fieldError = null) }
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

    private fun run(work: suspend (onProgress: (JobProgress) -> Unit) -> ToolResult) {
        val started = jobRunner.start(keepGoingInBackground = true, work = work)
        job = started
        _state.update {
            it.copy(
                isWorking = true,
                progress = null,
                savedPdfs = null,
                savedPhotos = null,
                error = null,
                fieldError = null,
            )
        }
        following = scope.launch { follow(started) }
    }

    /** Shows the work's progress until it ends, then its result. */
    private suspend fun follow(started: RunningJob<ToolResult>) {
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
                is JobStatus.Done -> when (val result = end.result) {
                    is ToolResult.Pdfs -> stopped.copy(savedPdfs = result.pdfs)
                    is ToolResult.Photos -> stopped.copy(savedPhotos = result.photos)
                }

                is JobStatus.Failed -> if (end.error in fieldErrors) {
                    stopped.copy(fieldError = end.error)
                } else {
                    stopped.copy(error = end.error)
                }

                else -> stopped
            }
        }
    }
}

/** A tool's work: makes and saves its new PDFs, reporting each page. */
typealias ToolWork = suspend (onProgress: (JobProgress) -> Unit) -> List<PdfDocumentInfo>

/** What a tool's work saved: new PDFs, or photos ("PDF to photos"). */
private sealed interface ToolResult {
    data class Pdfs(
        val pdfs: List<PdfDocumentInfo>,
    ) : ToolResult

    data class Photos(
        val photos: PagePhotos,
    ) : ToolResult
}
