package io.github.zav.pdfbanao.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the app's files live (docs/ARCHITECTURE.md §5).
 *
 * The work folders: each job keeps its unfinished files in its own folder,
 * `cacheDir/work/<jobId>/`. Finished PDFs are saved by [PdfFolder].
 * Also the pictures the camera scanner leaves in the app's cache ([ScanFiles]).
 * All functions run off the main thread by themselves.
 */
@Singleton
class FileStore internal constructor(
    cacheDir: File,
) : ScanFiles {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.cacheDir)

    private val workRoot = File(cacheDir, WORK_FOLDER)
    private val scanRoot = File(cacheDir, SCAN_FOLDER)

    /** Makes a new, empty folder for one job. */
    suspend fun newWorkFolder(): File = withContext(Dispatchers.IO) {
        val folder = File(workRoot, UUID.randomUUID().toString())
        if (!folder.mkdirs()) throw IOException("Could not make the work folder")
        folder
    }

    /** Deletes one job's folder and everything in it. */
    suspend fun deleteWorkFolder(folder: File) {
        withContext(Dispatchers.IO) { folder.deleteRecursively() }
    }

    /**
     * Deletes every job's folder. Run when the app starts, before any job, to remove files left
     * behind when Android closed the app in the middle of a job.
     */
    suspend fun deleteAllWorkFolders() {
        withContext(Dispatchers.IO) { workRoot.deleteRecursively() }
    }

    override suspend fun deleteScans(photoUris: List<String>) {
        withContext(Dispatchers.IO) { photoUris.mapNotNull(::scanFileOf).forEach { it.delete() } }
    }

    /**
     * Deletes the scanner's pictures that are more than a day old: left behind when Android closed
     * the app and the user didn't come back to them. Newer ones may still be on an Arrange pages
     * screen that Android will bring back. Run when the app starts.
     */
    suspend fun deleteOldScans(nowMillis: Long = System.currentTimeMillis()) {
        withContext(Dispatchers.IO) {
            scanRoot.walkBottomUp()
                .filter { it.isFile && nowMillis - it.lastModified() > SCAN_KEEP_MILLIS }
                .forEach { it.delete() }
        }
    }

    /** The scanner's file behind [photoUri], or null if it is any other photo. */
    private fun scanFileOf(photoUri: String): File? {
        val uri = runCatching { URI(photoUri) }.getOrNull()
        val path = uri?.takeIf { it.scheme == "file" }?.path ?: return null
        val file = File(path).canonicalFile
        return file.takeIf { it.startsWith(scanRoot.canonicalFile) && it != scanRoot.canonicalFile }
    }

    private companion object {
        const val WORK_FOLDER = "work"

        /** Where ML Kit's document scanner puts its pictures, in the app's cache. */
        const val SCAN_FOLDER = "mlkit_docscan_ui_client"

        const val SCAN_KEEP_MILLIS = 24 * 60 * 60 * 1000L
    }
}
