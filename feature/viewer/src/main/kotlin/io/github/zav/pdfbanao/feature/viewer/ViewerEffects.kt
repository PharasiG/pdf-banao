package io.github.zav.pdfbanao.feature.viewer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import io.github.zav.pdfbanao.core.ui.text.message

// What the viewer does besides drawing: opening a tool, asking for the storage permission (Android 8
// and 9), and the notes at the bottom (question 14, decision 041).

/**
 * Opens [toolToOpen] once the screen is in front (a copy saved while the user was in another app
 * opens its tool when they come back), and only once: a second quick tap can't open it twice.
 */
@Composable
internal fun OpenToolWhenAsked(
    toolToOpen: ToolToOpen?,
    onToolOpen: (tool: ToolLook, documentId: Long) -> Unit,
    onEvent: (ViewerEvent) -> Unit,
) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnToolOpen by rememberUpdatedState(onToolOpen)
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(toolToOpen) {
        val open = toolToOpen ?: return@LaunchedEffect
        lifecycle.withResumed {
            currentOnEvent(ViewerEvent.ToolOpened)
            currentOnToolOpen(open.tool, open.documentId)
        }
    }
}

/** Android 8 and 9 only: asks for the permission to save the copy in Documents/PDF Banao. */
@Composable
internal fun AskStoragePermission(
    permissionToAsk: String?,
    onEvent: (ViewerEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted -> currentOnEvent(ViewerEvent.PermissionResult(isGranted)) }
    LaunchedEffect(permissionToAsk) {
        permissionToAsk?.let { permission ->
            permissionRequest.launch(permission)
            currentOnEvent(ViewerEvent.PermissionAsked)
        }
    }
}

/** The notes at the bottom: "Saved to My PDFs", why it couldn't be saved, the permission. */
@Composable
internal fun ViewerNotes(
    state: ViewerUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (ViewerEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val savedText = stringResource(R.string.viewer_saved_to_my_pdfs)
    LaunchedEffect(state.showSaved) {
        if (state.showSaved) {
            snackbarHostState.showSnackbar(message = savedText, withDismissAction = true)
            currentOnEvent(ViewerEvent.NoteShown)
        }
    }
    val errorText = state.saveError?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(
                message = errorText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnEvent(ViewerEvent.NoteShown)
        }
    }
    val permissionText = stringResource(R.string.viewer_storage_permission_needed)
    val settingsText = stringResource(R.string.settings)
    LaunchedEffect(state.showPermissionNeeded) {
        if (state.showPermissionNeeded) {
            val result = snackbarHostState.showSnackbar(
                message = permissionText,
                actionLabel = settingsText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(ViewerEvent.AppSettingsClick)
            }
            currentOnEvent(ViewerEvent.NoteShown)
        }
    }
}

/** The app's page in the phone's Settings, where a refused permission can be allowed. */
internal fun Context.openAppSettings() {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        "package:$packageName".toUri(),
    )
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Every phone has Settings; nothing else to try.
    }
}
