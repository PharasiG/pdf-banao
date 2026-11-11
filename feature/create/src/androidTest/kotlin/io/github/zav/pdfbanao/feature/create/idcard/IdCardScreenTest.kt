package io.github.zav.pdfbanao.feature.create.idcard

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class IdCardScreenTest {
    // An Activity rule (not just a Compose rule), so the tests can press the phone's Back button.
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<IdCardEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    // Not real photos, so the pictures stay empty boxes. The tests check everything else.
    private val front = PageSource("content://test/front")
    private val back = PageSource("content://test/back")

    private fun text(id: Int) = context.getString(id)

    private fun showScreen(state: IdCardUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                IdCardScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun anEmptyCardOffersTheGalleryOrTheCameraForEachSide() {
        showScreen(IdCardUiState())

        composeTestRule.onNodeWithText(text(R.string.id_card_front)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.id_card_back)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.id_card_back_hint)).assertIsDisplayed()
        val gallery = composeTestRule.onAllNodesWithText(text(R.string.id_card_from_gallery))
        val camera = composeTestRule.onAllNodesWithText(text(R.string.home_scan))
        gallery[0].performClick()
        camera[1].performScrollTo().performClick()

        assertEquals(
            listOf(
                IdCardEvent.FromGalleryClick(CardSide.Front),
                IdCardEvent.ScanClick(CardSide.Back),
            ),
            events,
        )
    }

    @Test
    fun makePdfNeedsTheFront() {
        showScreen(IdCardUiState(back = back))

        composeTestRule.onNodeWithText(text(R.string.make_pdf)).assertIsNotEnabled()
    }

    @Test
    fun withTheFrontMakePdfCanBeTapped() {
        showScreen(IdCardUiState(front = front))

        composeTestRule.onNodeWithText(text(R.string.make_pdf)).assertIsEnabled().performClick()

        assertEquals(listOf(IdCardEvent.MakePdfClick), events)
    }

    @Test
    fun anAddedSideCanBeTurnedCutChangedOrRemoved() {
        showScreen(IdCardUiState(front = front))

        composeTestRule.onNodeWithText(text(R.string.turn_right)).performClick()
        composeTestRule.onNodeWithText(text(R.string.crop)).performClick()
        composeTestRule.onNodeWithText(text(R.string.id_card_change)).performClick()
        composeTestRule.onNodeWithText(text(R.string.id_card_remove)).performClick()

        assertEquals(
            listOf(
                IdCardEvent.TurnRight(CardSide.Front),
                IdCardEvent.CropClick(CardSide.Front),
                IdCardEvent.RemoveClick(CardSide.Front),
            ),
            events,
        )
    }

    @Test
    fun changeOffersTheGalleryAndTheCameraAgain() {
        showScreen(IdCardUiState(front = front, back = back))

        composeTestRule.onAllNodesWithText(text(R.string.id_card_change))[1]
            .performScrollTo()
            .performClick()
        composeTestRule.onNodeWithText(text(R.string.home_scan)).performClick()

        assertEquals(listOf(IdCardEvent.ScanClick(CardSide.Back)), events)
    }

    @Test
    fun withASideThePageAndMakeBiggerAreShown() {
        showScreen(IdCardUiState(front = front))

        composeTestRule.onNodeWithContentDescription(text(R.string.id_card_page_description))
            .performScrollTo()
            .assertIsDisplayed()
        val makeBigger = composeTestRule.onNode(
            isToggleable() and hasText(text(R.string.id_card_make_bigger)),
        )
        makeBigger.performScrollTo().assertIsOff().performClick()

        assertEquals(listOf(IdCardEvent.MakeBiggerChange(true)), events)
    }

    @Test
    fun makeBiggerShowsItIsOn() {
        showScreen(IdCardUiState(front = front, makeBigger = true))

        composeTestRule.onNode(
            isToggleable() and hasText(text(R.string.id_card_make_bigger)),
        ).performScrollTo().assertIsOn()
    }

    @Test
    fun theLeaveQuestionOffersStayOrLeave() {
        showScreen(IdCardUiState(front = front, showLeaveQuestion = true))

        composeTestRule.onNodeWithText(text(R.string.leave_message)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.leave_stay)).performClick()
        composeTestRule.onNodeWithText(text(R.string.leave_leave)).performClick()

        assertEquals(listOf(IdCardEvent.LeaveDismiss, IdCardEvent.LeaveConfirm), events)
    }

    @Test
    fun thePhonesBackButtonSendsBackClick() {
        showScreen(IdCardUiState(front = front))
        // The screen's Back handler is only there once the screen has been drawn.
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(IdCardEvent.BackClick), events)
    }

    @Test
    fun whileMakingBackCancels() {
        showScreen(IdCardUiState(front = front, isMakingPdf = true, progress = JobProgress(1, 2)))

        composeTestRule.onNodeWithText(text(R.string.making_pdf)).assertIsDisplayed()
        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(IdCardEvent.CancelClick), events)
    }

    @Test
    fun theNameDialogMakesThePdf() {
        showScreen(IdCardUiState(front = front, suggestedName = "ID_card_16-Oct-2026_14-30"))

        composeTestRule.onNode(
            hasText(text(R.string.make_pdf)) and hasClickAction() and hasAnyAncestor(isDialog()),
        )
            .performClick()

        assertEquals(listOf(IdCardEvent.NameConfirm("ID_card_16-Oct-2026_14-30")), events)
    }
}
