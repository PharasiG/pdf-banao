package io.github.zav.pdfbanao.feature.tools.pick

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.PdfTool
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the "pick your PDF" step of a tool shows (PRD §5). */
data class PickPdfsUiState(
    val tool: PdfTool,
    /** True when more PDFs are picked for a tool already open (Join's "Add PDFs"): 1 is enough. */
    val isAdding: Boolean = false,
    /** The PDFs in My PDFs, newest first. Remove password shows only the locked ones. */
    val documents: List<PdfDocumentInfo> = emptyList(),
    /** True until My PDFs has been read for the first time. */
    val isLoading: Boolean = true,
    /** For a tool that uses several PDFs: the ones chosen so far, in the order they were tapped. */
    val selectedIds: List<Long> = emptyList(),
    /** True while a PDF picked on the phone is being added to My PDFs. */
    val isAddingFromPhone: Boolean = false,
    /**
     * The picked PDFs, in order: the screen goes on to the tool with them, then
     * [PickPdfsEvent.PickedHandled].
     */
    val picked: List<PdfDocumentInfo>? = null,
    /**
     * A PDF the tool can't use was picked ([PdfTool.canUse]): a note says why
     * ([PdfTool.refusedNote]), like "“Bank.pdf” is locked. First remove its password…".
     */
    val refusedPdf: PdfDocumentInfo? = null,
    /** A problem to tell the user about, until [PickPdfsEvent.ErrorShown]. */
    val error: AppError? = null,
) {
    /** How many PDFs must be chosen before Next works (several-PDF tools). */
    val fewestPdfs: Int get() = if (isAdding) 1 else tool.minPdfs

    /** True once enough PDFs are chosen for Next (several-PDF tools). */
    val canGoOn: Boolean get() = selectedIds.size >= fewestPdfs
}

/** Everything the user can do on the "pick your PDF" step. */
sealed interface PickPdfsEvent {
    /** The back arrow. [PickPdfsRoute] goes back; the ViewModel isn't told. */
    data object BackClick : PickPdfsEvent

    /** A tap on a PDF: picked (one-PDF tools), or chosen or no longer chosen (several-PDF tools). */
    data class PdfClick(
        val document: PdfDocumentInfo,
    ) : PickPdfsEvent

    /** "Pick from your phone". [PickPdfsRoute] opens Android's "open" screen; the ViewModel isn't told. */
    data object FromPhoneClick : PickPdfsEvent

    /** The user picked this PDF in Android's "open" screen. It is added to My PDFs and chosen. */
    data class FromPhonePick(
        val uri: String,
    ) : PickPdfsEvent

    /** Next, under the list (several-PDF tools). */
    data object NextClick : PickPdfsEvent

    /** The screen has gone on to the tool with [PickPdfsUiState.picked]. */
    data object PickedHandled : PickPdfsEvent

    data object RefusedNoteShown : PickPdfsEvent

    data object ErrorShown : PickPdfsEvent

    /** The screen shows (again): PDFs deleted outside the app leave the list. */
    data object Resumed : PickPdfsEvent
}

/**
 * The first step of every tool (PRD §5): pick the PDF to work on, or for Join several, from My
 * PDFs or from anywhere on the phone ("Pick from your phone", which also adds it to My PDFs like
 * "Open a PDF" does, task 3.4). A locked PDF can only be picked by the tool that removes passwords,
 * and that tool picks only locked PDFs ([PdfTool.canUse]).
 */
