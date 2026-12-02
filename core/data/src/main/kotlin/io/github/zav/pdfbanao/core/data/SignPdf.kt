package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.image.SignatureDrawing
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PagePlace
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.SignatureStroke
import io.github.zav.pdfbanao.core.pdf.PageStamp
import io.github.zav.pdfbanao.core.pdf.PdfStamper
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/** The signature the user drew: a see-through PNG of the ink, [widthPx] × [heightPx]. */
data class SavedSignature(
    val file: File,
    val widthPx: Int,
    val heightPx: Int,
    /** Changes with every new signature, so screens show the new picture, not an old one. */
    val savedAt: Long,
)

/**
 * The user's signature for "Sign a PDF" (decision 038), drawn once and kept on the phone, in the
 * app's own folder that other apps can't open and that is never backed up. It is used only when
 * the user signs a PDF.
 */
interface SignatureStore {
    /** The saved signature, or null before one is drawn (or after it is deleted). */
    val signature: StateFlow<SavedSignature?>

    /**
     * Saves [strokes], drawn with lines [inkWidth] pixels wide, as the signature, in place of
     * the one before.
     *
     * @throws IllegalArgumentException if there are no strokes.
     */
    suspend fun save(
        strokes: List<SignatureStroke>,
        inkWidth: Float,
    )

    suspend fun delete()
}

/** [SignatureStore] as `signature.png` in the app's folder that is never backed up. */
@Singleton
internal class FileSignatureStore @Inject constructor(
    @ApplicationContext context: Context,
) : SignatureStore {
    private val file = File(context.noBackupFilesDir, FILE_NAME)
    private val _signature = MutableStateFlow(read())
    override val signature: StateFlow<SavedSignature?> = _signature.asStateFlow()

    override suspend fun save(
        strokes: List<SignatureStroke>,
        inkWidth: Float,
    ) = withContext(Dispatchers.IO) {
        val bitmap = requireNotNull(SignatureDrawing.draw(strokes, inkWidth)) { "No signature" }
        // Written next to it first, then put in place, so a half-written file is never used.
        val part = File(file.parentFile, "$FILE_NAME.part")
        try {
            part.outputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, it)) {
                    throw IOException("Could not write the signature")
                }
            }
            if (!part.renameTo(file)) throw IOException("Could not save the signature")
        } finally {
            bitmap.recycle()
            part.delete()
        }
        _signature.value = read()
    }

    override suspend fun delete() = withContext(Dispatchers.IO) {
        file.delete()
        _signature.value = null
    }

    private fun read(): SavedSignature? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        if (file.isFile) BitmapFactory.decodeFile(file.path, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            SavedSignature(file, options.outWidth, options.outHeight, file.lastModified())
        } else {
            null
        }
    }

    private companion object {
        const val FILE_NAME = "signature.png"

        /** PNG ignores the quality: it is always lossless. */
        const val PNG_QUALITY = 100
    }
}

/** "Sign a PDF" (task 5b.7, PRD F20): a new PDF with the user's signature on a page. */
interface SignPdf {
    /**
     * Makes a new PDF from [document] with the saved signature at [place] on page [pageIndex]
     * (from 0). The PDF itself doesn't change. The new PDF is named after it, like
     * "Bills_signed.pdf", and saved like every new PDF ([NewPdfSaver]). Run it with [JobRunner].
     *
     * @throws IllegalStateException if no signature is saved.
     */
    suspend fun sign(
        document: PdfDocumentInfo,
        pageIndex: Int,
        place: PagePlace,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/** [SignPdf] with [PdfStamper], saved by [NewPdfSaver]. */
internal class StamperSignPdf @Inject constructor(
    private val saver: NewPdfSaver,
    private val stamper: PdfStamper,
    private val signatures: SignatureStore,
    private val clock: Clock,
) : SignPdf {
    override suspend fun sign(
        document: PdfDocumentInfo,
        pageIndex: Int,
        place: PagePlace,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        val signature = checkNotNull(signatures.signature.value) { "No signature saved" }
        return saver.makeAndSave(nameAfter(document, SIGNED_ENDING, clock)) { folder ->
            val file = File(folder, SIGNED_FILE_NAME)
            file.outputStream().buffered().use {
                stamper.stamp(
                    uri = document.uri,
                    stamps = listOf(PageStamp(pageIndex, signature.file, place)),
                    output = it,
                    workFolder = folder,
                    onProgress = onProgress,
                )
            }
            MadePdf(file, document.pageCount)
        }
    }

    private companion object {
        const val SIGNED_FILE_NAME = "signed.pdf"

        /** Not translated: it is part of a file name, like "_arranged" (decision 022). */
        const val SIGNED_ENDING = "_signed"
    }
}

/** "Bills" + [ending] after the PDF, or a dated name if its name has nothing usable. */
internal fun nameAfter(
    document: PdfDocumentInfo,
    ending: String,
    clock: Clock,
): String {
    val base = PdfNames.clean(document.name.withoutPdfEnding())
    return if (base.isEmpty()) {
        PdfNames.defaultName(LocalDateTime.now(clock))
    } else {
        PdfNames.clean(base + ending)
    }
}
