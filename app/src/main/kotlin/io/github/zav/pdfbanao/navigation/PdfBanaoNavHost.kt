package io.github.zav.pdfbanao.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import io.github.zav.pdfbanao.feature.create.navigation.HomeDestination
import io.github.zav.pdfbanao.feature.create.navigation.arrangePagesScreen
import io.github.zav.pdfbanao.feature.create.navigation.doneScreen
import io.github.zav.pdfbanao.feature.create.navigation.homeScreen
import io.github.zav.pdfbanao.feature.create.navigation.idCardScreen
import io.github.zav.pdfbanao.feature.create.navigation.navigateToArrangePages
import io.github.zav.pdfbanao.feature.create.navigation.navigateToDone
import io.github.zav.pdfbanao.feature.create.navigation.navigateToIdCard
import kotlinx.coroutines.flow.Flow

/**
 * The app's navigation map. Every screen of every feature is added here.
 *
 * @param sharedPhotos photos other apps share with the app ("Share → PDF Banao", PRD F7). Each
 *   share opens the Arrange pages screen with them, on top of Home.
 */
@Composable
fun PdfBanaoNavHost(
    sharedPhotos: Flow<List<String>>,
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = HomeDestination,
        modifier = modifier,
    ) {
        homeScreen(
            onPhotosPick = navController::navigateToArrangePages,
            onIdCardOpen = navController::navigateToIdCard,
        )
        arrangePagesScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        idCardScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        doneScreen(onMakeAnother = {
            navController.popBackStack<HomeDestination>(inclusive = false)
        })
    }
    LaunchedEffect(sharedPhotos) {
        sharedPhotos.collect(navController::navigateToArrangePages)
    }
}
