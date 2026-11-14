package io.github.zav.pdfbanao.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R

/**
 * "3 pages · 2.4 MB", or "Locked · 90 kB" for a locked PDF opened from somewhere else, whose pages
 * can't be counted without its password.
 */
@Composable
@ReadOnlyComposable
fun pagesAndSize(document: PdfDocumentInfo): String {
    val size = formatFileSize(document.sizeBytes)
    return if (document.isLocked && document.pageCount == 0) {
        stringResource(R.string.locked_and_size, size)
    } else {
        pluralStringResource(
            R.plurals.done_pages_and_size,
            document.pageCount,
            document.pageCount,
            size,
        )
    }
}
