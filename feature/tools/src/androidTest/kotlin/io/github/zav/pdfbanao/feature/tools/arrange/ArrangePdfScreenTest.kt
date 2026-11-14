package io.github.zav.pdfbanao.feature.tools.arrange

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
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPdf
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
class ArrangePdfScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<ArrangePdfEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private fun page(number: Int) = context.getString(R.string.page_number, number)

    // Not a real PDF, so the page pictures show the PDF icon.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
        sizeBytes = 245_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    /** The PDF's 3 pages as they are, keyed 0, 1, 2. */
    private val asTheyAre = List(3) { ArrangePdfPage(key = it.toLong(), page = FromPdf(it)) }

    private fun showScreen(state: ArrangePdfUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                ArrangePdfScreen(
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
    fun theHintThePagesAndTheSaveButton() {
        showScreen(ArrangePdfUiState(document = bills, pages = asTheyAre))

        composeTestRule.onNodeWithText(text(R.string.tool_arrange_pages)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.arrange_pdf_hint)).assertIsDisplayed()
        (1..3).forEach {
            composeTestRule.onNodeWithContentDescription(page(it)).assertIsDisplayed()
        }
        bigButton(text(R.string.arrange_pdf_save)).assertIsEnabled().performClick()

        assertEquals(listOf(ArrangePdfEvent.SaveClick), events)
    }

    @Test
    fun tappingAPageOpensItsOptions() {
        // Page 1 is the PDF's last page, moved to the front.
        val pages = listOf(asTheyAre[2], asTheyAre[0], asTheyAre[1])
        showScreen(ArrangePdfUiState(document = bills, pages = pages))

        composeTestRule.onNodeWithContentDescription(page(1)).performClick()

        assertEquals(listOf(ArrangePdfEvent.PageClick(key = 2)), events)
    }

    @Test
    fun aMiddlePageCanBeTurnedMovedBothWaysOrDeleted() {
        showScreen(ArrangePdfUiState(document = bills, pages = asTheyAre, openPageKey = 1))

        composeTestRule.onNodeWithText(text(R.string.turn_right)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.move_to_page, 1)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.move_to_page, 3)).performClick()
        composeTestRule.onNodeWithText(text(R.string.delete_page)).performClick()

        assertEquals(
            listOf(
                ArrangePdfEvent.TurnRight(key = 1),
                ArrangePdfEvent.MovePage(fromKey = 1, toKey = 0),
                ArrangePdfEvent.MovePage(fromKey = 1, toKey = 2),
                ArrangePdfEvent.DeletePage(key = 1),
            ),
            events,
        )
    }

    @Test
    fun theFirstPageCanOnlyMoveLater() {
        showScreen(ArrangePdfUiState(document = bills, pages = asTheyAre, openPageKey = 0))

        composeTestRule.onNodeWithText(
            context.getString(R.string.move_to_page, 2),
        ).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(context.getString(R.string.move_to_page, 0))
            .assertCountEquals(0)
    }

    @Test
    fun addPhotosSendsItsEvent() {
        showScreen(ArrangePdfUiState(document = bills, pages = asTheyAre))

        composeTestRule.onNodeWithText(
            text(R.string.join_add_photos),
        ).performScrollTo().performClick()

        assertEquals(listOf(ArrangePdfEvent.AddPhotosClick), events)
    }

    @Test
    fun withNoPagesTheNoteSaysWhatToDoAndSaveIsGreyed() {
        showScreen(ArrangePdfUiState(document = bills, pages = emptyList()))

        composeTestRule.onNodeWithText(text(R.string.arrange_pdf_no_pages)).assertIsDisplayed()
        bigButton(text(R.string.arrange_pdf_save)).assertIsNotEnabled()
    }

    @Test
    fun aDeletedPageOffersUndo() {
        val deleted = DeletedPdfPage(asTheyAre[1], index = 1)
        showScreen(
            ArrangePdfUiState(
                document = bills,
                pages = listOf(asTheyAre[0], asTheyAre[2]),
                deletedPage = deleted,
            ),
        )

        composeTestRule.onNodeWithText(
            context.getString(R.string.page_deleted, 2),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.undo)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf(ArrangePdfEvent.UndoDelete, ArrangePdfEvent.DeletedNoteShown),
            events,
        )
    }

    @Test
    fun thePhonesBackButtonWithChangesAsksFirst() {
        val turned = asTheyAre.toMutableList().apply {
            this[0] = this[0].copy(page = FromPdf(0, 90))
        }
        showScreen(ArrangePdfUiState(document = bills, pages = turned))

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()

        assertEquals(listOf(ArrangePdfEvent.BackClick), events)
    }

    @Test
    fun theLeaveQuestionStaysOrLeaves() {
        showScreen(
            ArrangePdfUiState(document = bills, pages = asTheyAre, showLeaveQuestion = true),
        )

        composeTestRule.onNodeWithText(text(R.string.arrange_pdf_leave_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.arrange_pdf_leave_message)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.leave_stay)).performClick()
        composeTestRule.onNodeWithText(text(R.string.leave_leave)).performClick()

        assertEquals(listOf(ArrangePdfEvent.LeaveDismiss, ArrangePdfEvent.LeaveConfirm), events)
    }
}
