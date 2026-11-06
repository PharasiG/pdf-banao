package io.github.zav.pdfbanao.core.model

import kotlinx.serialization.Serializable

/**
 * One page of a PDF that will be made from a photo.
 * Task 2.2 adds the page's rotation, crop and filter (docs/ARCHITECTURE.md §3).
 *
 * Serializable, so the Arrange pages screen can save its pages when Android closes the app in the
 * background (decision 009).
 */
@Serializable
data class PageSource(
    /** The photo's address (a `content://` or `file://` URI, as text). See decision 004. */
    val photoUri: String,
)
