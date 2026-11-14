package io.github.zav.pdfbanao.feature.create.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.feature.create.done.DoneRoute
import kotlinx.serialization.Serializable

/**
 * Navigation address of the Done screen (PRD F6).
 *
 * @param documentId the saved PDF's id in My PDFs. Any feature that saves a PDF can open this
 *   screen through the app's navigation (decision 008).
 */
@Serializable
data class DoneDestination(
    val documentId: Long,
)

/**
 * Opens the Done screen for a saved PDF. Every screen between Home and this one is closed, so the
 * phone's Back button goes straight to Home: the PDF is saved, and going back to the photos would
 * only invite making it twice.
 */
fun NavController.navigateToDone(documentId: Long) {
    navigate(DoneDestination(documentId)) {
        popUpTo<HomeDestination>()
    }
}

/**
 * Adds the Done screen to the app's navigation map.
 *
 * @param onMakeAnother goes back to Home.
 * @param onPdfOpen opens a PDF (address, name) in the app's viewer.
 */
fun NavGraphBuilder.doneScreen(
    onMakeAnother: () -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
) {
    composable<DoneDestination> { backStackEntry ->
        DoneRoute(
            documentId = backStackEntry.toRoute<DoneDestination>().documentId,
            onMakeAnother = onMakeAnother,
            onPdfOpen = onPdfOpen,
        )
    }
}
