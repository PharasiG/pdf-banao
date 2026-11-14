package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.JoinPart
import io.github.zav.pdfbanao.core.pdf.PdfJoiner
import java.io.File
import java.time.Clock
import java.time.LocalDateTime
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** "Join PDFs" (PRD F12): one new PDF from several PDFs, and photos, in the order the user chose. */
interface JoinPdfs {
    /**
     * Joins [items], in order, into a new PDF: every page of each PDF, and one page per photo, made
     * with the default page size, margin and quality from Settings. The PDFs themselves don't
     * change (PRD §3.6). The new PDF is named after the first PDF, like "Bills_joined.pdf", and
     * saved like every new PDF ([NewPdfSaver]). Run it with [JobRunner] as a long job.
     *
     * @return the joined PDF, as it is in My PDFs.
     */
    suspend fun join(
        items: List<JoinItem>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo
}

/** One thing in the Join list. */
sealed interface JoinItem {
    /** A PDF from My PDFs: all its pages. */
    data class Pdf(
        val document: PdfDocumentInfo,
    ) : JoinItem

    /** A photo: one page. */
    data class Photo(
        val page: PageSource,
    ) : JoinItem
}

/** [JoinPdfs] with [PdfJoiner], saved by [NewPdfSaver]. */
internal class WorkFolderJoinPdfs @Inject constructor(
    private val saver: NewPdfSaver,
    private val joiner: PdfJoiner,
    private val settings: SettingsRepository,
    private val clock: Clock,
) : JoinPdfs {
    override suspend fun join(
        items: List<JoinItem>,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        require(items.size >= 2) { "Join needs 2 or more PDFs or photos, got ${items.size}" }
        // Photos are made like "Photos to PDF" with the user's defaults, but never squeezed to a size.
        val options = settings.defaultPdfOptions.first().copy(targetSizeBytes = null)
        val parts = joinParts(items, options)
        return saver.makeAndSave(joinedName(items)) { folder ->
            val file = File(folder, JOINED_FILE_NAME)
            val pageCount = file.outputStream().buffered().use {
                joiner.join(parts, it, folder, onProgress)
            }
            MadePdf(file, pageCount)
        }
    }

    /** "Bills_joined" after the first PDF, or a dated name if there are only photos. */
    private fun joinedName(items: List<JoinItem>): String {
        val firstName = items.firstNotNullOfOrNull { (it as? JoinItem.Pdf)?.document?.name }
        val base = firstName?.let { PdfNames.clean(it.withoutPdfEnding()) }.orEmpty()
        return if (base.isEmpty()) {
            PdfNames.defaultName(LocalDateTime.now(clock))
        } else {
            PdfNames.clean(base + JOINED_ENDING)
        }
    }

    private companion object {
        const val JOINED_FILE_NAME = "joined.pdf"

        /** Not translated: it is part of a file name, like "PDF_Banao_…" (decision 007). */
        const val JOINED_ENDING = "_joined"
    }
}

/** The parts to join: each PDF on its own, and photos next to each other together. */
internal fun joinParts(
    items: List<JoinItem>,
    photoOptions: PdfOptions,
): List<JoinPart> {
    val parts = mutableListOf<JoinPart>()
    val photos = mutableListOf<PageSource>()
    fun addPhotos() {
        if (photos.isNotEmpty()) parts += JoinPart.Photos(photos.toList(), photoOptions)
        photos.clear()
    }
    items.forEach { item ->
        when (item) {
            is JoinItem.Pdf -> {
                addPhotos()
                parts += JoinPart.Pdf(item.document.uri, item.document.pageCount)
            }

            is JoinItem.Photo -> photos += item.page
        }
    }
    addPhotos()
    return parts
}

/** The name without its ".pdf" ending, in any capitals. */
internal fun String.withoutPdfEnding(): String =
    if (endsWith(".pdf", ignoreCase = true)) dropLast(".pdf".length) else this
