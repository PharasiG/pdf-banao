package io.github.zav.pdfbanao.feature.tools.navigation

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.PhotoDetails
import io.github.zav.pdfbanao.feature.tools.PdfTool
import io.github.zav.pdfbanao.feature.tools.arrange.ArrangePdfRoute
import io.github.zav.pdfbanao.feature.tools.copies.WriteOnCopiesRoute
import io.github.zav.pdfbanao.feature.tools.join.JoinRoute
import io.github.zav.pdfbanao.feature.tools.lock.LockRoute
import io.github.zav.pdfbanao.feature.tools.lock.UnlockRoute
import io.github.zav.pdfbanao.feature.tools.numbers.PageNumbersRoute
import io.github.zav.pdfbanao.feature.tools.photos.PdfToPhotosRoute
import io.github.zav.pdfbanao.feature.tools.photos.SavedPhotosRoute
import io.github.zav.pdfbanao.feature.tools.pick.PickPdfsRoute
import io.github.zav.pdfbanao.feature.tools.removepages.RemovePagesRoute
import io.github.zav.pdfbanao.feature.tools.saved.SavedPdfsRoute
import io.github.zav.pdfbanao.feature.tools.sign.SignRoute
import io.github.zav.pdfbanao.feature.tools.smaller.MakeSmallerRoute
import io.github.zav.pdfbanao.feature.tools.smallphoto.MakePhotoSmallerRoute
import io.github.zav.pdfbanao.feature.tools.takeout.TakeOutPagesRoute
import kotlinx.serialization.Serializable

/**
 * Navigation address of a tool's "pick your PDF" step (PRD §5).
 *
 * @param isAdding true when more PDFs are picked for a tool already open (Join's "Add PDFs"):
 *   they go back to it.
 */
@Serializable
data class PickPdfsDestination(
    val tool: PdfTool,
    val isAdding: Boolean = false,
)

/** Navigation address of Join PDFs (PRD F12), with the picked PDFs' ids in My PDFs, in order. */
@Serializable
data class JoinDestination(
    val documentIds: List<Long>,
)

/** Navigation address of Take out pages (PRD F13), with the PDF's id in My PDFs. */
@Serializable
data class TakeOutPagesDestination(
    val documentId: Long,
)

/** Navigation address of Remove pages (task 5b.4), with the PDF's id in My PDFs. */
@Serializable
data class RemovePagesDestination(
    val documentId: Long,
)

/** Navigation address of Arrange PDF pages (PRD F14), with the PDF's id in My PDFs. */
@Serializable
data class ArrangePdfDestination(
    val documentId: Long,
)

/** Navigation address of Make PDF smaller (PRD F11), with the PDF's id in My PDFs. */
@Serializable
data class MakeSmallerDestination(
    val documentId: Long,
)

/** Navigation address of Sign a PDF (task 5b.7), with the PDF's id in My PDFs. */
@Serializable
data class SignDestination(
    val documentId: Long,
)

/** Navigation address of Write on copies (task 5b.8), with the PDF's id in My PDFs. */
@Serializable
data class WriteOnCopiesDestination(
    val documentId: Long,
)

/** Navigation address of Add page numbers (task 5b.9), with the PDF's id in My PDFs. */
@Serializable
data class PageNumbersDestination(
    val documentId: Long,
)

/** Navigation address of Lock with password (PRD F15), with the PDF's id in My PDFs. */
@Serializable
data class LockDestination(
    val documentId: Long,
)

/** Navigation address of Remove password (PRD F15), with the locked PDF's id in My PDFs. */
@Serializable
data class UnlockDestination(
    val documentId: Long,
)

/** Navigation address of PDF to photos (PRD F16), with the PDF's id in My PDFs. */
@Serializable
data class PdfToPhotosDestination(
    val documentId: Long,
)

/** Navigation address of Make photo smaller (task 5b.6). It picks its photo itself. */
@Serializable
data object MakePhotoSmallerDestination

/**
 * Navigation address of the "photos saved" screen, after PDF to photos (decision 027) and Make
 * photo smaller (decision 037): the photos' folder in `Pictures/PDF Banao`, each photo's address
 * and page (from 0), in page order, and for a photo made smaller its size (bytes, pixels).
 */
@Serializable
data class SavedPhotosDestination(
    val folderName: String,
    val photoUris: List<String>,
    val pageIndexes: List<Int>,
    val sizeBytes: Long? = null,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
) {
    constructor(photos: PagePhotos) : this(
        folderName = photos.folderName,
        photoUris = photos.photos.map { it.uri },
        pageIndexes = photos.photos.map { it.pageIndex },
        sizeBytes = photos.madeSmaller?.sizeBytes,
        widthPx = photos.madeSmaller?.widthPx ?: 0,
        heightPx = photos.madeSmaller?.heightPx ?: 0,
    )

    val photos: PagePhotos
        get() = PagePhotos(
            folderName = folderName,
            photos = photoUris.zip(pageIndexes, ::PagePhoto),
            madeSmaller = sizeBytes?.let { PhotoDetails(it, widthPx, heightPx) },
        )
}

