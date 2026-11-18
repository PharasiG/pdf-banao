package io.github.zav.pdfbanao.feature.settings

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.zav.pdfbanao.core.ui.R

// The parts of Settings added in task 5.5 (decision 032): where files are saved, and about the app.

/**
 * "Where your files are saved" (PRD F18): the two folders, and a button that opens the PDFs' folder
 * in the phone's Files app, when it can.
 */
@Composable
internal fun WhereFilesAreSaved(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
) {
    Column {
        SectionTitle(text = stringResource(R.string.settings_files))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_files_pdfs),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.settings_files_photos),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.settings_files_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.canOpenPdfFolder) {
            ActionRow(
                iconRes = R.drawable.ic_folder,
                text = stringResource(R.string.settings_open_folder),
                onClick = { onEvent(SettingsEvent.OpenFolderClick) },
            )
        }
    }
}

/**
 * "About PDF Banao" (PRD F18): the version, what the app promises, "Send feedback" (when the app
 * has an address and the phone an email app) and the open-source licenses.
 */
@Composable
internal fun AboutTheApp(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
) {
    Column {
        SectionTitle(text = stringResource(R.string.settings_about))
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.settings_version, state.versionName),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = stringResource(R.string.settings_about_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (state.canSendFeedback) {
            ActionRow(
                iconRes = R.drawable.ic_mail,
                text = stringResource(R.string.settings_feedback),
                onClick = { onEvent(SettingsEvent.FeedbackClick) },
            )
        }
        ActionRow(
            iconRes = R.drawable.ic_info,
            text = stringResource(R.string.settings_licenses),
            onClick = { onEvent(SettingsEvent.LicensesClick) },
        )
    }
}

/** A whole-width row with an icon and words that does one thing when tapped. */
@Composable
private fun ActionRow(
    @DrawableRes iconRes: Int,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The words say what it does, so TalkBack doesn't read the icon too.
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
