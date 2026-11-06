package io.github.zav.pdfbanao.feature.create.photos

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.text.messageRes

// The parts of the Selected photos screen that are about making the PDF.

/** The big "Make PDF" button, above the phone's own buttons at the bottom. */
@Composable
internal fun MakePdfBar(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_picture_as_pdf),
                    contentDescription = null,
                )
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(
                    text = stringResource(R.string.make_pdf),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}

/**
 * Shows "Your PDF is ready", the permission note and problem messages as notes at the bottom of
 * the screen, one at a time. Each one stays a while (and has a close button), because some people
 * read slowly.
 */
@Composable
internal fun ShowNotes(
    savedPdf: PdfDocumentInfo?,
    showPermissionNeeded: Boolean,
    error: AppError?,
    snackbarHostState: SnackbarHostState,
    onEvent: (SelectedPhotosEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val readyText = savedPdf?.let {
        pluralStringResource(
            R.plurals.pdf_ready,
            it.pageCount,
            it.pageCount,
            formatFileSize(it.sizeBytes),
        )
    }
    LaunchedEffect(readyText) {
        if (readyText != null) {
            snackbarHostState.showLongNote(readyText)
            currentOnEvent(SelectedPhotosEvent.NoteShown)
        }
    }
    val permissionText = stringResource(R.string.storage_permission_needed)
    val settingsText = stringResource(R.string.settings)
    LaunchedEffect(showPermissionNeeded) {
        if (showPermissionNeeded) {
            val result = snackbarHostState.showLongNote(permissionText, action = settingsText)
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(SelectedPhotosEvent.AppSettingsClick)
            }
            currentOnEvent(SelectedPhotosEvent.NoteShown)
        }
    }
    val errorText = error?.let { stringResource(it.messageRes) }
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showLongNote(errorText)
            currentOnEvent(SelectedPhotosEvent.ErrorShown)
        }
    }
}

private suspend fun SnackbarHostState.showLongNote(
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
