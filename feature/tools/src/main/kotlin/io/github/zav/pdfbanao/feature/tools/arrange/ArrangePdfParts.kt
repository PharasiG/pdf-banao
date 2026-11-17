package io.github.zav.pdfbanao.feature.tools.arrange

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import coil3.size.Size
import coil3.transform.Transformation
import io.github.zav.pdfbanao.core.model.ArrangedPage
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

// The parts of the Arrange PDF pages screen: the pages, a page's options, and the leave question.
// They look like the Arrange pages screen for photos (PRD F3), so people learn it once.

/**
 * The help text, the pages as small pictures with their numbers (three or more in a row), and "Add
 * photos" under them. Holding a page and dragging it moves it; tapping it opens its options.
 * TalkBack users can move a page with the "Move to page N" actions instead of dragging.
 */
@Composable
internal fun PdfPageGrid(
    state: ArrangePdfUiState,
    onEvent: (ArrangePdfEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val document = state.document ?: return
    val pages = state.pages
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        // The help text and the button aren't pages, so they can't be a place to move to.
        val fromKey = from.key as? Long
        val toKey = to.key as? Long
        if (fromKey != null && toKey != null) onEvent(ArrangePdfEvent.MovePage(fromKey, toKey))
    }
    val haptics = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    LazyVerticalGrid(
        // 3 columns on most phones, more on tablets.
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier,
        state = gridState,
        contentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) + 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            end = contentPadding.calculateEndPadding(layoutDirection) + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = HINT_KEY, span = { GridItemSpan(maxLineSpan) }) {
            Hint(hasPages = pages.isNotEmpty())
        }
        itemsIndexed(pages, key = { _, page -> page.key }) { index, page ->
            ReorderableItem(reorderState, key = page.key) { isDragging ->
                PdfPageTile(
                    number = index + 1,
                    page = page.page,
                    document = document,
                    isDragging = isDragging,
                    onClick = { onEvent(ArrangePdfEvent.PageClick(page.key)) },
                    moveActions = moveActions(pages, index, onEvent),
                    modifier = Modifier.longPressDraggableHandle(
                        onDragStarted = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                    ),
                )
            }
        }
        item(key = ADD_KEY, span = { GridItemSpan(maxLineSpan) }) {
            AddPhotosButton(onClick = { onEvent(ArrangePdfEvent.AddPhotosClick) })
        }
    }
}

