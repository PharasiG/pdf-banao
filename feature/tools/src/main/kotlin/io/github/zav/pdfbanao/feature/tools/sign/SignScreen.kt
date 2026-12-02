package io.github.zav.pdfbanao.feature.tools.sign

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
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
 * The Sign a PDF screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfsSave opens the Done screen for the new PDF (by its id in My PDFs).
 */
@Composable
fun SignRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SignViewModel =
        hiltViewModel<SignViewModel, SignViewModel.Factory> { it.create(documentId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to sign.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(SignEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    SignScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            when {
                event == SignEvent.BackClick -> goBack()

                // Closing the pad without a signature: nothing to sign with.
                event == SignEvent.PadDismiss && state.signature == null -> goBack()

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * Sign a PDF (task 5b.7): "Tap the page where your signature goes. Drag it to move it.", the page
 * with the signature on it, the page arrows, Smaller, Bigger and Draw again. The big button: "Save
 * signed PDF". Without a signature, the drawing pad opens first. No logic here: it only shows
 * [state] and [job] and sends [SignEvent]s.
 */
@Composable
fun SignScreen(
    state: SignUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (SignEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.showPad) SignaturePad(onEvent = onEvent)
    ToolScreen(
        title = stringResource(R.string.tool_sign),
        startLabel = stringResource(R.string.sign_save),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.sign_working),
        onBack = { onEvent(SignEvent.BackClick) },
        onStart = { onEvent(SignEvent.StartClick) },
        onJobEvent = { onEvent(SignEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.sign_hint),
                style = MaterialTheme.typography.bodyLarge,
            )
            PageWithSignature(
                state = state,
                onEvent = onEvent,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            )
            SignControls(state = state, onEvent = onEvent)
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun SignPreview() {
    PdfBanaoTheme {
        SignScreen(
            state = SignUiState(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/1",
                    name = "Offer letter.pdf",
                    sizeBytes = 245_000,
                    pageCount = 3,
                    createdAt = Instant.parse("2026-12-02T10:30:00Z"),
                    isLocked = false,
                ),
                pageRatio = 0.707f,
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
