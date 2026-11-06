package io.github.zav.pdfbanao.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import io.github.zav.pdfbanao.feature.create.navigation.HomeDestination
import io.github.zav.pdfbanao.feature.create.navigation.arrangePagesScreen
import io.github.zav.pdfbanao.feature.create.navigation.doneScreen
import io.github.zav.pdfbanao.feature.create.navigation.homeScreen
import io.github.zav.pdfbanao.feature.create.navigation.navigateToArrangePages
import io.github.zav.pdfbanao.feature.create.navigation.navigateToDone

/** The app's navigation map. Every screen of every feature is added here. */
@Composable
fun PdfBanaoNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = HomeDestination,
        modifier = modifier,
    ) {
        homeScreen(onPhotosPick = navController::navigateToArrangePages)
        arrangePagesScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        doneScreen(onMakeAnother = {
            navController.popBackStack<HomeDestination>(inclusive = false)
        })
    }
}
