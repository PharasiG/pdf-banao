package io.github.zav.pdfbanao.feature.create

import io.github.zav.pdfbanao.core.data.SettingsRepository
import io.github.zav.pdfbanao.core.model.AppTheme
import io.github.zav.pdfbanao.core.model.PdfOptions
import kotlinx.coroutines.flow.MutableStateFlow

/** Settings kept in memory. Starts with the PRD's defaults. */
class FakeSettingsRepository : SettingsRepository {
    override val theme = MutableStateFlow(AppTheme.FollowPhone)
    override val defaultPdfOptions = MutableStateFlow(PdfOptions())

    override suspend fun setTheme(theme: AppTheme) {
        this.theme.value = theme
    }

    override suspend fun updateDefaultPdfOptions(change: (PdfOptions) -> PdfOptions) {
        defaultPdfOptions.value = change(defaultPdfOptions.value).copy(targetSizeBytes = null)
    }
}
