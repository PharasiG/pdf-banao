package io.github.zav.pdfbanao

import android.app.Application
import dagger.hilt.android.HiltAndroidApp
import io.github.zav.pdfbanao.core.data.FileStore
import io.github.zav.pdfbanao.core.data.JobRunner
import javax.inject.Inject

@HiltAndroidApp
class PdfBanaoApp : Application() {
    @Inject
    lateinit var jobRunner: JobRunner

    @Inject
    lateinit var fileStore: FileStore

    override fun onCreate() {
        super.onCreate()
        // Deletes files left behind when Android closed the app in the middle of a job
        // (docs/ARCHITECTURE.md §5). It runs as the first job, so it is done before any real job.
        jobRunner.start { fileStore.deleteAllWorkFolders() }
    }
}
