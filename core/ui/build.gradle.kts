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
    // The crop screen (CropPageDialog) and pages' look on screen, shared by Photos to PDF, ID card
    // and Make photo smaller (task 5b.6): Krop draws the frame, PageLook turns and cuts the photo.
    implementation(project(":core:image"))
    implementation(libs.krop.ui)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
