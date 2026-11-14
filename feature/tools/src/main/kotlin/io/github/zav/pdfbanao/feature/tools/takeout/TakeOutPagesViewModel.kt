package io.github.zav.pdfbanao.feature.tools.takeout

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
import io.github.zav.pdfbanao.core.data.PagesToTakeOut
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.data.TakeOutPages
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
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

/** The ways "Take out pages" can make new PDFs (PRD F13). */
@Serializable
enum class TakeOutWay {
    /** The pages the user taps, as one new PDF. The way it starts. */
    ChosenPages,

    /** Every page as its own PDF. */
    EachPage,

    /** One PDF for every few pages. */
    EveryFew,
}

/** Everything the Take out pages screen shows. */
data class TakeOutUiState(
    /** The PDF to take pages out of. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    val way: TakeOutWay = TakeOutWay.ChosenPages,
    /** The tapped pages (from 0), for [TakeOutWay.ChosenPages]. */
    val chosenPages: Set<Int> = emptySet(),
    /** How many pages each new PDF has, for [TakeOutWay.EveryFew]. */
    val pagesEach: Int = DEFAULT_PAGES_EACH,
    /** True while the Options sheet (the ways) is open. */
    val showOptions: Boolean = false,
) {
    val pageCount: Int get() = document?.pageCount ?: 0

    /** What the big button makes. */
    val toTakeOut: PagesToTakeOut
        get() = when (way) {
            TakeOutWay.ChosenPages -> PagesToTakeOut.Chosen(chosenPages)
            TakeOutWay.EachPage -> PagesToTakeOut.EachPage
            TakeOutWay.EveryFew -> PagesToTakeOut.EveryFew(pagesEach)
        }

    /** How many new PDFs the big button makes. */
    val newPdfCount: Int get() = toTakeOut.parts(pageCount).size

    val canStart: Boolean get() = document != null && newPdfCount > 0

    /** The ways that make sense for this PDF: splitting needs 2 pages, every few pages 3. */
    val ways: List<TakeOutWay>
        get() = listOfNotNull(
            TakeOutWay.ChosenPages,
            TakeOutWay.EachPage.takeIf { pageCount >= 2 },
            TakeOutWay.EveryFew.takeIf { pageCount >= MIN_PAGES_FOR_EVERY_FEW },
        )

    /** The most pages each part can have: fewer than the whole PDF. */
    val mostPagesEach: Int get() = (pageCount - 1).coerceAtLeast(DEFAULT_PAGES_EACH)
}

/** Every few pages starts at 2 pages each. */
const val DEFAULT_PAGES_EACH = 2

private const val MIN_PAGES_FOR_EVERY_FEW = 3

/** Everything the user can do on the Take out pages screen. */
sealed interface TakeOutEvent {
    /** The back arrow. [TakeOutPagesRoute] goes back; the ViewModel isn't told. */
    data object BackClick : TakeOutEvent

    /** A tap on a page: chosen, or no longer chosen ([TakeOutWay.ChosenPages] only). */
    data class PageClick(
        val pageIndex: Int,
    ) : TakeOutEvent

    /** "Options" in the top bar: the ways open. */
    data object OptionsClick : TakeOutEvent

    data object OptionsDismiss : TakeOutEvent

    data class WayChange(
        val way: TakeOutWay,
    ) : TakeOutEvent

    /** − or + for "pages in each PDF". */
    data class PagesEachChange(
        val pagesEach: Int,
    ) : TakeOutEvent

    /** The big button: "Save 3 pages as a new PDF", or "Make 6 PDFs". */
    data object StartClick : TakeOutEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : TakeOutEvent
}

/** The user's choices, as Android saves them. */
@Serializable
internal data class TakeOutChoices(
    val way: TakeOutWay = TakeOutWay.ChosenPages,
    val chosenPages: Set<Int> = emptySet(),
    val pagesEach: Int = DEFAULT_PAGES_EACH,
)

/**
 * "Take out pages" (PRD F13, task 4.3): the PDF's pages as small pictures; tapping pages chooses
 * them for one new PDF. Options has the other two ways: each page as its own PDF, or one PDF for
 * every few pages. The new PDFs are made by [TakeOutPages]; the PDF itself doesn't change.
 */
@HiltViewModel(assistedFactory = TakeOutPagesViewModel.Factory::class)
class TakeOutPagesViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val takeOutPages: TakeOutPages,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private var savedChoices: TakeOutChoices by savedStateHandle.saved(key = CHOICES_KEY) {
        TakeOutChoices()
    }
    private val choices = MutableStateFlow(savedChoices)
    private val showOptions = MutableStateFlow(false)

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDFs, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<TakeOutUiState> =
        combine(documents.observeAll(), choices, showOptions) { all, choices, showOptions ->
            val document = all.firstOrNull { it.id == documentId }
            TakeOutUiState(
                document = document,
                isGone = document == null,
                way = choices.way,
                chosenPages = choices.chosenPages,
                pagesEach = choices.pagesEach,
                showOptions = showOptions,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = TakeOutUiState(),
        )

    fun onEvent(event: TakeOutEvent) {
        when (event) {
            is TakeOutEvent.PageClick -> change {
                if (it.way != TakeOutWay.ChosenPages) return@change it
                val pages = it.chosenPages
                val page = event.pageIndex
                it.copy(chosenPages = if (page in pages) pages - page else pages + page)
            }

            TakeOutEvent.OptionsClick -> showOptions.value = true

            TakeOutEvent.OptionsDismiss -> showOptions.value = false

            is TakeOutEvent.WayChange -> change { it.copy(way = event.way) }

            is TakeOutEvent.PagesEachChange -> change {
                val most = state.value.mostPagesEach
                it.copy(pagesEach = event.pagesEach.coerceIn(DEFAULT_PAGES_EACH, most))
            }

            TakeOutEvent.StartClick -> start()

            is TakeOutEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by TakeOutPagesRoute.
            TakeOutEvent.BackClick -> Unit
        }
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        if (!current.canStart) return
        val what = current.toTakeOut
        jobFlow.startSeveral { onProgress -> takeOutPages.takeOut(document, what, onProgress) }
    }

    private fun change(transform: (TakeOutChoices) -> TakeOutChoices) {
        choices.update(transform)
        savedChoices = choices.value
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): TakeOutPagesViewModel
    }

    private companion object {
        const val CHOICES_KEY = "take_out_choices"

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
