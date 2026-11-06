plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.create"
}

dependencies {
    // JobRunner and PhotosToPdf, which make the PDF.
    implementation(project(":core:data"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.reorderable)

    testImplementation(libs.kotlinx.coroutines.test)
}
