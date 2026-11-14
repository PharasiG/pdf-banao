package io.github.zav.pdfbanao.feature.tools.arrange

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Arrange PDF pages screen with its ViewModel, for the PDF [documentId] in My PDFs. "Add
 * photos" opens Android's photo picker.
 *
 * @param onPdfsSave opens the Done screen for the new PDF (by its id in My PDFs).
 */
@Composable
fun ArrangePdfRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArrangePdfViewModel =
        hiltViewModel<ArrangePdfViewModel, ArrangePdfViewModel.Factory> { it.create(documentId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app (nothing to arrange), or the user chose to leave.
    LaunchedEffect(state.isGone, state.leave) {
        if (state.isGone || state.leave) currentGoBack()
    }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PHOTOS_AT_ONCE),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onEvent(ArrangePdfEvent.PhotosPick(uris.map(Uri::toString)))
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(ArrangePdfEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    ArrangePdfScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == ArrangePdfEvent.AddPhotosClick) {
                pickPhotos.launch(
                    PickVisualMediaRequest(
                        mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly,
                        // Newer pickers number the photos as the user taps them.
                        isOrderedSelection = true,
                    ),
                )
            } else {
                viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/** The most photos "Add photos" picks at once (more can be added again), like Join. */
private const val MAX_PHOTOS_AT_ONCE = 50

/**
 * Arrange PDF pages (PRD F14): the PDF's pages as small pictures, like the Arrange pages screen
 * for photos. Tap a page to turn, move or delete it, or hold and drag it; "Add photos" adds pages
 * at the end. The big button saves it all as a new PDF; the PDF itself doesn't change. Back with
 * changes asks first. While saving, the progress screen. No logic here: it only shows [state] and
 * [job] and sends [ArrangePdfEvent]s.
 */
@Composable
fun ArrangePdfScreen(
    state: ArrangePdfUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ArrangePdfEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // While saving, Back cancels instead (ToolScreen).
    BackHandler(enabled = !job.isWorking && state.hasChanges) {
        onEvent(ArrangePdfEvent.BackClick)
    }
    if (state.showLeaveQuestion) {
        LeaveWithoutSavingDialog(
            onStay = { onEvent(ArrangePdfEvent.LeaveDismiss) },
            onLeave = { onEvent(ArrangePdfEvent.LeaveConfirm) },
        )
    }
    DeletedPageNote(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    PageOptions(state = state, onEvent = onEvent)
    ToolScreen(
        title = stringResource(R.string.tool_arrange_pages),
        startLabel = stringResource(R.string.arrange_pdf_save),
        canStart = state.canSave,
        job = job,
        workingTitle = stringResource(R.string.arrange_pdf_working),
        onBack = { onEvent(ArrangePdfEvent.BackClick) },
        onStart = { onEvent(ArrangePdfEvent.SaveClick) },
        onJobEvent = { onEvent(ArrangePdfEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        PdfPageGrid(
            state = state,
            onEvent = onEvent,
            contentPadding = padding,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The open page's options sheet, if a page is open. */
@Composable
private fun PageOptions(
    state: ArrangePdfUiState,
    onEvent: (ArrangePdfEvent) -> Unit,
) {
    val index = state.pages.indexOfFirst { it.key == state.openPageKey }
    if (index < 0) return
    val key = state.pages[index].key
    PdfPageOptionsSheet(
        pageNumber = index + 1,
        pageCount = state.pages.size,
        onTurnRight = { onEvent(ArrangePdfEvent.TurnRight(key)) },
        onMoveTo = { number ->
            onEvent(ArrangePdfEvent.MovePage(key, state.pages[number - 1].key))
        },
        onDelete = { onEvent(ArrangePdfEvent.DeletePage(key)) },
        onDismiss = { onEvent(ArrangePdfEvent.PageOptionsDismiss) },
    )
}

/** "Page 3 deleted" with Undo, after a page is deleted. */
@Composable
private fun DeletedPageNote(
    state: ArrangePdfUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ArrangePdfEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val deletedText = state.deletedPage?.let { stringResource(R.string.page_deleted, it.number) }
    val undoText = stringResource(R.string.undo)
    // Keyed by the deleted page itself, so deleting another page shows a new note.
    LaunchedEffect(state.deletedPage) {
        if (deletedText != null) {
            val result = snackbarHostState.showSnackbar(
                message = deletedText,
                actionLabel = undoText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(ArrangePdfEvent.UndoDelete)
            }
            currentOnEvent(ArrangePdfEvent.DeletedNoteShown)
        }
    }
}

private val previewDocument = PdfDocumentInfo(
    id = 1,
    uri = "content://preview/1",
    name = "Bijli bill October 2026.pdf",
    sizeBytes = 245_000,
    pageCount = 5,
    createdAt = Instant.parse("2026-11-12T10:30:00Z"),
    isLocked = false,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun ArrangePdfScreenPreview() {
    PdfBanaoTheme {
        ArrangePdfScreen(
            // Previews can't draw real pages, so the pictures show the PDF icon.
            state = ArrangePdfUiState(
                document = previewDocument,
                pages = listOf(
                    ArrangePdfPage(2, ArrangedPage.FromPdf(2)),
                    ArrangePdfPage(0, ArrangedPage.FromPdf(0, turn = 90)),
                    ArrangePdfPage(1, ArrangedPage.FromPdf(1)),
                    ArrangePdfPage(5, ArrangedPage.FromPhoto(PageSource("content://preview/p"))),
                ),
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun ArrangePdfScreenNoPagesPreview() {
    PdfBanaoTheme {
        ArrangePdfScreen(
            state = ArrangePdfUiState(document = previewDocument, pages = emptyList()),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
