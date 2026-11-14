package io.github.zav.pdfbanao.feature.library

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.PDF_MIME_TYPE
import io.github.zav.pdfbanao.core.data.sharePdfIntent
import io.github.zav.pdfbanao.core.data.sharePdfsIntent
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.message
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant

/**
 * The My PDFs screen with its ViewModel. Opening goes to the app's viewer; sharing and "Save as"
 * hand the PDF to other apps or to Android's "save to" screen, and "Open a PDF" opens Android's
 * "open" screen.
 *
 * @param onPdfOpen opens the PDF at this address, with this name, in the viewer.
 */
@Composable
fun LibraryRoute(
    onBack: () -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ignores a second quick tap on the back arrow, which would otherwise close Home too.
    val goBack = dropUnlessResumed(block = onBack)
    LifecycleResumeEffect(Unit) {
        viewModel.onEvent(LibraryEvent.Resumed)
        onPauseOrDispose {}
    }
    val saveTo = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PDF_MIME_TYPE),
    ) { uri ->
        if (uri != null) viewModel.onEvent(LibraryEvent.SaveAsPick(uri.toString()))
    }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.onEvent(LibraryEvent.PdfPick(uri.toString()))
    }
    // A PDF picked with "Open a PDF" opens once it is in the list.
    val currentOnPdfOpen by rememberUpdatedState(onPdfOpen)
    LaunchedEffect(state.openNow) {
        state.openNow?.let { document ->
            viewModel.onEvent(LibraryEvent.OpenNowDone)
            currentOnPdfOpen(document.uri, document.name)
        }
    }
    val shareTitle = stringResource(R.string.share_pdf_title)
    val shareSeveralTitle = stringResource(R.string.share_pdfs_title)
    LibraryScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LibraryEvent.BackClick -> goBack()

                is LibraryEvent.OpenClick -> onPdfOpen(event.document.uri, event.document.name)

                is LibraryEvent.ShareClick ->
                    context.tryToStart(sharePdfIntent(event.document.uri, shareTitle))

                LibraryEvent.SelectionShareClick -> {
                    val chosen = state.documents.filter { it.id in state.selectedIds }
                    if (chosen.isNotEmpty()) {
                        context.tryToStart(
                            sharePdfsIntent(
                                chosen.map {
                                    it.uri
                                },
                                shareSeveralTitle,
                            ),
                        )
                    }
                }

                is LibraryEvent.SaveAsClick -> {
                    viewModel.onEvent(event)
                    saveTo.launch(event.document.name)
                }

                LibraryEvent.OpenAPdfClick -> try {
                    pickPdf.launch(arrayOf(PDF_MIME_TYPE))
                } catch (_: ActivityNotFoundException) {
                    // Every phone with Google Play has Android's "open" screen; nothing else to try.
                }

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/** Starts another app, if the phone has one for it. */
private fun Context.tryToStart(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Android's share menu is always there; nothing else to try.
    }
}

/**
 * The My PDFs screen (PRD F9): a search box, the order of the list, and one row per PDF with its
 * first page, name, pages, size and date, and a ⋮ menu. A long press starts choosing several PDFs
 * to share or delete together. A big "Open a PDF" button at the bottom adds a PDF from elsewhere on
 * the phone (task 3.4). No logic here: it only shows [state] and sends [LibraryEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onEvent: (LibraryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // While choosing, Back stops choosing instead of leaving the screen.
    BackHandler(enabled = state.isSelecting) { onEvent(LibraryEvent.SelectionClear) }
    val snackbarHostState = remember { SnackbarHostState() }
    ShowNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    LibraryDialogs(state = state, onEvent = onEvent)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LibraryTopBar(
                selectedCount = state.selectedIds.size,
                onEvent = onEvent,
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            if (state.isSelecting) SelectionBottomBar(onEvent = onEvent)
        },
        floatingActionButton = {
            if (!state.isSelecting && !state.isLoading) OpenAPdfButton(onEvent = onEvent)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            state.isLoading -> Unit

            state.totalCount == 0 -> Message(
                text = stringResource(R.string.library_empty),
                modifier = Modifier.padding(innerPadding),
            )

            else -> DocumentList(state = state, onEvent = onEvent, contentPadding = innerPadding)
        }
    }
}

/**
 * The bar at the top: the back arrow and "My PDFs", or, while choosing, a ✕ and "2 selected".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    selectedCount: Int,
    onEvent: (LibraryEvent) -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    val isSelecting = selectedCount > 0
    TopAppBar(
        title = {
            Text(
                text = if (isSelecting) {
                    pluralStringResource(R.plurals.library_selected, selectedCount, selectedCount)
                } else {
                    stringResource(R.string.home_my_pdfs)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            if (isSelecting) {
                IconButton(onClick = { onEvent(LibraryEvent.SelectionClear) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.library_stop_selecting),
                    )
                }
            } else {
                IconButton(onClick = { onEvent(LibraryEvent.BackClick) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.back),
                    )
                }
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

/** "Open a PDF", with a folder: picks a PDF on the phone to open and keep in the list. */
@Composable
private fun OpenAPdfButton(onEvent: (LibraryEvent) -> Unit) {
    // Icon and text as content: the version with text = {…} hides the text from TalkBack.
    ExtendedFloatingActionButton(onClick = { onEvent(LibraryEvent.OpenAPdfClick) }) {
        Icon(painterResource(R.drawable.ic_folder), contentDescription = null)
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.open_a_pdf),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** The notes ("Copy saved", "2 PDFs deleted") and problem messages, one at a time, at the bottom. */
@Composable
private fun ShowNotes(
    state: LibraryUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (LibraryEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val noteText = when (val note = state.note) {
        null -> null

        LibraryNote.CopySaved -> stringResource(R.string.copy_saved)

        is LibraryNote.Deleted ->
            pluralStringResource(R.plurals.library_deleted, note.count, note.count)

        is LibraryNote.Removed ->
            pluralStringResource(R.plurals.library_removed, note.count, note.count)
    }
    LaunchedEffect(state.note) {
        if (noteText != null) {
            snackbarHostState.showSnackbar(
                message = noteText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnEvent(LibraryEvent.NoteShown)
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
            currentOnEvent(LibraryEvent.ErrorShown)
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
} + PdfDocumentInfo(
    id = 3,
    uri = "content://preview/3",
    name = "Bank statement.pdf",
    sizeBytes = 180_000,
    pageCount = 0,
    createdAt = Instant.parse("2026-11-11T10:30:00Z"),
    isLocked = true,
    isImported = true,
)

@PreviewLightDarkHindiBigFont
@Composable
private fun LibraryScreenPreview() {
    PdfBanaoTheme {
        LibraryScreen(
            // Previews can't draw real PDFs, so the pictures show the PDF icon.
            state = LibraryUiState(documents = previewDocuments, totalCount = 4, isLoading = false),
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun LibraryScreenSelectingPreview() {
    PdfBanaoTheme {
        LibraryScreen(
            state = LibraryUiState(
                documents = previewDocuments,
                totalCount = 4,
                isLoading = false,
                selectedIds = setOf(0, 2),
            ),
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun LibraryScreenEmptyPreview() {
    PdfBanaoTheme {
        LibraryScreen(state = LibraryUiState(isLoading = false), onEvent = {})
    }
}
