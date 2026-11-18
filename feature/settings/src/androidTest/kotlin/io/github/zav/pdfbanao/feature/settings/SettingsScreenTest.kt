package io.github.zav.pdfbanao.feature.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<SettingsEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private fun showScreen(state: SettingsUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                SettingsScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun theChosenSettingsAreSelected() {
        showScreen(
            SettingsUiState(
                language = AppLanguage.Hindi,
                theme = AppTheme.Dark,
                defaultOptions = PdfOptions(quality = Quality.High, margin = Margin.None),
            ),
        )

        composeTestRule.onNodeWithText(text(R.string.language_hindi)).assertIsSelected()
        composeTestRule.onNodeWithText(text(R.string.language_english)).assertIsNotSelected()
        composeTestRule.onNodeWithText(text(R.string.settings_theme_dark)).assertIsSelected()
        composeTestRule.onNodeWithText(
            text(R.string.quality_high),
        ).performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithText(
            text(R.string.margin_none),
        ).performScrollTo().assertIsSelected()
        composeTestRule.onNodeWithText(
            text(R.string.page_size_a4),
        ).performScrollTo().assertIsSelected()
    }

    @Test
    fun tappingAChoiceSendsIt() {
        showScreen(SettingsUiState())

        composeTestRule.onNodeWithText(text(R.string.language_english)).performClick()
        composeTestRule.onNodeWithText(
            text(R.string.settings_theme_light),
        ).performScrollTo().performClick()
        composeTestRule.onNodeWithText(
            text(R.string.quality_small),
        ).performScrollTo().performClick()
        composeTestRule.onNodeWithText(
            text(R.string.page_size_legal),
        ).performScrollTo().performClick()
        composeTestRule.onNodeWithText(text(R.string.margin_big)).performScrollTo().performClick()

        assertEquals(
            listOf(
                SettingsEvent.LanguageChange(AppLanguage.English),
                SettingsEvent.ThemeChange(AppTheme.Light),
                SettingsEvent.QualityChange(Quality.Small),
                SettingsEvent.PageSizeChange(PageSize.Legal),
                SettingsEvent.MarginChange(Margin.Big),
            ),
            events,
        )
    }

    // Where your files are saved, and About (decision 032)

    @Test
    fun theFoldersVersionAndButtonsShowAndSayWhatWasTapped() {
        showScreen(
            SettingsUiState(versionName = "1.2.3", canOpenPdfFolder = true, canSendFeedback = true),
        )

        composeTestRule.onNodeWithText(text(R.string.settings_files_pdfs)).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.settings_files_photos)).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings_version, "1.2.3"))
            .performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.settings_open_folder)).performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(text(R.string.settings_feedback)).performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(text(R.string.settings_licenses)).performScrollTo()
            .performClick()

        assertEquals(
            listOf(
                SettingsEvent.OpenFolderClick,
                SettingsEvent.FeedbackClick,
                SettingsEvent.LicensesClick,
            ),
            events,
        )
    }

    @Test
    fun buttonsThePhoneHasNoAppForAreNotShown() {
        showScreen(SettingsUiState(canOpenPdfFolder = false, canSendFeedback = false))

        composeTestRule.onNodeWithText(text(R.string.settings_licenses)).performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.settings_open_folder)).assertDoesNotExist()
        composeTestRule.onNodeWithText(text(R.string.settings_feedback)).assertDoesNotExist()
    }

    @Test
    fun theBackArrowGoesBack() {
        showScreen(SettingsUiState())

        composeTestRule.onNodeWithText(text(R.string.settings)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(text(R.string.back)).performClick()

        assertEquals(listOf(SettingsEvent.BackClick), events)
    }
}
