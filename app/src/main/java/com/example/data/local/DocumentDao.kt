package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DocumentDao {
    @Query("SELECT * FROM documents ORDER BY isPinned DESC, modifiedAt DESC")
    fun observeAllDocuments(): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    fun observeDocumentById(id: Long): Flow<DocumentEntity?>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getDocumentById(id: Long): DocumentEntity?

    @Query(
        """
        SELECT documents.* FROM documents
        JOIN documents_fts ON documents.id = documents_fts.rowid
        WHERE documents_fts MATCH :ftsQuery
        ORDER BY documents.isPinned DESC, documents.modifiedAt DESC
        """
    )
    fun searchDocumentsFts(ftsQuery: String): Flow<List<DocumentEntity>>

    @Query(
        """
        SELECT * FROM documents
        WHERE title LIKE '%' || :likeQuery || '%'
           OR plainText LIKE '%' || :likeQuery || '%'
           OR tags LIKE '%' || :likeQuery || '%'
           OR formatLabel LIKE '%' || :likeQuery || '%'
        ORDER BY isPinned DESC, modifiedAt DESC
        """
    )
    fun searchDocumentsFallback(likeQuery: String): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDocument(document: DocumentEntity): Long

    @Update
    suspend fun updateDocument(document: DocumentEntity)

    @Delete
    suspend fun deleteDocument(document: DocumentEntity)

    @Query("UPDATE documents SET isPinned = :pinned, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean, modifiedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET title = :title, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun renameDocument(id: Long, title: String, modifiedAt: Long = System.currentTimeMillis())

    @Query("UPDATE documents SET tags = :tags, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updateTags(id: Long, tags: String, modifiedAt: Long = System.currentTimeMillis())

    @Query(
        """
        UPDATE documents
        SET editableContent = :content,
            plainText = :plainText,
            wordCount = :wordCount,
            sizeBytes = :sizeBytes,
            modifiedAt = :modifiedAt
        WHERE id = :id
        """
    )
    suspend fun updateContent(
        id: Long,
        content: String,
        plainText: String,
        wordCount: Int,
        sizeBytes: Long,
        modifiedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE documents SET lastReadOffset = :offset WHERE id = :id")
    suspend fun updateReadOffset(id: Long, offset: Int)

    @Query("SELECT COUNT(*) FROM documents")
    fun observeDocumentCount(): Flow<Int>

    @Query("SELECT * FROM conversion_jobs ORDER BY createdAt DESC LIMIT 30")
    fun observeRecentConversions(): Flow<List<ConversionJobEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversionJob(job: ConversionJobEntity): Long

    @Query("DELETE FROM conversion_jobs WHERE id = :id")
    suspend fun deleteConversionJob(id: Long)
}
