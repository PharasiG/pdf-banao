package io.github.zav.pdfbanao.core.data

import android.content.Context
import android.provider.DocumentsContract
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.FileNotFoundException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * "Save as" (PRD F5): puts a copy of a PDF where the user chose with Android's "save to" screen
 * (`ActivityResultContracts.CreateDocument`): Downloads, Google Drive, an SD card …
 */
interface SaveAs {
    /**
     * Copies the PDF at [fromUri] into the new, empty file [toUri] that Android's "save to" screen
     * made. If the copy fails or is cancelled, the new file is deleted again, so no broken file is
     * left there. Run it with [JobRunner], which turns errors into simple messages.
     */
    suspend fun copy(
        fromUri: String,
        toUri: String,
    )
}

internal class ContentResolverSaveAs @Inject constructor(
    @ApplicationContext private val context: Context,
) : SaveAs {
    override suspend fun copy(
        fromUri: String,
        toUri: String,
    ) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val target = toUri.toUri()
        var isCopied = false
        try {
            val input = resolver.openInputStream(fromUri.toUri())
                ?: throw FileNotFoundException("Could not open the PDF")
            input.use {
                val output = resolver.openOutputStream(target, "w")
                    ?: throw FileNotFoundException("Could not open the new file")
                output.use(input::copyTo)
            }
            isCopied = true
        } finally {
            if (!isCopied) {
                // NonCancellable: after Cancel, this clean-up must still run. Some places can't
                // delete files; then the empty file stays, which is all that can be done.
                withContext(NonCancellable) {
                    runCatching { DocumentsContract.deleteDocument(resolver, target) }
                }
            }
        }
    }
}
