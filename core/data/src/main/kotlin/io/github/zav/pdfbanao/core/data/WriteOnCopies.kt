package io.github.zav.pdfbanao.core.data

import android.graphics.Bitmap
import io.github.zav.pdfbanao.core.image.CopyMarkDrawing
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PageStamp
import io.github.zav.pdfbanao.core.pdf.PdfStamper
import java.io.File
import java.io.IOException
import java.time.Clock
import javax.inject.Inject

/** "Write on copies" (task 5b.8, PRD F21): words across every page, like on a photocopy. */
interface WriteOnCopies {
    /**
     * Makes a new PDF from [document] with [text] written across the middle of every page, see-
     * through so the page can still be read. The PDF itself doesn't change. The new PDF is named
     * after it, like "Aadhaar_copy.pdf", and saved like every new PDF ([NewPdfSaver]). Run it with
     * [JobRunner].
     *
     * @throws IllegalArgumentException if [text] is blank.
     */
    suspend fun write(
        document: PdfDocumentInfo,
        text: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/** [WriteOnCopies] with [CopyMarkDrawing] and [PdfStamper], saved by [NewPdfSaver]. */
internal class StamperWriteOnCopies @Inject constructor(
    private val saver: NewPdfSaver,
    private val stamper: PdfStamper,
    private val clock: Clock,
) : WriteOnCopies {
    override suspend fun write(
        document: PdfDocumentInfo,
        text: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        require(text.isNotBlank()) { "Nothing to write" }
        return saver.makeAndSave(nameAfter(document, COPY_ENDING, clock)) { folder ->
            val words = File(folder, WORDS_FILE_NAME)
            val bitmap = CopyMarkDrawing.draw(text)
            try {
                words.outputStream().use {
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)) {
                        throw IOException("Could not write the words")
                    }
                }
            } finally {
                bitmap.recycle()
            }
            val file = File(folder, COPY_FILE_NAME)
            file.outputStream().buffered().use {
                stamper.stamp(
                    uri = document.uri,
                    stamps = List(document.pageCount) { page ->
                        PageStamp(page, words, ACROSS_THE_PAGE, opacity = OPACITY)
                    },
                    output = it,
                    workFolder = folder,
                    onProgress = onProgress,
                )
            }
            MadePdf(file, document.pageCount)
        }
    }

    private companion object {
        const val WORDS_FILE_NAME = "words.png"
        const val COPY_FILE_NAME = "copy.pdf"

        /** Not translated: it is part of a file name, like "_arranged" (decision 022). */
        const val COPY_ENDING = "_copy"

        /** See-through enough to read the page under it, dark enough to see at once. */
        const val OPACITY = 0.45f

        /** Most of the page, in the middle, with a margin all around. */
        val ACROSS_THE_PAGE = PagePlace.middle(widthShare = 0.85f, heightShare = 0.85f)

        /** PNG ignores the quality: it is always lossless. */
        const val PNG_QUALITY = 100
    }
}
