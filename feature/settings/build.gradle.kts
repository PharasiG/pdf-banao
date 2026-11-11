plugins {
    alias(libs.plugins.pdfbanao.android.feature)
}

android {
    namespace = "io.github.zav.pdfbanao.feature.settings"
}

dependencies {
    // SettingsRepository: the theme and the default PDF options.
    implementation(project(":core:data"))
    // The per-app language (AppCompatDelegate), also on Android 8-12 (decision 015).
    implementation(libs.androidx.appcompat)

    testImplementation(libs.kotlinx.coroutines.test)
}
