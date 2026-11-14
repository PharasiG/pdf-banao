package io.github.zav.pdfbanao.feature.viewer

import android.graphics.Bitmap

/**
 * Draws a page of the open PDF for [ViewerScreen]: page [index] (from 0), [widthPx] wide, or null
 * if it can't. The app's version is [ViewerViewModel.pagePicture].
 */
fun interface PdfPageLoader {
    suspend fun load(
        index: Int,
        widthPx: Int,
    ): Bitmap?
}
