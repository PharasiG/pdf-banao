package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PdfNames
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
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
 * The steps from "Make PDF" to the saved PDF, for [ArrangePagesViewModel]: the name dialog first
 * (PRD §5: Name → Making… → Done), the storage permission on Android 8 and 9, then making and
 * saving the PDF with [JobRunner]. It changes the screen's [state] as it goes.
 *
 * @param scope the ViewModel's scope, for following the job.
 */
internal class MakePdfFlow(
    private val state: MutableStateFlow<ArrangePagesUiState>,
    private val scope: CoroutineScope,
    private val jobRunner: JobRunner,
    private val photosToPdf: PhotosToPdf,
    private val storagePermission: StoragePermission,
    private val clock: Clock,
) {
    /** The PDF job, and the coroutine that follows it. Both null when no PDF is being made. */
    private var pdfJob: RunningJob<PdfDocumentInfo>? = null
    private var following: Job? = null

    /** The name the user chose, while Android asks for the permission to save. */
    private var nameWaitingForPermission: String? = null

    /** "Make PDF": opens the name dialog with today's date and time. */
    fun openNameDialog() {
        if (state.value.isMakingPdf || state.value.pages.isEmpty()) return
        val name = PdfNames.defaultName(LocalDateTime.now(clock))
        state.update { it.copy(suggestedName = name, savedPdf = null, error = null) }
    }

    /** "Make PDF" in the name dialog. */
    fun confirmName(typedName: String) {
        val suggestedName = state.value.suggestedName ?: return
        // Characters files can't have are removed silently. Nothing left: the suggested name.
        val name = PdfNames.clean(typedName).ifEmpty { suggestedName }
        state.update { it.copy(suggestedName = null) }
        val permission = storagePermission.missingPermission()
        if (permission == null) {
            makePdf(name)
        } else {
            nameWaitingForPermission = name
            state.update { it.copy(permissionToAsk = permission) }
        }
    }

    /** The user answered Android's permission question. */
    fun permissionAnswered(isGranted: Boolean) {
        val name = nameWaitingForPermission ?: return
        nameWaitingForPermission = null
        if (isGranted) {
            makePdf(name)
        } else {
            state.update { it.copy(showPermissionNeeded = true) }
        }
    }

    /**
     * Cancel: goes back to the pages at once. The job stops in the background before its next
     * page and deletes what it made so far.
     */
    fun cancel() {
        following?.cancel()
        following = null
        stop()
        state.update { it.copy(isMakingPdf = false, progress = null) }
    }

    /** Stops the job, if one runs, without changing the screen (the screen is gone). */
    fun stop() {
        pdfJob?.cancel()
        pdfJob = null
    }

    private fun makePdf(name: String) {
        if (state.value.isMakingPdf) return
        val pages = state.value.pages.map { it.source }
        val job = jobRunner.start { onProgress ->
            photosToPdf.makePdf(pages, PdfOptions(), name, onProgress)
        }
        pdfJob = job
        state.update {
            it.copy(isMakingPdf = true, progress = null, savedPdf = null, error = null)
        }
        following = scope.launch { follow(job) }
    }

    /** Shows the job's progress until it ends, then its result. */
    private suspend fun follow(job: RunningJob<PdfDocumentInfo>) {
        val end = job.status
            .onEach { status ->
                if (status is JobStatus.Running) {
                    state.update { it.copy(progress = status.progress) }
                }
            }
            .first { it !is JobStatus.Running }
        pdfJob = null
        state.update {
            val stopped = it.copy(isMakingPdf = false, progress = null)
            when (end) {
                is JobStatus.Done -> stopped.copy(savedPdf = end.result)
                is JobStatus.Failed -> stopped.copy(error = end.error)
                else -> stopped
            }
        }
    }
}
