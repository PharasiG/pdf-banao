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
import io.github.zav.pdfbanao.core.data.SaveToMyPdfs
import io.github.zav.pdfbanao.core.data.StoragePermission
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
import kotlinx.coroutines.withTimeoutOrNull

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
     * Android doesn't let the app keep (decision 020), until the user saves a copy of it.
     */
    val document: PdfDocumentInfo? = null,
    /** True while "Tools for this PDF" is open. */
    val showTools: Boolean = false,
    /** True once the PDF is open, if it needed its password. */
    val isLocked: Boolean = false,
    /**
     * True for a PDF from another app that isn't in My PDFs (WhatsApp and the Files app let the app
     * open it only while it is shown): "Save to My PDFs" keeps a copy, and a tool first saves one
     * (question 14, decision 041). False once the copy is saved.
     */
    val canSaveCopy: Boolean = false,
    /** True while the copy is saved: the button says "Saving to My PDFs…". */
    val isSaving: Boolean = false,
    /** Android 8 and 9: the storage permission to ask for before saving the copy. */
    val permissionToAsk: String? = null,
    /** True after the storage permission was refused: a note says why it is needed. */
    val showPermissionNeeded: Boolean = false,
    /** True once the copy is saved: "Saved to My PDFs", until [ViewerEvent.NoteShown]. */
    val showSaved: Boolean = false,
    /** Why the copy couldn't be saved, until [ViewerEvent.NoteShown]. */
    val saveError: AppError? = null,
    /** A tool to open on this PDF in My PDFs, until [ViewerEvent.ToolOpened]. */
    val toolToOpen: ToolToOpen? = null,
) {
    val pageCount: Int get() = pageShapes.size

    /** The "Save to My PDFs" button shows: the PDF is open, from another app, not in My PDFs. */
    val showSaveButton: Boolean get() = canSaveCopy && document == null && pageCount > 0

    /**
     * The tools the Tools button offers, once the PDF is open: for the PDF in My PDFs, or for one
     * that can be saved there first.
     */
    val tools: List<ToolLook>
        get() = when {
            pageCount == 0 -> emptyList()
            document != null -> toolsFor(isLocked = document.isLocked)
            canSaveCopy -> toolsFor(isLocked = isLocked)
            else -> emptyList()
        }
}

/** A [tool] to open on the PDF with [documentId] in My PDFs. */
data class ToolToOpen(
    val tool: ToolLook,
    val documentId: Long,
)

/** Everything the user can do in the viewer. */
sealed interface ViewerEvent {
    /** The back arrow. [ViewerRoute] goes back; the ViewModel isn't told. */
    data object BackClick : ViewerEvent

    /** Share in the top bar. [ViewerRoute] opens Android's share menu. */
    data object ShareClick : ViewerEvent

    /** Tools in the top bar: "Tools for this PDF" opens. */
    data object ToolsClick : ViewerEvent

    data object ToolsDismiss : ViewerEvent

    /**
     * A tool in "Tools for this PDF": it opens on this PDF ([ViewerUiState.toolToOpen]), after a
     * copy is saved in My PDFs if it isn't there.
     */
    data class ToolClick(
        val tool: ToolLook,
    ) : ViewerEvent

    /** [ViewerRoute] has opened [ViewerUiState.toolToOpen]. */
    data object ToolOpened : ViewerEvent

    /** "Save to My PDFs", for a PDF from another app (question 14). */
    data object SaveClick : ViewerEvent

    /** The screen has asked Android for [ViewerUiState.permissionToAsk]. */
    data object PermissionAsked : ViewerEvent

    data class PermissionResult(
        val isGranted: Boolean,
    ) : ViewerEvent

    /** Settings in the note about the refused permission. [ViewerRoute] opens the app's settings. */
    data object AppSettingsClick : ViewerEvent

