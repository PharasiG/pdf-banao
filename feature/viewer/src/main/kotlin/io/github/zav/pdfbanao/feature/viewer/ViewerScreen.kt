package io.github.zav.pdfbanao.feature.viewer

import android.content.ActivityNotFoundException
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.sharePdfIntent
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.message
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/**
 * The viewer with its ViewModel, for the PDF at [uri] named [name] (PRD F10).
 *
 * @param onToolOpen opens a tool from "Tools for this PDF" on the PDF, by its id in My PDFs (for a
 *   PDF from another app, the copy saved there first, question 14).
 * @param isFromAnotherApp true for a PDF another app sent ("Open with PDF Banao" or Share): its
 *   [name] is empty and is looked up.
 */
@Composable
fun ViewerRoute(
    uri: String,
    name: String,
    onBack: () -> Unit,
    onToolOpen: (tool: ToolLook, documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    isFromAnotherApp: Boolean = false,
    viewModel: ViewerViewModel = hiltViewModel<ViewerViewModel, ViewerViewModel.Factory> {
        it.create(uri, name, isFromAnotherApp)
    },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val shareTitle = stringResource(R.string.share_pdf_title)
    OpenToolWhenAsked(
        toolToOpen = state.toolToOpen,
        onToolOpen = onToolOpen,
        onEvent = viewModel::onEvent,
    )
    AskStoragePermission(
        permissionToAsk = state.permissionToAsk,
        onEvent = viewModel::onEvent,
    )
    ViewerScreen(
        state = state,
        pageLoader = viewModel::pagePicture,
        onEvent = { event ->
            when (event) {
                ViewerEvent.BackClick, ViewerEvent.PasswordDismiss -> goBack()

                ViewerEvent.ShareClick -> try {
                    context.startActivity(sharePdfIntent(uri, shareTitle))
                } catch (_: ActivityNotFoundException) {
                    // Android's share menu is always there; nothing else to try.
                }

                ViewerEvent.AppSettingsClick -> context.openAppSettings()

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * The viewer (PRD F10): the PDF's pages one under the other, each one zoomed with two fingers or a
 * double tap, and "Page 3 of 12" at the bottom, which opens "Go to page". The top bar has the
 * PDF's name, Tools ("Tools for this PDF", task 5b.5) and Share. A PDF from another app that isn't
 * in My PDFs has "Save to My PDFs" at the bottom (question 14). A locked PDF first asks for its
 * password.
 * No logic here: it only shows [state], asks [pageLoader] for pages, and sends [ViewerEvent]s.
 */
@Composable
fun ViewerScreen(
    state: ViewerUiState,
    pageLoader: PdfPageLoader,
    onEvent: (ViewerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ViewerDialogs(state = state, onEvent = onEvent)
    if (state.showTools) {
        ToolsSheet(
            tools = state.tools,
            savesCopyFirst = state.document == null,
            onEvent = onEvent,
        )
    }
    val snackbarHostState = remember { SnackbarHostState() }
    ViewerNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (state.showSaveButton) {
                SaveBar(isSaving = state.isSaving, onClick = { onEvent(ViewerEvent.SaveClick) })
            }
        },
        topBar = { ViewerTopBar(state = state, onEvent = onEvent) },
    ) { innerPadding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
        when {
            state.isOpening -> Opening(modifier = contentModifier)

            state.problem != null -> Message(
                text = state.problem.message(),
                modifier = contentModifier,
            )

            state.pageCount > 0 -> PageList(
                state = state,
                pageLoader = pageLoader,
                onEvent = onEvent,
                modifier = contentModifier,
            )
        }
    }
}

/** The PDF's name, the back arrow, Tools (when there are tools for this PDF) and Share. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ViewerTopBar(
    state: ViewerUiState,
    onEvent: (ViewerEvent) -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = state.name.ifEmpty { stringResource(R.string.viewer_no_name) },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        navigationIcon = {
            IconButton(onClick = { onEvent(ViewerEvent.BackClick) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        actions = {
            if (state.tools.isNotEmpty()) {
                ToolsButton(onClick = { onEvent(ViewerEvent.ToolsClick) })
            }
            IconButton(onClick = { onEvent(ViewerEvent.ShareClick) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_share),
                    contentDescription = stringResource(R.string.share),
                )
            }
        },
    )
}

/** "Opening your PDF…" with a spinning circle, while the PDF opens. */
@Composable
private fun Opening(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.viewer_opening),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** A message in the middle of the screen, like why the PDF can't be opened. */
@Composable
private fun Message(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            modifier = Modifier.widthIn(max = 480.dp),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun ViewerScreenPreview() {
    PdfBanaoTheme {
        ViewerScreen(
            // Previews can't draw real PDFs, so the pages show white.
            state = ViewerUiState(
                name = "Bijli bill.pdf",
                isOpening = false,
                pageShapes = List(3) { 842f / 595f },
            ),
            pageLoader = { _, _ -> null },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun ViewerScreenFromWhatsAppPreview() {
    PdfBanaoTheme {
        ViewerScreen(
            state = ViewerUiState(
                name = "Admission form.pdf",
                isOpening = false,
                pageShapes = List(2) { 842f / 595f },
                canSaveCopy = true,
            ),
            pageLoader = { _, _ -> null },
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun ViewerScreenLockedPreview() {
    PdfBanaoTheme {
        ViewerScreen(
            state = ViewerUiState(
                name = "Bank statement.pdf",
                isOpening = false,
                passwordPrompt = PasswordPrompt.WrongPassword,
            ),
            pageLoader = { _, _ -> null },
            onEvent = {},
        )
    }
}
