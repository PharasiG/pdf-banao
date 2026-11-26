package io.github.zav.pdfbanao.feature.tools.join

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
import io.github.zav.pdfbanao.core.data.JoinItem
import io.github.zav.pdfbanao.core.data.JoinPdfs
import io.github.zav.pdfbanao.core.data.PickedPhotoOrder
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** One thing in the Join list. */
sealed interface JoinListItem {
    /** Stays the same while it moves in the list (for dragging). */
    val key: Long

    /** A PDF from My PDFs: all its pages. */
    data class Pdf(
        override val key: Long,
        val document: PdfDocumentInfo,
    ) : JoinListItem

    /** A photo: one page. */
    data class Photo(
        override val key: Long,
        val photoUri: String,
    ) : JoinListItem
}

/** Everything the Join PDFs screen shows (PRD F12). */
data class JoinUiState(
    /** The PDFs and photos to join, in order. */
    val items: List<JoinListItem> = emptyList(),
    /** True until My PDFs has been read for the first time. */
    val isLoading: Boolean = true,
) {
    /** True once there are 2 or more things to join. */
    val canJoin: Boolean get() = items.size >= FEWEST_TO_JOIN

    /** How many pages the joined PDF will have. */
    val pageCount: Int
        get() = items.sumOf {
            when (it) {
                is JoinListItem.Pdf -> it.document.pageCount
                is JoinListItem.Photo -> 1
            }
        }
}

/** The fewest PDFs and photos Join can join. */
const val FEWEST_TO_JOIN = 2

/** Everything the user can do on the Join PDFs screen. */
sealed interface JoinEvent {
    /** The back arrow. [JoinRoute] goes back; the ViewModel isn't told. */
    data object BackClick : JoinEvent

    /** A dragged item was dropped on another one's place. */
    data class Move(
        val fromKey: Long,
        val toKey: Long,
    ) : JoinEvent

    /** "Move up" in an item's menu. */
    data class MoveUp(
        val key: Long,
    ) : JoinEvent

    /** "Move down" in an item's menu. */
    data class MoveDown(
        val key: Long,
    ) : JoinEvent

    /** "Remove" in an item's menu: it leaves the list (the PDF or photo itself stays). */
    data class Remove(
        val key: Long,
    ) : JoinEvent

    /** "Add PDFs". [JoinRoute] opens the "pick your PDF" step; the ViewModel isn't told. */
    data object AddPdfsClick : JoinEvent

    /** The PDFs picked after "Add PDFs", by their ids in My PDFs: added at the end. */
    data class PdfsAdd(
        val documentIds: List<Long>,
    ) : JoinEvent

    /** "Add photos". [JoinRoute] opens the photo picker; the ViewModel isn't told. */
    data object AddPhotosClick : JoinEvent

    /**
     * The photos picked after "Add photos": added at the end, one page each. On phones with
     * Android's older file picker, in the order they were taken (question 11).
     */
    data class PhotosPick(
        val photoUris: List<String>,
    ) : JoinEvent

    /** The big "Join PDFs" button. */
    data object JoinClick : JoinEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : JoinEvent
}

/** One thing in the list as Android saves it: a PDF's id in My PDFs, or a photo's address. */
@Serializable
internal data class JoinEntry(
    val key: Long,
    val documentId: Long? = null,
    val photoUri: String? = null,
)

/**
 * "Join PDFs" (PRD F12, task 4.2): the picked PDFs in a list the user can reorder (drag, or Move
 * up / down), shorten (Remove) and add to (more PDFs, or photos as pages), then one new PDF with
 * them all ([JoinPdfs]). The list is saved in [savedStateHandle], so it comes back after Android
 * closes the app in the background.
 */
@HiltViewModel(assistedFactory = JoinViewModel.Factory::class)
class JoinViewModel @AssistedInject constructor(
    @Assisted documentIds: List<Long>,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val joinPdfs: JoinPdfs,
    private val photoOrder: PickedPhotoOrder,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    /** The list as Android saves it. Kept the same as [entries]. */
    private var savedEntries: List<JoinEntry> by savedStateHandle.saved(key = ENTRIES_KEY) {
        documentIds.mapIndexed { index, id -> JoinEntry(key = index.toLong(), documentId = id) }
    }
    private val entries = MutableStateFlow(savedEntries)

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The joining work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<JoinUiState> =
        combine(documents.observeAll(), entries) { all, entries ->
            val byId = all.associateBy { it.id }
            // A PDF deleted outside the app meanwhile just leaves the list.
            JoinUiState(items = entries.mapNotNull { it.toItem(byId) }, isLoading = false)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = JoinUiState(),
        )

    fun onEvent(event: JoinEvent) {
        when (event) {
            is JoinEvent.Move -> move(event.fromKey, event.toKey)

            is JoinEvent.MoveUp -> moveNextTo(event.key, step = -1)

            is JoinEvent.MoveDown -> moveNextTo(event.key, step = 1)

            is JoinEvent.Remove -> change { list -> list.filter { it.key != event.key } }

            is JoinEvent.PdfsAdd -> add(
                event.documentIds.map {
                    JoinEntry(key = 0, documentId = it)
                },
            )

            // At once when the picker kept the tap order; after sorting them otherwise.
            is JoinEvent.PhotosPick -> viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                add(
                    photoOrder.inPageOrder(event.photoUris).map {
                        JoinEntry(key = 0, photoUri = it)
                    },
                )
            }

            JoinEvent.JoinClick -> join()

            is JoinEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by JoinRoute.
            JoinEvent.BackClick, JoinEvent.AddPdfsClick, JoinEvent.AddPhotosClick -> Unit
        }
    }

    private fun join() {
        val items = state.value.items
        if (items.size < FEWEST_TO_JOIN) return
        val toJoin = items.map {
            when (it) {
                is JoinListItem.Pdf -> JoinItem.Pdf(it.document)
                is JoinListItem.Photo -> JoinItem.Photo(PageSource(it.photoUri))
            }
        }
        jobFlow.start { onProgress -> joinPdfs.join(toJoin, onProgress) }
    }

    private fun change(transform: (List<JoinEntry>) -> List<JoinEntry>) {
        val changed = transform(entries.value)
        entries.value = changed
        savedEntries = changed
    }

    /** Adds [new] at the end, each with its own key. */
    private fun add(new: List<JoinEntry>) = change { list ->
        val firstKey = (list.maxOfOrNull { it.key } ?: -1) + 1
        list + new.mapIndexed { index, entry -> entry.copy(key = firstKey + index) }
    }

    private fun move(
        fromKey: Long,
        toKey: Long,
    ) = change { list ->
        val from = list.indexOfFirst { it.key == fromKey }
        val to = list.indexOfFirst { it.key == toKey }
        if (from < 0 || to < 0) list else list.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** Moves the item with [key] to the place of the shown item [step] before or after it. */
    private fun moveNextTo(
        key: Long,
        step: Int,
    ) {
        val shown = state.value.items
        val index = shown.indexOfFirst { it.key == key }
        val neighbour = shown.getOrNull(index + step) ?: return
        if (index >= 0) move(key, neighbour.key)
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentIds: List<Long>): JoinViewModel
    }

    private companion object {
        const val ENTRIES_KEY = "join_entries"

        /** Keeps the list while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}

private fun JoinEntry.toItem(documents: Map<Long, PdfDocumentInfo>): JoinListItem? {
    val document = documentId?.let(documents::get)
    return when {
        document != null -> JoinListItem.Pdf(key, document)
        photoUri != null -> JoinListItem.Photo(key, photoUri)
        else -> null
    }
}