/** How to change the pages, or what to do once none are left. */
@Composable
private fun Hint(hasPages: Boolean) {
    val text = if (hasPages) R.string.arrange_pdf_hint else R.string.arrange_pdf_no_pages
    Text(
        text = stringResource(text),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** "Add photos", big, under the pages. */
@Composable
private fun AddPhotosButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Icon(painter = painterResource(R.drawable.ic_photo_library), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(R.string.join_add_photos),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** "Move to page N" for the pages before and after, for TalkBack. */
@Composable
private fun moveActions(
    pages: List<ArrangePdfPage>,
    index: Int,
    onEvent: (ArrangePdfEvent) -> Unit,
): List<CustomAccessibilityAction> = listOf(index - 1, index + 1)
    .filter { it in pages.indices }
    .map { target ->
        CustomAccessibilityAction(stringResource(R.string.move_to_page, target + 1)) {
            onEvent(ArrangePdfEvent.MovePage(pages[index].key, pages[target].key))
            true
        }
    }

/**
 * One page: its picture as it will be in the new PDF (turned as the user turned it), in the shape
 * of a page, with its number underneath. It rises a little while it is being dragged. TalkBack
 * reads it as "Page 3".
 */
@Composable
private fun PdfPageTile(
    number: Int,
    page: ArrangedPage,
    document: PdfDocumentInfo,
    isDragging: Boolean,
    onClick: () -> Unit,
    moveActions: List<CustomAccessibilityAction>,
    modifier: Modifier = Modifier,
) {
    val elevation by animateDpAsState(if (isDragging) 8.dp else 1.dp, label = "PdfPageElevation")
    val label = stringResource(R.string.page_number, number)
    Card(
        onClick = onClick,
        modifier = modifier.semantics {
            contentDescription = label
            customActions = moveActions
        },
        elevation = CardDefaults.cardElevation(defaultElevation = elevation),
    ) {
        Column {
            val context = LocalContext.current
            val request = remember(page, document.uri, document.sizeBytes) {
                val (data, turn) = when (page) {
                    // Drawn only as big as it is shown (decision 017).
                    is ArrangedPage.FromPdf ->
                        PdfThumbnail(document.uri, document.sizeBytes, page.pageIndex) to page.turn

                    // Coil turns a photo the right way up first (EXIF).
                    is ArrangedPage.FromPhoto -> page.photo.photoUri to page.photo.rotation
                }
                ImageRequest.Builder(context)
                    .data(data)
                    .transformations(listOfNotNull(TurnTransformation.of(turn)))
                    .build()
            }
            AsyncImage(
                model = request,
                // The tile's "Page 3" says what it is.
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    // A4 is about 3 wide to 4 tall.
                    .aspectRatio(3f / 4f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(4.dp),
                contentScale = ContentScale.Fit,
                placeholder = painterResource(R.drawable.ic_picture_as_pdf),
                error = painterResource(R.drawable.ic_picture_as_pdf),
            )
            Text(
                text = number.toString(),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    // The tile's "Page 3" already says it.
                    .clearAndSetSemantics {},
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Turns a page's picture clockwise by [degrees] (90, 180 or 270), as it will be in the PDF. */
private class TurnTransformation(
    private val degrees: Int,
) : Transformation() {
    override val cacheKey: String = "turn-$degrees"

    override suspend fun transform(
        input: Bitmap,
        size: Size,
    ): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(input, 0, 0, input.width, input.height, matrix, true)
    }

    companion object {
        /** None for an unturned page, so the image loader can reuse its picture. */
        fun of(degrees: Int): TurnTransformation? =
            if (degrees % FULL_TURN == 0) null else TurnTransformation(degrees)

        private const val FULL_TURN = 360
    }
}

/**
 * What the user can do with one page, in a sheet at the bottom of the screen: turn it, move it one
 * place earlier or later, or delete it (with Undo). Like the Arrange pages screen for photos,
 * without the photo-only choices. The sheet stays open after a turn or a move, so they can be
 * done again; it scrolls if it doesn't fit.
 *
 * @param pageNumber the page's number, from 1.
 * @param pageCount how many pages there are.
 * @param onMoveTo moves the page to this page number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PdfPageOptionsSheet(
    pageNumber: Int,
    pageCount: Int,
    onTurnRight: () -> Unit,
    onMoveTo: (pageNumber: Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = onDismiss,
        modifier = modifier,
        // Open all the way, so every option shows without dragging the sheet up first.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.page_number, pageNumber),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            OptionRow(
                label = stringResource(R.string.turn_right),
                icon = R.drawable.ic_rotate_right,
                onClick = onTurnRight,
            )
            if (pageNumber > 1) {
                OptionRow(
                    label = stringResource(R.string.move_to_page, pageNumber - 1),
                    icon = R.drawable.ic_chevron_left,
                    onClick = { onMoveTo(pageNumber - 1) },
                )
            }
            if (pageNumber < pageCount) {
                OptionRow(
                    label = stringResource(R.string.move_to_page, pageNumber + 1),
                    icon = R.drawable.ic_chevron_right,
                    onClick = { onMoveTo(pageNumber + 1) },
                )
            }
            OptionRow(
                label = stringResource(R.string.delete_page),
                icon = R.drawable.ic_delete,
                onClick = onDelete,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** One line of the sheet: an icon and a label, the whole line one button. */
@Composable
private fun OptionRow(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    ListItem(
        headlineContent = { Text(text = label, style = MaterialTheme.typography.titleMedium) },
        modifier = Modifier
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick),
        leadingContent = { Icon(painter = painterResource(icon), contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = color,
            leadingIconColor = color,
        ),
    )
}

/**
 * "Leave without saving?", when Back would throw away the changes (PRD §3.6, decision 016). Stay
 * is the main button, so a mistaken tap keeps the work; Back or a tap outside stays too.
 */
@Composable
internal fun LeaveWithoutSavingDialog(
    onStay: () -> Unit,
    onLeave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onStay,
        confirmButton = {
            Button(onClick = onStay) { Text(stringResource(R.string.leave_stay)) }
        },
        dismissButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.leave_leave)) }
        },
        title = { Text(stringResource(R.string.arrange_pdf_leave_title)) },
        text = { Text(stringResource(R.string.arrange_pdf_leave_message)) },
    )
}

/** The grid's keys for the help text and the button. Pages have Long keys, so they never clash. */
private const val HINT_KEY = "hint"
private const val ADD_KEY = "add"
