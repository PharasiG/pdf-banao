package io.github.zav.pdfbanao.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.zav.pdfbanao.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

/** Navigation address of the Settings screen (PRD F18). */
@Serializable
data object SettingsDestination

/** Opens the Settings screen. */
fun NavController.navigateToSettings() {
    navigate(SettingsDestination)
}

/** Adds the Settings screen to the app's navigation map. */
fun NavGraphBuilder.settingsScreen(onBack: () -> Unit) {
    composable<SettingsDestination> {
        SettingsRoute(onBack = onBack)
    }
}
