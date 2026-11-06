package io.github.zav.pdfbanao.feature.create.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import io.github.zav.pdfbanao.feature.create.idcard.IdCardRoute
import kotlinx.serialization.Serializable

/** Navigation address of the ID card screen (PRD F8). */
@Serializable
data object IdCardDestination

/** Opens the ID card screen. */
fun NavController.navigateToIdCard() {
    navigate(IdCardDestination)
}

/**
 * Adds the ID card screen to the app's navigation map.
 *
 * @param onPdfSave called with the new PDF's id in My PDFs once it is saved, to open the Done
 *   screen.
 */
fun NavGraphBuilder.idCardScreen(
    onBack: () -> Unit,
    onPdfSave: (documentId: Long) -> Unit,
) {
    composable<IdCardDestination> {
        IdCardRoute(onBack = onBack, onPdfSave = onPdfSave)
    }
}
