package io.github.zav.pdfbanao.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ConfirmDialog
import io.github.zav.pdfbanao.core.ui.component.PdfNameDialog
import io.github.zav.pdfbanao.core.ui.text.formatDate
import io.github.zav.pdfbanao.core.ui.text.pagesAndSize

// The My PDFs screen's dialogs: Change name, the delete (or remove) question, and Details.

/** "Change name", "Delete …?" (or "Remove …?") and Details, when the state asks for them. */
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
    if (state.deleting.isNotEmpty()) DeleteQuestion(deleting = state.deleting, onEvent = onEvent)
    state.details?.let { document ->
        DetailsDialog(document = document, onDismiss = { onEvent(LibraryEvent.DetailsDismiss) })
    }
}

/**
 * Asked before deleting: "Delete this PDF?" names it, "Delete 3 PDFs?" doesn't. PDFs opened from
 * elsewhere only leave the list, so for them it asks "Remove from My PDFs?" and says their files
 * stay; when some of the chosen PDFs are such PDFs and some aren't, it says what happens to each.
 */
@Composable
private fun DeleteQuestion(
    deleting: List<PdfDocumentInfo>,
    onEvent: (LibraryEvent) -> Unit,
) {
    val count = deleting.size
    val openedCount = deleting.count { it.isImported }
    val onlyRemoves = openedCount == count
    val name = deleting.first().name
    val title = when {
        onlyRemoves && count == 1 -> stringResource(R.string.remove_pdf_title)
        onlyRemoves -> pluralStringResource(R.plurals.remove_pdfs_title, count, count)
        count == 1 -> stringResource(R.string.delete_pdf_title)
        else -> pluralStringResource(R.plurals.delete_pdfs_title, count, count)
    }
    val message = when {
        onlyRemoves && count == 1 -> stringResource(R.string.remove_pdf_named_message, name)
        onlyRemoves -> stringResource(R.string.remove_pdfs_message)
        count == 1 -> stringResource(R.string.delete_pdf_named_message, name)
        openedCount > 0 -> stringResource(R.string.delete_some_pdfs_message)
        else -> stringResource(R.string.delete_pdfs_message)
    }
    ConfirmDialog(
        title = title,
        message = message,
        confirmLabel = stringResource(if (onlyRemoves) R.string.remove else R.string.delete),
        onConfirm = { onEvent(LibraryEvent.DeleteConfirm) },
        onDismiss = { onEvent(LibraryEvent.DeleteDismiss) },
        isDestructive = !onlyRemoves,
    )
}

/**
 * A PDF's name, pages, size, date and folder. For a PDF opened from elsewhere: the day it was
 * added, and no folder (it stays wherever it was).
 */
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
                val date = formatDate(document.createdAt)
                val lines = if (document.isImported) {
                    listOf(
                        pagesAndSize(document),
                        stringResource(R.string.library_added_on, date),
                    )
                } else {
                    listOf(
                        pagesAndSize(document),
                        stringResource(R.string.library_made_on, date),
                        stringResource(R.string.done_saved_in),
                    )
                }
                lines.forEach { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
            }
        },
    )
}
