package io.github.zav.pdfbanao.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
    /** True after tapping a PDF when no app can open it, until [LibraryEvent.NoteShown]. */
    val showNoAppToOpen: Boolean = false,
)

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

    /** The user tapped a PDF. [LibraryRoute] opens it; the ViewModel isn't told. */
    data class DocumentClick(
        val document: PdfDocumentInfo,
    ) : LibraryEvent

    /** No app on the phone could open the PDF. */
    data object NoAppToOpen : LibraryEvent

    /** The note has gone away. */
    data object NoteShown : LibraryEvent

    /**
     * The screen is showing (again): PDFs deleted outside the app, for example in the Files app,
     * leave the list.
     */
    data object Resumed : LibraryEvent
}

/**
 * The My PDFs list (PRD F9, task 3.1): every PDF the app knows, with search and sort. Each time
 * the screen shows, PDFs deleted outside the app leave the list quietly
 * ([DocumentRepository.refresh]).
 */
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val documents: DocumentRepository,
) : ViewModel() {
    private val choices = MutableStateFlow(Choices())

    val state: StateFlow<LibraryUiState> =
        combine(documents.observeAll(), choices) { all, choices ->
            LibraryUiState(
                documents = searchAndSort(all, choices.query, choices.sort),
                totalCount = all.size,
                isLoading = false,
                query = choices.query,
                sort = choices.sort,
                showNoAppToOpen = choices.showNoAppToOpen,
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

            LibraryEvent.NoAppToOpen -> choices.update { it.copy(showNoAppToOpen = true) }

            LibraryEvent.NoteShown -> choices.update { it.copy(showNoAppToOpen = false) }

            LibraryEvent.Resumed -> viewModelScope.launch { documents.refresh() }

            // Handled by LibraryRoute.
            LibraryEvent.BackClick, is LibraryEvent.DocumentClick -> Unit
        }
    }

    /** What the user chose on the screen. */
    private data class Choices(
        val query: String = "",
        val sort: PdfSort = PdfSort.Newest,
        val showNoAppToOpen: Boolean = false,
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
    val newestFirst = compareByDescending<PdfDocumentInfo> {
        it.createdAt
    }.thenByDescending { it.id }
    val order = when (sort) {
        PdfSort.Newest -> newestFirst

        PdfSort.Name -> compareBy(String.CASE_INSENSITIVE_ORDER, PdfDocumentInfo::name)
            .then(newestFirst)

        PdfSort.Biggest -> compareByDescending<PdfDocumentInfo> { it.sizeBytes }.then(newestFirst)
    }
    return found.sortedWith(order)
}
