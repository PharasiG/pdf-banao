plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.viewer"
}

dependencies {
    // JobRunner (opening a PDF) and sharePdfIntent.
    implementation(project(":core:data"))
    // PdfRendererService: opens the PDF and draws its pages.
    implementation(project(":core:pdf"))
    // Pinch and double-tap zoom on each page (decision 019).
    implementation(libs.zoomable)

    testImplementation(libs.kotlinx.coroutines.test)
}
