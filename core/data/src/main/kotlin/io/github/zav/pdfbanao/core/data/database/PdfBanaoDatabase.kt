package io.github.zav.pdfbanao.core.data.database

import androidx.room3.Database
import androidx.room3.RoomDatabase

/**
 * The app's database. For now it only has the My PDFs list (`documents`).
 *
 * When a table changes, raise [version] and add a migration, so people keep their list.
 * The shape of each version is saved in `core/data/schemas/`.
 */
@Database(entities = [DocumentEntity::class], version = 1, exportSchema = true)
internal abstract class PdfBanaoDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao

    companion object {
        const val FILE_NAME = "pdfbanao.db"
    }
}
