package io.github.zav.pdfbanao.feature.create.arrange

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArrangePagesScreenTest {
    // An Activity rule (not just a Compose rule), so the tests can press the phone's Back button.
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<ArrangePagesEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun page(number: Int) = context.getString(R.string.page_number, number)

    private fun title(count: Int) =
        context.resources.getQuantityString(R.plurals.arrange_pages_title, count, count)

    private fun pageLimitNote() =
        context.resources.getQuantityString(R.plurals.page_limit, MAX_PHOTOS, MAX_PHOTOS)

    // Not real photos, so the pictures stay empty boxes. The tests check everything else.
    private fun pages(count: Int) =
        List(count) { PageItem(key = it.toLong(), PageSource("content://test/photo$it")) }

    private fun showScreen(state: ArrangePagesUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                ArrangePagesScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun titleSaysHowManyPages() {
        showScreen(ArrangePagesUiState(pages = pages(3)))

        composeTestRule.onNodeWithText(title(3)).assertIsDisplayed()
    }

    @Test
    fun titleUsesOnePageForASinglePage() {
        showScreen(ArrangePagesUiState(pages = pages(1)))

        composeTestRule.onNodeWithText(title(1)).assertIsDisplayed()
    }

    @Test
    fun showsOneNumberedPagePerPhotoWithHelp() {
        showScreen(ArrangePagesUiState(pages = pages(3)))

        composeTestRule.onNodeWithText(context.getString(R.string.arrange_pages_hint))
            .assertIsDisplayed()
        (1..3).forEach {
            composeTestRule.onNodeWithContentDescription(page(it)).assertIsDisplayed()
        }
        composeTestRule.onNodeWithContentDescription(page(4)).assertDoesNotExist()
    }

    @Test
    fun longListScrollsToTheLastPage() {
        showScreen(ArrangePagesUiState(pages = pages(MAX_PHOTOS)))

        composeTestRule.onNode(hasScrollAction())
            .performScrollToNode(hasContentDescription(page(MAX_PHOTOS)))

        composeTestRule.onNodeWithContentDescription(page(MAX_PHOTOS)).assertIsDisplayed()
    }

    @Test
    fun backArrowHasATalkBackLabelAndSendsBackClick() {
        showScreen(ArrangePagesUiState(pages = pages(2)))

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back))
            .assertIsDisplayed()
            .assertHasClickAction()
            .performClick()

        assertEquals(listOf(ArrangePagesEvent.BackClick), events)
    }

    @Test
    fun tappingAPageSendsPageClick() {
        showScreen(ArrangePagesUiState(pages = pages(3)))

        composeTestRule.onNodeWithContentDescription(page(2)).performClick()

        assertEquals(listOf(ArrangePagesEvent.PageClick(key = 1)), events)
    }

    @Test
    fun talkBackCanMoveAPageWithoutDragging() {
        showScreen(ArrangePagesUiState(pages = pages(3)))

        val actions = composeTestRule.onNodeWithContentDescription(page(2)).fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]
        assertEquals(
            listOf(
                context.getString(R.string.move_to_page, 1),
                context.getString(R.string.move_to_page, 3),
            ),
            actions.map { it.label },
        )
        composeTestRule.runOnUiThread { actions[1].action() }

        assertEquals(listOf(ArrangePagesEvent.MovePage(fromKey = 1, toKey = 2)), events)
    }

    @Test
    fun pageOptionsMoveAndDelete() {
        showScreen(ArrangePagesUiState(pages = pages(3), openPageKey = 1))

        composeTestRule.onNodeWithText(page(2)).assertIsDisplayed()
        tapOption(context.getString(R.string.move_to_page, 1))
        tapOption(context.getString(R.string.move_to_page, 3))
        tapOption(context.getString(R.string.delete_page))

        assertEquals(
            listOf(
                ArrangePagesEvent.MovePage(fromKey = 1, toKey = 0),
                ArrangePagesEvent.MovePage(fromKey = 1, toKey = 2),
                ArrangePagesEvent.DeletePage(key = 1),
            ),
            events,
        )
    }

    @Test
    fun pageOptionsTurnCropReplaceAndColours() {
        showScreen(ArrangePagesUiState(pages = pages(3), openPageKey = 2))

        tapOption(context.getString(R.string.turn_right))
        tapOption(context.getString(R.string.crop))
        tapOption(context.getString(R.string.filter_black_and_white))
        tapOption(context.getString(R.string.filter_for_all_pages))
        tapOption(context.getString(R.string.replace_photo))

        assertEquals(
            listOf(
                ArrangePagesEvent.TurnRight(key = 2),
                ArrangePagesEvent.CropClick(key = 2),
                ArrangePagesEvent.FilterChange(key = 2, filter = PageFilter.BlackAndWhite),
                ArrangePagesEvent.FilterForAll(PageFilter.Original),
                ArrangePagesEvent.ReplaceClick(key = 2),
            ),
            events,
        )
    }

    @Test
    fun thePagesOwnColoursAreTicked() {
        val grey = pages(2).map { it.copy(source = it.source.copy(filter = PageFilter.Grey)) }
        showScreen(ArrangePagesUiState(pages = grey, openPageKey = 0))

        composeTestRule.onNodeWithText(context.getString(R.string.filter_grey)).assertIsSelected()
        composeTestRule.onNodeWithText(context.getString(R.string.filter_original))
            .assertIsNotSelected()
    }

    @Test
    fun theFirstPageCantMoveEarlier() {
        showScreen(ArrangePagesUiState(pages = pages(3), openPageKey = 0))

        composeTestRule.onNodeWithText(
            context.getString(R.string.move_to_page, 2),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.move_to_page, 0))
            .assertDoesNotExist()
    }

    @Test
    fun deletedNoteOffersUndo() {
        composeTestRule.mainClock.autoAdvance = false
        val deleted = DeletedPage(pages(3)[1], index = 1)
        showScreen(ArrangePagesUiState(pages = pages(3).minus(deleted.item), deletedPage = deleted))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(context.getString(R.string.page_deleted, 2))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.undo)).performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000)

        assertEquals(
            listOf(ArrangePagesEvent.UndoDelete, ArrangePagesEvent.DeletedNoteShown),
            events,
        )
    }

    @Test
    fun saysWhenSomePhotosWereLeftOut() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(ArrangePagesUiState(pages = pages(MAX_PHOTOS), showPageLimit = true))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(pageLimitNote()).assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(ArrangePagesEvent.NoteShown in events)
    }

    @Test
    fun addMoreSendsAddMoreClick() {
        showScreen(ArrangePagesUiState(pages = pages(2)))

        composeTestRule.onNodeWithText(context.getString(R.string.add_more)).performClick()

        assertEquals(listOf(ArrangePagesEvent.AddMoreClick), events)
    }

    @Test
    fun withNoPagesMakePdfIsOffAndItSaysWhatToDo() {
        showScreen(ArrangePagesUiState(pages = emptyList()))

        composeTestRule.onNodeWithText(context.getString(R.string.arrange_no_pages))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.make_pdf)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.add_more)).assertIsEnabled()
    }

    @Test
    fun makePdfButtonSendsMakePdfClick() {
        showScreen(ArrangePagesUiState(pages = pages(MAX_PHOTOS)))

        // The button stays at the bottom, even with a long list.
        composeTestRule.onNodeWithText(context.getString(R.string.make_pdf))
            .assertIsDisplayed()
            .performClick()

        assertEquals(listOf(ArrangePagesEvent.MakePdfClick), events)
    }

    @Test
    fun whileMakingThePdfShowsWhichPageInsteadOfTheList() {
        showScreen(makingState(JobProgress(current = 7, total = 30)))

        composeTestRule.onNodeWithText(context.getString(R.string.making_pdf)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.progress_page_of, 7, 30))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(page(1)).assertDoesNotExist()
        composeTestRule.onNodeWithText(context.getString(R.string.make_pdf)).assertDoesNotExist()
    }

    @Test
    fun cancelButtonSendsCancelClick() {
        showScreen(makingState(progress = null))

        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(listOf(ArrangePagesEvent.CancelClick), events)
    }

    @Test
    fun phoneBackButtonCancelsWhileMakingThePdf() {
        showScreen(makingState(JobProgress(current = 2, total = 30)))

        pressPhoneBack()

        assertEquals(listOf(ArrangePagesEvent.CancelClick), events)
    }

    @Test
    fun nameDialogStartsWithTheSuggestedNameAllSelected() {
        showScreen(ArrangePagesUiState(pages = pages(2), suggestedName = SUGGESTED_NAME))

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
        showScreen(ArrangePagesUiState(pages = pages(2), suggestedName = SUGGESTED_NAME))

        // The text is selected, so typing replaces it.
        composeTestRule.onNode(hasSetTextAction()).performTextInput("School form")
        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(ArrangePagesEvent.NameConfirm("School form")), events)
    }

    @Test
    fun theNameIsOneLine() {
        showScreen(ArrangePagesUiState(pages = pages(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNode(hasSetTextAction()).performTextInput("School\nform")
        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(ArrangePagesEvent.NameConfirm("Schoolform")), events)
    }

    @Test
    fun makePdfInTheDialogKeepsTheSuggestedName() {
        showScreen(ArrangePagesUiState(pages = pages(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNode(dialogMakePdfButton()).performClick()

        assertEquals(listOf(ArrangePagesEvent.NameConfirm(SUGGESTED_NAME)), events)
    }

    @Test
    fun cancelInTheDialogSendsNameDismiss() {
        showScreen(ArrangePagesUiState(pages = pages(2), suggestedName = SUGGESTED_NAME))

        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(listOf(ArrangePagesEvent.NameDismiss), events)
    }

    @Test
    fun permissionNoteHasASettingsButton() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(ArrangePagesUiState(pages = pages(2), showPermissionNeeded = true))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(context.getString(R.string.storage_permission_needed))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.settings)).performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000)

        assertEquals(
            listOf(ArrangePagesEvent.AppSettingsClick, ArrangePagesEvent.NoteShown),
            events,
        )
    }

    @Test
    fun problemMessageSaysWhatToDoThenSaysItWasShown() {
        composeTestRule.mainClock.autoAdvance = false
        showScreen(ArrangePagesUiState(pages = pages(2), error = AppError.FileNotFound))

        composeTestRule.mainClock.advanceTimeBy(1_000)
        composeTestRule.onNodeWithText(context.getString(R.string.error_file_not_found))
            .assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(15_000)
        assertTrue(ArrangePagesEvent.ErrorShown in events)
    }

    private fun makingState(progress: JobProgress?) = ArrangePagesUiState(
        pages = pages(30),
        isMakingPdf = true,
        progress = progress,
    )

    /** Scrolls the page options to [label] and taps it. */
    private fun tapOption(label: String) {
        composeTestRule.onNodeWithText(label).performScrollTo().performClick()
    }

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
