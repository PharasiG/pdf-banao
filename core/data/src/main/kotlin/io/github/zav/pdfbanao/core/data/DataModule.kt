package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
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
