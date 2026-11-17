package io.github.zav.pdfbanao.feature.settings

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** TalkBack labels, 48 dp touch targets and contrast on the Settings screen (task 5.2). */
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
}
