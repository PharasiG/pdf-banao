package io.github.zav.pdfbanao.core.data

/**
 * The pictures the camera scanner (ML Kit, decision 012) saves in the app's cache. They are
 * photos of the user's papers (Aadhaar, bank papers …), so the app deletes them as soon as it no
 * longer needs them.
 */
interface ScanFiles {
    /**
     * Deletes the scanner's pictures among [photoUris]. Other photos (from the gallery) are not
     * touched: they belong to the user.
     */
    suspend fun deleteScans(photoUris: List<String>)
}