    /** A note ("Saved to My PDFs", a problem, the permission) has gone away. */
    data object NoteShown : ViewerEvent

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
 * ([DocumentRepository.addOpened]). If it doesn't (WhatsApp, the Files app), the user can save a
 * copy in My PDFs ([SaveToMyPdfs]); a tool tapped before that saves the copy first and opens on it
 * (question 14, decision 041).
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
    private val saveToMyPdfs: SaveToMyPdfs,
    private val storagePermission: StoragePermission,
) : ViewModel() {
    private val _state = MutableStateFlow(ViewerUiState(name = name))
    val state: StateFlow<ViewerUiState> = _state.asStateFlow()

    /** The id in My PDFs of a PDF from another app, once it is kept there or a copy is saved. */
    private val keptId = MutableStateFlow<Long?>(null)

    /** The last opening job. Its PDF, once open, is closed when the screen is gone. */
    private var openJob: RunningJob<OpenedPdf>? = null
    private var opened: OpenedPdf? = null

    /** The tool to open once the copy is saved: one tapped before the PDF was in My PDFs. */
    private var toolAfterSaving: ToolLook? = null

    /** True while Android asks for the storage permission, before the copy is saved. */
    private var isAskingPermission = false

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

            ViewerEvent.ToolsDismiss -> _state.update { it.copy(showTools = false) }

            is ViewerEvent.ToolClick -> toolClicked(event.tool)

            ViewerEvent.ToolOpened -> _state.update { it.copy(toolToOpen = null) }

            ViewerEvent.SaveClick -> saveCopy(thenOpen = null)

            ViewerEvent.PermissionAsked -> _state.update { it.copy(permissionToAsk = null) }

            is ViewerEvent.PermissionResult -> permissionAnswered(event.isGranted)

            ViewerEvent.NoteShown -> _state.update {
                it.copy(showSaved = false, saveError = null, showPermissionNeeded = false)
            }

            // Handled by ViewerRoute.
            ViewerEvent.BackClick,
            ViewerEvent.ShareClick,
            ViewerEvent.PasswordDismiss,
            ViewerEvent.AppSettingsClick,
            -> Unit
        }
    }

    /**
     * Opens [tool] on the PDF in My PDFs, or saves a copy there first. The list closes, so it is
     * closed when Back comes here again.
     */
    private fun toolClicked(tool: ToolLook) {
        val current = _state.value
        if (tool !in current.tools) return
        _state.update { it.copy(showTools = false) }
        val document = current.document
        if (document != null) {
            _state.update { it.copy(toolToOpen = ToolToOpen(tool, document.id)) }
        } else {
            saveCopy(thenOpen = tool)
        }
    }

    /**
     * "Save to My PDFs": saves a copy of this PDF from another app, after asking for the storage
     * permission on Android 8 and 9. [thenOpen]: a tool to open on the copy once it is saved.
     * A second tap while it saves only changes which tool opens.
     */
    private fun saveCopy(thenOpen: ToolLook?) {
        val current = _state.value
        if (!current.canSaveCopy || current.pageCount == 0) return
        if (thenOpen != null) toolAfterSaving = thenOpen
        if (current.isSaving || isAskingPermission) return
        val permission = storagePermission.missingPermission()
        if (permission == null) {
            startSaving()
        } else {
            isAskingPermission = true
            _state.update { it.copy(permissionToAsk = permission) }
        }
    }

    private fun permissionAnswered(isGranted: Boolean) {
        if (!isAskingPermission) return
        isAskingPermission = false
        if (isGranted) {
            startSaving()
        } else {
            toolAfterSaving = null
            _state.update { it.copy(showPermissionNeeded = true) }
        }
    }

    private fun startSaving() {
        _state.update { it.copy(isSaving = true, saveError = null) }
        val job = jobRunner.start { saveToMyPdfs.save(uri) }
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            val tool = toolAfterSaving
            toolAfterSaving = null
            if (end is JobStatus.Done) {
                keptId.value = end.result.id
                // The button keeps saying "Saving…" until My PDFs has the copy, so it doesn't come
                // back for a moment, and the Tools button stays.
                withTimeoutOrNull(LIST_WAIT_MS) { state.first { it.document != null } }
                _state.update {
                    it.copy(
                        isSaving = false,
                        canSaveCopy = false,
                        showSaved = tool == null,
                        toolToOpen = tool?.let { open -> ToolToOpen(open, end.result.id) },
                    )
                }
            } else {
                _state.update {
                    it.copy(isSaving = false, saveError = (end as? JobStatus.Failed)?.error)
                }
            }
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

    /**
     * For a PDF from another app: its name, and adding it to My PDFs if Android allows. If it
     * doesn't, "Save to My PDFs" is offered.
     */
    private fun findNameAndKeep() {
        val job = jobRunner.start {
            val kept = try {
                documents.addOpened(uri)
            } catch (_: IOException) {
                // Not a PDF, or it can't be opened: the opening below says so.
                null
            }
            kept?.let { keptId.value = it.id }
            Kept(name = kept?.name ?: files.stateOf(uri)?.name, isInMyPdfs = kept != null)
        }
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            val kept = (end as? JobStatus.Done)?.result ?: return@launch
            _state.update {
                it.copy(name = kept.name ?: it.name, canSaveCopy = !kept.isInMyPdfs)
            }
        }
    }

    /** What [findNameAndKeep] found: the PDF's [name], and whether it is in My PDFs. */
    private data class Kept(
        val name: String?,
        val isInMyPdfs: Boolean,
    )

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
                        stopped.copy(
                            pageShapes = end.result.pageShapes,
                            isLocked = password != null,
                        )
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

    private companion object {
        /** How long to wait for My PDFs to show a saved copy: usually a few milliseconds. */
        const val LIST_WAIT_MS = 2_000L
    }
}
