package io.github.zav.pdfbanao.feature.tools.copies

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WriteOnCopiesScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<WriteOnCopiesEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not a real PDF, so the page stays white.
    private val aadhaar = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Aadhaar.pdf",
        sizeBytes = 245_000,
        pageCount = 1,
        createdAt = Instant.parse("2026-12-02T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(state: WriteOnCopiesUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                WriteOnCopiesScreen(
                    state = state,
                    job = ToolJobState(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { events += it },
                )
            }
        }
    }

    private fun bigButton(label: String) =
        composeTestRule.onNode(hasText(label) and hasClickAction())

    @Test
    fun emptyWordsWaitAndTypingSendsThem() {
        showScreen(WriteOnCopiesUiState(document = aadhaar, today = "02-12-2026"))

        bigButton(text(R.string.copies_start)).assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("For SBI KYC only")

        assertEquals(WriteOnCopiesEvent.TextChange("For SBI KYC only"), events.last())
    }

    @Test
    fun theDateSwitchAndThePageWithTheWords() {
        showScreen(
            WriteOnCopiesUiState(
                document = aadhaar,
                text = "For SBI KYC only",
                today = "02-12-2026",
            ),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.copies_add_date, "02-12-2026"))
            .assertIsOn()
            .performClick()
        assertEquals(WriteOnCopiesEvent.AddDateChange(false), events.last())
        composeTestRule.onNodeWithContentDescription(text(R.string.copies_preview))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("For SBI KYC only · 02-12-2026", useUnmergedTree = true)
            .assertIsDisplayed()
        bigButton(text(R.string.copies_start)).assertIsEnabled().performClick()
        assertEquals(WriteOnCopiesEvent.StartClick, events.last())
    }
}
