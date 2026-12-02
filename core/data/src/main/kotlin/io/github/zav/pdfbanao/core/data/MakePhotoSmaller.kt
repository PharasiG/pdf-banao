package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.image.PhotoShrinker
import io.github.zav.pdfbanao.core.image.ShrinkResult
import io.github.zav.pdfbanao.core.model.PageSource
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** "Make photo smaller" (task 5b.6, PRD F19): a photo as a small JPEG for a form or a website. */
interface MakePhotoSmaller {
    /**
     * Makes [photo] (turned, cut and coloured as the user chose) a JPEG of at most [maxBytes], of
     * [exactSize] if given, and saves it in `Pictures/PDF Banao/Small photos/` as
     * "Photo_27-Nov-2026_14-30.jpg". The photo itself doesn't change. Run it with [JobRunner].
     *
     * @return the saved photo ([PagePhoto.NOT_A_PAGE]), with its size in bytes and pixels.
     * @throws TargetSizeNotReachedException if even the smallest try is bigger than [maxBytes]: the
     *   user is told the smallest possible size.
     */
    suspend fun makeSmaller(
        photo: PageSource,
        maxBytes: Long,
        exactSize: PhotoSize?,
    ): PagePhotos
}

/** An exact size a form asks for, like "200 × 230 pixels" or "3.5 × 4.5 cm". */
data class PhotoSize(
    val width: Float,
    val height: Float,
    val unit: PhotoSizeUnit,
) {
    /** The width in pixels: cm are turned into pixels at [DOTS_PER_INCH]. */
    val widthPx: Int get() = toPixels(width)

    val heightPx: Int get() = toPixels(height)

    /** True if both sides are a usable number of pixels. */
    val isValid: Boolean get() = widthPx in 1..MAX_PIXELS && heightPx in 1..MAX_PIXELS

    private fun toPixels(side: Float): Int = when (unit) {
        PhotoSizeUnit.Pixels -> side.roundToInt()
        PhotoSizeUnit.Centimetres -> (side / CM_PER_INCH * DOTS_PER_INCH).roundToInt()
    }

    companion object {
        /**
         * A size in cm becomes pixels at 300 dots per inch, the usual print sharpness (3.5 cm is
         * 413 pixels), and the JPEG says 300 DPI, so it prints at that size.
         */
        const val DOTS_PER_INCH = 300

        /** No side more than this: far more than any form asks for. */
        const val MAX_PIXELS = 4000

        private const val CM_PER_INCH = 2.54f
    }
}

enum class PhotoSizeUnit { Pixels, Centimetres }

/** [MakePhotoSmaller] with [PhotoShrinker], a work folder from [FileStore], saved by [PhotoFolder]. */
internal class WorkFolderMakePhotoSmaller @Inject constructor(
    private val shrinker: PhotoShrinker,
    private val fileStore: FileStore,
    private val photoFolder: PhotoFolder,
    private val clock: Clock,
) : MakePhotoSmaller {
    override suspend fun makeSmaller(
        photo: PageSource,
        maxBytes: Long,
        exactSize: PhotoSize?,
    ): PagePhotos = withContext(Dispatchers.IO) {
        require(exactSize == null || exactSize.isValid) { "Not a usable size: $exactSize" }
        val result = shrinker.shrink(
            photo = photo,
            maxBytes = maxBytes,
            exactWidth = exactSize?.widthPx,
            exactHeight = exactSize?.heightPx,
            dotsPerInch = exactSize?.takeIf { it.unit == PhotoSizeUnit.Centimetres }
                ?.let { PhotoSize.DOTS_PER_INCH },
        )
        val fits = when (result) {
            is ShrinkResult.Fits -> result

            is ShrinkResult.TooBig -> throw TargetSizeNotReachedException(
                targetBytes = maxBytes,
                smallestBytes = result.smallestBytes,
                fromPhotos = false,
            )
        }
        val workFolder = fileStore.newWorkFolder()
        try {
            val file = File(workFolder, WORK_FILE_NAME)
            file.writeBytes(fits.jpeg)
            val name = PdfNames.defaultPhotoName(LocalDateTime.now(clock))
            val saved = photoFolder.saveInto(FOLDER_NAME, file, name)
            PagePhotos(
                folderName = saved.folderName,
                photos = listOf(PagePhoto(saved.uris.single(), PagePhoto.NOT_A_PAGE)),
                madeSmaller = PhotoDetails(fits.jpeg.size.toLong(), fits.width, fits.height),
            )
        } finally {
            // Saved, failed or cancelled: the work folder is no longer needed (ARCHITECTURE §6).
            withContext(NonCancellable) { fileStore.deleteWorkFolder(workFolder) }
        }
    }

    private companion object {
        const val WORK_FILE_NAME = "small.jpg"

        /** Not translated: it is a real folder name, like "PDF Banao". */
        const val FOLDER_NAME = "Small photos"
    }
}
