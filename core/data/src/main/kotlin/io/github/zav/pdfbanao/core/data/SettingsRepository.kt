package io.github.zav.pdfbanao.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.PdfOptions
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The user's settings (PRD F18), kept on the phone. Until the user changes one, it has the PRD's
 * default. The app's language isn't here: Android keeps it (per-app language, decision 015).
 */
interface SettingsRepository {
    /** The app's look. [AppTheme.FollowPhone] until the user picks another. */
    val theme: Flow<AppTheme>

    /**
     * The options every new PDF starts with: page size, margin and quality (PRD F4's defaults
     * until the user changes them). Never a size limit: that is chosen for each PDF.
     */
    val defaultPdfOptions: Flow<PdfOptions>

    suspend fun setTheme(theme: AppTheme)

    /**
     * Changes the default options with [change], in one step, so quick changes one after another
     * all count. Only the page size, margin and quality are kept.
     */
    suspend fun updateDefaultPdfOptions(change: (PdfOptions) -> PdfOptions)
}

/** [SettingsRepository] in a DataStore file (`files/datastore/settings.preferences_pb`). */
internal class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {
    private val preferences: Flow<Preferences> = dataStore.data.catch { error ->
        // The file can't be read: show the defaults rather than stop the app.
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val theme: Flow<AppTheme> = preferences
        .map { it[THEME].toEnum(AppTheme.FollowPhone) }
        .distinctUntilChanged()

    override val defaultPdfOptions: Flow<PdfOptions> = preferences
        .map { it.pdfOptions() }
        .distinctUntilChanged()

    override suspend fun setTheme(theme: AppTheme) {
        dataStore.edit { it[THEME] = theme.name }
    }

    override suspend fun updateDefaultPdfOptions(change: (PdfOptions) -> PdfOptions) {
        dataStore.edit {
            val options = change(it.pdfOptions())
            it[PAGE_SIZE] = options.pageSize.name
            it[MARGIN] = options.margin.name
            it[QUALITY] = options.quality.name
        }
    }

    private fun Preferences.pdfOptions(): PdfOptions {
        val defaults = PdfOptions()
        return PdfOptions(
            pageSize = this[PAGE_SIZE].toEnum(defaults.pageSize),
            margin = this[MARGIN].toEnum(defaults.margin),
            quality = this[QUALITY].toEnum(defaults.quality),
        )
    }

    private companion object {
        // Stored by name, so reordering the choices later doesn't change what users picked.
        val THEME = stringPreferencesKey("theme")
        val PAGE_SIZE = stringPreferencesKey("page_size")
        val MARGIN = stringPreferencesKey("margin")
        val QUALITY = stringPreferencesKey("quality")
    }
}

/** The choice with this name, or [default] if there is none (for example a choice removed later). */
private inline fun <reified T : Enum<T>> String?.toEnum(default: T): T =
    enumValues<T>().firstOrNull { it.name == this } ?: default
