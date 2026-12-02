package io.github.zav.pdfbanao.feature.tools.photos

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.PhotoDetails
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.limitSizeText
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedPhotosScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<SavedPhotosEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val photos = PagePhotos(
        folderName = "Bills",
        photos = listOf(PagePhoto("content://test/1", 0), PagePhoto("content://test/2", 2)),
    )

    private fun showScreen(state: SavedPhotosUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme { SavedPhotosScreen(state = state, onEvent = { events += it }) }
        }
    }

    @Test
    fun aPhotoMadeSmallerSaysItsSizeAndIsNoPage() {
        // Make photo smaller (decision 037).
        val small = PagePhoto("content://test/small", PagePhoto.NOT_A_PAGE)
        showScreen(
            SavedPhotosUiState(
                folderName = "Small photos",
                photos = listOf(small),
                madeSmaller = PhotoDetails(sizeBytes = 48_000, widthPx = 600, heightPx = 800),
            ),
        )

        composeTestRule.onNodeWithText(
            context.getString(
                R.string.small_photo_details,
                limitSizeText(48_000, context.resources.configuration.locales[0]),
                600,
                800,
            ),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.page_number, 0),
        ).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.saved_small_photo))
            .performClick()
        assertEquals(SavedPhotosEvent.PhotoClick(small), events.last())
    }

    @Test
    fun saysHowManyAreSavedWhereWithWhatsAppFirst() {
        showScreen(
            SavedPhotosUiState(
                folderName = photos.folderName,
                photos = photos.photos,
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
            ),
        )

        composeTestRule.onNodeWithText(
            context.resources.getQuantityString(R.plurals.saved_photos_title, 2, 2),
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            context.getString(R.string.saved_photos_where, "Bills"),
            substring = true,
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.share_on_whatsapp)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.share_all)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.page_number, 3)).performClick()
        composeTestRule.onNodeWithText(context.getString(R.string.done)).performClick()

        assertEquals(
            listOf(
                SavedPhotosEvent.WhatsAppClick(WhatsAppApp.WhatsApp),
                SavedPhotosEvent.ShareClick,
                SavedPhotosEvent.PhotoClick(photos.photos[1]),
                SavedPhotosEvent.DoneClick,
            ),
            events,
        )
    }

    @Test
    fun withoutWhatsAppOnePhotoHasAShareButton() {
        showScreen(
            SavedPhotosUiState(folderName = "Bills", photos = photos.photos.take(1)),
        )

        composeTestRule.onAllNodesWithText(context.getString(R.string.share_on_whatsapp))
            .assertCountEquals(0)
        composeTestRule.onNodeWithText(context.getString(R.string.share)).performClick()

        assertEquals(listOf(SavedPhotosEvent.ShareClick), events)
    }
}
