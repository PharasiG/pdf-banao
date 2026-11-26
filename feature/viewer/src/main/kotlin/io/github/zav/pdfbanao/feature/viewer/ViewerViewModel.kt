package io.github.zav.pdfbanao.feature.viewer

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PdfFiles
import io.github.zav.pdfbanao.core.data.RunningJob
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.OpenedPdf
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the password question shows. */
enum class PasswordPrompt {
    /** "Type its password to open it." */
    Asking,

    /** The password typed last was wrong: "That password isn't right." */
    WrongPassword,
}

/** Everything the viewer shows (PRD F10). */
data class ViewerUiState(
    /**
     * The PDF's name, for the top bar. Empty while the name of a PDF from another app is looked up,
     * or if that app didn't give one.
     */
    val name: String,
    /** True while the PDF opens (unlocking a locked one can take a few seconds). */
    val isOpening: Boolean = true,
    /** Each page's height ÷ width, once the PDF is open. Empty until then. */
    val pageShapes: List<Float> = emptyList(),
    /** The password question, while it is open. */
    val passwordPrompt: PasswordPrompt? = null,
    /** True while "Go to page" is open. */
    val showGoToPage: Boolean = false,
    /** A page (from 0) to show, until [ViewerEvent.JumpDone]. */
    val jumpToPage: Int? = null,
    /** Why the PDF couldn't be opened. The screen then shows only this message. */
    val problem: AppError? = null,
    /**
     * The PDF as it is in My PDFs, which the tools work on. Null for a PDF from another app that
     * Android doesn't let the app keep: the tools can't open it (decision 036).
     */
    val document: PdfDocumentInfo? = null,
    /** True while "Tools for this PDF" is open. */
    val showTools: Boolean = false,
) {
    val pageCount: Int get() = pageShapes.size

    /** The tools the Tools button offers, once the PDF is open; none without [document]. */
    val tools: List<ToolLook>
        get() = if (document != null && pageCount > 0) toolsFor(document) else emptyList()
}

/** Everything the user can do in the viewer. */
sealed interface ViewerEvent {
    /** The back arrow. [ViewerRoute] goes back; the ViewModel isn't told. */
    data object BackClick : ViewerEvent

    /** Share in the top bar. [ViewerRoute] opens Android's share menu. */
    data object ShareClick : ViewerEvent

    /** Tools in the top bar: "Tools for this PDF" opens. */
    data object ToolsClick : ViewerEvent

    data object ToolsDismiss : ViewerEvent

    /** A tool in "Tools for this PDF". [ViewerRoute] opens it on this PDF. */
    data class ToolClick(
        val tool: ToolLook,
    ) : ViewerEvent

    /** "Open" in the password question, with what was typed. */
    data class PasswordConfirm(
        val password: String,
    ) : ViewerEvent

    /** Cancel (or Back) in the password question. [ViewerRoute] goes back: there is nothing to show. */
    data object PasswordDismiss : ViewerEvent

    /** The "Page 3 of 12" button: "Go to page" opens. */
    data object GoToPageClick : ViewerEvent

    /** Go in "Go to page", with a page number from 1. */
    data class GoToPageConfirm(
        val pageNumber: Int,
    ) : ViewerEvent

    data object GoToPageDismiss : ViewerEvent

    /** The screen has scrolled to [ViewerUiState.jumpToPage]. */
    data object JumpDone : ViewerEvent
}

/**
 * The viewer (PRD F10, task 3.3): opens the PDF at [uri] with [PdfRendererService] (asking for the
 * password of a locked PDF) and draws its pages when the screen asks ([pagePicture]). Opening runs
 * with [JobRunner]; the open PDF is closed when the screen is gone. The password is only passed to
 * the opening job: it is never kept in the state, saved, or logged (ARCHITECTURE §8).
 *
 * A PDF another app sent ([isFromAnotherApp]: "Open with PDF Banao" or Share, task 3.4) has its
 * name looked up, and is added to My PDFs if Android lets the app keep opening it
 * ([DocumentRepository.addOpened]).
 *
 * The PDF in My PDFs ([ViewerUiState.document]) is watched, so the Tools button knows what it can
 * offer (task 5b.5).
 */
