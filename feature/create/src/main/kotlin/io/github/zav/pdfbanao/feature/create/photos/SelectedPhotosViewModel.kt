package io.github.zav.pdfbanao.feature.create.photos

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PdfNames
import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.time.Clock
import java.time.LocalDateTime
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
    /**
     * While the name dialog is open: the name it starts with, like `PDF_Banao_16-Oct-2026_14-30`.
     * Null when the dialog is closed.
     */
    val suggestedName: String? = null,
    /**
     * The permission to ask for before the PDF can be saved (Android 8 and 9 only), until
     * [SelectedPhotosEvent.StoragePermissionAsked]. Null when there is nothing to ask.
     */
    val permissionToAsk: String? = null,
    /** True after the user said no to the permission, until [SelectedPhotosEvent.NoteShown]. */
    val showPermissionNeeded: Boolean = false,
    /** True while the PDF is being made and saved. The screen then shows the progress screen. */
    val isMakingPdf: Boolean = false,
    /** Which page is being made. Null until the first page starts. */
    val progress: JobProgress? = null,
    /**
     * The PDF that was just made and saved. [SelectedPhotosRoute] then opens the Done screen and
     * sends [SelectedPhotosEvent.DoneScreenOpen].
     */
    val savedPdf: PdfDocumentInfo? = null,
    /** A problem to tell the user about, until [SelectedPhotosEvent.ErrorShown]. */
    val error: AppError? = null,
)

/** Everything the user can do on the Selected photos screen. */
sealed interface SelectedPhotosEvent {
    /** The user tapped the back arrow. [SelectedPhotosRoute] goes back, the ViewModel isn't told. */
    data object BackClick : SelectedPhotosEvent

    /** The user tapped "Make PDF". The name dialog opens. */
    data object MakePdfClick : SelectedPhotosEvent

    /** The user tapped "Make PDF" in the name dialog, with the [name] in the box. */
    data class NameConfirm(
        val name: String,
    ) : SelectedPhotosEvent

    /** The user closed the name dialog without making the PDF. */
    data object NameDismiss : SelectedPhotosEvent

    /** [SelectedPhotosRoute] has shown Android's permission question. */
    data object StoragePermissionAsked : SelectedPhotosEvent

    /** The user answered Android's permission question. */
    data class StoragePermissionResult(
        val isGranted: Boolean,
    ) : SelectedPhotosEvent

    /**
     * The user tapped "Settings" on the permission note. [SelectedPhotosRoute] opens the app's page
     * in the phone's Settings; the ViewModel isn't told.
     */
    data object AppSettingsClick : SelectedPhotosEvent

    /** The user tapped Cancel (or Back) while the PDF was being made. */
    data object CancelClick : SelectedPhotosEvent

    /** [SelectedPhotosRoute] has opened the Done screen for the saved PDF. */
    data object DoneScreenOpen : SelectedPhotosEvent

    /** The permission note was shown and has gone away. */
    data object NoteShown : SelectedPhotosEvent

    /** The problem message was shown and has gone away. */
    data object ErrorShown : SelectedPhotosEvent
}

/**
 * Holds the photos the user picked, and makes them into a PDF: the name dialog first (PRD §5:
 * Name → Making… → Done), then the PDF is made and saved in `Documents/PDF Banao`.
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
    private val storagePermission: StoragePermission,
    private val clock: Clock,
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
    private var pdfJob: RunningJob<PdfDocumentInfo>? = null
    private var following: Job? = null

    /** The name the user chose, while Android asks for the permission to save. */
    private var nameWaitingForPermission: String? = null

    fun onEvent(event: SelectedPhotosEvent) {
        when (event) {
            SelectedPhotosEvent.MakePdfClick -> openNameDialog()

            is SelectedPhotosEvent.NameConfirm -> confirmName(event.name)

            SelectedPhotosEvent.NameDismiss -> _state.update { it.copy(suggestedName = null) }

            SelectedPhotosEvent.StoragePermissionAsked ->
                _state.update { it.copy(permissionToAsk = null) }

            is SelectedPhotosEvent.StoragePermissionResult -> permissionAnswered(event.isGranted)

            SelectedPhotosEvent.CancelClick -> cancelPdf()

            SelectedPhotosEvent.DoneScreenOpen -> _state.update { it.copy(savedPdf = null) }

            SelectedPhotosEvent.NoteShown -> _state.update { it.copy(showPermissionNeeded = false) }

            SelectedPhotosEvent.ErrorShown -> _state.update { it.copy(error = null) }

            // Handled by SelectedPhotosRoute.
            SelectedPhotosEvent.BackClick, SelectedPhotosEvent.AppSettingsClick -> Unit
        }
    }

    private fun openNameDialog() {
        if (_state.value.isMakingPdf) return
        val name = PdfNames.defaultName(LocalDateTime.now(clock))
        _state.update { it.copy(suggestedName = name, savedPdf = null, error = null) }
    }

    private fun confirmName(typedName: String) {
        val suggestedName = _state.value.suggestedName ?: return
        // Characters files can't have are removed silently. Nothing left: the suggested name.
        val name = PdfNames.clean(typedName).ifEmpty { suggestedName }
        _state.update { it.copy(suggestedName = null) }
        val permission = storagePermission.missingPermission()
        if (permission == null) {
            makePdf(name)
        } else {
            nameWaitingForPermission = name
            _state.update { it.copy(permissionToAsk = permission) }
        }
    }

    private fun permissionAnswered(isGranted: Boolean) {
        val name = nameWaitingForPermission ?: return
        nameWaitingForPermission = null
        if (isGranted) {
            makePdf(name)
        } else {
            _state.update { it.copy(showPermissionNeeded = true) }
        }
    }

    private fun makePdf(name: String) {
        if (_state.value.isMakingPdf) return
        val pages = _state.value.photoUris.map(::PageSource)
        val job = jobRunner.start { onProgress ->
            photosToPdf.makePdf(pages, PdfOptions(), name, onProgress)
        }
        pdfJob = job
        _state.update {
            it.copy(isMakingPdf = true, progress = null, savedPdf = null, error = null)
        }
        following = viewModelScope.launch { follow(job) }
    }

    /** Shows the job's progress until it ends, then its result. */
    private suspend fun follow(job: RunningJob<PdfDocumentInfo>) {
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
                is JobStatus.Done -> stopped.copy(savedPdf = end.result)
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
