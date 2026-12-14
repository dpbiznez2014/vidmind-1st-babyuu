package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "offline_documents")
data class OfflineDocumentEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val videoId: String,
    val videoUrl: String,
    val title: String,
    val channelName: String,
    val durationLabel: String,
    val language: String,
    val difficulty: String,
    val visualStyle: String,
    val transcriptStatus: String,
    val contentJson: String,
    val pageCountEstimate: Int,
    val diagramCount: Int,
    val pdfLocalPath: String? = null,
    val pendingSync: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_flashcards")
data class OfflineFlashcardEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val documentId: String,
    val documentTitle: String,
    val front: String,
    val back: String,
    val extraExplanation: String,
    val difficulty: String,
    val mastered: Boolean,
    val repetitions: Int,
    val intervalDays: Int,
    val easeFactor: Double,
    val nextReviewEpochMs: Long,
    val pendingSync: Boolean = false,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_exported_files")
data class OfflineExportedFileEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    val fileType: String, // "PDF", "PPTX", "AUDIO", "COMPARISON_PDF"
    val filePath: String,
    val sizeBytes: Long,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Dao
interface OfflineStudyDao {
    @Query("SELECT * FROM offline_documents WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeDocuments(userId: String): Flow<List<OfflineDocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocument(doc: OfflineDocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDocuments(docs: List<OfflineDocumentEntity>)

    @Query("SELECT * FROM offline_documents WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncDocuments(userId: String): List<OfflineDocumentEntity>

    @Query("DELETE FROM offline_documents WHERE id = :docId")
    suspend fun deleteDocument(docId: String)

    @Query("SELECT * FROM offline_flashcards WHERE userId = :userId ORDER BY nextReviewEpochMs ASC")
    fun observeFlashcards(userId: String): Flow<List<OfflineFlashcardEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcard(card: OfflineFlashcardEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFlashcards(cards: List<OfflineFlashcardEntity>)

    @Query("SELECT * FROM offline_flashcards WHERE userId = :userId AND pendingSync = 1")
    suspend fun getPendingSyncFlashcards(userId: String): List<OfflineFlashcardEntity>

    @Query("DELETE FROM offline_flashcards WHERE id = :cardId")
    suspend fun deleteFlashcard(cardId: String)

    @Query("SELECT * FROM offline_exported_files WHERE userId = :userId ORDER BY createdAtMs DESC")
    fun observeExportedFiles(userId: String): Flow<List<OfflineExportedFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExportedFile(file: OfflineExportedFileEntity)

    @Query("DELETE FROM offline_exported_files WHERE id = :id")
    suspend fun deleteExportedFile(id: String)
}

@Database(
    entities = [
        OfflineDocumentEntity::class,
        OfflineFlashcardEntity::class,
        OfflineExportedFileEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppOfflineDatabase : RoomDatabase() {
    abstract fun offlineStudyDao(): OfflineStudyDao

    companion object {
        @Volatile
        private var INSTANCE: AppOfflineDatabase? = null

        fun getInstance(context: Context): AppOfflineDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppOfflineDatabase::class.java,
                    "videomind_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
