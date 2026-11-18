package io.github.zav.pdfbanao.feature.settings.licenses

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings → Open-source licenses (decision 032). */
@RunWith(AndroidJUnit4::class)
class LicensesScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<LicensesEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val apache =
        LicenseText("Apache License 2.0", "Licensed under the Apache License.", null)
    private val coil = OpenSourceLibrary("Coil", "3.6.3", listOf(apache))
    private val mlKit = OpenSourceLibrary(
        name = "ML Kit",
        version = "16.0.0",
        licenses = listOf(
            LicenseText("ML Kit Terms", null, "https://developers.google.com/ml-kit/terms"),
        ),
    )

    private fun showScreen(state: LicensesUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                LicensesScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun eachLibraryShowsItsVersionAndLicenseAndATapSaysWhich() {
        showScreen(LicensesUiState(libraries = listOf(coil, mlKit)))

        composeTestRule.onNodeWithText(
            context.getString(R.string.licenses_intro),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.licenses_version_and_license, "3.6.3", "Apache License 2.0"),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("ML Kit").performClick()

        assertEquals(listOf<LicensesEvent>(LicensesEvent.LibraryClick(mlKit)), events)
    }

    @Test
    fun theLicenseShowsItsTextAndCloseClosesIt() {
        showScreen(LicensesUiState(libraries = listOf(coil), shownLibrary = coil))

        composeTestRule.onNodeWithText("Licensed under the Apache License.").assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.close)).performClick()

        assertEquals(listOf<LicensesEvent>(LicensesEvent.LicenseClose), events)
    }

    @Test
    fun aLicenseWithoutItsTextSaysWhereToReadIt() {
        showScreen(LicensesUiState(libraries = listOf(mlKit), shownLibrary = mlKit))

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.licenses_read_at,
                "https://developers.google.com/ml-kit/terms",
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun theBackArrowGoesBack() {
        showScreen(LicensesUiState())

        composeTestRule.onNodeWithContentDescription(
            context.getString(R.string.back),
        ).performClick()

        assertEquals(listOf<LicensesEvent>(LicensesEvent.BackClick), events)
    }
}
