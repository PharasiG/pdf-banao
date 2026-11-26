package io.github.zav.pdfbanao.feature.tools.removepages

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class RemovePagesScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<RemovePagesEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not a real PDF, so the page pictures show the PDF icon.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
        sizeBytes = 245_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-27T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(state: RemovePagesUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                RemovePagesScreen(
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

    private fun page(number: Int) =
        composeTestRule.onNodeWithText(context.getString(R.string.page_number, number))

    private fun hasState(description: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)

    @Test
    fun theHintThePagesAndAButtonThatWaitsForATap() {
        showScreen(RemovePagesUiState(document = bills))

        composeTestRule.onNodeWithText(text(R.string.tool_remove_pages)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.remove_pages_hint)).assertIsDisplayed()
        page(1).assertIsDisplayed()
        bigButton(text(R.string.remove_pages_save_none)).assertIsNotEnabled()
    }

    @Test
    fun tappingAPageSendsItsEvent() {
        showScreen(RemovePagesUiState(document = bills))

        page(2).performClick()

        assertEquals(listOf(RemovePagesEvent.PageClick(1)), events)
    }

    @Test
    fun tappedPagesSayTheyWillBeRemovedAndTheButtonSaysHowMany() {
        showScreen(RemovePagesUiState(document = bills, chosenPages = setOf(0, 2)))

        page(1).assert(hasState(text(R.string.page_will_be_removed)))
        page(2).assert(hasState(text(R.string.page_will_be_kept)))
        val label = context.resources.getQuantityString(R.plurals.remove_pages_save, 2, 2)
        bigButton(label).assertIsEnabled().performClick()
        assertEquals(RemovePagesEvent.StartClick, events.last())
    }

    @Test
    fun everyPageTappedSaysAPdfNeedsAPage() {
        showScreen(RemovePagesUiState(document = bills, chosenPages = setOf(0, 1, 2)))

        composeTestRule.onNodeWithText(text(R.string.remove_pages_all_chosen)).assertIsDisplayed()
        bigButton(text(R.string.remove_pages_save_none)).assertIsNotEnabled()
    }
}
