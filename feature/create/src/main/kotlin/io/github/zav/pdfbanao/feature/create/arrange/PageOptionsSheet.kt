package io.github.zav.pdfbanao.feature.create.arrange

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle

/**
 * What the user can do with one page, in a sheet at the bottom of the screen (PRD F3): turn it,
 * crop it, choose its colours (for this page or all pages), replace its photo, move it one place
 * earlier or later, or delete it (with Undo). The sheet scrolls if it doesn't fit.
 *
 * @param pageNumber the page's number, from 1.
 * @param pageCount how many pages there are.
 * @param onMoveTo moves the page to this page number.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageOptionsSheet(
    pageNumber: Int,
    pageCount: Int,
    filter: PageFilter,
    onEvent: (PageOption) -> Unit,
    onMoveTo: (pageNumber: Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = onDismiss,
        modifier = modifier,
        // Open all the way, so every option shows without dragging the sheet up first.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.page_number, pageNumber),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            PageOptionRow(
                label = stringResource(R.string.turn_right),
                icon = R.drawable.ic_rotate_right,
                onClick = { onEvent(PageOption.TurnRight) },
            )
            PageOptionRow(
                label = stringResource(R.string.crop),
                icon = R.drawable.ic_crop,
                onClick = { onEvent(PageOption.Crop) },
            )
            FilterChoice(filter = filter, onEvent = onEvent)
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            PageOptionRow(
                label = stringResource(R.string.replace_photo),
                icon = R.drawable.ic_image,
                onClick = { onEvent(PageOption.Replace) },
            )
            MoveOptions(pageNumber = pageNumber, pageCount = pageCount, onMoveTo = onMoveTo)
            PageOptionRow(
                label = stringResource(R.string.delete_page),
                icon = R.drawable.ic_delete,
                onClick = { onEvent(PageOption.Delete) },
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** What the user picked in [PageOptionsSheet], apart from moving the page. */
internal sealed interface PageOption {
    data object TurnRight : PageOption

    data object Crop : PageOption

    data class Filter(
        val filter: PageFilter,
    ) : PageOption

    data class FilterForAll(
        val filter: PageFilter,
    ) : PageOption

    data object Replace : PageOption

    data object Delete : PageOption
}

/**
 * "Colours": Original, Black & white, Grey, with the page's own one ticked, and "Use for all
 * pages". The choices wrap onto more lines at big font sizes.
 */
@Composable
private fun FilterChoice(
    filter: PageFilter,
    onEvent: (PageOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(
            text = stringResource(R.string.page_colours),
            style = MaterialTheme.typography.titleMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageFilter.entries.forEach { choice ->
                FilterChip(
                    selected = choice == filter,
                    onClick = { onEvent(PageOption.Filter(choice)) },
                    label = { Text(stringResource(choice.labelRes)) },
                )
            }
        }
        TextButton(
            onClick = { onEvent(PageOption.FilterForAll(filter)) },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(stringResource(R.string.filter_for_all_pages))
        }
    }
}

/** "Move to page 2" and "Move to page 4", as far as there are pages before and after. */
@Composable
private fun MoveOptions(
    pageNumber: Int,
    pageCount: Int,
    onMoveTo: (pageNumber: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (pageNumber > 1) {
            PageOptionRow(
                label = stringResource(R.string.move_to_page, pageNumber - 1),
                icon = R.drawable.ic_chevron_left,
                onClick = { onMoveTo(pageNumber - 1) },
            )
        }
        if (pageNumber < pageCount) {
            PageOptionRow(
                label = stringResource(R.string.move_to_page, pageNumber + 1),
                icon = R.drawable.ic_chevron_right,
                onClick = { onMoveTo(pageNumber + 1) },
            )
        }
    }
}

/** One line of the sheet: an icon and a label, the whole line one button. */
@Composable
private fun PageOptionRow(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    ListItem(
        headlineContent = { Text(text = label, style = MaterialTheme.typography.titleMedium) },
        modifier = modifier
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick),
        leadingContent = { Icon(painter = painterResource(icon), contentDescription = null) },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            headlineColor = color,
            leadingIconColor = color,
        ),
    )
}

@get:StringRes
private val PageFilter.labelRes: Int
    get() = when (this) {
        PageFilter.Original -> R.string.filter_original
        PageFilter.BlackAndWhite -> R.string.filter_black_and_white
        PageFilter.Grey -> R.string.filter_grey
    }
