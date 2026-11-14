package io.github.zav.pdfbanao.feature.tools.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.feature.tools.PdfTool
import io.github.zav.pdfbanao.feature.tools.pick.PickPdfsRoute
import kotlinx.serialization.Serializable

/** Navigation address of a tool's "pick your PDF" step (PRD §5). */
@Serializable
data class PickPdfsDestination(
    val tool: PdfTool,
)

/** Starts [tool]: its first step, picking the PDF(s) to work on. */
fun NavController.navigateToPickPdfs(tool: PdfTool) {
    navigate(PickPdfsDestination(tool))
}

/**
 * Adds the "pick your PDF" step to the app's navigation map.
 *
 * @param onPick goes on to the tool's own screen with the picked PDFs' ids in My PDFs.
 */
fun NavGraphBuilder.pickPdfsScreen(
    onBack: () -> Unit,
    onPick: (tool: PdfTool, documentIds: List<Long>) -> Unit,
) {
    composable<PickPdfsDestination> { backStackEntry ->
        val tool = backStackEntry.toRoute<PickPdfsDestination>().tool
        PickPdfsRoute(
            tool = tool,
            onBack = onBack,
            onPick = { ids -> onPick(tool, ids) },
        )
    }
}
