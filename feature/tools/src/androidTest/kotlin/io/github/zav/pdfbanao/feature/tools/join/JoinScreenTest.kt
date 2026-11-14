package io.github.zav.pdfbanao.feature.tools.join

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
class JoinScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<JoinEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not real PDFs or photos, so the pictures show icons.
    private val bills = JoinListItem.Pdf(key = 10, document = pdf(1, "Bills.pdf", pageCount = 3))
    private val photo = JoinListItem.Photo(key = 11, photoUri = "content://test/photo")
    private val marksheet = JoinListItem.Pdf(
        key = 12,
        document = pdf(2, "Marksheet.pdf", pageCount = 2),
    )

    private fun pdf(
        id: Long,
        name: String,
        pageCount: Int,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://test/$id",
        name = name,
        sizeBytes = 245_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(vararg items: JoinListItem) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                JoinScreen(
                    state = JoinUiState(items = items.toList(), isLoading = false),
                    job = ToolJobState(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { events += it },
                )
            }
        }
    }

    private fun joinButton() =
        composeTestRule.onNode(hasText(text(R.string.tool_join)) and hasClickAction())

    @Test
    fun showsThePagesInAllTheItemsInOrderAndJoins() {
        showScreen(bills, photo, marksheet)

        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.join_total_pages, 6, 6),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Bills.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.join_photo)).assertIsDisplayed()
        composeTestRule.onNodeWithText("Marksheet.pdf").assertIsDisplayed()
        joinButton().assertIsEnabled().performClick()

        assertEquals(listOf(JoinEvent.JoinClick), events)
    }

    @Test
    fun withOneItemItAsksForMoreAndJoinWaits() {
        showScreen(bills)

        composeTestRule.onNodeWithText(text(R.string.join_need_two)).assertIsDisplayed()
        joinButton().assertIsNotEnabled()
    }

    @Test
    fun aTapOpensTheItemsMenuWithoutMoveUpForTheFirst() {
        showScreen(bills, marksheet)

        composeTestRule.onNodeWithText("Bills.pdf").performClick()

        composeTestRule.onAllNodesWithText(text(R.string.move_up)).assertCountEquals(0)
        composeTestRule.onNodeWithText(text(R.string.move_down)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.remove)).performClick()
        assertEquals(listOf(JoinEvent.Remove(bills.key)), events)
    }

    @Test
    fun theLastItemCanMoveUp() {
        showScreen(bills, marksheet)

        composeTestRule.onNodeWithText("Marksheet.pdf").performClick()
        composeTestRule.onAllNodesWithText(text(R.string.move_down)).assertCountEquals(0)
        composeTestRule.onNodeWithText(text(R.string.move_up)).performClick()

        assertEquals(listOf(JoinEvent.MoveUp(marksheet.key)), events)
    }

    @Test
    fun addPdfsAndAddPhotosAreBigButtons() {
        showScreen(bills, marksheet)

        composeTestRule.onNodeWithText(
            text(R.string.join_add_pdfs),
        ).performScrollTo().performClick()
        composeTestRule.onNodeWithText(
            text(R.string.join_add_photos),
        ).performScrollTo().performClick()

        assertEquals(listOf(JoinEvent.AddPdfsClick, JoinEvent.AddPhotosClick), events)
    }
}
