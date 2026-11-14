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
import io.github.zav.pdfbanao.feature.library.navigation.libraryScreen
import io.github.zav.pdfbanao.feature.library.navigation.navigateToLibrary
import io.github.zav.pdfbanao.feature.settings.navigation.navigateToSettings
import io.github.zav.pdfbanao.feature.settings.navigation.settingsScreen
import io.github.zav.pdfbanao.feature.viewer.navigation.navigateToViewer
import io.github.zav.pdfbanao.feature.viewer.navigation.navigateToViewerFromAnotherApp
import io.github.zav.pdfbanao.feature.viewer.navigation.viewerScreen
import kotlinx.coroutines.flow.Flow

/**
 * The app's navigation map. Every screen of every feature is added here.
 *
 * @param sharedPhotos photos other apps share with the app ("Share → PDF Banao", PRD F7). Each
 *   share opens the Arrange pages screen with them, on top of Home.
 * @param sharedPdfs PDFs other apps open with the app or share with it ("Open with PDF Banao",
 *   task 3.4). Each one opens in the viewer, on top of the screen shown.
 */
@Composable
fun PdfBanaoNavHost(
    sharedPhotos: Flow<List<String>>,
    sharedPdfs: Flow<String>,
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
            onSettingsOpen = navController::navigateToSettings,
            onMyPdfsOpen = navController::navigateToLibrary,
            onPdfOpen = navController::navigateToViewer,
        )
        arrangePagesScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        idCardScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        settingsScreen(onBack = navController::popBackStack)
        libraryScreen(
            onBack = navController::popBackStack,
            onPdfOpen = navController::navigateToViewer,
        )
        viewerScreen(onBack = navController::popBackStack)
        doneScreen(
            onMakeAnother = { navController.popBackStack<HomeDestination>(inclusive = false) },
            onPdfOpen = navController::navigateToViewer,
        )
    }
    LaunchedEffect(sharedPhotos) {
        sharedPhotos.collect(navController::navigateToArrangePages)
    }
    LaunchedEffect(sharedPdfs) {
        sharedPdfs.collect(navController::navigateToViewerFromAnotherApp)
    }
}
