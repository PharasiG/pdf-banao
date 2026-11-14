plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.tools"
}

dependencies {
    // My PDFs (DocumentRepository), JobRunner, saving new PDFs (NewPdfSaver).
    implementation(project(":core:data"))

    testImplementation(libs.kotlinx.coroutines.test)
}
