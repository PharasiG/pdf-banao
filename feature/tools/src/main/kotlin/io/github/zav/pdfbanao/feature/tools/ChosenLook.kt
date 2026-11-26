package io.github.zav.pdfbanao.feature.tools

/** How a tapped page looks in a grid of pages ([PageTile]). */
internal enum class ChosenLook {
    /** A thick border and a tick: the page is wanted (Take out pages, PDF to photos). */
    Ticked,

    /** Faded, with a red border and a red cross: the page goes (Remove pages, task 5b.4). */
    Removed,
}
