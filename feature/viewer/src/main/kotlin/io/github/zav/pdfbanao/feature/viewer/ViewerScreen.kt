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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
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
 * @param onToolOpen opens a tool from "Tools for this PDF" on the PDF, by its id in My PDFs.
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
    val lifecycleOwner = LocalLifecycleOwner.current
    val shareTitle = stringResource(R.string.share_pdf_title)
    // Like Back, a second quick tap mustn't open the tool twice.
    val openTool = { tool: ToolLook, documentId: Long ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            onToolOpen(tool, documentId)
        }
    }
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

                is ViewerEvent.ToolClick -> {
                    viewModel.onEvent(event)
                    state.document?.let { openTool(event.tool, it.id) }
                }

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * The viewer (PRD F10): the PDF's pages one under the other, each one zoomed with two fingers or a
 * double tap, and "Page 3 of 12" at the bottom, which opens "Go to page". The top bar has the
 * PDF's name, Tools (for a PDF in My PDFs: "Tools for this PDF", task 5b.5) and Share. A locked PDF
 * first asks for its password.
 * No logic here: it only shows [state], asks [pageLoader] for pages, and sends [ViewerEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    state: ViewerUiState,
    pageLoader: PdfPageLoader,
    onEvent: (ViewerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ViewerDialogs(state = state, onEvent = onEvent)
    if (state.showTools) ToolsSheet(tools = state.tools, onEvent = onEvent)
    Scaffold(
        modifier = modifier,
        topBar = {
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
        },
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
