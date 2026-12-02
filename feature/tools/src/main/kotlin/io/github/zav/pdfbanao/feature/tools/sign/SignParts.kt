package io.github.zav.pdfbanao.feature.tools.sign

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import kotlin.math.roundToInt

// The parts of the Sign a PDF screen (task 5b.7).

/**
 * The page as big as fits, with the signature where it will go. A tap on the page moves the
 * signature there; dragging the signature moves it.
 */
@Composable
internal fun PageWithSignature(
    state: SignUiState,
    onEvent: (SignEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val document = state.document ?: return
    val currentOnEvent by rememberUpdatedState(onEvent)
    val context = LocalContext.current
    val pageIndex = state.position.pageIndex
    val painter = rememberAsyncImagePainter(
        model = remember(document.uri, document.sizeBytes, pageIndex) {
            ImageRequest.Builder(context)
                .data(PdfThumbnail(document.uri, document.sizeBytes, pageIndex))
                .size(PAGE_PICTURE_WIDTH)
                .build()
        },
    )
    val painterState by painter.state.collectAsState()
    val drawn = (painterState as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
    LaunchedEffect(drawn) {
        if (drawn != null && drawn.width > 0f && drawn.height > 0f) {
            currentOnEvent(SignEvent.PageRatioKnown(drawn.width / drawn.height))
        }
    }
    val ratio = state.pageRatio ?: A4_RATIO
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        // The biggest page of its shape that fits.
        val pageWidth = minOf(maxWidth, maxHeight * ratio)
        val pageHeight = pageWidth / ratio
        val pageDescription = stringResource(R.string.page_number, pageIndex + 1)
        Box(
            modifier = Modifier
                .size(pageWidth, pageHeight)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
                .semantics { contentDescription = pageDescription }
                .pointerInput(pageWidth, pageHeight) {
                    detectTapGestures { tap ->
                        currentOnEvent(SignEvent.PlaceAt(tap.x / size.width, tap.y / size.height))
                    }
                },
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            SignatureOnPage(state = state, onEvent = onEvent)
        }
    }
}

/** The signature at its place on the page, with a dashed frame; drag it to move it. */
@Composable
private fun SignatureOnPage(
    state: SignUiState,
    onEvent: (SignEvent) -> Unit,
) {
    val signature = state.signature ?: return
    val place = state.place ?: return
    val currentOnEvent by rememberUpdatedState(onEvent)
    val density = LocalDensity.current
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val pageWidthPx = constraints.maxWidth.toFloat()
        val pageHeightPx = constraints.maxHeight.toFloat()
        val description = stringResource(R.string.sign_your_signature)
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(signature.file)
                // A new signature has the same file name: this makes it load again.
                .memoryCacheKey("signature-${signature.savedAt}")
                .build(),
            contentDescription = description,
            modifier = Modifier
                .offset {
                    IntOffset(
                        (place.left * pageWidthPx).roundToInt(),
                        (place.top * pageHeightPx).roundToInt(),
                    )
                }
                .size(
                    with(density) { (place.width * pageWidthPx).toDp() },
                    with(density) { (place.height * pageHeightPx).toDp() },
                )
                .border(BorderStroke(2.dp, MaterialTheme.colorScheme.primary))
                .pointerInput(pageWidthPx, pageHeightPx) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        currentOnEvent(
                            SignEvent.MoveBy(drag.x / pageWidthPx, drag.y / pageHeightPx),
                        )
                    }
                },
            contentScale = ContentScale.Fit,
        )
    }
}

/** "Page 2 of 3" with arrows, then Smaller, Bigger and Draw again. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SignControls(
    state: SignUiState,
    onEvent: (SignEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (state.pageCount > 1) {
        val page = state.position.pageIndex
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalIconButton(
                onClick = { onEvent(SignEvent.PreviousPageClick) },
                enabled = page > 0,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = stringResource(R.string.sign_previous_page),
                )
            }
            Text(
                text = stringResource(R.string.progress_page_of, page + 1, state.pageCount),
                style = MaterialTheme.typography.titleMedium,
            )
            FilledTonalIconButton(
                onClick = { onEvent(SignEvent.NextPageClick) },
                enabled = page < state.pageCount - 1,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = stringResource(R.string.sign_next_page),
                )
            }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val hasSignature = state.signature != null
        SignButton(R.string.sign_smaller, R.drawable.ic_remove, enabled = hasSignature) {
            onEvent(SignEvent.SmallerClick)
        }
        SignButton(R.string.sign_bigger, R.drawable.ic_add, enabled = hasSignature) {
            onEvent(SignEvent.BiggerClick)
        }
        SignButton(R.string.sign_draw_again, R.drawable.ic_edit, enabled = true) {
            onEvent(SignEvent.DrawClick)
        }
    }
}

@Composable
private fun SignButton(
    label: Int,
    @DrawableRes icon: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(label))
    }
}

/** Width ÷ height of an A4 page: the page's shape until its picture is drawn. */
private const val A4_RATIO = 0.707f

/** The page's picture is drawn this many pixels wide (the most the app draws a page small). */
private const val PAGE_PICTURE_WIDTH = 1080
