package io.github.zav.pdfbanao.feature.viewer

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PasswordField
import net.engawapg.lib.zoomable.rememberZoomState
import net.engawapg.lib.zoomable.zoomable

// The parts of the viewer: the pages, the page number button, and the dialogs.

/** The pages one under the other, with "Page 3 of 12" at the bottom. */
@Composable
internal fun PageList(
    state: ViewerUiState,
    pageLoader: PdfPageLoader,
    onEvent: (ViewerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(state.jumpToPage) {
        state.jumpToPage?.let { page ->
            listState.scrollToItem(page)
            currentOnEvent(ViewerEvent.JumpDone)
        }
    }
    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            // Room at the end, so the page number button doesn't hide the last page.
            contentPadding = PaddingValues(start = 8.dp, top = 8.dp, end = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(count = state.pageCount, key = { it }) { index ->
                PdfPage(
                    index = index,
                    shape = state.pageShapes[index],
                    pageLoader = pageLoader,
                    modifier = Modifier.widthIn(max = 840.dp),
                )
            }
        }
        PageNumberButton(
            listState = listState,
            pageCount = state.pageCount,
            onClick = { onEvent(ViewerEvent.GoToPageClick) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }
}

/**
 * One page, white like paper and of the page's shape, drawn as wide as it is shown. Two fingers or
 * a double tap zoom it; once zoomed in, it is drawn again twice as sharp.
 */
@Composable
private fun PdfPage(
    index: Int,
    shape: Float,
    pageLoader: PdfPageLoader,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.page_number, index + 1)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f / shape)
            // A zoomed page stays inside its own frame instead of covering the pages around it.
            .clipToBounds()
            .background(Color.White)
            .semantics { contentDescription = description },
    ) {
        val zoomState = rememberZoomState(maxScale = MAX_ZOOM)
        val isZoomedIn = zoomState.scale >= SHARPER_FROM_ZOOM
        val widthPx = (if (isZoomedIn) constraints.maxWidth * 2 else constraints.maxWidth)
            .coerceIn(1, MAX_PAGE_WIDTH_PX)
        var picture by remember(index) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(index, widthPx) {
            // The page drawn before stays until the sharper one is ready.
            pageLoader.load(index, widthPx)?.let { picture = it.asImageBitmap() }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                // Scrolling goes to the list while the page isn't zoomed, or at its edge.
                .zoomable(zoomState, enableOneFingerZoom = false),
        ) {
            picture?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit,
                )
            }
        }
    }
}

/** "Page 3 of 12": the page in the middle of the screen. Tapping it opens "Go to page". */
@Composable
private fun PageNumberButton(
    listState: LazyListState,
    pageCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentPage by remember {
        derivedStateOf {
            val layout = listState.layoutInfo
            val middle = (layout.viewportStartOffset + layout.viewportEndOffset) / 2
            val item =
                layout.visibleItemsInfo.firstOrNull {
                    middle in it.offset until it.offset + it.size
                }
                    ?: layout.visibleItemsInfo.firstOrNull()
            (item?.index ?: 0) + 1
        }
    }
    FilledTonalButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp)) {
        Text(text = stringResource(R.string.progress_page_of, currentPage, pageCount))
    }
}

/** The password question and "Go to page", when the state asks for them. */
@Composable
internal fun ViewerDialogs(
    state: ViewerUiState,
    onEvent: (ViewerEvent) -> Unit,
) {
    state.passwordPrompt?.let { prompt ->
        PasswordDialog(
            isWrong = prompt == PasswordPrompt.WrongPassword,
            onConfirm = { onEvent(ViewerEvent.PasswordConfirm(it)) },
            onDismiss = { onEvent(ViewerEvent.PasswordDismiss) },
        )
    }
    if (state.showGoToPage) {
        GoToPageDialog(
            pageCount = state.pageCount,
            onConfirm = { onEvent(ViewerEvent.GoToPageConfirm(it)) },
            onDismiss = { onEvent(ViewerEvent.GoToPageDismiss) },
        )
    }
}

/** "This PDF is locked. Type its password to open it." with the password box, Open and Cancel. */
@Composable
private fun PasswordDialog(
    isWrong: Boolean,
    onConfirm: (password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Not saved when the phone turns or Android closes the app: a password is never kept.
    var password by remember { mutableStateOf("") }
    val confirm = { onConfirm(password) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = confirm, enabled = password.isNotEmpty()) {
                Text(stringResource(R.string.open))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.viewer_locked_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.viewer_locked_message))
                PasswordField(
                    value = password,
                    onValueChange = { password = it },
                    error = if (isWrong) stringResource(R.string.error_wrong_password) else null,
                    onDone = { if (password.isNotEmpty()) confirm() },
                )
            }
        },
    )
}

/** "Go to page": a number box (from 1 to the page count) and Go. */
@Composable
private fun GoToPageDialog(
    pageCount: Int,
    onConfirm: (pageNumber: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    val pageNumber = typed.toIntOrNull()?.takeIf { it in 1..pageCount }
    val confirm = { pageNumber?.let(onConfirm) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = { confirm() }, enabled = pageNumber != null) {
                Text(stringResource(R.string.viewer_go))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
        title = { Text(stringResource(R.string.viewer_go_to_page)) },
        text = {
            OutlinedTextField(
                value = typed,
                onValueChange = { new -> typed = new.filter(Char::isDigit).take(MAX_DIGITS) },
                label = { Text(stringResource(R.string.viewer_page_number)) },
                supportingText = { Text(stringResource(R.string.viewer_page_range, pageCount)) },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Go,
                ),
                keyboardActions = KeyboardActions(onGo = { confirm() }),
                singleLine = true,
            )
        },
    )
}

/** The most a page can be zoomed: enough to read small print on a bill. */
private const val MAX_ZOOM = 4f

/** From this zoom on, a page is drawn twice as wide, so it stays sharp. */
private const val SHARPER_FROM_ZOOM = 1.5f

/** No page is drawn wider than this: about 25 MB for one page, fine even on cheap phones. */
private const val MAX_PAGE_WIDTH_PX = 2400

/** Enough for any page number (up to 99999). */
private const val MAX_DIGITS = 5
