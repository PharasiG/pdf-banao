package io.github.zav.pdfbanao.core.ui.text

import android.text.format.Formatter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/**
 * A file size as people read it, like "380 kB" or "2.4 MB" (PRD §3: show file size everywhere).
 * Android writes it in the phone's language; "kB" and "MB" stay as they are (PRD §7).
 */
@Composable
@ReadOnlyComposable
fun formatFileSize(sizeBytes: Long): String =
    Formatter.formatShortFileSize(LocalContext.current, sizeBytes)
