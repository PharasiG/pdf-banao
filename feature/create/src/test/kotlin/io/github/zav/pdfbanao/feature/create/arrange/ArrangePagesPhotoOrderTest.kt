package io.github.zav.pdfbanao.feature.create.arrange

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.feature.create.FakePickedPhotoOrder
import io.github.zav.pdfbanao.feature.create.FakeSettingsRepository
import io.github.zav.pdfbanao.feature.create.MainDispatcherRule
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The order of picked photos on Arrange pages (question 11): phones with Android's older file
 * picker get them in the order they were taken; scanned and shared photos keep their order.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ArrangePagesPhotoOrderTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val photoOrder = FakePickedPhotoOrder()

    private fun TestScope.viewModel(
        photoUris: List<String>,
        fromPhotoPicker: Boolean = true,
    ) = ArrangePagesViewModel(
        photoUris,
        fromPhotoPicker,
        SavedStateHandle(),
        JobRunner(backgroundScope),
        FakePhotosToPdf(),
        FakeEstimator(),
        FakeScanFiles(),
        photoOrder,
        FakeStoragePermission(),
        Clock.fixed(Instant.parse("2026-10-16T14:30:00Z"), ZoneOffset.UTC),
        FakeSettingsRepository(),
    )

    private val ArrangePagesViewModel.photoUris: List<String>
        get() = state.value.pages.map { it.source.photoUri }

    @Test
    fun photosFromTheOlderFilePickerArePutInTheOrderTheyWereTaken() = runTest {
        photoOrder.keepsTapOrder = false
        val wait = CompletableDeferred<Unit>()
        photoOrder.wait = wait
        val picked = listOf("content://photo/c", "content://photo/a", "content://photo/b")

        val viewModel = viewModel(picked)
        runCurrent()
        assertTrue(viewModel.state.value.isOrderingPhotos)

        wait.complete(Unit)
        runCurrent()

        assertFalse(viewModel.state.value.isOrderingPhotos)
        assertEquals(
            listOf("content://photo/a", "content://photo/b", "content://photo/c"),
            viewModel.photoUris,
        )
    }

    @Test
    fun scannedOrSharedPhotosKeepTheirOrderEvenWithTheOlderFilePicker() = runTest {
        photoOrder.keepsTapOrder = false
        val scans = listOf("content://scan/c", "content://scan/a")

        val viewModel = viewModel(scans, fromPhotoPicker = false)
        runCurrent()

        assertFalse(viewModel.state.value.isOrderingPhotos)
        assertEquals(scans, viewModel.photoUris)
        assertEquals(emptyList<List<String>>(), photoOrder.ordered)
    }

    @Test
    fun photosAddedFromTheOlderFilePickerArePutInOrderAtTheEnd() = runTest {
        photoOrder.keepsTapOrder = false
        val viewModel = viewModel(listOf("content://photo/z"))
        runCurrent()

        viewModel.onEvent(
            ArrangePagesEvent.PhotosAdd(
                listOf("content://new/2", "content://new/1"),
                fromPhotoPicker = true,
            ),
        )
        runCurrent()
        // Pages scanned with "Add more" stay in the order they were scanned.
        viewModel.onEvent(
            ArrangePagesEvent.PhotosAdd(listOf("content://scan/2", "content://scan/1")),
        )

        assertFalse(viewModel.state.value.isOrderingPhotos)
        assertEquals(
            listOf(
                "content://photo/z",
                "content://new/1",
                "content://new/2",
                "content://scan/2",
                "content://scan/1",
            ),
            viewModel.photoUris,
        )
    }

    @Test
    fun photosAddedFromThePhotoPickerKeepTheOrderTheyWereTapped() = runTest {
        val viewModel = viewModel(listOf("content://photo/z"))

        viewModel.onEvent(
            ArrangePagesEvent.PhotosAdd(
                listOf("content://new/2", "content://new/1"),
                fromPhotoPicker = true,
            ),
        )

        assertFalse(viewModel.state.value.isOrderingPhotos)
        assertEquals(
            listOf("content://photo/z", "content://new/2", "content://new/1"),
            viewModel.photoUris,
        )
    }
}
