package io.github.zav.pdfbanao.feature.library

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TalkBack labels, 48 dp touch targets and contrast on My PDFs and its questions, light and dark,
 * at the normal and at 200% font size (task 5.2).
 */
@RunWith(AndroidJUnit4::class)
class LibraryAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val documents = listOf(
        pdf(1, "Bijli bill October 2026.pdf", isLocked = false),
        pdf(2, "Bank statement.pdf", isLocked = true),
        pdf(3, "Aadhaar card.pdf", isLocked = false),
    )

    private fun pdf(
        id: Long,
        name: String,
        isLocked: Boolean,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://test/$id",
        name = name,
        sizeBytes = 245_000,
        pageCount = if (isLocked) 0 else 3,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = isLocked,
    )

    private fun library(state: LibraryUiState) = composeTestRule.checkAccessibilityEveryWay {
        LibraryScreen(state = state, onEvent = {})
    }

    // Two PDFs fit above the bottom bar and "Open a PDF" also at 200%: what scrolls under them
    // can't be read until it is scrolled up, which the framework can't know. That the last PDF
    // can scroll up above "Open a PDF" is LibraryScreenTest's job.
    private val loaded =
        LibraryUiState(documents = documents.take(2), totalCount = 2, isLoading = false)

    @Test
    fun myPdfs() = library(loaded)

    @Test
    fun noPdfsYet() = library(LibraryUiState(isLoading = false))

    @Test
    fun nothingFound() = library(loaded.copy(documents = emptyList(), query = "tax"))

    @Test
    fun choosingSeveral() = library(loaded.copy(selectedIds = setOf(1, 3)))

    @Test
    fun changeName() = library(loaded.copy(renaming = documents[0]))

    @Test
    fun deleteQuestion() = library(loaded.copy(deleting = listOf(documents[0])))

    @Test
    fun details() = library(loaded.copy(details = documents[0]))
}
