package io.github.zav.pdfbanao.feature.create.arrange

import android.app.Activity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ConfirmDialog

/**
 * Google's document scanner (ML Kit, PRD F2, decision 012): the phone's camera finds the paper's
 * edges, crops it and cleans it up, page after page. It runs inside Google Play services, so the
 * app needs no camera permission. The pictures are JPEGs in the app's cache.
 *
 * @param onPagesScan called with the scanned pages' addresses, in order. Not called if the user
 *   closes the scanner without a page.
 * @param onUnavailable called if the scanner can't start: Google Play services is missing or too
 *   old (PRD F2: then offer the gallery instead).
 * @return opens the scanner for at most the given number of pages.
 */
@Composable
internal fun rememberDocumentScanner(
    onPagesScan: (photoUris: List<String>) -> Unit,
    onUnavailable: () -> Unit,
): (maxPages: Int) -> Unit {
    val activity = LocalActivity.current
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val scan = result.data
            ?.takeIf { result.resultCode == Activity.RESULT_OK }
            ?.let(GmsDocumentScanningResult::fromActivityResultIntent)
        val pages = scan?.pages.orEmpty().map { it.imageUri.toString() }
        if (pages.isNotEmpty()) onPagesScan(pages)
    }
    return { maxPages ->
        if (activity == null) {
            currentOnUnavailable()
        } else {
            scannerFor(maxPages).getStartScanIntent(activity)
                .addOnSuccessListener { launcher.launch(IntentSenderRequest.Builder(it).build()) }
                .addOnFailureListener { currentOnUnavailable() }
        }
    }
}

/**
 * "Scanning isn't available" (PRD F2): the scanner needs Google Play services, which is missing or
 * too old on this phone. Offers the gallery instead.
 */
@Composable
internal fun ScannerUnavailableDialog(
    onPickFromGallery: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ConfirmDialog(
        title = stringResource(R.string.scanner_unavailable_title),
        message = stringResource(R.string.scanner_unavailable_message),
        confirmLabel = stringResource(R.string.pick_from_gallery),
        onConfirm = onPickFromGallery,
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

private fun scannerFor(maxPages: Int): GmsDocumentScanner = GmsDocumentScanning.getClient(
    GmsDocumentScannerOptions.Builder()
        // The full scanner: edges, crop, and the clean-up filters.
        .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
        // "Photos to PDF" already picks photos from the gallery.
        .setGalleryImportAllowed(false)
        .setPageLimit(maxPages.coerceAtLeast(1))
        .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
        .build(),
)
