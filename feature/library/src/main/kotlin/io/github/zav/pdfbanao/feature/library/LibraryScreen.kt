package io.github.zav.pdfbanao.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.openPdfInAnotherApp
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfDocumentRow
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant

/** The My PDFs screen with its ViewModel. Tapping a PDF opens it in another app for now. */
@Composable
fun LibraryRoute(
    onBack: () -> Unit,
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
    LibraryScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                LibraryEvent.BackClick -> goBack()

                // Until the app's own viewer comes (task 3.3), another app shows the PDF.
                is LibraryEvent.DocumentClick ->
                    if (!context.openPdfInAnotherApp(event.document.uri)) {
                        viewModel.onEvent(LibraryEvent.NoAppToOpen)
                    }

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * The My PDFs screen (PRD F9): a search box, the order of the list, and one row per PDF with its
 * first page, name, pages, size and date. No logic here: it only shows [state] and sends
 * [LibraryEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    onEvent: (LibraryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    ShowNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LibraryTopBar(
                onBackClick = { onEvent(LibraryEvent.BackClick) },
                scrollBehavior = scrollBehavior,
            )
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

/** The search box, the order, and the PDFs, scrolling together. */
@Composable
private fun DocumentList(
    state: LibraryUiState,
    onEvent: (LibraryEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "search") {
            SearchBox(
                query = state.query,
                onQueryChange = { onEvent(LibraryEvent.QueryChange(it)) },
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        item(key = "sort") {
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
            ) {
                SortButton(sort = state.sort, onSortChange = {
                    onEvent(LibraryEvent.SortChange(it))
                })
            }
        }
        if (state.documents.isEmpty()) {
            item(key = "no-results") {
                Message(text = stringResource(R.string.library_no_results, state.query.trim()))
            }
        }
        items(state.documents, key = { it.id }) { document ->
            PdfDocumentRow(
                document = document,
                onClick = { onEvent(LibraryEvent.DocumentClick(document)) },
                modifier = Modifier.widthIn(max = 640.dp),
            )
            HorizontalDivider(modifier = Modifier.widthIn(max = 640.dp))
        }
    }
}

/** "Search by name", with a ✕ to empty it. The keyboard's search key just closes the keyboard. */
@Composable
private fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(stringResource(R.string.library_search)) },
        leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
        trailingIcon = if (query.isNotEmpty()) {
            {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = stringResource(R.string.library_clear_search),
                    )
                }
            }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
    )
}

/** The list's order ("Newest first"), which opens a small menu of the three orders. */
@Composable
private fun SortButton(
    sort: PdfSort,
    onSortChange: (PdfSort) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by rememberSaveable { mutableStateOf(false) }
    Box(modifier = modifier) {
        TextButton(onClick = { showMenu = true }, modifier = Modifier.heightIn(min = 48.dp)) {
            Icon(painter = painterResource(R.drawable.ic_sort), contentDescription = null)
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(text = stringResource(sort.labelRes))
            Icon(
                painter = painterResource(R.drawable.ic_arrow_drop_down),
                contentDescription = null,
            )
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            PdfSort.entries.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(stringResource(choice.labelRes)) },
                    onClick = {
                        showMenu = false
                        onSortChange(choice)
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                    trailingIcon = if (choice == sort) {
                        {
                            Icon(
                                painterResource(R.drawable.ic_check_circle),
                                contentDescription = null,
                            )
                        }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

private val PdfSort.labelRes: Int
    get() = when (this) {
        PdfSort.Newest -> R.string.library_sort_newest
        PdfSort.Name -> R.string.library_sort_name
        PdfSort.Biggest -> R.string.library_sort_biggest
    }

/** A short message in the middle of the screen, like "No PDFs yet". */
@Composable
private fun Message(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(
            text = text,
            modifier = Modifier.widthIn(max = 480.dp),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** The bar at the top: the back arrow and "My PDFs". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    onBackClick: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.home_my_pdfs),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

/** "No app on this phone can open PDFs", for a while, with a close button. */
@Composable
private fun ShowNotes(
    state: LibraryUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (LibraryEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val text = stringResource(R.string.library_no_app_to_open)
    LaunchedEffect(state.showNoAppToOpen) {
        if (state.showNoAppToOpen) {
            snackbarHostState.showSnackbar(
                message = text,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnEvent(LibraryEvent.NoteShown)
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun LibraryScreenPreview() {
    PdfBanaoTheme {
        LibraryScreen(
            state = LibraryUiState(
                // Previews can't draw real PDFs, so the pictures show the PDF icon.
                documents = List(3) {
                    PdfDocumentInfo(
                        id = it.toLong(),
                        uri = "content://preview/$it",
                        name = "PDF_Banao_1$it-Nov-2026_10-30.pdf",
                        sizeBytes = 245_000L * (it + 1),
                        pageCount = it + 1,
                        createdAt = Instant.parse("2026-11-12T10:30:00Z"),
                        isLocked = false,
                    )
                },
                totalCount = 3,
                isLoading = false,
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
