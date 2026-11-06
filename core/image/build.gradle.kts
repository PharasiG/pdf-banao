plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.hilt)
}

android {
    namespace = "io.github.zav.pdfbanao.core.image"
}

dependencies {
    // PageSource: the page to draw, with the user's turn, crop and filter.
    api(project(":core:model"))
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
