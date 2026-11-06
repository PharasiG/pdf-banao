package io.github.zav.pdfbanao.core.data.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/**
 * One row of the `documents` table: a PDF in My PDFs (docs/ARCHITECTURE.md §5).
 * The file itself stays where it is; this only remembers it.
 */
@Entity(
    tableName = "documents",
    // One row per file.
    indices = [Index(value = ["uri"], unique = true)],
)
internal data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    /** The file's address (a `content://` URI, as text). */
    val uri: String,
    /** The file's name, with ".pdf". */
    @ColumnInfo(name = "displayName")
    val displayName: String,
    val sizeBytes: Long,
    val pageCount: Int,
    /** When the app made or first opened it, in milliseconds since 1970 (UTC). */
    val createdAt: Long,
    /** When the user last opened it in the app, or null if never. Used from task 3.1. */
    val lastOpenedAt: Long? = null,
    /** [DocumentSource.name]: made by the app, or opened from elsewhere. */
    val source: String,
    val isLocked: Boolean = false,
)

/** Where a PDF in My PDFs came from. */
internal enum class DocumentSource {
    /** The app made it. */
    Created,

    /** The user opened it in the app from somewhere else (task 3.4). */
    Imported,
}
