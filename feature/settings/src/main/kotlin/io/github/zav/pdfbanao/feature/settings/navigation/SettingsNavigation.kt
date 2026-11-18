package io.github.zav.pdfbanao.feature.settings.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.zav.pdfbanao.feature.settings.SettingsRoute
import io.github.zav.pdfbanao.feature.settings.licenses.LicensesRoute
import kotlinx.serialization.Serializable

/** Navigation address of the Settings screen (PRD F18). */
@Serializable
data object SettingsDestination

/** Navigation address of Settings → Open-source licenses (decision 032). */
@Serializable
data object LicensesDestination

/** Opens the Settings screen. */
fun NavController.navigateToSettings() {
    navigate(SettingsDestination)
}

/** Opens Settings → Open-source licenses. */
fun NavController.navigateToLicenses() {
    navigate(LicensesDestination)
}

/** Adds the Settings screen to the app's navigation map. */
fun NavGraphBuilder.settingsScreen(
    onBack: () -> Unit,
    onLicensesOpen: () -> Unit,
) {
    composable<SettingsDestination> {
        SettingsRoute(onBack = onBack, onLicensesOpen = onLicensesOpen)
    }
}

/** Adds the Open-source licenses screen to the app's navigation map. */
fun NavGraphBuilder.licensesScreen(onBack: () -> Unit) {
    composable<LicensesDestination> {
        LicensesRoute(onBack = onBack)
    }
}
