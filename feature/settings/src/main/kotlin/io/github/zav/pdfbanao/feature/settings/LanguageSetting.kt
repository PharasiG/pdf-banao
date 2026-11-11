package io.github.zav.pdfbanao.feature.settings

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.zav.pdfbanao.core.model.AppLanguage
import java.util.Locale
import javax.inject.Inject

/** The app's own language (PRD F17), which Android keeps for the app. */
interface LanguageSetting {
    /** The language the app is in now: the one the user picked, or else the phone's. */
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
        // Nothing picked yet: the phone's language. The app only has English and Hindi, so any
        // other phone language shows the app in English.
        val language = AppCompatDelegate.getApplicationLocales()[0]?.language
            ?: Locale.getDefault().language
        return if (language == AppLanguage.Hindi.tag) AppLanguage.Hindi else AppLanguage.English
    }

    override fun set(language: AppLanguage) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag))
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal interface LanguageModule {
    @Binds
    fun languageSetting(setting: AppCompatLanguageSetting): LanguageSetting
}
