package io.github.zav.pdfbanao.core.data

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Where the app's files live (docs/ARCHITECTURE.md §5).
 *
 * For now only the work folders: each job keeps its unfinished files in its own folder,
 * `cacheDir/work/<jobId>/`. Task 1.4 adds saving PDFs to `Documents/PDF Banao`.
 * All functions run off the main thread by themselves.
 */
@Singleton
class FileStore internal constructor(
    cacheDir: File,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.cacheDir)

    private val workRoot = File(cacheDir, WORK_FOLDER)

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

    private companion object {
        const val WORK_FOLDER = "work"
    }
}
