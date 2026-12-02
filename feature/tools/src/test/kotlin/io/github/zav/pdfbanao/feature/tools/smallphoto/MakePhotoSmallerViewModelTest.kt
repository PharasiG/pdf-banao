package io.github.zav.pdfbanao.feature.tools.smallphoto

import androidx.lifecycle.SavedStateHandle
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.MakePhotoSmaller
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.PdfFileState
import io.github.zav.pdfbanao.core.data.PdfFiles
import io.github.zav.pdfbanao.core.data.PhotoDetails
import io.github.zav.pdfbanao.core.data.PhotoSize
import io.github.zav.pdfbanao.core.data.PhotoSizeUnit
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.CropRect
import io.github.zav.pdfbanao.core.model.PageFilter
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.feature.tools.MainDispatcherRule
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MakePhotoSmallerViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val maker = FakeMakePhotoSmaller()
    private val photoUri = "content://media/picker/photo/1"

    private fun TestScope.viewModel(): MakePhotoSmallerViewModel = MakePhotoSmallerViewModel(
        savedStateHandle = SavedStateHandle(),
        makePhotoSmaller = maker,
        files = FakeFiles(),
        jobRunner = JobRunner(backgroundScope),
        storagePermission = object : StoragePermission {
            override fun missingPermission(): String? = null
        },
    ).also { runCurrent() }

    private fun MakePhotoSmallerViewModel.pick() {
        onEvent(MakePhotoSmallerEvent.PickerOpened)
        onEvent(MakePhotoSmallerEvent.PhotoPick(photoUri))
    }

    @Test
    fun startsWithoutAPhotoAndUnder50Kb() = runTest {
        val state = viewModel().state.value

        assertNull(state.photo)
        assertFalse(state.choices.askedForPhoto)
        assertEquals(PhotoTarget.Under50, state.choices.target)
        assertFalse(state.canStart)
    }

    @Test
    fun aPickedPhotoShowsHowBigItIs() = runTest {
        val viewModel = viewModel()

        viewModel.pick()
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.choices.askedForPhoto)
        assertEquals(PageSource(photoUri), state.photo)
        assertEquals(2_600_000L, state.photoSizeBytes)
        assertTrue(state.canStart)
    }

    @Test
    fun turnAndCropChangeThePhoto() = runTest {
        val viewModel = viewModel()
        viewModel.pick()
        val crop = CropRect(0.1f, 0.2f, 0.9f, 0.8f)

        viewModel.onEvent(MakePhotoSmallerEvent.TurnClick)
        viewModel.onEvent(MakePhotoSmallerEvent.CropClick)
        assertTrue(viewModel.state.value.showCrop)
        viewModel.onEvent(MakePhotoSmallerEvent.CropDone(crop))

        val photo = viewModel.state.value.photo!!
        assertEquals(90, photo.rotation)
        assertEquals(crop, photo.crop)
        assertFalse(viewModel.state.value.showCrop)
    }

    @Test
    fun startMakesItUnderTheChosenSizeAndOpensPhotosSaved() = runTest {
        val viewModel = viewModel()
        viewModel.pick()
        viewModel.onEvent(MakePhotoSmallerEvent.TargetChange(PhotoTarget.Under20))

        viewModel.onEvent(MakePhotoSmallerEvent.StartClick)
        runCurrent()

        assertEquals(Triple(PageSource(photoUri), 20_000L, null), maker.asked)
        assertEquals(maker.made, viewModel.job.value.savedPhotos)
    }

    @Test
    fun whitePaperMakesTheSignatureBlackAndWhite() = runTest {
        val viewModel = viewModel()
        viewModel.pick()

        viewModel.onEvent(MakePhotoSmallerEvent.WhitePaperChange(true))
        viewModel.onEvent(MakePhotoSmallerEvent.StartClick)
        runCurrent()

        assertEquals(PageFilter.BlackAndWhite, maker.asked?.first?.filter)
    }

    @Test
    fun anExactSizeNeedsBothSides() = runTest {
        val viewModel = viewModel()
        viewModel.pick()

        viewModel.onEvent(MakePhotoSmallerEvent.ExactSizeChange(true))
        viewModel.onEvent(MakePhotoSmallerEvent.WidthChange("3,5"))
        assertTrue(viewModel.state.value.isExactSizeMissing)
        assertFalse(viewModel.state.value.canStart)
        viewModel.onEvent(MakePhotoSmallerEvent.HeightChange("4.5"))
        viewModel.onEvent(MakePhotoSmallerEvent.UnitChange(PhotoSizeUnit.Centimetres))
        viewModel.onEvent(MakePhotoSmallerEvent.StartClick)
        runCurrent()

        assertEquals(PhotoSize(3.5f, 4.5f, PhotoSizeUnit.Centimetres), maker.asked?.third)
    }

    @Test
    fun theOptionsOpenAndClose() = runTest {
        val viewModel = viewModel()

        viewModel.onEvent(MakePhotoSmallerEvent.OptionsClick)
        assertTrue(viewModel.state.value.showOptions)
        viewModel.onEvent(MakePhotoSmallerEvent.OptionsDismiss)

        assertFalse(viewModel.state.value.showOptions)
    }

    private class FakeMakePhotoSmaller : MakePhotoSmaller {
        var asked: Triple<PageSource, Long, PhotoSize?>? = null
        val made = PagePhotos(
            folderName = "Small photos",
            photos = listOf(PagePhoto("content://media/small/1", PagePhoto.NOT_A_PAGE)),
            madeSmaller = PhotoDetails(sizeBytes = 48_000, widthPx = 600, heightPx = 800),
        )

        override suspend fun makeSmaller(
            photo: PageSource,
            maxBytes: Long,
            exactSize: PhotoSize?,
        ): PagePhotos {
            asked = Triple(photo, maxBytes, exactSize)
            return made
        }
    }

    private class FakeFiles : PdfFiles {
        override suspend fun stateOf(uri: String): PdfFileState =
            PdfFileState("IMG_1.jpg", 2_600_000)

        override fun keep(uri: String): Boolean = error("Not used by these tests")

        override fun letGo(uri: String) = error("Not used by these tests")

        override suspend fun copy(
            uri: String,
            to: File,
        ) = error("Not used by these tests")
    }
}
