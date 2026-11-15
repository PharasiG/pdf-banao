package io.github.zav.pdfbanao.feature.tools.pick

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.PDF_MIME_TYPE
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfDocumentRow
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.message
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.PdfTool
import java.time.Instant

/**
 * The "pick your PDF" step of [tool], with its ViewModel. "Pick from your phone" opens Android's
 * "open" screen.
 *
 * @param onPick goes on to the tool with the picked PDFs' ids in My PDFs, in order.
 */
@Composable
fun PickPdfsRoute(
    tool: PdfTool,
    onBack: () -> Unit,
    onPick: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    isAdding: Boolean = false,
    viewModel: PickPdfsViewModel = hiltViewModel<PickPdfsViewModel, PickPdfsViewModel.Factory> {
        it.create(tool, isAdding)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close Home too.
    val goBack = dropUnlessResumed(block = onBack)
    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(PickPdfsEvent.Resumed)
        onPauseOrDispose {}
    }
    val pickOnPhone = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) viewModel.onEvent(PickPdfsEvent.FromPhonePick(it.toString()))
    }
    val currentOnPick by rememberUpdatedState(onPick)
    LaunchedEffect(state.picked) {
        state.picked?.let { picked ->
            viewModel.onEvent(PickPdfsEvent.PickedHandled)
            currentOnPick(picked.map { it.id })
        }
    }
    PickPdfsScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                PickPdfsEvent.BackClick -> goBack()

                PickPdfsEvent.FromPhoneClick -> try {
                    pickOnPhone.launch(arrayOf(PDF_MIME_TYPE))
                } catch (_: ActivityNotFoundException) {
                    // Every phone with Google Play has Android's "open" screen.
                }

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * The "pick your PDF" step (PRD §5): the tool's name at the top, "Pick a PDF" (or "Pick the PDFs"
 * for Join), a big "Pick from your phone" button, then the PDFs in My PDFs. A tap picks a PDF; for
 * Join, taps tick PDFs and Next at the bottom goes on. No logic here: it only shows [state] and
 * sends [PickPdfsEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickPdfsScreen(
    state: PickPdfsUiState,
    onEvent: (PickPdfsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    ShowNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(state.tool.title),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(PickPdfsEvent.BackClick) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
        bottomBar = {
            if (state.tool.picksMany) {
                NextBar(enabled = state.canGoOn, isAdding = state.isAdding, onEvent = onEvent)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "top") { Top(state = state, onEvent = onEvent) }
            if (!state.isLoading && state.documents.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(state.tool.noPdfsText),
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(16.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            items(state.documents, key = { it.id }) { document ->
                DocumentRow(document = document, state = state, onEvent = onEvent)
                HorizontalDivider(modifier = Modifier.widthIn(max = 640.dp))
            }
        }
    }
}

/** "Pick a PDF" (with how many for Join), "Pick from your phone", and "Your PDFs". */
@Composable
private fun Top(
    state: PickPdfsUiState,
    onEvent: (PickPdfsEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val tool = state.tool
        Text(
            text = stringResource(tool.pickHeading),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
        )
        if (tool.picksMany) {
            val fewest = state.fewestPdfs
            Text(
                text = pluralStringResource(R.plurals.pick_many_hint, fewest, fewest),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        OutlinedButton(
            onClick = { onEvent(PickPdfsEvent.FromPhoneClick) },
            enabled = !state.isAddingFromPhone,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Icon(painter = painterResource(R.drawable.ic_folder), contentDescription = null)
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(
                text = stringResource(R.string.pick_from_phone),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
        if (state.documents.isNotEmpty()) {
            Text(
                text = stringResource(tool.yourPdfsHeading),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/** One PDF. For Join, a tick box shows whether it is chosen. */
@Composable
private fun DocumentRow(
    document: PdfDocumentInfo,
    state: PickPdfsUiState,
    onEvent: (PickPdfsEvent) -> Unit,
) {
    val isSelected = document.id in state.selectedIds
    PdfDocumentRow(
        document = document,
        onClick = { onEvent(PickPdfsEvent.PdfClick(document)) },
        modifier = Modifier.widthIn(max = 640.dp),
        isSelected = isSelected,
        trailingContent = if (state.tool.picksMany) {
            {
                // The row does the choosing, so TalkBack reads the name with the tick.
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else {
            null
        },
    )
}

/** Join: Next (or Add, when adding), big, at the bottom. It works once enough PDFs are ticked. */
@Composable
private fun NextBar(
    enabled: Boolean,
    isAdding: Boolean,
    onEvent: (PickPdfsEvent) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = { onEvent(PickPdfsEvent.NextClick) },
                enabled = enabled,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(
                    text = stringResource(if (isAdding) R.string.pick_add else R.string.next),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/** "Pick a PDF"; "Pick the PDFs" for Join; "Pick a locked PDF" for Remove password. */
private val PdfTool.pickHeading: Int
    get() = when {
        picksMany -> R.string.pick_many
        usesLockedPdfs -> R.string.pick_one_locked
        else -> R.string.pick_one
    }

/** The heading over My PDFs: "Your PDFs", or "Your locked PDFs" for Remove password. */
private val PdfTool.yourPdfsHeading: Int
    get() = if (usesLockedPdfs) R.string.pick_your_locked_pdfs else R.string.pick_your_pdfs

/** What the list says when it has no PDFs the tool can use. */
private val PdfTool.noPdfsText: Int
    get() = if (usesLockedPdfs) R.string.pick_no_locked_pdfs else R.string.pick_no_pdfs

/** "“Bank.pdf” is locked…" (a PDF the tool can't use) and problem messages, at the bottom. */
@Composable
private fun ShowNotes(
    state: PickPdfsUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (PickPdfsEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val refusedText = state.refusedPdf?.let { stringResource(state.tool.refusedNote, it.name) }
    LaunchedEffect(refusedText) {
        if (refusedText != null) {
            snackbarHostState.showSnackbar(
                message = refusedText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnEvent(PickPdfsEvent.RefusedNoteShown)
        }
    }
    val errorText = state.error?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(
                message = errorText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnEvent(PickPdfsEvent.ErrorShown)
        }
    }
}

private val previewDocuments = List(3) {
    PdfDocumentInfo(
        id = it.toLong(),
        uri = "content://preview/$it",
        name = "PDF_Banao_1$it-Nov-2026_10-30.pdf",
        sizeBytes = 245_000L * (it + 1),
        pageCount = it + 1,
        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
        isLocked = false,
    )
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PickOnePreview() {
    PdfBanaoTheme {
        PickPdfsScreen(
            state = PickPdfsUiState(
                tool = PdfTool.MakeSmaller,
                documents = previewDocuments,
                isLoading = false,
            ),
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PickManyPreview() {
    PdfBanaoTheme {
        PickPdfsScreen(
            state = PickPdfsUiState(
                tool = PdfTool.Join,
                documents = previewDocuments,
                isLoading = false,
                selectedIds = listOf(2, 0),
            ),
            onEvent = {},
        )
    }
}
