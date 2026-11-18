plugins {
    alias(libs.plugins.pdfbanao.android.application)
    // Makes the open-source licenses list (res/raw/aboutlibraries.json) at build time (decision 032).
    alias(libs.plugins.aboutlibraries.android)
    alias(libs.plugins.pdfbanao.hilt)
}

android {
    namespace = "io.github.zav.pdfbanao"

    defaultConfig {
        // Never change this after the first Play Store upload.
        applicationId = "io.github.zav.pdfbanao"
        versionCode = 1
        versionName = "0.1.0"
    }
}

dependencies {
    // For the clean-up of old work files when the app starts.
    implementation(project(":core:data"))
    // PdfRendererService, for the PDFs' first pages in My PDFs (PdfThumbnails.kt).
    implementation(project(":core:pdf"))
    implementation(project(":core:ui"))

    implementation(project(":feature:create"))
    implementation(project(":feature:library"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:tools"))
    implementation(project(":feature:viewer"))

    implementation(libs.androidx.activity.compose)
    // AppCompatActivity: the per-app language on Android 8-12 (decision 015).
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    // The splash screen on every Android version (decision 032).
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    // The app's image loader, which also shows PDFs' first pages.
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.core)

    // Reads the open-source licenses list in OpenSourceLicensesTest.
    androidTestImplementation(libs.aboutlibraries.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Settings → Open-source licenses (decision 032): the list is made from each library's own
// information while building, without the internet (the same result everywhere).
aboutLibraries {
    offlineMode = true
    collect {
        fetchRemoteLicense = false
        fetchRemoteFunding = false
        // The full texts of the licenses (offline, only their names and links are known): copied
        // from the libraries' own files (decision 032).
        configPath = file("aboutlibraries")
    }
}
