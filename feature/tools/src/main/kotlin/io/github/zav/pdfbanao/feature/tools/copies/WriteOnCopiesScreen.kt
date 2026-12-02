package io.github.zav.pdfbanao.feature.tools.copies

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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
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
 * The Write on copies screen with its ViewModel, for the PDF [documentId] in My PDFs.
 *
 * @param onPdfsSave opens the Done screen for the new PDF (by its id in My PDFs).
 */
@Composable
fun WriteOnCopiesRoute(
    documentId: Long,
    onBack: () -> Unit,
    onPdfsSave: (documentIds: List<Long>) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WriteOnCopiesViewModel =
        hiltViewModel<WriteOnCopiesViewModel, WriteOnCopiesViewModel.Factory> {
            it.create(documentId)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val job by viewModel.job.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close the screen below.
    val goBack = dropUnlessResumed(block = onBack)
    val currentGoBack by rememberUpdatedState(goBack)
    // The PDF was deleted outside the app: there is nothing to write on.
    LaunchedEffect(state.isGone) { if (state.isGone) currentGoBack() }
    val snackbarHostState = remember { SnackbarHostState() }
    ToolJobEffects(
        job = job,
        onJobEvent = { viewModel.onEvent(WriteOnCopiesEvent.Job(it)) },
        onPdfsSave = onPdfsSave,
        snackbarHostState = snackbarHostState,
    )
    WriteOnCopiesScreen(
        state = state,
        job = job,
        snackbarHostState = snackbarHostState,
        onEvent = { event ->
            if (event == WriteOnCopiesEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Write on copies (task 5b.8): what to write, "Add today's date", and page 1 with the words
 * across it, as every page will be. The big button: "Write on every page". No logic here: it only
 * shows [state] and [job] and sends [WriteOnCopiesEvent]s.
 */
@Composable
fun WriteOnCopiesScreen(
    state: WriteOnCopiesUiState,
    job: ToolJobState,
    snackbarHostState: SnackbarHostState,
    onEvent: (WriteOnCopiesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ToolScreen(
        title = stringResource(R.string.tool_write_on_copies),
        startLabel = stringResource(R.string.copies_start),
        canStart = state.canStart,
        job = job,
        workingTitle = stringResource(R.string.copies_working),
        onBack = { onEvent(WriteOnCopiesEvent.BackClick) },
        onStart = { onEvent(WriteOnCopiesEvent.StartClick) },
        onJobEvent = { onEvent(WriteOnCopiesEvent.Job(it)) },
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
                text = stringResource(R.string.copies_hint),
                style = MaterialTheme.typography.bodyLarge,
            )
            OutlinedTextField(
                value = state.text,
                onValueChange = { onEvent(WriteOnCopiesEvent.TextChange(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.copies_text_label)) },
                placeholder = { Text(stringResource(R.string.copies_text_example)) },
                maxLines = 2,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
            )
            AddDateRow(state = state, onEvent = onEvent)
            state.document?.let { PageWithWords(document = it, words = state.words) }
        }
    }
}

/** "Add today's date (02-12-2026)", a switch; the whole row is the switch. */
@Composable
private fun AddDateRow(
    state: WriteOnCopiesUiState,
    onEvent: (WriteOnCopiesEvent) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(
                value = state.addDate,
                role = Role.Switch,
                onValueChange = { onEvent(WriteOnCopiesEvent.AddDateChange(it)) },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.copies_add_date, state.today),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Spacer(Modifier.width(16.dp))
        Switch(checked = state.addDate, onCheckedChange = null)
    }
}

/**
 * Page 1 with the words slanted across it, see-through, as every page will be. The words are
 * drawn here by the screen; the PDF gets the same words, slant and see-through (decision 039).
 */
@Composable
private fun PageWithWords(
    document: PdfDocumentInfo,
    words: String,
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
    val description = stringResource(R.string.copies_preview)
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
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit,
            )
            if (words.isNotBlank()) {
                // The same size whatever the phone's font size: it shows the page, not text to read.
                val textSize = with(LocalDensity.current) { (pageWidth * WORDS_SIZE_SHARE).toSp() }
                Text(
                    text = words,
                    modifier = Modifier
                        .width(pageWidth * WORDS_WIDTH_SHARE)
                        .rotate(-SLANT_DEGREES)
                        .alpha(OPACITY),
                    color = INK,
                    fontSize = textSize,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                )
            }
        }
    }
}

/** Like the PDF's words (`CopyMarkDrawing`): dark grey, slanted 30°, 45% strong. */
private val INK = Color(0xFF262626)
private const val SLANT_DEGREES = 30f
private const val OPACITY = 0.45f
private const val WORDS_SIZE_SHARE = 0.075f
private const val WORDS_WIDTH_SHARE = 0.85f
private const val A4_RATIO = 0.707f
private val PREVIEW_HEIGHT = 260.dp

@PreviewLightDarkHindiBigFont
@Composable
private fun WriteOnCopiesPreview() {
    PdfBanaoTheme {
        WriteOnCopiesScreen(
            state = WriteOnCopiesUiState(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/1",
                    name = "Aadhaar.pdf",
                    sizeBytes = 245_000,
                    pageCount = 1,
                    createdAt = Instant.parse("2026-12-02T10:30:00Z"),
                    isLocked = false,
                ),
                text = "For SBI KYC only",
                today = "02-12-2026",
            ),
            job = ToolJobState(),
            snackbarHostState = remember { SnackbarHostState() },
            onEvent = {},
        )
    }
}
