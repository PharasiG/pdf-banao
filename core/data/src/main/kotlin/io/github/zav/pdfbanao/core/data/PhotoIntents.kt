package io.github.zav.pdfbanao.core.data

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri

// Messages ("intents") that hand the photos of "PDF to photos" to another app: WhatsApp, the
// Gallery, Android's share menu. Each one lets that app read only these photos, and only while it
// uses them. The addresses are from PhotoFolder (MediaStore, or the FileProvider on Android 8-9).

/** Opens Android's share menu for the photos, with [title] at the top. */
fun sharePhotosIntent(
    photoUris: List<String>,
    title: String,
): Intent = Intent.createChooser(sendPhotos(photoUris), title)

/**
 * Sends the photos straight to one app, like WhatsApp ([WhatsAppApp.packageName]), which then
 * asks who to send them to (PRD F16).
 */
fun sharePhotosWithAppIntent(
    photoUris: List<String>,
    packageName: String,
): Intent = sendPhotos(photoUris).setPackage(packageName)

/** Shows the photo in the phone's Gallery (or another photo app). Fails if the phone has none. */
fun openPhotoIntent(photoUri: String): Intent = Intent(Intent.ACTION_VIEW)
    .setDataAndType(photoUri.toUri(), JPEG_MIME_TYPE)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

/** One photo as a single send (some apps take only that), several as a multiple send. */
private fun sendPhotos(photoUris: List<String>): Intent {
    require(photoUris.isNotEmpty()) { "Nothing to share" }
    val uris = photoUris.map { it.toUri() }
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE)
            .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList<Uri>(uris))
    }
    // The ClipData carries the read permission for every photo to the app that gets them.
    send.clipData = ClipData.newRawUri(null, uris.first()).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    return send.setType(JPEG_MIME_TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}