@HiltViewModel(assistedFactory = PickPdfsViewModel.Factory::class)
class PickPdfsViewModel @AssistedInject constructor(
    @Assisted private val tool: PdfTool,
    @Assisted private val isAdding: Boolean,
    private val documents: DocumentRepository,
    private val jobRunner: JobRunner,
) : ViewModel() {
    private val choices = MutableStateFlow(Choices())

    val state: StateFlow<PickPdfsUiState> =
        combine(documents.observeAll(), choices) { all, choices ->
            val ids = all.mapTo(HashSet()) { it.id }
            PickPdfsUiState(
                tool = tool,
                isAdding = isAdding,
                documents = if (tool.usesLockedPdfs) all.filter { it.isLocked } else all,
                isLoading = false,
                // PDFs that left the list (deleted outside the app) are no longer chosen.
                selectedIds = choices.selectedIds.filter { it in ids },
                isAddingFromPhone = choices.isAddingFromPhone,
                picked = choices.picked,
                refusedPdf = choices.refusedPdf,
                error = choices.error,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = PickPdfsUiState(tool = tool, isAdding = isAdding),
        )

    fun onEvent(event: PickPdfsEvent) {
        when (event) {
            is PickPdfsEvent.PdfClick -> choose(event.document, isFromPhone = false)

            is PickPdfsEvent.FromPhonePick -> addFromPhone(event.uri)

            PickPdfsEvent.NextClick -> {
                val byId = state.value.documents.associateBy { it.id }
                // From the choices themselves: the state may not show the latest tap yet.
                val chosen = choices.value.selectedIds.mapNotNull(byId::get)
                val fewest = if (isAdding) 1 else tool.minPdfs
                if (chosen.size >= fewest) choices.update { it.copy(picked = chosen) }
            }

            PickPdfsEvent.PickedHandled -> choices.update { it.copy(picked = null) }

            PickPdfsEvent.RefusedNoteShown -> choices.update { it.copy(refusedPdf = null) }

            PickPdfsEvent.ErrorShown -> choices.update { it.copy(error = null) }

            PickPdfsEvent.Resumed -> viewModelScope.launch { documents.refresh() }

            // Handled by PickPdfsRoute.
            PickPdfsEvent.BackClick, PickPdfsEvent.FromPhoneClick -> Unit
        }
    }

    /**
     * A one-PDF tool goes on with [document]. A several-PDF tool chooses it, or un-chooses it if it
     * was tapped again ([isFromPhone]: picked again on the phone, it stays chosen).
     */
    private fun choose(
        document: PdfDocumentInfo,
        isFromPhone: Boolean,
    ) {
        if (!tool.canUse(document)) {
            choices.update { it.copy(refusedPdf = document) }
            return
        }
        if (!tool.picksMany) {
            choices.update { it.copy(picked = listOf(document)) }
            return
        }
        choices.update {
            val chosen = it.selectedIds
            val id = document.id
            val next = when {
                id !in chosen -> chosen + id
                isFromPhone -> chosen
                else -> chosen - id
            }
            it.copy(selectedIds = next)
        }
    }

    private fun addFromPhone(uri: String) {
        if (choices.value.isAddingFromPhone) return
        choices.update { it.copy(isAddingFromPhone = true) }
        val job = jobRunner.start { documents.addOpened(uri) }
        viewModelScope.launch {
            val end = job.status.first { it !is JobStatus.Running }
            choices.update { it.copy(isAddingFromPhone = false) }
            when (end) {
                is JobStatus.Done -> {
                    val added = end.result
                    if (added == null) {
                        // Android didn't let the app keep the PDF, so a tool couldn't open it.
                        choices.update { it.copy(error = AppError.FileNotFound) }
                    } else {
                        choose(added, isFromPhone = true)
                    }
                }

                is JobStatus.Failed -> choices.update { it.copy(error = end.error) }

                else -> Unit
            }
        }
    }

    /** What the user chose on the screen. */
    private data class Choices(
        val selectedIds: List<Long> = emptyList(),
        val isAddingFromPhone: Boolean = false,
        val picked: List<PdfDocumentInfo>? = null,
        val refusedPdf: PdfDocumentInfo? = null,
        val error: AppError? = null,
    )

    @AssistedFactory
    interface Factory {
        fun create(
            tool: PdfTool,
            isAdding: Boolean,
        ): PickPdfsViewModel
    }

    private companion object {
        /** Keeps the list while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
