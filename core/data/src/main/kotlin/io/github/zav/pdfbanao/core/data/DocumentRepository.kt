package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.data.database.DocumentDao
import io.github.zav.pdfbanao.core.data.database.DocumentEntity
import io.github.zav.pdfbanao.core.data.database.DocumentSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * The My PDFs list (PRD F9): which PDFs the app knows about, kept in the app's database.
 * Task 3.2 adds rename and delete.
 */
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
}

internal class RoomDocumentRepository @Inject constructor(
    private val dao: DocumentDao,
    private val files: PdfFiles,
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
