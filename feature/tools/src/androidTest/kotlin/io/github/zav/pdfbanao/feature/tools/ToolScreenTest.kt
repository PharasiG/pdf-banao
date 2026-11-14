package io.github.zav.pdfbanao.feature.tools

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The frame every tool's screen shares. */
@RunWith(AndroidJUnit4::class)
class ToolScreenTest {
    // An Activity rule, so the tests can press the phone's Back button.
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val clicks = mutableListOf<String>()
    private val jobEvents = mutableListOf<ToolJobEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun showScreen(
        job: ToolJobState = ToolJobState(),
        canStart: Boolean = true,
    ) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                ToolScreen(
                    title = "Join PDFs",
                    startLabel = "Join 2 PDFs",
                    canStart = canStart,
                    job = job,
                    workingTitle = "Joining your PDFs…",
                    onBack = { clicks += "back" },
                    onStart = { clicks += "start" },
                    onJobEvent = { jobEvents += it },
                    snackbarHostState = remember { SnackbarHostState() },
                ) { padding ->
                    Text("The tool's options", modifier = Modifier.padding(padding))
                }
            }
        }
    }

    @Test
    fun showsTheToolItsOptionsAndABigStartButton() {
        showScreen()

        composeTestRule.onNodeWithText("Join PDFs").assertIsDisplayed()
        composeTestRule.onNodeWithText("The tool's options").assertIsDisplayed()
        composeTestRule.onNode(hasText("Join 2 PDFs") and hasClickAction())
            .assertIsEnabled()
            .performClick()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.back))
            .performClick()

        assertEquals(listOf("start", "back"), clicks)
    }

    @Test
    fun theStartButtonWaitsUntilTheToolCanStart() {
        showScreen(canStart = false)

        composeTestRule.onNode(hasText("Join 2 PDFs") and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun whileWorkingItShowsTheProgressAndCancelStops() {
        showScreen(job = ToolJobState(isWorking = true, progress = JobProgress(3, 8)))

        composeTestRule.onNodeWithText("Joining your PDFs…").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("The tool's options").assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(listOf(ToolJobEvent.CancelClick), jobEvents)
    }

    @Test
    fun whileWorkingThePhonesBackButtonCancels() {
        showScreen(job = ToolJobState(isWorking = true))
        composeTestRule.waitForIdle()

        composeTestRule.runOnUiThread {
            composeTestRule.activity.onBackPressedDispatcher.onBackPressed()
        }

        assertEquals(listOf(ToolJobEvent.CancelClick), jobEvents)
        assertEquals(emptyList<String>(), clicks)
    }
}
