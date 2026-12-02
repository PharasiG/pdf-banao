package io.github.zav.pdfbanao.feature.tools

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.SavedSignature
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.ArrangedPage.FromPdf
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.testing.checkAccessibilityEveryWay
import io.github.zav.pdfbanao.feature.tools.arrange.ArrangePdfPage
import io.github.zav.pdfbanao.feature.tools.arrange.ArrangePdfScreen
import io.github.zav.pdfbanao.feature.tools.arrange.ArrangePdfUiState
import io.github.zav.pdfbanao.feature.tools.copies.WriteOnCopiesScreen
import io.github.zav.pdfbanao.feature.tools.copies.WriteOnCopiesUiState
import io.github.zav.pdfbanao.feature.tools.join.JoinListItem
import io.github.zav.pdfbanao.feature.tools.join.JoinScreen
import io.github.zav.pdfbanao.feature.tools.join.JoinUiState
import io.github.zav.pdfbanao.feature.tools.lock.LockScreen
import io.github.zav.pdfbanao.feature.tools.lock.LockUiState
import io.github.zav.pdfbanao.feature.tools.lock.UnlockScreen
import io.github.zav.pdfbanao.feature.tools.lock.UnlockUiState
import io.github.zav.pdfbanao.feature.tools.numbers.PageNumbersScreen
import io.github.zav.pdfbanao.feature.tools.numbers.PageNumbersUiState
import io.github.zav.pdfbanao.feature.tools.photos.PdfToPhotosScreen
import io.github.zav.pdfbanao.feature.tools.photos.PdfToPhotosUiState
import io.github.zav.pdfbanao.feature.tools.photos.SavedPhotosScreen
import io.github.zav.pdfbanao.feature.tools.photos.SavedPhotosUiState
import io.github.zav.pdfbanao.feature.tools.pick.PickPdfsScreen
import io.github.zav.pdfbanao.feature.tools.pick.PickPdfsUiState
import io.github.zav.pdfbanao.feature.tools.removepages.RemovePagesScreen
import io.github.zav.pdfbanao.feature.tools.removepages.RemovePagesUiState
import io.github.zav.pdfbanao.feature.tools.saved.SavedPdfsScreen
import io.github.zav.pdfbanao.feature.tools.saved.SavedPdfsUiState
import io.github.zav.pdfbanao.feature.tools.sign.SignScreen
import io.github.zav.pdfbanao.feature.tools.sign.SignUiState
import io.github.zav.pdfbanao.feature.tools.smaller.MakeSmallerScreen
import io.github.zav.pdfbanao.feature.tools.smaller.MakeSmallerUiState
import io.github.zav.pdfbanao.feature.tools.smaller.SmallerOption
import io.github.zav.pdfbanao.feature.tools.smallphoto.MakePhotoSmallerScreen
import io.github.zav.pdfbanao.feature.tools.smallphoto.MakePhotoSmallerUiState
import io.github.zav.pdfbanao.feature.tools.smallphoto.SmallPhotoChoices
import io.github.zav.pdfbanao.feature.tools.takeout.TakeOutPagesScreen
import io.github.zav.pdfbanao.feature.tools.takeout.TakeOutUiState
import io.github.zav.pdfbanao.feature.tools.takeout.TakeOutWay
import java.io.File
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * TalkBack labels, 48 dp touch targets and contrast on every tool's screens, light and dark, at
 * the normal and at 200% font size (task 5.2). The PDFs are not real, so their pictures show
 * icons.
 */
