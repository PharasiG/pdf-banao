package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.data.database.DocumentDao
import io.github.zav.pdfbanao.core.data.database.DocumentEntity
import io.github.zav.pdfbanao.core.data.database.DocumentSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import io.github.zav.pdfbanao.core.pdf.UnreadablePdfException
import java.io.FileNotFoundException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The My PDFs list (PRD F9): which PDFs the app knows about, kept in the app's database. */
interface DocumentRepository {
    /** Every PDF in the list, newest first. A new list comes each time it changes. */
    fun observeAll(): Flow<List<PdfDocumentInfo>>

    /** The PDF with this [id], or null if it is not in the list. */
    suspend fun get(id: Long): PdfDocumentInfo?

    /**
     * Adds a PDF the app has just made and saved, with today's date. [isLocked]: it opens only
     * with a password ("Lock with password").
     */
    suspend fun addCreated(
        saved: SavedPdf,
        pageCount: Int,
        isLocked: Boolean = false,
    ): PdfDocumentInfo

    /**
     * Adds a PDF the user opened from somewhere else (task 3.4: "Open a PDF" in My PDFs, or "Open
     * with PDF Banao" in another app), with today's date, if Android lets the app keep opening it
     * ([PdfFiles.keep]). The file stays where it is. A locked PDF is added with 0 pages: they can't
     * be counted without its password. Run it with [JobRunner].
     *
     * @return the PDF in the list, or null if Android doesn't let the app keep opening it. A PDF
     *   already in the list (the same address, or the same name and size: a PDF the app made, picked
     *   in the Files app) is given back as it is.
     * @throws UnreadablePdfException if it is not a PDF this phone can read.
     * @throws FileNotFoundException if it is gone or can't be opened.
     */
    suspend fun addOpened(uri: String): PdfDocumentInfo?

    /**
     * Makes the list match the phone (PRD F9, docs/ARCHITECTURE.md §5): PDFs whose files were
     * deleted outside the app leave the list quietly, and names and sizes changed outside the app
     * (for example in the Files app) are taken over. Call it when My PDFs or Home opens.
     * On Android 8 and 9 without the storage permission, the app's own PDFs can't be checked and
     * stay as they are.
     */
    suspend fun refresh()

    /**
     * "Change name" (PRD F9): gives the PDF with this [id] the name the user typed, cleaned with
     * [PdfNames.clean]; ".pdf" is added. If another PDF has that name, it gets the next free one,
     * "Bills (1).pdf". Run it with [JobRunner], which turns errors into simple messages.
     *
     * @return the PDF as it is now, or null if it is not in the list.
     * @throws IllegalArgumentException if nothing is left of the name after cleaning.
     */
    suspend fun rename(
        id: Long,
        name: String,
    ): PdfDocumentInfo?

    /**
     * Deletes these PDFs from the phone and from the list (PRD F9; the screen asks first). A file
     * already gone outside the app just leaves the list. A PDF opened from somewhere else
     * ([PdfDocumentInfo.isImported]) only leaves the list: its file stays where it is. Run it
     * with [JobRunner].
     */
    suspend fun delete(ids: Collection<Long>)
}

