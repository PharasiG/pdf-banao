package io.github.zav.pdfbanao.core.ui.text

import androidx.annotation.StringRes
import io.github.zav.pdfbanao.core.model.Margin
import io.github.zav.pdfbanao.core.model.PageSize
import io.github.zav.pdfbanao.core.model.Quality
import io.github.zav.pdfbanao.core.ui.R

// The words for the PDF options, the same in the Options sheet and in Settings.

@get:StringRes
val PageSize.labelRes: Int
    get() = when (this) {
        PageSize.A4 -> R.string.page_size_a4
        PageSize.Letter -> R.string.page_size_letter
        PageSize.Legal -> R.string.page_size_legal
        PageSize.SameAsPhoto -> R.string.page_size_same_as_photo
    }

@get:StringRes
val Margin.labelRes: Int
    get() = when (this) {
        Margin.None -> R.string.margin_none
        Margin.Small -> R.string.margin_small
        Margin.Big -> R.string.margin_big
    }

@get:StringRes
val Quality.labelRes: Int
    get() = when (this) {
        Quality.High -> R.string.quality_high
        Quality.Medium -> R.string.quality_medium
        Quality.Small -> R.string.quality_small
    }
