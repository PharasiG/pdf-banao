package io.github.zav.pdfbanao

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.ui.R
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the app running while a long job works ([JobRunner.isLongJobWorking]: making a PDF, a
 * tool), also after the user switches to another app, so Android doesn't close the app halfway to
 * free memory (decision 021, the owner's choice).
 *
 * A foreground service of Android's "short service" kind: on Android 14 and newer, Android keeps
 * the app for about 3 minutes, with no permission to ask and no Play Console form. When that time
 * is up ([onTimeout]), the service stops and the job goes on for as long as Android lets the app
 * run. Older Android versions have no time limit.
 *
 * Its notification ("Working on your PDF") shows on Android 12 and older. Android 13 and newer
 * show it only if the user allowed the app's notifications, which the app doesn't ask for. The
 * service stops itself when the long job ends.
 */
@AndroidEntryPoint
class LongJobService : Service() {
    @Inject
    lateinit var jobRunner: JobRunner

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watching: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        // First, always: Android closes an app whose service doesn't do this within seconds.
        startInForeground()
        if (watching == null) {
            watching = scope.launch {
                jobRunner.isLongJobWorking.first { isWorking -> !isWorking }
                stop()
            }
        }
        return START_NOT_STICKY
    }

    private fun startInForeground() {
        val notification = workingNotification(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    // Android 14: the short time is up. Android wants the service stopped within seconds; the job
    // itself goes on.
    override fun onTimeout(startId: Int) = stop()

    // Android 15 and newer.
    override fun onTimeout(
        startId: Int,
        fgsType: Int,
    ) = stop()

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val NOTIFICATION_ID = 1
        const val CHANNEL_ID = "working"
    }

    /** "Working on your PDF". Tapping it brings the app back. */
    private fun workingNotification(context: Context): Notification {
        val channel = NotificationChannelCompat.Builder(
            CHANNEL_ID,
            NotificationManagerCompat.IMPORTANCE_LOW,
        ).setName(context.getString(R.string.notification_channel_working)).build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
        val openApp = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val onTap = openApp?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_picture_as_pdf)
            .setContentTitle(context.getString(R.string.notification_working_title))
            .setContentText(context.getString(R.string.notification_working_text))
            .setContentIntent(onTap)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }
}

/**
 * Starts [LongJobService] each time a long job starts working ([JobRunner.isLongJobWorking]).
 * The service stops itself when the job ends.
 */
class LongJobKeeper @Inject constructor(
    @ApplicationContext private val context: Context,
    private val jobRunner: JobRunner,
) {
    /** Watches for long jobs for as long as [scope] lives (the whole app). */
    fun watch(scope: CoroutineScope) {
        scope.launch {
            jobRunner.isLongJobWorking.collect { isWorking -> if (isWorking) startService() }
        }
    }

    private fun startService() {
        try {
            ContextCompat.startForegroundService(
                context,
                Intent(context, LongJobService::class.java),
            )
        } catch (_: IllegalStateException) {
            // Android 12+ doesn't allow it while the app is in the background (a job that waited
            // for its turn). The job still runs; it just isn't kept.
        }
    }
}
