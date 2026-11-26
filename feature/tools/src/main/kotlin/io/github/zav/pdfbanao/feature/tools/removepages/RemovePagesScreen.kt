package io.github.zav.pdfbanao.feature.tools.removepages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ChosenLook
import io.github.zav.pdfbanao.feature.tools.PageTile
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Remove pages screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfsSave opens the Done screen for the new PDF (by its id in My PDFs).
 */
@Composable
fun RemovePagesRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RemovePagesViewModel =
        hiltViewModel<RemovePagesViewModel, RemovePagesViewModel.Factory> {
            it.create(documentId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to remove pages from.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(RemovePagesEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    RemovePagesScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == RemovePagesEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Remove pages (task 5b.4): the PDF's pages as small pictures. A tapped page fades and gets a red
 * cross, and the big button says what it will do: "Save PDF without 2 pages". No logic here: it
 * only shows [state] and [job] and sends [RemovePagesEvent]s.
 */
@Composable
fun RemovePagesScreen(
    state: RemovePagesUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (RemovePagesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val count = state.chosenPages.size
    ToolScreen(
        title = stringResource(R.string.tool_remove_pages),
        startLabel = if (count == 0 || state.allChosen) {
            stringResource(R.string.remove_pages_save_none)
        } else {
            pluralStringResource(R.plurals.remove_pages_save, count, count)
        },
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.remove_pages_working),
        onBack = { onEvent(RemovePagesEvent.BackClick) },
        onStart = { onEvent(RemovePagesEvent.StartClick) },
        onJobEvent = { onEvent(RemovePagesEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        PagesToRemove(state = state, onEvent = onEvent, contentPadding = padding)
    }
}

/** What to do (or why the button is greyed), then the pages, three or more in a row. */
@Composable
private fun PagesToRemove(
    state: RemovePagesUiState,
    onEvent: (RemovePagesEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val document = state.document ?: return
    val layoutDirection = LocalLayoutDirection.current
    LazyVerticalGrid(
        // 3 columns on most phones, more on tablets, like Take out pages.
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier,
        contentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) + 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            end = contentPadding.calculateEndPadding(layoutDirection) + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
            if (state.allChosen) {
                Text(
                    text = stringResource(R.string.remove_pages_all_chosen),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge,
                )
            } else {
                Text(
                    text = stringResource(R.string.remove_pages_hint),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
        items((0 until state.pageCount).toList(), key = { it }) { index ->
            PageTile(
                thumbnail = PdfThumbnail(document.uri, document.sizeBytes, pageIndex = index),
                number = index + 1,
                canChoose = true,
                isChosen = index in state.chosenPages,
                onClick = { onEvent(RemovePagesEvent.PageClick(index)) },
                chosenLook = ChosenLook.Removed,
            )
        }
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
private fun RemovePagesPreview() {
    PdfBanaoTheme {
        RemovePagesScreen(
            state = RemovePagesUiState(document = previewDocument, chosenPages = setOf(1, 4)),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
