package io.github.zav.pdfbanao.feature.tools.smaller

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.formatFileSize
import io.github.zav.pdfbanao.core.ui.text.pagesAndSize
import io.github.zav.pdfbanao.feature.tools.PickedPdf

// The parts of the Make PDF smaller screen: the picked PDF and the choices.

/** The picked PDF, then the choices: the three levels, then the size limits. */
@Composable
internal fun SmallerChoices(
    state: MakeSmallerUiState,
    onEvent: (MakeSmallerEvent) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val document = state.document ?: return
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(contentPadding)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            // Not wider than a phone, on tablets.
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PickedPdf(document = document)
            // One choice in all: the levels and the sizes are one group for TalkBack too.
            Column(Modifier.selectableGroup()) {
                Heading(stringResource(R.string.smaller_how_much))
                LEVELS.forEach { option ->
                    OptionRow(state = state, option = option, onEvent = onEvent)
                }
                Heading(
                    text = stringResource(R.string.smaller_under_size),
                    modifier = Modifier.padding(top = 16.dp),
                )
                Text(
                    text = stringResource(R.string.smaller_under_size_hint),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
                SIZES.forEach { option ->
                    OptionRow(state = state, option = option, onEvent = onEvent)
                    if (option == SmallerOption.OtherSize && state.option == option) {
                        OtherSizeBox(state = state, onEvent = onEvent)
                    }
                    if (option == state.option && state.isAlreadyUnder) AlreadyUnderNote(state)
                }
            }
        }
    }
}

private val LEVELS = listOf(SmallerOption.Less, SmallerOption.Medium, SmallerOption.Much)
private val SIZES = SmallerOption.entries - LEVELS.toSet()

@Composable
private fun Heading(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier
            .padding(vertical = 8.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
    )
}

/** One choice: a round button, its name, and for a level a line on what it is good for. */
@Composable
private fun OptionRow(
    state: MakeSmallerUiState,
    option: SmallerOption,
    onEvent: (MakeSmallerEvent) -> Unit,
) {
    val isSelected = option == state.option
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(
                selected = isSelected,
                role = Role.RadioButton,
                onClick = { onEvent(MakeSmallerEvent.OptionChange(option)) },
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
            Text(text = optionName(option), style = nameStyle)
            optionHint(option)?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun optionName(option: SmallerOption): String = when (option) {
    SmallerOption.Less -> stringResource(R.string.smaller_less)
    SmallerOption.Medium -> stringResource(R.string.smaller_medium)
    SmallerOption.Much -> stringResource(R.string.smaller_much)
    SmallerOption.OtherSize -> stringResource(R.string.smaller_other_size)
    else -> stringResource(R.string.smaller_under, formatFileSize(checkNotNull(option.underBytes)))
}

@Composable
private fun optionHint(option: SmallerOption): String? = when (option) {
    SmallerOption.Less -> stringResource(R.string.smaller_less_hint)
    SmallerOption.Medium -> stringResource(R.string.smaller_medium_hint)
    SmallerOption.Much -> stringResource(R.string.smaller_much_hint)
    else -> null
}

/**
 * The box for "Other size", with kB or MB next to it. While it is empty, it is ready to type in as
 * soon as it shows ("Other size" tapped). With a size in it, the keyboard doesn't open by itself,
 * for example when the screen comes back after a try.
 */
@Composable
private fun OtherSizeBox(
    state: MakeSmallerUiState,
    onEvent: (MakeSmallerEvent) -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val isEmpty = state.otherSize.isEmpty()
    LaunchedEffect(Unit) { if (isEmpty) focusRequester.requestFocus() }
    BoxWithUnits(
        // Under the choice's name, past its round button.
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 40.dp, bottom = 8.dp),
        box = {
            OutlinedTextField(
                value = state.otherSize,
                onValueChange = { onEvent(MakeSmallerEvent.OtherSizeChange(it)) },
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.smaller_size)) },
                supportingText = if (state.needsSize) {
                    { Text(stringResource(R.string.smaller_type_size)) }
                } else {
                    null
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            )
        },
        units = {
            SingleChoiceSegmentedButtonRow {
                SizeUnit.entries.forEachIndexed { index, unit ->
                    SegmentedButton(
                        selected = unit == state.otherUnit,
                        onClick = { onEvent(MakeSmallerEvent.OtherUnitChange(unit)) },
                        shape = SegmentedButtonDefaults.itemShape(index, SizeUnit.entries.size),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(unit.labelRes))
                    }
                }
            }
        },
    )
}

/**
 * The size [box] with the kB / MB [units] next to it, both centred on one line, or the units under
 * the box when that would leave the box narrower than [OTHER_SIZE_BOX_MIN_WIDTH]: with a big font
 * size on a narrow phone the box got too narrow to type in, and its hint stood one word per line
 * (found in task 5.1). On a 360 dp phone the units go under the box at every font size; on wider
 * phones they stay next to it at the normal size.
 */
@Composable
private fun BoxWithUnits(
    box: @Composable () -> Unit,
    units: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(box, units), modifier = modifier) { (boxes, unitRows), constraints ->
        val gap = UNITS_GAP.roundToPx()
        val unitsPlaced = unitRows.single().measure(constraints.copy(minWidth = 0))
        val roomForBox = constraints.maxWidth - unitsPlaced.width - gap
        if (roomForBox >= OTHER_SIZE_BOX_MIN_WIDTH.roundToPx()) {
            val boxPlaced = boxes.single().measure(Constraints.fixedWidth(roomForBox))
            val height = maxOf(boxPlaced.height, unitsPlaced.height)
            layout(constraints.maxWidth, height) {
                boxPlaced.place(0, (height - boxPlaced.height) / 2)
                unitsPlaced.place(roomForBox + gap, (height - unitsPlaced.height) / 2)
            }
        } else {
            val boxPlaced = boxes.single().measure(Constraints.fixedWidth(constraints.maxWidth))
            layout(constraints.maxWidth, boxPlaced.height + gap + unitsPlaced.height) {
                boxPlaced.place(0, 0)
                unitsPlaced.place(0, boxPlaced.height + gap)
            }
        }
    }
}

/** Room for a size like "1500" and its hint on two lines. */
private val OTHER_SIZE_BOX_MIN_WIDTH = 140.dp

/** Between the box and kB / MB. */
private val UNITS_GAP = 12.dp

private val SizeUnit.labelRes: Int
    get() = when (this) {
        SizeUnit.Kb -> R.string.unit_kb
        SizeUnit.Mb -> R.string.unit_mb
    }

/** "This PDF is already under 200 kB. You can use it as it is." */
@Composable
private fun AlreadyUnderNote(state: MakeSmallerUiState) {
    val target = state.targetBytes ?: return
    Text(
        text = stringResource(R.string.smaller_already_under, formatFileSize(target)),
        modifier = Modifier.padding(start = 40.dp, bottom = 8.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodyLarge,
    )
}
