package io.github.zav.pdfbanao.feature.tools.photos

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.PhotoDetails
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.data.WhatsAppApps
import io.github.zav.pdfbanao.core.data.openPhotoIntent
import io.github.zav.pdfbanao.core.data.sharePhotosIntent
import io.github.zav.pdfbanao.core.data.sharePhotosWithAppIntent
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.AppIcon
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatLimitSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.A4_SHAPE
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Everything the "photos saved" screen shows. */
data class SavedPhotosUiState(
    /** The photos' folder inside `Pictures/PDF Banao`, like "Bills". */
    val folderName: String,
    /** The photos, in page order. */
    val photos: List<PagePhoto>,
    /** The WhatsApp apps on the phone, each with its own button (PRD F16, decision 008). */
    val whatsAppApps: List<WhatsAppApp> = emptyList(),
    /** For a photo made smaller (decision 037): its size, "48 kB · 413 × 531 pixels". */
    val madeSmaller: PhotoDetails? = null,
)

/** Everything the user can do on the "photos saved" screen. [SavedPhotosRoute] does them all. */
sealed interface SavedPhotosEvent {
    /** "Share on WhatsApp": every photo, straight to that app. */
    data class WhatsAppClick(
        val app: WhatsAppApp,
    ) : SavedPhotosEvent

    /** "Share" / "Share all": Android's share menu with every photo. */
    data object ShareClick : SavedPhotosEvent

    /** A tap on a photo: it opens big, in the Gallery. */
    data class PhotoClick(
        val photo: PagePhoto,
    ) : SavedPhotosEvent

    /** "Done", or Back: to Home. */
    data object DoneClick : SavedPhotosEvent
}

/** The saved [photos] (from the navigation address), and which WhatsApp apps can get them. */
@HiltViewModel(assistedFactory = SavedPhotosViewModel.Factory::class)
class SavedPhotosViewModel @AssistedInject constructor(
    @Assisted photos: PagePhotos,
    whatsAppApps: WhatsAppApps,
) : ViewModel() {
    private val _state = MutableStateFlow(
        SavedPhotosUiState(
            folderName = photos.folderName,
            photos = photos.photos,
            // An app that takes PDFs takes photos too.
            whatsAppApps = whatsAppApps.installed(),
            madeSmaller = photos.madeSmaller,
        ),
    )
    val state: StateFlow<SavedPhotosUiState> = _state.asStateFlow()

    @AssistedFactory
    interface Factory {
        fun create(photos: PagePhotos): SavedPhotosViewModel
    }
}

/**
 * The "photos saved" screen with its ViewModel, after "PDF to photos" (decision 027). Sharing and
 * opening hand the photos to other apps.
 *
 * @param onDone goes back to Home.
 */
@Composable
fun SavedPhotosRoute(
    photos: PagePhotos,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavedPhotosViewModel =
        hiltViewModel<SavedPhotosViewModel, SavedPhotosViewModel.Factory> { it.create(photos) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_photos_title)
    BackHandler(onBack = onDone)
    SavedPhotosScreen(
        state = state,
        onEvent = { event ->
            val uris = state.photos.map { it.uri }
            when (event) {
                is SavedPhotosEvent.WhatsAppClick ->
                    context.startOrIgnore(sharePhotosWithAppIntent(uris, event.app.packageName))

                SavedPhotosEvent.ShareClick ->
                    context.startOrIgnore(sharePhotosIntent(uris, shareTitle))

                is SavedPhotosEvent.PhotoClick ->
                    context.startOrIgnore(openPhotoIntent(event.photo.uri))

                SavedPhotosEvent.DoneClick -> onDone()
            }
        },
        modifier = modifier,
    )
}

/**
 * Every phone has a share menu and a Gallery; WhatsApp was there a moment ago. If one is missing
 * after all, nothing happens.
 */
private fun Context.startOrIgnore(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Nothing else to try.
    }
}

/**
 * The end of "PDF to photos", like the Done screen (PRD F6, F16): a big tick, "Your 12 photos are
 * saved", where they are, big Share on WhatsApp, Share and Done buttons, then the photos (a tap
 * shows one big). No logic here: it only shows [state] and sends [SavedPhotosEvent]s.
 */
@Composable
fun SavedPhotosScreen(
    state: SavedPhotosUiState,
    onEvent: (SavedPhotosEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        LazyVerticalGrid(
            // 3 photos in a row on most phones, more on tablets.
            columns = GridCells.Adaptive(minSize = 104.dp),
            modifier = Modifier.safeDrawingPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
                Top(state = state, onEvent = onEvent)
            }
            items(state.photos, key = { it.uri }) { photo ->
                PhotoTile(photo = photo, onClick = { onEvent(SavedPhotosEvent.PhotoClick(photo)) })
            }
        }
    }
}

