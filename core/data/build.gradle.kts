plugins {
    alias(libs.plugins.pdfbanao.android.library)
    alias(libs.plugins.pdfbanao.hilt)
    alias(libs.plugins.room)
}

android {
    namespace = "io.github.zav.pdfbanao.core.data"
}

room3 {
    // The database's shape, one file per version. Kept in git, so later versions can be checked
    // against it and moved forward without losing the My PDFs list.
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    // Screens use these types from JobRunner and PhotosToPdf (JobProgress, AppError, StateFlow).
    api(project(":core:model"))
    api(libs.kotlinx.coroutines.core)

    // For the error types that become AppErrors (UnreadablePhotoException).
    implementation(project(":core:image"))
    implementation(project(":core:pdf"))

    // Which photo picker the phone has (PickedPhotoOrder). Already in the app through Compose.
    implementation(libs.androidx.activity)
    implementation(libs.androidx.annotation)
    // FileProvider, for PDFs saved on Android 8 and 9.
    implementation(libs.androidx.core.ktx)
    // "PDF to photos": the time each photo was taken, so galleries show the pages in order.
    // Already in the app through :core:image.
    implementation(libs.androidx.exifinterface)
    // The user's settings (SettingsRepository).
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.room.runtime)
    implementation(libs.sqlite.framework)
    ksp(libs.room.compiler)

    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
