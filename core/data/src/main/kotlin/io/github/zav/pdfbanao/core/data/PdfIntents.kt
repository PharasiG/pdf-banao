package io.github.zav.pdfbanao.core.data

import android.content.ClipData
import android.content.Intent
import android.os.Environment
import android.provider.DocumentsContract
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

private fun sendPdf(pdfUri: String): Intent {
    val uri = pdfUri.toUri()
    return Intent(Intent.ACTION_SEND)
        .setType(PDF_MIME_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri)
        // The ClipData carries the read permission to the app that gets the PDF.
        .apply { clipData = ClipData.newRawUri(null, uri) }
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

/**
 * Opens the phone's Files app at `Documents/PDF Banao`, where the app saves its PDFs (Settings,
 * "Where your files are saved", decision 032). Not every phone's Files app can open a folder:
 * Android 8's crashes ("Invalid URI"), Android 12's and 13's open it. Settings shows the button only
 * where it works.
 */
fun openPdfFolderIntent(): Intent {
    val folder = "$PRIMARY_STORAGE:${Environment.DIRECTORY_DOCUMENTS}/$PDF_FOLDER_NAME"
    return Intent(Intent.ACTION_VIEW).setDataAndType(
        DocumentsContract.buildDocumentUri(EXTERNAL_STORAGE_DOCUMENTS, folder),
        DocumentsContract.Document.MIME_TYPE_DIR,
    )
}

/** Android's own document provider for the phone's storage, which its Files app shows. */
private const val EXTERNAL_STORAGE_DOCUMENTS = "com.android.externalstorage.documents"

/** The phone's own storage (not an SD card) in that provider's folder addresses. */
private const val PRIMARY_STORAGE = "primary"
