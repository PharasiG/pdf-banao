package io.github.zav.pdfbanao.core.data

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri

// Messages ("intents") that hand a PDF to another app: WhatsApp, a PDF viewer, Android's share
// menu. Each one lets that app read only this PDF, and only while it uses it.
// The PDF's address is from My PDFs (MediaStore, or the FileProvider on Android 8 and 9).

/**
 * Opens Android's share menu for the PDF, with [title] at the top.
 * The PDF is sent as a file, not as a link.
 */
fun sharePdfIntent(
    pdfUri: String,
    title: String,
): Intent = Intent.createChooser(sendPdf(pdfUri), title)

/**
 * Opens Android's share menu for several PDFs at once (My PDFs, "select several"), with [title] at
 * the top. Each is sent as a file.
 */
fun sharePdfsIntent(
    pdfUris: List<String>,
    title: String,
): Intent {
    require(pdfUris.isNotEmpty()) { "Nothing to share" }
    val uris = pdfUris.map { it.toUri() }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType(PDF_MIME_TYPE)
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The ClipData carries the read permission for every PDF to the app that gets them.
    send.clipData = ClipData.newRawUri(null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    return Intent.createChooser(send, title)
}

/**
 * Sends the PDF straight to one app, like WhatsApp ([WhatsAppApp.packageName]). WhatsApp then asks
 * who to send it to, and sends it as a document (PRD F6).
 */
fun sharePdfWithAppIntent(
    pdfUri: String,
    packageName: String,
): Intent = sendPdf(pdfUri).setPackage(packageName)

/** Opens the PDF in a PDF viewer on the phone. Starting it fails if the phone has none. */
fun openPdfIntent(pdfUri: String): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(pdfUri.toUri(), PDF_MIME_TYPE)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/**
 * Opens the PDF in another app on the phone, with [openPdfIntent]. False if the phone has no app
 * that can open PDFs. (Until the app's own viewer comes, task 3.3.)
 */
fun Context.openPdfInAnotherApp(pdfUri: String): Boolean = try {
    startActivity(openPdfIntent(pdfUri))
    true
} catch (_: ActivityNotFoundException) {
    false
}

private fun sendPdf(pdfUri: String): Intent {
    val uri = pdfUri.toUri()
    return Intent(Intent.ACTION_SEND)
        .setType(PDF_MIME_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri)
        // The ClipData carries the read permission to the app that gets the PDF.
        .apply { clipData = ClipData.newRawUri(null, uri) }
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
