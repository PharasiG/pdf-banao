package io.github.zav.pdfbanao.feature.create.arrange

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/**
 * "Leave without making the PDF?", when Back would throw away the photos the user added (PRD §3.6:
 * never lose the user's work). Stay is the main button, so a mistaken tap keeps the work; Back or a
 * tap outside stays too.
 */
@Composable
internal fun LeaveQuestionDialog(
    onStay: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AlertDialog(
        onDismissRequest = onStay,
        confirmButton = {
            Button(onClick = onStay) { Text(stringResource(R.string.leave_stay)) }
        },
        modifier = modifier,
        dismissButton = {
            TextButton(onClick = onLeave) { Text(stringResource(R.string.leave_leave)) }
        },
        title = { Text(stringResource(R.string.leave_title)) },
        text = { Text(stringResource(R.string.leave_message)) },
    )
}

@PreviewLightDarkHindiBigFont
@Composable
private fun LeaveQuestionDialogPreview() {
    PdfBanaoTheme {
        LeaveQuestionDialog(onStay = {}, onLeave = {})
    }
}
