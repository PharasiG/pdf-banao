package io.github.zav.pdfbanao.feature.tools.sign

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.SavedSignature
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SignScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SignEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    // Not a real PDF, so the page stays white.
    private val letter = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Offer letter.pdf",
        sizeBytes = 245_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-12-02T10:30:00Z"),
        isLocked = false,
    )
    private val signature = SavedSignature(File("missing.png"), 300, 100, savedAt = 1)
    private val ready = SignUiState(document = letter, signature = signature, pageRatio = 0.707f)

    private fun showScreen(state: SignUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                SignScreen(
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
    fun theHintThePageTheSignatureAndTheButton() {
        showScreen(ready)

        composeTestRule.onNodeWithText(text(R.string.sign_hint)).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(text(R.string.sign_your_signature))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.progress_page_of, 1, 3))
            .assertIsDisplayed()
        bigButton(text(R.string.sign_save)).assertIsEnabled()
    }

    @Test
    fun tappingThePagePlacesTheSignature() {
        showScreen(ready)

        composeTestRule.onNodeWithContentDescription(context.getString(R.string.page_number, 1))
            .performClick()

        val place = events.last() as SignEvent.PlaceAt
        assertEquals(0.5f, place.x, 0.05f)
        assertEquals(0.5f, place.y, 0.05f)
    }

    @Test
    fun draggingTheSignatureMovesIt() {
        showScreen(ready)

        composeTestRule.onNodeWithContentDescription(text(R.string.sign_your_signature))
            .performTouchInput { swipe(center, center.copy(x = center.x - 100f)) }

        val moves = events.filterIsInstance<SignEvent.MoveBy>()
        assertTrue(moves.isNotEmpty())
        assertTrue(moves.sumOf { it.dx.toDouble() } < 0)
    }

    @Test
    fun theButtonsSendTheirEvents() {
        showScreen(ready)

        composeTestRule.onNodeWithContentDescription(text(R.string.sign_next_page)).performClick()
        composeTestRule.onNodeWithText(text(R.string.sign_bigger)).performClick()
        composeTestRule.onNodeWithText(text(R.string.sign_smaller)).performClick()
        composeTestRule.onNodeWithText(text(R.string.sign_draw_again)).performClick()

        assertEquals(
            listOf(
                SignEvent.NextPageClick,
                SignEvent.BiggerClick,
                SignEvent.SmallerClick,
                SignEvent.DrawClick,
            ),
            events.filterNot { it is SignEvent.PageRatioKnown },
        )
    }

    @Test
    fun withoutASignatureThePadShowsAndTheButtonWaits() {
        showScreen(SignUiState(document = letter, showPad = true))

        composeTestRule.onNodeWithText(text(R.string.sign_pad_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.sign_pad_use)).assertIsNotEnabled()
    }

    @Test
    fun drawingOnThePadAndUsingItSendsTheLines() {
        showScreen(SignUiState(document = letter, showPad = true))

        composeTestRule.onNodeWithContentDescription(text(R.string.sign_pad_area))
            .performTouchInput { swipe(centerLeft, centerRight) }
        composeTestRule.onNodeWithText(text(R.string.sign_pad_use)).assertIsEnabled().performClick()

        val done = events.last() as SignEvent.PadDone
        assertEquals(1, done.strokes.size)
        assertTrue(done.strokes.single().points.size >= 4)
        assertTrue(done.inkWidth > 0f)
    }
}
