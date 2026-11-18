package io.github.zav.pdfbanao.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import io.github.zav.pdfbanao.core.data.openPdfFolderIntent
import io.github.zav.pdfbanao.core.model.AppLanguage
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.preview.PreviewLightDarkHindiBigFont
import io.github.zav.pdfbanao.core.ui.text.labelRes
import io.github.zav.pdfbanao.core.ui.theme.PdfBanaoTheme

/** The Settings screen with its ViewModel. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onLicensesOpen: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // Ignores a second quick tap on the back arrow, which would otherwise close Home too.
    val goBack = dropUnlessResumed(block = onBack)
    val openLicenses = dropUnlessResumed(block = onLicensesOpen)
    val feedbackSubject = stringResource(R.string.settings_feedback_subject)
    val feedbackDetails = stringResource(
        R.string.settings_feedback_details,
        state.versionName,
        Build.VERSION.RELEASE,
    )
    SettingsScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                SettingsEvent.BackClick -> goBack()

                SettingsEvent.LicensesClick -> openLicenses()

                SettingsEvent.OpenFolderClick -> context.startOrIgnore(openPdfFolderIntent())

                SettingsEvent.FeedbackClick ->
                    context.startOrIgnore(feedbackIntent(feedbackSubject, feedbackDetails))

                else -> viewModel.onEvent(event)
            }
        },
        modifier = modifier,
    )
}

/**
 * The buttons are shown only when the phone has an app for them ([AboutThisApp]). If it is gone a
 * moment later after all, nothing happens.
 */
private fun Context.startOrIgnore(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // Nothing else to try.
    }
}

/**
 * The Settings screen (PRD F18): language, theme, and the options new PDFs start with. Every choice
 * is a list of round buttons, all visible at once, so nothing hides in a menu.
 * No logic here: it only shows [state] and sends [SettingsEvent]s.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            SettingsTopBar(
                onBackClick = { onEvent(SettingsEvent.BackClick) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // On tablets, keep the content a comfortable width instead of stretching it.
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
            ) {
                LookChoices(state = state, onEvent = onEvent)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                NewPdfChoices(state = state, onEvent = onEvent)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                WhereFilesAreSaved(state = state, onEvent = onEvent)
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                AboutTheApp(state = state, onEvent = onEvent)
            }
        }
    }
}

/** Language and theme. */
@Composable
private fun LookChoices(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
) {
    Column {
        ChoiceGroup(
            title = stringResource(R.string.settings_language),
            choices = AppLanguage.entries.map { Choice(it, stringResource(it.labelRes)) },
            selected = state.language,
            onSelect = { onEvent(SettingsEvent.LanguageChange(it)) },
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
        ChoiceGroup(
            title = stringResource(R.string.settings_theme),
            choices = AppTheme.entries.map { Choice(it, stringResource(it.labelRes)) },
            selected = state.theme,
            onSelect = { onEvent(SettingsEvent.ThemeChange(it)) },
        )
    }
}

/** "New PDFs": the quality, page size and margin every new PDF starts with. */
@Composable
private fun NewPdfChoices(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
) {
    val options = state.defaultOptions
    val groupStyle = MaterialTheme.typography.titleMedium
    Column {
        SectionTitle(text = stringResource(R.string.settings_new_pdfs))
        Text(
            text = stringResource(R.string.settings_new_pdfs_hint),
            modifier = Modifier.padding(horizontal = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ChoiceGroup(
            title = stringResource(R.string.quality),
            choices = Quality.entries.map { Choice(it, stringResource(it.labelRes)) },
            selected = options.quality,
            onSelect = { onEvent(SettingsEvent.QualityChange(it)) },
            titleStyle = groupStyle,
        )
        ChoiceGroup(
            title = stringResource(R.string.page_size),
            choices = PageSize.entries.map { Choice(it, stringResource(it.labelRes)) },
            selected = options.pageSize,
            onSelect = { onEvent(SettingsEvent.PageSizeChange(it)) },
            titleStyle = groupStyle,
        )
        ChoiceGroup(
            title = stringResource(R.string.margin),
            choices = Margin.entries.map { Choice(it, stringResource(it.labelRes)) },
            selected = options.margin,
            onSelect = { onEvent(SettingsEvent.MarginChange(it)) },
            titleStyle = groupStyle,
        )
    }
}

/** One choice of a [ChoiceGroup], with its words on screen. */
private data class Choice<T>(
    val value: T,
    val label: String,
)

/**
 * A heading and one round button per choice. The whole row can be tapped, and TalkBack reads it as
 * "selected" or "not selected".
 */
@Composable
private fun <T> ChoiceGroup(
    title: String,
    choices: List<Choice<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    titleStyle: TextStyle = MaterialTheme.typography.titleLarge,
) {
    Column(modifier = modifier) {
        SectionTitle(text = title, style = titleStyle)
        Column(modifier = Modifier.selectableGroup()) {
            choices.forEach { choice ->
                val isSelected = choice.value == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(choice.value) },
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = isSelected, onClick = null)
                    Text(text = choice.label, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }
}

@Composable
internal fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
) {
    Text(
        text = text,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
        style = style,
    )
}

/** The bar at the top: the back arrow and "Settings". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsTopBar(
    onBackClick: () -> Unit,
    scrollBehavior: TopAppBarScrollBehavior,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.settings),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        modifier = modifier,
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.back),
                )
            }
        },
        scrollBehavior = scrollBehavior,
    )
}

@get:StringRes
private val AppLanguage.labelRes: Int
    get() = when (this) {
        AppLanguage.English -> R.string.language_english
        AppLanguage.Hindi -> R.string.language_hindi
    }

@get:StringRes
private val AppTheme.labelRes: Int
    get() = when (this) {
        AppTheme.FollowPhone -> R.string.settings_theme_phone
        AppTheme.Light -> R.string.settings_theme_light
        AppTheme.Dark -> R.string.settings_theme_dark
    }

@PreviewLightDarkHindiBigFont
@Composable
private fun SettingsScreenPreview() {
    PdfBanaoTheme {
        SettingsScreen(
            state = SettingsUiState(
                versionName = "1.0.0",
                canOpenPdfFolder = true,
                canSendFeedback = true,
            ),
            onEvent = {},
        )
    }
}
