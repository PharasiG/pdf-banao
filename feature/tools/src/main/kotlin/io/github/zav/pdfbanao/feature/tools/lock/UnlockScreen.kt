package io.github.zav.pdfbanao.feature.tools.lock

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PasswordField
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.message
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.PickedPdf
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Remove password screen with its ViewModel, for the locked PDF [documentId] in My PDFs.
 *
 * @param onPdfSave opens the Done screen for the copy without a password (by its id in My PDFs).
 */
@Composable
fun UnlockRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UnlockViewModel =
        hiltViewModel<UnlockViewModel, UnlockViewModel.Factory> { it.create(documentId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to unlock.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(UnlockEvent.Job(it)) },
        onPdfsSave = { ids -> onPdfSave(ids.single()) },
        snackbarHostState = snackbarHostState,
    )
    UnlockScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == UnlockEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Remove password (PRD F15): the picked locked PDF, its password (with "Show"), and one big
 * button. A wrong password says so under the box. No logic here: it only shows [state] and [job]
 * and sends [UnlockEvent]s.
 */
@Composable
fun UnlockScreen(
    state: UnlockUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (UnlockEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_unlock),
        startLabel = stringResource(R.string.tool_unlock),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.unlock_working),
        onBack = { onEvent(UnlockEvent.BackClick) },
        onStart = { onEvent(UnlockEvent.StartClick) },
        onJobEvent = { onEvent(UnlockEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        UnlockForm(state = state, fieldError = job.fieldError, onEvent = onEvent, padding = padding)
    }
}

@Composable
private fun UnlockForm(
    state: UnlockUiState,
    fieldError: AppError?,
    onEvent: (UnlockEvent) -> Unit,
    padding: PaddingValues,
) {
    val document = state.document ?: return
    PasswordPage(contentPadding = padding) {
        PickedPdf(document = document)
        Text(
            text = stringResource(R.string.unlock_hint),
            style = MaterialTheme.typography.bodyLarge,
        )
        PasswordField(
            value = state.password,
            onValueChange = { onEvent(UnlockEvent.PasswordChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            error = fieldError?.message(),
            textStyle = MaterialTheme.typography.titleLarge,
            onDone = { if (state.canStart) onEvent(UnlockEvent.StartClick) },
        )
    }
}

private val previewDocument = PdfDocumentInfo(
    id = 1,
    uri = "content://preview/1",
    name = "Bank statement October 2026.pdf",
    sizeBytes = 420_000,
    pageCount = 0,
    createdAt = Instant.parse("2026-11-15T10:30:00Z"),
    isLocked = true,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun UnlockPreview() {
    PdfBanaoTheme {
        UnlockScreen(
            state = UnlockUiState(document = previewDocument, password = "test12"),
            job = ToolJobState(fieldError = AppError.WrongPassword),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
