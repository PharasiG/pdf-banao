package io.github.zav.pdfbanao.feature.tools.takeout

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Take out pages screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfsSave opens the Done screen for the new PDFs (by their ids in My PDFs).
 */
@Composable
fun TakeOutPagesRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TakeOutPagesViewModel =
        hiltViewModel<TakeOutPagesViewModel, TakeOutPagesViewModel.Factory> {
            it.create(documentId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to take pages out of.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(TakeOutEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    TakeOutPagesScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == TakeOutEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Take out pages (PRD F13): the PDF's pages as small pictures. Tapping pages chooses them, and the
 * big button saves them as a new PDF. "Options" at the top has the other ways: each page as its own
 * PDF, or one PDF for every few pages. No logic here: it only shows [state] and [job] and sends
 * [TakeOutEvent]s.
 */
@Composable
fun TakeOutPagesScreen(
    state: TakeOutUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (TakeOutEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.showOptions) WaysSheet(state = state, onEvent = onEvent)
    ToolScreen(
        title = stringResource(R.string.tool_take_out_pages),
        startLabel = startLabel(state),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.take_out_working),
        onBack = { onEvent(TakeOutEvent.BackClick) },
        onStart = { onEvent(TakeOutEvent.StartClick) },
        onJobEvent = { onEvent(TakeOutEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        actions = {
            if (state.ways.size > 1) {
                TextButton(
                    onClick = { onEvent(TakeOutEvent.OptionsClick) },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Icon(painter = painterResource(R.drawable.ic_tune), contentDescription = null)
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(stringResource(R.string.options))
                }
            }
        },
    ) { padding ->
        PageGrid(state = state, onEvent = onEvent, contentPadding = padding)
    }
}

/** "Save 3 pages as a new PDF", or "Make 6 PDFs". */
@Composable
private fun startLabel(state: TakeOutUiState): String {
    val count = state.newPdfCount
    return when (state.way) {
        TakeOutWay.ChosenPages -> {
            val pages = state.chosenPages.size
            if (pages == 0) {
                stringResource(R.string.take_out_save_none)
            } else {
                pluralStringResource(R.plurals.take_out_save_pages, pages, pages)
            }
        }

        TakeOutWay.EachPage, TakeOutWay.EveryFew ->
            pluralStringResource(R.plurals.take_out_make_pdfs, count, count)
    }
}

private val previewDocument = PdfDocumentInfo(
    id = 1,
    uri = "content://preview/1",
    name = "Bijli bill October 2026.pdf",
    sizeBytes = 245_000,
    pageCount = 7,
    createdAt = Instant.parse("2026-11-12T10:30:00Z"),
    isLocked = false,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun TakeOutChosenPreview() {
    PdfBanaoTheme {
        TakeOutPagesScreen(
            state = TakeOutUiState(document = previewDocument, chosenPages = setOf(0, 3)),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun TakeOutEveryFewPreview() {
    PdfBanaoTheme {
        TakeOutPagesScreen(
            state = TakeOutUiState(
                document = previewDocument,
                way = TakeOutWay.EveryFew,
                pagesEach = 3,
                showOptions = true,
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
