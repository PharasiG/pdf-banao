plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.tools"
}

dependencies {
    // My PDFs (DocumentRepository), JobRunner, saving new PDFs (NewPdfSaver).
    implementation(project(":core:data"))

    implementation(libs.androidx.activity.compose)
    // A small picture of each photo in Join's list.
    implementation(libs.coil.compose)
    // Join: hold a PDF and drag it to change the order.
    implementation(libs.reorderable)

    testImplementation(libs.kotlinx.coroutines.test)
    // Tests make the PDF engine's password problems (a wrong password) happen.
    testImplementation(project(":core:pdf"))
}
