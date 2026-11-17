package io.github.zav.pdfbanao.core.data

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue

/**
 * For the tests of the Android 8 and 9 way of saving ([LegacyPdfFolder], [LegacyPhotoFolder]).
 * They run on Android 8 and 9 themselves, and on Android 11 and newer, where an app may write its
 * own files straight into `Documents` and `Pictures` too. Android 10 has neither way, so the test
 * is skipped there (decision 030).
 *
 * On Android 8 and 9 the test app needs the storage permission from the start: Gradle installs it
 * with all its permissions (`adb install -g`). Given while the test runs, Android 8 doesn't apply
 * it.
 */
internal fun allowLegacySaving() {
    assumeTrue(
        "Android 10 can't save the Android 8 and 9 way",
        Build.VERSION.SDK_INT != Build.VERSION_CODES.Q,
    )
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
        check(
            ContextCompat.checkSelfPermission(context, permission) ==
                PackageManager.PERMISSION_GRANTED,
        ) {
            "Install the test app with its permissions (adb install -g), as Gradle does"
        }
    }
}
