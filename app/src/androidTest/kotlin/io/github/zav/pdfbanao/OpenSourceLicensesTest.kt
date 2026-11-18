package io.github.zav.pdfbanao

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.util.withContext
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The open-source licenses list that the AboutLibraries plugin makes while building the app
 * (Settings → Open-source licenses, decision 032).
 */
@RunWith(AndroidJUnit4::class)
class OpenSourceLicensesTest {
    private val libs = Libs.Builder()
        .withContext(InstrumentationRegistry.getInstrumentation().targetContext)
        .build()

    @Test
    fun everyLibraryHasALicense() {
        val without = libs.libraries.filter { it.licenses.isEmpty() }.map { it.uniqueId }

        assertTrue("Without a license: $without", without.isEmpty())
    }

    @Test
    fun thePdfLibraryIsListedWithTheApacheLicensesFullText() {
        val pdfBox = libs.libraries.single { it.uniqueId == "com.tom-roush:pdfbox-android" }
        val text = pdfBox.licenses.single().licenseContent.orEmpty()

        assertTrue(text.contains("Apache License"))
        assertTrue(text.contains("END OF TERMS AND CONDITIONS"))
    }

    @Test
    fun theOpenSourceLicensesHaveTheirFullTexts() {
        // The other licenses (Google's ML Kit and SDK terms) are web pages; their address is shown.
        val withTexts = setOf("Apache-2.0", "BSD-3-Clause", "Bouncy Castle Licence")
        val missing = libs.licenses
            .filter { it.spdxId in withTexts || it.name in withTexts }
            .filter { it.licenseContent.isNullOrBlank() }
            .map { it.name }

        assertTrue("Without their text: $missing", missing.isEmpty())
    }

    @Test
    fun theCameraScannerIsListed() {
        assertTrue(libs.libraries.any { it.uniqueId.contains("mlkit-document-scanner") })
    }
}
