package io.github.zav.pdfbanao.feature.viewer.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import io.github.zav.pdfbanao.feature.viewer.ViewerRoute
import kotlinx.serialization.Serializable

/**
 * Navigation address of the viewer (PRD F10).
 *
 * @param uri the PDF's address (a content URI).
 * @param name the PDF's name, shown in the top bar. Empty for a PDF from another app.
 * @param isFromAnotherApp true for a PDF another app sent: its name is looked up, and it is added
 *   to My PDFs if Android allows (task 3.4).
 */
@Serializable
data class ViewerDestination(
    val uri: String,
    val name: String,
    val isFromAnotherApp: Boolean = false,
)

/** Opens the viewer for the PDF at [uri] named [name]. */
fun NavController.navigateToViewer(
    uri: String,
    name: String,
) {
    navigate(ViewerDestination(uri, name))
}

/**
 * Opens the viewer for the PDF at [uri] that another app sent ("Open with PDF Banao", or "Share →
 * PDF Banao"; task 3.4), on top of the screen shown now.
 */
fun NavController.navigateToViewerFromAnotherApp(uri: String) {
    navigate(ViewerDestination(uri, name = "", isFromAnotherApp = true))
}

/**
 * Adds the viewer to the app's navigation map.
 *
 * @param onToolOpen opens a tool from the viewer's "Tools for this PDF" on the PDF, by its id in
 *   My PDFs (task 5b.5).
 */
fun NavGraphBuilder.viewerScreen(
    onBack: () -> Unit,
    onToolOpen: (tool: ToolLook, documentId: Long) -> Unit,
) {
    composable<ViewerDestination> { backStackEntry ->
        val destination = backStackEntry.toRoute<ViewerDestination>()
        ViewerRoute(
            uri = destination.uri,
            name = destination.name,
            onBack = onBack,
            onToolOpen = onToolOpen,
            isFromAnotherApp = destination.isFromAnotherApp,
        )
    }
}
