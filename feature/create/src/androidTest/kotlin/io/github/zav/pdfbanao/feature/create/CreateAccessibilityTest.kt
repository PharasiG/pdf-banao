package io.github.zav.pdfbanao.feature.create

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import io.github.zav.pdfbanao.feature.create.arrange.ArrangePagesScreen
import io.github.zav.pdfbanao.feature.create.arrange.ArrangePagesUiState
import io.github.zav.pdfbanao.feature.create.arrange.PageItem
import io.github.zav.pdfbanao.feature.create.done.DoneScreen
import io.github.zav.pdfbanao.feature.create.done.DoneUiState
import io.github.zav.pdfbanao.feature.create.done.MadeSmaller
import io.github.zav.pdfbanao.feature.create.home.HomeScreen
import io.github.zav.pdfbanao.feature.create.home.HomeUiState
import io.github.zav.pdfbanao.feature.create.idcard.IdCardScreen
import io.github.zav.pdfbanao.feature.create.idcard.IdCardUiState
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TalkBack labels, 48 dp touch targets and contrast on Photos to PDF's screens, light and dark,
 * at the normal and at 200% font size (task 5.2). The photos are not real, so their pictures show
 * the placeholder.
 */
@RunWith(AndroidJUnit4::class)
class CreateAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val bills = PdfDocumentInfo(
        id = 1,
        uri = "content://test/1",
        name = "Bijli bill October 2026.pdf",
        sizeBytes = 245_000,
        pageCount = 3,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )

    private val pages =
        List(3) { PageItem(key = it.toLong(), PageSource("content://test/photo$it")) }

    private fun arrange(state: ArrangePagesUiState) = composeTestRule.checkAccessibilityEveryWay {
        ArrangePagesScreen(state = state, onEvent = {})
    }

    @Test
    fun home() = composeTestRule.checkAccessibilityEveryWay {
        HomeScreen(state = HomeUiState(recentPdfs = listOf(bills)), onEvent = {})
    }

    @Test
    fun homeWhenScanningIsNotAvailable() = composeTestRule.checkAccessibilityEveryWay {
        HomeScreen(state = HomeUiState(showScannerUnavailable = true), onEvent = {})
    }

    @Test
    fun arrangePages() = arrange(ArrangePagesUiState(pages = pages))

    @Test
    fun arrangePagesWithAPageOpen() = arrange(ArrangePagesUiState(pages = pages, openPageKey = 1))

    @Test
    fun arrangePagesOptions() = arrange(
        ArrangePagesUiState(pages = pages, showOptions = true, estimatedBytes = 376_000),
    )

    @Test
    fun arrangePagesAddMore() =
        arrange(ArrangePagesUiState(pages = pages, showAddMoreChoice = true))

    @Test
    fun arrangePagesName() = arrange(
        ArrangePagesUiState(pages = pages, suggestedName = "PDF_Banao_16-Nov-2026_08-10"),
    )

    @Test
    fun arrangePagesLeaveQuestion() =
        arrange(ArrangePagesUiState(pages = pages, showLeaveQuestion = true))

    @Test
    fun arrangePagesCrop() = arrange(ArrangePagesUiState(pages = pages, cropPageKey = 0))

    @Test
    fun makingThePdf() = arrange(
        ArrangePagesUiState(pages = pages, isMakingPdf = true, progress = JobProgress(2, 3)),
    )

    @Test
    fun idCard() = composeTestRule.checkAccessibilityEveryWay {
        IdCardScreen(state = IdCardUiState(), onEvent = {})
    }

    @Test
    fun idCardWithBothSides() = composeTestRule.checkAccessibilityEveryWay {
        IdCardScreen(
            state = IdCardUiState(
                front = PageSource("content://test/front"),
                back = PageSource("content://test/back"),
            ),
            onEvent = {},
        )
    }

    @Test
    fun done() = composeTestRule.checkAccessibilityEveryWay {
        DoneScreen(
            state = DoneUiState(
                document = bills,
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
                madeSmaller = MadeSmaller(sizeBeforeBytes = 4_200_000, textBecamePictures = true),
            ),
            onEvent = {},
        )
    }
}
