package io.github.zav.pdfbanao.feature.settings

import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val languageSetting = FakeLanguageSetting()
    private val about = FakeAboutThisApp()

    /** A ViewModel whose state is being watched, as the screen does. */
    private fun TestScope.viewModel(): SettingsViewModel {
        val viewModel = SettingsViewModel(settings, languageSetting, about)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun showsTheSavedSettings() = runTest {
        settings.theme.value = AppTheme.Dark
        settings.defaultPdfOptions.value = PdfOptions(quality = Quality.High)
        languageSetting.language = AppLanguage.Hindi

        val viewModel = viewModel()

        assertEquals(
            SettingsUiState(
                language = AppLanguage.Hindi,
                theme = AppTheme.Dark,
                defaultOptions = PdfOptions(quality = Quality.High),
                versionName = "1.0.0",
                canOpenPdfFolder = true,
            ),
            viewModel.state.value,
        )
    }

    @Test
    fun startsWithTheLanguageInUseAndThePrdDefaults() = runTest {
        assertEquals(
            SettingsUiState(
                language = AppLanguage.English,
                versionName = "1.0.0",
                canOpenPdfFolder = true,
            ),
            viewModel().state.value,
        )
    }

    // Where your files are saved, and About (decision 032)

    @Test
    fun showsTheVersionAndOnlyTheButtonsThePhoneCanDo() = runTest {
        about.canOpenFolder = false
        about.canSendMail = true

        val state = viewModel().state.value

        assertEquals("1.0.0", state.versionName)
        assertFalse(state.canOpenPdfFolder)
        assertTrue(state.canSendFeedback)
    }

    @Test
    fun theButtonsThatOpenOtherAppsOrScreensChangeNothingHere() = runTest {
        val viewModel = viewModel()
        val before = viewModel.state.value

        viewModel.onEvent(SettingsEvent.OpenFolderClick)
        viewModel.onEvent(SettingsEvent.FeedbackClick)
        viewModel.onEvent(SettingsEvent.LicensesClick)
        runCurrent()

        assertEquals(before, viewModel.state.value)
        assertEquals(emptyList<AppLanguage>(), languageSetting.changes)
    }

    @Test
    fun changingTheLanguageTellsAndroidOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(SettingsEvent.LanguageChange(AppLanguage.Hindi))
        // Tapping the chosen language again changes nothing (no needless redraw).
        viewModel.onEvent(SettingsEvent.LanguageChange(AppLanguage.Hindi))
        runCurrent()

        assertEquals(listOf(AppLanguage.Hindi), languageSetting.changes)
        assertEquals(AppLanguage.Hindi, viewModel.state.value.language)
    }

    @Test
    fun theThemeIsKept() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(SettingsEvent.ThemeChange(AppTheme.Light))
        runCurrent()

        assertEquals(AppTheme.Light, settings.theme.value)
        assertEquals(AppTheme.Light, viewModel.state.value.theme)
    }

    @Test
    fun eachDefaultOptionIsKeptWithTheOthers() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(SettingsEvent.QualityChange(Quality.Small))
        viewModel.onEvent(SettingsEvent.PageSizeChange(PageSize.Letter))
        viewModel.onEvent(SettingsEvent.MarginChange(Margin.Big))
        runCurrent()

        val expected =
            PdfOptions(pageSize = PageSize.Letter, margin = Margin.Big, quality = Quality.Small)
        assertEquals(expected, settings.defaultPdfOptions.value)
        assertEquals(expected, viewModel.state.value.defaultOptions)
    }

    private class FakeSettingsRepository : SettingsRepository {
        override val theme = MutableStateFlow(AppTheme.FollowPhone)
        override val defaultPdfOptions = MutableStateFlow(PdfOptions())

        override suspend fun setTheme(theme: AppTheme) {
            this.theme.value = theme
        }

        override suspend fun updateDefaultPdfOptions(change: (PdfOptions) -> PdfOptions) {
            defaultPdfOptions.value = change(defaultPdfOptions.value)
        }
    }

    private class FakeAboutThisApp : AboutThisApp {
        var canOpenFolder = true
        var canSendMail = false

        override val versionName = "1.0.0"

        override fun canOpenPdfFolder(): Boolean = canOpenFolder

        override fun canSendFeedback(): Boolean = canSendMail
    }

    private class FakeLanguageSetting : LanguageSetting {
        var language = AppLanguage.English
        val changes = mutableListOf<AppLanguage>()

        override fun current(): AppLanguage = language

        override fun set(language: AppLanguage) {
            this.language = language
            changes += language
        }
    }
}
