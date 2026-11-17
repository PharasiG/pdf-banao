package io.github.zav.pdfbanao.feature.tools.photos

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.model.PhotoQuality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle
import io.github.zav.pdfbanao.feature.tools.PageTile

// The parts of the PDF to photos screen: the pages, and the sheet with the photo quality.

/** What will happen (and "Use all pages"), then the pages as small pictures. */
@Composable
internal fun PhotoPageGrid(
    state: PdfToPhotosUiState,
    onEvent: (PdfToPhotosEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val document = state.document ?: return
    val layoutDirection = LocalLayoutDirection.current
    LazyVerticalGrid(
        // 3 columns on most phones, more on tablets.
        columns = GridCells.Adaptive(minSize = 104.dp),
        modifier = modifier,
        contentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection) + 16.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            end = contentPadding.calculateEndPadding(layoutDirection) + 16.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hint", span = { GridItemSpan(maxLineSpan) }) {
            Hint(state = state, onEvent = onEvent)
        }
        items((0 until state.pageCount).toList(), key = { it }) { index ->
            PageTile(
                thumbnail = PdfThumbnail(document.uri, document.sizeBytes, pageIndex = index),
                number = index + 1,
                canChoose = state.canChoose,
                isChosen = state.isChoosing && index in state.chosenPages,
                onClick = { onEvent(PdfToPhotosEvent.PageClick(index)) },
            )
        }
    }
}

/**
 * "All 12 pages become photos. Or tap only the pages you want." Once pages are tapped: "3 pages
 * chosen. Only these pages become photos." with "Use all pages" under it.
 */
@Composable
private fun Hint(
    state: PdfToPhotosUiState,
    onEvent: (PdfToPhotosEvent) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val count = state.pagesToMake.size
        val text = when {
            !state.canChoose -> stringResource(R.string.photos_hint_one_page)
            state.isChoosing -> pluralStringResource(R.plurals.photos_hint_chosen, count, count)
            else -> pluralStringResource(R.plurals.photos_hint_all, count, count)
        }
        Text(text = text, style = MaterialTheme.typography.bodyLarge)
        if (state.isChoosing) {
            OutlinedButton(
                onClick = { onEvent(PdfToPhotosEvent.AllPagesClick) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.photos_use_all_pages))
            }
        }
    }
}

/** "Options": the photo quality, normal or high (PRD F16). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun QualitySheet(
    state: PdfToPhotosUiState,
    onEvent: (PdfToPhotosEvent) -> Unit,
) {
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = { onEvent(PdfToPhotosEvent.OptionsDismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.photos_quality_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Column(Modifier.selectableGroup()) {
                PhotoQuality.entries.forEach { quality ->
                    QualityRow(
                        quality = quality,
                        isSelected = quality == state.quality,
                        onEvent = onEvent,
                    )
                }
            }
            Button(
                onClick = { onEvent(PdfToPhotosEvent.OptionsDismiss) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** A round button with the quality's name and, under it, what it is good for. */
@Composable
private fun QualityRow(
    quality: PhotoQuality,
    isSelected: Boolean,
    onEvent: (PdfToPhotosEvent) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = { onEvent(PdfToPhotosEvent.QualityChange(quality)) },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Next to the name's first line, also with a big font size and the line under it.
        val nameStyle = MaterialTheme.typography.titleMedium
        val firstLine = with(LocalDensity.current) { nameStyle.lineHeight.toDp() }
        Box(modifier = Modifier.heightIn(min = firstLine), contentAlignment = Alignment.Center) {
            RadioButton(selected = isSelected, onClick = null)
        }
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(text = stringResource(quality.labelRes), style = nameStyle)
            Text(
                text = stringResource(quality.hintRes),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private val PhotoQuality.labelRes: Int
    get() = when (this) {
        PhotoQuality.Normal -> R.string.photos_quality_normal
        PhotoQuality.High -> R.string.photos_quality_high
    }

private val PhotoQuality.hintRes: Int
    get() = when (this) {
        PhotoQuality.Normal -> R.string.photos_quality_normal_hint
        PhotoQuality.High -> R.string.photos_quality_high_hint
    }
