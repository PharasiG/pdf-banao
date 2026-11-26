package io.github.zav.pdfbanao.feature.create.arrange

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * Android's photo picker, for photos only (decision 004). It needs no storage permission: the app
 * only gets the photos the user picks.
 *
 * @param maxItems the most photos the user can pick this time. The picker needs at least 2, so 1
 *   becomes 2 here; the caller keeps only as many as fit.
 * @param onPhotosPick called with the picked photos' addresses (content URIs), in the order the user
 *   picked them; on phones that open Android's file picker instead, in its own order
 *   (`PickedPhotoOrder` then sorts them). Not called if the user closes the picker without picking
 *   anything.
 * @return opens the picker.
 */
@Composable
internal fun rememberPhotoPicker(
    maxItems: Int,
    onPhotosPick: (photoUris: List<String>) -> Unit,
): () -> Unit {
    val contract = remember(maxItems) {
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxItems.coerceAtLeast(2))
    }
    val launcher = rememberLauncherForActivityResult(contract) { uris ->
        if (uris.isNotEmpty()) onPhotosPick(uris.map(Uri::toString))
    }
    return {
        launcher.launch(
            PickVisualMediaRequest(
                mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly,
                // Newer pickers number the photos as the user taps them (PRD F1: tap order).
                isOrderedSelection = true,
            ),
        )
    }
}

/**
 * Android's photo picker for one photo ("Replace photo"). Like [rememberPhotoPicker], it needs no
 * storage permission.
 *
 * @param onPhotoPick called with the picked photo's address. Not called if the user picks nothing.
 * @return opens the picker.
 */
@Composable
internal fun rememberSinglePhotoPicker(onPhotoPick: (photoUri: String) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onPhotoPick(uri.toString())
    }
    return {
        launcher.launch(
            PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }
}
