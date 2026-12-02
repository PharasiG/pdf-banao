package io.github.zav.pdfbanao.feature.create.home

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<HomeEvent>()

    private fun text(@StringRes id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private fun showHome(state: HomeUiState = HomeUiState()) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                HomeScreen(state = state, onEvent = { events += it })
            }
        }
    }

    @Test
    fun showsAppNameAsTitle() {
        showHome()

        composeTestRule.onNodeWithText(text(R.string.app_name)).assertIsDisplayed()
    }

    @Test
    fun showsTheThreeBigButtons() {
        showHome()

        listOf(R.string.home_photos_to_pdf, R.string.home_scan, R.string.home_my_pdfs).forEach {
            composeTestRule.onNodeWithText(text(it), useUnmergedTree = true).assertIsDisplayed()
        }
    }

    @Test
    fun settingsButtonHasATalkBackLabel() {
        showHome()

        composeTestRule.onNodeWithContentDescription(text(R.string.settings))
            .assertIsDisplayed()
            .assertHasClickAction()
    }

    @Test
    fun tappingPhotosToPdfSendsItsEvent() {
        showHome()

        composeTestRule.onNodeWithText(text(R.string.home_photos_to_pdf)).performClick()

        assertEquals(listOf(HomeEvent.ButtonClick(HomeButton.PhotosToPdf)), events)
    }

    @Test
    fun tappingAToolSendsItsEvent() {
        showHome()

        composeTestRule.onNodeWithText(text(R.string.tool_unlock))
            .performScrollTo()
            .performClick()

        assertEquals(listOf(HomeEvent.ButtonClick(HomeButton.Unlock)), events)
    }

    @Test
    fun everyToolTileOpensItsOwnTool() {
        // The tiles come from the shared ToolLook list, in its order (decision 034).
        showHome()
        val expected = listOf(
            R.string.tool_id_card to HomeButton.IdCard,
            R.string.tool_make_smaller to HomeButton.MakeSmaller,
            R.string.tool_join to HomeButton.Join,
            R.string.tool_arrange_pages to HomeButton.ArrangePages,
            R.string.tool_take_out_pages to HomeButton.TakeOutPages,
            R.string.tool_remove_pages to HomeButton.RemovePages,
            R.string.tool_pdf_to_photos to HomeButton.PdfToPhotos,
            R.string.tool_make_photo_smaller to HomeButton.MakePhotoSmaller,
            R.string.tool_lock to HomeButton.Lock,
            R.string.tool_unlock to HomeButton.Unlock,
            R.string.tool_sign to HomeButton.Sign,
            R.string.tool_write_on_copies to HomeButton.WriteOnCopies,
            R.string.tool_page_numbers to HomeButton.PageNumbers,
        )

        expected.forEach { (label, _) ->
            composeTestRule.onNodeWithText(text(label)).performScrollTo().performClick()
        }

        assertEquals(expected.map { HomeEvent.ButtonClick(it.second) }, events)
    }

    @Test
    fun withoutTheScannerTheGalleryIsOffered() {
        val events = mutableListOf<HomeEvent>()
        composeTestRule.setContent {
            PdfBanaoTheme {
                HomeScreen(
                    state = HomeUiState(showScannerUnavailable = true),
                    onEvent = { events += it },
                )
            }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        composeTestRule.onNodeWithText(context.getString(R.string.scanner_unavailable_title))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.pick_from_gallery)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.cancel)).performClick()

        assertEquals(
            listOf(HomeEvent.PickFromGalleryClick, HomeEvent.ScannerUnavailableDismiss),
            events,
        )
    }

    @Test
    fun recentPdfsShowEachPdfAndATapOpensIt() {
        val pdf = PdfDocumentInfo(
            id = 7,
            uri = "content://test/7",
            name = "Bills.pdf",
            sizeBytes = 245_000,
            pageCount = 3,
            createdAt = Instant.parse("2026-11-12T10:30:00Z"),
            isLocked = false,
        )
        showHome(HomeUiState(recentPdfs = listOf(pdf)))

        composeTestRule.onNodeWithText(text(R.string.home_no_pdfs_yet)).assertDoesNotExist()
        composeTestRule.onNodeWithText("Bills.pdf").performScrollTo().performClick()

        assertEquals(listOf(HomeEvent.RecentPdfClick(pdf)), events)
    }

    @Test
    fun withoutPdfsRecentPdfsSaysHowToMakeOne() {
        showHome()

        composeTestRule.onNodeWithText(
            text(R.string.home_no_pdfs_yet),
        ).performScrollTo().assertIsDisplayed()
    }
}
