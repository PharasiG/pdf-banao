package io.github.zav.pdfbanao.feature.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.ProgressScreen
import io.github.zav.pdfbanao.core.ui.text.message

/**
 * The frame every tool's screen shares (PRD §5): the tool's name with a back arrow at the top, the
 * tool's own [content] (what was picked, and its few options), and one big start button at the
 * bottom, like "Join PDFs". While the tool works, the whole screen is the progress screen
 * ("Page 7 of 30") with Cancel, and Back cancels too.
 *
 * @param title the tool's name.
 * @param startLabel the big button's words: what the tool does.
 * @param canStart false while the button can't be used yet (it shows, greyed).
 * @param workingTitle the progress screen's title, like "Joining your PDFs…".
 * @param workingDetail one more line on the progress screen, like "Making it fit under 200 kB".
 * @param actions shown at the right of the top bar, like an "Options" button.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScreen(
    title: String,
    startLabel: String,
    canStart: Boolean,
    job: ToolJobState,
    workingTitle: String,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onJobEvent: (ToolJobEvent) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    workingDetail: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    if (job.isWorking) {
        BackHandler { onJobEvent(ToolJobEvent.CancelClick) }
        val progress = job.progress
        ProgressScreen(
            title = workingTitle,
            current = progress?.current ?: 0,
            total = progress?.total ?: 0,
            onCancel = { onJobEvent(ToolJobEvent.CancelClick) },
            modifier = modifier,
            detail = workingDetail,
        )
        return
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(text = title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = actions,
            )
        },
        bottomBar = { StartButton(label = startLabel, enabled = canStart, onClick = onStart) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        content = content,
    )
}

/** The big start button, on its own bar at the bottom. */
@Composable
private fun StartButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        // Centred, and not wider than a phone, on tablets.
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
                enabled = enabled,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * What a tool's Route does about its work: asks for the storage permission (Android 8 and 9),
 * opens the Done screen for the saved PDF, and shows the problem and permission notes.
 *
 * @param onPdfsSave opens the Done screen for the new PDFs (by their ids in My PDFs; usually one).
 * @param onPhotosSave opens the "photos saved" screen ("PDF to photos").
 */
@Composable
fun ToolJobEffects(
    job: ToolJobState,
    onJobEvent: (ToolJobEvent) -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    snackbarHostState: SnackbarHostState,
    onPhotosSave: (PagePhotos) -> Unit = {},
) {
    val context = LocalContext.current
    val currentOnJobEvent by rememberUpdatedState(onJobEvent)
    val currentOnPdfsSave by rememberUpdatedState(onPdfsSave)
    val currentOnPhotosSave by rememberUpdatedState(onPhotosSave)
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted -> currentOnJobEvent(ToolJobEvent.PermissionResult(isGranted)) }
    LaunchedEffect(job.permissionToAsk) {
        job.permissionToAsk?.let { permission ->
            permissionRequest.launch(permission)
            currentOnJobEvent(ToolJobEvent.PermissionAsked)
        }
    }
    LaunchedEffect(job.savedPdfs) {
        job.savedPdfs?.let { saved: List<PdfDocumentInfo> ->
            currentOnPdfsSave(saved.map { it.id })
            currentOnJobEvent(ToolJobEvent.SavedPdfsOpened)
        }
    }
    LaunchedEffect(job.savedPhotos) {
        job.savedPhotos?.let { saved ->
            currentOnPhotosSave(saved)
            currentOnJobEvent(ToolJobEvent.SavedPhotosOpened)
        }
    }
    val permissionText = stringResource(R.string.storage_permission_needed)
    val settingsText = stringResource(R.string.settings)
    LaunchedEffect(job.showPermissionNeeded) {
        if (job.showPermissionNeeded) {
            val result = snackbarHostState.showSnackbar(
                message = permissionText,
                actionLabel = settingsText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) context.openAppSettings()
            currentOnJobEvent(ToolJobEvent.PermissionNoteShown)
        }
    }
    val errorText = job.error?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showSnackbar(
                message = errorText,
                withDismissAction = true,
                duration = SnackbarDuration.Long,
            )
            currentOnJobEvent(ToolJobEvent.ErrorShown)
        }
    }
}

/** The app's page in the phone's Settings, where a refused permission can be allowed. */
private fun Context.openAppSettings() {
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
