package io.github.zav.pdfbanao.feature.create

import io.github.zav.pdfbanao.core.data.DocumentRepository
import io.github.zav.pdfbanao.core.data.SavedPdf
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** The My PDFs list in memory, newest first, as the test sets it. */
class FakeDocumentRepository : DocumentRepository {
    val documents = MutableStateFlow<List<PdfDocumentInfo>>(emptyList())
    var refreshCount = 0

    override fun observeAll(): Flow<List<PdfDocumentInfo>> = documents

    override suspend fun get(id: Long): PdfDocumentInfo? = documents.value.firstOrNull {
        it.id == id
    }

    override suspend fun addCreated(
        saved: SavedPdf,
        pageCount: Int,
        isLocked: Boolean,
    ): PdfDocumentInfo = error("Not used by these tests")

    override suspend fun addOpened(uri: String): PdfDocumentInfo? = error("Not used by these tests")

    override suspend fun refresh() {
        refreshCount++
    }

    override suspend fun rename(
        id: Long,
        name: String,
    ): PdfDocumentInfo? = error("Not used by these tests")

    override suspend fun delete(ids: Collection<Long>) = error("Not used by these tests")

    companion object {
        fun pdf(id: Long) = PdfDocumentInfo(
            id = id,
            uri = "content://media/external_primary/file/$id",
            name = "PDF $id.pdf",
            sizeBytes = 100_000 * id,
            pageCount = id.toInt(),
            createdAt = Instant.EPOCH.plusSeconds(id),
            isLocked = false,
        )
    }
}
