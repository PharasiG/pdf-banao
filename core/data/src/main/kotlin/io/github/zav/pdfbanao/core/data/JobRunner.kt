package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs heavy jobs, like making a PDF, one at a time and off the main thread
 * (docs/ARCHITECTURE.md §6). Cheap phones can't do two at once, so a job started while another
 * one runs waits until that one has finished.
 *
 * Jobs run in the app-wide [scope], not in a screen's, so a screen can come and go while its job
 * runs. There is one JobRunner for the whole app (Hilt gives everyone the same one).
 *
 * A long job (making a PDF, a tool) can ask to keep going when the user switches to another app:
 * while it works, [isLongJobWorking] is true, and the app asks Android to keep it running
 * (decision 021).
 *
 * @param logError called with the real error when a job fails. The app logs it in debug builds
 *   only (ARCHITECTURE §7). The user sees a simple [AppError] instead.
 * @param isStorageLow true if the phone is nearly full now. Asked only when a job fails with a
 *   file error that doesn't say why: it is then told as [AppError.StorageFull] (decision 031).
 */
class JobRunner(
    private val scope: CoroutineScope,
    private val logError: (Throwable) -> Unit = {},
    private val isStorageLow: () -> Boolean = { false },
) {
    private val oneAtATime = Mutex()

    private val longJobWorking = MutableStateFlow(false)

    /**
     * True while a job started with `keepGoingInBackground = true` works (not while it waits for
     * its turn).
     */
    val isLongJobWorking: StateFlow<Boolean> = longJobWorking.asStateFlow()

    /**
     * Starts [work] as soon as no other job is running. [work] reports how far it has got with
     * the function it is given.
     *
     * @param keepGoingInBackground true for a job that can take minutes, like making a PDF or a
     *   tool's work: the app then keeps running while it works, also after the user switches to
     *   another app ([isLongJobWorking]). False for quick jobs, like opening or renaming a PDF.
     *
     * An error thrown by [work] becomes [JobStatus.Failed] with a simple [AppError], instead of
     * crashing the app. Only serious problems that are not about the job itself (like a bug that
     * makes the app run out of stack) still crash it, so they show up in the Play Console.
     */
    fun <T> start(
        keepGoingInBackground: Boolean = false,
        work: suspend (onProgress: (JobProgress) -> Unit) -> T,
    ): RunningJob<T> {
        val status = MutableStateFlow<JobStatus<T>>(JobStatus.Running(progress = null))
        val job = scope.launch {
            oneAtATime.withLock {
                if (keepGoingInBackground) longJobWorking.value = true
                try {
                    val outcome = runCatching {
                        work { progress -> status.value = JobStatus.Running(progress) }
                    }
                    status.value = outcome.fold(
                        onSuccess = { JobStatus.Done(it) },
                        onFailure = { error -> failedStatus(error) },
                    )
                } finally {
                    // Done, failed or cancelled: one job runs at a time, so no long job works now.
                    longJobWorking.value = false
                }
            }
        }
        // Also covers a job cancelled while it was still waiting for its turn.
        job.invokeOnCompletion { cause ->
            if (cause is CancellationException) status.value = JobStatus.Cancelled
        }
        return RunningJob(status.asStateFlow(), job)
    }

    private fun failedStatus(error: Throwable): JobStatus.Failed = when (error) {
        // Cancelled: the job stops here, and its status becomes Cancelled.
        is CancellationException -> throw error

        is Exception, is OutOfMemoryError -> {
            logError(error)
            JobStatus.Failed(error.toAppError(isStorageLow))
        }

        else -> throw error
    }
}

/** A job started by [JobRunner]. */
class RunningJob<out T> internal constructor(
    /**
     * What the job is doing now. It ends as [JobStatus.Done], [JobStatus.Failed] or
     * [JobStatus.Cancelled].
     */
    val status: StateFlow<JobStatus<T>>,
    private val job: Job,
) {
    /**
     * Stops the job. It stops at the next safe point (for a PDF: before the next page) and
     * deletes what it made so far. Nothing happens if the job has already ended.
     */
    fun cancel() {
        job.cancel()
    }
}

/** What a job started by [JobRunner] is doing. */
sealed interface JobStatus<out T> {
    /**
     * Waiting for its turn or working. [progress] is null until the job reports for the first
     * time, for example while it waits for another job to finish.
     */
    data class Running(
        val progress: JobProgress?,
    ) : JobStatus<Nothing>

    /** Finished. [result] is what the job made. */
    data class Done<out T>(
        val result: T,
    ) : JobStatus<T>

    /** Stopped because of a problem. */
    data class Failed(
        val error: AppError,
    ) : JobStatus<Nothing>

    /** Stopped because [RunningJob.cancel] was called. */
    data object Cancelled : JobStatus<Nothing>
}
