package io.github.zav.pdfbanao.feature.tools.sign

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.zav.pdfbanao.core.model.SignatureStroke
import io.github.zav.pdfbanao.core.ui.R

/**
 * "Draw your signature" (decision 038): the whole screen white, like paper, with a line to sign
 * on. ✕ (or Back) closes it without changing the signature; Clear starts again; "Use this
 * signature" saves it. The ink is dark blue, like the PDF's ([SignatureDrawing]).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SignaturePad(onEvent: (SignEvent) -> Unit) {
    // Each line drawn, as its points; a list the screen watches, so drawing shows at once.
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    val inkWidth = with(LocalDensity.current) { INK_WIDTH.toPx() }
    Dialog(
        onDismissRequest = { onEvent(SignEvent.PadDismiss) },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.safeDrawingPadding()) {
                TopAppBar(
                    title = { Text(stringResource(R.string.sign_pad_title)) },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(SignEvent.PadDismiss) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_close),
                                contentDescription = stringResource(R.string.cancel),
                            )
                        }
                    },
                )
                Text(
                    text = stringResource(R.string.sign_pad_hint),
                    modifier = Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                DrawingArea(
                    strokes = strokes,
                    onLineStart = { strokes += listOf(listOf(it)) },
                    onLineAdd = { point ->
                        if (strokes.isNotEmpty()) {
                            strokes[strokes.lastIndex] =
                                strokes.last() + point
                        }
                    },
                    inkWidth = inkWidth,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(16.dp),
                )
                PadButtons(
                    hasInk = strokes.isNotEmpty(),
                    onClear = { strokes.clear() },
                    onUse = {
                        val drawn = strokes.map { line ->
                            SignatureStroke(line.flatMap { listOf(it.x, it.y) })
                        }
                        onEvent(SignEvent.PadDone(drawn, inkWidth))
                    },
                )
            }
        }
    }
}

/**
 * White, like paper, with a grey line near the bottom; every touch draws: [onLineStart] where the
 * finger goes down, [onLineAdd] as it moves.
 */
@Composable
private fun DrawingArea(
    strokes: List<List<Offset>>,
    onLineStart: (Offset) -> Unit,
    onLineAdd: (Offset) -> Unit,
    inkWidth: Float,
    modifier: Modifier = Modifier,
) {
    val currentOnLineStart by rememberUpdatedState(onLineStart)
    val currentOnLineAdd by rememberUpdatedState(onLineAdd)
    val description = stringResource(R.string.sign_pad_area)
    val lineColor = MaterialTheme.colorScheme.outline
    Box(
        modifier = modifier
            .background(Color.White, MaterialTheme.shapes.medium)
            .semantics { contentDescription = description }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    currentOnLineStart(down.position)
                    // Follows this finger until it is lifted.
                    do {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        val isDown = change != null && change.pressed
                        if (change != null && isDown && change.positionChange() != Offset.Zero) {
                            change.consume()
                            currentOnLineAdd(change.position)
                        }
                    } while (isDown)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val lineY = size.height * LINE_HEIGHT_SHARE
            drawLine(lineColor, Offset(0f, lineY), Offset(size.width, lineY), strokeWidth = 2f)
            val ink = Stroke(width = inkWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            strokes.forEach { line ->
                if (line.size == 1) {
                    drawCircle(INK, radius = inkWidth / 2, center = line.single())
                } else {
                    val path = Path().apply {
                        moveTo(line.first().x, line.first().y)
                        line.drop(1).forEach { lineTo(it.x, it.y) }
                    }
                    drawPath(path, INK, style = ink)
                }
            }
        }
    }
}

/** Clear, and "Use this signature" (greyed until something is drawn). */
@Composable
private fun PadButtons(
    hasInk: Boolean,
    onClear: () -> Unit,
    onUse: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onClear,
            enabled = hasInk,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 56.dp),
        ) {
            Text(stringResource(R.string.sign_pad_clear))
        }
        Button(
            onClick = onUse,
            enabled = hasInk,
            modifier = Modifier
                .weight(2f)
                .heightIn(min = 56.dp),
        ) {
            Text(stringResource(R.string.sign_pad_use))
        }
    }
}

/** Like a ballpoint pen on paper; the same as `SignatureDrawing.INK_COLOR`. */
private val INK = Color(0xFF0B2E8C)
private val INK_WIDTH = 4.dp

/** The line to sign on, three quarters of the way down. */
private const val LINE_HEIGHT_SHARE = 0.75f