internal class RoomDocumentRepository @Inject constructor(
    private val dao: DocumentDao,
    private val files: PdfFiles,
    private val folder: PdfFolder,
    private val renderer: PdfRendererService,
    private val storagePermission: StoragePermission,
    private val clock: Clock,
) : DocumentRepository {
    override fun observeAll(): Flow<List<PdfDocumentInfo>> =
        dao.observeAll().map { rows -> rows.map { it.toInfo() } }

    override suspend fun get(id: Long): PdfDocumentInfo? = dao.get(id)?.toInfo()

    override suspend fun addCreated(
        saved: SavedPdf,
        pageCount: Int,
        isLocked: Boolean,
    ): PdfDocumentInfo {
        val row = DocumentEntity(
            uri = saved.uri,
            displayName = saved.fileName,
            sizeBytes = saved.sizeBytes,
            pageCount = pageCount,
            createdAt = clock.millis(),
            source = DocumentSource.Created.name,
            isLocked = isLocked,
        )
        val id = dao.insert(row)
        return row.copy(id = id).toInfo()
    }

    override suspend fun addOpened(uri: String): PdfDocumentInfo? = withContext(Dispatchers.IO) {
        dao.getByUri(uri)?.let { return@withContext it.toInfo() }
        val file = files.stateOf(uri) ?: throw FileNotFoundException("Could not open the PDF")
        val sameFile = dao.getAll().firstOrNull {
            it.displayName == file.name && it.sizeBytes == file.sizeBytes
        }
        if (sameFile != null) return@withContext sameFile.toInfo()
        // Before keeping it: a file that isn't a PDF fails here, and nothing is kept.
        val pages = renderer.pagesUnlessLocked(uri)
        if (!files.keep(uri)) return@withContext null
        val row = DocumentEntity(
            uri = uri,
            displayName = file.name,
            sizeBytes = file.sizeBytes,
            pageCount = pages ?: 0,
            createdAt = clock.millis(),
            source = DocumentSource.Imported.name,
            isLocked = pages == null,
        )
        val id = dao.insert(row)
        row.copy(id = id).toInfo()
    }

    override suspend fun rename(
        id: Long,
        name: String,
    ): PdfDocumentInfo? {
        val row = dao.get(id) ?: return null
        // The app doesn't change the names of other apps' files; My PDFs doesn't offer it.
        check(row.source == DocumentSource.Created.name) { "Only PDFs the app made get new names" }
        val cleaned = PdfNames.clean(name)
        require(cleaned.isNotEmpty()) { "Nothing is left of the name" }
        val renamed = folder.rename(row.uri, cleaned)
        dao.updateFile(id, renamed.uri, renamed.fileName, renamed.sizeBytes)
        return dao.get(id)?.toInfo()
    }

    override suspend fun delete(ids: Collection<Long>) {
        ids.forEach { id ->
            val row = dao.get(id) ?: return@forEach
            if (row.source == DocumentSource.Imported.name) {
                // Not the app's file: it stays where it is.
                files.letGo(row.uri)
            } else {
                try {
                    folder.delete(row.uri)
                } catch (_: FileNotFoundException) {
                    // Already gone outside the app: only the list still has it.
                }
            }
            dao.delete(id)
        }
    }

    override suspend fun refresh() = withContext(Dispatchers.IO) {
        // Android 8 and 9: with the storage permission turned off in Settings, the app can't see
        // its own PDFs in Documents/PDF Banao. They are still there, so they stay in the list
        // (found in task 5.3, decision 030).
        val canSeeOwnFiles = storagePermission.missingPermission() == null
        dao.getAll().forEach { row ->
            if (!canSeeOwnFiles && row.source == DocumentSource.Created.name) return@forEach
            val file = files.stateOf(row.uri)
            when {
                file == null -> dao.delete(row.id)

                file.name != row.displayName || file.sizeBytes != row.sizeBytes ->
                    dao.updateNameAndSize(row.id, file.name, file.sizeBytes)
            }
        }
    }
}

/**
 * How many pages the PDF at [uri] has, or null if it is locked with a password: its pages can't be
 * counted without it, and the password is never kept (ARCHITECTURE §8).
 *
 * @throws UnreadablePdfException if it is not a PDF this phone can read.
 * @throws FileNotFoundException if it is gone or can't be opened.
 */
internal suspend fun PdfRendererService.pagesUnlessLocked(uri: String): Int? {
    val pdf = try {
        open(uri)
    } catch (_: PdfPasswordException) {
        return null
    }
    return try {
        pdf.pageCount
    } finally {
        pdf.close()
    }
}

private fun DocumentEntity.toInfo() = PdfDocumentInfo(
    id = id,
    uri = uri,
    name = displayName,
    sizeBytes = sizeBytes,
    pageCount = pageCount,
    createdAt = Instant.ofEpochMilli(createdAt),
    isLocked = isLocked,
    isImported = source == DocumentSource.Imported.name,
)