@RunWith(AndroidJUnit4::class)
class ToolsAccessibilityTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private fun pdf(
        id: Long,
        name: String,
        pageCount: Int = 4,
        isLocked: Boolean = false,
    ) = PdfDocumentInfo(
        id = id,
        uri = "content://test/$id",
        name = name,
        sizeBytes = 2_450_000,
        pageCount = pageCount,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = isLocked,
    )

    private val bills = pdf(1, "Bijli bill October 2026.pdf")
    private val statement = pdf(2, "Bank statement.pdf", pageCount = 0, isLocked = true)

    /** A tool screen with its work state; [job] shows the progress screen when it works. */
    private fun tool(
        job: ToolJobState = ToolJobState(),
        afterShowing: ComposeContentTestRule.() -> Unit = {},
        screen: @Composable (ToolJobState, SnackbarHostState) -> Unit,
    ) = composeTestRule.checkAccessibilityEveryWay(afterShowing) {
        screen(job, remember { SnackbarHostState() })
    }

    /** What scrolls under the big button at the bottom can't be read until it is scrolled up. */
    private val toTheEnd: ComposeContentTestRule.() -> Unit = {
        repeat(2) { onNode(hasScrollAction()).performTouchInput { swipeUp() } }
    }

    /**
     * Lets a sheet finish sliding in: on a slow phone its words were measured before its window
     * was on the screen. The check takes a picture of the real screen, so this waits in real time
     * too (like the viewer's Tools sheet, decision 040).
     */
    private val sheetSettled: ComposeContentTestRule.() -> Unit = {
        mainClock.advanceTimeBy(SHEET_SETTLE_MS)
        waitForIdle()
        Thread.sleep(SHEET_SETTLE_MS)
        waitForIdle()
    }

    @Test
    fun pickAPdf() = composeTestRule.checkAccessibilityEveryWay {
        PickPdfsScreen(
            state = PickPdfsUiState(
                tool = PdfTool.MakeSmaller,
                documents = listOf(bills, statement),
                isLoading = false,
            ),
            onEvent = {},
        )
    }

    @Test
    fun pickThePdfsToJoin() = composeTestRule.checkAccessibilityEveryWay {
        PickPdfsScreen(
            state = PickPdfsUiState(
                tool = PdfTool.Join,
                documents = listOf(bills, pdf(3, "Marksheet.pdf")),
                isLoading = false,
                selectedIds = listOf(1),
            ),
            onEvent = {},
        )
    }

    @Test
    fun join() = tool(afterShowing = toTheEnd) { job, snackbar ->
        JoinScreen(
            state = JoinUiState(
                items = listOf(
                    JoinListItem.Pdf(key = 10, document = bills),
                    JoinListItem.Photo(key = 11, photoUri = "content://test/photo"),
                ),
                isLoading = false,
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    private val smallPhoto = MakePhotoSmallerUiState(
        choices = SmallPhotoChoices(
            photo = PageSource("content://test/photo"),
            askedForPhoto = true,
            whitePaper = true,
        ),
        photoSizeBytes = 2_600_000,
    )

    @Test
    fun makePhotoSmaller() = tool(afterShowing = toTheEnd) { job, snackbar ->
        MakePhotoSmallerScreen(
            state = smallPhoto,
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun makePhotoSmallerOptions() = tool { job, snackbar ->
        MakePhotoSmallerScreen(
            state = smallPhoto.copy(
                choices = smallPhoto.choices.copy(exactSize = true, widthText = "200"),
                showOptions = true,
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    private val signing = SignUiState(
        document = bills,
        signature = SavedSignature(File("missing.png"), 300, 100, savedAt = 1),
        pageRatio = 0.707f,
    )

    @Test
    fun sign() = tool { job, snackbar ->
        SignScreen(state = signing, job = job, snackbarHostState = snackbar, onEvent = {})
    }

    @Test
    fun signaturePad() = tool { job, snackbar ->
        SignScreen(
            state = signing.copy(signature = null, showPad = true),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun writeOnCopies() = tool { job, snackbar ->
        WriteOnCopiesScreen(
            state = WriteOnCopiesUiState(
                document = bills,
                text = "केवल SBI KYC के लिए",
                today = "02-12-2026",
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun pageNumbers() = tool { job, snackbar ->
        PageNumbersScreen(
            state = PageNumbersUiState(document = bills, place = PageNumberPlace.BottomRight),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun removePages() = tool { job, snackbar ->
        RemovePagesScreen(
            state = RemovePagesUiState(document = bills, chosenPages = setOf(1)),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun removePagesEveryPageTapped() = tool { job, snackbar ->
        RemovePagesScreen(
            state = RemovePagesUiState(document = bills, chosenPages = setOf(0, 1, 2, 3)),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun takeOutPages() = tool { job, snackbar ->
        TakeOutPagesScreen(
            state = TakeOutUiState(document = bills, chosenPages = setOf(0, 2)),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun takeOutPagesWays() = tool(afterShowing = sheetSettled) { job, snackbar ->
        TakeOutPagesScreen(
            state = TakeOutUiState(
                document = bills,
                way = TakeOutWay.EveryFew,
                showOptions = true,
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    private val pages = List(3) { ArrangePdfPage(key = it.toLong(), page = FromPdf(it)) }

    @Test
    fun arrangePdfPages() = tool { job, snackbar ->
        ArrangePdfScreen(
            state = ArrangePdfUiState(document = bills, pages = pages),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun arrangePdfPagesWithAPageOpen() = tool { job, snackbar ->
        ArrangePdfScreen(
            state = ArrangePdfUiState(document = bills, pages = pages, openPageKey = 1),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun arrangePdfPagesLeaveQuestion() = tool { job, snackbar ->
        ArrangePdfScreen(
            state = ArrangePdfUiState(
                document = bills,
                pages = pages.reversed(),
                showLeaveQuestion = true,
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun makeSmaller() = tool { job, snackbar ->
        MakeSmallerScreen(
            state = MakeSmallerUiState(document = bills),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun makeSmallerOtherSize() = tool { job, snackbar ->
        MakeSmallerScreen(
            state = MakeSmallerUiState(document = bills, option = SmallerOption.OtherSize),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun makingItSmaller() = tool(
        job = ToolJobState(isWorking = true, progress = JobProgress(3, 7, attempt = 2)),
    ) { job, snackbar ->
        MakeSmallerScreen(
            state = MakeSmallerUiState(document = bills, option = SmallerOption.Under200Kb),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun lockWithPassword() = tool { job, snackbar ->
        LockScreen(
            state = LockUiState(
                document = bills,
                password = "test123",
                passwordAgain = "test12",
                showPasswordsDiffer = true,
            ),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun removePassword() = tool(job = ToolJobState(fieldError = AppError.WrongPassword)) {
            job,
            snackbar,
        ->
        UnlockScreen(
            state = UnlockUiState(document = statement, password = "test12"),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun pdfToPhotos() = tool { job, snackbar ->
        PdfToPhotosScreen(
            state = PdfToPhotosUiState(document = bills, chosenPages = setOf(1)),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun pdfToPhotosQuality() = tool { job, snackbar ->
        PdfToPhotosScreen(
            state = PdfToPhotosUiState(document = bills, showOptions = true),
            job = job,
            snackbarHostState = snackbar,
            onEvent = {},
        )
    }

    @Test
    fun pdfsSaved() = composeTestRule.checkAccessibilityEveryWay {
        SavedPdfsScreen(
            state = SavedPdfsUiState(
                listOf(pdf(4, "Bills_page_1.pdf", 1), pdf(5, "Bills_page_2.pdf", 1)),
            ),
            onEvent = {},
        )
    }

    @Test
    fun photosSaved() = composeTestRule.checkAccessibilityEveryWay {
        SavedPhotosScreen(
            state = SavedPhotosUiState(
                folderName = "Bills",
                photos = listOf(
                    PagePhoto("content://test/p1", 0),
                    PagePhoto("content://test/p2", 2),
                ),
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
            ),
            onEvent = {},
        )
    }

    private companion object {
        const val SHEET_SETTLE_MS = 1_000L
    }
}
