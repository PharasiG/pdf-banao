package io.github.zav.pdfbanao.feature.tools.photos

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEvent
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfToPhotosScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<PdfToPhotosEvent>()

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

    private fun showScreen(
        state: PdfToPhotosUiState,
        job: ToolJobState = ToolJobState(),
    ) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                PdfToPhotosScreen(
                    state = state,
                    job = job,
                    snackbarHostState = remember { SnackbarHostState() },
                    onEvent = { events += it },
                )
            }
        }
    }

    private fun bigButton(label: String) =
        composeTestRule.onNode(hasText(label) and hasClickAction())

    private fun page(number: Int) =
        composeTestRule.onNodeWithText(context.getString(R.string.page_number, number))

    @Test
    fun everyPageBecomesAPhotoUntilPagesAreTapped() {
        showScreen(PdfToPhotosUiState(document = bills))

        composeTestRule.onNodeWithText(plural(R.plurals.photos_hint_all, 4)).assertIsDisplayed()
        page(1).assertIsOff()
        composeTestRule.onAllNodesWithText(text(R.string.photos_use_all_pages)).assertCountEquals(0)
        // Page 2 is on the first row also on a narrow phone (2 pages a row), above the big button.
        page(2).performClick()
        bigButton(plural(R.plurals.photos_make, 4)).assertIsEnabled().performClick()

        assertEquals(listOf(PdfToPhotosEvent.PageClick(1), PdfToPhotosEvent.StartClick), events)
    }

    @Test
    fun tappedPagesAreTickedAndUseAllPagesUnticksThem() {
        showScreen(PdfToPhotosUiState(document = bills, chosenPages = setOf(0, 2)))

        composeTestRule.onNodeWithText(plural(R.plurals.photos_hint_chosen, 2)).assertIsDisplayed()
        page(1).assertIsOn()
        page(2).assertIsOff()
        bigButton(plural(R.plurals.photos_make, 2)).assertIsEnabled()
        composeTestRule.onNodeWithText(text(R.string.photos_use_all_pages)).performClick()

        assertEquals(listOf(PdfToPhotosEvent.AllPagesClick), events)
    }

    @Test
    fun aOnePagePdfSaysItsPageBecomesAPhoto() {
        showScreen(PdfToPhotosUiState(document = bills.copy(pageCount = 1)))

        composeTestRule.onNodeWithText(text(R.string.photos_hint_one_page)).assertIsDisplayed()
        bigButton(plural(R.plurals.photos_make, 1)).assertIsEnabled()
    }

    @Test
    fun theOptionsButtonOpensTheQuality() {
        showScreen(PdfToPhotosUiState(document = bills))
        composeTestRule.onNodeWithText(text(R.string.options)).performClick()
        assertEquals(listOf(PdfToPhotosEvent.OptionsClick), events)
    }

    @Test
    fun theQualitySheetChangesTheQuality() {
        showScreen(PdfToPhotosUiState(document = bills, showOptions = true))

        composeTestRule.onNodeWithText(text(R.string.photos_quality_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.photos_quality_normal)).assertIsSelected()
        composeTestRule.onNodeWithText(text(R.string.photos_quality_high_hint)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.photos_quality_high)).performClick()
        composeTestRule.onNodeWithText(text(R.string.done)).performClick()

        assertEquals(
            listOf(
                PdfToPhotosEvent.QualityChange(PhotoQuality.High),
                PdfToPhotosEvent.OptionsDismiss,
            ),
            events,
        )
    }

    @Test
    fun whileWorkingThePageCountAndCancelShow() {
        showScreen(
            PdfToPhotosUiState(document = bills),
            job = ToolJobState(isWorking = true, progress = JobProgress(3, 4)),
        )

        composeTestRule.onNodeWithText(text(R.string.photos_working)).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.progress_page_of, 3, 4))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.cancel)).performClick()

        assertEquals(listOf(PdfToPhotosEvent.Job(ToolJobEvent.CancelClick)), events)
    }
}
