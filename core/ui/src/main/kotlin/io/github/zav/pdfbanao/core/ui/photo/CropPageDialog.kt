package io.github.zav.pdfbanao.core.ui.photo

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import com.attafitamim.krop.core.crop.CropState
import com.attafitamim.krop.core.crop.CropperStyle
import com.attafitamim.krop.core.crop.RectCropShape
import com.attafitamim.krop.core.crop.cropState
import com.attafitamim.krop.core.crop.cropperStyle
import com.attafitamim.krop.core.images.ImageBitmapSrc
import com.attafitamim.krop.ui.ImageCropperDialog
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R

/**
 * The full-screen crop screen for one page (PRD F3): the page's photo, turned as the page is, with
 * a frame the user drags by its corners and sides. Done keeps the part inside the frame; the ✕ and
 * the phone's Back button keep the page as it was. "Whole page" puts the frame back around all of
 * it. The frame starts where the page's crop is now.
 *
 * The drawing and the frame are the Krop library's (decision 010). The photo is loaded by Coil at
 * screen size; only the frame's position comes back, as fractions ([cropOf]).
 *
 * @param onDone called with the new crop, or null for the whole page.
 * @param onCancel called if the user closes the screen, or if the photo can't be opened.
 * @param wholeLabel the button that puts the frame back around everything: "Whole page", or
 *   "Whole photo" for a photo that isn't a page ("Make photo smaller", task 5b.6).
 */
@Composable
fun CropPageDialog(
    page: PageSource,
    title: String,
    onDone: (crop: CropRect?) -> Unit,
    onCancel: () -> Unit,
    wholeLabel: String = stringResource(R.string.crop_whole_page),
) {
    val context = LocalContext.current
    val currentOnDone by rememberUpdatedState(onDone)
    val currentOnCancel by rememberUpdatedState(onCancel)
    var preview by remember(page.photoUri, page.rotation) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(page.photoUri, page.rotation) {
        // The whole photo, turned as the page is: the frame shows what is cut away.
        val request = ImageRequest.Builder(context)
            .data(page.photoUri)
            .size(PREVIEW_SIZE)
            .transformations(pageLookOf(page.copy(crop = null, filter = PageFilter.Original)))
            .allowHardware(false)
            .build()
        val image = context.imageLoader.execute(request).image
        if (image == null) currentOnCancel() else preview = image.toBitmap().asImageBitmap()
    }
    val picture = preview ?: return
    val size = IntSize(picture.width, picture.height)
    val state = remember(picture) {
        var created: CropState? = null
        cropState(ImageBitmapSrc(picture)) {
            val finished = created ?: return@cropState
            if (finished.accepted) {
                currentOnDone(
                    cropOf(finished.region, size),
                )
            } else {
                currentOnCancel()
            }
        }.also { created = it }
    }
    ImageCropperDialog(
        state = state,
        // The whole screen, so nothing of the page list shows around it.
        dialogPadding = PaddingValues(0.dp),
        dialogShape = RectangleShape,
        style = rememberCropStyle(),
        topBar = { cropState ->
            CropTopBar(
                title = title,
                onCancelClick = { cropState.done(accept = false) },
                onDoneClick = { cropState.done(accept = true) },
            )
            // Runs after Krop has set up its frame (around the whole photo): move the frame to
            // the page's crop.
            LaunchedEffect(cropState) { cropState.region = regionOf(page.crop, size) }
        },
        cropControls = { cropState ->
            WholePageButton(
                label = wholeLabel,
                onClick = { cropState.region = cropState.defaultRegion },
            )
        },
    )
}

/** The frame: in the app's main colour, with big touch areas, any shape. */
@Composable
private fun rememberCropStyle(): CropperStyle {
    val frameColor = MaterialTheme.colorScheme.primary
    return remember(frameColor) {
        cropperStyle(
            rectColor = frameColor,
            rectStrokeWidth = 3.dp,
            // A big touch area around the corners and sides, for big fingers.
            touchRad = 28.dp,
            shapes = listOf(RectCropShape),
            // Any shape of frame: papers aren't all the same shape.
            aspects = emptyList(),
            autoZoom = false,
        )
    }
}

/** ✕, the [title] ("Crop page 3"), and Done. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CropTopBar(
    title: String,
    onCancelClick: () -> Unit,
    onDoneClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {
            // Two lines: in Hindi with a big font size, one line cut "Crop page 1" short (task 5.1).
            Text(
                text = title,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onCancelClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.cancel),
                )
            }
        },
        actions = {
            Button(
                onClick = onDoneClick,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.done))
            }
        },
    )
}

/** Puts the frame back around the whole page. At the bottom, over the photo. */
@Composable
private fun BoxScope.WholePageButton(
    label: String,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(16.dp)
            .heightIn(min = 48.dp),
    ) {
        Text(label)
    }
}

/** The crop screen's photo is loaded at most this big (pixels, longer side). */
private const val PREVIEW_SIZE = 1600
