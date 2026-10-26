package io.github.zav.pdfbanao.feature.create.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.MadePdf
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfOptions
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Everything the Selected photos screen shows.
 * Task 2.1 turns this list into the Arrange pages screen.
 */
data class SelectedPhotosUiState(
    /** The photos' addresses (content URIs), in page order. At most [MAX_PHOTOS]. */
    val photoUris: List<String> = emptyList(),
    /** True if more than [MAX_PHOTOS] photos came in, so only the first [MAX_PHOTOS] were kept. */
    val someLeftOut: Boolean = false,
    /** True while the PDF is being made. The screen then shows the progress screen. */
    val isMakingPdf: Boolean = false,
    /** Which page is being made. Null until the first page starts. */
    val progress: JobProgress? = null,
    /**
     * The PDF that was just made, shown in a short note until [SelectedPhotosEvent.PdfReadyShown].
     * Task 1.4 saves it with a name, and task 1.5 shows the Done screen instead.
     */
    val madePdf: MadePdf? = null,
    /** A problem to tell the user about, until [SelectedPhotosEvent.ErrorShown]. */
    val error: AppError? = null,
)

/** Everything the user can do on the Selected photos screen. */
sealed interface SelectedPhotosEvent {
    /** The user tapped the back arrow. [SelectedPhotosRoute] goes back, the ViewModel isn't told. */
    data object BackClick : SelectedPhotosEvent

    /** The user tapped "Make PDF". */
    data object MakePdfClick : SelectedPhotosEvent

    /** The user tapped Cancel (or Back) while the PDF was being made. */
    data object CancelClick : SelectedPhotosEvent

    /** The "Your PDF is ready" note was shown and has gone away. */
    data object PdfReadyShown : SelectedPhotosEvent

    /** The problem message was shown and has gone away. */
    data object ErrorShown : SelectedPhotosEvent
}

/**
 * Holds the photos the user picked, and makes them into a PDF.
 *
 * Hilt gives it [photoUris] when it is created ("assisted injection"): [SelectedPhotosRoute] passes
 * them in from the navigation route. Tests can simply call the constructor with a list.
 * The PDF is made by [JobRunner], one job at a time, off the main thread.
 */
@HiltViewModel(assistedFactory = SelectedPhotosViewModel.Factory::class)
class SelectedPhotosViewModel @AssistedInject constructor(
    @Assisted photoUris: List<String>,
    private val jobRunner: JobRunner,
    private val photosToPdf: PhotosToPdf,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SelectedPhotosUiState(
            // The newer photo pickers stop at MAX_PHOTOS. Older phones fall back to Android's file
            // picker, which has no limit, so keep the first MAX_PHOTOS and tell the user.
            photoUris = photoUris.take(MAX_PHOTOS),
            someLeftOut = photoUris.size > MAX_PHOTOS,
        ),
    )
    val state: StateFlow<SelectedPhotosUiState> = _state.asStateFlow()

    /** The PDF job, and the coroutine that follows it. Both null when no PDF is being made. */
    private var pdfJob: RunningJob<MadePdf>? = null
    private var following: Job? = null

    fun onEvent(event: SelectedPhotosEvent) {
        when (event) {
            SelectedPhotosEvent.MakePdfClick -> makePdf()

            SelectedPhotosEvent.CancelClick -> cancelPdf()

            SelectedPhotosEvent.PdfReadyShown -> _state.update { it.copy(madePdf = null) }

            SelectedPhotosEvent.ErrorShown -> _state.update { it.copy(error = null) }

            // Handled by SelectedPhotosRoute.
            SelectedPhotosEvent.BackClick -> Unit
        }
    }

    private fun makePdf() {
        if (_state.value.isMakingPdf) return
        val pages = _state.value.photoUris.map(::PageSource)
        val job = jobRunner.start { onProgress ->
            photosToPdf.makePdf(pages, PdfOptions(), onProgress)
        }
        pdfJob = job
        _state.update { it.copy(isMakingPdf = true, progress = null, madePdf = null, error = null) }
        following = viewModelScope.launch { follow(job) }
    }

    /** Shows the job's progress until it ends, then its result. */
    private suspend fun follow(job: RunningJob<MadePdf>) {
        val end = job.status
            .onEach { status ->
                if (status is JobStatus.Running) {
                    _state.update { it.copy(progress = status.progress) }
                }
            }
            .first { it !is JobStatus.Running }
        pdfJob = null
        _state.update {
            val stopped = it.copy(isMakingPdf = false, progress = null)
            when (end) {
                is JobStatus.Done -> stopped.copy(madePdf = end.result)
                is JobStatus.Failed -> stopped.copy(error = end.error)
                else -> stopped
            }
        }
    }

    /**
     * Goes back to the list at once. The job stops in the background before its next page
     * and deletes what it made so far.
     */
    private fun cancelPdf() {
        following?.cancel()
        following = null
        pdfJob?.cancel()
        pdfJob = null
        _state.update { it.copy(isMakingPdf = false, progress = null) }
    }

    override fun onCleared() {
        // Nobody can see the result any more (the screen is gone), so don't keep the phone busy.
        pdfJob?.cancel()
    }

    @AssistedFactory
    interface Factory {
        fun create(photoUris: List<String>): SelectedPhotosViewModel
    }
}
