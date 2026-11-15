package io.github.zav.pdfbanao.feature.tools

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.pagesAndSize

/**
 * The picked PDF at the top of a tool's screen: its first page (a lock for a locked PDF), its name,
 * and "7 pages · 4.2 MB".
 */
@Composable
internal fun PickedPdf(
    document: PdfDocumentInfo,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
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
                if (document.isLocked) {
                    // Its pages can't be drawn without the password: a lock, like in My PDFs.
                    Icon(painter = painterResource(R.drawable.ic_lock), contentDescription = null)
                } else {
                    val icon = painterResource(R.drawable.ic_picture_as_pdf)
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
            Text(text = pagesAndSize(document), style = MaterialTheme.typography.bodyLarge)
        }
    }
}
