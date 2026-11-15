package io.github.zav.pdfbanao.feature.tools.smaller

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
import io.github.zav.pdfbanao.core.data.MakePdfSmaller
import io.github.zav.pdfbanao.core.data.SmallerPdf
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SmallerChoice
import io.github.zav.pdfbanao.core.model.SmallerLevel
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import kotlin.concurrent.Volatile
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.Serializable

/**
 * The choices on the Make PDF smaller screen, in the order they are shown (PRD F11): three levels,
 * then the size limits. [underBytes] is a size limit's size (1 KB = 1000 bytes, decision 011).
 */
@Serializable
enum class SmallerOption(
    val underBytes: Long? = null,
) {
    Less,
    Medium,
    Much,
    Under100Kb(underBytes = 100_000),
    Under200Kb(underBytes = 200_000),
    Under500Kb(underBytes = 500_000),
    Under1Mb(underBytes = 1_000_000),

    /** The user types the size. */
    OtherSize,
}

/** The unit of a typed size: kB or MB. */
@Serializable
enum class SizeUnit(
    val bytes: Long,
) {
    Kb(bytes = 1_000),
    Mb(bytes = 1_000_000),
}

/** What the user chose, as Android saves it with the screen. */
@Serializable
private data class SmallerForm(
    val option: SmallerOption = SmallerOption.Medium,
    val otherSize: String = "",
    val otherUnit: SizeUnit = SizeUnit.Kb,
)

/** Everything the Make PDF smaller screen shows (PRD F11). */
data class MakeSmallerUiState(
    /** The PDF to make smaller. Null while it is read from My PDFs. */
    val document: PdfDocumentInfo? = null,
    /** True if the PDF left My PDFs (deleted outside the app): the screen goes back. */
    val isGone: Boolean = false,
    /** The chosen option. Medium at first: clearly smaller, and still good to read and print. */
    val option: SmallerOption = SmallerOption.Medium,
    /** The size typed for [SmallerOption.OtherSize], like "300". */
    val otherSize: String = "",
    val otherUnit: SizeUnit = SizeUnit.Kb,
) {
    /** The chosen size limit in bytes; null for a level, or while no size is typed. */
    val targetBytes: Long?
        get() = option.underBytes ?: if (option == SmallerOption.OtherSize) typedBytes() else null

    /** True while "Other size" is chosen and no size is typed yet: the button waits for it. */
    val needsSize: Boolean get() = option == SmallerOption.OtherSize && targetBytes == null

    /**
     * True if the PDF is already under the chosen size: "This PDF is already under 200 kB. You
     * can use it as it is." The button is greyed, as there is nothing to do.
     */
    val isAlreadyUnder: Boolean
        get() {
            val target = targetBytes ?: return false
            val size = document?.sizeBytes ?: return false
            return size in 1..target
        }

    val canStart: Boolean get() = document != null && !needsSize && !isAlreadyUnder

    /** What the PDF is made smaller with, or null while the choice isn't complete. */
    val choice: SmallerChoice?
        get() = when (option) {
            SmallerOption.Less -> SmallerChoice.Level(SmallerLevel.Less)
            SmallerOption.Medium -> SmallerChoice.Level(SmallerLevel.Medium)
            SmallerOption.Much -> SmallerChoice.Level(SmallerLevel.Much)
            else -> targetBytes?.let(SmallerChoice::UnderSize)
        }

    /** The typed size in bytes ("1.5" MB, or "1,5": 1,500,000), or null if there is none. */
    private fun typedBytes(): Long? {
        val number = otherSize.replace(',', '.').toDoubleOrNull() ?: return null
        val bytes = (number * otherUnit.bytes).roundToLong()
        return bytes.takeIf { number > 0 && it > 0 }
    }
}

/** Everything the user can do on the Make PDF smaller screen. */
sealed interface MakeSmallerEvent {
    /** The back arrow or the phone's Back. [MakeSmallerRoute] goes back; nothing is lost. */
    data object BackClick : MakeSmallerEvent

    /** A tap on one of the choices. */
    data class OptionChange(
        val option: SmallerOption,
    ) : MakeSmallerEvent

