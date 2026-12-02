package io.github.zav.pdfbanao.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import io.github.zav.pdfbanao.core.ui.component.ToolLook
import io.github.zav.pdfbanao.feature.create.home.HomeButton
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
import io.github.zav.pdfbanao.feature.settings.navigation.licensesScreen
import io.github.zav.pdfbanao.feature.settings.navigation.navigateToLicenses
import io.github.zav.pdfbanao.feature.settings.navigation.navigateToSettings
import io.github.zav.pdfbanao.feature.settings.navigation.settingsScreen
import io.github.zav.pdfbanao.feature.tools.PdfTool
import io.github.zav.pdfbanao.feature.tools.navigation.navigateToMakePhotoSmaller
import io.github.zav.pdfbanao.feature.tools.navigation.navigateToTool
import io.github.zav.pdfbanao.feature.tools.navigation.toolScreens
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
            onToolOpen = navController::openHomeTool,
        )
        arrangePagesScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        idCardScreen(
            onBack = navController::popBackStack,
            onPdfSave = navController::navigateToDone,
        )
        settingsScreen(
            onBack = navController::popBackStack,
            onLicensesOpen = navController::navigateToLicenses,
        )
        licensesScreen(onBack = navController::popBackStack)
        libraryScreen(
            onBack = navController::popBackStack,
            onPdfOpen = navController::navigateToViewer,
        )
        viewerScreen(
            onBack = navController::popBackStack,
            onToolOpen = { tool, documentId ->
                tool.pdfTool()?.let { navController.navigateToTool(it, documentId) }
            },
        )
        toolScreens(
            navController = navController,
            onPdfSave = navController::navigateToDone,
            onSmallerPdfSave = navController::navigateToDone,
            onPdfOpen = navController::navigateToViewer,
            onHome = { navController.popBackStack<HomeDestination>(inclusive = false) },
        )
        doneScreen(
            onMakeAnother = { navController.popBackStack<HomeDestination>(inclusive = false) },
            onPdfOpen = navController::navigateToViewer,
        )
    }
    LaunchedEffect(sharedPhotos) {
        sharedPhotos.collect { navController.navigateToArrangePages(it) }
    }
    LaunchedEffect(sharedPdfs) {
        sharedPdfs.collect(navController::navigateToViewerFromAnotherApp)
    }
}

/** Opens the tool of a Home tile: Make photo smaller, or a PDF tool at its pick step. */
private fun NavController.openHomeTool(button: HomeButton) {
    if (button == HomeButton.MakePhotoSmaller) {
        navigateToMakePhotoSmaller()
    } else {
        button.pdfTool()?.let(::navigateToTool)
    }
}

/** The PDF tool a tool's look stands for, or null for one that isn't a PDF tool (ID card). */
private fun ToolLook.pdfTool(): PdfTool? = when (this) {
    ToolLook.MakeSmaller -> PdfTool.MakeSmaller
    ToolLook.Join -> PdfTool.Join
    ToolLook.ArrangePages -> PdfTool.ArrangePages
    ToolLook.TakeOutPages -> PdfTool.TakeOutPages
    ToolLook.RemovePages -> PdfTool.RemovePages
    ToolLook.PdfToPhotos -> PdfTool.PdfToPhotos
    ToolLook.Lock -> PdfTool.Lock
    ToolLook.Unlock -> PdfTool.Unlock
    ToolLook.Sign -> PdfTool.Sign
    ToolLook.WriteOnCopies -> PdfTool.WriteOnCopies
    ToolLook.PageNumbers -> PdfTool.PageNumbers
    ToolLook.IdCard, ToolLook.MakePhotoSmaller -> null
}

/** The tool a Home tile opens, or null for a tile that isn't a PDF tool. */
private fun HomeButton.pdfTool(): PdfTool? = when (this) {
    HomeButton.MakeSmaller -> PdfTool.MakeSmaller

    HomeButton.Join -> PdfTool.Join

    HomeButton.TakeOutPages -> PdfTool.TakeOutPages

    HomeButton.RemovePages -> PdfTool.RemovePages

    HomeButton.ArrangePages -> PdfTool.ArrangePages

    HomeButton.PdfToPhotos -> PdfTool.PdfToPhotos

    HomeButton.Lock -> PdfTool.Lock

    HomeButton.Unlock -> PdfTool.Unlock

    HomeButton.Sign -> PdfTool.Sign

    HomeButton.WriteOnCopies -> PdfTool.WriteOnCopies

    HomeButton.PageNumbers -> PdfTool.PageNumbers

    HomeButton.PhotosToPdf, HomeButton.Scan, HomeButton.MyPdfs, HomeButton.IdCard,
    HomeButton.MakePhotoSmaller, HomeButton.Settings,
    -> null
}
