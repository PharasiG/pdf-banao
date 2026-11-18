package io.github.zav.pdfbanao.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.feature.settings.licenses.LicenseText
import io.github.zav.pdfbanao.feature.settings.licenses.LicensesScreen
import io.github.zav.pdfbanao.feature.settings.licenses.LicensesUiState
import io.github.zav.pdfbanao.feature.settings.licenses.OpenSourceLibrary
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TalkBack labels, 48 dp touch targets and contrast on the Settings screen (task 5.2) and on
 * Open-source licenses (task 5.5).
 */
@RunWith(AndroidJUnit4::class)
class SettingsAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun settings() {
        composeTestRule.checkAccessibilityEveryWay {
            SettingsScreen(
                state = SettingsUiState(language = AppLanguage.Hindi, theme = AppTheme.Dark),
                onEvent = {},
            )
        }
    }

    @Test
    fun whereFilesAreSavedAndAbout() {
        val licenses = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.settings_licenses)
        composeTestRule.checkAccessibilityEveryWay(
            afterShowing = { onNodeWithText(licenses).performScrollTo() },
        ) {
            SettingsScreen(
                state = SettingsUiState(
                    versionName = "1.0.0",
                    canOpenPdfFolder = true,
                    canSendFeedback = true,
                ),
                onEvent = {},
            )
        }
    }

    @Test
    fun licenses() {
        composeTestRule.checkAccessibilityEveryWay {
            LicensesScreen(state = LicensesUiState(libraries = libraries), onEvent = {})
        }
    }

    @Test
    fun aLicense() {
        composeTestRule.checkAccessibilityEveryWay {
            LicensesScreen(
                state = LicensesUiState(libraries = libraries, shownLibrary = libraries.first()),
                onEvent = {},
            )
        }
    }

    private val libraries = listOf(
        OpenSourceLibrary(
            name = "Coil",
            version = "3.6.3",
            licenses = listOf(
                LicenseText("Apache License 2.0", "Licensed under the License.", null),
            ),
        ),
        OpenSourceLibrary(
            name = "ML Kit",
            version = "16.0.0",
            licenses = listOf(
                LicenseText("ML Kit Terms", null, "https://developers.google.com/ml-kit/terms"),
            ),
        ),
    )
}
