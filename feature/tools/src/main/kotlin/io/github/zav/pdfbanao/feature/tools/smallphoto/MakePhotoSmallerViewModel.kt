package io.github.zav.pdfbanao.feature.tools.smallphoto

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.serialization.saved
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.MakePhotoSmaller
import io.github.zav.pdfbanao.core.data.PdfFiles
import io.github.zav.pdfbanao.core.data.PhotoSize
import io.github.zav.pdfbanao.core.data.PhotoSizeUnit
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobFlow
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** The sizes a photo can be made under, like the forms ask: "photo under 50 KB". */
@Serializable
enum class PhotoTarget(
    val maxBytes: Long,
) {
    // 1 KB = 1000 bytes, like Make PDF smaller (decision 011): a little under the limit either way.
    Under10(maxBytes = 10_000),
    Under20(maxBytes = 20_000),
    Under50(maxBytes = 50_000),
    Under100(maxBytes = 100_000),
    Under200(maxBytes = 200_000),
}

/** The user's choices, as Android saves them when it closes the app in the background. */
@Serializable
data class SmallPhotoChoices(
    /** The picked photo, turned and cut as the user chose. Null until one is picked. */
    val photo: PageSource? = null,
    /** True once the photo picker was opened, so it opens by itself only once. */
    val askedForPhoto: Boolean = false,
    val target: PhotoTarget = PhotoTarget.Under50,
    /** "Make the paper white", for a signature: the photo becomes Black & white. */
    val whitePaper: Boolean = false,
    /** "Exact size", with what the user typed. */
    val exactSize: Boolean = false,
    val widthText: String = "",
    val heightText: String = "",
    val unit: PhotoSizeUnit = PhotoSizeUnit.Pixels,
)

/** Everything the Make photo smaller screen shows. */
data class MakePhotoSmallerUiState(
    val choices: SmallPhotoChoices = SmallPhotoChoices(),
    /** How big the picked photo's file is, if Android says. */
    val photoSizeBytes: Long? = null,
    val showOptions: Boolean = false,
    val showCrop: Boolean = false,
) {
    /** The photo as it will be made: with Black & white for a signature. */
    val photo: PageSource?
        get() = choices.photo?.copy(
            filter = if (choices.whitePaper) PageFilter.BlackAndWhite else PageFilter.Original,
        )

    /** The exact size typed, if "Exact size" is on and both sides are numbers that work. */
    val exactSize: PhotoSize?
        get() {
            if (!choices.exactSize) return null
            val width = choices.widthText.toSize() ?: return null
            val height = choices.heightText.toSize() ?: return null
            return PhotoSize(width, height, choices.unit).takeIf { it.isValid }
        }

    /** True when "Exact size" is on but the sides typed can't be used. */
    val isExactSizeMissing: Boolean get() = choices.exactSize && exactSize == null

    val canStart: Boolean get() = choices.photo != null && !isExactSizeMissing
}

/** A side typed by the user: "3.5" or "3,5" (cm), "200" (pixels). */
private fun String.toSize(): Float? = trim().replace(',', '.').toFloatOrNull()?.takeIf { it > 0f }

/** Everything the user can do on the Make photo smaller screen. */
sealed interface MakePhotoSmallerEvent {
    /** The back arrow. [MakePhotoSmallerRoute] goes back; the ViewModel isn't told. */
    data object BackClick : MakePhotoSmallerEvent

    /** The screen opened the photo picker by itself (the first time). */
    data object PickerOpened : MakePhotoSmallerEvent

    /** "Other photo": [MakePhotoSmallerRoute] opens the photo picker. */
    data object OtherPhotoClick : MakePhotoSmallerEvent

    /** A photo was picked. */
    data class PhotoPick(
        val photoUri: String,
    ) : MakePhotoSmallerEvent

    data class TargetChange(
        val target: PhotoTarget,
    ) : MakePhotoSmallerEvent

    data object TurnClick : MakePhotoSmallerEvent

    data object CropClick : MakePhotoSmallerEvent

    /** Done on the crop screen: the new crop, or null for the whole photo. */
    data class CropDone(
        val crop: CropRect?,
    ) : MakePhotoSmallerEvent

    data object CropDismiss : MakePhotoSmallerEvent

    data object OptionsClick : MakePhotoSmallerEvent

    data object OptionsDismiss : MakePhotoSmallerEvent

    data class WhitePaperChange(
        val isOn: Boolean,
    ) : MakePhotoSmallerEvent

    data class ExactSizeChange(
        val isOn: Boolean,
    ) : MakePhotoSmallerEvent

    data class WidthChange(
        val text: String,
    ) : MakePhotoSmallerEvent

    data class HeightChange(
        val text: String,
    ) : MakePhotoSmallerEvent

