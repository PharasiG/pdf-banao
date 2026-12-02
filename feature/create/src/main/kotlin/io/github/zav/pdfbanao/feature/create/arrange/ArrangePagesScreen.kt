package io.github.zav.pdfbanao.feature.create.arrange

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfNameDialog
import io.github.zav.pdfbanao.core.ui.component.ProgressScreen
import io.github.zav.pdfbanao.core.ui.photo.CropPageDialog
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/**
 * Connects [ArrangePagesScreen] to its [ArrangePagesViewModel]. It also opens what needs the
 * Activity: the photo picker for "Add more", Android's permission question (Android 8 and 9), the
 * phone's Settings, and the Done screen.
 *
 * @param photoUris the picked photos' addresses, from the navigation route.
 * @param fromPhotoPicker true if the user picked [photoUris] in the photo picker (not scanned or
 *   shared).
 * @param onBack goes back to the screen before (Home).
 * @param onPdfSave opens the Done screen for the PDF that was just saved (its id in My PDFs).
 */
@Composable
fun ArrangePagesRoute(
    photoUris: List<String>,
    fromPhotoPicker: Boolean,
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ArrangePagesViewModel =
        hiltViewModel<ArrangePagesViewModel, ArrangePagesViewModel.Factory> { factory ->
            factory.create(photoUris, fromPhotoPicker)
        },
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
        viewModel.onEvent(ArrangePagesEvent.StoragePermissionResult(isGranted))
    }
    LaunchedEffect(state.permissionToAsk) {
        state.permissionToAsk?.let { permission ->
            permissionRequest.launch(permission)
            viewModel.onEvent(ArrangePagesEvent.StoragePermissionAsked)
        }
    }

    LaunchedEffect(state.leave) {
        if (state.leave) goBack()
    }

    val currentOnPdfSave by rememberUpdatedState(onPdfSave)
    LaunchedEffect(state.savedPdf) {
        state.savedPdf?.let { savedPdf ->
            currentOnPdfSave(savedPdf.id)
            viewModel.onEvent(ArrangePagesEvent.DoneScreenOpen)
        }
    }

    ArrangePagesScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                ArrangePagesEvent.AppSettingsClick -> context.openAppSettings()
                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * Opens the photo pickers and the camera scanner when [state] asks for them, and sends their
 * results back as events.
 */
