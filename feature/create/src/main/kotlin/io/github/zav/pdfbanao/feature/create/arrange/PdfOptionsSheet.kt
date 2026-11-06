package io.github.zav.pdfbanao.feature.create.arrange

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.text.formatFileSize

/** The size limits the user can choose (PRD F4), in bytes. 1 KB is 1000 bytes (decision 011). */
internal val SIZE_LIMITS = listOf(100_000L, 200_000L, 500_000L, 1_000_000L, 2_000_000L)

/**
 * "PDF options" (PRD F4), in a sheet at the bottom of the screen: page size, margin, quality and a
 * size limit, each a row of choices with the current one ticked, and the PDF's estimated size,
 * which changes with the choices. Every change is used at once; Done (or Back) closes the sheet.
 *
 * @param estimatedBytes about how big the PDF will be at these choices, without the size limit.
 *   Null while it is being worked out, or if it couldn't be.
 * @param isEstimating true while the estimate is being worked out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PdfOptionsSheet(
    options: PdfOptions,
    estimatedBytes: Long?,
    isEstimating: Boolean,
    onOptionsChange: (PdfOptions) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.options_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            OptionChoices(options = options, onOptionsChange = onOptionsChange)
            Estimate(
                estimatedBytes = estimatedBytes,
                isEstimating = isEstimating,
                targetBytes = options.targetSizeBytes,
            )
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                Text(stringResource(R.string.done), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Page size, margin, quality and size limit, each a row of choices. */
@Composable
private fun OptionChoices(
    options: PdfOptions,
    onOptionsChange: (PdfOptions) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Choices(
            title = stringResource(R.string.page_size),
            choices = PageSize.entries,
            selected = options.pageSize,
            label = { stringResource(it.labelRes) },
            onSelect = { onOptionsChange(options.copy(pageSize = it)) },
        )
        Choices(
            title = stringResource(R.string.margin),
            choices = Margin.entries,
            selected = options.margin,
            label = { stringResource(it.labelRes) },
            onSelect = { onOptionsChange(options.copy(margin = it)) },
        )
        Choices(
            title = stringResource(R.string.quality),
            choices = Quality.entries,
            selected = options.quality,
            label = { stringResource(it.labelRes) },
            onSelect = { onOptionsChange(options.copy(quality = it)) },
        )
        Choices(
            title = stringResource(R.string.size_limit),
            choices = listOf(null) + SIZE_LIMITS,
            selected = options.targetSizeBytes,
            label = { limit ->
                if (limit == null) stringResource(R.string.size_no_limit) else formatFileSize(limit)
            },
            onSelect = { onOptionsChange(options.copy(targetSizeBytes = it)) },
        )
    }
}

/** A [title] and its [choices] as chips that wrap onto more lines, the [selected] one ticked. */
@Composable
private fun <T> Choices(
    title: String,
    choices: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            choices.forEach { choice ->
                FilterChip(
                    selected = choice == selected,
                    onClick = { onSelect(choice) },
                    label = { Text(label(choice)) },
                )
            }
        }
    }
}

/**
 * "About 2.4 MB", and "It will be made smaller to fit under 200 kB." when that is over the limit.
 * TalkBack reads it out when it changes.
 */
@Composable
private fun Estimate(
    estimatedBytes: Long?,
    isEstimating: Boolean,
    targetBytes: Long?,
    modifier: Modifier = Modifier,
) {
    if (estimatedBytes == null && !isEstimating) return
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        ) {
            Text(
                text = if (estimatedBytes == null) {
                    stringResource(R.string.estimate_working)
                } else {
                    stringResource(R.string.estimate_about, formatFileSize(estimatedBytes))
                },
                style = MaterialTheme.typography.titleMedium,
            )
            if (estimatedBytes != null && targetBytes != null && estimatedBytes > targetBytes) {
                Text(
                    text = stringResource(
                        R.string.estimate_will_shrink,
                        formatFileSize(targetBytes),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@get:StringRes
private val PageSize.labelRes: Int
    get() = when (this) {
        PageSize.A4 -> R.string.page_size_a4
        PageSize.Letter -> R.string.page_size_letter
        PageSize.Legal -> R.string.page_size_legal
        PageSize.SameAsPhoto -> R.string.page_size_same_as_photo
    }

@get:StringRes
private val Margin.labelRes: Int
    get() = when (this) {
        Margin.None -> R.string.margin_none
        Margin.Small -> R.string.margin_small
        Margin.Big -> R.string.margin_big
    }

@get:StringRes
private val Quality.labelRes: Int
    get() = when (this) {
        Quality.High -> R.string.quality_high
        Quality.Medium -> R.string.quality_medium
        Quality.Small -> R.string.quality_small
    }
