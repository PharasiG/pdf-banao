package io.github.zav.pdfbanao.feature.create.photos

import android.content.Context
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.MadePdf
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.io.File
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
        val madePdf = MadePdf(file = File("output.pdf"), pageCount = 12, sizeBytes = 2_400_000)
        showScreen(SelectedPhotosUiState(photoUris = photos(12), madePdf = madePdf))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        val size = Formatter.formatShortFileSize(context, madePdf.sizeBytes)
        val note = context.resources.getQuantityString(R.plurals.pdf_ready, 12, 12, size)
        composeTestRule.onNodeWithText(note).assertIsDisplayed()

        // A long note stays for 10 seconds.
        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(SelectedPhotosEvent.PdfReadyShown in events)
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

    private fun pressPhoneBack() {
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }
        composeTestRule.waitForIdle()
    }
}
