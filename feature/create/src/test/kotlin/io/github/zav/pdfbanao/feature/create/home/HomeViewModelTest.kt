package io.github.zav.pdfbanao.feature.create.home

import io.github.zav.pdfbanao.feature.create.FakeDocumentRepository
import io.github.zav.pdfbanao.feature.create.FakeDocumentRepository.Companion.pdf
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val documents = FakeDocumentRepository()

    private fun TestScope.viewModel(): HomeViewModel = HomeViewModel(documents).also {
        runCurrent()
    }

    @Test
    fun recentPdfsAreTheThreeNewest() = runTest {
        documents.documents.value = listOf(pdf(5), pdf(4), pdf(3), pdf(2), pdf(1))

        val viewModel = viewModel()

        assertEquals(listOf(pdf(5), pdf(4), pdf(3)), viewModel.state.value.recentPdfs)
    }

    @Test
    fun recentPdfsFollowTheList() = runTest {
        val viewModel = viewModel()

        documents.documents.value = listOf(pdf(1))
        runCurrent()

        assertEquals(listOf(pdf(1)), viewModel.state.value.recentPdfs)
    }

    @Test
    fun eachTimeHomeShowsTheListIsCheckedAgainstThePhone() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.Resumed)
        runCurrent()
        viewModel.onEvent(HomeEvent.Resumed)
        runCurrent()

        assertEquals(2, documents.refreshCount)
    }

    @Test
    fun myPdfsOpensItsScreenOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.MyPdfs))
        assertTrue(viewModel.state.value.openMyPdfs)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.MyPdfsOpened)
        assertFalse(viewModel.state.value.openMyPdfs)
    }

    @Test
    fun startsWithDefaultState() = runTest {
        val viewModel = viewModel()

        assertEquals(HomeUiState(), viewModel.state.value)
    }

    @Test
    fun photosToPdfOpensThePhotoPickerInsteadOfComingSoon() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        assertTrue(viewModel.state.value.openPhotoPicker)
        assertFalse(viewModel.state.value.showComingSoon)
    }

    @Test
    fun photoPickerIsOpenedOnlyOnce() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        viewModel.onEvent(HomeEvent.PhotoPickerOpened)

        assertFalse(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun tappingPhotosToPdfAgainOpensThePickerAgain() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))
        viewModel.onEvent(HomeEvent.PhotoPickerOpened)

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        assertTrue(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun idCardOpensItsScreenOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.IdCard))
        assertTrue(viewModel.state.value.openIdCard)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.IdCardOpened)
        assertFalse(viewModel.state.value.openIdCard)
    }

    @Test
    fun settingsOpensItsScreenOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Settings))
        assertTrue(viewModel.state.value.openSettings)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.SettingsOpened)
        assertFalse(viewModel.state.value.openSettings)
    }

    @Test
    fun aBuiltToolOpensAndThenStops() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Join))
        assertEquals(HomeButton.Join, viewModel.state.value.openTool)
        assertFalse(viewModel.state.value.showComingSoon)
        viewModel.onEvent(HomeEvent.ToolOpened)

        assertEquals(null, viewModel.state.value.openTool)
    }

    @Test
    fun arrangePdfPagesOpensItsTool() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.ArrangePages))

        assertEquals(HomeButton.ArrangePages, viewModel.state.value.openTool)
        assertFalse(viewModel.state.value.showComingSoon)
    }

    @Test
    fun makePdfSmallerOpensItsTool() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.MakeSmaller))

        assertEquals(HomeButton.MakeSmaller, viewModel.state.value.openTool)
        assertFalse(viewModel.state.value.showComingSoon)
    }

    @Test
    fun lockAndRemovePasswordOpenTheirTools() = runTest {
        listOf(HomeButton.Lock, HomeButton.Unlock).forEach { button ->
            val viewModel = viewModel()

            viewModel.onEvent(HomeEvent.ButtonClick(button))

            assertEquals(button, viewModel.state.value.openTool)
            assertFalse(viewModel.state.value.showComingSoon)
        }
    }

    @Test
    fun everyOtherButtonShowsComingSoon() = runTest {
        val built = setOf(
            HomeButton.PhotosToPdf,
            HomeButton.Scan,
            HomeButton.IdCard,
            HomeButton.Settings,
            HomeButton.MyPdfs,
        ) + BUILT_TOOLS
        HomeButton.entries.filter { it !in built }.forEach { button ->
            val viewModel = viewModel()

            viewModel.onEvent(HomeEvent.ButtonClick(button))

            assertTrue("$button should show Coming soon", viewModel.state.value.showComingSoon)
            assertFalse("$button should not open the picker", viewModel.state.value.openPhotoPicker)
        }
    }

    @Test
    fun comingSoonGoesAwayAfterItWasShown() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.MyPdfs))

        viewModel.onEvent(HomeEvent.ComingSoonShown)

        assertFalse(viewModel.state.value.showComingSoon)
    }

    // Scan with camera (PRD F2)

    @Test
    fun scanOpensTheScannerOnce() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Scan))

        assertTrue(viewModel.state.value.openScanner)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.ScannerOpened)

        assertFalse(viewModel.state.value.openScanner)
    }

    @Test
    fun withoutTheScannerTheGalleryIsOffered() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Scan))
        viewModel.onEvent(HomeEvent.ScannerOpened)

        viewModel.onEvent(HomeEvent.ScannerUnavailable)

        assertTrue(viewModel.state.value.showScannerUnavailable)

        viewModel.onEvent(HomeEvent.PickFromGalleryClick)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertTrue(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun theScannerDialogCanBeClosed() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ScannerUnavailable)

        viewModel.onEvent(HomeEvent.ScannerUnavailableDismiss)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertFalse(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun tappingAgainAfterTheNoteShowsItAgain() = runTest {
        val viewModel = viewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Join))
        viewModel.onEvent(HomeEvent.ComingSoonShown)

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PdfToPhotos))

        assertTrue(viewModel.state.value.showComingSoon)
    }
}
