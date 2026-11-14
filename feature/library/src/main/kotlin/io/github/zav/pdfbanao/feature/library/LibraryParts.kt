package io.github.zav.pdfbanao.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ConfirmDialog
import io.github.zav.pdfbanao.core.ui.component.PdfDocumentRow
import io.github.zav.pdfbanao.core.ui.component.PdfNameDialog
import io.github.zav.pdfbanao.core.ui.text.formatDate
import io.github.zav.pdfbanao.core.ui.text.formatFileSize

// The parts of the My PDFs screen: the list, the search box, the order, each PDF's ⋮ menu, the
// bar for several chosen PDFs, and the dialogs.

/** The search box, the order, and the PDFs, scrolling together. */
@Composable
internal fun DocumentList(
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
            DocumentRow(
                document = document,
                isSelecting = state.isSelecting,
                isSelected = document.id in state.selectedIds,
                onEvent = onEvent,
                modifier = Modifier.widthIn(max = 640.dp),
            )
            HorizontalDivider(modifier = Modifier.widthIn(max = 640.dp))
        }
    }
}

/**
 * One PDF. A tap opens it, a long press chooses it, and its ⋮ menu has the rest. While choosing,
 * a tap chooses or un-chooses it, and a tick box shows which are chosen.
 */
@Composable
private fun DocumentRow(
    document: PdfDocumentInfo,
    isSelecting: Boolean,
    isSelected: Boolean,
    onEvent: (LibraryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    PdfDocumentRow(
        document = document,
        onClick = {
            val event = if (isSelecting) {
                LibraryEvent.SelectionToggle(document)
            } else {
                LibraryEvent.OpenClick(document)
            }
            onEvent(event)
        },
        modifier = modifier,
        onLongClick = { onEvent(LibraryEvent.LongClick(document)) },
        isSelected = isSelected,
        trailingContent = {
            if (isSelecting) {
                // The row does the choosing, so TalkBack reads the name with the tick.
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = null,
                    modifier = Modifier.padding(12.dp),
                )
            } else {
                DocumentMenu(document = document, onEvent = onEvent)
            }
        },
    )
}

/** The ⋮ button and its menu: Open, Share, Change name, Save as, Details, Delete (PRD F9). */
@Composable
private fun DocumentMenu(
    document: PdfDocumentInfo,
    onEvent: (LibraryEvent) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more_vert),
                contentDescription = stringResource(R.string.library_more_for, document.name),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val items = listOf(
                MenuItem(
                    R.string.open,
                    R.drawable.ic_open_in_new,
                    LibraryEvent.OpenClick(document),
                ),
                MenuItem(R.string.share, R.drawable.ic_share, LibraryEvent.ShareClick(document)),
                MenuItem(
                    R.string.change_name,
                    R.drawable.ic_edit,
                    LibraryEvent.ChangeNameClick(document),
                ),
                MenuItem(
                    R.string.save_as,
                    R.drawable.ic_save_as,
                    LibraryEvent.SaveAsClick(document),
                ),
                MenuItem(R.string.details, R.drawable.ic_info, LibraryEvent.DetailsClick(document)),
                MenuItem(R.string.delete, R.drawable.ic_delete, LibraryEvent.DeleteClick(document)),
            )
            items.forEach { item ->
                val color = if (item.event is LibraryEvent.DeleteClick) {
                    MaterialTheme.colorScheme.error
                } else {
                    Color.Unspecified
                }
                DropdownMenuItem(
                    text = { Text(stringResource(item.label), color = color) },
                    onClick = {
                        expanded = false
                        onEvent(item.event)
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                    leadingIcon = {
                        Icon(
                            painterResource(item.icon),
                            contentDescription = null,
                            tint = color.takeOrElse(),
                        )
                    },
                )
            }
        }
    }
}

private data class MenuItem(
    val label: Int,
    val icon: Int,
    val event: LibraryEvent,
)

@Composable
private fun Color.takeOrElse(): Color =
    if (this == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else this

/** While choosing: big Share and Delete buttons at the bottom, for the chosen PDFs. */
@Composable
internal fun SelectionBottomBar(
    onEvent: (LibraryEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        ) {
            val buttonModifier = Modifier
                .weight(1f)
                .widthIn(max = 280.dp)
                .heightIn(min = 56.dp)
            OutlinedButton(
                onClick = { onEvent(LibraryEvent.SelectionDeleteClick) },
                modifier = buttonModifier,
            ) {
                ButtonLabel(label = stringResource(R.string.delete), icon = R.drawable.ic_delete)
            }
            Button(onClick = {
                onEvent(LibraryEvent.SelectionShareClick)
            }, modifier = buttonModifier) {
                ButtonLabel(label = stringResource(R.string.share), icon = R.drawable.ic_share)
            }
        }
    }
}

@Composable
private fun ButtonLabel(
    label: String,
    icon: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** "Change name", "Delete …?" and Details, when the state asks for them. */
@Composable
internal fun LibraryDialogs(
    state: LibraryUiState,
    onEvent: (LibraryEvent) -> Unit,
) {
    state.renaming?.let { document ->
        PdfNameDialog(
            suggestedName = document.name.removeSuffix(".pdf").removeSuffix(".PDF"),
            onConfirm = { onEvent(LibraryEvent.ChangeNameConfirm(it)) },
            onDismiss = { onEvent(LibraryEvent.ChangeNameDismiss) },
            title = stringResource(R.string.change_name),
            confirmLabel = stringResource(R.string.save),
        )
    }
    if (state.deleting.isNotEmpty()) {
        val count = state.deleting.size
        ConfirmDialog(
            title = if (count == 1) {
                stringResource(R.string.delete_pdf_title)
            } else {
                pluralStringResource(R.plurals.delete_pdfs_title, count, count)
            },
            message = if (count == 1) {
                stringResource(R.string.delete_pdf_named_message, state.deleting.single().name)
            } else {
                stringResource(R.string.delete_pdfs_message)
            },
            confirmLabel = stringResource(R.string.delete),
            onConfirm = { onEvent(LibraryEvent.DeleteConfirm) },
            onDismiss = { onEvent(LibraryEvent.DeleteDismiss) },
            isDestructive = true,
        )
    }
    state.details?.let { document ->
        DetailsDialog(document = document, onDismiss = { onEvent(LibraryEvent.DetailsDismiss) })
    }
}

/** A PDF's name, pages, size, date and folder. */
@Composable
private fun DetailsDialog(
    document: PdfDocumentInfo,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
        title = { Text(document.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val lines = listOf(
                    pluralStringResource(
                        R.plurals.done_pages_and_size,
                        document.pageCount,
                        document.pageCount,
                        formatFileSize(document.sizeBytes),
                    ),
                    stringResource(R.string.library_made_on, formatDate(document.createdAt)),
                    stringResource(R.string.done_saved_in),
                )
                lines.forEach { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
            }
        },
    )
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
internal fun Message(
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
