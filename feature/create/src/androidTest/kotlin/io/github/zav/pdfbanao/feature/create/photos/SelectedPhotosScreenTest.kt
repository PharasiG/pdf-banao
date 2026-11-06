package io.github.zav.pdfbanao.feature.create.photos

import android.content.Context
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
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
class SelectedPhotosScreenTest {
    // An Activity rule (not just a Compose rule), so the tests can press the phone's Back button.
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SelectedPhotosEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun page(number: Int) = context.getString(R.string.page_number, number)

    private fun title(count: Int) =
        context.resources.getQuantityString(R.plurals.selected_photos_title, count, count)

    private fun leftOutNote() = context.resources.getQuantityString(
        R.plurals.selected_photos_left_out,
        MAX_PHOTOS,
        MAX_PHOTOS,
    )

    // Not real photos, so the pictures stay empty boxes. The tests check everything else.
    private fun photos(count: Int) = List(count) { "content://test/photo$it" }

    private fun showScreen(state: SelectedPhotosUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                SelectedPhotosScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun titleSaysHowManyPhotosWerePicked() {
        showScreen(SelectedPhotosUiState(photoUris = photos(3)))

        composeTestRule.onNodeWithText(title(3)).assertIsDisplayed()
    }

    @Test
    fun titleUsesOnePhotoForASinglePhoto() {
        showScreen(SelectedPhotosUiState(photoUris = photos(1)))

        composeTestRule.onNodeWithText(title(1)).assertIsDisplayed()
    }

    @Test
    fun showsOneNumberedRowPerPhoto() {
        showScreen(SelectedPhotosUiState(photoUris = photos(3)))

        (1..3).forEach { composeTestRule.onNodeWithText(page(it)).assertIsDisplayed() }
        composeTestRule.onNodeWithText(page(4)).assertDoesNotExist()
    }

    @Test
    fun longListScrollsToTheLastPhoto() {
        showScreen(SelectedPhotosUiState(photoUris = photos(MAX_PHOTOS)))

        composeTestRule.onNode(hasScrollAction()).performScrollToNode(hasText(page(MAX_PHOTOS)))

        composeTestRule.onNodeWithText(page(MAX_PHOTOS)).assertIsDisplayed()
    }

    @Test
    fun backArrowHasATalkBackLabelAndSendsBackClick() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2)))

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back))
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()

        assertEquals(listOf(SelectedPhotosEvent.BackClick), events)
    }

    @Test
    fun saysWhenSomePhotosWereLeftOut() {
        showScreen(SelectedPhotosUiState(photoUris = photos(MAX_PHOTOS), someLeftOut = true))

        val note = leftOutNote()
        composeTestRule.onNodeWithText(note).assertIsDisplayed()
    }

    @Test
    fun noNoteWhenNoPhotosWereLeftOut() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2)))

        val note = leftOutNote()
        composeTestRule.onNodeWithText(note).assertDoesNotExist()
    }

    @Test
    fun makePdfButtonSendsMakePdfClick() {
        showScreen(SelectedPhotosUiState(photoUris = photos(MAX_PHOTOS)))

        // The button stays at the bottom, even with a long list.
        composeTestRule.onNodeWithText(context.getString(R.string.make_pdf))
            .assertIsDisplayed()
            .performClick()

        assertEquals(listOf(SelectedPhotosEvent.MakePdfClick), events)
    }

    @Test
    fun whileMakingThePdfShowsWhichPageInsteadOfTheList() {
        showScreen(makingState(JobProgress(current = 7, total = 30)))

        composeTestRule.onNodeWithText(context.getString(R.string.making_pdf)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.progress_page_of, 7, 30))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(page(1)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.make_pdf)).assertDoesNotExist()
    }

    @Test
    fun cancelButtonSendsCancelClick() {
        showScreen(makingState(progress = null))

        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(listOf(SelectedPhotosEvent.CancelClick), events)
    }

    @Test
    fun phoneBackButtonCancelsWhileMakingThePdf() {
        showScreen(makingState(JobProgress(current = 2, total = 30)))

        pressPhoneBack()

        assertEquals(listOf(SelectedPhotosEvent.CancelClick), events)
    }

    @Test
    fun pdfReadyNoteSaysPagesAndSizeThenSaysItWasShown() {
        composeTestRule.mainClock.autoAdvance = false
        val savedPdf = PdfDocumentInfo(
            id = 1,
            uri = "content://test/pdf",
            name = "Bills.pdf",
            sizeBytes = 2_400_000,
            pageCount = 12,
            createdAt = Instant.EPOCH,
            isLocked = false,
        )
        showScreen(SelectedPhotosUiState(photoUris = photos(12), savedPdf = savedPdf))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        val size = Formatter.formatShortFileSize(context, savedPdf.sizeBytes)
        val note = context.resources.getQuantityString(R.plurals.pdf_ready, 12, 12, size)
        composeTestRule.onNodeWithText(note).assertIsDisplayed()

        // A long note stays for 10 seconds.
        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(SelectedPhotosEvent.NoteShown in events)
    }

    @Test
    fun nameDialogStartsWithTheSuggestedNameAllSelected() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNodeWithText(context.getString(R.string.name_dialog_title))
            .assertIsDisplayed()
        composeTestRule.onNode(hasSetTextAction())
            .assertTextContains(SUGGESTED_NAME)
            .assert(
                SemanticsMatcher.expectValue(
                    SemanticsProperties.TextSelectionRange,
                    TextRange(0, SUGGESTED_NAME.length),
                ),
            )
    }

    @Test
    fun typingReplacesTheSuggestedName() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2), suggestedName = SUGGESTED_NAME))

        // The text is selected, so typing replaces it.
        composeTestRule.onNode(hasSetTextAction()).performTextInput("School form")
        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(SelectedPhotosEvent.NameConfirm("School form")), events)
    }

    @Test
    fun theNameIsOneLine() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNode(hasSetTextAction()).performTextInput("School\nform")
        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(SelectedPhotosEvent.NameConfirm("Schoolform")), events)
    }

    @Test
    fun makePdfInTheDialogKeepsTheSuggestedName() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(SelectedPhotosEvent.NameConfirm(SUGGESTED_NAME)), events)
    }

    @Test
    fun cancelInTheDialogSendsNameDismiss() {
        showScreen(SelectedPhotosUiState(photoUris = photos(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(listOf(SelectedPhotosEvent.NameDismiss), events)
    }

    @Test
    fun permissionNoteHasASettingsButton() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(SelectedPhotosUiState(photoUris = photos(2), showPermissionNeeded = true))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(context.getString(R.string.storage_permission_needed))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings)).performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000)

        assertEquals(
            listOf(SelectedPhotosEvent.AppSettingsClick, SelectedPhotosEvent.NoteShown),
            events,
        )
    }

    @Test
    fun problemMessageSaysWhatToDoThenSaysItWasShown() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(SelectedPhotosUiState(photoUris = photos(2), error = AppError.FileNotFound))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(context.getString(R.string.error_file_not_found))
            .assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(SelectedPhotosEvent.ErrorShown in events)
    }

    private fun makingState(progress: JobProgress?) = SelectedPhotosUiState(
        photoUris = photos(30),
        isMakingPdf = true,
        progress = progress,
    )

    // The screen behind the dialog has a "Make PDF" button too.
    private fun dialogMakePdfButton() =
        hasText(context.getString(R.string.make_pdf)) and hasClickAction() and
            hasAnyAncestor(isDialog())

    private fun pressPhoneBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }

    private companion object {
        const val SUGGESTED_NAME = "PDF_Banao_16-Oct-2026_14-30"
    }
}
