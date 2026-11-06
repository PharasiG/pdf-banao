package io.github.zav.pdfbanao.feature.create.arrange

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.ui.R

/**
 * What the user can do with one page, in a sheet at the bottom of the screen: move it one place
 * earlier or later, or delete it (with Undo). Task 2.2 adds rotate, crop and filter here.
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
    onMoveTo: (pageNumber: Int) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        Column(modifier = Modifier.padding(bottom = 16.dp)) {
            Text(
                text = stringResource(R.string.page_number, pageNumber),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            if (pageNumber > 1) {
                PageOption(
                    label = stringResource(R.string.move_to_page, pageNumber - 1),
                    icon = R.drawable.ic_chevron_left,
                    onClick = { onMoveTo(pageNumber - 1) },
                )
            }
            if (pageNumber < pageCount) {
                PageOption(
                    label = stringResource(R.string.move_to_page, pageNumber + 1),
                    icon = R.drawable.ic_chevron_right,
                    onClick = { onMoveTo(pageNumber + 1) },
                )
            }
            PageOption(
                label = stringResource(R.string.delete_page),
                icon = R.drawable.ic_delete,
                onClick = onDelete,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** One line of the sheet: an icon and a label, the whole line one button. */
@Composable
private fun PageOption(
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