/** Navigation address of the "PDFs saved" screen, after a tool made several PDFs (decision 023). */
@Serializable
data class SavedPdfsDestination(
    val documentIds: List<Long>,
)

/** Where Join's "Add PDFs" leaves the picked PDFs' ids, in Join's own saved state. */
private const val ADDED_PDF_IDS = "added_pdf_ids"

/** Starts [tool] at its first step, picking the PDF(s) to work on. */
fun NavController.navigateToTool(tool: PdfTool) {
    navigate(PickPdfsDestination(tool))
}

/** Opens Make photo smaller, which starts with Android's photo picker (task 5b.6). */
fun NavController.navigateToMakePhotoSmaller() {
    navigate(MakePhotoSmallerDestination)
}

/**
 * Opens [tool] straight on the PDF [documentId] in My PDFs, without the pick step: the viewer's
 * "Tools for this PDF" (task 5b.5). Back returns to the screen below.
 */
fun NavController.navigateToTool(
    tool: PdfTool,
    documentId: Long,
) {
    openTool(tool, listOf(documentId))
}

/**
 * Adds every tool's screens to the app's navigation map: the "pick your PDF" step and each built
 * tool (decision 021).
 *
 * @param onPdfSave opens the Done screen for a tool's new PDF (by its id in My PDFs).
 * @param onSmallerPdfSave the same for a PDF made smaller, with its size before (null if
 *   unknown) and whether its text became pictures, which the Done screen says (PRD F11).
 * @param onPdfOpen opens a PDF (address, name) in the viewer.
 * @param onHome goes back to Home.
 */
fun NavGraphBuilder.toolScreens(
    navController: NavController,
    onPdfSave: (documentId: Long) -> Unit,
    onSmallerPdfSave: (
        documentId: Long,
        sizeBeforeBytes: Long?,
        textBecamePictures: Boolean,
    ) -> Unit,
    onPdfOpen: (uri: String, name: String) -> Unit,
    onHome: () -> Unit,
) {
    val showSaved = { ids: List<Long> -> navController.showSaved(ids, onPdfSave) }
    composable<PickPdfsDestination> { backStackEntry ->
        val destination = backStackEntry.toRoute<PickPdfsDestination>()
        PickPdfsRoute(
            tool = destination.tool,
            isAdding = destination.isAdding,
            onBack = navController::popBackStack,
            onPick = { ids -> navController.goOnWith(destination, ids) },
        )
    }
    composable<JoinDestination> { backStackEntry ->
        val handle = backStackEntry.savedStateHandle
        val added by handle.getStateFlow<LongArray?>(ADDED_PDF_IDS, null)
            .collectAsStateWithLifecycle()
        JoinRoute(
            documentIds = backStackEntry.toRoute<JoinDestination>().documentIds,
            addedPdfIds = added?.toList(),
            onAddedPdfsTake = { handle[ADDED_PDF_IDS] = null },
            onBack = navController::popBackStack,
            onAddPdfs = {
                navController.navigate(PickPdfsDestination(PdfTool.Join, isAdding = true))
            },
            onPdfsSave = showSaved,
        )
    }
    pageToolScreens(navController, showSaved)
    composable<MakeSmallerDestination> { backStackEntry ->
        MakeSmallerRoute(
            documentId = backStackEntry.toRoute<MakeSmallerDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfSave = onSmallerPdfSave,
        )
    }
    passwordToolScreens(navController, onPdfSave)
    pageWritingScreens(navController, showSaved)
    photoToolScreens(navController, onHome)
    composable<SavedPdfsDestination> { backStackEntry ->
        SavedPdfsRoute(
            documentIds = backStackEntry.toRoute<SavedPdfsDestination>().documentIds,
            onPdfOpen = onPdfOpen,
            onDone = onHome,
        )
    }
}

