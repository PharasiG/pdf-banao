package io.github.zav.pdfbanao.feature.library

import android.content.Context
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryScreenTest {
    // An Activity rule (not just a Compose rule), so the tests can press the phone's Back button.
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<LibraryEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not real PDFs, so the pictures show the PDF icon. The tests check everything else.
    private val bills = pdf(1, "Bills.pdf")
    private val aadhaar = pdf(2, "Aadhaar.pdf")

    /** A locked PDF opened from elsewhere: its pages can't be counted. */
    private val statement = pdf(3, "Statement.pdf").copy(
        pageCount = 0,
        isLocked = true,
        isImported = true,
    )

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

    private fun showScreen(state: LibraryUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                LibraryScreen(state = state, onEvent = { events += it })
            }
        }
    }

    private fun stateWith(vararg documents: PdfDocumentInfo) = LibraryUiState(
        documents = documents.toList(),
        totalCount = documents.size,
        isLoading = false,
    )

    private fun dialogButton(label: String) =
        composeTestRule.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))

    // The list

    @Test
    fun eachPdfShowsItsNamePagesAndSizeAndATapOpensIt() {
        showScreen(stateWith(bills))

        val details = context.resources.getQuantityString(
            R.plurals.done_pages_and_size,
            3,
            3,
            Formatter.formatShortFileSize(context, 245_000),
        )
        composeTestRule.onNodeWithText(details).assertIsDisplayed()
        composeTestRule.onNodeWithText("Bills.pdf").performClick()

        assertEquals(listOf(LibraryEvent.OpenClick(bills)), events)
    }

    @Test
    fun withoutPdfsItSaysWhereTheyWillShow() {
        showScreen(LibraryUiState(isLoading = false))

        composeTestRule.onNodeWithText(text(R.string.library_empty)).assertIsDisplayed()
    }

    @Test
    fun typingInTheSearchBoxSendsTheWords() {
        showScreen(stateWith(bills))

        composeTestRule.onNode(hasSetTextAction()).performTextInput("bill")

        assertEquals(listOf(LibraryEvent.QueryChange("bill")), events)
    }

    @Test
    fun aSearchWithoutResultsSaysSoAndCanBeCleared() {
        showScreen(LibraryUiState(totalCount = 1, isLoading = false, query = "xyz"))

        composeTestRule.onNodeWithText(context.getString(R.string.library_no_results, "xyz"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            text(R.string.library_clear_search),
        ).performClick()

        assertEquals(listOf(LibraryEvent.QueryChange("")), events)
    }

    @Test
    fun theOrderButtonOffersTheThreeOrders() {
        showScreen(stateWith(bills))

        composeTestRule.onNodeWithText(text(R.string.library_sort_newest)).performClick()
        composeTestRule.onNodeWithText(text(R.string.library_sort_biggest)).performClick()

        assertEquals(listOf(LibraryEvent.SortChange(PdfSort.Biggest)), events)
    }

    @Test
    fun theBackArrowGoesBack() {
        showScreen(stateWith(bills))

        composeTestRule.onNodeWithContentDescription(text(R.string.back)).performClick()

        assertEquals(listOf(LibraryEvent.BackClick), events)
    }

    // Each PDF's menu (task 3.2)

    @Test
    fun theMenuHasEveryActionForThatPdf() {
        showScreen(stateWith(bills, aadhaar))
        val more = context.getString(R.string.library_more_for, "Bills.pdf")
        val actions = listOf(
            R.string.open to LibraryEvent.OpenClick(bills),
            R.string.share to LibraryEvent.ShareClick(bills),
            R.string.change_name to LibraryEvent.ChangeNameClick(bills),
            R.string.save_as to LibraryEvent.SaveAsClick(bills),
            R.string.details to LibraryEvent.DetailsClick(bills),
            R.string.delete to LibraryEvent.DeleteClick(bills),
        )

        actions.forEach { (label, _) ->
            composeTestRule.onNodeWithContentDescription(more).performClick()
            composeTestRule.onNodeWithText(text(label)).performClick()
        }

        assertEquals(actions.map { it.second }, events)
    }

    @Test
    fun changeNameStartsWithTheNameWithoutPdf() {
        showScreen(stateWith(bills).copy(renaming = bills))

        composeTestRule.onNodeWithText("Bills").assertIsDisplayed()
        dialogButton(text(R.string.save)).performClick()

        assertEquals(listOf(LibraryEvent.ChangeNameConfirm("Bills")), events)
    }

    @Test
    fun deletingOnePdfNamesIt() {
        showScreen(stateWith(bills).copy(deleting = listOf(bills)))

        composeTestRule.onNodeWithText(
            context.getString(R.string.delete_pdf_named_message, "Bills.pdf"),
        )
            .assertIsDisplayed()
        dialogButton(text(R.string.delete)).performClick()

        assertEquals(listOf(LibraryEvent.DeleteConfirm), events)
    }

    @Test
    fun deletingSeveralPdfsCountsThem() {
        showScreen(stateWith(bills, aadhaar).copy(deleting = listOf(bills, aadhaar)))

        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.delete_pdfs_title, 2, 2),
        )
            .assertIsDisplayed()
        dialogButton(text(R.string.cancel)).performClick()

        assertEquals(listOf(LibraryEvent.DeleteDismiss), events)
    }

    @Test
    fun detailsShowWhereThePdfIs() {
        showScreen(stateWith(bills).copy(details = bills))

        composeTestRule.onNodeWithText(text(R.string.done_saved_in)).assertIsDisplayed()
        dialogButton(text(R.string.close)).performClick()

        assertEquals(listOf(LibraryEvent.DetailsDismiss), events)
    }

    // PDFs opened from elsewhere (task 3.4)

    @Test
    fun openAPdfIsABigButton() {
        showScreen(stateWith(bills))

        composeTestRule.onNodeWithText(text(R.string.open_a_pdf)).performClick()

        assertEquals(listOf(LibraryEvent.OpenAPdfClick), events)
    }

    @Test
    fun openAPdfIsThereWithoutPdfsToo() {
        showScreen(LibraryUiState(isLoading = false))

        composeTestRule.onNodeWithText(text(R.string.open_a_pdf)).assertIsDisplayed()
    }

    @Test
    fun aLockedPdfSaysLockedInsteadOfPages() {
        showScreen(stateWith(statement))

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.locked_and_size,
                Formatter.formatShortFileSize(context, 245_000),
            ),
        ).assertIsDisplayed()
    }

    @Test
    fun aPdfOpenedFromElsewhereCanOnlyBeRemovedFromTheList() {
        showScreen(stateWith(statement))
        val more = context.getString(R.string.library_more_for, "Statement.pdf")

        composeTestRule.onNodeWithContentDescription(more).performClick()

        composeTestRule.onAllNodesWithText(text(R.string.change_name)).assertCountEquals(0)
        composeTestRule.onAllNodesWithText(text(R.string.delete)).assertCountEquals(0)
        composeTestRule.onNodeWithText(text(R.string.remove_from_list)).performClick()
        assertEquals(listOf(LibraryEvent.DeleteClick(statement)), events)
    }

    @Test
    fun removingSaysTheFileStays() {
        showScreen(stateWith(statement).copy(deleting = listOf(statement)))

        composeTestRule.onNodeWithText(text(R.string.remove_pdf_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.remove_pdf_named_message, "Statement.pdf"),
        ).assertIsDisplayed()
        dialogButton(text(R.string.remove)).performClick()

        assertEquals(listOf(LibraryEvent.DeleteConfirm), events)
    }

    @Test
    fun deletingSomePdfsOpenedFromElsewhereSaysWhatHappensToEach() {
        showScreen(stateWith(bills, statement).copy(deleting = listOf(bills, statement)))

        composeTestRule.onNodeWithText(text(R.string.delete_some_pdfs_message)).assertIsDisplayed()
        dialogButton(text(R.string.delete)).assertIsDisplayed()
    }

    @Test
    fun detailsOfAPdfOpenedFromElsewhereSayWhenItWasAdded() {
        showScreen(stateWith(statement).copy(details = statement))

        val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(context.resources.configuration.locales[0])
            .withZone(ZoneId.systemDefault())
            .format(statement.createdAt)
        composeTestRule.onNodeWithText(context.getString(R.string.library_added_on, date))
            .assertIsDisplayed()
        composeTestRule.onAllNodesWithText(text(R.string.done_saved_in)).assertCountEquals(0)
    }

    @Test
    fun whileChoosingOpenAPdfIsHidden() {
        showScreen(stateWith(bills).copy(selectedIds = setOf(bills.id)))

        composeTestRule.onAllNodesWithText(text(R.string.open_a_pdf)).assertCountEquals(0)
    }

    // Choosing several PDFs

    @Test
    fun aLongPressChoosesThePdf() {
        showScreen(stateWith(bills))

        composeTestRule.onNodeWithText("Bills.pdf").performTouchInput { longClick() }

        assertEquals(listOf(LibraryEvent.LongClick(bills)), events)
    }

    @Test
    fun whileChoosingATapChoosesAndTheBottomBarSharesOrDeletes() {
        showScreen(stateWith(bills, aadhaar).copy(selectedIds = setOf(bills.id)))

        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.library_selected, 1, 1),
        )
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Bills.pdf").assertIsSelected()
        composeTestRule.onNodeWithText("Aadhaar.pdf").performClick()
        composeTestRule.onNodeWithText(text(R.string.share)).performClick()
        composeTestRule.onNodeWithText(text(R.string.delete)).performClick()
        composeTestRule.onNodeWithContentDescription(
            text(R.string.library_stop_selecting),
        ).performClick()

        assertEquals(
            listOf(
                LibraryEvent.SelectionToggle(aadhaar),
                LibraryEvent.SelectionShareClick,
                LibraryEvent.SelectionDeleteClick,
                LibraryEvent.SelectionClear,
            ),
            events,
        )
    }

    @Test
    fun whileChoosingThePhonesBackButtonStopsChoosing() {
        showScreen(stateWith(bills).copy(selectedIds = setOf(bills.id)))
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(LibraryEvent.SelectionClear), events)
    }

    @Test
    fun theLastPdfScrollsUpAboveOpenAPdf() {
        // The list's last PDF can scroll up above the floating button, ⋮ button and all (task
        // 5.2: the accessibility checks can't see this, as covered icons aren't text).
        val many = List(12) { pdf(it.toLong() + 1, "Bill ${it + 1}.pdf") }
        showScreen(LibraryUiState(documents = many, totalCount = many.size, isLoading = false))

        composeTestRule.onNode(hasScrollToIndexAction()).performScrollToIndex(many.size + 1)
        composeTestRule.onNode(hasScrollToIndexAction()).performTouchInput { swipeUp() }

        val button = composeTestRule.onNodeWithText(text(R.string.open_a_pdf))
            .fetchSemanticsNode().boundsInRoot
        val lastMenu = composeTestRule
            .onNodeWithContentDescription(
                context.getString(R.string.library_more_for, "Bill 12.pdf"),
            )
            .fetchSemanticsNode().boundsInRoot
        assertFalse("$lastMenu is under $button", lastMenu.overlaps(button))
    }
}
