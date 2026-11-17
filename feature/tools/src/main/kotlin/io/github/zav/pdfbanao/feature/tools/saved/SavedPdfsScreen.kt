package io.github.zav.pdfbanao.feature.tools.saved

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.sharePdfsIntent
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.PdfDocumentRow
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import java.time.Instant
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the "PDFs saved" screen shows: the new PDFs a tool made. */
data class SavedPdfsUiState(
    /** The new PDFs still in My PDFs, in the order they were made. */
    val documents: List<PdfDocumentInfo> = emptyList(),
)

/** Everything the user can do on the "PDFs saved" screen. [SavedPdfsRoute] does them all. */
sealed interface SavedPdfsEvent {
    data object ShareAllClick : SavedPdfsEvent

    /** "Done", or Back: to Home. */
    data object DoneClick : SavedPdfsEvent

    /** A tap on a PDF: it opens in the viewer. */
    data class PdfClick(
        val document: PdfDocumentInfo,
    ) : SavedPdfsEvent
}

/** Reads the new PDFs [documentIds] from My PDFs (decision 023). */
@HiltViewModel(assistedFactory = SavedPdfsViewModel.Factory::class)
class SavedPdfsViewModel @AssistedInject constructor(
    @Assisted documentIds: List<Long>,
    documents: DocumentRepository,
) : ViewModel() {
    val state: StateFlow<SavedPdfsUiState> = documents.observeAll()
        .map { all ->
            val byId = all.associateBy { it.id }
            SavedPdfsUiState(documentIds.mapNotNull(byId::get))
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_DELAY_MS), SavedPdfsUiState())

    @AssistedFactory
    interface Factory {
        fun create(documentIds: List<Long>): SavedPdfsViewModel
    }

    private companion object {
        const val STOP_DELAY_MS = 5_000L
    }
}

/**
 * The "PDFs saved" screen with its ViewModel, for a tool that made several PDFs. Share all hands
 * them to Android's share menu.
 *
 * @param onPdfOpen opens a PDF (address, name) in the viewer.
 * @param onDone goes back to Home.
 */
@Composable
fun SavedPdfsRoute(
    documentIds: List<Long>,
    onPdfOpen: (uri: String, name: String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavedPdfsViewModel =
        hiltViewModel<SavedPdfsViewModel, SavedPdfsViewModel.Factory> { it.create(documentIds) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shareTitle = stringResource(R.string.share_pdfs_title)
    BackHandler(onBack = onDone)
    SavedPdfsScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                SavedPdfsEvent.ShareAllClick -> try {
                    context.startActivity(
                        sharePdfsIntent(
                            state.documents.map {
                                it.uri
                            },
                            shareTitle,
                        ),
                    )
                } catch (_: ActivityNotFoundException) {
                    // Android's share menu is always there; nothing else to try.
                }

                SavedPdfsEvent.DoneClick -> onDone()

                is SavedPdfsEvent.PdfClick -> onPdfOpen(event.document.uri, event.document.name)
            }
        },
        modifier = modifier,
    )
}

/**
 * The end of a tool that made several PDFs (decision 023), like the Done screen (PRD F6): a big
 * tick, "Your 5 PDFs are saved", where they are, big Share all and Done buttons, then the PDFs (a
 * tap opens one). No logic here: it only shows [state] and sends [SavedPdfsEvent]s.
 */
@Composable
fun SavedPdfsScreen(
    state: SavedPdfsUiState,
    onEvent: (SavedPdfsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item(key = "top") { Top(count = state.documents.size, onEvent = onEvent) }
            items(state.documents, key = { it.id }) { document ->
                PdfDocumentRow(
                    document = document,
                    onClick = { onEvent(SavedPdfsEvent.PdfClick(document)) },
                    modifier = Modifier.widthIn(max = 640.dp),
                )
                HorizontalDivider(modifier = Modifier.widthIn(max = 640.dp))
            }
        }
    }
}

@Composable
private fun Top(
    count: Int,
    onEvent: (SavedPdfsEvent) -> Unit,
) {
    Column(
        modifier = Modifier
            .widthIn(max = 640.dp)
            .fillMaxWidth()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            modifier = Modifier.size(96.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = pluralStringResource(R.plurals.saved_pdfs_title, count, count),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.saved_pdfs_saved_in),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Button(
            onClick = { onEvent(SavedPdfsEvent.ShareAllClick) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Icon(painter = painterResource(R.drawable.ic_share), contentDescription = null)
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text(stringResource(R.string.share_all), style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton(
            onClick = { onEvent(SavedPdfsEvent.DoneClick) },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
        ) {
            Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun SavedPdfsPreview() {
    PdfBanaoTheme {
        SavedPdfsScreen(
            state = SavedPdfsUiState(
                documents = List(3) {
                    PdfDocumentInfo(
                        id = it.toLong(),
                        uri = "content://preview/$it",
                        name = "Bills_page_${it + 1}.pdf",
                        sizeBytes = 120_000,
                        pageCount = 1,
                        createdAt = Instant.parse("2026-11-15T10:30:00Z"),
                        isLocked = false,
                    )
                },
            ),
            onEvent = {},
        )
    }
}
