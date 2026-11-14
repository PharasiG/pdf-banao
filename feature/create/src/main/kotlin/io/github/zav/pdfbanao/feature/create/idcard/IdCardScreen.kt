package io.github.zav.pdfbanao.feature.create.idcard

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfNameDialog
import io.github.zav.pdfbanao.core.ui.component.ProgressScreen
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.message
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.create.arrange.ButtonContent
import io.github.zav.pdfbanao.feature.create.arrange.CropPageDialog
import io.github.zav.pdfbanao.feature.create.arrange.LeaveQuestionDialog
import io.github.zav.pdfbanao.feature.create.arrange.ScannerUnavailableDialog
import io.github.zav.pdfbanao.feature.create.arrange.openAppSettings
import io.github.zav.pdfbanao.feature.create.arrange.rememberDocumentScanner
import io.github.zav.pdfbanao.feature.create.arrange.rememberSinglePhotoPicker
import io.github.zav.pdfbanao.feature.create.arrange.showLongNote

/**
 * The ID card screen (PRD F8), with its ViewModel. Opens the photo picker, the camera scanner and
 * Android's permission question when the state asks for them.
 *
 * @param onPdfSave opens the Done screen for the PDF that was just saved (its id in My PDFs).
 */
@Composable
fun IdCardRoute(
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IdCardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ignores a second quick tap on the back arrow, which would otherwise close Home too.
    val goBack = dropUnlessResumed(block = onBack)

    OpenPickers(state = state, onEvent = viewModel::onEvent)

    // Android 8 and 9 only: the permission to save the PDF in Documents/PDF Banao.
    val permissionRequest = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { isGranted ->
        viewModel.onEvent(IdCardEvent.StoragePermissionResult(isGranted))
    }
    LaunchedEffect(state.permissionToAsk) {
        state.permissionToAsk?.let { permission ->
            permissionRequest.launch(permission)
            viewModel.onEvent(IdCardEvent.StoragePermissionAsked)
        }
    }

    LaunchedEffect(state.leave) {
        if (state.leave) goBack()
    }

    val currentOnPdfSave by rememberUpdatedState(onPdfSave)
    LaunchedEffect(state.savedPdf) {
        state.savedPdf?.let { savedPdf ->
            currentOnPdfSave(savedPdf.id)
            viewModel.onEvent(IdCardEvent.DoneScreenOpen)
        }
    }

    IdCardScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                IdCardEvent.AppSettingsClick -> context.openAppSettings()
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/** Opens the photo picker or the camera scanner (one page) when [state] asks for them. */
@Composable
private fun OpenPickers(
    state: IdCardUiState,
    onEvent: (IdCardEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val openPhotoPicker = rememberSinglePhotoPicker(
        onPhotoPick = { currentOnEvent(IdCardEvent.PhotosAdd(listOf(it))) },
    )
    LaunchedEffect(state.openPhotoPicker) {
        if (state.openPhotoPicker) {
            openPhotoPicker()
            currentOnEvent(IdCardEvent.PhotoPickerOpened)
        }
    }

    val openScanner = rememberDocumentScanner(
        onPagesScan = { currentOnEvent(IdCardEvent.PhotosAdd(it)) },
        onUnavailable = { currentOnEvent(IdCardEvent.ScannerUnavailable) },
    )
    LaunchedEffect(state.openScanner) {
        if (state.openScanner) {
            openScanner(1)
            currentOnEvent(IdCardEvent.ScannerOpened)
        }
    }
}

/**
 * The ID card screen (PRD F8): a box for the front and one for the back, "Make bigger", a small
 * picture of the page, and "Make PDF". While the PDF is being made, the whole screen shows that
 * instead, with a Cancel button.
 * No logic here: it only shows [state] and sends [IdCardEvent]s.
 */
@Composable
fun IdCardScreen(
    state: IdCardUiState,
    onEvent: (IdCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackButton(state = state, onEvent = onEvent)
    if (state.isMakingPdf) {
        // One page: no "Page 1 of 2", which would count the sides.
        ProgressScreen(
            title = stringResource(R.string.making_pdf),
            current = 0,
            total = 0,
            onCancel = { onEvent(IdCardEvent.CancelClick) },
            modifier = modifier,
        )
    } else {
        CardScreen(state = state, onEvent = onEvent, modifier = modifier)
    }
    state.suggestedName?.let { suggestedName ->
        PdfNameDialog(
            suggestedName = suggestedName,
            onConfirm = { onEvent(IdCardEvent.NameConfirm(it)) },
            onDismiss = { onEvent(IdCardEvent.NameDismiss) },
        )
    }
    if (state.showScannerUnavailable) {
        ScannerUnavailableDialog(
            onPickFromGallery = { onEvent(IdCardEvent.PickFromGalleryClick) },
            onDismiss = { onEvent(IdCardEvent.ScannerUnavailableDismiss) },
        )
    }
    val cropSide = state.cropSide
    val cropPhoto = cropSide?.let(state::photoOf)
    if (cropSide != null && cropPhoto != null) {
        CropPageDialog(
            page = cropPhoto,
            title = stringResource(
                if (cropSide ==
                    CardSide.Front
                ) {
                    R.string.id_card_crop_front
                } else {
                    R.string.id_card_crop_back
                },
            ),
            onDone = { onEvent(IdCardEvent.CropDone(it)) },
            onCancel = { onEvent(IdCardEvent.CropDismiss) },
        )
    }
}

/**
 * The phone's Back button: Cancel while the PDF is being made, otherwise [IdCardEvent.BackClick],
 * which may first ask "Leave without making the PDF?".
 */
@Composable
private fun BackButton(
    state: IdCardUiState,
    onEvent: (IdCardEvent) -> Unit,
) {
    BackHandler(enabled = state.isMakingPdf) { onEvent(IdCardEvent.CancelClick) }
    BackHandler(enabled = !state.isMakingPdf) { onEvent(IdCardEvent.BackClick) }
    if (state.showLeaveQuestion) {
        LeaveQuestionDialog(
            onStay = { onEvent(IdCardEvent.LeaveDismiss) },
            onLeave = { onEvent(IdCardEvent.LeaveConfirm) },
        )
    }
}

/** The sides, the page and "Make PDF", with the top bar and the short notes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardScreen(
    state: IdCardUiState,
    onEvent: (IdCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    ShowNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            IdCardTopBar(
                onBackClick = { onEvent(IdCardEvent.BackClick) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            MakePdfBar(
                enabled = state.canMakePdf,
                onClick = { onEvent(IdCardEvent.MakePdfClick) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            // Scrolls between the bars, so nothing ends up hidden behind "Make PDF".
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // On tablets, keep the content a comfortable width instead of stretching it.
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.id_card_hint),
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyLarge,
                )
                SideBox(side = CardSide.Front, photo = state.front, onEvent = onEvent)
                SideBox(side = CardSide.Back, photo = state.back, onEvent = onEvent)
                if (state.front != null || state.back != null) {
                    PageSection(state = state, onEvent = onEvent)
                }
            }
        }
    }
}

/** "Make bigger" and the small picture of the page. */
@Composable
private fun PageSection(
    state: IdCardUiState,
    onEvent: (IdCardEvent) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        MakeBiggerRow(
            makeBigger = state.makeBigger,
            onChange = { onEvent(IdCardEvent.MakeBiggerChange(it)) },
        )
        Text(
            text = stringResource(R.string.id_card_page),
            modifier = Modifier
                .fillMaxWidth()
                .semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        PagePreview(front = state.front, back = state.back, makeBigger = state.makeBigger)
    }
}

/** The bar at the top: the back arrow and "ID card". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IdCardTopBar(
    onBackClick: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.tool_id_card),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

/** The big "Make PDF" button at the bottom. It can't be tapped until the front is there. */
@Composable
private fun MakePdfBar(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
                    ),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Button(
                onClick = onClick,
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                enabled = enabled,
            ) {
                ButtonContent(
                    label = stringResource(R.string.make_pdf),
                    icon = R.drawable.ic_picture_as_pdf,
                )
            }
        }
    }
}

