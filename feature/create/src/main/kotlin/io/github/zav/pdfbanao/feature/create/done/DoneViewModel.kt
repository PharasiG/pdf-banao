package io.github.zav.pdfbanao.feature.create.done

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.SaveAs
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.data.WhatsAppApps
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Done screen shows (PRD F6). */
data class DoneUiState(
    /** The PDF that was just saved. Null while it is being read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF is not in My PDFs any more. [DoneRoute] then goes back to Home. */
    val isGone: Boolean = false,
    /** The WhatsApp apps on the phone. Each gets its own "Share on …" button; none, no button. */
    val whatsAppApps: List<WhatsAppApp> = emptyList(),
    /** True while "Save as" copies the PDF. */
    val isSavingCopy: Boolean = false,
    /** A short note to show, until [DoneEvent.NoteShown]. */
    val note: DoneNote? = null,
    /** A problem to tell the user about, until [DoneEvent.ErrorShown]. */
    val error: AppError? = null,
    /** For a PDF made smaller (PRD F11): its size before, and the note about text. */
    val madeSmaller: MadeSmaller? = null,
)

/**
 * What the Done screen says about a PDF made smaller (PRD F11).
 *
 * @property sizeBeforeBytes how big it was before: "Before: 4.2 MB → After: 380 KB".
 * @property textBecamePictures true if its text became part of pictures: "Text in this PDF may
 *   not be selectable after making it this small."
 */
data class MadeSmaller(
    val sizeBeforeBytes: Long,
    val textBecamePictures: Boolean,
)

/** The short notes the Done screen can show. */
enum class DoneNote {
    /** "Save as" has finished. */
    CopySaved,
}

/** Everything the user can do on the Done screen. */
sealed interface DoneEvent {
    /** "Share on WhatsApp" (or WhatsApp Business). [DoneRoute] sends the PDF to that app. */
    data class WhatsAppClick(
        val app: WhatsAppApp,
    ) : DoneEvent

    /** "Share". [DoneRoute] opens Android's share menu. */
    data object ShareClick : DoneEvent

    /** "See PDF", or a tap on the first page: [DoneRoute] opens the PDF in the app's viewer. */
    data object SeePdfClick : DoneEvent

    /** "Save as". [DoneRoute] opens Android's "save to" screen. */
    data object SaveAsClick : DoneEvent

    /** The user picked a place on Android's "save to" screen, which made the empty file [uri]. */
    data class SaveAsPick(
        val uri: String,
    ) : DoneEvent

    /** "Print". [DoneRoute] opens Android's print screen. */
    data object PrintClick : DoneEvent

    /** "Make another PDF". [DoneRoute] goes back to Home. */
    data object MakeAnotherClick : DoneEvent

    /** The note was shown and has gone away. */
    data object NoteShown : DoneEvent

    /** The problem message was shown and has gone away. */
    data object ErrorShown : DoneEvent
}

/**
 * Shows the PDF that was just saved, and makes a copy of it for "Save as".
 *
 * Hilt gives it the PDF's [documentId] (and, for a PDF made smaller, [MadeSmaller]) from the
 * navigation route, so the screen comes back after
 * Android closes the app in the background. Sharing, opening and printing hand the PDF to other
 * apps; [DoneRoute] does that, the ViewModel isn't told.
 */
@HiltViewModel(assistedFactory = DoneViewModel.Factory::class)
class DoneViewModel @AssistedInject constructor(
    @Assisted documentId: Long,
    @Assisted madeSmaller: MadeSmaller?,
    documents: DocumentRepository,
    whatsAppApps: WhatsAppApps,
    private val jobRunner: JobRunner,
    private val saveAs: SaveAs,
) : ViewModel() {
    private val _state = MutableStateFlow(
        DoneUiState(whatsAppApps = whatsAppApps.installed(), madeSmaller = madeSmaller),
    )
    val state: StateFlow<DoneUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val document = documents.get(documentId)
            _state.update {
                if (document == null) it.copy(isGone = true) else it.copy(document = document)
            }
        }
    }

    fun onEvent(event: DoneEvent) {
        when (event) {
            is DoneEvent.SaveAsPick -> saveCopy(event.uri)

            DoneEvent.NoteShown -> _state.update { it.copy(note = null) }

            DoneEvent.ErrorShown -> _state.update { it.copy(error = null) }

            // Handled by DoneRoute.
            is DoneEvent.WhatsAppClick, DoneEvent.ShareClick, DoneEvent.SeePdfClick,
            DoneEvent.SaveAsClick, DoneEvent.PrintClick, DoneEvent.MakeAnotherClick,
            -> Unit
        }
    }

    /**
     * Copies the PDF to the place the user picked. The copy finishes even if the user leaves the
     * screen: they asked for it.
     */
    private fun saveCopy(toUri: String) {
        val document = _state.value.document ?: return
        if (_state.value.isSavingCopy) return
        val job = jobRunner.start { saveAs.copy(fromUri = document.uri, toUri = toUri) }
        _state.update { it.copy(isSavingCopy = true, note = null, error = null) }
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            _state.update {
                val stopped = it.copy(isSavingCopy = false)
                when (end) {
                    is JobStatus.Done -> stopped.copy(note = DoneNote.CopySaved)
                    is JobStatus.Failed -> stopped.copy(error = end.error)
                    else -> stopped
                }
            }
        }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            documentId: Long,
            madeSmaller: MadeSmaller?,
        ): DoneViewModel
    }
}
