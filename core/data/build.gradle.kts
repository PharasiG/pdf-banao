plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.hilt)
}

android {
    namespace = "io.github.zav.pdfbanao.core.data"
}

dependencies {
    // Screens use these types from JobRunner and PhotosToPdf (JobProgress, AppError, StateFlow).
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.core)

    // For the error types that become AppErrors (UnreadablePhotoException).
    implementation(project(":core:image"))
    implementation(project(":core:pdf"))

    testImplementation(libs.kotlinx.coroutines.test)
}
