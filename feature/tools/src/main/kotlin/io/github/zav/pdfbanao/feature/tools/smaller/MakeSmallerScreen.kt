package io.github.zav.pdfbanao.feature.tools.smaller

import androidx.compose.material3.SnackbarHostState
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
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Make PDF smaller screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfSave opens the Done screen for the new PDF: its id in My PDFs, its size before
 *   (null if unknown) and whether its text became pictures.
 */
@Composable
fun MakeSmallerRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfSave: (documentId: Long, sizeBeforeBytes: Long?, textBecamePictures: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MakeSmallerViewModel =
        hiltViewModel<MakeSmallerViewModel, MakeSmallerViewModel.Factory> {
            it.create(documentId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to make smaller.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(MakeSmallerEvent.Job(it)) },
        onPdfsSave = { ids ->
            val id = ids.single()
            val made = viewModel.madeSmaller(id)
            onPdfSave(id, made?.sizeBeforeBytes, made?.textBecamePictures == true)
        },
        snackbarHostState = snackbarHostState,
    )
    MakeSmallerScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == MakeSmallerEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Make PDF smaller (PRD F11): the picked PDF, then how much smaller: three levels, or under a size
 * for upload forms. One big button makes the smaller copy. No logic here: it only shows [state]
 * and [job] and sends [MakeSmallerEvent]s.
 */
@Composable
fun MakeSmallerScreen(
    state: MakeSmallerUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (MakeSmallerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_make_smaller),
        startLabel = stringResource(R.string.tool_make_smaller),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.smaller_working),
        onBack = { onEvent(MakeSmallerEvent.BackClick) },
        onStart = { onEvent(MakeSmallerEvent.StartClick) },
        onJobEvent = { onEvent(MakeSmallerEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        workingDetail = workingDetail(state.targetBytes, job.progress),
    ) { padding ->
        SmallerChoices(state = state, onEvent = onEvent, contentPadding = padding)
    }
}

/** "Making it fit under 200 kB (try 2)", or "Trying a stronger way (try 2)" for a level. */
@Composable
private fun workingDetail(
    targetBytes: Long?,
    progress: JobProgress?,
): String? {
    val attempt = progress?.attempt ?: 1
    return when {
        targetBytes != null && attempt > 1 ->
            stringResource(R.string.making_pdf_fit_try, formatFileSize(targetBytes), attempt)

        targetBytes != null -> stringResource(R.string.making_pdf_fit, formatFileSize(targetBytes))

        attempt > 1 -> stringResource(R.string.smaller_working_try, attempt)

        else -> null
    }
}

private val previewDocument = PdfDocumentInfo(
    id = 1,
    uri = "content://preview/1",
    name = "Bijli bill October 2026.pdf",
    sizeBytes = 4_200_000,
    pageCount = 7,
    createdAt = Instant.parse("2026-11-12T10:30:00Z"),
    isLocked = false,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun MakeSmallerPreview() {
    PdfBanaoTheme {
        MakeSmallerScreen(
            state = MakeSmallerUiState(document = previewDocument),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun MakeSmallerOtherSizePreview() {
    PdfBanaoTheme {
        MakeSmallerScreen(
            state = MakeSmallerUiState(
                document = previewDocument.copy(sizeBytes = 150_000),
                option = SmallerOption.OtherSize,
                otherSize = "300",
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
