package io.github.zav.pdfbanao.feature.settings.licenses

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/** The Open-source licenses screen with its ViewModel. */
@Composable
fun LicensesRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LicensesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Ignores a second quick tap on the back arrow, which would otherwise close Settings too.
    val goBack = dropUnlessResumed(block = onBack)
    LicensesScreen(
        state = state,
        onEvent = { event ->
            if (event == LicensesEvent.BackClick) goBack() else viewModel.onEvent(event)
        },
        modifier = modifier,
    )
}

/**
 * Settings → Open-source licenses (PRD F18, decision 032): the free libraries the app is made with,
 * A to Z, each with its version and license. A tap shows the license's text.
 * No logic here: it only shows [state] and sends [LicensesEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(
    state: LicensesUiState,
    onEvent: (LicensesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_licenses),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(LicensesEvent.BackClick) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = innerPadding.calculateBottomPadding() + 8.dp,
            ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    text = stringResource(R.string.licenses_intro),
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            items(state.libraries, key = { it.name }) { library ->
                LibraryRow(
                    library = library,
                    onClick = { onEvent(LicensesEvent.LibraryClick(library)) },
                    modifier = Modifier.widthIn(max = 640.dp),
                )
                HorizontalDivider(modifier = Modifier.widthIn(max = 640.dp))
            }
        }
    }
    state.shownLibrary?.let { library ->
        LicenseDialog(library = library, onClose = { onEvent(LicensesEvent.LicenseClose) })
    }
}

/** A library's name, and under it its version and license. The whole row can be tapped. */
@Composable
private fun LibraryRow(
    library: OpenSourceLibrary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = library.name, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(
                R.string.licenses_version_and_license,
                library.version,
                library.licenses.joinToString { it.name },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The library's license: its full text, or where to read it. Scrolls when it is long. */
@Composable
private fun LicenseDialog(
    library: OpenSourceLibrary,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.close)) }
        },
        title = { Text(text = library.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                library.licenses.forEach { license ->
                    Text(
                        text = license.name,
                        modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                    )
                    val text = license.text
                        ?: license.url?.let { stringResource(R.string.licenses_read_at, it) }
                    if (text != null) {
                        Text(text = text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
    )
}

private val previewLibraries = listOf(
    OpenSourceLibrary(
        name = "Coil",
        version = "3.6.3",
        licenses = listOf(
            LicenseText("Apache License 2.0", "Licensed under the Apache License…", null),
        ),
    ),
    OpenSourceLibrary(
        name = "PdfBox-Android",
        version = "2.0.27.0",
        licenses = listOf(
            LicenseText("Apache License 2.0", "Licensed under the Apache License…", null),
        ),
    ),
)

@PreviewLightDarkHindiBigFont
@Composable
private fun LicensesScreenPreview() {
    PdfBanaoTheme {
        LicensesScreen(state = LicensesUiState(libraries = previewLibraries), onEvent = {})
    }
}
