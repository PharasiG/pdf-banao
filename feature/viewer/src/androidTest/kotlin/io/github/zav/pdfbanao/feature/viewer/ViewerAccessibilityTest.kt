package io.github.zav.pdfbanao.feature.viewer

import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TalkBack labels, 48 dp touch targets and contrast on the viewer and its questions, light and
 * dark, at the normal and at 200% font size (task 5.2). No real PDF: the pages stay white.
 */
@RunWith(AndroidJUnit4::class)
class ViewerAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val open =
        ViewerUiState(name = "Bills.pdf", isOpening = false, pageShapes = List(12) { 1.414f })

    private val bills = PdfDocumentInfo(
        id = 4,
        uri = "content://test/4",
        name = "Bills.pdf",
        sizeBytes = 245_000,
        pageCount = 12,
        createdAt = Instant.parse("2026-11-27T10:30:00Z"),
        isLocked = false,
    )

    private fun viewer(
        state: ViewerUiState,
        afterShowing: ComposeContentTestRule.() -> Unit = {},
    ) = composeTestRule.checkAccessibilityEveryWay(afterShowing) {
        ViewerScreen(state = state, pageLoader = { _, _ -> null }, onEvent = {})
    }

    /**
     * Lets the tools' sheet finish sliding in: on a slow phone, its words were measured before its
     * window was on the screen (1.3 : 1, the dark cover behind it). The check takes a picture of
     * the real screen, so this waits in real time too.
     */
    private val sheetSettled: ComposeContentTestRule.() -> Unit = {
        mainClock.advanceTimeBy(SHEET_SETTLE_MS)
        waitForIdle()
        Thread.sleep(SHEET_SETTLE_MS)
        waitForIdle()
    }

    @Test
    fun pages() = viewer(open)

    @Test
    fun opening() = viewer(ViewerUiState(name = "Bills.pdf"))

    @Test
    fun goToPage() = viewer(open.copy(showGoToPage = true))

    @Test
    fun tools() = viewer(open.copy(document = bills, showTools = true), sheetSettled)

    @Test
    fun toolsOfALockedPdf() =
        viewer(open.copy(document = bills.copy(isLocked = true), showTools = true), sheetSettled)

    @Test
    fun saveToMyPdfs() = viewer(open.copy(canSaveCopy = true))

    @Test
    fun savingToMyPdfs() = viewer(open.copy(canSaveCopy = true, isSaving = true))

    @Test
    fun toolsOfAPdfFromWhatsApp() =
        viewer(open.copy(canSaveCopy = true, showTools = true), sheetSettled)

    @Test
    fun password() =
        viewer(ViewerUiState(name = "Bank.pdf", passwordPrompt = PasswordPrompt.Asking))

    @Test
    fun wrongPassword() =
        viewer(ViewerUiState(name = "Bank.pdf", passwordPrompt = PasswordPrompt.WrongPassword))

    private companion object {
        const val SHEET_SETTLE_MS = 1_000L
    }
}
