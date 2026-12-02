package io.github.zav.pdfbanao.feature.tools.smallphoto

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.photo.CropPageDialog
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen

/**
 * The Make photo smaller screen with its ViewModel (task 5b.6). The first time, it opens Android's
 * photo picker by itself; closing the picker without a photo goes back.
 *
 * @param onPhotoSave opens the "photos saved" screen for the new photo.
 */
@Composable
fun MakePhotoSmallerRoute(
    onBack: () -> Unit,
    onPhotoSave: (PagePhotos) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MakePhotoSmallerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    val hasPhoto = state.choices.photo != null
    val currentHasPhoto by rememberUpdatedState(hasPhoto)
    // The photo picker needs no storage permission: the app gets only the photo picked.
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) {
        if (it != null) {
            viewModel.onEvent(MakePhotoSmallerEvent.PhotoPick(it.toString()))
        } else if (!currentHasPhoto) {
            // Nothing picked, and nothing to work on.
            currentGoBack()
        }
    }
    val openPicker = {
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    LaunchedEffect(state.choices.askedForPhoto) {
        if (!state.choices.askedForPhoto) {
            viewModel.onEvent(MakePhotoSmallerEvent.PickerOpened)
            openPicker()
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(MakePhotoSmallerEvent.Job(it)) },
        onPdfsSave = {},
        snackbarHostState = snackbarHostState,
        onPhotosSave = onPhotoSave,
    )
    MakePhotoSmallerScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            when (event) {
                MakePhotoSmallerEvent.BackClick -> goBack()
                MakePhotoSmallerEvent.OtherPhotoClick -> openPicker()
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * Make photo smaller (task 5b.6): the photo as it will be (Turn, Crop, Other photo), "Make it
 * under" with five sizes, and Options (white paper for a signature, an exact size). The big
 * button says the size: "Make it under 50 kB". No logic here: it only shows [state] and [job] and
 * sends [MakePhotoSmallerEvent]s.
 */
@Composable
fun MakePhotoSmallerScreen(
    state: MakePhotoSmallerUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (MakePhotoSmallerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val photo = state.photo
    if (state.showOptions) OptionsSheet(state = state, onEvent = onEvent)
    if (state.showCrop && photo != null) {
        CropPageDialog(
            page = photo,
            title = stringResource(R.string.crop),
            onDone = { onEvent(MakePhotoSmallerEvent.CropDone(it)) },
            onCancel = { onEvent(MakePhotoSmallerEvent.CropDismiss) },
            wholeLabel = stringResource(R.string.small_photo_whole_photo),
        )
    }
    ToolScreen(
        title = stringResource(R.string.tool_make_photo_smaller),
        startLabel = stringResource(
            R.string.small_photo_start,
            formatFileSize(state.choices.target.maxBytes),
        ),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.small_photo_working),
        onBack = { onEvent(MakePhotoSmallerEvent.BackClick) },
        onStart = { onEvent(MakePhotoSmallerEvent.StartClick) },
        onJobEvent = { onEvent(MakePhotoSmallerEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
        actions = {
            TextButton(
                onClick = { onEvent(MakePhotoSmallerEvent.OptionsClick) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(painter = painterResource(R.drawable.ic_tune), contentDescription = null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.options))
            }
        },
    ) { padding ->
        Column(
            // The scrolling stops above the big button, so nothing hides under it.
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (photo != null) {
                PhotoAsItWillBe(photo = photo, sizeBytes = state.photoSizeBytes, onEvent = onEvent)
            }
            ChosenOptions(state = state)
            TargetChoices(selected = state.choices.target, onEvent = onEvent)
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun MakePhotoSmallerPreview() {
    PdfBanaoTheme {
        MakePhotoSmallerScreen(
            state = MakePhotoSmallerUiState(
                choices = SmallPhotoChoices(
                    photo = PageSource("content://preview/photo"),
                    askedForPhoto = true,
                    whitePaper = true,
                ),
                photoSizeBytes = 2_600_000,
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
