package io.github.zav.pdfbanao.feature.create.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeViewModelTest {
    @Test
    fun startsWithDefaultState() {
        val viewModel = HomeViewModel()

        assertEquals(HomeUiState(), viewModel.state.value)
    }

    @Test
    fun photosToPdfOpensThePhotoPickerInsteadOfComingSoon() {
        val viewModel = HomeViewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        assertTrue(viewModel.state.value.openPhotoPicker)
        assertFalse(viewModel.state.value.showComingSoon)
    }

    @Test
    fun photoPickerIsOpenedOnlyOnce() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        viewModel.onEvent(HomeEvent.PhotoPickerOpened)

        assertFalse(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun tappingPhotosToPdfAgainOpensThePickerAgain() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))
        viewModel.onEvent(HomeEvent.PhotoPickerOpened)

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.PhotosToPdf))

        assertTrue(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun idCardOpensItsScreenOnce() {
        val viewModel = HomeViewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.IdCard))
        assertTrue(viewModel.state.value.openIdCard)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.IdCardOpened)
        assertFalse(viewModel.state.value.openIdCard)
    }

    @Test
    fun settingsOpensItsScreenOnce() {
        val viewModel = HomeViewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Settings))
        assertTrue(viewModel.state.value.openSettings)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.SettingsOpened)
        assertFalse(viewModel.state.value.openSettings)
    }

    @Test
    fun everyOtherButtonShowsComingSoon() {
        val built = setOf(
            HomeButton.PhotosToPdf,
            HomeButton.Scan,
            HomeButton.IdCard,
            HomeButton.Settings,
        )
        HomeButton.entries.filter { it !in built }.forEach { button ->
            val viewModel = HomeViewModel()

            viewModel.onEvent(HomeEvent.ButtonClick(button))

            assertTrue("$button should show Coming soon", viewModel.state.value.showComingSoon)
            assertFalse("$button should not open the picker", viewModel.state.value.openPhotoPicker)
        }
    }

    @Test
    fun comingSoonGoesAwayAfterItWasShown() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.MyPdfs))

        viewModel.onEvent(HomeEvent.ComingSoonShown)

        assertFalse(viewModel.state.value.showComingSoon)
    }

    // Scan with camera (PRD F2)

    @Test
    fun scanOpensTheScannerOnce() {
        val viewModel = HomeViewModel()

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Scan))

        assertTrue(viewModel.state.value.openScanner)
        assertFalse(viewModel.state.value.showComingSoon)

        viewModel.onEvent(HomeEvent.ScannerOpened)

        assertFalse(viewModel.state.value.openScanner)
    }

    @Test
    fun withoutTheScannerTheGalleryIsOffered() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Scan))
        viewModel.onEvent(HomeEvent.ScannerOpened)

        viewModel.onEvent(HomeEvent.ScannerUnavailable)

        assertTrue(viewModel.state.value.showScannerUnavailable)

        viewModel.onEvent(HomeEvent.PickFromGalleryClick)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertTrue(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun theScannerDialogCanBeClosed() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ScannerUnavailable)

        viewModel.onEvent(HomeEvent.ScannerUnavailableDismiss)

        assertFalse(viewModel.state.value.showScannerUnavailable)
        assertFalse(viewModel.state.value.openPhotoPicker)
    }

    @Test
    fun tappingAgainAfterTheNoteShowsItAgain() {
        val viewModel = HomeViewModel()
        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Join))
        viewModel.onEvent(HomeEvent.ComingSoonShown)

        viewModel.onEvent(HomeEvent.ButtonClick(HomeButton.Lock))

        assertTrue(viewModel.state.value.showComingSoon)
    }
}
