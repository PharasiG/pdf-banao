package io.github.zav.pdfbanao

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

/**
 * The photos another app shared with PDF Banao ("Share → PDF Banao", PRD F7), as content URIs in
 * the order they were shared. Null if [intent] isn't a share of photos, or none of its photos can be
 * used (then the app just opens on Home).
 *
 * Only photos from other apps are taken (`content://` addresses of another app's files): a
 * `file://` address, or an address of PDF Banao's own files, could make the app put its own private
 * files into a PDF.
 */
internal fun sharedPhotos(
    intent: Intent,
    context: Context,
): List<String>? {
    if (!intent.isNewPhotoShare()) return null
    // A few apps only put the photos in the intent's ClipData.
    val photos = intent.streams().ifEmpty { intent.clipData.uris() }
    return photos.filter { it.isFromAnotherApp(context) }
        .map(Uri::toString)
        .distinct()
        .ifEmpty { null }
}

private val shareActions = setOf(Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE)

/**
 * True for a share of photos. Not when it is opened again from the recent apps after the share was
 * finished: the photos can't be read any more, and they were already made into a PDF or left on
 * purpose.
 */
private fun Intent.isNewPhotoShare(): Boolean =
    flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 &&
        type?.startsWith("image/") == true &&
        action in shareActions

private fun Intent.streams(): List<Uri> = if (action == Intent.ACTION_SEND) {
    listOfNotNull(IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java))
} else {
    IntentCompat.getParcelableArrayListExtra(this, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
}

private fun ClipData?.uris(): List<Uri> =
    if (this == null) emptyList() else (0 until itemCount).mapNotNull { getItemAt(it).uri }

/** True for a `content://` address of another app's file (not PDF Banao's own files). */
internal fun Uri.isFromAnotherApp(context: Context): Boolean {
    if (scheme != ContentResolver.SCHEME_CONTENT) return false
    val provider = authority?.let { context.packageManager.resolveContentProvider(it, 0) }
    return provider?.packageName != context.packageName
}
