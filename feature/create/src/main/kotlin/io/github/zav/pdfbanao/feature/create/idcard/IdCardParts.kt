package io.github.zav.pdfbanao.feature.create.idcard

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import coil3.request.transformations
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.pdf.ID_CARD_LONG_SIDE_MM
import io.github.zav.pdfbanao.core.pdf.ID_CARD_SHORT_SIDE_MM
import io.github.zav.pdfbanao.core.pdf.layoutIdCard
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.feature.create.arrange.ButtonContent
import io.github.zav.pdfbanao.feature.create.arrange.pageLookOf

// The parts of the ID card screen: a box for each side, the "Make bigger" switch, and the page.

/**
 * One side of the card: its title, then either the buttons to add it (gallery or camera), or its
 * photo with Turn right, Crop and Change (gallery, camera or Remove).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SideBox(
    side: CardSide,
    photo: PageSource?,
    onEvent: (IdCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(
        if (side ==
            CardSide.Front
        ) {
            R.string.id_card_front
        } else {
            R.string.id_card_back
        },
    )
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (photo == null) {
                if (side == CardSide.Back) {
                    Text(
                        text = stringResource(R.string.id_card_back_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SideButton(
                        side = title,
                        label = stringResource(R.string.id_card_from_gallery),
                        icon = R.drawable.ic_photo_library,
                        onClick = { onEvent(IdCardEvent.FromGalleryClick(side)) },
                    )
                    SideButton(
                        side = title,
                        label = stringResource(R.string.home_scan),
                        icon = R.drawable.ic_photo_camera,
                        onClick = { onEvent(IdCardEvent.ScanClick(side)) },
                    )
                }
            } else {
                SidePhoto(photo = photo, description = title)
                SideActions(side = side, title = title, onEvent = onEvent)
            }
        }
    }
}

/** The side's photo, turned and cut as the user chose. */
@Composable
private fun SidePhoto(
    photo: PageSource,
    description: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = remember(photo) {
        ImageRequest.Builder(context)
            .data(photo.photoUri)
            .transformations(pageLookOf(photo))
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = description,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp, max = 240.dp),
        contentScale = ContentScale.Fit,
    )
}

/** Turn right, Crop, and Change with its small menu. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SideActions(
    side: CardSide,
    title: String,
    onEvent: (IdCardEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showChangeMenu by rememberSaveable { mutableStateOf(false) }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SideButton(
            side = title,
            label = stringResource(R.string.turn_right),
            icon = R.drawable.ic_rotate_right,
            onClick = { onEvent(IdCardEvent.TurnRight(side)) },
        )
        SideButton(
            side = title,
            label = stringResource(R.string.crop),
            icon = R.drawable.ic_crop,
            onClick = { onEvent(IdCardEvent.CropClick(side)) },
        )
        Box {
            SideButton(
                side = title,
                label = stringResource(R.string.id_card_change),
                icon = R.drawable.ic_image,
                onClick = { showChangeMenu = true },
            )
            ChangeMenu(
                expanded = showChangeMenu,
                onEvent = { event ->
                    showChangeMenu = false
                    onEvent(event)
                },
                side = side,
                onDismiss = { showChangeMenu = false },
            )
        }
    }
}

/** "Photo from gallery", "Scan with camera" and "Remove", under a side's Change button. */
@Composable
private fun ChangeMenu(
    expanded: Boolean,
    side: CardSide,
    onEvent: (IdCardEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuItem(
            label = stringResource(R.string.id_card_from_gallery),
            icon = R.drawable.ic_photo_library,
            onClick = { onEvent(IdCardEvent.FromGalleryClick(side)) },
        )
        MenuItem(
            label = stringResource(R.string.home_scan),
            icon = R.drawable.ic_photo_camera,
            onClick = { onEvent(IdCardEvent.ScanClick(side)) },
        )
        MenuItem(
            label = stringResource(R.string.id_card_remove),
            icon = R.drawable.ic_delete,
            onClick = { onEvent(IdCardEvent.RemoveClick(side)) },
        )
    }
}

@Composable
private fun MenuItem(
    label: String,
    icon: Int,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 56.dp),
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
    )
}

@Composable
private fun SideButton(
    side: String,
    label: String,
    icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            // TalkBack: "Front side, Photo from gallery": both sides have the same buttons (task 5.2).
            .semantics { contentDescription = "$side, $label" },
    ) {
        ButtonContent(label = label, icon = icon)
    }
}

/** The "Make bigger" switch, with what it does. The whole row can be tapped. */
@Composable
internal fun MakeBiggerRow(
    makeBigger: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = makeBigger, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.id_card_make_bigger),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.id_card_make_bigger_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // The row does the toggling, so TalkBack reads the label with the switch.
        Switch(checked = makeBigger, onCheckedChange = null)
    }
}

/**
 * A small picture of the A4 page as it will be printed: the sides where [layoutIdCard] puts them
 * in the PDF. Each side's shape is known once its picture has loaded; until then it is drawn with
 * a card's shape.
 */
@Composable
internal fun PagePreview(
    front: PageSource?,
    back: PageSource?,
    makeBigger: Boolean,
    modifier: Modifier = Modifier,
) {
    val sides = listOfNotNull(front, back)
    if (sides.isEmpty()) return
    val context = LocalContext.current
    val painters = sides.map { side ->
        rememberAsyncImagePainter(
            model = remember(side) {
                ImageRequest.Builder(context)
                    .data(side.photoUri)
                    .transformations(pageLookOf(side))
                    .build()
            },
        )
    }
    val ratios = painters.map { painter ->
        val state by painter.state.collectAsState()
        val size = (state as? AsyncImagePainter.State.Success)?.painter?.intrinsicSize
        if (size != null && size.width > 0f && size.height > 0f) {
            size.width / size.height
        } else {
            ID_CARD_LONG_SIDE_MM / ID_CARD_SHORT_SIDE_MM
        }
    }
    val layout = layoutIdCard(ratios, makeBigger)
    val description = stringResource(R.string.id_card_page_description)
    BoxWithConstraints(
        modifier = modifier
            .widthIn(max = 280.dp)
            .fillMaxWidth()
            .aspectRatio(layout.pageWidth / layout.pageHeight)
            .border(1.dp, MaterialTheme.colorScheme.outline)
            // Paper is white, also in the dark theme.
            .background(Color.White)
            .semantics { contentDescription = description },
    ) {
        val dpPerPoint = maxWidth / layout.pageWidth
        painters.zip(layout.sides).forEach { (painter, place) ->
            Image(
                painter = painter,
                contentDescription = null,
                modifier = Modifier
                    .offset(x = dpPerPoint * place.left, y = dpPerPoint * place.top)
                    .size(width = dpPerPoint * place.width, height = dpPerPoint * place.height),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}
