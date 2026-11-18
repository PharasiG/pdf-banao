package io.github.zav.pdfbanao.core.data

import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JobRunnerTest {
    private val loggedErrors = mutableListOf<Throwable>()

    private var isStorageLow = false

    private fun TestScope.jobRunner() = JobRunner(
        backgroundScope,
        logError = { loggedErrors += it },
        isStorageLow = { isStorageLow },
    )

    // Long jobs keep the app running (decision 021)

    @Test
    fun aLongJobSaysSoWhileItWorks() = runTest {
        val runner = jobRunner()
        val gate = CompletableDeferred<Unit>()

        runner.start(keepGoingInBackground = true) { gate.await() }
        runCurrent()
        assertTrue(runner.isLongJobWorking.value)
        gate.complete(Unit)
        runCurrent()

        assertFalse(runner.isLongJobWorking.value)
    }

    @Test
    fun aQuickJobIsNotALongJob() = runTest {
        val runner = jobRunner()

        runner.start { awaitCancellation() }
        runCurrent()

        assertFalse(runner.isLongJobWorking.value)
    }

    @Test
    fun aLongJobWaitingForItsTurnIsNotWorkingYet() = runTest {
        val runner = jobRunner()
        val first = CompletableDeferred<Unit>()

        runner.start { first.await() }
        runner.start(keepGoingInBackground = true) { awaitCancellation() }
        runCurrent()
        assertFalse(runner.isLongJobWorking.value)
        first.complete(Unit)
        runCurrent()

        assertTrue(runner.isLongJobWorking.value)
    }

    @Test
    fun aCancelledOrFailedLongJobIsNoLongerWorking() = runTest {
        val runner = jobRunner()

        val cancelled = runner.start(keepGoingInBackground = true) { awaitCancellation() }
        runCurrent()
        cancelled.cancel()
        runCurrent()
        assertFalse(runner.isLongJobWorking.value)

        runner.start(keepGoingInBackground = true) { throw FileNotFoundException("Gone") }
        runCurrent()
        assertFalse(runner.isLongJobWorking.value)
    }

    @Test
    fun startsAsRunningWithoutProgress() = runTest {
        val job = jobRunner().start { awaitCancellation() }

        assertEquals(JobStatus.Running(progress = null), job.status.value)
    }

    @Test
    fun showsTheLatestProgress() = runTest {
        val gate = CompletableDeferred<Unit>()
        val job = jobRunner().start { onProgress ->
            onProgress(JobProgress(1, 3))
            onProgress(JobProgress(2, 3))
            gate.await()
        }

        runCurrent()

        assertEquals(JobStatus.Running(JobProgress(2, 3)), job.status.value)
    }

    @Test
    fun endsWithWhatTheJobMade() = runTest {
        val job = jobRunner().start { "made.pdf" }

        runCurrent()

        assertEquals(JobStatus.Done("made.pdf"), job.status.value)
    }

    @Test
    fun runsOneJobAtATime() = runTest {
        val runner = jobRunner()
        val firstGate = CompletableDeferred<Unit>()
        var secondStarted = false
        runner.start { firstGate.await() }
        val second = runner.start { secondStarted = true }

        runCurrent()
        assertFalse("The second job must wait for the first", secondStarted)
        assertEquals(JobStatus.Running(progress = null), second.status.value)

        firstGate.complete(Unit)
        runCurrent()
        assertTrue(secondStarted)
        assertEquals(JobStatus.Done(Unit), second.status.value)
    }

    @Test
    fun cancelStopsTheJob() = runTest {
        var cleanedUp = false
        val job = jobRunner().start {
            try {
                awaitCancellation()
            } finally {
                cleanedUp = true
            }
        }
        runCurrent()

        job.cancel()
        runCurrent()

        assertEquals(JobStatus.Cancelled, job.status.value)
        assertTrue(cleanedUp)
    }

    @Test
    fun jobCancelledWhileWaitingNeverRuns() = runTest {
        val runner = jobRunner()
        val firstGate = CompletableDeferred<Unit>()
        var secondStarted = false
        runner.start { firstGate.await() }
        val second = runner.start { secondStarted = true }
        runCurrent()

        second.cancel()
        firstGate.complete(Unit)
        runCurrent()

        assertEquals(JobStatus.Cancelled, second.status.value)
        assertFalse(secondStarted)
    }

    @Test
    fun cancelAfterTheEndChangesNothing() = runTest {
        val job = jobRunner().start { 42 }
        runCurrent()

        job.cancel()
        runCurrent()

        assertEquals(JobStatus.Done(42), job.status.value)
    }

    @Test
    fun errorBecomesASimpleProblemAndIsLogged() = runTest {
        val error = FileNotFoundException("gone")
        val job = jobRunner().start { throw error }

        runCurrent()

        assertEquals(JobStatus.Failed(AppError.FileNotFound), job.status.value)
        assertEquals(listOf<Throwable>(error), loggedErrors)
    }

    @Test
    fun runningOutOfMemoryBecomesTooLargeForPhone() = runTest {
        val job = jobRunner().start { throw OutOfMemoryError() }

        runCurrent()

        assertEquals(JobStatus.Failed(AppError.TooLargeForPhone), job.status.value)
    }

    @Test
    fun aFileErrorOnANearlyFullPhoneIsStorageFull() = runTest {
        // For example MediaStore saying only "Android did not make the new file" (decision 031).
        isStorageLow = true
        val job = jobRunner().start { throw IOException("Android did not make the new file") }

        runCurrent()

        assertEquals(JobStatus.Failed(AppError.StorageFull), job.status.value)
    }

    @Test
    fun aFileErrorWithSpaceLeftIsSomethingWentWrong() = runTest {
        val job = jobRunner().start { throw IOException("Android did not make the new file") }

        runCurrent()

        assertEquals(JobStatus.Failed(AppError.Unknown), job.status.value)
    }

    @Test
    fun failedJobDoesNotStopTheNextOne() = runTest {
        val runner = jobRunner()
        runner.start { error("Broken") }
        val next = runner.start { "next" }

        runCurrent()

        assertEquals(JobStatus.Done("next"), next.status.value)
    }

    @Test
    fun cancelledJobIsNotLoggedAsAnError() = runTest {
        val job = jobRunner().start { awaitCancellation() }
        runCurrent()

        job.cancel()
        runCurrent()

        assertEquals(emptyList<Throwable>(), loggedErrors)
    }
}
