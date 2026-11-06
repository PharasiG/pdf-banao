package io.github.zav.pdfbanao.core.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.net.toUri
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Opens Android's print screen for a PDF (PRD F6). There the user picks a printer, or
 * "Save as PDF", and which pages.
 *
 * @param context must be an Activity: the print screen opens on top of it.
 * @param name the PDF's file name; the print screen shows it, without ".pdf".
 */
fun printPdf(
    context: Context,
    pdfUri: String,
    name: String,
    pageCount: Int,
) {
    val jobName = name.removeSuffix(PdfNames.EXTENSION)
    val adapter = PdfPrintAdapter(context.contentResolver, pdfUri.toUri(), jobName, pageCount)
    context.getSystemService(PrintManager::class.java)
        .print(jobName, adapter, PrintAttributes.Builder().build())
}

/**
 * Gives the PDF to Android's print screen as it is. The print screen asks for the pages it needs
 * and draws its own preview, so nothing is drawn here.
 */
private class PdfPrintAdapter(
    private val resolver: ContentResolver,
    private val pdf: Uri,
    private val jobName: String,
    private val pageCount: Int,
) : PrintDocumentAdapter() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainThread = Handler(Looper.getMainLooper())
    private var isFirstLayout = true

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal.isCanceled) {
            callback.onLayoutCancelled()
            return
        }
        val info = PrintDocumentInfo.Builder("$jobName${PdfNames.EXTENSION}")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()
        // The PDF is the same for every paper size, so only the first layout is new.
        callback.onLayoutFinished(info, isFirstLayout)
        isFirstLayout = false
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal,
        callback: WriteResultCallback,
    ) {
        // Copying can take a moment, so it is done off the main thread.
        val copy = scope.launch {
            val isCopied = try {
                val input = resolver.openInputStream(pdf) ?: throw FileNotFoundException()
                input.use { FileOutputStream(destination.fileDescriptor).use(it::copyTo) }
                true
            } catch (_: IOException) {
                false
            }
            mainThread.post {
                when {
                    cancellationSignal.isCanceled -> callback.onWriteCancelled()

                    // The whole PDF; the print screen takes the pages the user chose.
                    isCopied -> callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))

                    else -> callback.onWriteFailed(null)
                }
            }
        }
        cancellationSignal.setOnCancelListener { copy.cancel() }
    }

    override fun onFinish() {
        scope.cancel()
    }
}
