package io.github.zav.pdfbanao.feature.tools.takeout

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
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
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TakeOutPagesScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<TakeOutEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private fun plural(
        id: Int,
        count: Int,
    ) = context.resources.getQuantityString(id, count, count)

    // Not a real PDF, so the page pictures show the PDF icon.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
        sizeBytes = 245_000,
        pageCount = 4,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(state: TakeOutUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                TakeOutPagesScreen(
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
    fun theHintThePagesAndAButtonThatWaitsForATap() {
        showScreen(TakeOutUiState(document = bills))

        composeTestRule.onNodeWithText(text(R.string.take_out_hint_chosen)).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.page_number, 1),
        ).assertIsDisplayed()
        bigButton(text(R.string.take_out_save_none)).assertIsNotEnabled()
        composeTestRule.onNodeWithText(context.getString(R.string.page_number, 2)).performClick()

        assertEquals(listOf(TakeOutEvent.PageClick(1)), events)
    }

    @Test
    fun tappedPagesAreTickedAndTheButtonSaysHowMany() {
        showScreen(TakeOutUiState(document = bills, chosenPages = setOf(0, 2)))

        composeTestRule.onNodeWithText(context.getString(R.string.page_number, 1)).assertIsOn()
        bigButton(plural(R.plurals.take_out_save_pages, 2)).assertIsEnabled().performClick()

        assertEquals(listOf(TakeOutEvent.StartClick), events)
    }

    @Test
    fun eachPageSaysHowManyPdfs() {
        showScreen(TakeOutUiState(document = bills, way = TakeOutWay.EachPage))

        composeTestRule.onNodeWithText(plural(R.plurals.take_out_hint_each, 4)).assertIsDisplayed()
        bigButton(plural(R.plurals.take_out_make_pdfs, 4)).assertIsEnabled()
    }

    @Test
    fun optionsShowTheWaysAndTheChosenOne() {
        showScreen(TakeOutUiState(document = bills, showOptions = true))

        composeTestRule.onNodeWithText(text(R.string.take_out_ways_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.take_out_way_each)).performClick()
        composeTestRule.onNodeWithText(text(R.string.done)).performClick()

        assertEquals(
            listOf(TakeOutEvent.WayChange(TakeOutWay.EachPage), TakeOutEvent.OptionsDismiss),
            events,
        )
    }

    @Test
    fun everyFewPagesHasMinusAndPlus() {
        showScreen(
            TakeOutUiState(
                document = bills,
                way = TakeOutWay.EveryFew,
                pagesEach = 2,
                showOptions = true,
            ),
        )

        composeTestRule.onNodeWithContentDescription(text(R.string.take_out_fewer_pages))
            .assertIsNotEnabled()
        composeTestRule.onNodeWithContentDescription(
            text(R.string.take_out_more_pages),
        ).performClick()

        assertEquals(listOf(TakeOutEvent.PagesEachChange(3)), events)
    }

    @Test
    fun theOptionsButtonOpensTheWays() {
        showScreen(TakeOutUiState(document = bills))
        composeTestRule.onNodeWithText(text(R.string.options)).performClick()
        assertEquals(listOf(TakeOutEvent.OptionsClick), events)
    }

    @Test
    fun aOnePagePdfHasNoOptions() {
        showScreen(TakeOutUiState(document = bills.copy(pageCount = 1)))

        composeTestRule.onAllNodesWithText(text(R.string.options)).assertCountEquals(0)
    }
}
