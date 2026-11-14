package io.github.zav.pdfbanao.feature.tools.join

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfDocumentRow
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

// The parts of the Join PDFs screen: the list, each item with its menu, and the add buttons.

/** How many pages the joined PDF will have, the items in order, and the add buttons. */
@Composable
internal fun JoinList(
    state: JoinUiState,
    onEvent: (JoinEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        // The text at the top and the buttons at the bottom aren't items, so nothing moves there.
        val fromKey = from.key as? Long
        val toKey = to.key as? Long
        if (fromKey != null && toKey != null) onEvent(JoinEvent.Move(fromKey, toKey))
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = contentPadding,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "top") { Top(state = state) }
        val items = state.items
        itemsIndexed(items, key = { _, item -> item.key }) { index, item ->
            ReorderableItem(reorderState, key = item.key) { isDragging ->
                JoinRow(
                    item = item,
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    isDragging = isDragging,
                    onEvent = onEvent,
                )
            }
        }
        item(key = "add") { AddButtons(onEvent = onEvent) }
    }
}

/** "The joined PDF will have 7 pages." (or "Add at least 2…"), and how to change the order. */
@Composable
private fun Top(state: JoinUiState) {
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.isLoading) return@Column
        val pages = state.pageCount
        Text(
            text = if (state.canJoin) {
                pluralStringResource(R.plurals.join_total_pages, pages, pages)
            } else {
                stringResource(R.string.join_need_two)
            },
            style = MaterialTheme.typography.titleMedium,
        )
        if (state.items.size > 1) {
            Text(
                text = stringResource(R.string.join_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

/**
 * One PDF or photo. A tap opens its menu (Move up, Move down, Remove); a long press picks it up
 * to drag. It rises a little while it is being dragged.
 */
@Composable
private fun ReorderableCollectionItemScope.JoinRow(
    item: JoinListItem,
    isFirst: Boolean,
    isLast: Boolean,
    isDragging: Boolean,
    onEvent: (JoinEvent) -> Unit,
) {
    var showMenu by rememberSaveable(item.key) { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current
    val elevation by animateDpAsState(if (isDragging) 8.dp else 0.dp, label = "JoinRowElevation")
    val dragModifier = Modifier.longPressDraggableHandle(
        onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
    )
    val menu: @Composable () -> Unit = {
        ItemMenu(
            item = item,
            expanded = showMenu,
            onExpandedChange = { showMenu = it },
            isFirst = isFirst,
            isLast = isLast,
            onEvent = onEvent,
        )
    }
    Surface(shadowElevation = elevation, modifier = Modifier.widthIn(max = 640.dp)) {
        Column {
            when (item) {
                is JoinListItem.Pdf -> PdfDocumentRow(
                    document = item.document,
                    onClick = { showMenu = true },
                    modifier = dragModifier,
                    trailingContent = menu,
                )

                is JoinListItem.Photo -> PhotoRow(
                    photoUri = item.photoUri,
                    onClick = { showMenu = true },
                    modifier = dragModifier,
                    trailingContent = menu,
                )
            }
            HorizontalDivider()
        }
    }
}

/** A photo in the list: a small picture of it, and "Photo · 1 page". */
@Composable
private fun PhotoRow(
    photoUri: String,
    onClick: () -> Unit,
    trailingContent: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 4.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = photoUri,
            // The words next to it say what it is.
            contentDescription = null,
            modifier = Modifier
                .size(width = 56.dp, height = 72.dp)
                .border(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant,
                    MaterialTheme.shapes.extraSmall,
                ),
            contentScale = ContentScale.Crop,
            placeholder = painterResource(R.drawable.ic_image),
            error = painterResource(R.drawable.ic_image),
        )
        Text(
            text = stringResource(R.string.join_photo),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
        trailingContent()
    }
}

/** The ⋮ button and the item's menu: Move up, Move down, Remove. */
@Composable
private fun ItemMenu(
    item: JoinListItem,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    onEvent: (JoinEvent) -> Unit,
) {
    val name = when (item) {
        is JoinListItem.Pdf -> item.document.name
        is JoinListItem.Photo -> stringResource(R.string.join_photo)
    }
    Box {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.library_more_for, name),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            val choices = buildList {
                if (!isFirst) {
                    add(
                        Triple(
                            R.string.move_up,
                            R.drawable.ic_arrow_upward,
                            JoinEvent.MoveUp(item.key),
                        ),
                    )
                }
                if (!isLast) {
                    add(
                        Triple(
                            R.string.move_down,
                            R.drawable.ic_arrow_downward,
                            JoinEvent.MoveDown(item.key),
                        ),
                    )
                }
                add(Triple(R.string.remove, R.drawable.ic_close, JoinEvent.Remove(item.key)))
            }
            choices.forEach { (label, icon, event) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        onExpandedChange(false)
                        onEvent(event)
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                    leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
                )
            }
        }
    }
}

/** "Add PDFs" and "Add photos", big, under the list. */
@Composable
private fun AddButtons(onEvent: (JoinEvent) -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AddButton(R.string.join_add_pdfs, R.drawable.ic_picture_as_pdf) {
            onEvent(JoinEvent.AddPdfsClick)
        }
        AddButton(R.string.join_add_photos, R.drawable.ic_photo_library) {
            onEvent(JoinEvent.AddPhotosClick)
        }
    }
}

@Composable
private fun AddButton(
    label: Int,
    icon: Int,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}
