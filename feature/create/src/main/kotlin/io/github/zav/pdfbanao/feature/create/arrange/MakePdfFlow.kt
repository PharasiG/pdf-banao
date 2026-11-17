package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PdfNames
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Clock
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The part of a screen's state that [MakePdfFlow] changes. Each screen keeps these as fields of its
 * own UI state (see [ArrangePagesUiState] for what each one means).
 */
internal data class MakePdfState(
    val suggestedName: String?,
    val permissionToAsk: String?,
    val showPermissionNeeded: Boolean,
    val isMakingPdf: Boolean,
    val progress: JobProgress?,
    val savedPdf: PdfDocumentInfo?,
    val error: AppError?,
)

/**
 * The steps from "Make PDF" to the saved PDF, for a screen that makes one (Arrange pages, ID card):
 * the name dialog first (PRD §5: Name → Making… → Done), the storage permission on Android 8 and
 * 9, then making and saving the PDF with [JobRunner]. It changes the screen's [state] as it goes.
 *
 * @param S the screen's UI state.
 * @param read and [write] get and set the [MakePdfState] fields of the screen's state.
 * @param scope the ViewModel's scope, for following the job.
 * @param canMake false while the screen has nothing to make a PDF of.
 * @param defaultName the name the dialog suggests, for this date and time.
 * @param makePdf makes and saves the PDF from the screen's state as it was when making started.
 */
internal class MakePdfFlow<S>(
    private val state: MutableStateFlow<S>,
    private val read: (S) -> MakePdfState,
    private val write: S.(MakePdfState) -> S,
    private val scope: CoroutineScope,
    private val jobRunner: JobRunner,
    private val storagePermission: StoragePermission,
    private val clock: Clock,
    private val canMake: (S) -> Boolean,
    private val defaultName: (LocalDateTime) -> String = PdfNames::defaultName,
    private val makePdf: suspend (
        from: S,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ) -> PdfDocumentInfo,
) {
    /** The PDF job, and the coroutine that follows it. Both null when no PDF is being made. */
    private var pdfJob: RunningJob<PdfDocumentInfo>? = null
    private var following: Job? = null

    /** The name the user chose, while Android asks for the permission to save. */
    private var nameWaitingForPermission: String? = null

    /**
     * The name the user chose when they said no to the permission. The name dialog suggests it
     * again, so it doesn't have to be typed twice (found in task 5.3, decision 030).
     */
    private var nameAfterRefusal: String? = null

    private val making: MakePdfState get() = read(state.value)

    private fun update(change: (MakePdfState) -> MakePdfState) {
        state.update { it.write(change(read(it))) }
    }

    /** "Make PDF": opens the name dialog with today's date and time. */
    fun openNameDialog() {
        if (making.isMakingPdf || !canMake(state.value)) return
        val name = nameAfterRefusal ?: defaultName(LocalDateTime.now(clock))
        update { it.copy(suggestedName = name, savedPdf = null, error = null) }
    }

    /** "Make PDF" in the name dialog. */
    fun confirmName(typedName: String) {
        val suggestedName = making.suggestedName ?: return
        // Characters files can't have are removed silently. Nothing left: the suggested name.
        val name = PdfNames.clean(typedName).ifEmpty { suggestedName }
        update { it.copy(suggestedName = null) }
        val permission = storagePermission.missingPermission()
        if (permission == null) {
            start(name)
        } else {
            nameWaitingForPermission = name
            update { it.copy(permissionToAsk = permission) }
        }
    }

    /** The user answered Android's permission question. */
    fun permissionAnswered(isGranted: Boolean) {
        val name = nameWaitingForPermission ?: return
        nameWaitingForPermission = null
        if (isGranted) {
            start(name)
        } else {
            nameAfterRefusal = name
            update { it.copy(showPermissionNeeded = true) }
        }
    }

    /**
     * Cancel: goes back to the screen at once. The job stops in the background before its next
     * page and deletes what it made so far.
     */
    fun cancel() {
        following?.cancel()
        following = null
        stop()
        update { it.copy(isMakingPdf = false, progress = null) }
    }

    /** Stops the job, if one runs, without changing the screen (the screen is gone). */
    fun stop() {
        pdfJob?.cancel()
        pdfJob = null
    }

    private fun start(name: String) {
        if (making.isMakingPdf) return
        nameAfterRefusal = null
        val from = state.value
        // It can take minutes: the app keeps running if the user switches apps (decision 021).
        val job = jobRunner.start(keepGoingInBackground = true) { onProgress ->
            makePdf(from, name, onProgress)
        }
        pdfJob = job
        update { it.copy(isMakingPdf = true, progress = null, savedPdf = null, error = null) }
        following = scope.launch { follow(job) }
    }

    /** Shows the job's progress until it ends, then its result. */
    private suspend fun follow(job: RunningJob<PdfDocumentInfo>) {
        val end = job.status
            .onEach { status ->
                if (status is JobStatus.Running) {
                    update { it.copy(progress = status.progress) }
                }
            }
            .first { it !is JobStatus.Running }
        pdfJob = null
        update {
            val stopped = it.copy(isMakingPdf = false, progress = null)
            when (end) {
                is JobStatus.Done -> stopped.copy(savedPdf = end.result)
                is JobStatus.Failed -> stopped.copy(error = end.error)
                else -> stopped
            }
        }
    }
}
