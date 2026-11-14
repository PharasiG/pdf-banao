package io.github.zav.pdfbanao.feature.tools

import androidx.annotation.Keep
import io.github.zav.pdfbanao.core.ui.R
import kotlinx.serialization.Serializable

/**
 * The tools that work on PDFs (PRD F11–F16, Home's Tools grid). Each one follows the same steps
 * (PRD §5): pick the PDF(s) → simple options → a big start button → progress → Done.
 *
 * @property title the tool's name, as on its Home tile and in its screens' top bar.
 * @property minPdfs how many PDFs it needs: 1, or 2 for Join. More than 1 lets the user pick
 *   several.
 * @property usesLockedPdfs true for the one tool that works on a PDF locked with a password
 *   (Remove password). The others first need the password removed.
 *
 * [Keep]: it is part of a navigation address, so the release build mustn't rename it.
 */
@Keep
@Serializable
enum class PdfTool(
    val title: Int,
    val minPdfs: Int = 1,
    val usesLockedPdfs: Boolean = false,
) {
    MakeSmaller(R.string.tool_make_smaller),
    Join(R.string.tool_join, minPdfs = 2),
    TakeOutPages(R.string.tool_take_out_pages),
    ArrangePages(R.string.tool_arrange_pages),
    PdfToPhotos(R.string.tool_pdf_to_photos),
    Lock(R.string.tool_lock),
    Unlock(R.string.tool_unlock, usesLockedPdfs = true),
    ;

    /** True for a tool that works on several PDFs at once. */
    val picksMany: Boolean get() = minPdfs > 1
}
