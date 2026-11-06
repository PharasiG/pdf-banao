package io.github.zav.pdfbanao.feature.create.arrange

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.message

// The bottom bar and the short notes of the Arrange pages screen.

/**
 * "Add more" and the big "Make PDF" button, above the phone's own buttons at the bottom.
 * "Add more" opens a small menu: photos from the gallery, or the camera scanner (PRD F3).
 * "Make PDF" can't be tapped while there are no pages.
 *
 * @param onAddMoreEvent gets "Add more" and its menu's events.
 */
@Composable
internal fun PagesBottomBar(
    canMakePdf: Boolean,
    showAddMoreChoice: Boolean,
    onAddMoreEvent: (ArrangePagesEvent) -> Unit,
    onMakePdfClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val buttonModifier = Modifier.heightIn(min = 56.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 280.dp),
            ) {
                OutlinedButton(
                    onClick = { onAddMoreEvent(ArrangePagesEvent.AddMoreClick) },
                    modifier = buttonModifier.fillMaxWidth(),
                ) {
                    ButtonContent(
                        label = stringResource(R.string.add_more),
                        icon = R.drawable.ic_add,
                    )
                }
                AddMoreMenu(expanded = showAddMoreChoice, onEvent = onAddMoreEvent)
            }
            Button(
                onClick = onMakePdfClick,
                modifier = buttonModifier
                    .weight(1f)
                    .widthIn(max = 360.dp),
                enabled = canMakePdf,
            ) {
                ButtonContent(
                    label = stringResource(R.string.make_pdf),
                    icon = R.drawable.ic_picture_as_pdf,
                )
            }
        }
    }
}

/** "Photos from gallery" and "Scan with camera", under the "Add more" button. */
@Composable
private fun AddMoreMenu(
    expanded: Boolean,
    onEvent: (ArrangePagesEvent) -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { onEvent(ArrangePagesEvent.AddMoreDismiss) },
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.add_from_gallery)) },
            onClick = { onEvent(ArrangePagesEvent.AddFromGalleryClick) },
            modifier = Modifier.heightIn(min = 56.dp),
            leadingIcon = {
                Icon(painterResource(R.drawable.ic_photo_library), contentDescription = null)
            },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.home_scan)) },
            onClick = { onEvent(ArrangePagesEvent.AddByScanClick) },
            modifier = Modifier.heightIn(min = 56.dp),
            leadingIcon = {
                Icon(painterResource(R.drawable.ic_photo_camera), contentDescription = null)
            },
        )
    }
}

/** An icon and a label that wraps instead of being cut off (big fonts, Hindi). */
@Composable
internal fun ButtonContent(
    label: String,
    @DrawableRes icon: Int,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Shows the screen's notes and problem messages at the bottom, one at a time. Each one stays a
 * while (and has a close button), because some people read slowly.
 */
@Composable
internal fun ShowNotes(
    state: ArrangePagesUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ArrangePagesEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val deletedText = state.deletedPage?.let { stringResource(R.string.page_deleted, it.number) }
    val undoText = stringResource(R.string.undo)
    // Keyed by the deleted page itself, so deleting another page shows a new note.
    LaunchedEffect(state.deletedPage) {
        if (deletedText != null) {
            val result = snackbarHostState.showLongNote(deletedText, action = undoText)
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(ArrangePagesEvent.UndoDelete)
            }
            currentOnEvent(ArrangePagesEvent.DeletedNoteShown)
        }
    }
    val limitText = pluralStringResource(R.plurals.page_limit, MAX_PHOTOS, MAX_PHOTOS)
    LaunchedEffect(state.showPageLimit) {
        if (state.showPageLimit) {
            snackbarHostState.showLongNote(limitText)
            currentOnEvent(ArrangePagesEvent.NoteShown)
        }
    }
    val permissionText = stringResource(R.string.storage_permission_needed)
    val settingsText = stringResource(R.string.settings)
    LaunchedEffect(state.showPermissionNeeded) {
        if (state.showPermissionNeeded) {
            val result = snackbarHostState.showLongNote(permissionText, action = settingsText)
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(ArrangePagesEvent.AppSettingsClick)
            }
            currentOnEvent(ArrangePagesEvent.NoteShown)
        }
    }
    val errorText = state.error?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showLongNote(errorText)
            currentOnEvent(ArrangePagesEvent.ErrorShown)
        }
    }
}

internal suspend fun SnackbarHostState.showLongNote(
    text: String,
    action: String? = null,
): SnackbarResult = showSnackbar(
    message = text,
    actionLabel = action,
    withDismissAction = true,
    duration = SnackbarDuration.Long,
)

/** Opens this app's page in the phone's Settings, where the user can allow a permission. */
internal fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", packageName, null),
    )
    startActivity(intent)
}
