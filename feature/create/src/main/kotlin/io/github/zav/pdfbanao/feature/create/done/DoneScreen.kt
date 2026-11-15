package io.github.zav.pdfbanao.feature.create.done

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.PDF_MIME_TYPE
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.data.printPdf
import io.github.zav.pdfbanao.core.data.sharePdfIntent
import io.github.zav.pdfbanao.core.data.sharePdfWithAppIntent
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant

/**
 * Connects [DoneScreen] to its [DoneViewModel], and hands the PDF on: to the app's viewer, and to
 * other apps (WhatsApp, Android's share menu, the "save to" screen and the print screen).
 *
 * @param documentId the saved PDF's id in My PDFs, from the navigation route.
 * @param madeSmaller for a PDF made smaller (PRD F11), from the navigation route; otherwise null.
 * @param onMakeAnother goes back to Home.
 * @param onPdfOpen opens the PDF at this address, with this name, in the app's viewer.
 */
@Composable
fun DoneRoute(
    documentId: Long,
    madeSmaller: MadeSmaller?,
    onMakeAnother: () -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DoneViewModel =
        hiltViewModel<DoneViewModel, DoneViewModel.Factory> { factory ->
            factory.create(documentId, madeSmaller)
        },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ignores a second quick tap, which would otherwise also close Home.
    val goHome = dropUnlessResumed(block = onMakeAnother)
    LaunchedEffect(state.isGone) {
        if (state.isGone) goHome()
    }
    val saveTo = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(PDF_MIME_TYPE),
    ) { uri ->
        if (uri != null) viewModel.onEvent(DoneEvent.SaveAsPick(uri.toString()))
    }
    val shareTitle = stringResource(R.string.share_pdf_title)
    DoneScreen(
        state = state,
        onEvent = { event ->
            val document = state.document
            when (event) {
                DoneEvent.MakeAnotherClick -> goHome()

                DoneEvent.SaveAsClick -> document?.let { saveTo.launch(it.name) }

                DoneEvent.OpenClick -> document?.let { onPdfOpen(it.uri, it.name) }

                is DoneEvent.WhatsAppClick, DoneEvent.ShareClick, DoneEvent.PrintClick ->
                    document?.let { context.handOver(event, it, shareTitle) }

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/** Gives the PDF to another app, as [event] asks. */
private fun Context.handOver(
    event: DoneEvent,
    document: PdfDocumentInfo,
    shareTitle: String,
) {
    val share = sharePdfIntent(document.uri, shareTitle)
    when (event) {
        is DoneEvent.WhatsAppClick -> {
            // WhatsApp was removed in the meantime: Android's share menu instead.
            if (!tryToStart(sharePdfWithAppIntent(document.uri, event.app.packageName))) {
                tryToStart(share)
            }
        }

        DoneEvent.ShareClick -> tryToStart(share)

        // The print screen opens on top of this Activity. It can't print a locked PDF.
        DoneEvent.PrintClick -> if (!document.isLocked) {
            printPdf(this, document.uri, document.name, document.pageCount)
        }

        else -> Unit
    }
}

/** Starts another app. False if the phone has no app for it. */
private fun Context.tryToStart(intent: Intent): Boolean = try {
    startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    false
}

/**
 * The Done screen (PRD F6): a big tick, the PDF's name, pages and size, and what to do with it
 * next. No logic here: it only shows [state] and sends [DoneEvent]s.
 */
@Composable
fun DoneScreen(
    state: DoneUiState,
    onEvent: (DoneEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    ShowDoneNotes(
        note = state.note,
        error = state.error,
        snackbarHostState = snackbarHostState,
        onEvent = onEvent,
    )
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        // Centred when it fits; scrolls when it doesn't (big font size, phone turned sideways).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            val document = state.document ?: return@Box
            Column(
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SavedPdfSummary(document = document, madeSmaller = state.madeSmaller)
                DoneActions(
                    whatsAppApps = state.whatsAppApps,
                    isSavingCopy = state.isSavingCopy,
                    onEvent = onEvent,
                    // Android's print screen can't print a PDF locked with a password: it
                    // closes the app instead (decision 026).
                    canPrint = !document.isLocked,
                )
            }
        }
    }
}

/**
 * The big tick, "Your PDF is saved", the name, "12 pages · 2.4 MB" and the folder. For a PDF made
 * smaller, also "Before: 4.2 MB → After: 380 KB", and the note if its text became pictures.
 * The tick is decoration: the heading says the same.
 */
@Composable
private fun SavedPdfSummary(
    document: PdfDocumentInfo,
    madeSmaller: MadeSmaller?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.done_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = document.name,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = pluralStringResource(
                R.plurals.done_pages_and_size,
                document.pageCount,
                document.pageCount,
                formatFileSize(document.sizeBytes),
            ),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        if (madeSmaller != null) {
            Text(
                text = stringResource(
                    R.string.smaller_before_after,
                    formatFileSize(madeSmaller.sizeBeforeBytes),
                    formatFileSize(document.sizeBytes),
                ),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
            )
            if (madeSmaller.textBecamePictures) {
                Text(
                    text = stringResource(R.string.smaller_text_note),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Text(
            text = stringResource(R.string.done_saved_in),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun DoneMadeSmallerPreview() {
    PdfBanaoTheme {
        DoneScreen(
            state = DoneUiState(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/pdf",
                    name = "Bills_small.pdf",
                    sizeBytes = 380_000,
                    pageCount = 12,
                    createdAt = Instant.EPOCH,
                    isLocked = false,
                ),
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
                madeSmaller = MadeSmaller(sizeBeforeBytes = 4_200_000, textBecamePictures = true),
            ),
            onEvent = {},
        )
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun DoneScreenPreview() {
    PdfBanaoTheme {
        DoneScreen(
            state = DoneUiState(
                document = PdfDocumentInfo(
                    id = 1,
                    uri = "content://preview/pdf",
                    name = "PDF_Banao_16-Oct-2026_14-30.pdf",
                    sizeBytes = 2_400_000,
                    pageCount = 12,
                    createdAt = Instant.EPOCH,
                    isLocked = false,
                ),
                whatsAppApps = listOf(WhatsAppApp.WhatsApp),
            ),
            onEvent = {},
        )
    }
}
