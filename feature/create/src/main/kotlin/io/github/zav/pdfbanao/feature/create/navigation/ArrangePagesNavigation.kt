package io.github.zav.pdfbanao.feature.create.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.feature.create.arrange.ArrangePagesRoute
import io.github.zav.pdfbanao.feature.create.arrange.MAX_PHOTOS
import kotlinx.serialization.Serializable

/**
 * Navigation address of the Arrange pages screen (PRD F3).
 *
 * @param photoUris the picked photos' addresses (content URIs), in page order. Navigation keeps
 *   them, so they come back if Android closes the app in the background and the user returns.
 * @param fromPhotoPicker true if the user picked [photoUris] in the photo picker (not scanned or
 *   shared): on phones whose picker doesn't keep the tap order, the screen puts them in the order
 *   they were taken first (question 11).
 */
@Serializable
data class ArrangePagesDestination(
    val photoUris: List<String>,
    val fromPhotoPicker: Boolean = false,
)

/**
 * Opens the Arrange pages screen with these photos as its pages. Only the first [MAX_PHOTOS] can
 * be pages: one more is kept so the screen can say the others were left out, and the rest are
 * dropped here, so a share of thousands of photos can't make the saved screen too big.
 *
 * @param fromPhotoPicker see [ArrangePagesDestination.fromPhotoPicker].
 */
fun NavController.navigateToArrangePages(
    photoUris: List<String>,
    fromPhotoPicker: Boolean = false,
) {
    navigate(ArrangePagesDestination(photoUris.take(MAX_PHOTOS + 1), fromPhotoPicker))
}

/**
 * Adds the Arrange pages screen to the app's navigation map.
 *
 * @param onPdfSave called with the new PDF's id in My PDFs once it is saved, to open the Done
 *   screen.
 */
fun NavGraphBuilder.arrangePagesScreen(
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
) {
    composable<ArrangePagesDestination> { backStackEntry ->
        val destination = backStackEntry.toRoute<ArrangePagesDestination>()
        ArrangePagesRoute(
            photoUris = destination.photoUris,
            fromPhotoPicker = destination.fromPhotoPicker,
            onBack = onBack,
            onPdfSave = onPdfSave,
        )
    }
}
