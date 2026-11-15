package io.github.zav.pdfbanao.feature.tools.lock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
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
 * The Lock with password screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfSave opens the Done screen for the locked copy (by its id in My PDFs).
 */
@Composable
fun LockRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LockViewModel =
        hiltViewModel<LockViewModel, LockViewModel.Factory> { it.create(documentId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to lock.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(LockEvent.Job(it)) },
        onPdfsSave = { ids -> onPdfSave(ids.single()) },
        snackbarHostState = snackbarHostState,
    )
    LockScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event ==
                LockEvent.BackClick
            ) {
                goBack()
            } else {
                viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * Lock with password (PRD F15): the picked PDF, the new password typed twice (each box has "Show"),
 * the warning that nobody can open the PDF without it, and one big button. No logic here: it only
 * shows [state] and [job] and sends [LockEvent]s.
 */
@Composable
fun LockScreen(
    state: LockUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (LockEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_lock),
        startLabel = stringResource(R.string.tool_lock),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.lock_working),
        onBack = { onEvent(LockEvent.BackClick) },
        onStart = { onEvent(LockEvent.StartClick) },
        onJobEvent = { onEvent(LockEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    ) { padding ->
        LockForm(
            state = state,
            fieldError = job.fieldError,
            onEvent = onEvent,
            contentPadding = padding,
        )
    }
}

/** The PDF, the two password boxes and the warning. */
@Composable
private fun LockForm(
    state: LockUiState,
    fieldError: AppError?,
    onEvent: (LockEvent) -> Unit,
    contentPadding: PaddingValues,
) {
    val document = state.document ?: return
    val secondBox = remember { FocusRequester() }
    PasswordPage(contentPadding = contentPadding) {
        PickedPdf(document = document)
        Text(text = stringResource(R.string.lock_hint), style = MaterialTheme.typography.bodyLarge)
        PasswordField(
            value = state.password,
            onValueChange = { onEvent(LockEvent.PasswordChange(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = stringResource(R.string.lock_new_password),
            error = fieldError?.message(),
            imeAction = ImeAction.Next,
            textStyle = MaterialTheme.typography.titleLarge,
            // Straight to the second box (not to the first box's Show button).
            onNext = { secondBox.requestFocus() },
        )
        PasswordField(
            value = state.passwordAgain,
            onValueChange = { onEvent(LockEvent.PasswordAgainChange(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(secondBox),
            label = stringResource(R.string.lock_password_again),
            error = if (state.showPasswordsDiffer) {
                stringResource(
                    R.string.lock_passwords_differ,
                )
            } else {
                null
            },
            textStyle = MaterialTheme.typography.titleLarge,
            onDone = { if (state.canStart) onEvent(LockEvent.StartClick) },
        )
        ForgetWarning()
    }
}

/**
 * The page of Lock with password and Remove password: it scrolls (big fonts, the keyboard), and on
 * tablets it is not wider than a phone.
 */
@Composable
internal fun PasswordPage(
    contentPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            content()
        }
    }
}

/** "If you forget this password, nobody can open this file — not even us." (PRD F15) */
@Composable
private fun ForgetWarning() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // The words say it all; the icon only draws the eye.
            Icon(painter = painterResource(R.drawable.ic_info), contentDescription = null)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.lock_warning),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.lock_warning_tip),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

private val previewDocument = PdfDocumentInfo(
    id = 1,
    uri = "content://preview/1",
    name = "Bank statement October 2026.pdf",
    sizeBytes = 420_000,
    pageCount = 4,
    createdAt = Instant.parse("2026-11-15T10:30:00Z"),
    isLocked = false,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun LockPreview() {
    PdfBanaoTheme {
        LockScreen(
            state = LockUiState(
                document = previewDocument,
                password = "test123",
                passwordAgain = "test12",
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun LockDifferentPreview() {
    PdfBanaoTheme {
        LockScreen(
            state = LockUiState(
                document = previewDocument,
                password = "test123",
                passwordAgain = "test12",
                showPasswordsDiffer = true,
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
