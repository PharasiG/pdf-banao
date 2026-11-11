package io.github.zav.pdfbanao.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.zav.pdfbanao.core.model.AppLanguage
import javax.inject.Inject

/** The app's own language (PRD F17), which Android keeps for the app. */
interface LanguageSetting {
    fun current(): AppLanguage

    /** Changes the app's language. Android then redraws the open screens in it. */
    fun set(language: AppLanguage)
}

/**
 * [LanguageSetting] with Android's per-app language: the system's on Android 13 and newer (it also
 * shows in the phone's Settings → Apps → PDF Banao → Language), AppCompat's on older phones.
 * Only call it on the main thread.
 */
internal class AppCompatLanguageSetting @Inject constructor() : LanguageSetting {
    override fun current(): AppLanguage {
        val chosen = AppCompatDelegate.getApplicationLocales()[0]?.language
        return AppLanguage.entries.firstOrNull { it.tag != null && it.tag == chosen }
            ?: AppLanguage.Phone
    }

    override fun set(language: AppLanguage) {
        val locales = language.tag?.let(LocaleListCompat::forLanguageTags)
            ?: LocaleListCompat.getEmptyLocaleList()
        AppCompatDelegate.setApplicationLocales(locales)
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface LanguageModule {
    @Binds
    fun languageSetting(setting: AppCompatLanguageSetting): LanguageSetting
}
