package io.github.zav.pdfbanao.core.ui.component

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme
import kotlinx.coroutines.flow.first

/**
 * Asks for a PDF's name (PRD F5): before it is made ("Name your PDF", "Make PDF"), and for "Change
 * name" in My PDFs (PRD F9).
 *
 * The box starts with [suggestedName], all selected, and the keyboard opens, so the user can type a
 * new name straight away or just tap [confirmLabel]. ".pdf" is shown after the name; the app adds
 * it. Characters files can't have are removed later, silently (`PdfNames.clean`).
 *
 * @param onConfirm called with the text in the box when the user taps [confirmLabel] (or the
 *   keyboard's Done key).
 * @param onDismiss called for Cancel, Back, or a tap outside the dialog.
 */
@Composable
fun PdfNameDialog(
    suggestedName: String,
    onConfirm: (name: String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.name_dialog_title),
    confirmLabel: String = stringResource(R.string.make_pdf),
) {
    // Survives turning the phone. All of the text is selected, so typing replaces it.
    val name = rememberTextFieldState(
        initialText = suggestedName,
        initialSelection = TextRange(0, suggestedName.length),
    )
    val focusRequester = remember { FocusRequester() }
    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(windowInfo) {
        // A dialog is its own window: asking for focus before it has appeared doesn't open the
        // keyboard.
        snapshotFlow { windowInfo.isWindowFocused }.first { it }
        focusRequester.requestFocus()
    }
    val confirm = { onConfirm(name.text.toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = confirm) {
                Text(confirmLabel)
            }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        },
        title = { Text(title) },
        text = {
            OutlinedTextField(
                state = name,
                modifier = Modifier.focusRequester(focusRequester),
                label = { Text(stringResource(R.string.name_dialog_label)) },
                suffix = { Text(stringResource(R.string.pdf_file_ending)) },
                inputTransformation = InputTransformation
                    .maxLength(MAX_NAME_LENGTH)
                    .then(NoLineBreaks),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                onKeyboardAction = { confirm() },
                // Long names wrap instead of scrolling sideways, so the whole name stays visible.
                lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
            )
        },
    )
}

/**
 * The longest name the box takes, in characters. The saved name is also cut to what a file name
 * can hold (PdfNames.clean), which matters for Hindi (3 bytes a character).
 */
private const val MAX_NAME_LENGTH = 100

/** A file name is one line: the Enter key (on a keyboard without a Done key) adds nothing. */
private object NoLineBreaks : InputTransformation {
    override fun TextFieldBuffer.transformInput() {
        var index = asCharSequence().indexOf('\n')
        while (index >= 0) {
            replace(index, index + 1, "")
            index = asCharSequence().indexOf('\n')
        }
    }
}

@PreviewLightDarkHindiBigFont
@Composable
private fun PdfNameDialogPreview() {
    PdfBanaoTheme {
        Surface {
            PdfNameDialog(
                suggestedName = "PDF_Banao_16-Oct-2026_14-30",
                onConfirm = {},
                onDismiss = {},
            )
        }
    }
}
