package io.github.zav.pdfbanao.feature.viewer

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewerScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<ViewerEvent>()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun text(id: Int) = context.getString(id)

    private val open =
        ViewerUiState(name = "Bills.pdf", isOpening = false, pageShapes = List(12) { 1.414f })

    private fun showScreen(state: ViewerUiState) {
        composeTestRule.setContent {
            PdfBanaoTheme {
                // No real PDF: the pages stay white. The tests check everything else.
                ViewerScreen(state = state, pageLoader = { _, _ ->
                    null
                }, onEvent = { events += it })
            }
        }
    }

    private fun dialogButton(label: String) =
        composeTestRule.onNode(hasText(label) and hasClickAction() and hasAnyAncestor(isDialog()))

    @Test
    fun whileOpeningItSaysSo() {
        showScreen(ViewerUiState(name = "Bills.pdf"))

        composeTestRule.onNodeWithText(text(R.string.viewer_opening)).assertIsDisplayed()
    }

    @Test
    fun showsTheNameThePagesAndWhichPage() {
        showScreen(open)

        composeTestRule.onNodeWithText("Bills.pdf").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(context.getString(R.string.page_number, 1))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(context.getString(R.string.progress_page_of, 1, 12))
            .assertIsDisplayed()
            .performClick()

        assertEquals(listOf(ViewerEvent.GoToPageClick), events)
    }

    // The Tools button (task 5b.5)

    private val bills = PdfDocumentInfo(
        id = 4,
        uri = "content://test/4",
        name = "Bills.pdf",
        sizeBytes = 245_000,
        pageCount = 12,
        createdAt = Instant.parse("2026-11-27T10:30:00Z"),
        isLocked = false,
    )

    @Test
    fun aPdfInMyPdfsHasAToolsButton() {
        showScreen(open.copy(document = bills))

        composeTestRule.onNodeWithText(text(R.string.home_tools)).assertIsDisplayed().performClick()

        assertEquals(listOf(ViewerEvent.ToolsClick), events)
    }

    @Test
    fun withoutToolsThereIsNoToolsButton() {
        showScreen(open)

        composeTestRule.onNodeWithText(text(R.string.home_tools)).assertDoesNotExist()
    }

    @Test
    fun theToolsListShowsEachToolAndATapOpensIt() {
        showScreen(open.copy(document = bills, showTools = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_tools_title)).assertIsDisplayed()
        composeTestRule.onNodeWithText(
            text(R.string.tool_lock),
        ).performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.tool_remove_pages))
            .performScrollTo()
            .performClick()

        assertEquals(ViewerEvent.ToolClick(ToolLook.RemovePages), events.last())
    }

    // Save to My PDFs, for a PDF from WhatsApp (question 14)

    private val fromWhatsApp = open.copy(name = "Admission form.pdf", canSaveCopy = true)

    @Test
    fun aPdfFromAnotherAppHasSaveAndTools() {
        showScreen(fromWhatsApp)

        composeTestRule.onNodeWithText(text(R.string.viewer_save_to_my_pdfs))
            .assertIsDisplayed()
            .assertIsEnabled()
            .performClick()
        composeTestRule.onNodeWithText(text(R.string.home_tools)).performClick()

        assertEquals(listOf(ViewerEvent.SaveClick, ViewerEvent.ToolsClick), events)
    }

    @Test
    fun aPdfInMyPdfsHasNoSaveButton() {
        showScreen(open.copy(document = bills))

        composeTestRule.onNodeWithText(text(R.string.viewer_save_to_my_pdfs)).assertDoesNotExist()
    }

    @Test
    fun whileSavingTheButtonSaysSoAndCannotBeTapped() {
        showScreen(fromWhatsApp.copy(isSaving = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_saving_to_my_pdfs))
            .assertIsDisplayed()
            .assertIsNotEnabled()
    }

    @Test
    fun theToolsListSaysACopyIsSavedFirst() {
        showScreen(fromWhatsApp.copy(showTools = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_tools_copy_first)).assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.tool_make_smaller))
            .performScrollTo()
            .performClick()

        assertEquals(ViewerEvent.ToolClick(ToolLook.MakeSmaller), events.last())
    }

    @Test
    fun theToolsListOfAPdfInMyPdfsSaysNothingAboutACopy() {
        showScreen(open.copy(document = bills, showTools = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_tools_copy_first)).assertDoesNotExist()
    }

    @Test
    fun savedSaysSo() {
        showScreen(open.copy(document = bills, showSaved = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_saved_to_my_pdfs)).assertIsDisplayed()
    }

    @Test
    fun aCopyThatCannotBeSavedSaysWhy() {
        showScreen(fromWhatsApp.copy(saveError = AppError.StorageFull))

        composeTestRule.onNodeWithText(text(R.string.error_storage_full)).assertIsDisplayed()
    }

    @Test
    fun aRefusedPermissionSaysWhyAndSettingsOpensThem() {
        showScreen(fromWhatsApp.copy(showPermissionNeeded = true))

        composeTestRule.onNodeWithText(text(R.string.viewer_storage_permission_needed))
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(text(R.string.settings)).performClick()
        composeTestRule.waitForIdle()

        assertEquals(listOf(ViewerEvent.AppSettingsClick, ViewerEvent.NoteShown), events)
    }

    @Test
    fun shareAndBackAreInTheTopBar() {
        showScreen(open)

        composeTestRule.onNodeWithContentDescription(text(R.string.share)).performClick()
        composeTestRule.onNodeWithContentDescription(text(R.string.back)).performClick()

        assertEquals(listOf(ViewerEvent.ShareClick, ViewerEvent.BackClick), events)
    }

    @Test
    fun goToPageTakesOnlyAPageThePdfHas() {
        showScreen(open.copy(showGoToPage = true))

        val go = dialogButton(text(R.string.viewer_go))
        go.assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("13")
        go.assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("")
        composeTestRule.onNodeWithText(
            context.getString(R.string.viewer_page_range, 12),
        ).assertIsDisplayed()

        assertEquals(emptyList<ViewerEvent>(), events)
    }

    @Test
    fun goToPageGoes() {
        showScreen(open.copy(showGoToPage = true))

        composeTestRule.onNode(hasSetTextAction()).performTextInput("7")
        dialogButton(text(R.string.viewer_go)).assertIsEnabled().performClick()

        assertEquals(listOf(ViewerEvent.GoToPageConfirm(7)), events)
    }

    @Test
    fun aLockedPdfAsksForItsPassword() {
        showScreen(
            ViewerUiState(
                name = "Bank.pdf",
                isOpening = false,
                passwordPrompt = PasswordPrompt.Asking,
            ),
        )

        composeTestRule.onNodeWithText(text(R.string.viewer_locked_title)).assertIsDisplayed()
        dialogButton(text(R.string.open)).assertIsNotEnabled()
        composeTestRule.onNode(hasSetTextAction()).performTextInput("test123")
        dialogButton(text(R.string.open)).performClick()

        assertEquals(listOf(ViewerEvent.PasswordConfirm("test123")), events)
    }

    @Test
    fun aWrongPasswordIsSaidSoAndCancelGoesBack() {
        showScreen(
            ViewerUiState(
                name = "Bank.pdf",
                isOpening = false,
                passwordPrompt = PasswordPrompt.WrongPassword,
            ),
        )

        composeTestRule.onNodeWithText(text(R.string.error_wrong_password)).assertIsDisplayed()
        dialogButton(text(R.string.cancel)).performClick()

        assertEquals(listOf(ViewerEvent.PasswordDismiss), events)
    }

    @Test
    fun aPdfThatCannotBeOpenedSaysWhy() {
        showScreen(ViewerUiState(name = "Notes.pdf", isOpening = false, problem = AppError.NotAPdf))

        composeTestRule.onNodeWithText(text(R.string.error_not_a_pdf)).assertIsDisplayed()
    }
}
