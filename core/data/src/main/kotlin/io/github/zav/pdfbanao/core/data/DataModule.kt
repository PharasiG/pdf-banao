package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Environment
import android.util.Log
import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.zav.pdfbanao.core.data.database.DocumentDao
import io.github.zav.pdfbanao.core.data.database.PdfBanaoDatabase
import java.io.File
import java.time.Clock
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Tells Hilt which classes do the file work. */
@Module
@InstallIn(SingletonComponent::class)
internal interface DataBindings {
    @Binds
    fun photosToPdf(photosToPdf: WorkFolderPhotosToPdf): PhotosToPdf

    @Binds
    fun idCardToPdf(idCardToPdf: WorkFolderPhotosToPdf): IdCardToPdf

    @Binds
    fun documentRepository(repository: RoomDocumentRepository): DocumentRepository

    @Binds
    fun storagePermission(permission: AndroidStoragePermission): StoragePermission

    @Binds
    fun whatsAppApps(apps: AndroidWhatsAppApps): WhatsAppApps

    @Binds
    fun saveAs(saveAs: ContentResolverSaveAs): SaveAs

    @Binds
    fun scanFiles(fileStore: FileStore): ScanFiles
}

/** Makes the app's one [JobRunner]. */
@Module
@InstallIn(SingletonComponent::class)
internal object JobRunnerModule {
    @Provides
    @Singleton
    fun jobRunner(@ApplicationContext context: Context): JobRunner {
        // Debug builds only, so the real errors never end up in a release build's log.
        val isDebugBuild = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        return JobRunner(
            // Lives as long as the app. SupervisorJob: one failed job doesn't stop the others.
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            logError = { error -> if (isDebugBuild) Log.e(TAG, "A job failed", error) },
        )
    }

    private const val TAG = "JobRunner"
}

/** Where PDFs are saved, the database, and the clock. */
@Module
@InstallIn(SingletonComponent::class)
internal object StorageModule {
    @Provides
    fun pdfFolder(@ApplicationContext context: Context): PdfFolder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStorePdfFolder(context.contentResolver)
        } else {
            // Only used on Android 8 and 9, where this is the way to find the Documents folder.
            @Suppress("DEPRECATION")
            val documents = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOCUMENTS,
            )
            LegacyPdfFolder(
                context = context,
                folder = File(documents, PDF_FOLDER_NAME),
                fileProviderAuthority = fileProviderAuthority(context),
            )
        }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PdfBanaoDatabase =
        Room.databaseBuilder<PdfBanaoDatabase>(context, PdfBanaoDatabase.FILE_NAME)
            // Android's own SQLite, so the app doesn't carry a copy of it.
            .setDriver(AndroidSQLiteDriver())
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()

    @Provides
    fun documentDao(database: PdfBanaoDatabase): DocumentDao = database.documentDao()

    /** The phone's clock, in the phone's time zone. Tests use a fixed one. */
    @Provides
    fun clock(): Clock = Clock.systemDefaultZone()
}

/** The FileProvider in this module's AndroidManifest.xml. */
internal fun fileProviderAuthority(context: Context) = "${context.packageName}.files"
