package io.github.zav.pdfbanao.feature.create.arrange

import io.github.zav.pdfbanao.core.data.PhotosToPdf
import io.github.zav.pdfbanao.core.data.ScanFiles
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PageSource
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.pdf.PdfSizeEstimator
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred

// What the Arrange pages tests give ArrangePagesViewModel instead of the real thing.

/** Pretends to make and save a PDF, and remembers what it was asked to do. */
internal class FakePhotosToPdf : PhotosToPdf {
    /** When set, the job waits after page 1 until this is completed. */
    var pauseAfterFirstPage: CompletableDeferred<Unit>? = null
    var failure: Exception? = null
    val calls = mutableListOf<List<PageSource>>()
    val names = mutableListOf<String>()
    var options: PdfOptions? = null
    var wasStopped = false

    override suspend fun makePdf(
        pages: List<PageSource>,
        options: PdfOptions,
        name: String,
        onProgress: (JobProgress) -> Unit,
    ): PdfDocumentInfo {
        calls += pages
        names += name
        this.options = options
        val pause = pauseAfterFirstPage
        var isFinished = false
        try {
            pages.indices.forEach { index ->
                onProgress(JobProgress(index + 1, pages.size))
                if (index == 0) pause?.await()
            }
            failure?.let { throw it }
            isFinished = true
        } finally {
            if (!isFinished && failure == null) wasStopped = true
        }
        return saved(name, pages.size)
    }

    companion object {
        fun saved(
            name: String,
            pageCount: Int,
        ) = PdfDocumentInfo(
            id = 1,
            uri = "content://media/external_primary/file/7",
            name = "$name.pdf",
            sizeBytes = 123_456,
            pageCount = pageCount,
            createdAt = Instant.EPOCH,
            isLocked = false,
        )
    }
}

internal class FakeEstimator : PdfSizeEstimator {
    var bytes = 1_000_000L
    var failure: Exception? = null
    val calls = mutableListOf<Pair<List<PageSource>, PdfOptions>>()

    override suspend fun estimate(
        pages: List<PageSource>,
        options: PdfOptions,
    ): Long {
        calls += pages to options
        failure?.let { throw it }
        return bytes
    }
}

internal class FakeScanFiles : ScanFiles {
    val deleted = mutableListOf<String>()

    override suspend fun deleteScans(photoUris: List<String>) {
        deleted += photoUris
    }
}

internal class FakeStoragePermission : StoragePermission {
    var missing: String? = null

    override fun missingPermission(): String? = missing
}
