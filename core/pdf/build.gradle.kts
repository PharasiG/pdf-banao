plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.hilt)
}

android {
    namespace = "io.github.zav.pdfbanao.core.pdf"
}

dependencies {
    // PdfCreator's functions take and give :core:model types.
    api(project(":core:model"))
    implementation(project(":core:image"))
    // toUri, for PdfRendererService's addresses.
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.core)

    // Makes our PDFs (docs/decisions/001-pdf-engine.md). Task 6.1 adds its R8 rules.
    implementation(libs.pdfbox.android)

    androidTestImplementation(libs.androidx.exifinterface)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
