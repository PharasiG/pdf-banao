package io.github.zav.pdfbanao.core.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The permission the app needs before it can save a PDF in `Documents/PDF Banao`.
 *
 * Only Android 8 and 9 need one (`WRITE_EXTERNAL_STORAGE`, docs/ARCHITECTURE.md §5). Android 10
 * and newer let the app save its own files without asking. The manifest asks for the permission
 * only on Android 9 and older (`maxSdkVersion="28"`).
 */
interface StoragePermission {
    /** The permission to ask the user for before saving, or null if the app may already save. */
    fun missingPermission(): String?
}

internal class AndroidStoragePermission @Inject constructor(
    @ApplicationContext private val context: Context,
) : StoragePermission {
    override fun missingPermission(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        val state = ContextCompat.checkSelfPermission(context, permission)
        return permission.takeIf { state != PackageManager.PERMISSION_GRANTED }
    }
}
