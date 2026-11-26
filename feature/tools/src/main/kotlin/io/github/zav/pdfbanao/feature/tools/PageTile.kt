package io.github.zav.pdfbanao.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R

// A PDF page in a grid of pages that can be tapped (Take out pages, Remove pages, PDF to photos).

/**
 * One page: its picture in the shape of a page, and its number. When pages can be chosen, a tap
 * chooses it: it looks as [chosenLook] says. TalkBack reads "Page 3, ticked", or for a page to
 * remove "Page 3, Will be removed".
 */
@Composable
internal fun PageTile(
    thumbnail: PdfThumbnail,
    number: Int,
    canChoose: Boolean,
    isChosen: Boolean,
    onClick: () -> Unit,
    chosenLook: ChosenLook = ChosenLook.Ticked,
) {
    val label = stringResource(R.string.page_number, number)
    val isRemoving = chosenLook == ChosenLook.Removed
    val removeState = stringResource(
        if (isChosen) R.string.page_will_be_removed else R.string.page_will_be_kept,
    )
    val chooseModifier = if (canChoose) {
        Modifier
            .toggleable(value = isChosen, role = Role.Checkbox, onValueChange = { onClick() })
            .semantics { if (isRemoving) stateDescription = removeState }
    } else {
        Modifier
    }
    val colours = MaterialTheme.colorScheme
    val accent = if (isRemoving) colours.error else colours.primary
    Card(
        modifier = chooseModifier,
        border = if (isChosen) BorderStroke(3.dp, accent) else CardDefaults.outlinedCardBorder(),
        colors = CardDefaults.cardColors(
            containerColor = when {
                !isChosen -> MaterialTheme.colorScheme.surfaceContainerHigh
                isRemoving -> MaterialTheme.colorScheme.errorContainer
                else -> MaterialTheme.colorScheme.primaryContainer
            },
        ),
    ) {
        Box {
            AsyncImage(
                model = thumbnail,
                // The number under it says which page it is.
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(A4_SHAPE)
                    .padding(6.dp)
                    // A page to remove fades, so the pages that stay stand out.
                    .alpha(if (isChosen && isRemoving) REMOVED_ALPHA else 1f),
                contentScale = ContentScale.Fit,
                placeholder = painterResource(R.drawable.ic_picture_as_pdf),
                error = painterResource(R.drawable.ic_picture_as_pdf),
            )
            if (isChosen) {
                ChosenMark(
                    look = chosenLook,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                )
            }
        }
        Text(
            text = label,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** The tick of a wanted page, or the red cross of a page to remove. Decoration: TalkBack says it. */
@Composable
private fun ChosenMark(
    look: ChosenLook,
    modifier: Modifier = Modifier,
) {
    when (look) {
        ChosenLook.Ticked -> Icon(
            painter = painterResource(R.drawable.ic_check_circle),
            contentDescription = null,
            modifier = modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.primary,
        )

        ChosenLook.Removed -> Surface(
            modifier = modifier.size(28.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_close),
                contentDescription = null,
                modifier = Modifier.padding(4.dp),
            )
        }
    }
}

/** How see-through a page to remove is: faded, but still easy to recognise. */
private const val REMOVED_ALPHA = 0.4f

/** Width ÷ height of an A4 page, for the page pictures (real pages fit inside, whatever shape). */
internal const val A4_SHAPE = 0.707f
