package io.github.zav.pdfbanao.feature.tools.smaller

import android.content.Context
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.JobProgress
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
class MakeSmallerScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<MakeSmallerEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private fun size(bytes: Long) = Formatter.formatShortFileSize(context, bytes)

    // Not a real PDF, so the first page shows the PDF icon.
    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bills.pdf",
        sizeBytes = 4_200_000,
        pageCount = 7,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    private fun showScreen(
        state: MakeSmallerUiState,
        job: ToolJobState = ToolJobState(),
    ) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                MakeSmallerScreen(
                    state = state,
                    job = job,
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { events += it },
                )
            }
        }
    }

    private val bigButton
        get() = composeTestRule.onNode(
            hasText(text(R.string.tool_make_smaller)) and hasClickAction(),
        )

    /** Scrolls the choices to [label] (small screens, big fonts) and gives its node. */
    private fun scrolledTo(label: String) = composeTestRule.run {
        onNode(hasScrollAction()).performScrollToNode(hasText(label))
        onNodeWithText(label)
    }

    @Test
    fun showsThePdfAndMediumIsChosen() {
        showScreen(MakeSmallerUiState(document = bills))

        composeTestRule.onNodeWithText("Bills.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.smaller_how_much)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.smaller_less_hint)).assertIsDisplayed()
        composeTestRule.onNode(hasText(text(R.string.smaller_medium)) and hasClickAction())
            .assertIsSelected()
        bigButton.assertIsEnabled()
    }

    @Test
    fun everyChoiceIsThereAndATapSendsIt() {
        showScreen(MakeSmallerUiState(document = bills))

        val labels = mapOf(
            SmallerOption.Less to text(R.string.smaller_less),
            SmallerOption.Much to text(R.string.smaller_much),
            SmallerOption.Under100Kb to context.getString(R.string.smaller_under, size(100_000)),
            SmallerOption.Under200Kb to context.getString(R.string.smaller_under, size(200_000)),
            SmallerOption.Under500Kb to context.getString(R.string.smaller_under, size(500_000)),
            SmallerOption.Under1Mb to context.getString(R.string.smaller_under, size(1_000_000)),
            SmallerOption.OtherSize to text(R.string.smaller_other_size),
        )
        labels.forEach { (option, label) ->
            scrolledTo(label).performClick()
            assertEquals(MakeSmallerEvent.OptionChange(option), events.last())
        }
    }

    @Test
    fun theBigButtonStarts() {
        showScreen(MakeSmallerUiState(document = bills))

        bigButton.performClick()

        assertEquals(MakeSmallerEvent.StartClick, events.last())
    }

    @Test
    fun aSizeThePdfIsAlreadyUnderSaysSoAndGreysTheButton() {
        showScreen(
            MakeSmallerUiState(
                document = bills.copy(sizeBytes = 150_000),
                option = SmallerOption.Under200Kb,
            ),
        )

        scrolledTo(context.getString(R.string.smaller_already_under, size(200_000)))
            .assertIsDisplayed()
        bigButton.assertIsNotEnabled()
    }

    @Test
    fun otherSizeHasABoxAndUnits() {
        showScreen(MakeSmallerUiState(document = bills, option = SmallerOption.OtherSize))

        scrolledTo(text(R.string.smaller_type_size)).assertIsDisplayed()
        bigButton.assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("300")
        assertEquals(MakeSmallerEvent.OtherSizeChange("300"), events.last())
        // On a narrow phone kB / MB sit under the box, maybe below the screen's edge.
        scrolledTo(text(R.string.unit_mb)).performClick()
        assertEquals(MakeSmallerEvent.OtherUnitChange(SizeUnit.Mb), events.last())
    }

    @Test
    fun whileItWorksTheProgressSaysTheSizeAndTheTry() {
        showScreen(
            MakeSmallerUiState(document = bills, option = SmallerOption.Under200Kb),
            job = ToolJobState(isWorking = true, progress = JobProgress(3, 7, attempt = 2)),
        )

        composeTestRule.onNodeWithText(text(R.string.smaller_working)).assertIsDisplayed()
        composeTestRule
            .onNodeWithText(context.getString(R.string.making_pdf_fit_try, size(200_000), 2))
            .assertIsDisplayed()
    }

    @Test
    fun aLevelsSecondTrySaysItIsTryingAStrongerWay() {
        showScreen(
            MakeSmallerUiState(document = bills, option = SmallerOption.Much),
            job = ToolJobState(isWorking = true, progress = JobProgress(1, 7, attempt = 2)),
        )

        composeTestRule.onNodeWithText(context.getString(R.string.smaller_working_try, 2))
            .assertIsDisplayed()
    }
}
