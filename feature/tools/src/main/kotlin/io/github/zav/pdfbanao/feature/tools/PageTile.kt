package io.github.zav.pdfbanao.feature.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.zav.pdfbanao.core.model.PdfThumbnail
import io.github.zav.pdfbanao.core.ui.R

// A PDF page in a grid of pages that can be tapped (Take out pages, PDF to photos).

/**
 * One page: its picture in the shape of a page, and its number. When pages can be chosen, a tap
 * chooses it: it gets a thick border and a tick, and TalkBack reads "Page 3, ticked".
 */
@Composable
internal fun PageTile(
    thumbnail: PdfThumbnail,
    number: Int,
    canChoose: Boolean,
    isChosen: Boolean,
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.page_number, number)
    val chooseModifier = if (canChoose) {
        Modifier.toggleable(value = isChosen, role = Role.Checkbox, onValueChange = { onClick() })
    } else {
        Modifier
    }
    Card(
        modifier = chooseModifier,
        border = if (isChosen) {
            BorderStroke(3.dp, MaterialTheme.colorScheme.primary)
        } else {
            CardDefaults.outlinedCardBorder()
        },
        colors = CardDefaults.cardColors(
            containerColor = if (isChosen) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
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
                    .padding(6.dp),
                contentScale = ContentScale.Fit,
                placeholder = painterResource(R.drawable.ic_picture_as_pdf),
                error = painterResource(R.drawable.ic_picture_as_pdf),
            )
            if (isChosen) {
                Icon(
                    painter = painterResource(R.drawable.ic_check_circle),
                    contentDescription = null,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(28.dp),
                    tint = MaterialTheme.colorScheme.primary,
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

/** Width ÷ height of an A4 page, for the page pictures (real pages fit inside, whatever shape). */
internal const val A4_SHAPE = 0.707f
