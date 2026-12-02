package io.github.zav.pdfbanao.feature.create.arrange

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.photo.pageLookOf
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState

/**
 * The pages as a grid of small pictures with their page numbers (PRD F3). Holding a page and
 * dragging it moves it; tapping it opens its options. TalkBack users can move a page with the
 * "Move to page N" actions instead of dragging.
 *
 * @param innerPadding the space taken by the top and bottom bars and the phone's own bars.
 */
@Composable
internal fun PageGrid(
    pages: List<PageItem>,
    onEvent: (ArrangePagesEvent) -> Unit,
    innerPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    val reorderState = rememberReorderableLazyGridState(gridState) { from, to ->
        // The help text at the top is not a page, so it can't be a place to move to.
        val fromKey = from.key as? Long
        val toKey = to.key as? Long
        if (fromKey != null && toKey != null) onEvent(ArrangePagesEvent.MovePage(fromKey, toKey))
    }
    val haptics = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    LazyVerticalGrid(
        // 3 columns on most phones, more on tablets.
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier,
        state = gridState,
        contentPadding = PaddingValues(
            start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
            bottom = innerPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = HINT_KEY, span = { GridItemSpan(maxLineSpan) }) {
            Text(
                text = stringResource(R.string.arrange_pages_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        itemsIndexed(pages, key = { _, page -> page.key }) { index, page ->
            ReorderableItem(reorderState, key = page.key) { isDragging ->
                PageTile(
                    number = index + 1,
                    page = page.source,
                    isDragging = isDragging,
                    onClick = { onEvent(ArrangePagesEvent.PageClick(page.key)) },
                    moveActions = moveActions(pages, index, onEvent),
                    modifier = Modifier.longPressDraggableHandle(
                        onDragStarted = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                    ),
                )
            }
        }
    }
}

/** "Move to page N" for the pages before and after, for TalkBack. */
@Composable
private fun moveActions(
    pages: List<PageItem>,
    index: Int,
    onEvent: (ArrangePagesEvent) -> Unit,
): List<CustomAccessibilityAction> = listOfNotNull(index - 1, index + 1)
    .filter { it in pages.indices }
    .map { target ->
        CustomAccessibilityAction(stringResource(R.string.move_to_page, target + 1)) {
            onEvent(ArrangePagesEvent.MovePage(pages[index].key, pages[target].key))
            true
        }
    }

/**
 * One page: its picture as it will be in the PDF, in the shape of a page, with its number
 * underneath. It rises a little while it is being dragged. TalkBack reads it as "Page 3".
 */
@Composable
private fun PageTile(
    number: Int,
    page: PageSource,
    isDragging: Boolean,
    onClick: () -> Unit,
    moveActions: List<CustomAccessibilityAction>,
    modifier: Modifier = Modifier,
) {
    val elevation by animateDpAsState(if (isDragging) 8.dp else 1.dp, label = "PageElevation")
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
            // Coil loads it at this size, not the photo's full size, and turns it the right way up.
            // Then it is turned, cut and coloured as the page will be in the PDF.
            val context = LocalContext.current
            val request = remember(page) {
                ImageRequest.Builder(context)
                    .data(page.photoUri)
                    .transformations(pageLookOf(page))
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    // A4 is about 3 wide to 4 tall.
                    .aspectRatio(3f / 4f)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentScale = ContentScale.Fit,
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

/** The help text's key in the grid. Pages have Long keys, so they never clash with it. */
private const val HINT_KEY = "hint"
