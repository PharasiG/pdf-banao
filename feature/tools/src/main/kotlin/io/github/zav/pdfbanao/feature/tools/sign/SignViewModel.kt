package io.github.zav.pdfbanao.feature.tools.sign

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
import io.github.zav.pdfbanao.core.data.SavedSignature
import io.github.zav.pdfbanao.core.data.SignPdf
import io.github.zav.pdfbanao.core.data.SignatureStore
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SignatureStroke
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** Where the signature is: its middle, and its width, as fractions of the page as seen. */
@Serializable
data class SignaturePosition(
    val pageIndex: Int = 0,
    val centerX: Float = DEFAULT_CENTER_X,
    val centerY: Float = DEFAULT_CENTER_Y,
    val width: Float = DEFAULT_WIDTH,
)

/** Everything the Sign a PDF screen shows. */
data class SignUiState(
    /** The PDF to sign. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** The user's signature, or null before one is drawn. */
    val signature: SavedSignature? = null,
    val position: SignaturePosition = SignaturePosition(),
    /** The shown page's width ÷ height, once its picture is drawn. */
    val pageRatio: Float? = null,
    /** True while the drawing pad is open. */
    val showPad: Boolean = false,
) {
    val pageCount: Int get() = document?.pageCount ?: 0

    /** Where the signature goes on the page, keeping its shape and staying inside the page. */
    val place: PagePlace?
        get() {
            val signature = signature ?: return null
            val ratio = pageRatio ?: return null
            val width = position.width
            val height = (width * signature.heightPx / signature.widthPx * ratio)
                .coerceAtMost(MAX_HEIGHT)
            val left = (position.centerX - width / 2f).coerceIn(0f, 1f - width)
            val top = (position.centerY - height / 2f).coerceIn(0f, 1f - height)
            return PagePlace(left, top, width, height)
        }

    val canStart: Boolean get() = document != null && place != null
}

/** At the bottom right, where most forms are signed. */
private const val DEFAULT_CENTER_X = 0.72f
private const val DEFAULT_CENTER_Y = 0.85f

/** A third of the page wide, like a signature on paper. */
private const val DEFAULT_WIDTH = 0.33f
private const val MIN_WIDTH = 0.08f
private const val MAX_WIDTH = 0.9f
private const val MAX_HEIGHT = 0.9f

/** Each tap on Bigger or Smaller: a quarter bigger, or a fifth smaller. */
private const val GROW = 1.25f
private const val SHRINK = 0.8f

/** Everything the user can do on the Sign a PDF screen. */
sealed interface SignEvent {
    /** The back arrow. [SignRoute] goes back; the ViewModel isn't told. */
    data object BackClick : SignEvent

    /** The page's picture is drawn: its width ÷ height. */
    data class PageRatioKnown(
        val ratio: Float,
    ) : SignEvent

    data object PreviousPageClick : SignEvent

    data object NextPageClick : SignEvent

    /** A tap on the page: the signature's middle goes there (fractions of the page). */
    data class PlaceAt(
        val x: Float,
        val y: Float,
    ) : SignEvent

    /** The signature dragged by this much (fractions of the page). */
    data class MoveBy(
        val dx: Float,
        val dy: Float,
    ) : SignEvent

    data object BiggerClick : SignEvent

    data object SmallerClick : SignEvent

    /** "Draw again": the drawing pad opens. */
    data object DrawClick : SignEvent

    /** "Use this signature" on the pad, with what was drawn. */
    data class PadDone(
        val strokes: List<SignatureStroke>,
        val inkWidth: Float,
    ) : SignEvent

    /** ✕ on the pad. Without a signature, [SignRoute] goes back: there is nothing to sign with. */
    data object PadDismiss : SignEvent

    /** The big button: "Save signed PDF". */
    data object StartClick : SignEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : SignEvent
}

/**
 * "Sign a PDF" (task 5b.7, PRD F20): the user's signature, drawn once and kept on the phone
 * ([SignatureStore]), put where they tap on a page; [SignPdf] saves a new PDF with it. The PDF
 * itself doesn't change.
 */
@HiltViewModel(assistedFactory = SignViewModel.Factory::class)
class SignViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val signatures: SignatureStore,
    private val signPdf: SignPdf,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private var savedPosition: SignaturePosition by savedStateHandle.saved(key = POSITION_KEY) {
        SignaturePosition()
    }
    private val position = MutableStateFlow(savedPosition)
    private val pageRatio = MutableStateFlow<Float?>(null)

    /** Opens by itself when there is no signature yet. */
    private val showPad = MutableStateFlow(signatures.signature.value == null)

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    val state: StateFlow<SignUiState> = combine(
        documents.observeAll(),
        signatures.signature,
        position,
        pageRatio,
        showPad,
    ) { all, signature, position, ratio, showPad ->
        val document = all.firstOrNull { it.id == documentId }
        SignUiState(
            document = document,
            isGone = document == null,
            signature = signature,
            position = position,
            pageRatio = ratio,
            showPad = showPad,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
        initialValue = SignUiState(
            signature = signatures.signature.value,
            showPad = showPad.value,
        ),
    )

    fun onEvent(event: SignEvent) {
        when (event) {
            is SignEvent.PageRatioKnown -> pageRatio.value = event.ratio

            SignEvent.PreviousPageClick -> turnPage(-1)

            SignEvent.NextPageClick -> turnPage(1)

            is SignEvent.PlaceAt -> move { it.copy(centerX = event.x, centerY = event.y) }

            is SignEvent.MoveBy ->
                move { it.copy(centerX = it.centerX + event.dx, centerY = it.centerY + event.dy) }

            SignEvent.BiggerClick ->
                move { it.copy(width = (it.width * GROW).coerceAtMost(MAX_WIDTH)) }

            SignEvent.SmallerClick ->
                move { it.copy(width = (it.width * SHRINK).coerceAtLeast(MIN_WIDTH)) }

            SignEvent.DrawClick -> showPad.value = true

            is SignEvent.PadDone -> {
                showPad.value = false
                if (event.strokes.isNotEmpty()) {
                    viewModelScope.launch { signatures.save(event.strokes, event.inkWidth) }
                }
            }

            SignEvent.PadDismiss -> showPad.value = false

            SignEvent.StartClick -> start()

            is SignEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by SignRoute.
            SignEvent.BackClick -> Unit
        }
    }

    private fun turnPage(by: Int) {
        val last = state.value.pageCount - 1
        if (last < 0) return
        // The next page may have another shape: it is known again once its picture is drawn.
        pageRatio.value = null
        move { it.copy(pageIndex = (it.pageIndex + by).coerceIn(0, last)) }
    }

    /** Changes the position, keeping the signature's middle on the page. */
    private fun move(change: (SignaturePosition) -> SignaturePosition) {
        position.update { old ->
            val new = change(old)
            new.copy(centerX = new.centerX.coerceIn(0f, 1f), centerY = new.centerY.coerceIn(0f, 1f))
        }
        savedPosition = position.value
    }

    private fun start() {
        val current = state.value
        val document = current.document ?: return
        val place = current.place ?: return
        val pageIndex = current.position.pageIndex
        jobFlow.start { onProgress -> signPdf.sign(document, pageIndex, place, onProgress) }
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): SignViewModel
    }

    private companion object {
        const val POSITION_KEY = "signature_position"

        /** Keeps the screen's state while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
