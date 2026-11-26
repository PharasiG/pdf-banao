package io.github.zav.pdfbanao.feature.create.done

import android.content.Context
import android.text.format.Formatter
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DoneScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<DoneEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private val document = PdfDocumentInfo(
        id = 7,
        uri = "content://test/pdf",
        name = "PDF_Banao_16-Oct-2026_14-30.pdf",
        sizeBytes = 2_400_000,
        pageCount = 12,
        createdAt = Instant.EPOCH,
        isLocked = false,
    )

    private fun showScreen(state: DoneUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                DoneScreen(state = state, onEvent = { events += it })
            }
        }
    }

    /** Scrolls to the button (small screens, big fonts), taps it, and gives the event it sent. */
    private fun tap(label: String): DoneEvent {
        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText(label))
        composeTestRule.onNodeWithText(label).assertHasClickAction().performClick()
        return events.last()
    }

    @Test
    fun showsTheNamePagesSizeAndFolder() {
        showScreen(DoneUiState(document = document))

        val size = Formatter.formatShortFileSize(context, document.sizeBytes)
        val details = context.resources.getQuantityString(
            R.plurals.done_pages_and_size,
            12,
            12,
            size,
        )
        composeTestRule.onNodeWithText(text(R.string.done_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(document.name).assertIsDisplayed()
        composeTestRule.onNodeWithText(details).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.done_saved_in)).assertIsDisplayed()
    }

    @Test
    fun aPdfMadeSmallerShowsItsSizeBeforeAndAfter() {
        showScreen(
            DoneUiState(
                document = document.copy(sizeBytes = 380_000),
                madeSmaller = MadeSmaller(sizeBeforeBytes = 4_200_000, textBecamePictures = false),
            ),
        )

        val before = Formatter.formatShortFileSize(context, 4_200_000)
        val after = Formatter.formatShortFileSize(context, 380_000)
        composeTestRule
            .onNodeWithText(context.getString(R.string.smaller_before_after, before, after))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.smaller_text_note)).assertDoesNotExist()
    }

    @Test
    fun aPdfWhoseTextBecamePicturesSaysSo() {
        showScreen(
            DoneUiState(
                document = document,
                madeSmaller = MadeSmaller(sizeBeforeBytes = 4_200_000, textBecamePictures = true),
            ),
        )

        composeTestRule.onNodeWithText(text(R.string.smaller_text_note)).assertIsDisplayed()
    }

    @Test
    fun anyOtherPdfShowsNoSizeBefore() {
        showScreen(DoneUiState(document = document))

        composeTestRule.onNodeWithText("→", substring = true).assertDoesNotExist()
    }

    @Test
    fun onePageSaysPage() {
        showScreen(DoneUiState(document = document.copy(pageCount = 1)))

        val size = Formatter.formatShortFileSize(context, document.sizeBytes)
        val details = context.resources.getQuantityString(R.plurals.done_pages_and_size, 1, 1, size)
        composeTestRule.onNodeWithText(details).assertIsDisplayed()
    }

    @Test
    fun noWhatsAppButtonWithoutWhatsApp() {
        showScreen(DoneUiState(document = document))

        composeTestRule.onNodeWithText(text(R.string.share_on_whatsapp)).assertDoesNotExist()
        composeTestRule.onNodeWithText(text(R.string.share_on_whatsapp_business))
            .assertDoesNotExist()
    }

    @Test
    fun whatsAppButtonsSendTheirApp() {
        showScreen(
            DoneUiState(
                document = document,
                whatsAppApps = listOf(WhatsAppApp.WhatsApp, WhatsAppApp.Business),
            ),
        )

        assertEquals(
            DoneEvent.WhatsAppClick(WhatsAppApp.WhatsApp),
            tap(text(R.string.share_on_whatsapp)),
        )
        assertEquals(
            DoneEvent.WhatsAppClick(WhatsAppApp.Business),
            tap(text(R.string.share_on_whatsapp_business)),
        )
    }

    @Test
    fun eachButtonSendsItsEvent() {
        showScreen(DoneUiState(document = document))

        assertEquals(DoneEvent.ShareClick, tap(text(R.string.share)))
        assertEquals(DoneEvent.SeePdfClick, tap(text(R.string.see_pdf)))
        assertEquals(DoneEvent.SaveAsClick, tap(text(R.string.save_as)))
        assertEquals(DoneEvent.PrintClick, tap(text(R.string.print)))
        assertEquals(DoneEvent.MakeAnotherClick, tap(text(R.string.make_another)))
    }

    @Test
    fun tappingTheFirstPageOpensThePdf() {
        // The page picture replaced the big tick: it shows the PDF came out right (decision 033).
        showScreen(DoneUiState(document = document))

        composeTestRule.onNode(hasContentDescription(text(R.string.done_first_page)))
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()
        assertEquals(DoneEvent.SeePdfClick, events.last())
    }

    @Test
    fun theOldOpenButtonIsNowSeePdf() {
        showScreen(DoneUiState(document = document))

        composeTestRule.onNodeWithText(text(R.string.open)).assertDoesNotExist()
    }

    @Test
    fun aLockedPdfHasNoPrintButton() {
        // Android's print screen can't print a PDF locked with a password (decision 026).
        showScreen(DoneUiState(document = document.copy(isLocked = true)))

        composeTestRule.onNodeWithText(text(R.string.print)).assertDoesNotExist()
        assertEquals(DoneEvent.SeePdfClick, tap(text(R.string.see_pdf)))
    }

    @Test
    fun saveAsWaitsWhileACopyIsBeingSaved() {
        showScreen(DoneUiState(document = document, isSavingCopy = true))

        composeTestRule.onNode(hasScrollAction())
            .performScrollToNode(hasText(text(R.string.saving_copy)))
        composeTestRule.onNodeWithText(text(R.string.saving_copy)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(text(R.string.save_as)).assertDoesNotExist()
    }

    @Test
    fun nothingButNotesWhileThePdfIsRead() {
        showScreen(DoneUiState(document = null))

        composeTestRule.onNodeWithText(text(R.string.done_title)).assertDoesNotExist()
        composeTestRule.onNodeWithText(text(R.string.share)).assertDoesNotExist()
    }

    @Test
    fun copySavedNoteThenSaysItWasShown() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(DoneUiState(document = document, note = DoneNote.CopySaved))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(text(R.string.copy_saved)).assertIsDisplayed()

        // A long note stays for 10 seconds.
        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(DoneEvent.NoteShown in events)
    }

    @Test
    fun problemMessageThenSaysItWasShown() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(DoneUiState(document = document, error = AppError.StorageFull))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(text(R.string.error_storage_full)).assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(DoneEvent.ErrorShown in events)
    }
}