    data class UnitChange(
        val unit: PhotoSizeUnit,
    ) : MakePhotoSmallerEvent

    /** The big button: "Make it under 50 kB". */
    data object StartClick : MakePhotoSmallerEvent

    /** Something about the work (Cancel, the permission, notes). */
    data class Job(
        val event: ToolJobEvent,
    ) : MakePhotoSmallerEvent
}

/**
 * "Make photo smaller" (task 5b.6, PRD F19): one photo from Android's photo picker, made a JPEG
 * under a size ([MakePhotoSmaller]) and saved in the Gallery. The photo itself doesn't change.
 */
@HiltViewModel
class MakePhotoSmallerViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val makePhotoSmaller: MakePhotoSmaller,
    private val files: PdfFiles,
    jobRunner: JobRunner,
    storagePermission: StoragePermission,
) : ViewModel() {
    private var savedChoices: SmallPhotoChoices by savedStateHandle.saved(key = CHOICES_KEY) {
        SmallPhotoChoices()
    }
    private val _state = MutableStateFlow(MakePhotoSmallerUiState(choices = savedChoices))
    val state: StateFlow<MakePhotoSmallerUiState> = _state.asStateFlow()

    private val jobFlow = ToolJobFlow(viewModelScope, jobRunner, storagePermission)

    /** The work: progress, the saved photo, problems. */
    val job: StateFlow<ToolJobState> = jobFlow.state

    init {
        savedChoices.photo?.let { readPhotoSize(it.photoUri) }
    }

    fun onEvent(event: MakePhotoSmallerEvent) {
        when (event) {
            MakePhotoSmallerEvent.PickerOpened -> change { it.copy(askedForPhoto = true) }

            is MakePhotoSmallerEvent.PhotoPick -> {
                change { it.copy(photo = PageSource(event.photoUri)) }
                readPhotoSize(event.photoUri)
            }

            is MakePhotoSmallerEvent.TargetChange -> change { it.copy(target = event.target) }

            MakePhotoSmallerEvent.TurnClick ->
                change { it.copy(photo = it.photo?.turnedRight()) }

            MakePhotoSmallerEvent.CropClick ->
                _state.update { if (it.choices.photo != null) it.copy(showCrop = true) else it }

            is MakePhotoSmallerEvent.CropDone -> {
                change { it.copy(photo = it.photo?.copy(crop = event.crop)) }
                _state.update { it.copy(showCrop = false) }
            }

            MakePhotoSmallerEvent.CropDismiss -> _state.update { it.copy(showCrop = false) }

            MakePhotoSmallerEvent.OptionsClick -> _state.update { it.copy(showOptions = true) }

            MakePhotoSmallerEvent.OptionsDismiss -> _state.update { it.copy(showOptions = false) }

            is MakePhotoSmallerEvent.WhitePaperChange -> change { it.copy(whitePaper = event.isOn) }

            is MakePhotoSmallerEvent.ExactSizeChange -> change { it.copy(exactSize = event.isOn) }

            is MakePhotoSmallerEvent.WidthChange -> change { it.copy(widthText = event.text) }

            is MakePhotoSmallerEvent.HeightChange -> change { it.copy(heightText = event.text) }

            is MakePhotoSmallerEvent.UnitChange -> change { it.copy(unit = event.unit) }

            MakePhotoSmallerEvent.StartClick -> start()

            is MakePhotoSmallerEvent.Job -> jobFlow.onEvent(event.event)

            // Handled by MakePhotoSmallerRoute.
            MakePhotoSmallerEvent.BackClick, MakePhotoSmallerEvent.OtherPhotoClick -> Unit
        }
    }

    private fun start() {
        val current = _state.value
        val photo = current.photo ?: return
        if (!current.canStart) return
        val maxBytes = current.choices.target.maxBytes
        val exactSize = current.exactSize
        jobFlow.startPhotos { makePhotoSmaller.makeSmaller(photo, maxBytes, exactSize) }
    }

    /** "Now: 2.6 MB": how big the picked photo is. */
    private fun readPhotoSize(photoUri: String) {
        _state.update { it.copy(photoSizeBytes = null) }
        viewModelScope.launch {
            val size = files.stateOf(photoUri)?.sizeBytes?.takeIf { it > 0 }
            _state.update {
                if (it.choices.photo?.photoUri == photoUri) it.copy(photoSizeBytes = size) else it
            }
        }
    }

    private fun change(transform: (SmallPhotoChoices) -> SmallPhotoChoices) {
        _state.update { it.copy(choices = transform(it.choices)) }
        savedChoices = _state.value.choices
    }

    override fun onCleared() {
        // The screen is gone (not just in the background): its work stops.
        jobFlow.stop()
    }

    private companion object {
        const val CHOICES_KEY = "small_photo_choices"
    }
}
