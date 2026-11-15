package io.github.zav.pdfbanao.feature.tools

import io.github.zav.pdfbanao.core.data.JobRunner
import io.github.zav.pdfbanao.core.data.PagePhoto
import io.github.zav.pdfbanao.core.data.PagePhotos
import io.github.zav.pdfbanao.core.data.StoragePermission
import io.github.zav.pdfbanao.core.model.AppError
import io.github.zav.pdfbanao.core.model.JobProgress
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.pdf.PdfPasswordException
import java.io.FileNotFoundException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ToolJobFlowTest {
    private val permission = FakeStoragePermission()
    private lateinit var jobRunner: JobRunner

    private val joined = PdfDocumentInfo(
        id = 7,
        uri = "content://media/external_primary/file/7",
        name = "Bills_joined.pdf",
        sizeBytes = 900_000,
        pageCount = 5,
        createdAt = Instant.parse("2026-11-15T10:00:00Z"),
        isLocked = false,
    )

    private fun TestScope.flow(fieldErrors: Set<AppError> = emptySet()): ToolJobFlow {
        jobRunner = JobRunner(backgroundScope)
        return ToolJobFlow(backgroundScope, jobRunner, permission, fieldErrors)
    }

    @Test
    fun startShowsTheProgressThenTheSavedPdf() = runTest {
        val flow = flow()
        val gate = CompletableDeferred<Unit>()

        flow.start { onProgress ->
            onProgress(JobProgress(2, 5))
            gate.await()
            joined
        }
        runCurrent()
        assertTrue(flow.state.value.isWorking)
        assertEquals(JobProgress(2, 5), flow.state.value.progress)
        gate.complete(Unit)
        runCurrent()

        assertFalse(flow.state.value.isWorking)
        assertEquals(listOf(joined), flow.state.value.savedPdfs)
        flow.onEvent(ToolJobEvent.SavedPdfsOpened)
        assertNull(flow.state.value.savedPdfs)
    }

    @Test
    fun photosEndWithTheSavedPhotosInsteadOfPdfs() = runTest {
        val flow = flow()
        val photos = PagePhotos("Bills", listOf(PagePhoto("content://media/1", pageIndex = 0)))

        flow.startPhotos { onProgress ->
            onProgress(JobProgress(1, 1))
            photos
        }
        runCurrent()

        assertFalse(flow.state.value.isWorking)
        assertEquals(photos, flow.state.value.savedPhotos)
        assertNull(flow.state.value.savedPdfs)
        flow.onEvent(ToolJobEvent.SavedPhotosOpened)
        assertNull(flow.state.value.savedPhotos)
    }

    @Test
    fun theWorkKeepsGoingWhenTheUserSwitchesApps() = runTest {
        val flow = flow()

        flow.start { awaitCancellation() }
        runCurrent()

        assertTrue(jobRunner.isLongJobWorking.value)
    }

    @Test
    fun cancelStopsTheWorkAndGoesBackToTheTool() = runTest {
        val flow = flow()
        var wasCancelled = false
        flow.start {
            try {
                awaitCancellation()
            } finally {
                wasCancelled = true
            }
        }
        runCurrent()

        flow.onEvent(ToolJobEvent.CancelClick)
        runCurrent()

        assertTrue(wasCancelled)
        assertFalse(flow.state.value.isWorking)
        assertNull(flow.state.value.savedPdfs)
    }

    @Test
    fun aProblemIsShownInSimpleWords() = runTest {
        val flow = flow()

        flow.start { throw FileNotFoundException("Gone") }
        runCurrent()

        assertFalse(flow.state.value.isWorking)
        assertEquals(AppError.FileNotFound, flow.state.value.error)
        flow.onEvent(ToolJobEvent.ErrorShown)
        assertNull(flow.state.value.error)
    }

    @Test
    fun aProblemWithWhatWasTypedIsForTheBoxUntilTheUserTypesAgain() = runTest {
        val flow = flow(fieldErrors = setOf(AppError.WrongPassword))

        flow.start { throw PdfPasswordException(wasWrong = true) }
        runCurrent()

        assertFalse(flow.state.value.isWorking)
        assertEquals(AppError.WrongPassword, flow.state.value.fieldError)
        assertNull(flow.state.value.error)
        flow.clearFieldError()
        assertNull(flow.state.value.fieldError)
    }

    @Test
    fun aProblemWithWhatWasTypedGoesAwayWhenStartingAgain() = runTest {
        val flow = flow(fieldErrors = setOf(AppError.WrongPassword))
        flow.start { throw PdfPasswordException(wasWrong = true) }
        runCurrent()

        flow.start { awaitCancellation() }
        runCurrent()

        assertTrue(flow.state.value.isWorking)
        assertNull(flow.state.value.fieldError)
    }

    @Test
    fun otherProblemsStillShowAsNotes() = runTest {
        val flow = flow(fieldErrors = setOf(AppError.WrongPassword))

        flow.start { throw FileNotFoundException("Gone") }
        runCurrent()

        assertEquals(AppError.FileNotFound, flow.state.value.error)
        assertNull(flow.state.value.fieldError)
    }

    @Test
    fun aSecondStartWhileWorkingIsIgnored() = runTest {
        val flow = flow()
        var starts = 0
        flow.start {
            starts++
            awaitCancellation()
        }
        flow.start {
            starts++
            joined
        }
        runCurrent()

        assertEquals(1, starts)
    }

    // Android 8 and 9: the storage permission

    @Test
    fun withoutThePermissionItIsAskedFirstAndTheWorkWaits() = runTest {
        permission.missing = "android.permission.WRITE_EXTERNAL_STORAGE"
        val flow = flow()
        var started = false

        flow.start {
            started = true
            joined
        }
        runCurrent()
        assertEquals(permission.missing, flow.state.value.permissionToAsk)
        assertFalse(started)
        flow.onEvent(ToolJobEvent.PermissionAsked)
        assertNull(flow.state.value.permissionToAsk)
        flow.onEvent(ToolJobEvent.PermissionResult(isGranted = true))
        runCurrent()

        assertTrue(started)
        assertEquals(listOf(joined), flow.state.value.savedPdfs)
    }

    @Test
    fun aRefusedPermissionSaysWhyItIsNeeded() = runTest {
        permission.missing = "android.permission.WRITE_EXTERNAL_STORAGE"
        val flow = flow()
        var started = false

        flow.start {
            started = true
            joined
        }
        flow.onEvent(ToolJobEvent.PermissionResult(isGranted = false))
        runCurrent()

        assertFalse(started)
        assertTrue(flow.state.value.showPermissionNeeded)
        flow.onEvent(ToolJobEvent.PermissionNoteShown)
        assertFalse(flow.state.value.showPermissionNeeded)
    }

    private class FakeStoragePermission : StoragePermission {
        var missing: String? = null

        override fun missingPermission(): String? = missing
    }
}
