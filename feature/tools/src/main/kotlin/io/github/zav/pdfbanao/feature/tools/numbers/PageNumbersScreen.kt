package io.github.zav.pdfbanao.feature.tools.numbers

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import io.github.zav.pdfbanao.core.model.PageNumberPlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import io.github.zav.pdfbanao.feature.tools.ToolJobEffects
import io.github.zav.pdfbanao.feature.tools.ToolJobState
import io.github.zav.pdfbanao.feature.tools.ToolScreen
import java.time.Instant

/**
 * The Add page numbers screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfsSave opens the Done screen for the new PDF (by its id in My PDFs).
 */
@Composable
fun PageNumbersRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PageNumbersViewModel =
        hiltViewModel<PageNumbersViewModel, PageNumbersViewModel.Factory> { it.create(documentId) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to number.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(PageNumbersEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    PageNumbersScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == PageNumbersEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Add page numbers (task 5b.9): page 1 with its "1" where it will go, and "Where?": bottom middle
 * or bottom right. The big button: "Add page numbers". No logic here: it only shows [state] and
 * [job] and sends [PageNumbersEvent]s.
 */
@Composable
fun PageNumbersScreen(
    state: PageNumbersUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (PageNumbersEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_page_numbers),
        startLabel = stringResource(R.string.tool_page_numbers),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.numbers_working),
        onBack = { onEvent(PageNumbersEvent.BackClick) },
        onStart = { onEvent(PageNumbersEvent.StartClick) },
        onJobEvent = { onEvent(PageNumbersEvent.Job(it)) },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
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
            Text(
                text = stringResource(R.string.numbers_hint),
                style = MaterialTheme.typography.bodyLarge,
            )
            state.document?.let { PageWithNumber(document = it, place = state.place) }
            PlaceChoices(selected = state.place, onEvent = onEvent)
        }
    }
}

/** "Where?": Bottom middle, Bottom right; one big row each. */
@Composable
private fun PlaceChoices(
    selected: PageNumberPlace,
    onEvent: (PageNumbersEvent) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.numbers_where),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        Column(Modifier.selectableGroup()) {
            PageNumberPlace.entries.forEach { place ->
                val isSelected = place == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onEvent(PageNumbersEvent.PlaceChange(place)) },
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The whole row is the button; the circle only shows the choice.
                    RadioButton(selected = isSelected, onClick = null)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = stringResource(
                            when (place) {
                                PageNumberPlace.BottomMiddle -> R.string.numbers_bottom_middle
                                PageNumberPlace.BottomRight -> R.string.numbers_bottom_right
                            },
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }
    }
}

/** Page 1 with its "1" where the PDF will have it (the screen draws it like the PDF does). */
@Composable
private fun PageWithNumber(
    document: PdfDocumentInfo,
    place: PageNumberPlace,
) {
    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(
        model = remember(document.uri, document.sizeBytes) {
            ImageRequest.Builder(
                context,
            ).data(PdfThumbnail(document.uri, document.sizeBytes)).build()
        },
    )
    val painterState by painter.state.collectAsState()
    val drawn = (painterState as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
    val ratio = if (drawn != null && drawn.height > 0f) drawn.width / drawn.height else A4_RATIO
    val description = stringResource(R.string.numbers_preview)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(PREVIEW_HEIGHT)
            // One description for the whole picture: the words on it are part of the page.
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        val pageWidth = minOf(maxWidth, maxHeight * ratio)
        val pageHeight = pageWidth / ratio
        Box(
            modifier = Modifier
                .size(pageWidth, pageHeight)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            val margin = pageHeight * MARGIN_SHARE
            // The same size whatever the phone's font size: it shows the page, not text to read.
            val size = with(LocalDensity.current) { (pageHeight * NUMBER_SIZE_SHARE).toSp() }
            Text(
                text = "1",
                modifier = Modifier
                    .align(
                        when (place) {
                            PageNumberPlace.BottomMiddle -> Alignment.BottomCenter
                            PageNumberPlace.BottomRight -> Alignment.BottomEnd
                        },
                    )
                    .padding(
                        bottom = margin,
                        end = if (place == PageNumberPlace.BottomRight) margin else 0.dp,
                    ),
                color = Color.Black,
                fontSize = size,
            )
        }
    }
}

/** Bigger than on the PDF (1.3% of the page), so the number can be seen on this small picture. */
private const val NUMBER_SIZE_SHARE = 0.03f
private const val MARGIN_SHARE = 0.035f
private const val A4_RATIO = 0.707f
private val PREVIEW_HEIGHT = 260.dp

@PreviewLightDarkHindiBigFont
@Composable
private fun PageNumbersPreview() {
    PdfBanaoTheme {
        PageNumbersScreen(
            state = PageNumbersUiState(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/1",
                    name = "Report.pdf",
                    sizeBytes = 245_000,
                    pageCount = 12,
                    createdAt = Instant.parse("2026-12-02T10:30:00Z"),
                    isLocked = false,
                ),
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
