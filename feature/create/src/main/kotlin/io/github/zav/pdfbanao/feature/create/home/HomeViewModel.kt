package io.github.zav.pdfbanao.feature.create.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Home screen shows. */
data class HomeUiState(
    /** The newest PDFs in My PDFs, at most [RECENT_PDF_COUNT] (PRD §5: "Recent PDFs"). */
    val recentPdfs: List<PdfDocumentInfo> = emptyList(),
    /** True while the "Coming soon" note is on screen. */
    val showComingSoon: Boolean = false,
    /**
     * True when the photo picker should open.
     * [HomeRoute] opens it, then sends [HomeEvent.PhotoPickerOpened].
     */
    val openPhotoPicker: Boolean = false,
    /**
     * True when the camera scanner should open.
     * [HomeRoute] opens it, then sends [HomeEvent.ScannerOpened].
     */
    val openScanner: Boolean = false,
    /** True while the "Scanning isn't available" dialog is open (PRD F2). */
    val showScannerUnavailable: Boolean = false,
    /**
     * True when the ID card screen should open.
     * [HomeRoute] opens it, then sends [HomeEvent.IdCardOpened].
     */
    val openIdCard: Boolean = false,
    /**
     * True when the Settings screen should open.
     * [HomeRoute] opens it, then sends [HomeEvent.SettingsOpened].
     */
    val openSettings: Boolean = false,
    /**
     * True when the My PDFs screen should open.
     * [HomeRoute] opens it, then sends [HomeEvent.MyPdfsOpened].
     */
    val openMyPdfs: Boolean = false,
    /** True after tapping a PDF when no app can open it, until [HomeEvent.NoAppToOpenShown]. */
    val showNoAppToOpen: Boolean = false,
)

/** How many PDFs "Recent PDFs" shows. */
const val RECENT_PDF_COUNT = 3

/** Every button on the Home screen. */
enum class HomeButton {
    PhotosToPdf,
    Scan,
    MyPdfs,
    IdCard,
    MakeSmaller,
    Join,
    TakeOutPages,
    ArrangePages,
    PdfToPhotos,
    Lock,
    Unlock,
    Settings,
}

/** Everything the user can do on the Home screen. */
sealed interface HomeEvent {
    /** The user tapped one of the buttons. */
    data class ButtonClick(
        val button: HomeButton,
    ) : HomeEvent

    /** The "Coming soon" note was shown and has gone away. */
    data object ComingSoonShown : HomeEvent

    /** The photo picker was opened. */
    data object PhotoPickerOpened : HomeEvent

    /** The camera scanner was opened. */
    data object ScannerOpened : HomeEvent

    /** The camera scanner couldn't start (no or old Google Play services). */
    data object ScannerUnavailable : HomeEvent

    /** "Pick from gallery" in the "Scanning isn't available" dialog. */
    data object PickFromGalleryClick : HomeEvent

    /** The "Scanning isn't available" dialog was closed. */
    data object ScannerUnavailableDismiss : HomeEvent

    /** The ID card screen was opened. */
    data object IdCardOpened : HomeEvent

    /** The Settings screen was opened. */
    data object SettingsOpened : HomeEvent

    /** The My PDFs screen was opened. */
    data object MyPdfsOpened : HomeEvent

    /** Home is on screen again: PDFs deleted outside the app leave Recent PDFs. */
    data object Resumed : HomeEvent

    /** The user tapped a PDF in Recent PDFs. [HomeRoute] opens it; the ViewModel isn't told. */
    data class RecentPdfClick(
        val document: PdfDocumentInfo,
    ) : HomeEvent

    /** No app on the phone could open the PDF. */
    data object NoAppToOpen : HomeEvent

    /** The "no app can open PDFs" note has gone away. */
    data object NoAppToOpenShown : HomeEvent
}

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val documents: DocumentRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            documents.observeAll().collect { all ->
                _state.update { it.copy(recentPdfs = all.take(RECENT_PDF_COUNT)) }
            }
        }
    }

    fun onEvent(event: HomeEvent) {
        when (event) {
            is HomeEvent.ButtonClick -> onButtonClick(event.button)

            HomeEvent.ComingSoonShown -> _state.update { it.copy(showComingSoon = false) }

            HomeEvent.PhotoPickerOpened -> _state.update { it.copy(openPhotoPicker = false) }

            HomeEvent.ScannerOpened -> _state.update { it.copy(openScanner = false) }

            HomeEvent.ScannerUnavailable -> _state.update { it.copy(showScannerUnavailable = true) }

            HomeEvent.PickFromGalleryClick ->
                _state.update { it.copy(showScannerUnavailable = false, openPhotoPicker = true) }

            HomeEvent.ScannerUnavailableDismiss ->
                _state.update { it.copy(showScannerUnavailable = false) }

            HomeEvent.IdCardOpened -> _state.update { it.copy(openIdCard = false) }

            HomeEvent.SettingsOpened -> _state.update { it.copy(openSettings = false) }

            HomeEvent.MyPdfsOpened -> _state.update { it.copy(openMyPdfs = false) }

            HomeEvent.Resumed -> viewModelScope.launch { documents.refresh() }

            HomeEvent.NoAppToOpen -> _state.update { it.copy(showNoAppToOpen = true) }

            HomeEvent.NoAppToOpenShown -> _state.update { it.copy(showNoAppToOpen = false) }

            // Handled by HomeRoute.
            is HomeEvent.RecentPdfClick -> Unit
        }
    }

    private fun onButtonClick(button: HomeButton) {
        when (button) {
            HomeButton.PhotosToPdf -> _state.update { it.copy(openPhotoPicker = true) }

            HomeButton.Scan -> _state.update { it.copy(openScanner = true) }

            HomeButton.IdCard -> _state.update { it.copy(openIdCard = true) }

            HomeButton.Settings -> _state.update { it.copy(openSettings = true) }

            HomeButton.MyPdfs -> _state.update { it.copy(openMyPdfs = true) }

            // These screens aren't built yet, so their buttons say "Coming soon".
            // As each screen is built (see docs/ROADMAP.md), its button opens that screen instead.
            else -> _state.update { it.copy(showComingSoon = true) }
        }
    }
}
