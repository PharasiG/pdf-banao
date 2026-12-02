package io.github.zav.pdfbanao.feature.tools.numbers

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PageNumberPlace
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
class PageNumbersScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<PageNumbersEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private val report = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Report.pdf",
        sizeBytes = 245_000,
        pageCount = 12,
        createdAt = Instant.parse("2026-12-02T10:30:00Z"),
        isLocked = false,
    )

    @Test
    fun theHintThePageThePlacesAndTheButton() {
        composeTestRule.setContent {
            PdfBanaoTheme {
                PageNumbersScreen(
                    state = PageNumbersUiState(document = report),
                    job = ToolJobState(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { events += it },
                )
            }
        }

        composeTestRule.onNodeWithText(text(R.string.numbers_hint)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(text(R.string.numbers_preview))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.numbers_bottom_middle))
            .performScrollTo()
            .assertIsSelected()
        composeTestRule.onNodeWithText(text(R.string.numbers_bottom_right))
            .performScrollTo()
            .performClick()
        assertEquals(PageNumbersEvent.PlaceChange(PageNumberPlace.BottomRight), events.last())
        composeTestRule.onNode(hasText(text(R.string.tool_page_numbers)) and hasClickAction())
            .assertIsEnabled()
            .performClick()
        assertEquals(PageNumbersEvent.StartClick, events.last())
    }
}
