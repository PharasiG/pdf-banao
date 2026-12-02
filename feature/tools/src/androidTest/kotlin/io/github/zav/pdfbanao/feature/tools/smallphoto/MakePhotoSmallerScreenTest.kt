package io.github.zav.pdfbanao.feature.tools.smallphoto

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.data.PhotoSizeUnit
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.fileSizeText
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MakePhotoSmallerScreenTest {
    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val events = mutableListOf<MakePhotoSmallerEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private fun size(bytes: Long) = fileSizeText(bytes, Locale.getDefault())

    private val withPhoto = MakePhotoSmallerUiState(
        choices = SmallPhotoChoices(
            photo = PageSource("content://test/photo"),
            askedForPhoto = true,
        ),
        photoSizeBytes = 2_600_000,
    )

    private fun showScreen(state: MakePhotoSmallerUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                MakePhotoSmallerScreen(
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
    fun thePhotoItsSizeAndTheSizesToChoose() {
        showScreen(withPhoto)

        composeTestRule.onNodeWithText(context.getString(R.string.small_photo_now, size(2_600_000)))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.smaller_under, size(50_000)))
            .performScrollTo()
            .assertIsSelected()
        bigButton(context.getString(R.string.small_photo_start, size(50_000))).assertIsEnabled()
    }

    @Test
    fun choosingASizeSendsItsEvent() {
        showScreen(withPhoto)

        composeTestRule.onNodeWithText(context.getString(R.string.smaller_under, size(20_000)))
            .performScrollTo()
            .performClick()

        assertEquals(MakePhotoSmallerEvent.TargetChange(PhotoTarget.Under20), events.last())
    }

    @Test
    fun turnCropAndOtherPhotoSendTheirEvents() {
        showScreen(withPhoto)

        composeTestRule.onNodeWithText(text(R.string.turn_right)).performClick()
        composeTestRule.onNodeWithText(text(R.string.crop)).performClick()
        composeTestRule.onNodeWithText(text(R.string.small_photo_other)).performClick()

        assertEquals(
            listOf(
                MakePhotoSmallerEvent.TurnClick,
                MakePhotoSmallerEvent.CropClick,
                MakePhotoSmallerEvent.OtherPhotoClick,
            ),
            events,
        )
    }

    @Test
    fun withoutAPhotoTheButtonWaits() {
        showScreen(MakePhotoSmallerUiState())

        bigButton(context.getString(R.string.small_photo_start, size(50_000))).assertIsNotEnabled()
    }

    @Test
    fun theOptionsShowTheSwitchesAndTheSizeBoxes() {
        showScreen(
            withPhoto.copy(
                choices = withPhoto.choices.copy(exactSize = true, widthText = "200"),
                showOptions = true,
            ),
        )

        composeTestRule.onNodeWithText(text(R.string.small_photo_white_paper)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.small_photo_width)).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            text(R.string.small_photo_cm),
        ).performScrollTo().performClick()

        assertEquals(
            MakePhotoSmallerEvent.UnitChange(PhotoSizeUnit.Centimetres),
            events.last(),
        )
    }
}
