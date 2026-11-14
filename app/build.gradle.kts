plugins {
    alias(libs.plugins.pdfbanao.android.application)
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
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)
    // The app's image loader, which also shows PDFs' first pages.
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.core)

    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
