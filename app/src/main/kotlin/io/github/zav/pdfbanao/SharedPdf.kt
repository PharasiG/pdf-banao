package io.github.zav.pdfbanao

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import io.github.zav.pdfbanao.core.data.PDF_MIME_TYPE

/**
 * The PDF another app gave PDF Banao, as a content URI: "Open with PDF Banao" (`ACTION_VIEW`) or
 * "Share → PDF Banao" (`ACTION_SEND`) of one PDF (PRD F10, task 3.4). It opens in the viewer. Null
 * if [intent] isn't one of these, or its PDF can't be used (then the app just opens on Home).
 *
 * Like shared photos ([sharedPhotos]), only another app's `content://` address is taken.
 */
internal fun sharedPdf(
    intent: Intent,
    context: Context,
): String? {
    // Opened again from the recent apps: the other app's permission to read the PDF is gone.
    val isOpenedAgain = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
    val pdf = if (isOpenedAgain) null else intent.pdfAddress()
    // "Open with" may give only the address; its app then tells the type.
    val isPdf = pdf != null && intent.resolveType(context)?.lowercase() == PDF_MIME_TYPE
    return pdf?.takeIf { isPdf && it.isFromAnotherApp(context) }?.toString()
}

private fun Intent.pdfAddress(): Uri? = when (action) {
    Intent.ACTION_VIEW -> data

    // A few apps only put the PDF in the intent's ClipData.
    Intent.ACTION_SEND ->
        IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
            ?: clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri

    else -> null
}
