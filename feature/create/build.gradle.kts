plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.create"
}

dependencies {
    // JobRunner and PhotosToPdf, which make the PDF.
    implementation(project(":core:data"))
    // PageLook: the small pictures show each page turned, cut and coloured as the user chose.
    implementation(project(":core:image"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.coil.compose)
    implementation(libs.krop.ui)
    implementation(libs.reorderable)

    testImplementation(libs.kotlinx.coroutines.test)
}
