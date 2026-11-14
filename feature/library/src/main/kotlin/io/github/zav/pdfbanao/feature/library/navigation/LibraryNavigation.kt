package io.github.zav.pdfbanao.feature.library.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.zav.pdfbanao.feature.library.LibraryRoute
import kotlinx.serialization.Serializable

/** Navigation address of the My PDFs screen (PRD F9). */
@Serializable
data object LibraryDestination

/** Opens the My PDFs screen. */
fun NavController.navigateToLibrary() {
    navigate(LibraryDestination)
}

/**
 * Adds the My PDFs screen to the app's navigation map.
 *
 * @param onPdfOpen opens a PDF (address, name) in the viewer.
 */
fun NavGraphBuilder.libraryScreen(
    onBack: () -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
) {
    composable<LibraryDestination> {
        LibraryRoute(onBack = onBack, onPdfOpen = onPdfOpen)
    }
}