@Composable
private fun OpenPickers(
    state: ArrangePagesUiState,
    onEvent: (ArrangePagesEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val openPhotoPicker = rememberPhotoPicker(
        maxItems = state.photoPickerLimit ?: MAX_PHOTOS,
        onPhotosPick = { currentOnEvent(ArrangePagesEvent.PhotosAdd(it, fromPhotoPicker = true)) },
    )
    LaunchedEffect(state.photoPickerLimit) {
        if (state.photoPickerLimit != null) {
            openPhotoPicker()
            currentOnEvent(ArrangePagesEvent.PhotoPickerOpened)
        }
    }

    val openScanner = rememberDocumentScanner(
        onPagesScan = { currentOnEvent(ArrangePagesEvent.PhotosAdd(it)) },
        onUnavailable = { currentOnEvent(ArrangePagesEvent.ScannerUnavailable) },
    )
    LaunchedEffect(state.scannerPageLimit) {
        state.scannerPageLimit?.let { limit ->
            openScanner(limit)
            currentOnEvent(ArrangePagesEvent.ScannerOpened)
        }
    }

    val openReplacePicker = rememberSinglePhotoPicker(
        onPhotoPick = { currentOnEvent(ArrangePagesEvent.PhotoReplace(it)) },
    )
    LaunchedEffect(state.openReplacePicker) {
        if (state.openReplacePicker) {
            openReplacePicker()
            currentOnEvent(ArrangePagesEvent.ReplacePickerOpened)
        }
    }
}

/**
 * The Arrange pages screen (PRD F3): the pages as a grid, "Add more" and "Make PDF" at the bottom.
 * Tapping a page opens its options. While the PDF is being made, the whole screen shows its
 * progress instead ("Page 7 of 30") with a Cancel button.
 * No logic here: it only shows [state] and sends [ArrangePagesEvent]s.
 */
@Composable
fun ArrangePagesScreen(
    state: ArrangePagesUiState,
    onEvent: (ArrangePagesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackButton(state = state, onEvent = onEvent)
    if (state.isMakingPdf) {
        ProgressScreen(
            title = stringResource(R.string.making_pdf),
            current = state.progress?.current ?: 0,
            total = state.progress?.total ?: 0,
            onCancel = { onEvent(ArrangePagesEvent.CancelClick) },
            modifier = modifier,
            detail = state.options.targetSizeBytes?.let { target ->
                val attempt = state.progress?.attempt ?: 1
                val limit = formatFileSize(target)
                if (attempt > 1) {
                    stringResource(R.string.making_pdf_fit_try, limit, attempt)
                } else {
                    stringResource(R.string.making_pdf_fit, limit)
                }
            },
        )
    } else if (state.isOrderingPhotos) {
        OrderingPhotos(modifier = modifier)
    } else {
        PagesScreen(state = state, onEvent = onEvent, modifier = modifier)
    }
    state.suggestedName?.let { suggestedName ->
        PdfNameDialog(
            suggestedName = suggestedName,
            onConfirm = { onEvent(ArrangePagesEvent.NameConfirm(it)) },
            onDismiss = { onEvent(ArrangePagesEvent.NameDismiss) },
        )
    }
    PageOptions(state = state, onEvent = onEvent)
    if (state.showScannerUnavailable) {
        ScannerUnavailableDialog(
            onPickFromGallery = { onEvent(ArrangePagesEvent.AddFromGalleryClick) },
            onDismiss = { onEvent(ArrangePagesEvent.ScannerUnavailableDismiss) },
        )
    }
    if (state.showOptions) {
        PdfOptionsSheet(
            options = state.options,
            estimatedBytes = state.estimatedBytes,
            isEstimating = state.isEstimating,
            onOptionsChange = { onEvent(ArrangePagesEvent.OptionsChange(it)) },
            onDismiss = { onEvent(ArrangePagesEvent.OptionsDismiss) },
        )
    }
    val cropIndex = state.pages.indexOfFirst { it.key == state.cropPageKey }
    if (cropIndex >= 0) {
        CropPageDialog(
            page = state.pages[cropIndex].source,
            title = stringResource(R.string.crop_page_title, cropIndex + 1),
            onDone = { onEvent(ArrangePagesEvent.CropDone(it)) },
            onCancel = { onEvent(ArrangePagesEvent.CropDismiss) },
        )
    }
}

/**
 * The phone's Back button: Cancel while the PDF is being made, otherwise [ArrangePagesEvent.BackClick],
 * which may first ask "Leave without making the PDF?".
 */
@Composable
private fun BackButton(
    state: ArrangePagesUiState,
    onEvent: (ArrangePagesEvent) -> Unit,
) {
    BackHandler(enabled = state.isMakingPdf) { onEvent(ArrangePagesEvent.CancelClick) }
    BackHandler(enabled = !state.isMakingPdf) { onEvent(ArrangePagesEvent.BackClick) }
    if (state.showLeaveQuestion) {
        LeaveQuestionDialog(
            onStay = { onEvent(ArrangePagesEvent.LeaveDismiss) },
            onLeave = { onEvent(ArrangePagesEvent.LeaveConfirm) },
        )
    }
}

/** The open page's options sheet, if a page is open. */
@Composable
private fun PageOptions(
    state: ArrangePagesUiState,
    onEvent: (ArrangePagesEvent) -> Unit,
) {
    val index = state.pages.indexOfFirst { it.key == state.openPageKey }
    if (index < 0) return
    val page = state.pages[index]
    PageOptionsSheet(
        pageNumber = index + 1,
        pageCount = state.pages.size,
        filter = page.source.filter,
        onEvent = { option ->
            val event = when (option) {
                PageOption.TurnRight -> ArrangePagesEvent.TurnRight(page.key)
                PageOption.Crop -> ArrangePagesEvent.CropClick(page.key)
                is PageOption.Filter -> ArrangePagesEvent.FilterChange(page.key, option.filter)
                is PageOption.FilterForAll -> ArrangePagesEvent.FilterForAll(option.filter)
                PageOption.Replace -> ArrangePagesEvent.ReplaceClick(page.key)
                PageOption.Delete -> ArrangePagesEvent.DeletePage(page.key)
            }
            onEvent(event)
        },
        onMoveTo = { number ->
            onEvent(ArrangePagesEvent.MovePage(page.key, state.pages[number - 1].key))
        },
        onDismiss = { onEvent(ArrangePagesEvent.PageOptionsDismiss) },
    )
}

/** The pages with the top bar, the bottom bar and the short notes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PagesScreen(
    state: ArrangePagesUiState,
    onEvent: (ArrangePagesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    ShowNotes(state = state, snackbarHostState = snackbarHostState, onEvent = onEvent)
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            PagesTopBar(
                pageCount = state.pages.size,
                onBackClick = { onEvent(ArrangePagesEvent.BackClick) },
                onOptionsClick = { onEvent(ArrangePagesEvent.OptionsClick) },
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            PagesBottomBar(
                canMakePdf = state.pages.isNotEmpty(),
                showAddMoreChoice = state.showAddMoreChoice,
                onAddMoreEvent = onEvent,
                onMakePdfClick = { onEvent(ArrangePagesEvent.MakePdfClick) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (state.pages.isEmpty()) {
            NoPages(modifier = Modifier.padding(innerPadding))
        } else {
            PageGrid(
                pages = state.pages,
                onEvent = onEvent,
                innerPadding = innerPadding,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** The bar at the top: the back arrow, how many pages there are, and "Options". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PagesTopBar(
    pageCount: Int,
    onBackClick: () -> Unit,
    onOptionsClick: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {
            Text(
                text = pluralStringResource(R.plurals.arrange_pages_title, pageCount, pageCount),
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
        actions = {
            TextButton(onClick = onOptionsClick, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(painter = painterResource(R.drawable.ic_tune), contentDescription = null)
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                Text(stringResource(R.string.options))
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

/**
 * "Putting your photos in order…" with a spinning circle, for the moment it takes to sort photos
 * from Android's file picker by when they were taken (question 11).
 */
@Composable
private fun OrderingPhotos(modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Text(
                    text = stringResource(R.string.arrange_ordering_photos),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Shown when the user deleted every page. */
@Composable
private fun NoPages(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.arrange_no_pages),
            modifier = Modifier.widthIn(max = 480.dp),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun ArrangePagesScreenPreview() {
    PdfBanaoTheme {
        ArrangePagesScreen(
            state = ArrangePagesUiState(
                // Previews can't load real photos, so the pictures show as empty boxes.
                pages = List(5) {
                    PageItem(key = it.toLong(), PageSource("content://preview/$it"))
                },
            ),
            onEvent = {},
        )
    }
}

@Preview(name = "Making the PDF", showBackground = true)
@Composable
private fun ArrangePagesScreenMakingPdfPreview() {
    PdfBanaoTheme {
        ArrangePagesScreen(
            state = ArrangePagesUiState(
                pages = List(30) {
                    PageItem(key = it.toLong(), PageSource("content://preview/$it"))
                },
                isMakingPdf = true,
                progress = JobProgress(current = 7, total = 30),
            ),
            onEvent = {},
        )
    }
}
