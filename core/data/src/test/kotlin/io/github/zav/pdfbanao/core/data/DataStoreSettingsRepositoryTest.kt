package io.github.zav.pdfbanao.core.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.PdfOptions
import io.github.zav.pdfbanao.core.model.Quality
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file: File get() = File(folder.root, "settings.preferences_pb")

    private fun TestScope.repository() = DataStoreSettingsRepository(
        PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }),
    )

    @Test
    fun startsWithThePrdDefaults() = runTest {
        val settings = repository()

        assertEquals(AppTheme.FollowPhone, settings.theme.first())
        // PRD F4: A4, small margin, medium quality.
        assertEquals(PdfOptions(), settings.defaultPdfOptions.first())
    }

    @Test
    fun keepsTheChoices() = runTest {
        val settings = repository()
        val options =
            PdfOptions(pageSize = PageSize.Legal, margin = Margin.None, quality = Quality.High)

        settings.setTheme(AppTheme.Dark)
        settings.updateDefaultPdfOptions { options }

        assertEquals(AppTheme.Dark, settings.theme.first())
        assertEquals(options, settings.defaultPdfOptions.first())
    }

    @Test
    fun aSizeLimitIsNeverADefault() = runTest {
        val settings = repository()

        settings.updateDefaultPdfOptions {
            PdfOptions(quality = Quality.Small, targetSizeBytes = 200_000)
        }

        assertEquals(PdfOptions(quality = Quality.Small), settings.defaultPdfOptions.first())
    }

    @Test
    fun eachChangeKeepsTheOthers() = runTest {
        val settings = repository()

        settings.updateDefaultPdfOptions { it.copy(quality = Quality.High) }
        settings.updateDefaultPdfOptions { it.copy(margin = Margin.Big) }

        assertEquals(
            PdfOptions(margin = Margin.Big, quality = Quality.High),
            settings.defaultPdfOptions.first(),
        )
    }

    @Test
    fun anUnknownStoredChoiceFallsBackToTheDefault() = runTest {
        // For example a choice a later version removed. Written as DataStore writes it.
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        store.updateData {
            it.toMutablePreferences().apply {
                set(stringPreferencesKey("quality"), "Ultra")
                set(stringPreferencesKey("theme"), "Blue")
            }
        }
        val settings = DataStoreSettingsRepository(store)

        assertEquals(Quality.Medium, settings.defaultPdfOptions.first().quality)
        assertEquals(AppTheme.FollowPhone, settings.theme.first())
    }
}
