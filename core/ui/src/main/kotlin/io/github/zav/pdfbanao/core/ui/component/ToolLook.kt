package io.github.zav.pdfbanao.core.ui.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.zav.pdfbanao.core.ui.R
import io.github.zav.pdfbanao.core.ui.theme.ToolKind

/**
 * How each tool looks wherever it is offered: its name, its picture and its kind of job, which
 * gives its colour (decision 034). In the order Home's Tools grid shows them: tools that work on
 * pages sit together, and so do the two password tools.
 */
enum class ToolLook(
    @param:StringRes val label: Int,
    @param:DrawableRes val icon: Int,
    val kind: ToolKind,
) {
    IdCard(R.string.tool_id_card, R.drawable.ic_id_card, ToolKind.IdCard),
    MakeSmaller(R.string.tool_make_smaller, R.drawable.ic_compress, ToolKind.MakeSmaller),
    Join(R.string.tool_join, R.drawable.ic_library_add, ToolKind.Join),
    ArrangePages(R.string.tool_arrange_pages, R.drawable.ic_swap_vert, ToolKind.Arrange),
    TakeOutPages(R.string.tool_take_out_pages, R.drawable.ic_content_cut, ToolKind.TakeOut),
    RemovePages(R.string.tool_remove_pages, R.drawable.ic_delete, ToolKind.Remove),
    PdfToPhotos(R.string.tool_pdf_to_photos, R.drawable.ic_image, ToolKind.ToPhotos),
    MakePhotoSmaller(
        R.string.tool_make_photo_smaller,
        R.drawable.ic_photo_size_select_small,
        ToolKind.MakeSmaller,
    ),
    Lock(R.string.tool_lock, R.drawable.ic_lock, ToolKind.Password),
    Unlock(R.string.tool_unlock, R.drawable.ic_lock_open, ToolKind.Password),
    Sign(R.string.tool_sign, R.drawable.ic_signature, ToolKind.WriteOn),
    WriteOnCopies(R.string.tool_write_on_copies, R.drawable.ic_stylus_note, ToolKind.WriteOn),
    PageNumbers(R.string.tool_page_numbers, R.drawable.ic_format_list_numbered, ToolKind.WriteOn),
}
