package io.github.zav.pdfbanao.feature.tools.takeout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle
import io.github.zav.pdfbanao.feature.tools.PageTile

// The parts of the Take out pages screen: the pages, and the sheet with the ways.

/** What will happen, then the pages as small pictures, three or more in a row. */
@Composable
internal fun PageGrid(
    state: TakeOutUiState,
    onEvent: (TakeOutEvent) -> Unit,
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
            Text(text = hint(state), style = MaterialTheme.typography.bodyLarge)
        }
        val canChoose = state.way == TakeOutWay.ChosenPages
        items((0 until state.pageCount).toList(), key = { it }) { index ->
            PageTile(
                thumbnail = PdfThumbnail(document.uri, document.sizeBytes, pageIndex = index),
                number = index + 1,
                canChoose = canChoose,
                isChosen = canChoose && index in state.chosenPages,
                onClick = { onEvent(TakeOutEvent.PageClick(index)) },
            )
        }
    }
}

/** "Tap the pages you want in the new PDF.", or what the chosen way will make. */
@Composable
private fun hint(state: TakeOutUiState): String = when (state.way) {
    TakeOutWay.ChosenPages -> stringResource(R.string.take_out_hint_chosen)

    TakeOutWay.EachPage ->
        pluralStringResource(R.plurals.take_out_hint_each, state.pageCount, state.pageCount)

    TakeOutWay.EveryFew ->
        pluralStringResource(R.plurals.take_out_hint_every, state.pagesEach, state.pagesEach)
}

/** "Options": the three ways, and for "every few pages" how many pages each. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WaysSheet(
    state: TakeOutUiState,
    onEvent: (TakeOutEvent) -> Unit,
) {
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = { onEvent(TakeOutEvent.OptionsDismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.take_out_ways_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            Column(Modifier.selectableGroup()) {
                state.ways.forEach { way ->
                    WayRow(way = way, isSelected = way == state.way, onEvent = onEvent)
                    if (way == TakeOutWay.EveryFew && state.way == TakeOutWay.EveryFew) {
                        PagesEachStepper(state = state, onEvent = onEvent)
                    }
                }
            }
            Button(
                onClick = { onEvent(TakeOutEvent.OptionsDismiss) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun WayRow(
    way: TakeOutWay,
    isSelected: Boolean,
    onEvent: (TakeOutEvent) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = { onEvent(TakeOutEvent.WayChange(way)) },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Text(
            text = stringResource(way.labelRes),
            modifier = Modifier.padding(start = 16.dp),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

private val TakeOutWay.labelRes: Int
    get() = when (this) {
        TakeOutWay.ChosenPages -> R.string.take_out_way_chosen
        TakeOutWay.EachPage -> R.string.take_out_way_each
        TakeOutWay.EveryFew -> R.string.take_out_way_every
    }

/** "Pages in each PDF: − 2 +". */
@Composable
private fun PagesEachStepper(
    state: TakeOutUiState,
    onEvent: (TakeOutEvent) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.take_out_pages_each),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        val pagesEach = state.pagesEach
        FilledTonalIconButton(
            onClick = { onEvent(TakeOutEvent.PagesEachChange(pagesEach - 1)) },
            enabled = pagesEach > DEFAULT_PAGES_EACH,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_remove),
                contentDescription = stringResource(R.string.take_out_fewer_pages),
            )
        }
        Text(text = pagesEach.toString(), style = MaterialTheme.typography.titleLarge)
        FilledTonalIconButton(
            onClick = { onEvent(TakeOutEvent.PagesEachChange(pagesEach + 1)) },
            enabled = pagesEach < state.mostPagesEach,
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = stringResource(R.string.take_out_more_pages),
            )
        }
    }
}
