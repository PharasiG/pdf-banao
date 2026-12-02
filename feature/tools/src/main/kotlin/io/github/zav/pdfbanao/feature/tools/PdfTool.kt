package io.github.zav.pdfbanao.feature.tools

import androidx.annotation.Keep
import io.github.zav.pdfbanao.core.model.PdfDocumentInfo
import io.github.zav.pdfbanao.core.ui.R
import kotlinx.serialization.Serializable

/**
 * The tools that work on PDFs (PRD F11–F16 and Remove pages, Home's Tools grid). Each one follows the same steps
 * (PRD §5): pick the PDF(s) → simple options → a big start button → progress → Done.
 *
 * @property title the tool's name, as on its Home tile and in its screens' top bar.
 * @property minPdfs how many PDFs it needs: 1, or 2 for Join. More than 1 lets the user pick
 *   several.
 * @property usesLockedPdfs true for the one tool that works only on PDFs locked with a password
 *   (Remove password). The others work only on PDFs without one: a locked PDF first needs its
 *   password removed, and Lock with password doesn't lock a PDF twice.
 * @property refusedNote what the "pick your PDF" step says when a PDF the tool can't use is
 *   picked, with its name (`%1$s`).
 *
 * [Keep]: it is part of a navigation address, so the release build mustn't rename it.
 */
@Keep
@Serializable
enum class PdfTool(
    val title: Int,
    val minPdfs: Int = 1,
    val usesLockedPdfs: Boolean = false,
    val refusedNote: Int = R.string.pick_locked,
) {
    MakeSmaller(R.string.tool_make_smaller),
    Join(R.string.tool_join, minPdfs = 2),
    TakeOutPages(R.string.tool_take_out_pages),
    RemovePages(R.string.tool_remove_pages),
    ArrangePages(R.string.tool_arrange_pages),
    PdfToPhotos(R.string.tool_pdf_to_photos),
    Lock(R.string.tool_lock, refusedNote = R.string.pick_already_locked),
    Unlock(R.string.tool_unlock, usesLockedPdfs = true, refusedNote = R.string.pick_not_locked),
    Sign(R.string.tool_sign),
    WriteOnCopies(R.string.tool_write_on_copies),
    PageNumbers(R.string.tool_page_numbers),
    ;

    /** True for a tool that works on several PDFs at once. */
    val picksMany: Boolean get() = minPdfs > 1

    /** True if the tool works on [document]: see [usesLockedPdfs]. */
    fun canUse(document: PdfDocumentInfo): Boolean = document.isLocked == usesLockedPdfs
}
