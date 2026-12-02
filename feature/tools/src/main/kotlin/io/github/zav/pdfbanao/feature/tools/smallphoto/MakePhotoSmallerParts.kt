package io.github.zav.pdfbanao.feature.tools.smallphoto

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import io.github.zav.pdfbanao.core.data.PhotoSizeUnit
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle
import io.github.zav.pdfbanao.core.ui.photo.pageLookOf
import io.github.zav.pdfbanao.core.ui.text.formatFileSize

// The parts of the Make photo smaller screen (task 5b.6).

/**
 * The photo as it will be made (turned, cut, and black and white for a signature), "Now: 2.6 MB",
 * and Turn, Crop and Other photo.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhotoAsItWillBe(
    photo: PageSource,
    sizeBytes: Long?,
    onEvent: (MakePhotoSmallerEvent) -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(photo.photoUri)
                .transformations(pageLookOf(photo))
                .build(),
            contentDescription = stringResource(R.string.small_photo_preview),
            modifier = Modifier
                .fillMaxWidth()
                .height(PREVIEW_HEIGHT)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant),
            contentScale = ContentScale.Fit,
            placeholder = painterResource(R.drawable.ic_image),
            error = painterResource(R.drawable.ic_image),
        )
        if (sizeBytes != null) {
            Text(
                text = stringResource(R.string.small_photo_now, formatFileSize(sizeBytes)),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PhotoButton(R.string.turn_right, R.drawable.ic_rotate_right) {
                onEvent(MakePhotoSmallerEvent.TurnClick)
            }
            PhotoButton(R.string.crop, R.drawable.ic_crop) {
                onEvent(MakePhotoSmallerEvent.CropClick)
            }
            PhotoButton(R.string.small_photo_other, R.drawable.ic_photo_library) {
                onEvent(MakePhotoSmallerEvent.OtherPhotoClick)
            }
        }
    }
}

@Composable
private fun PhotoButton(
    label: Int,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(painter = painterResource(icon), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(label))
    }
}

/** What Options changes, said on the screen so it isn't forgotten: "Signature: …", "Exact size: …". */
@Composable
internal fun ChosenOptions(
    state: MakePhotoSmallerUiState,
    modifier: Modifier = Modifier,
) = Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    if (state.choices.whitePaper) {
        Text(
            text = stringResource(R.string.small_photo_white_paper_on),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
    val exact = state.exactSize
    when {
        exact != null -> Text(
            text = stringResource(R.string.small_photo_exact_on, exact.widthPx, exact.heightPx),
            style = MaterialTheme.typography.bodyLarge,
        )

        state.isExactSizeMissing -> Text(
            text = stringResource(R.string.small_photo_exact_missing),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** "Make it under": 10, 20, 50, 100 or 200 kB, one big row each. */
@Composable
internal fun TargetChoices(
    selected: PhotoTarget,
    onEvent: (MakePhotoSmallerEvent) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.small_photo_under_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        Column(Modifier.selectableGroup()) {
            PhotoTarget.entries.forEach { target ->
                ChoiceRow(
                    label = stringResource(R.string.smaller_under, formatFileSize(target.maxBytes)),
                    isSelected = target == selected,
                    onClick = { onEvent(MakePhotoSmallerEvent.TargetChange(target)) },
                )
            }
        }
    }
}

@Composable
private fun ChoiceRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row is the button; the circle only shows the choice.
        RadioButton(selected = isSelected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

/** "Options": white paper for a signature, and an exact size in pixels or cm. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OptionsSheet(
    state: MakePhotoSmallerUiState,
    onEvent: (MakePhotoSmallerEvent) -> Unit,
) {
    val choices = state.choices
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = { onEvent(MakePhotoSmallerEvent.OptionsDismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.options),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            SwitchRow(
                title = stringResource(R.string.small_photo_white_paper),
                hint = stringResource(R.string.small_photo_white_paper_hint),
                isOn = choices.whitePaper,
                onChange = { onEvent(MakePhotoSmallerEvent.WhitePaperChange(it)) },
            )
            SwitchRow(
                title = stringResource(R.string.small_photo_exact),
                hint = stringResource(R.string.small_photo_exact_hint),
                isOn = choices.exactSize,
                onChange = { onEvent(MakePhotoSmallerEvent.ExactSizeChange(it)) },
            )
            if (choices.exactSize) ExactSizeBoxes(state = state, onEvent = onEvent)
            Button(
                onClick = { onEvent(MakePhotoSmallerEvent.OptionsDismiss) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.done))
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    hint: String,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = isOn, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = hint,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Spacer(Modifier.width(16.dp))
        // The whole row is the switch; this only shows it.
        Switch(checked = isOn, onCheckedChange = null)
    }
}

/** Width and height boxes, then Pixels or cm. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExactSizeBoxes(
    state: MakePhotoSmallerUiState,
    onEvent: (MakePhotoSmallerEvent) -> Unit,
) {
    val choices = state.choices
    val isCm = choices.unit == PhotoSizeUnit.Centimetres
    val keyboard = KeyboardOptions(
        keyboardType = if (isCm) KeyboardType.Decimal else KeyboardType.Number,
    )
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = choices.widthText,
                onValueChange = { onEvent(MakePhotoSmallerEvent.WidthChange(it)) },
                modifier = Modifier.width(SIZE_BOX_WIDTH),
                label = { Text(stringResource(R.string.small_photo_width)) },
                singleLine = true,
                keyboardOptions = keyboard,
            )
            OutlinedTextField(
                value = choices.heightText,
                onValueChange = { onEvent(MakePhotoSmallerEvent.HeightChange(it)) },
                modifier = Modifier.width(SIZE_BOX_WIDTH),
                label = { Text(stringResource(R.string.small_photo_height)) },
                singleLine = true,
                keyboardOptions = keyboard,
            )
        }
        Column(Modifier.selectableGroup()) {
            ChoiceRow(
                label = stringResource(R.string.small_photo_pixels),
                isSelected = !isCm,
                onClick = { onEvent(MakePhotoSmallerEvent.UnitChange(PhotoSizeUnit.Pixels)) },
            )
            ChoiceRow(
                label = stringResource(R.string.small_photo_cm),
                isSelected = isCm,
                onClick = { onEvent(MakePhotoSmallerEvent.UnitChange(PhotoSizeUnit.Centimetres)) },
            )
        }
        if (state.isExactSizeMissing) {
            Text(
                text = stringResource(R.string.small_photo_exact_missing),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/**
 * The photo on the screen: big enough to see a signature, small enough that the sizes start on a
 * small phone's first screen.
 */
private val PREVIEW_HEIGHT = 160.dp

/** Room for "4000" or "12.5" even at 200% font size. */
private val SIZE_BOX_WIDTH = 140.dp
