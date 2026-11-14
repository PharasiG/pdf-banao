package io.github.zav.pdfbanao.feature.library

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LibraryScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<LibraryEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not real PDFs, so the pictures show the PDF icon. The tests check everything else.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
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

    private fun listOf(vararg documents: PdfDocumentInfo) = LibraryUiState(
        documents = documents.toList(),
        totalCount = documents.size,
        isLoading = false,
    )

    @Test
    fun eachPdfShowsItsNamePagesAndSizeAndATapOpensIt() {
        showScreen(listOf(bills))

        val details = context.resources.getQuantityString(
            R.plurals.done_pages_and_size,
            3,
            3,
            android.text.format.Formatter.formatShortFileSize(context, 245_000),
        )
        composeTestRule.onNodeWithText(details).assertIsDisplayed()
        composeTestRule.onNodeWithText("Bills.pdf").performClick()

        assertEquals(kotlin.collections.listOf(LibraryEvent.DocumentClick(bills)), events)
    }

    @Test
    fun withoutPdfsItSaysWhereTheyWillShow() {
        showScreen(LibraryUiState(isLoading = false))

        composeTestRule.onNodeWithText(text(R.string.library_empty)).assertIsDisplayed()
    }

    @Test
    fun typingInTheSearchBoxSendsTheWords() {
        showScreen(listOf(bills))

        composeTestRule.onNode(hasSetTextAction()).performTextInput("bill")

        assertEquals(kotlin.collections.listOf(LibraryEvent.QueryChange("bill")), events)
    }

    @Test
    fun aSearchWithoutResultsSaysSoAndCanBeCleared() {
        showScreen(LibraryUiState(totalCount = 1, isLoading = false, query = "xyz"))

        composeTestRule.onNodeWithText(context.getString(R.string.library_no_results, "xyz"))
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            text(R.string.library_clear_search),
        ).performClick()

        assertEquals(kotlin.collections.listOf(LibraryEvent.QueryChange("")), events)
    }

    @Test
    fun theOrderButtonOffersTheThreeOrders() {
        showScreen(listOf(bills))

        composeTestRule.onNodeWithText(text(R.string.library_sort_newest)).performClick()
        composeTestRule.onNodeWithText(text(R.string.library_sort_biggest)).performClick()

        assertEquals(kotlin.collections.listOf(LibraryEvent.SortChange(PdfSort.Biggest)), events)
    }

    @Test
    fun theBackArrowGoesBack() {
        showScreen(listOf(bills))

        composeTestRule.onNodeWithContentDescription(text(R.string.back)).performClick()

        assertEquals(kotlin.collections.listOf(LibraryEvent.BackClick), events)
    }
}
