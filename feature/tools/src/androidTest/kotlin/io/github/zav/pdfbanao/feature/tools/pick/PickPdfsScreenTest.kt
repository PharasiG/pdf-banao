package io.github.zav.pdfbanao.feature.tools.pick

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.PdfTool
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PickPdfsScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<PickPdfsEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not real PDFs, so the pictures show the PDF icon.
    private val bills = pdf(1, "Bills.pdf")
    private val marksheet = pdf(2, "Marksheet.pdf")

    private fun pdf(
        id: Long,
        name: String,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://test/$id",
        name = name,
        sizeBytes = 245_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(state: PickPdfsUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                PickPdfsScreen(state = state, onEvent = { events += it })
            }
        }
    }

    private fun stateFor(
        tool: PdfTool,
        vararg documents: PdfDocumentInfo,
    ) = PickPdfsUiState(tool = tool, documents = documents.toList(), isLoading = false)

    @Test
    fun aToolForOnePdfSaysPickAPdfAndATapPicksIt() {
        showScreen(stateFor(PdfTool.MakeSmaller, bills, marksheet))

        composeTestRule.onNodeWithText(text(R.string.tool_make_smaller)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.pick_one)).assertIsDisplayed()
        composeTestRule.onAllNodesWithText(text(R.string.next)).assertCountEquals(0)
        composeTestRule.onNodeWithText("Bills.pdf").performClick()

        assertEquals(listOf(PickPdfsEvent.PdfClick(bills)), events)
    }

    @Test
    fun pickFromYourPhoneIsABigButton() {
        showScreen(stateFor(PdfTool.MakeSmaller, bills))

        composeTestRule.onNode(hasText(text(R.string.pick_from_phone)) and hasClickAction())
            .performClick()

        assertEquals(listOf(PickPdfsEvent.FromPhoneClick), events)
    }

    @Test
    fun withoutPdfsItSaysHowToFindOne() {
        showScreen(stateFor(PdfTool.MakeSmaller))

        composeTestRule.onNodeWithText(text(R.string.pick_no_pdfs)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.pick_from_phone)).assertIsDisplayed()
    }

    @Test
    fun joinSaysHowManyAndNextWaitsForEnough() {
        showScreen(stateFor(PdfTool.Join, bills, marksheet).copy(selectedIds = listOf(1)))

        composeTestRule.onNodeWithText(text(R.string.pick_many)).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.pick_many_hint, 2, 2),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("Bills.pdf").assertIsSelected()
        composeTestRule.onNode(hasText(text(R.string.next)) and hasClickAction())
            .assertIsNotEnabled()
        composeTestRule.onNodeWithText("Marksheet.pdf").performClick()

        assertEquals(listOf(PickPdfsEvent.PdfClick(marksheet)), events)
    }

    @Test
    fun withEnoughChosenNextGoesOn() {
        showScreen(stateFor(PdfTool.Join, bills, marksheet).copy(selectedIds = listOf(2, 1)))

        composeTestRule.onNode(hasText(text(R.string.next)) and hasClickAction())
            .assertIsEnabled()
            .performClick()

        assertEquals(listOf(PickPdfsEvent.NextClick), events)
    }

    @Test
    fun aLockedPdfNoteSaysToRemoveItsPasswordFirst() {
        val locked = bills.copy(isLocked = true)
        showScreen(stateFor(PdfTool.MakeSmaller, locked).copy(refusedPdf = locked))

        composeTestRule.onNodeWithText(context.getString(R.string.pick_locked, "Bills.pdf"))
            .assertIsDisplayed()
    }

    @Test
    fun lockWithPasswordSaysAPdfAlreadyHasOne() {
        val locked = bills.copy(isLocked = true)
        showScreen(stateFor(PdfTool.Lock, locked).copy(refusedPdf = locked))

        composeTestRule.onNodeWithText(context.getString(R.string.pick_already_locked, "Bills.pdf"))
            .assertIsDisplayed()
    }

    @Test
    fun removePasswordAsksForALockedPdfAndSaysWhenOneHasNoPassword() {
        showScreen(stateFor(PdfTool.Unlock).copy(refusedPdf = bills))

        composeTestRule.onNodeWithText(text(R.string.pick_one_locked)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.pick_no_locked_pdfs)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.pick_not_locked, "Bills.pdf"))
            .assertIsDisplayed()
    }

    @Test
    fun theBackArrowGoesBack() {
        showScreen(stateFor(PdfTool.MakeSmaller, bills))

        composeTestRule.onNodeWithContentDescription(text(R.string.back)).performClick()

        assertEquals(listOf(PickPdfsEvent.BackClick), events)
    }
}
