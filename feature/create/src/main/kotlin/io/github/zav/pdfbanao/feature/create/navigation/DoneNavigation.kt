package io.github.zav.pdfbanao.feature.create.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.feature.create.done.DoneRoute
import io.github.zav.pdfbanao.feature.create.done.MadeSmaller
import kotlinx.serialization.Serializable

/**
 * Navigation address of the Done screen (PRD F6).
 *
 * @param documentId the saved PDF's id in My PDFs. Any feature that saves a PDF can open this
 *   screen through the app's navigation (decision 008).
 * @param sizeBeforeBytes for a PDF made smaller (PRD F11): how big it was before, for "Before:
 *   4.2 MB → After: 380 KB". Null for any other PDF.
 * @param textBecamePictures for a PDF made smaller: true if its text became part of pictures, so
 *   the screen says it may not be selectable (PRD F11).
 */
@Serializable
data class DoneDestination(
    val documentId: Long,
    val sizeBeforeBytes: Long? = null,
    val textBecamePictures: Boolean = false,
)

/**
 * Opens the Done screen for a saved PDF. Every screen between Home and this one is closed, so the
 * phone's Back button goes straight to Home: the PDF is saved, and going back to the photos would
 * only invite making it twice. See [DoneDestination] for the other values.
 */
fun NavController.navigateToDone(
    documentId: Long,
    sizeBeforeBytes: Long? = null,
    textBecamePictures: Boolean = false,
) {
    navigate(DoneDestination(documentId, sizeBeforeBytes, textBecamePictures)) {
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
        val destination = backStackEntry.toRoute<DoneDestination>()
        DoneRoute(
            documentId = destination.documentId,
            madeSmaller = destination.sizeBeforeBytes?.let {
                MadeSmaller(
                    sizeBeforeBytes = it,
                    textBecamePictures = destination.textBecamePictures,
                )
            },
            onMakeAnother = onMakeAnother,
            onPdfOpen = onPdfOpen,
        )
    }
}
