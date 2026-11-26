package io.github.zav.pdfbanao.feature.create

import io.github.zav.pdfbanao.core.data.PickedPhotoOrder
import kotlinx.coroutines.CompletableDeferred

/**
 * A phone's photo picker for tests. By default it keeps the tap order, like Android's photo
 * picker. With [keepsTapOrder] false (a phone with Android's older file picker) it puts the photos
 * in the order of their addresses, standing for the order they were taken.
 */
class FakePickedPhotoOrder(
    override var keepsTapOrder: Boolean = true,
) : PickedPhotoOrder {
    /** While not null, [inPageOrder] waits for it, as reading the photos' dates takes a moment. */
    var wait: CompletableDeferred<Unit>? = null

    /** Every list [inPageOrder] had to put in order. */
    val ordered = mutableListOf<List<String>>()

    override suspend fun inPageOrder(photoUris: List<String>): List<String> {
        if (keepsTapOrder) return photoUris
        wait?.await()
        ordered += photoUris
        return photoUris.sorted()
    }
}
