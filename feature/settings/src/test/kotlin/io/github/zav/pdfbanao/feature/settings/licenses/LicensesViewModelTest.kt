package io.github.zav.pdfbanao.feature.settings.licenses

import io.github.zav.pdfbanao.feature.settings.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

/** Settings → Open-source licenses (decision 032). */
@OptIn(ExperimentalCoroutinesApi::class)
class LicensesViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val apache =
        LicenseText("Apache License 2.0", "Licensed under the Apache License…", null)
    private val coil = OpenSourceLibrary("Coil", "3.6.3", listOf(apache))
    private val pdfBox = OpenSourceLibrary("PdfBox-Android", "2.0.27.0", listOf(apache))
    private val libraries = FakeOpenSourceLibraries(listOf(coil, pdfBox))

    @Test
    fun showsTheLibrariesItWasGiven() = runTest {
        val viewModel = LicensesViewModel(libraries)
        runCurrent()

        assertEquals(LicensesUiState(libraries = listOf(coil, pdfBox)), viewModel.state.value)
    }

    @Test
    fun aTapShowsTheLibrarysLicenseAndCloseHidesIt() = runTest {
        val viewModel = LicensesViewModel(libraries)
        runCurrent()

        viewModel.onEvent(LicensesEvent.LibraryClick(pdfBox))

        assertEquals(pdfBox, viewModel.state.value.shownLibrary)

        viewModel.onEvent(LicensesEvent.LicenseClose)

        assertNull(viewModel.state.value.shownLibrary)
    }

    @Test
    fun backChangesNothingHere() = runTest {
        val viewModel = LicensesViewModel(libraries)
        runCurrent()
        val before = viewModel.state.value

        viewModel.onEvent(LicensesEvent.BackClick)

        assertEquals(before, viewModel.state.value)
    }

    private class FakeOpenSourceLibraries(
        private val libraries: List<OpenSourceLibrary>,
    ) : OpenSourceLibraries {
        override suspend fun all(): List<OpenSourceLibrary> = libraries
    }
}