@HiltViewModel(assistedFactory = ViewerViewModel.Factory::class)
class ViewerViewModel @AssistedInject constructor(
    @Assisted("uri") private val uri: String,
    @Assisted("name") name: String,
    @Assisted isFromAnotherApp: Boolean,
    private val renderer: PdfRendererService,
    private val jobRunner: JobRunner,
    private val documents: DocumentRepository,
    private val files: PdfFiles,
) : ViewModel() {
    private val _state = MutableStateFlow(ViewerUiState(name = name))
    val state: StateFlow<ViewerUiState> = _state.asStateFlow()

    /** The id in My PDFs of a PDF from another app, once it is kept there. */
    private val keptId = MutableStateFlow<Long?>(null)

    /** The last opening job. Its PDF, once open, is closed when the screen is gone. */
    private var openJob: RunningJob<OpenedPdf>? = null
    private var opened: OpenedPdf? = null

    init {
        if (isFromAnotherApp) findNameAndKeep()
        open(password = null)
        watchDocument()
    }

    fun onEvent(event: ViewerEvent) {
        when (event) {
            is ViewerEvent.PasswordConfirm -> {
                if (event.password.isEmpty()) return
                open(event.password)
            }

            ViewerEvent.GoToPageClick ->
                _state.update { if (it.pageCount > 0) it.copy(showGoToPage = true) else it }

            is ViewerEvent.GoToPageConfirm -> _state.update {
                val page = event.pageNumber - 1
                if (page !in 0 until it.pageCount) return
                it.copy(showGoToPage = false, jumpToPage = page)
            }

            ViewerEvent.GoToPageDismiss -> _state.update { it.copy(showGoToPage = false) }

            ViewerEvent.JumpDone -> _state.update { it.copy(jumpToPage = null) }

            ViewerEvent.ToolsClick ->
                _state.update { if (it.tools.isNotEmpty()) it.copy(showTools = true) else it }

            // Opening a tool closes the list too, so it is closed when Back comes here again.
            ViewerEvent.ToolsDismiss, is ViewerEvent.ToolClick ->
                _state.update { it.copy(showTools = false) }

            // Handled by ViewerRoute.
            ViewerEvent.BackClick, ViewerEvent.ShareClick, ViewerEvent.PasswordDismiss -> Unit
        }
    }

    /**
     * Page [index] (from 0) drawn [widthPx] wide, or null if the PDF isn't open (yet) or the page
     * can't be drawn. The screen asks for each page it shows.
     */
    suspend fun pagePicture(
        index: Int,
        widthPx: Int,
    ): Bitmap? {
        val pdf = opened ?: return null
        return try {
            pdf.render(index, widthPx)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // One page that can't be drawn stays white; the others still show.
            null
        }
    }

    /**
     * Follows this PDF in My PDFs: found by its address, or for a PDF from another app by the id it
     * was kept under (the same file already in the list may have another address, decision 020).
     */
    private fun watchDocument() {
        viewModelScope.launch {
            combine(documents.observeAll(), keptId) { all, kept ->
                all.firstOrNull { it.uri == uri } ?: all.firstOrNull { it.id == kept }
            }.collect { document -> _state.update { it.copy(document = document) } }
        }
    }

    /** For a PDF from another app: its name, and adding it to My PDFs if Android allows. */
    private fun findNameAndKeep() {
        val job = jobRunner.start {
            val kept = try {
                documents.addOpened(uri)
            } catch (_: IOException) {
                // Not a PDF, or it can't be opened: the opening below says so.
                null
            }
            kept?.let { keptId.value = it.id }
            kept?.name ?: files.stateOf(uri)?.name
        }
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            val name = (end as? JobStatus.Done)?.result ?: return@launch
            _state.update { it.copy(name = name) }
        }
    }

    private fun open(password: String?) {
        _state.update { it.copy(isOpening = true, passwordPrompt = null, problem = null) }
        val job = jobRunner.start { renderer.open(uri, password) }
        openJob = job
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            _state.update { state ->
                val stopped = state.copy(isOpening = false)
                when (end) {
                    is JobStatus.Done -> {
                        opened = end.result
                        stopped.copy(pageShapes = end.result.pageShapes)
                    }

                    is JobStatus.Failed -> when (end.error) {
                        AppError.PdfLocked -> stopped.copy(passwordPrompt = PasswordPrompt.Asking)

                        AppError.WrongPassword ->
                            stopped.copy(passwordPrompt = PasswordPrompt.WrongPassword)

                        else -> stopped.copy(problem = end.error)
                    }

                    else -> stopped
                }
            }
        }
    }

    override fun onCleared() {
        // Runs after the opening job (JobRunner runs one job at a time), so a PDF that finishes
        // opening after the screen is gone is closed too, and an unlocked copy is deleted.
        val job = openJob
        jobRunner.start { (job?.status?.value as? JobStatus.Done)?.result?.close() }
    }

    @AssistedFactory
    interface Factory {
        fun create(
            @Assisted("uri") uri: String,
            @Assisted("name") name: String,
            isFromAnotherApp: Boolean,
        ): ViewerViewModel
    }
}
