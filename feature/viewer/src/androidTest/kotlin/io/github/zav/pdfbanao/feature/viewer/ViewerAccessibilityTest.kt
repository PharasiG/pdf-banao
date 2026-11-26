package io.github.zav.pdfbanao.feature.viewer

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

    private fun viewer(state: ViewerUiState) = composeTestRule.checkAccessibilityEveryWay {
        ViewerScreen(state = state, pageLoader = { _, _ -> null }, onEvent = {})
    }

    @Test
    fun pages() = viewer(open)

    @Test
    fun opening() = viewer(ViewerUiState(name = "Bills.pdf"))

    @Test
    fun goToPage() = viewer(open.copy(showGoToPage = true))

    @Test
    fun tools() = viewer(open.copy(document = bills, showTools = true))

    @Test
    fun toolsOfALockedPdf() =
        viewer(open.copy(document = bills.copy(isLocked = true), showTools = true))

    @Test
    fun password() =
        viewer(ViewerUiState(name = "Bank.pdf", passwordPrompt = PasswordPrompt.Asking))

    @Test
    fun wrongPassword() =
        viewer(ViewerUiState(name = "Bank.pdf", passwordPrompt = PasswordPrompt.WrongPassword))
}
