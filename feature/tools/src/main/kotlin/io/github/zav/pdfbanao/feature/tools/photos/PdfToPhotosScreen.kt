package io.github.zav.pdfbanao.feature.tools.photos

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
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The PDF to photos screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPhotosSave opens the "photos saved" screen.
 */
@Composable
fun PdfToPhotosRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPhotosSave: (PagePhotos) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PdfToPhotosViewModel =
        hiltViewModel<PdfToPhotosViewModel, PdfToPhotosViewModel.Factory> {
            it.create(documentId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to make photos of.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(PdfToPhotosEvent.Job(it)) },
        // This tool saves photos, not PDFs.
        onPdfsSave = {},
        snackbarHostState = snackbarHostState,
        onPhotosSave = onPhotosSave,
    )
    PdfToPhotosScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == PdfToPhotosEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * PDF to photos (PRD F16): the PDF's pages as small pictures. Every page becomes a photo, or only
 * the pages the user taps. "Options" at the top has the photo quality. No logic here: it only
 * shows [state] and [job] and sends [PdfToPhotosEvent]s.
 */
@Composable
fun PdfToPhotosScreen(
    state: PdfToPhotosUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (PdfToPhotosEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.showOptions) QualitySheet(state = state, onEvent = onEvent)
    val count = state.pagesToMake.size
    ToolScreen(
        title = stringResource(R.string.tool_pdf_to_photos),
        startLabel = pluralStringResource(R.plurals.photos_make, count, count),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.photos_working),
        onBack = { onEvent(PdfToPhotosEvent.BackClick) },
        onStart = { onEvent(PdfToPhotosEvent.StartClick) },
        onJobEvent = { onEvent(PdfToPhotosEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        actions = {
            TextButton(
                onClick = { onEvent(PdfToPhotosEvent.OptionsClick) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(painter = painterResource(R.drawable.ic_tune), contentDescription = null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.options))
            }
        },
    ) { padding ->
        PhotoPageGrid(state = state, onEvent = onEvent, contentPadding = padding)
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
private fun PdfToPhotosAllPagesPreview() {
    PdfBanaoTheme {
        PdfToPhotosScreen(
            state = PdfToPhotosUiState(document = previewDocument),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PdfToPhotosChosenPreview() {
    PdfBanaoTheme {
        PdfToPhotosScreen(
            state = PdfToPhotosUiState(document = previewDocument, chosenPages = setOf(0, 3)),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PdfToPhotosQualityPreview() {
    PdfBanaoTheme {
        PdfToPhotosScreen(
            state = PdfToPhotosUiState(
                document = previewDocument,
                quality = PhotoQuality.High,
                showOptions = true,
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
