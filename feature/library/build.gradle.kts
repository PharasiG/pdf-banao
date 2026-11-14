plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.library"
}

dependencies {
    // DocumentRepository (the My PDFs list) and openPdfInAnotherApp.
    implementation(project(":core:data"))

    testImplementation(libs.kotlinx.coroutines.test)
}
