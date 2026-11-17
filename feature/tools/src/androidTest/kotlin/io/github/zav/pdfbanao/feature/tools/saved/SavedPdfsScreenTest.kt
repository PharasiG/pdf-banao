package io.github.zav.pdfbanao.feature.tools.saved

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class SavedPdfsScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SavedPdfsEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val pages = List(3) {
        PdfDocumentInfo(
            id = it.toLong(),
            uri = "content://test/$it",
            name = "Bills_page_${it + 1}.pdf",
            sizeBytes = 120_000,
            pageCount = 1,
            createdAt = Instant.parse("2026-11-15T10:30:00Z"),
            isLocked = false,
        )
    }

    @Test
    fun saysHowManyAreSavedWhereAndShowsThem() {
        composeTestRule.setContent {
            PdfBanaoTheme {
                SavedPdfsScreen(state = SavedPdfsUiState(pages), onEvent = { events += it })
            }
        }

        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.saved_pdfs_title, 3, 3),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.saved_pdfs_saved_in),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.share_all)).performClick()
        composeTestRule.onNodeWithText("Bills_page_2.pdf").performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.done)).performClick()

        assertEquals(
            listOf(
                SavedPdfsEvent.ShareAllClick,
                SavedPdfsEvent.PdfClick(pages[1]),
                SavedPdfsEvent.DoneClick,
            ),
            events,
        )
    }
}
