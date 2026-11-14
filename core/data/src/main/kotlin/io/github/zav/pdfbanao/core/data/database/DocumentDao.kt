package io.github.zav.pdfbanao.core.data.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/** Reads and writes the `documents` table. */
@Dao
internal interface DocumentDao {
    /**
     * Adds a row and gives back its new id. A row for the same file (same `uri`) is replaced:
     * the file's name can come back after the old file was deleted outside the app.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(document: DocumentEntity): Long

    @Query("SELECT * FROM documents WHERE id = :id")
    suspend fun get(id: Long): DocumentEntity?

    @Query("SELECT * FROM documents WHERE uri = :uri")
    suspend fun getByUri(uri: String): DocumentEntity?

    /** Every row, newest first. A new list comes each time the table changes. */
    @Query("SELECT * FROM documents ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<DocumentEntity>>

    /** Every row, once. */
    @Query("SELECT * FROM documents")
    suspend fun getAll(): List<DocumentEntity>

    @Query("UPDATE documents SET displayName = :name, sizeBytes = :sizeBytes WHERE id = :id")
    suspend fun updateNameAndSize(
        id: Long,
        name: String,
        sizeBytes: Long,
    )

    /** After a rename: the address changes on Android 8 and 9. */
    @Query(
        "UPDATE documents SET uri = :uri, displayName = :name, sizeBytes = :sizeBytes " +
            "WHERE id = :id",
    )
    suspend fun updateFile(
        id: Long,
        uri: String,
        name: String,
        sizeBytes: Long,
    )

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun delete(id: Long)
}
