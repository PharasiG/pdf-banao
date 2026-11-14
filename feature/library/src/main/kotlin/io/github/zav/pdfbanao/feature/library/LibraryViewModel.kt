package io.github.zav.pdfbanao.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.JobStatus
import io.github.zav.pdfbanao.core.data.PdfNames
import io.github.zav.pdfbanao.core.data.SaveAs
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The orders the My PDFs list can be in (PRD F9: by date, name or size). */
enum class PdfSort {
    /** The newest PDF at the top. The order until the user picks another. */
    Newest,

    /** A to Z, without caring about capital letters. */
    Name,

    /** The biggest file at the top. */
    Biggest,
}

/** The short notes My PDFs can show at the bottom. */
sealed interface LibraryNote {
    /** "Save as" has finished. */
    data object CopySaved : LibraryNote

    /** "Delete" has finished: [count] PDFs are gone. */
    data class Deleted(
        val count: Int,
    ) : LibraryNote

    /** "Remove from list" has finished: [count] PDFs opened from elsewhere left the list. */
    data class Removed(
        val count: Int,
    ) : LibraryNote
}

/** Everything the My PDFs screen shows (PRD F9). */
data class LibraryUiState(
    /** The PDFs to show: the ones whose name has [query], in [sort] order. */
    val documents: List<PdfDocumentInfo> = emptyList(),
    /** How many PDFs there are in all, before searching. */
    val totalCount: Int = 0,
    /** True until the list has been read for the first time. */
    val isLoading: Boolean = true,
    /** What is in the search box. */
    val query: String = "",
    val sort: PdfSort = PdfSort.Newest,
    /** The PDFs chosen after a long press (to share or delete them together). */
    val selectedIds: Set<Long> = emptySet(),
    /** The PDF whose "Change name" dialog is open. */
    val renaming: PdfDocumentInfo? = null,
    /** The PDFs "Delete …?" is asking about. Empty while the question isn't open. */
    val deleting: List<PdfDocumentInfo> = emptyList(),
    /** The PDF whose details are open. */
    val details: PdfDocumentInfo? = null,
    /** True while "Save as" copies a PDF. */
    val isSavingCopy: Boolean = false,
    /**
     * A PDF to show in the viewer now: the one just picked with "Open a PDF", once it is in the
     * list. Until [LibraryEvent.OpenNowDone].
     */
    val openNow: PdfDocumentInfo? = null,
    /** A short note to show, until [LibraryEvent.NoteShown]. */
    val note: LibraryNote? = null,
    /** A problem to tell the user about, until [LibraryEvent.ErrorShown]. */
    val error: AppError? = null,
) {
    /** True while PDFs are being chosen: tapping a PDF chooses it instead of opening it. */
    val isSelecting: Boolean get() = selectedIds.isNotEmpty()
}

/** Everything the user can do on the My PDFs screen. */
sealed interface LibraryEvent {
    /** The back arrow. [LibraryRoute] goes back; the ViewModel isn't told. */
    data object BackClick : LibraryEvent

    /** The user typed in (or cleared) the search box. */
    data class QueryChange(
        val query: String,
    ) : LibraryEvent

    data class SortChange(
        val sort: PdfSort,
    ) : LibraryEvent

