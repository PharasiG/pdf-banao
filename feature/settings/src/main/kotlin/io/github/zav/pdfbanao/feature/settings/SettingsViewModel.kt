package io.github.zav.pdfbanao.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Settings screen shows (PRD F18). */
data class SettingsUiState(
    /** The language the app is in now (the phone's, until the user picks one). */
    val language: AppLanguage = AppLanguage.English,
    val theme: AppTheme = AppTheme.FollowPhone,
    /** The page size, margin and quality every new PDF starts with. */
    val defaultOptions: PdfOptions = PdfOptions(),
)

/** Everything the user can do on the Settings screen. */
sealed interface SettingsEvent {
    /** The back arrow. [SettingsRoute] goes back; the ViewModel isn't told. */
    data object BackClick : SettingsEvent

    data class LanguageChange(
        val language: AppLanguage,
    ) : SettingsEvent

    data class ThemeChange(
        val theme: AppTheme,
    ) : SettingsEvent

    data class QualityChange(
        val quality: Quality,
    ) : SettingsEvent

    data class PageSizeChange(
        val pageSize: PageSize,
    ) : SettingsEvent

    data class MarginChange(
        val margin: Margin,
    ) : SettingsEvent
}

/**
 * The Settings screen (PRD F18, basic part): language, theme, and the options new PDFs start with.
 * Each change is kept at once; there is no Save button.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val languageSetting: LanguageSetting,
) : ViewModel() {
    private val language = MutableStateFlow(languageSetting.current())

    val state: StateFlow<SettingsUiState> =
        combine(language, settings.theme, settings.defaultPdfOptions) { language, theme, options ->
            SettingsUiState(language = language, theme = theme, defaultOptions = options)
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_DELAY_MS),
            initialValue = SettingsUiState(language = language.value),
        )

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.LanguageChange -> {
                if (event.language == language.value) return
                language.value = event.language
                languageSetting.set(event.language)
            }

            is SettingsEvent.ThemeChange -> viewModelScope.launch { settings.setTheme(event.theme) }

            is SettingsEvent.QualityChange -> changeOptions { it.copy(quality = event.quality) }

            is SettingsEvent.PageSizeChange -> changeOptions { it.copy(pageSize = event.pageSize) }

            is SettingsEvent.MarginChange -> changeOptions { it.copy(margin = event.margin) }

            // Handled by SettingsRoute.
            SettingsEvent.BackClick -> Unit
        }
    }

    private fun changeOptions(change: (PdfOptions) -> PdfOptions) {
        viewModelScope.launch { settings.updateDefaultPdfOptions(change) }
    }

    private companion object {
        /** Keeps reading the settings while the phone turns (the screen is gone for a moment). */
        const val STOP_DELAY_MS = 5_000L
    }
}
