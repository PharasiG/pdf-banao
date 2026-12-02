package io.github.zav.pdfbanao.feature.viewer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.SheetDragHandle
import io.github.zav.pdfbanao.core.ui.component.ToolIcon
import io.github.zav.pdfbanao.core.ui.component.ToolLook

// The viewer's Tools button and its list of tools for this PDF (PRD F10, task 5b.5).

/**
 * The tools for a PDF, in Home's order (decision 036). A locked PDF ([isLocked]) can only have its
 * password removed; the others work only on PDFs without one (`PdfTool.canUse`).
 */
internal fun toolsFor(isLocked: Boolean): List<ToolLook> = if (isLocked) {
    listOf(ToolLook.Unlock)
} else {
    listOf(
        ToolLook.MakeSmaller,
        ToolLook.Join,
        ToolLook.ArrangePages,
        ToolLook.TakeOutPages,
        ToolLook.RemovePages,
        ToolLook.PdfToPhotos,
        ToolLook.Lock,
        ToolLook.Sign,
        ToolLook.WriteOnCopies,
        ToolLook.PageNumbers,
    )
}

/** "Tools" in the top bar: a picture and the word, like Options on the tool screens. */
@Composable
internal fun ToolsButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
        Icon(painter = painterResource(R.drawable.ic_handyman), contentDescription = null)
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(stringResource(R.string.home_tools))
    }
}

/**
 * "Tools for this PDF": one big row per tool, with its coloured icon and its name, like Home's
 * tiles. A tap opens that tool on this PDF.
 *
 * @param savesCopyFirst true for a PDF from another app that isn't in My PDFs: a line says a copy
 *   is saved there first (question 14).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToolsSheet(
    tools: List<ToolLook>,
    savesCopyFirst: Boolean,
    onEvent: (ViewerEvent) -> Unit,
) {
    ModalBottomSheet(
        // 48 dp wide: a tap target too (task 5.2).
        dragHandle = { SheetDragHandle() },
        onDismissRequest = { onEvent(ViewerEvent.ToolsDismiss) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        // Scrolls on a small phone with big text.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.viewer_tools_title),
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
            )
            if (savesCopyFirst) {
                Text(
                    text = stringResource(R.string.viewer_tools_copy_first),
                    modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            tools.forEach { tool ->
                ToolRow(tool = tool, onClick = { onEvent(ViewerEvent.ToolClick(tool)) })
            }
        }
    }
}

/**
 * "Save to My PDFs" at the bottom of the viewer, for a PDF from another app that isn't in My PDFs
 * (question 14). While the copy is saved, it says "Saving to My PDFs…" with a turning circle.
 */
@Composable
internal fun SaveBar(
    isSaving: Boolean,
    onClick: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Button(
                onClick = onClick,
                enabled = !isSaving,
                modifier = Modifier
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(ButtonDefaults.IconSize),
                        color = LocalContentColor.current,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(painter = painterResource(R.drawable.ic_save), contentDescription = null)
                }
                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                val label = when {
                    isSaving -> R.string.viewer_saving_to_my_pdfs
                    else -> R.string.viewer_save_to_my_pdfs
                }
                Text(text = stringResource(label), textAlign = TextAlign.Center)
            }
        }
    }
}

/** One tool: its coloured icon and its name. The whole row is one button. */
@Composable
private fun ToolRow(
    tool: ToolLook,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolIcon(tool)
        Text(text = stringResource(tool.label), style = MaterialTheme.typography.titleMedium)
    }
}