/** The tools that work on a PDF's pages: Take out pages, Remove pages and Arrange PDF pages. */
private fun NavGraphBuilder.pageToolScreens(
    navController: NavController,
    showSaved: (documentIds: List<Long>) -> Unit,
) {
    composable<TakeOutPagesDestination> { backStackEntry ->
        TakeOutPagesRoute(
            documentId = backStackEntry.toRoute<TakeOutPagesDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
    composable<RemovePagesDestination> { backStackEntry ->
        RemovePagesRoute(
            documentId = backStackEntry.toRoute<RemovePagesDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
    composable<ArrangePdfDestination> { backStackEntry ->
        ArrangePdfRoute(
            documentId = backStackEntry.toRoute<ArrangePdfDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
}

/** The tools that write on pages: Add page numbers, Write on copies, Sign a PDF (5b.7–5b.9). */
private fun NavGraphBuilder.pageWritingScreens(
    navController: NavController,
    showSaved: (documentIds: List<Long>) -> Unit,
) {
    composable<PageNumbersDestination> { backStackEntry ->
        PageNumbersRoute(
            documentId = backStackEntry.toRoute<PageNumbersDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
    composable<WriteOnCopiesDestination> { backStackEntry ->
        WriteOnCopiesRoute(
            documentId = backStackEntry.toRoute<WriteOnCopiesDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
    composable<SignDestination> { backStackEntry ->
        SignRoute(
            documentId = backStackEntry.toRoute<SignDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfsSave = showSaved,
        )
    }
}

/** Lock with password and Remove password (PRD F15, decision 026). */
private fun NavGraphBuilder.passwordToolScreens(
    navController: NavController,
    onPdfSave: (documentId: Long) -> Unit,
) {
    composable<LockDestination> { backStackEntry ->
        LockRoute(
            documentId = backStackEntry.toRoute<LockDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfSave = onPdfSave,
        )
    }
    composable<UnlockDestination> { backStackEntry ->
        UnlockRoute(
            documentId = backStackEntry.toRoute<UnlockDestination>().documentId,
            onBack = navController::popBackStack,
            onPdfSave = onPdfSave,
        )
    }
}

/**
 * PDF to photos, Make photo smaller, and their "photos saved" screen (PRD F16, decisions 027 and
 * 037).
 */
private fun NavGraphBuilder.photoToolScreens(
    navController: NavController,
    onHome: () -> Unit,
) {
    composable<PdfToPhotosDestination> { backStackEntry ->
        PdfToPhotosRoute(
            documentId = backStackEntry.toRoute<PdfToPhotosDestination>().documentId,
            onBack = navController::popBackStack,
            onPhotosSave = { photos ->
                // With Home below it, like the "PDFs saved" screen.
                navController.navigate(SavedPhotosDestination(photos)) {
                    popUpTo<PickPdfsDestination> { inclusive = true }
                }
            },
        )
    }
    composable<MakePhotoSmallerDestination> {
        MakePhotoSmallerRoute(
            onBack = navController::popBackStack,
            onPhotoSave = { photos ->
                // With Home below it: Back from "photos saved" goes Home, like after PDF to photos.
                navController.navigate(SavedPhotosDestination(photos)) {
                    popUpTo<MakePhotoSmallerDestination> { inclusive = true }
                }
            },
        )
    }
    composable<SavedPhotosDestination> { backStackEntry ->
        SavedPhotosRoute(
            photos = backStackEntry.toRoute<SavedPhotosDestination>().photos,
            onDone = onHome,
        )
    }
}

/** One new PDF: the Done screen. Several: the "PDFs saved" screen, with Home below it. */
private fun NavController.showSaved(
    documentIds: List<Long>,
    onPdfSave: (documentId: Long) -> Unit,
) {
    if (documentIds.size == 1) {
        onPdfSave(documentIds.single())
    } else {
        navigate(SavedPdfsDestination(documentIds)) {
            popUpTo<PickPdfsDestination> { inclusive = true }
        }
    }
}

/**
 * After the "pick your PDF" step: adding goes back to the open tool with the PDFs, otherwise the
 * tool's own screen opens. The pick step stays below it, so Back returns there.
 */
private fun NavController.goOnWith(
    picking: PickPdfsDestination,
    documentIds: List<Long>,
) {
    if (picking.isAdding) {
        previousBackStackEntry?.savedStateHandle?.set(ADDED_PDF_IDS, documentIds.toLongArray())
        popBackStack()
        return
    }
    openTool(picking.tool, documentIds)
}

/** Opens [tool]'s own screen with the PDFs [documentIds] (one, except for Join). */
private fun NavController.openTool(
    tool: PdfTool,
    documentIds: List<Long>,
) {
    when (tool) {
        PdfTool.Join -> navigate(JoinDestination(documentIds))
        PdfTool.TakeOutPages -> navigate(TakeOutPagesDestination(documentIds.single()))
        PdfTool.RemovePages -> navigate(RemovePagesDestination(documentIds.single()))
        PdfTool.ArrangePages -> navigate(ArrangePdfDestination(documentIds.single()))
        PdfTool.MakeSmaller -> navigate(MakeSmallerDestination(documentIds.single()))
        PdfTool.Lock -> navigate(LockDestination(documentIds.single()))
        PdfTool.Unlock -> navigate(UnlockDestination(documentIds.single()))
        PdfTool.Sign -> navigate(SignDestination(documentIds.single()))
        PdfTool.WriteOnCopies -> navigate(WriteOnCopiesDestination(documentIds.single()))
        PdfTool.PageNumbers -> navigate(PageNumbersDestination(documentIds.single()))
        PdfTool.PdfToPhotos -> navigate(PdfToPhotosDestination(documentIds.single()))
    }
}
