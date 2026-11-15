package io.github.zav.pdfbanao.feature.tools.photos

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
import io.github.zav.pdfbanao.core.data.PdfToPhotos
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable

/** Everything the PDF to photos screen shows. */
data class PdfToPhotosUiState(
    /** The PDF to make photos of. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** The tapped pages (from 0). None tapped: every page becomes a photo. */
    val chosenPages: Set<Int> = emptySet(),
    val quality: PhotoQuality = PhotoQuality.Normal,
    /** True while the Options sheet (the quality) is open. */
    val showOptions: Boolean = false,
) {
    val pageCount: Int get() = document?.pageCount ?: 0

    /** Pages can be tapped only when there is more than one to choose from. */
    val canChoose: Boolean get() = pageCount > 1

    /** True when only the tapped (ticked) pages become photos; false: every page, none ticked. */
    val isChoosing: Boolean get() = canChoose && chosenPages.any { it in 0 until pageCount }

    /** The pages (from 0) the big button makes photos of, in page order. */
    val pagesToMake: List<Int>
        get() {
            val chosen = chosenPages.filter { it in 0 until pageCount }
            return if (chosen.isEmpty()) (0 until pageCount).toList() else chosen.sorted()
        }

    val canStart: Boolean get() = document != null && pagesToMake.isNotEmpty()
}

/** Everything the user can do on the PDF to photos screen. */
sealed interface PdfToPhotosEvent {
    /** The back arrow. [PdfToPhotosRoute] goes back; the ViewModel isn't told. */
    data object BackClick : PdfToPhotosEvent

    /** A tap on a page: chosen, or no longer chosen. */
    data class PageClick(
        val pageIndex: Int,
    ) : PdfToPhotosEvent

    /** "Use all pages": no page is chosen any more, so every page becomes a photo. */
    data object AllPagesClick : PdfToPhotosEvent

    /** "Options" in the top bar: the photo quality. */
    data object OptionsClick : PdfToPhotosEvent

    data object OptionsDismiss : PdfToPhotosEvent

    data class QualityChange(
        val quality: PhotoQuality,
    ) : PdfToPhotosEvent

    /** The big button: "Make 12 photos". */
    data object StartClick : PdfToPhotosEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : PdfToPhotosEvent
}

/** The user's choices, as Android saves them. */
@Serializable
internal data class PhotosChoices(
    val chosenPages: Set<Int> = emptySet(),
    val quality: PhotoQuality = PhotoQuality.Normal,
)

/**
 * "PDF to photos" (PRD F16, task 4.7): the PDF's pages as small pictures. Every page becomes a
 * photo, unless the user taps some pages: then only those. Options has the quality (normal or
 * high). The photos are made and saved by [PdfToPhotos]; the PDF itself doesn't change.
 */
@HiltViewModel(assistedFactory = PdfToPhotosViewModel.Factory::class)
class PdfToPhotosViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val pdfToPhotos: PdfToPhotos,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private var savedChoices: PhotosChoices by savedStateHandle.saved(key = CHOICES_KEY) {
        PhotosChoices()
    }
    private val choices = MutableStateFlow(savedChoices)
    private val showOptions = MutableStateFlow(false)

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved photos, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<PdfToPhotosUiState> =
        combine(documents.observeAll(), choices, showOptions) { all, choices, showOptions ->
            val document = all.firstOrNull { it.id == documentId }
            PdfToPhotosUiState(
                document = document,
                isGone = document == null,
                chosenPages = choices.chosenPages,
                quality = choices.quality,
                showOptions = showOptions,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = PdfToPhotosUiState(),
        )

    fun onEvent(event: PdfToPhotosEvent) {
        when (event) {
            is PdfToPhotosEvent.PageClick -> change {
                if (!state.value.canChoose) return@change it
                val pages = it.chosenPages
                val page = event.pageIndex
                it.copy(chosenPages = if (page in pages) pages - page else pages + page)
            }

            PdfToPhotosEvent.AllPagesClick -> change { it.copy(chosenPages = emptySet()) }

            PdfToPhotosEvent.OptionsClick -> showOptions.value = true

            PdfToPhotosEvent.OptionsDismiss -> showOptions.value = false

            is PdfToPhotosEvent.QualityChange -> change { it.copy(quality = event.quality) }

            PdfToPhotosEvent.StartClick -> start()

            is PdfToPhotosEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by PdfToPhotosRoute.
            PdfToPhotosEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        if (!current.canStart) return
        val pages = current.pagesToMake
        val quality = current.quality
        jobFlow.startPhotos { onProgress ->
            pdfToPhotos.makePhotos(document, pages, quality, onProgress)
        }
    }

    private fun change(transform: (PhotosChoices) -> PhotosChoices) {
        choices.update(transform)
        savedChoices = choices.value
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): PdfToPhotosViewModel
    }

    private companion object {
        const val CHOICES_KEY = "photos_choices"

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
