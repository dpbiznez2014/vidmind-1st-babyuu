package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.local.OfflineDocumentEntity
import com.example.data.local.OfflineExportedFileEntity
import com.example.data.local.OfflineFlashcardEntity
import com.example.data.local.OfflineStudyDao
import com.example.domain.FirestoreComparison
import com.example.domain.FirestoreFlashcard
import com.example.domain.FirestorePresentation
import com.example.domain.FirestoreQuizAttempt
import com.example.domain.FirestoreStudyDocument
import com.example.domain.FirestoreTutorMessage
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FirestoreStudyRepository(
    private val db: FirebaseFirestore,
    private val offlineDao: OfflineStudyDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context, offlineDao: OfflineStudyDao) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        offlineDao = offlineDao
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Sessão Google necessária para aceder aos dados na nuvem.")
    }

    private fun isSafeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { UUID.randomUUID().toString() }

    private fun unwrapAndLogStreamError(error: Throwable, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(ex, OperationType.LIST, path)
        }
        throw error
    }

    // --- Documents ---

    fun observeDocuments(userId: String): Flow<List<FirestoreStudyDocument>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/documents"
        emitAll(
            db.collection("users").document(uid).collection("documents")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    val list = snapshot.toObjects(
                        FirestoreStudyDocument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    list.filter { it.offlineDownloaded }.forEach { doc ->
                        offlineDao.upsertDocument(
                            OfflineDocumentEntity(
                                id = doc.id,
                                userId = uid,
                                videoId = doc.videoId,
                                videoUrl = doc.videoUrl,
                                title = doc.title,
                                channelName = doc.channelName,
                                durationLabel = doc.durationLabel,
                                language = doc.language,
                                difficulty = doc.difficulty,
                                visualStyle = doc.visualStyle,
                                transcriptStatus = doc.transcriptStatus,
                                contentJson = doc.contentJson,
                                pageCountEstimate = doc.pageCountEstimate.toInt(),
                                diagramCount = doc.diagramCount.toInt(),
                                pendingSync = false
                            )
                        )
                    }
                    list
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    fun observeOfflineDocuments(userId: String): Flow<List<OfflineDocumentEntity>> =
        offlineDao.observeDocuments(userId)

    fun observeExportedFiles(userId: String): Flow<List<OfflineExportedFileEntity>> =
        offlineDao.observeExportedFiles(userId)

    suspend fun registerExportedFile(file: OfflineExportedFileEntity) {
        offlineDao.insertExportedFile(file)
    }

    suspend fun deleteExportedFile(id: String) {
        offlineDao.deleteExportedFile(id)
    }

    suspend fun saveStudyDocument(doc: FirestoreStudyDocument): Result<String> {
        val docId = isSafeId(doc.id.ifBlank { "doc_${System.currentTimeMillis()}" })
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/documents/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("documents").document(docId)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "videoId" to doc.videoId.take(64),
                "videoUrl" to doc.videoUrl.take(500),
                "title" to doc.title.take(240).ifBlank { "Documento VideoMind IA" },
                "channelName" to doc.channelName.take(160),
                "durationLabel" to doc.durationLabel.take(40),
                "language" to doc.language.take(50),
                "difficulty" to doc.difficulty,
                "visualStyle" to doc.visualStyle,
                "transcriptStatus" to doc.transcriptStatus,
                "contentJson" to doc.contentJson.take(690_000),
                "pageCountEstimate" to doc.pageCountEstimate.coerceIn(1L, 100L),
                "diagramCount" to doc.diagramCount.coerceIn(0L, 20L),
                "offlineDownloaded" to doc.offlineDownloaded,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            if (doc.offlineDownloaded) {
                offlineDao.upsertDocument(
                    OfflineDocumentEntity(
                        id = docId,
                        userId = uid,
                        videoId = doc.videoId,
                        videoUrl = doc.videoUrl,
                        title = doc.title,
                        channelName = doc.channelName,
                        durationLabel = doc.durationLabel,
                        language = doc.language,
                        difficulty = doc.difficulty,
                        visualStyle = doc.visualStyle,
                        transcriptStatus = doc.transcriptStatus,
                        contentJson = doc.contentJson,
                        pageCountEstimate = doc.pageCountEstimate.toInt(),
                        diagramCount = doc.diagramCount.toInt(),
                        pendingSync = false
                    )
                )
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateStudyDocumentContent(
        docId: String,
        title: String,
        contentJson: String,
        diagramCount: Long,
        offlineDownloaded: Boolean
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/documents/$docId"
        return try {
            val uid = requireUserId()
            require(docId.isNotBlank())
            val ref = db.collection("users").document(uid).collection("documents").document(docId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "title" to title.take(240),
                    "contentJson" to contentJson.take(690_000),
                    "diagramCount" to diagramCount.coerceIn(0L, 20L),
                    "offlineDownloaded" to offlineDownloaded,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleDocumentOffline(doc: FirestoreStudyDocument, downloadOffline: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Não autenticado"))
        if (downloadOffline) {
            offlineDao.upsertDocument(
                OfflineDocumentEntity(
                    id = doc.id,
                    userId = uid,
                    videoId = doc.videoId,
                    videoUrl = doc.videoUrl,
                    title = doc.title,
                    channelName = doc.channelName,
                    durationLabel = doc.durationLabel,
                    language = doc.language,
                    difficulty = doc.difficulty,
                    visualStyle = doc.visualStyle,
                    transcriptStatus = doc.transcriptStatus,
                    contentJson = doc.contentJson,
                    pageCountEstimate = doc.pageCountEstimate.toInt(),
                    diagramCount = doc.diagramCount.toInt(),
                    pendingSync = false
                )
            )
        } else {
            offlineDao.deleteDocument(doc.id)
        }
        return updateStudyDocumentContent(
            docId = doc.id,
            title = doc.title,
            contentJson = doc.contentJson,
            diagramCount = doc.diagramCount,
            offlineDownloaded = downloadOffline
        )
    }

    suspend fun deleteDocument(docId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/documents/$docId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("documents").document(docId)
            docPath = ref.path
            ref.delete().await()
            offlineDao.deleteDocument(docId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- Flashcards ---

    fun observeFlashcards(userId: String): Flow<List<FirestoreFlashcard>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/flashcards"
        emitAll(
            db.collection("users").document(uid).collection("flashcards")
                .orderBy("nextReviewEpochMs", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    val cards = snapshot.toObjects(
                        FirestoreFlashcard::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    offlineDao.upsertFlashcards(
                        cards.map { c ->
                            OfflineFlashcardEntity(
                                id = c.id,
                                userId = uid,
                                documentId = c.documentId,
                                documentTitle = c.documentTitle,
                                front = c.front,
                                back = c.back,
                                extraExplanation = c.extraExplanation,
                                difficulty = c.difficulty,
                                mastered = c.mastered,
                                repetitions = c.repetitions.toInt(),
                                intervalDays = c.intervalDays.toInt(),
                                easeFactor = c.easeFactor,
                                nextReviewEpochMs = c.nextReviewEpochMs,
                                pendingSync = false
                            )
                        }
                    )
                    cards
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    fun observeOfflineFlashcards(userId: String): Flow<List<OfflineFlashcardEntity>> =
        offlineDao.observeFlashcards(userId)

    suspend fun saveFlashcard(card: FirestoreFlashcard): Result<String> {
        val cardId = isSafeId(card.id.ifBlank { "fc_${UUID.randomUUID().toString().take(12)}" })
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/flashcards/$cardId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("flashcards").document(cardId)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "documentId" to card.documentId.take(128),
                "documentTitle" to card.documentTitle.take(240),
                "front" to card.front.take(1500),
                "back" to card.back.take(3000),
                "extraExplanation" to card.extraExplanation.take(3000),
                "difficulty" to card.difficulty,
                "mastered" to card.mastered,
                "repetitions" to card.repetitions.coerceAtLeast(0L),
                "intervalDays" to card.intervalDays.coerceAtLeast(0L),
                "easeFactor" to card.easeFactor.coerceIn(1.0, 5.0),
                "nextReviewEpochMs" to card.nextReviewEpochMs.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(cardId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateFlashcardReview(
        cardId: String,
        front: String,
        back: String,
        extraExplanation: String,
        difficulty: String,
        mastered: Boolean,
        repetitions: Long,
        intervalDays: Long,
        easeFactor: Double,
        nextReviewEpochMs: Long,
        isOnline: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Não autenticado"))
        offlineDao.upsertFlashcard(
            OfflineFlashcardEntity(
                id = cardId,
                userId = uid,
                documentId = "",
                documentTitle = "",
                front = front,
                back = back,
                extraExplanation = extraExplanation,
                difficulty = difficulty,
                mastered = mastered,
                repetitions = repetitions.toInt(),
                intervalDays = intervalDays.toInt(),
                easeFactor = easeFactor,
                nextReviewEpochMs = nextReviewEpochMs,
                pendingSync = !isOnline
            )
        )
        if (!isOnline) return Result.success(Unit)
        var docPath = "users/$uid/flashcards/$cardId"
        return try {
            val ref = db.collection("users").document(uid).collection("flashcards").document(cardId)
            docPath = ref.path
            ref.update(
                mapOf(
                    "front" to front.take(1500),
                    "back" to back.take(3000),
                    "extraExplanation" to extraExplanation.take(3000),
                    "difficulty" to difficulty,
                    "mastered" to mastered,
                    "repetitions" to repetitions.coerceAtLeast(0L),
                    "intervalDays" to intervalDays.coerceAtLeast(0L),
                    "easeFactor" to easeFactor.coerceIn(1.0, 5.0),
                    "nextReviewEpochMs" to nextReviewEpochMs.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncPendingOfflineChanges(userId: String) {
        val uid = auth.currentUser?.uid ?: return
        if (uid != userId) return
        val pendingCards = offlineDao.getPendingSyncFlashcards(uid)
        pendingCards.forEach { card ->
            val res = updateFlashcardReview(
                cardId = card.id,
                front = card.front,
                back = card.back,
                extraExplanation = card.extraExplanation,
                difficulty = card.difficulty,
                mastered = card.mastered,
                repetitions = card.repetitions.toLong(),
                intervalDays = card.intervalDays.toLong(),
                easeFactor = card.easeFactor,
                nextReviewEpochMs = card.nextReviewEpochMs,
                isOnline = true
            )
            if (res.isSuccess) {
                offlineDao.upsertFlashcard(card.copy(pendingSync = false))
            }
        }
    }

    // --- Quiz Attempts ---

    fun observeQuizAttempts(userId: String): Flow<List<FirestoreQuizAttempt>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/quiz_attempts"
        emitAll(
            db.collection("users").document(uid).collection("quiz_attempts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreQuizAttempt::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    suspend fun saveQuizAttempt(attempt: FirestoreQuizAttempt): Result<String> {
        val id = isSafeId("quiz_${UUID.randomUUID().toString().take(12)}")
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/quiz_attempts/$id"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("quiz_attempts").document(id)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "documentId" to attempt.documentId.take(128),
                "documentTitle" to attempt.documentTitle.take(240).ifBlank { "Avaliação" },
                "totalQuestions" to attempt.totalQuestions.coerceIn(1L, 50L),
                "correctCount" to attempt.correctCount.coerceIn(0L, 50L),
                "scorePercent" to attempt.scorePercent.coerceIn(0L, 100L),
                "weakTopics" to attempt.weakTopics.take(20),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Tutor Messages ---

    fun observeTutorMessages(userId: String, documentId: String): Flow<List<FirestoreTutorMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/tutor_messages"
        emitAll(
            db.collection("users").document(uid).collection("tutor_messages")
                .whereEqualTo("documentId", documentId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreTutorMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    suspend fun saveTutorMessage(msg: FirestoreTutorMessage): Result<Unit> {
        val id = isSafeId("msg_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}")
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/tutor_messages/$id"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("tutor_messages").document(id)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "documentId" to msg.documentId.take(128),
                "role" to if (msg.role == "MODEL") "MODEL" else "USER",
                "text" to msg.text.take(19_500).ifBlank { " " },
                "citedSection" to msg.citedSection.take(240),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    // --- Presentations & Comparisons ---

    fun observePresentations(userId: String): Flow<List<FirestorePresentation>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/presentations"
        emitAll(
            db.collection("users").document(uid).collection("presentations")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestorePresentation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    suspend fun savePresentation(deck: FirestorePresentation): Result<String> {
        val id = isSafeId("ppt_${UUID.randomUUID().toString().take(12)}")
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/presentations/$id"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("presentations").document(id)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "sourceTitle" to deck.sourceTitle.take(240),
                "theme" to deck.theme.take(50),
                "language" to deck.language.take(50),
                "difficulty" to deck.difficulty.take(50),
                "slideCount" to deck.slideCount.coerceIn(1L, 30L),
                "slidesJson" to deck.slidesJson.take(490_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    fun observeComparisons(userId: String): Flow<List<FirestoreComparison>> = flow {
        val uid = requireUserId()
        check(uid == userId)
        val path = "users/$uid/comparisons"
        emitAll(
            db.collection("users").document(uid).collection("comparisons")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreComparison::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { e -> unwrapAndLogStreamError(e, path, uid) }
        )
    }

    suspend fun saveComparison(comp: FirestoreComparison): Result<String> {
        val id = isSafeId("cmp_${UUID.randomUUID().toString().take(12)}")
        var docPath = "users/${auth.currentUser?.uid ?: "unauth"}/comparisons/$id"
        return try {
            val uid = requireUserId()
            val ref = db.collection("users").document(uid).collection("comparisons").document(id)
            docPath = ref.path
            val payload = mapOf(
                "userId" to uid,
                "title" to comp.title.take(240),
                "videoCount" to comp.videoCount.coerceIn(2L, 10L),
                "comparisonJson" to comp.comparisonJson.take(490_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }
}