    /**
     * A tap on a PDF, or Open in its menu. [LibraryRoute] opens it in the viewer; the ViewModel
     * isn't told.
     */
    data class OpenClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** A long press on a PDF: it is chosen (or no longer chosen). */
    data class LongClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** A tap on a PDF while choosing: it is chosen, or no longer chosen. */
    data class SelectionToggle(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** ✕ or Back while choosing: stop choosing. */
    data object SelectionClear : LibraryEvent

    /** Share in a PDF's menu. [LibraryRoute] opens Android's share menu. */
    data class ShareClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** Share at the bottom while choosing. [LibraryRoute] shares the chosen PDFs. */
    data object SelectionShareClick : LibraryEvent

    /** "Change name" in a PDF's menu: its dialog opens. */
    data class ChangeNameClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** Save in the "Change name" dialog, with the text in the box. */
    data class ChangeNameConfirm(
        val name: String,
    ) : LibraryEvent

    data object ChangeNameDismiss : LibraryEvent

    /** "Save as" in a PDF's menu. [LibraryRoute] also opens Android's "save to" screen. */
    data class SaveAsClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** The user picked where to save the copy, and Android made this empty file there. */
    data class SaveAsPick(
        val uri: String,
    ) : LibraryEvent

    /** Details in a PDF's menu. */
    data class DetailsClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    data object DetailsDismiss : LibraryEvent

    /**
     * "Open a PDF" at the bottom. [LibraryRoute] opens Android's "open" screen, to pick a PDF on the
     * phone; the ViewModel isn't told.
     */
    data object OpenAPdfClick : LibraryEvent

    /** The user picked this PDF in Android's "open" screen: it is added to the list and opened. */
    data class PdfPick(
        val uri: String,
    ) : LibraryEvent

    /** [LibraryUiState.openNow] has been opened. */
    data object OpenNowDone : LibraryEvent

    /**
     * Delete in a PDF's menu ("Remove from list" for a PDF opened from elsewhere): "Delete this
     * PDF?" opens.
     */
    data class DeleteClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** Delete at the bottom while choosing: "Delete 3 PDFs?" opens. */
    data object SelectionDeleteClick : LibraryEvent

    /** Delete in the question. */
    data object DeleteConfirm : LibraryEvent

    /** Cancel (or Back) in the question. */
    data object DeleteDismiss : LibraryEvent

    /** The note has gone away. */
    data object NoteShown : LibraryEvent

    /** The problem message has gone away. */
    data object ErrorShown : LibraryEvent

    /**
     * The screen is showing (again): PDFs deleted outside the app, for example in the Files app,
     * leave the list.
     */
    data object Resumed : LibraryEvent
}

/**
 * The My PDFs list (PRD F9): every PDF the app knows, with search and sort (task 3.1), and what
 * can be done with them (task 3.2): change name, save as, details and delete for one PDF, and
 * share or delete for several chosen with a long press. "Open a PDF" adds a PDF from elsewhere on
 * the phone and opens it (task 3.4); deleting such a PDF only takes it off the list. Opening goes to the viewer and sharing to
 * other apps ([LibraryRoute]). Each time the screen shows, PDFs deleted outside the app leave the list
 * quietly ([DocumentRepository.refresh]). File work runs with [JobRunner].
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val documents: DocumentRepository,
    private val jobRunner: JobRunner,
    private val saveAs: SaveAs,
) : ViewModel() {
    private val choices = MutableStateFlow(Choices())

    /** The PDF "Save as" copies, while Android's "save to" screen is open. */
    private var saveAsFrom: PdfDocumentInfo? = null

    /** True while a PDF picked with "Open a PDF" is being added to the list. */
    private var isAddingPicked = false

