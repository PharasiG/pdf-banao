package io.github.zav.pdfbanao.feature.create.done

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.data.WhatsAppApp
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.component.AppIcon
import io.github.zav.pdfbanao.core.ui.text.message

// The buttons and notes of the Done screen.

/**
 * What to do with the PDF next, one big button per line, so long Hindi words and big fonts fit.
 * WhatsApp comes first, because that is where most PDFs go (PRD §2). Without WhatsApp, Share is
 * the main button. [canPrint] is false for a PDF locked with a password: no Print button.
 */
@Composable
internal fun DoneActions(
    whatsAppApps: List<WhatsAppApp>,
    isSavingCopy: Boolean,
    onEvent: (DoneEvent) -> Unit,
    modifier: Modifier = Modifier,
    canPrint: Boolean = true,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        whatsAppApps.forEach { app ->
            DoneButton(
                label = stringResource(app.labelRes),
                icon = R.drawable.ic_chat,
                onClick = { onEvent(DoneEvent.WhatsAppClick(app)) },
                kind = DoneButtonKind.Main,
                appPackage = app.packageName,
            )
        }
        DoneButton(
            label = stringResource(R.string.share),
            icon = R.drawable.ic_share,
            onClick = { onEvent(DoneEvent.ShareClick) },
            kind = if (whatsAppApps.isEmpty()) DoneButtonKind.Main else DoneButtonKind.Second,
        )
        DoneButton(
            label = stringResource(R.string.see_pdf),
            icon = R.drawable.ic_visibility,
            onClick = { onEvent(DoneEvent.SeePdfClick) },
        )
        DoneButton(
            label = stringResource(if (isSavingCopy) R.string.saving_copy else R.string.save_as),
            icon = R.drawable.ic_save_as,
            onClick = { onEvent(DoneEvent.SaveAsClick) },
            enabled = !isSavingCopy,
        )
        if (canPrint) {
            DoneButton(
                label = stringResource(R.string.print),
                icon = R.drawable.ic_print,
                onClick = { onEvent(DoneEvent.PrintClick) },
            )
        }
        DoneButton(
            label = stringResource(R.string.make_another),
            icon = R.drawable.ic_add,
            onClick = { onEvent(DoneEvent.MakeAnotherClick) },
        )
    }
}

private val WhatsAppApp.labelRes: Int
    get() = when (this) {
        WhatsAppApp.WhatsApp -> R.string.share_on_whatsapp
        WhatsAppApp.Business -> R.string.share_on_whatsapp_business
    }

/** How strong a Done button looks. */
private enum class DoneButtonKind {
    /** Filled with the main colour: the most likely next step. */
    Main,

    /** Filled with a light colour. */
    Second,

    /** Only an outline. */
    Other,
}

/**
 * A full-width button with an icon and a label (PRD §3: always icon plus text). With [appPackage],
 * the icon is that app's own icon (WhatsApp's, decision 033), and [icon] only if it can't be read.
 */
@Composable
private fun DoneButton(
    label: String,
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: DoneButtonKind = DoneButtonKind.Other,
    enabled: Boolean = true,
    appPackage: String? = null,
) {
    val buttonModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
    val content: @Composable RowScope.() -> Unit = {
        // Decoration: the label says what the button does.
        if (appPackage != null) {
            AppIcon(packageName = appPackage, fallback = icon)
        } else {
            Icon(painter = painterResource(icon), contentDescription = null)
        }
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
    }
    when (kind) {
        DoneButtonKind.Main ->
            Button(
                onClick = onClick,
                modifier = buttonModifier,
                enabled = enabled,
                content = content,
            )

        DoneButtonKind.Second -> FilledTonalButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            content = content,
        )

        DoneButtonKind.Other -> OutlinedButton(
            onClick = onClick,
            modifier = buttonModifier,
            enabled = enabled,
            content = content,
        )
    }
}

/**
 * Shows the Done screen's notes and problem messages at the bottom, one at a time. Each one stays a
 * while (and has a close button), because some people read slowly.
 */
@Composable
internal fun ShowDoneNotes(
    note: DoneNote?,
    error: AppError?,
    snackbarHostState: SnackbarHostState,
    onEvent: (DoneEvent) -> Unit,
) {
    val currentOnEvent by rememberUpdatedState(onEvent)
    val noteText = note?.let { stringResource(it.messageRes) }
    LaunchedEffect(noteText) {
        if (noteText != null) {
            snackbarHostState.showLongNote(noteText)
            currentOnEvent(DoneEvent.NoteShown)
        }
    }
    val errorText = error?.message()
    LaunchedEffect(errorText) {
        if (errorText != null) {
            snackbarHostState.showLongNote(errorText)
            currentOnEvent(DoneEvent.ErrorShown)
        }
    }
}

private val DoneNote.messageRes: Int
    get() = when (this) {
        DoneNote.CopySaved -> R.string.copy_saved
    }

private suspend fun SnackbarHostState.showLongNote(text: String) {
    showSnackbar(message = text, withDismissAction = true, duration = SnackbarDuration.Long)
}
