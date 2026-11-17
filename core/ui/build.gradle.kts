plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.android.library.compose)
}

android {
    namespace = "io.github.zav.pdfbanao.core.ui"
}

dependencies {
    api(libs.androidx.compose.material3)
    // For AppError, whose messages live here with all the other text.
    api(project(":core:model"))

    // PdfDocumentRow shows the PDF's first page (PdfThumbnail) through the app's image loader.
    implementation(libs.coil.compose)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
