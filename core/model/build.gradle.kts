plugins {
    alias(libs.plugins.pdfbanao.android.library)
    // PageSource is saved with the Arrange pages screen, so edits survive Android closing the app.
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "io.github.zav.pdfbanao.core.model"
}

dependencies {
    api(libs.kotlinx.serialization.core)
}
