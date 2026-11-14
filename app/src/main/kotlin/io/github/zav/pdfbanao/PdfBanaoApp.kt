package io.github.zav.pdfbanao

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.hilt.android.HiltAndroidApp
import io.github.zav.pdfbanao.core.data.FileStore
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.pdf.PdfRendererService
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

@HiltAndroidApp
class PdfBanaoApp :
    Application(),
    SingletonImageLoader.Factory {
    @Inject
    lateinit var jobRunner: JobRunner

    @Inject
    lateinit var pdfRenderer: PdfRendererService

    @Inject
    lateinit var fileStore: FileStore

    @Inject
    lateinit var longJobKeeper: LongJobKeeper

    override fun onCreate() {
        super.onCreate()
        // Deletes files left behind when Android closed the app in the middle of a job
        // (docs/ARCHITECTURE.md §5), and old scanned pictures (decision 012). It runs as the
        // first job, so it is done before any real job.
        jobRunner.start {
            fileStore.deleteAllWorkFolders()
            fileStore.deleteOldScans()
        }
        // Long jobs keep the app running when the user switches apps (decision 021).
        longJobKeeper.watch(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    /** The image loader every screen uses: photos as usual, and PDFs' first pages (My PDFs). */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(PdfThumbnailKeyer())
                add(PdfThumbnailFetcher.Factory(pdfRenderer))
            }
            .build()
}
