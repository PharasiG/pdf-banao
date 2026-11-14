package io.github.zav.pdfbanao.feature.create.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.zav.pdfbanao.feature.create.home.HomeButton
import io.github.zav.pdfbanao.feature.create.home.HomeRoute
import kotlinx.serialization.Serializable

/** Navigation address of the Home screen. */
@Serializable
data object HomeDestination

/**
 * Adds the Home screen to the app's navigation map.
 *
 * @param onPhotosPick called with the photos the user picked after tapping "Photos to PDF".
 * @param onIdCardOpen opens the ID card screen ("ID card" in Tools).
 * @param onSettingsOpen opens the Settings screen (the button at the top right).
 * @param onMyPdfsOpen opens the My PDFs screen.
 * @param onPdfOpen opens a PDF (address, name) from Recent PDFs in the app's viewer.
 * @param onToolOpen opens a tool from the Tools grid (a [HomeButton] in
 *   [io.github.zav.pdfbanao.feature.create.home.BUILT_TOOLS]).
 */
fun NavGraphBuilder.homeScreen(
    onPhotosPick: (photoUris: List<String>) -> Unit,
    onIdCardOpen: () -> Unit,
    onSettingsOpen: () -> Unit,
    onMyPdfsOpen: () -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
    onToolOpen: (tool: HomeButton) -> Unit,
) {
    composable<HomeDestination> {
        HomeRoute(
            onPhotosPick = onPhotosPick,
            onIdCardOpen = onIdCardOpen,
            onSettingsOpen = onSettingsOpen,
            onMyPdfsOpen = onMyPdfsOpen,
            onPdfOpen = onPdfOpen,
            onToolOpen = onToolOpen,
        )
    }
}
