package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.data.database.DocumentDao
import io.github.zav.pdfbanao.core.data.database.DocumentEntity
import io.github.zav.pdfbanao.core.data.database.DocumentSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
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

    /** Adds a PDF the app has just made and saved, with today's date. */
    suspend fun addCreated(
        saved: SavedPdf,
        pageCount: Int,
    ): PdfDocumentInfo

    /**
     * Makes the list match the phone (PRD F9, docs/ARCHITECTURE.md §5): PDFs whose files were
     * deleted outside the app leave the list quietly, and names and sizes changed outside the app
     * (for example in the Files app) are taken over. Call it when My PDFs or Home opens.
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
     * already gone outside the app just leaves the list. Run it with [JobRunner].
     */
    suspend fun delete(ids: Collection<Long>)
}

internal class RoomDocumentRepository @Inject constructor(
    private val dao: DocumentDao,
    private val files: PdfFiles,
    private val folder: PdfFolder,
    private val clock: Clock,
) : DocumentRepository {
    override fun observeAll(): Flow<List<PdfDocumentInfo>> =
        dao.observeAll().map { rows -> rows.map { it.toInfo() } }

    override suspend fun get(id: Long): PdfDocumentInfo? = dao.get(id)?.toInfo()

    override suspend fun addCreated(
        saved: SavedPdf,
        pageCount: Int,
    ): PdfDocumentInfo {
        val row = DocumentEntity(
            uri = saved.uri,
            displayName = saved.fileName,
            sizeBytes = saved.sizeBytes,
            pageCount = pageCount,
            createdAt = clock.millis(),
            source = DocumentSource.Created.name,
        )
        val id = dao.insert(row)
        return row.copy(id = id).toInfo()
    }

    override suspend fun rename(
        id: Long,
        name: String,
    ): PdfDocumentInfo? {
        val row = dao.get(id) ?: return null
        val cleaned = PdfNames.clean(name)
        require(cleaned.isNotEmpty()) { "Nothing is left of the name" }
        val renamed = folder.rename(row.uri, cleaned)
        dao.updateFile(id, renamed.uri, renamed.fileName, renamed.sizeBytes)
        return dao.get(id)?.toInfo()
    }

    override suspend fun delete(ids: Collection<Long>) {
        ids.forEach { id ->
            val row = dao.get(id) ?: return@forEach
            try {
                folder.delete(row.uri)
            } catch (_: FileNotFoundException) {
                // Already gone outside the app: only the list still has it.
            }
            dao.delete(id)
        }
    }

    override suspend fun refresh() = withContext(Dispatchers.IO) {
        dao.getAll().forEach { row ->
            val file = files.stateOf(row.uri)
            when {
                file == null -> dao.delete(row.id)

                file.name != row.displayName || file.sizeBytes != row.sizeBytes ->
                    dao.updateNameAndSize(row.id, file.name, file.sizeBytes)
            }
        }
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
)
