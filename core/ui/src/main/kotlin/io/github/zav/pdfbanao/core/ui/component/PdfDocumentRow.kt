package io.github.zav.pdfbanao.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatDate
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant

/**
 * One PDF in a list (My PDFs, and Recent PDFs on Home; PRD F9): a small picture of its first page,
 * its name, pages and size, and the date it was made. The whole row is one button.
 *
 * @param onLongClick for a long press (My PDFs: choose several PDFs). Null: no long press.
 * @param isSelected shows the row as chosen (a coloured background, and "selected" for TalkBack).
 * @param trailingContent shown at the row's end, like My PDFs' ⋮ button or a tick box.
 */
@Composable
fun PdfDocumentRow(
    document: PdfDocumentInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    isSelected: Boolean = false,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    val background =
        if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 88.dp)
            .background(background)
            .combinedClickable(role = Role.Button, onLongClick = onLongClick, onClick = onClick)
            .semantics { if (isSelected) selected = true }
            .padding(start = 16.dp, end = if (trailingContent == null) 16.dp else 4.dp)
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FirstPage(document = document)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = document.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = pluralStringResource(
                    R.plurals.done_pages_and_size,
                    document.pageCount,
                    document.pageCount,
                    formatFileSize(document.sizeBytes),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = formatDate(document.createdAt),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailingContent?.invoke()
    }
}

/**
 * The first page, about the size of a fingertip, with a thin border like a sheet of paper. A PDF
 * icon shows while it is drawn, and for a PDF that can't be drawn (locked or damaged).
 */
@Composable
private fun FirstPage(
    document: PdfDocumentInfo,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .size(width = 56.dp, height = 72.dp)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                MaterialTheme.shapes.extraSmall,
            ),
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Box(contentAlignment = Alignment.Center) {
            val icon = painterResource(
                if (document.isLocked) R.drawable.ic_lock else R.drawable.ic_picture_as_pdf,
            )
            if (document.isLocked) {
                Icon(painter = icon, contentDescription = null)
            } else {
                AsyncImage(
                    model = PdfThumbnail(document.uri, document.sizeBytes),
                    // The name next to it says which PDF it is.
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    placeholder = icon,
                    error = icon,
                )
            }
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PdfDocumentRowPreview() {
    PdfBanaoTheme {
        Surface {
            PdfDocumentRow(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/1",
                    name = "Bijli bill October 2026.pdf",
                    sizeBytes = 245_000,
                    pageCount = 3,
                    createdAt = Instant.parse("2026-11-12T10:30:00Z"),
                    isLocked = false,
                ),
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PdfDocumentRowLockedPreview() {
    PdfBanaoTheme {
        PdfDocumentRow(
            document = PdfDocumentInfo(
                id = 2,
                uri = "content://preview/2",
                name = "PDF_Banao_12-Nov-2026_10-30.pdf",
                sizeBytes = 1_800_000,
                pageCount = 1,
                createdAt = Instant.parse("2026-11-12T10:30:00Z"),
                isLocked = true,
            ),
            onClick = {},
        )
    }
}