/** The "permission needed" note and problem messages, one at a time, at the bottom. */
@Composable
private fun ShowNotes(
    state: IdCardUiState,
    snackbarHostState: SnackbarHostState,
    onEvent: (IdCardEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val permissionText = stringResource(R.string.storage_permission_needed)
    val settingsText = stringResource(R.string.settings)
    LaunchedEffect(state.showPermissionNeeded) {
        if (state.showPermissionNeeded) {
            val result = snackbarHostState.showLongNote(permissionText, action = settingsText)
            if (result == SnackbarResult.ActionPerformed) {
                currentOnEvent(IdCardEvent.AppSettingsClick)
            }
            currentOnEvent(IdCardEvent.NoteShown)
        }
    }
    val errorText = state.error?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showLongNote(errorText)
            currentOnEvent(IdCardEvent.ErrorShown)
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun IdCardScreenEmptyPreview() {
    PdfBanaoTheme {
        IdCardScreen(state = IdCardUiState(), onEvent = {})
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun IdCardScreenWithSidesPreview() {
    PdfBanaoTheme {
        IdCardScreen(
            state = IdCardUiState(
                // Previews can't load real photos, so the pictures show as empty boxes.
                front = PageSource("content://preview/front"),
                back = PageSource("content://preview/back"),
            ),
            onEvent = {},
        )
    }
}
