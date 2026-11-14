package io.github.zav.pdfbanao.feature.viewer.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.feature.viewer.ViewerRoute
import kotlinx.serialization.Serializable

/**
 * Navigation address of the viewer (PRD F10).
 *
 * @param uri the PDF's address (a content URI).
 * @param name the PDF's name, shown in the top bar.
 */
@Serializable
data class ViewerDestination(
    val uri: String,
    val name: String,
)

/** Opens the viewer for the PDF at [uri] named [name]. */
fun NavController.navigateToViewer(
    uri: String,
    name: String,
) {
    navigate(ViewerDestination(uri, name))
}

/** Adds the viewer to the app's navigation map. */
fun NavGraphBuilder.viewerScreen(onBack: () -> Unit) {
    composable<ViewerDestination> { backStackEntry ->
        val destination = backStackEntry.toRoute<ViewerDestination>()
        ViewerRoute(uri = destination.uri, name = destination.name, onBack = onBack)
    }
}
