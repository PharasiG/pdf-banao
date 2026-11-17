package io.github.zav.pdfbanao.core.pdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import java.io.File
import java.io.FileDescriptor
import java.io.IOException
import java.io.InputStream
import java.util.UUID

/**
 * Android's `PdfRenderer` for [file]. Every part of the app that draws PDF pages opens it here.
 *
 * On Android 8.0 and 8.1 the file is checked first, so `PdfRenderer` is only ever given PDFs it can
 * open. There, one failed open (a PDF locked with a password, a file that isn't a PDF) leaves an
 * error behind in Android's PDF code, and every later open in the app then fails as "locked" until
 * the app is closed: My PDFs, the viewer and every tool stop working (found on the Android 8
 * emulator in task 5.3, decision 030). Android 9 removed those error checks.
 *
 * The check reads only a few kB ([PdfLooks]). Only a PDF with an `/Encrypt` entry (locked, or only
 * protected against changes) or an unusual end is opened with PdfBox to be sure.
 *
 * @throws SecurityException if the PDF is locked with a password.
 * @throws IOException if it is not a PDF this phone can read.
 */
internal fun openPdfRenderer(
    file: ParcelFileDescriptor,
    context: Context,
): PdfRenderer {
    if (Build.VERSION.SDK_INT <
        Build.VERSION_CODES.P
    ) {
        checkForOldRenderer(file.fileDescriptor, context)
    }
    return PdfRenderer(file)
}

private fun checkForOldRenderer(
    file: FileDescriptor,
    context: Context,
) {
    val size = try {
        Os.fstat(file).st_size
    } catch (error: ErrnoException) {
        throw IOException("Could not read the file", error)
    }
    when (PdfLooks.look(size) { offset, length -> readAt(file, offset, length) }) {
        PdfLook.NotPdf -> throw IOException("Not a PDF")
        PdfLook.NotLocked -> Unit
        PdfLook.NeedsPdfBox -> checkWithPdfBox(file, context)
    }
}

/** Opens the PDF with PdfBox, which doesn't mind failing. Its work file is deleted at once. */
private fun checkWithPdfBox(
    file: FileDescriptor,
    context: Context,
) {
    PDFBoxResourceLoader.init(context)
    val folder = File(File(context.cacheDir, WORK_FOLDER), "check-${UUID.randomUUID()}")
    try {
        if (!folder.mkdirs()) throw IOException("Could not make the folder")
        val memory = MemoryUsageSetting.setupTempFileOnly().setTempDir(folder)
        // No password, like PdfRenderer: a PDF only protected against changes opens without one.
        PDDocument.load(PositionalInputStream(file), "", memory).close()
    } catch (_: InvalidPasswordException) {
        throw SecurityException("The PDF needs its password")
    } finally {
        folder.deleteRecursively()
    }
}

/** Reads up to [length] bytes from [offset], without moving the file's own position. */
private fun readAt(
    file: FileDescriptor,
    offset: Long,
    length: Int,
): ByteArray {
    val bytes = ByteArray(length)
    var done = 0
    while (done < length) {
        val count = pread(file, bytes, done, length - done, offset + done)
        if (count <= 0) break
        done += count
    }
    return if (done == length) bytes else bytes.copyOf(done)
}

private fun pread(
    file: FileDescriptor,
    bytes: ByteArray,
    at: Int,
    length: Int,
    offset: Long,
): Int = try {
    Os.pread(file, bytes, at, length, offset)
} catch (error: ErrnoException) {
    throw IOException("Could not read the file", error)
}

/**
 * The file from its start, read with `pread`: the file's own position doesn't move, and closing
 * the stream doesn't close the file (PdfRenderer opens it next).
 */
private class PositionalInputStream(
    private val file: FileDescriptor,
) : InputStream() {
    private var position = 0L

    override fun read(): Int {
        val one = ByteArray(1)
        return if (read(one, 0, 1) == 1) one[0].toInt() and BYTE_MASK else END_OF_FILE
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        val count = pread(file, buffer, offset, length, position)
        position += count.coerceAtLeast(0)
        return if (count > 0) count else END_OF_FILE
    }

    private companion object {
        const val BYTE_MASK = 0xFF
        const val END_OF_FILE = -1
    }
}

/** The app's work folders in the cache; all deleted when the app starts (FileStore). */
private const val WORK_FOLDER = "work"