    val state: StateFlow<LibraryUiState> =
        combine(documents.observeAll(), choices) { all, choices ->
            val ids = all.mapTo(HashSet()) { it.id }
            LibraryUiState(
                documents = searchAndSort(all, choices.query, choices.sort),
                totalCount = all.size,
                isLoading = false,
                query = choices.query,
                sort = choices.sort,
                // PDFs that left the list (deleted outside the app) are no longer chosen.
                selectedIds = choices.selectedIds intersect ids,
                renaming = choices.renaming,
                deleting = choices.deleting,
                details = choices.details,
                isSavingCopy = choices.isSavingCopy,
                openNow = choices.openNow,
                note = choices.note,
                error = choices.error,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = LibraryUiState(),
        )

    fun onEvent(event: LibraryEvent) {
        when (event) {
            is LibraryEvent.QueryChange -> choices.update { it.copy(query = event.query) }

            is LibraryEvent.SortChange -> choices.update { it.copy(sort = event.sort) }

            is LibraryEvent.LongClick, is LibraryEvent.SelectionToggle,
            LibraryEvent.SelectionClear, LibraryEvent.SelectionDeleteClick,
            -> onSelectionEvent(event)

            is LibraryEvent.ChangeNameClick, is LibraryEvent.ChangeNameConfirm,
            LibraryEvent.ChangeNameDismiss, is LibraryEvent.SaveAsClick,
            is LibraryEvent.SaveAsPick, is LibraryEvent.DetailsClick, LibraryEvent.DetailsDismiss,
            is LibraryEvent.DeleteClick, LibraryEvent.DeleteConfirm, LibraryEvent.DeleteDismiss,
            -> onFileEvent(event)

            LibraryEvent.NoteShown -> choices.update { it.copy(note = null) }

            LibraryEvent.ErrorShown -> choices.update { it.copy(error = null) }

            is LibraryEvent.PdfPick -> addPicked(event.uri)

            LibraryEvent.OpenNowDone -> choices.update { it.copy(openNow = null) }

            LibraryEvent.Resumed -> viewModelScope.launch { documents.refresh() }

            // Handled by LibraryRoute.
            LibraryEvent.BackClick, is LibraryEvent.OpenClick, is LibraryEvent.ShareClick,
            LibraryEvent.SelectionShareClick, LibraryEvent.OpenAPdfClick,
            -> Unit
        }
    }

    /** Choosing several PDFs with a long press, and deleting the chosen ones. */
    private fun onSelectionEvent(event: LibraryEvent) {
        when (event) {
            is LibraryEvent.LongClick -> toggle(event.document)

            is LibraryEvent.SelectionToggle -> toggle(event.document)

            LibraryEvent.SelectionClear -> choices.update { it.copy(selectedIds = emptySet()) }

            LibraryEvent.SelectionDeleteClick -> {
                val chosen = state.value.run { documents.filter { it.id in selectedIds } }
                if (chosen.isNotEmpty()) choices.update { it.copy(deleting = chosen) }
            }

            else -> Unit
        }
    }

    private fun toggle(document: PdfDocumentInfo) = choices.update {
        val chosen = it.selectedIds
        val id = document.id
        it.copy(selectedIds = if (id in chosen) chosen - id else chosen + id)
    }

    /** Change name, Save as, Details and Delete. */
    private fun onFileEvent(event: LibraryEvent) {
        when (event) {
            is LibraryEvent.ChangeNameClick -> choices.update { it.copy(renaming = event.document) }

            is LibraryEvent.ChangeNameConfirm -> changeName(event.name)

            LibraryEvent.ChangeNameDismiss -> choices.update { it.copy(renaming = null) }

            is LibraryEvent.SaveAsClick -> saveAsFrom = event.document

            is LibraryEvent.SaveAsPick -> saveCopy(event.uri)

            is LibraryEvent.DetailsClick -> choices.update { it.copy(details = event.document) }

            LibraryEvent.DetailsDismiss -> choices.update { it.copy(details = null) }

            is LibraryEvent.DeleteClick ->
                choices.update { it.copy(deleting = listOf(event.document)) }

            LibraryEvent.DeleteConfirm -> deleteChosen()

            LibraryEvent.DeleteDismiss -> choices.update { it.copy(deleting = emptyList()) }

            else -> Unit
        }
    }

    private fun changeName(typedName: String) {
        val document = choices.value.renaming ?: return
        choices.update { it.copy(renaming = null) }
        // Nothing left after removing the characters files can't have ("???"): keep the old name.
        if (PdfNames.clean(typedName).isEmpty()) return
        runJob(work = { documents.rename(document.id, typedName) }, onDone = {})
    }

    private fun saveCopy(toUri: String) {
        val document = saveAsFrom ?: return
        saveAsFrom = null
        if (choices.value.isSavingCopy) return
        choices.update { it.copy(isSavingCopy = true) }
        runJob(
            work = { saveAs.copy(fromUri = document.uri, toUri = toUri) },
            onDone = { choices.update { it.copy(note = LibraryNote.CopySaved) } },
            onEnd = { choices.update { it.copy(isSavingCopy = false) } },
        )
    }

    private fun deleteChosen() {
        val deleting = choices.value.deleting
        if (deleting.isEmpty()) return
        val ids = deleting.map { it.id }
        choices.update {
            it.copy(deleting = emptyList(), selectedIds = it.selectedIds - ids.toSet())
        }
        // PDFs opened from elsewhere only leave the list (their files stay): "removed", not "deleted".
        val note = if (deleting.all { it.isImported }) {
            LibraryNote.Removed(ids.size)
        } else {
            LibraryNote.Deleted(ids.size)
        }
        runJob(
            work = { documents.delete(ids) },
            onDone = { choices.update { it.copy(note = note) } },
        )
    }

    /** "Open a PDF": adds the picked PDF to the list (once), then opens it. */
    private fun addPicked(uri: String) {
        if (isAddingPicked) return
        isAddingPicked = true
        runJob(
            work = { documents.addOpened(uri) },
            onDone = { added ->
                choices.update {
                    // Null: Android didn't let the app keep the PDF, so it can't be opened later.
                    if (added ==
                        null
                    ) {
                        it.copy(error = AppError.FileNotFound)
                    } else {
                        it.copy(openNow = added)
                    }
                }
            },
            onEnd = { isAddingPicked = false },
        )
    }

    /**
     * Runs [work] with [JobRunner], then [onDone] if it worked or the problem's message if not,
     * and [onEnd] either way.
     */
    private fun <T> runJob(
        work: suspend () -> T,
        onDone: (T) -> Unit,
        onEnd: () -> Unit = {},
    ) {
        val job = jobRunner.start { work() }
        viewModelScope.launch {
            when (val end = job.status.first { it !is JobStatus.Running }) {
                is JobStatus.Done -> onDone(end.result)
                is JobStatus.Failed -> choices.update { it.copy(error = end.error) }
                else -> Unit
            }
            onEnd()
        }
    }

    /** What the user chose on the screen. */
    private data class Choices(
        val query: String = "",
        val sort: PdfSort = PdfSort.Newest,
        val selectedIds: Set<Long> = emptySet(),
        val renaming: PdfDocumentInfo? = null,
        val deleting: List<PdfDocumentInfo> = emptyList(),
        val details: PdfDocumentInfo? = null,
        val isSavingCopy: Boolean = false,
        val openNow: PdfDocumentInfo? = null,
        val note: LibraryNote? = null,
        val error: AppError? = null,
    )

    private companion object {
        /** Keeps the list while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}

/**
 * The PDFs whose name has [query] (any capitals, spaces around it ignored), in [sort] order. The
 * newest one comes first among equal names or sizes.
 */
internal fun searchAndSort(
    documents: List<PdfDocumentInfo>,
    query: String,
    sort: PdfSort,
): List<PdfDocumentInfo> {
    val words = query.trim()
    val found = if (words.isEmpty()) {
        documents
    } else {
        documents.filter { it.name.contains(words, ignoreCase = true) }
    }
    val newestFirst = compareByDescending<PdfDocumentInfo> { it.createdAt }
        .thenByDescending { it.id }
    val order = when (sort) {
        PdfSort.Newest -> newestFirst

        PdfSort.Name -> compareBy(String.CASE_INSENSITIVE_ORDER, PdfDocumentInfo::name)
            .then(newestFirst)

        PdfSort.Biggest -> compareByDescending<PdfDocumentInfo> { it.sizeBytes }.then(newestFirst)
    }
    return found.sortedWith(order)
}
