package io.github.zav.pdfbanao.feature.settings.licenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the Open-source licenses screen shows (PRD F18, decision 032). */
data class LicensesUiState(
    /** The libraries, A to Z. Empty while they are read (a moment). */
    val libraries: List<OpenSourceLibrary> = emptyList(),
    /** The library whose license is shown over the list, or null. */
    val shownLibrary: OpenSourceLibrary? = null,
)

/** Everything the user can do on the Open-source licenses screen. */
sealed interface LicensesEvent {
    /** The back arrow. [LicensesRoute] goes back; the ViewModel isn't told. */
    data object BackClick : LicensesEvent

    /** A library was tapped: its license is shown. */
    data class LibraryClick(
        val library: OpenSourceLibrary,
    ) : LicensesEvent

    /** The license was closed. */
    data object LicenseClose : LicensesEvent
}

@HiltViewModel
class LicensesViewModel @Inject constructor(
    libraries: OpenSourceLibraries,
) : ViewModel() {
    private val _state = MutableStateFlow(LicensesUiState())
    val state: StateFlow<LicensesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val all = libraries.all()
            _state.update { it.copy(libraries = all) }
        }
    }

    fun onEvent(event: LicensesEvent) {
        when (event) {
            is LicensesEvent.LibraryClick -> _state.update { it.copy(shownLibrary = event.library) }

            LicensesEvent.LicenseClose -> _state.update { it.copy(shownLibrary = null) }

            // Handled by LicensesRoute.
            LicensesEvent.BackClick -> Unit
        }
    }
}