    /** Typing in the "Other size" box. */
    data class OtherSizeChange(
        val text: String,
    ) : MakeSmallerEvent

    /** kB or MB next to the "Other size" box. */
    data class OtherUnitChange(
        val unit: SizeUnit,
    ) : MakeSmallerEvent

    /** The big "Make PDF smaller" button. */
    data object StartClick : MakeSmallerEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : MakeSmallerEvent
}

/**
 * "Make PDF smaller" (PRD F11, task 4.5): the picked PDF, how much smaller (Medium at first), and
 * one big button. The smaller copy is made with [MakePdfSmaller]; the PDF itself doesn't change.
 * The choice is saved in [savedStateHandle], so it comes back after Android closes the app in the
 * background.
 */
@HiltViewModel(assistedFactory = MakeSmallerViewModel.Factory::class)
class MakeSmallerViewModel @AssistedInject constructor(
    @Assisted private val documentId: Long,
    savedStateHandle: SavedStateHandle,
    documents: DocumentRepository,
    private val makePdfSmaller: MakePdfSmaller,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private var savedForm: SmallerForm by savedStateHandle.saved(key = FORM_KEY) { SmallerForm() }
    private val form = MutableStateFlow(savedForm)

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved PDF, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    /** The last PDF made smaller: what the Done screen says about it. Set by the work. */
    @Volatile
    private var lastMade: SmallerPdf? = null

    val state: StateFlow<MakeSmallerUiState> =
        combine(documents.observeAll(), form) { all, form ->
            val document = all.firstOrNull { it.id == documentId }
            MakeSmallerUiState(
                document = document,
                isGone = document == null,
                option = form.option,
                otherSize = form.otherSize,
                otherUnit = form.otherUnit,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = MakeSmallerUiState(
                option = savedForm.option,
                otherSize = savedForm.otherSize,
                otherUnit = savedForm.otherUnit,
            ),
        )

    fun onEvent(event: MakeSmallerEvent) {
        when (event) {
            is MakeSmallerEvent.OptionChange -> change { it.copy(option = event.option) }

            is MakeSmallerEvent.OtherSizeChange ->
                change { it.copy(otherSize = sizeTyped(event.text, it.otherSize)) }

            is MakeSmallerEvent.OtherUnitChange -> change { it.copy(otherUnit = event.unit) }

            MakeSmallerEvent.StartClick -> start()

            is MakeSmallerEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by MakeSmallerRoute.
            MakeSmallerEvent.BackClick -> Unit
        }
    }

    /**
     * What the Done screen says about the new PDF [documentId]: its size before, and whether its
     * text became pictures. Null if it isn't the PDF this screen made.
     */
    fun madeSmaller(documentId: Long): SmallerPdf? =
        lastMade?.takeIf { it.document.id == documentId }

    private fun start() {
        val current = state.value
        val document = current.document
        val choice = current.choice
        if (document == null || choice == null || !current.canStart) return
        jobFlow.start { onProgress ->
            makePdfSmaller.makeSmaller(document, choice, onProgress).also { lastMade = it }.document
        }
    }

    private fun change(transform: (SmallerForm) -> SmallerForm) {
        val changed = transform(form.value)
        form.value = changed
        savedForm = changed
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    @AssistedFactory
    interface Factory {
        fun create(documentId: Long): MakeSmallerViewModel
    }

    private companion object {
        const val FORM_KEY = "make_smaller_form"

        /** Keeps the choice while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}

/**
 * The size box takes only a number: digits and one "." or "," (like "1.5"), at most
 * [MAX_SIZE_LENGTH] characters. Hindi digits (३००) become 300. Anything else typed or pasted
 * keeps [before].
 */
internal fun sizeTyped(
    text: String,
    before: String,
): String {
    val digits = text.map { if (it.isDigit()) '0' + it.digitToInt() else it }.joinToString("")
    val separators = digits.count { it == '.' || it == ',' }
    val isNumber = digits.all { it in '0'..'9' || it == '.' || it == ',' } && separators <= 1
    return if (isNumber && digits.length <= MAX_SIZE_LENGTH) digits else before
}

private const val MAX_SIZE_LENGTH = 6
