package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.PrimaryKey
import com.example.data.model.DocumentFormat

@Entity(tableName = "documents")
data class DocumentEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    val title: String,
    val format: String, // DocumentFormat.name
    val formatLabel: String, // Indexed label e.g. "PDF DOCX"
    val originalFileName: String,
    val localFilePath: String?,
    val mimeType: String,
    val editableContent: String,
    val plainText: String,
    val tags: String = "",
    val isPinned: Boolean = false,
    val wordCount: Int = 0,
    val pageCount: Int = 1,
    val sizeBytes: Long = 0L,
    val originDocumentId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val modifiedAt: Long = System.currentTimeMillis(),
    val lastReadOffset: Int = 0,
) {
    val docFormat: DocumentFormat
        get() = DocumentFormat.fromStorage(format)
}

@Fts4(contentEntity = DocumentEntity::class)
@Entity(tableName = "documents_fts")
data class DocumentFtsEntity(
    val title: String,
    val formatLabel: String,
    val tags: String,
    val plainText: String,
)

@Entity(tableName = "conversion_jobs")
data class ConversionJobEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sourceDocumentId: Long?,
    val sourceTitle: String,
    val sourceFormat: String,
    val targetFormat: String,
    val outputFileName: String,
    val outputPath: String,
    val outputSizeBytes: Long,
    val savedDocumentId: Long?,
    val createdAt: Long = System.currentTimeMillis(),
)