@Composable
private fun Top(
    state: SavedPhotosUiState,
    onEvent: (SavedPhotosEvent) -> Unit,
) {
    val count = state.photos.size
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = pluralStringResource(R.plurals.saved_photos_title, count, count),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            // One photo and several have their own words (Hindi's verbs differ, task 5.1).
            text = if (count == 1) {
                stringResource(R.string.saved_photo_where, state.folderName) + "\n" +
                    stringResource(R.string.saved_photo_gallery)
            } else {
                stringResource(R.string.saved_photos_where, state.folderName) + "\n" +
                    stringResource(R.string.saved_photos_gallery)
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        state.madeSmaller?.let { MadeSmallerDetails(it) }
        // WhatsApp first: sending a page as a photo on WhatsApp is why people use this (PRD F16).
        state.whatsAppApps.forEach { app ->
            BigButton(
                label = stringResource(app.labelRes),
                icon = R.drawable.ic_chat,
                onClick = { onEvent(SavedPhotosEvent.WhatsAppClick(app)) },
                kind = ButtonKind.Main,
                appPackage = app.packageName,
            )
        }
        BigButton(
            label = stringResource(if (count == 1) R.string.share else R.string.share_all),
            icon = R.drawable.ic_share,
            onClick = { onEvent(SavedPhotosEvent.ShareClick) },
            kind = if (state.whatsAppApps.isEmpty()) ButtonKind.Main else ButtonKind.Second,
        )
        BigButton(
            label = stringResource(R.string.done),
            icon = null,
            onClick = { onEvent(SavedPhotosEvent.DoneClick) },
            kind = ButtonKind.Other,
        )
    }
}

/** For a photo made smaller (decision 037): "48 kB · 413 × 531 pixels". */
@Composable
private fun MadeSmallerDetails(details: PhotoDetails) {
    Text(
        text = stringResource(
            R.string.small_photo_details,
            formatLimitSize(details.sizeBytes),
            details.widthPx,
            details.heightPx,
        ),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
    )
}

private val WhatsAppApp.labelRes: Int
    get() = when (this) {
        WhatsAppApp.WhatsApp -> R.string.share_on_whatsapp
        WhatsAppApp.Business -> R.string.share_on_whatsapp_business
    }

/** How strong a button looks, like the Done screen's. */
private enum class ButtonKind { Main, Second, Other }

/**
 * A full-width button with an icon (if any) and a label. With [appPackage], the icon is that app's
 * own icon (WhatsApp's, decision 033), and [icon] only if it can't be read.
 */
@Composable
private fun BigButton(
    label: String,
    @DrawableRes icon: Int?,
    onClick: () -> Unit,
    kind: ButtonKind,
    appPackage: String? = null,
) {
    val modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    val content: @Composable RowScope.() -> Unit = {
        if (icon != null) {
            // Decoration: the label says what the button does.
            if (appPackage != null) {
                AppIcon(packageName = appPackage, fallback = icon)
            } else {
                Icon(painter = painterResource(icon), contentDescription = null)
            }
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
    when (kind) {
        ButtonKind.Main -> Button(onClick = onClick, modifier = modifier, content = content)

        ButtonKind.Second -> FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            content = content,
        )

        ButtonKind.Other -> OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            content = content,
        )
    }
}

/** One saved photo, in the shape of a page, with "Page 3" under it. A tap shows it big. */
@Composable
private fun PhotoTile(
    photo: PagePhoto,
    onClick: () -> Unit,
) {
    val isPage = photo.pageIndex != PagePhoto.NOT_A_PAGE
    val label = if (isPage) stringResource(R.string.page_number, photo.pageIndex + 1) else null
    val description = if (isPage) {
        stringResource(R.string.saved_photo_page, photo.pageIndex + 1)
    } else {
        stringResource(R.string.saved_small_photo)
    }
    Card(
        modifier = Modifier.clickable(
            onClickLabel = null,
            role = Role.Image,
            onClick = onClick,
        ).semantics(mergeDescendants = true) {},
        border = CardDefaults.outlinedCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        AsyncImage(
            model = photo.uri,
            contentDescription = description,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(A4_SHAPE)
                .padding(6.dp),
            contentScale = ContentScale.Fit,
            placeholder = painterResource(R.drawable.ic_image),
            error = painterResource(R.drawable.ic_image),
        )
        if (label != null) {
            Text(
                text = label,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun SavedPhotosPreview() {
    PdfBanaoTheme {
        SavedPhotosScreen(
            state = SavedPhotosUiState(
                folderName = "Bills",
                photos = List(3) { PagePhoto(uri = "content://preview/$it", pageIndex = it) },
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
            ),
            onEvent = {},
        )
    }
}
