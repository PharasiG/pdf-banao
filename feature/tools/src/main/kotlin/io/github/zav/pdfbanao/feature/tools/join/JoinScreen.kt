package io.github.zav.pdfbanao.feature.tools.join

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Join PDFs screen with its ViewModel. "Add photos" opens Android's photo picker.
 *
 * @param addedPdfIds the PDFs picked after "Add PDFs" (by their ids in My PDFs), until
 *   [onAddedPdfsTake] says they are in the list.
 * @param onAddPdfs opens the "pick your PDF" step, to add PDFs.
 * @param onPdfsSave opens the Done screen for the joined PDF.
 */
@Composable
fun JoinRoute(
    documentIds: List<Long>,
    addedPdfIds: List<Long>?,
    onAddedPdfsTake: () -> Unit,
    onBack: () -> Unit,
    onAddPdfs: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: JoinViewModel =
        hiltViewModel<JoinViewModel, JoinViewModel.Factory> { it.create(documentIds) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentOnAddedPdfsTake by rememberUpdatedState(onAddedPdfsTake)
    LaunchedEffect(addedPdfIds) {
        addedPdfIds?.let {
            viewModel.onEvent(JoinEvent.PdfsAdd(it))
            currentOnAddedPdfsTake()
        }
    }
    val pickPhotos = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PHOTOS_AT_ONCE),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.onEvent(JoinEvent.PhotosPick(uris.map(Uri::toString)))
    }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(JoinEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    JoinScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            when (event) {
                JoinEvent.BackClick -> goBack()

                JoinEvent.AddPdfsClick -> onAddPdfs()

                JoinEvent.AddPhotosClick -> pickPhotos.launch(
                    PickVisualMediaRequest(
                        mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly,
                        // Newer pickers number the photos as the user taps them.
                        isOrderedSelection = true,
                    ),
                )

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/** The most photos "Add photos" picks at once (more can be added again). */
private const val MAX_PHOTOS_AT_ONCE = 50

/**
 * Join PDFs (PRD F12): how many pages the joined PDF will have, the PDFs and photos in order (tap
 * one to move or remove it, or hold and drag it), "Add PDFs" and "Add photos", and the big "Join
 * PDFs" button. While joining, the progress screen. No logic here: it only shows [state] and [job]
 * and sends [JoinEvent]s.
 */
@Composable
fun JoinScreen(
    state: JoinUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (JoinEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_join),
        startLabel = stringResource(R.string.tool_join),
        canStart = state.canJoin,
        job = job,
        workingTitle = stringResource(R.string.join_working),
        onBack = { onEvent(JoinEvent.BackClick) },
        onStart = { onEvent(JoinEvent.JoinClick) },
        onJobEvent = { onEvent(JoinEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        JoinList(state = state, onEvent = onEvent, contentPadding = padding)
    }
}

private val previewItems = listOf(
    JoinListItem.Pdf(
        key = 0,
        document = PdfDocumentInfo(
            id = 1,
            uri = "content://preview/1",
            name = "Bijli bill October 2026.pdf",
            sizeBytes = 245_000,
            pageCount = 3,
            createdAt = Instant.parse("2026-11-12T10:30:00Z"),
            isLocked = false,
        ),
    ),
    JoinListItem.Photo(key = 1, photoUri = "content://preview/photo"),
    JoinListItem.Pdf(
        key = 2,
        document = PdfDocumentInfo(
            id = 2,
            uri = "content://preview/2",
            name = "Marksheet 2026.pdf",
            sizeBytes = 120_000,
            pageCount = 1,
            createdAt = Instant.parse("2026-11-11T10:30:00Z"),
            isLocked = false,
        ),
    ),
)

@PreviewLightDarkHindiBigFont
@Composable
private fun JoinScreenPreview() {
    PdfBanaoTheme {
        JoinScreen(
            state = JoinUiState(items = previewItems, isLoading = false),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun JoinScreenTooFewPreview() {
    PdfBanaoTheme {
        JoinScreen(
            state = JoinUiState(items = previewItems.take(1), isLoading = false),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
