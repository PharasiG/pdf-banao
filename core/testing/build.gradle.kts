plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.android.library.compose)
}

android {
    namespace = "io.github.zav.pdfbanao.core.testing"
}

// Helpers for the features' screen tests (androidTest only; never part of the app).
dependencies {
    // The app's theme, to show screens in light and dark.
    api(project(":core:ui"))
    api(libs.androidx.compose.ui.test.junit4)
    // Google's Accessibility Test Framework (task 5.2).
    api(libs.accessibility.test.framework)
    // Its checks and results are Guava sets.
    implementation(libs.guava)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    // The test's own activity for setContent.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
