package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.VideoMindAiService
import com.example.data.firebase.FirestoreStudyRepository
import com.example.data.local.OfflineDocumentEntity
import com.example.data.local.OfflineExportedFileEntity
import com.example.data.local.OfflineFlashcardEntity
import com.example.data.network.ConnectivityObserver
import com.example.domain.FirestoreComparison
import com.example.domain.FirestoreFlashcard
import com.example.domain.FirestorePresentation
import com.example.domain.FirestoreQuizAttempt
import com.example.domain.FirestoreStudyDocument
import com.example.domain.FlashcardDifficulty
import com.example.domain.StudyDocumentContent
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "LibrarySessionVM"

sealed interface LibraryUiState<out T> {
    data object Loading : LibraryUiState<Nothing>
    data class Success<T>(val data: T) : LibraryUiState<T>
    data class Error(val message: String) : LibraryUiState<Nothing>
}

class LibrarySessionViewModel(
    private val currentUserId: String,
    private val repository: FirestoreStudyRepository,
    private val aiService: VideoMindAiService,
    private val connectivityObserver: ConnectivityObserver
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = connectivityObserver.observeOnline()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = connectivityObserver.isCurrentlyOnline()
        )

    private fun unwrapFirestoreError(error: Throwable, fallback: String): LibraryUiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, fallback, root)
        return LibraryUiState.Error(root.localizedMessage ?: fallback)
    }

    private val cloudDocuments = repository.observeDocuments(currentUserId)
        .map<List<FirestoreStudyDocument>, LibraryUiState<List<FirestoreStudyDocument>>> {
            LibraryUiState.Success(it)
        }
        .catch { e -> emit(unwrapFirestoreError(e, "Erro ao sincronizar documentos")) }

    val offlineDocuments: StateFlow<List<OfflineDocumentEntity>> =
        repository.observeOfflineDocuments(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    // Seamless online + offline unified document list
    val documentsState: StateFlow<LibraryUiState<List<FirestoreStudyDocument>>> =
        combine(cloudDocuments, offlineDocuments, isOnline) { cloud, offline, online ->
            when {
                cloud is LibraryUiState.Success && (cloud.data.isNotEmpty() || online) -> cloud
                offline.isNotEmpty() -> LibraryUiState.Success(
                    offline.map { o ->
                        FirestoreStudyDocument(
                            id = o.id,
                            userId = o.userId,
                            videoId = o.videoId,
                            videoUrl = o.videoUrl,
                            title = o.title,
                            channelName = o.channelName,
                            durationLabel = o.durationLabel,
                            language = o.language,
                            difficulty = o.difficulty,
                            visualStyle = o.visualStyle,
                            transcriptStatus = o.transcriptStatus,
                            contentJson = o.contentJson,
                            pageCountEstimate = o.pageCountEstimate.toLong(),
                            diagramCount = o.diagramCount.toLong(),
                            offlineDownloaded = true
                        )
                    }
                )
                else -> cloud
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LibraryUiState.Loading)

    private val cloudFlashcards = repository.observeFlashcards(currentUserId)
        .map<List<FirestoreFlashcard>, LibraryUiState<List<FirestoreFlashcard>>> {
            LibraryUiState.Success(it)
        }
        .catch { e -> emit(unwrapFirestoreError(e, "Erro ao sincronizar flashcards")) }

    val offlineFlashcards: StateFlow<List<OfflineFlashcardEntity>> =
        repository.observeOfflineFlashcards(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val flashcardsState: StateFlow<LibraryUiState<List<FirestoreFlashcard>>> =
        combine(cloudFlashcards, offlineFlashcards, isOnline) { cloud, offline, online ->
            when {
                cloud is LibraryUiState.Success && (cloud.data.isNotEmpty() || online) -> cloud
                offline.isNotEmpty() -> LibraryUiState.Success(
                    offline.map { c ->
                        FirestoreFlashcard(
                            id = c.id,
                            userId = c.userId,
                            documentId = c.documentId,
                            documentTitle = c.documentTitle,
                            front = c.front,
                            back = c.back,
                            extraExplanation = c.extraExplanation,
                            difficulty = c.difficulty,
                            mastered = c.mastered,
                            repetitions = c.repetitions.toLong(),
                            intervalDays = c.intervalDays.toLong(),
                            easeFactor = c.easeFactor,
                            nextReviewEpochMs = c.nextReviewEpochMs
                        )
                    }
                )
                else -> cloud
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LibraryUiState.Loading)

    val quizAttemptsState: StateFlow<LibraryUiState<List<FirestoreQuizAttempt>>> =
        repository.observeQuizAttempts(currentUserId)
            .map<List<FirestoreQuizAttempt>, LibraryUiState<List<FirestoreQuizAttempt>>> { LibraryUiState.Success(it) }
            .catch { e -> emit(unwrapFirestoreError(e, "Erro ao carregar histórico de testes")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LibraryUiState.Loading)

    val presentationsState: StateFlow<LibraryUiState<List<FirestorePresentation>>> =
        repository.observePresentations(currentUserId)
            .map<List<FirestorePresentation>, LibraryUiState<List<FirestorePresentation>>> { LibraryUiState.Success(it) }
            .catch { e -> emit(unwrapFirestoreError(e, "Erro ao carregar apresentações")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LibraryUiState.Loading)

    val comparisonsState: StateFlow<LibraryUiState<List<FirestoreComparison>>> =
        repository.observeComparisons(currentUserId)
            .map<List<FirestoreComparison>, LibraryUiState<List<FirestoreComparison>>> { LibraryUiState.Success(it) }
            .catch { e -> emit(unwrapFirestoreError(e, "Erro ao carregar comparações")) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), LibraryUiState.Loading)

    val exportedFiles: StateFlow<List<OfflineExportedFileEntity>> =
        repository.observeExportedFiles(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedDocumentId = MutableStateFlow<String?>(null)
    val selectedDocumentId: StateFlow<String?> = _selectedDocumentId.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    private val _isGeneratingFlashcards = MutableStateFlow(false)
    val isGeneratingFlashcards: StateFlow<Boolean> = _isGeneratingFlashcards.asStateFlow()

    init {
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online) {
                    try {
                        repository.syncPendingOfflineChanges(currentUserId)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Offline sync deferred", e)
                    }
                }
            }
        }
    }

    fun selectDocument(docId: String?) {
        _selectedDocumentId.value = docId
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun toggleOfflineDownload(doc: FirestoreStudyDocument) {
        viewModelScope.launch {
            val target = !doc.offlineDownloaded
            val res = repository.toggleDocumentOffline(doc, target)
            _actionMessage.value = if (res.isSuccess) {
                if (target) "Guardado para consulta offline." else "Removido do armazenamento offline."
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erro ao atualizar estado offline."
            }
        }
    }

    fun deleteDocument(docId: String) {
        viewModelScope.launch {
            val res = repository.deleteDocument(docId)
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erro ao eliminar documento."
            }
        }
    }

    fun createManualFlashcard(
        documentId: String,
        documentTitle: String,
        front: String,
        back: String,
        extraExplanation: String,
        difficulty: FlashcardDifficulty
    ) {
        viewModelScope.launch {
            if (front.isBlank() || back.isBlank()) {
                _actionMessage.value = "Preenche a pergunta e a resposta do cartão."
                return@launch
            }
            val card = FirestoreFlashcard(
                userId = currentUserId,
                documentId = documentId,
                documentTitle = documentTitle.ifBlank { "Cartão Manual" },
                front = front.trim(),
                back = back.trim(),
                extraExplanation = extraExplanation.trim(),
                difficulty = difficulty.name,
                mastered = false,
                repetitions = 0L,
                intervalDays = 1L,
                easeFactor = 2.5,
                nextReviewEpochMs = System.currentTimeMillis()
            )
            val res = repository.saveFlashcard(card)
            _actionMessage.value = if (res.isSuccess) {
                "Flashcard adicionado!"
            } else {
                res.exceptionOrNull()?.localizedMessage ?: "Erro ao guardar flashcard."
            }
        }
    }

    fun generateFlashcardsForDocument(doc: FirestoreStudyDocument) {
        if (!isOnline.value) {
            _actionMessage.value = "A geração de flashcards com IA requer ligação à internet."
            return
        }
        viewModelScope.launch {
            _isGeneratingFlashcards.value = true
            try {
                val content = StudyDocumentContent.fromJsonString(doc.contentJson)
                val drafts = aiService.generateFlashcardsFromDocument(doc.title, content, count = 6)
                drafts.forEach { d ->
                    repository.saveFlashcard(
                        FirestoreFlashcard(
                            userId = currentUserId,
                            documentId = doc.id,
                            documentTitle = doc.title,
                            front = d.front,
                            back = d.back,
                            extraExplanation = d.extraExplanation,
                            difficulty = d.difficulty.name,
                            mastered = false,
                            repetitions = 0L,
                            intervalDays = 1L,
                            easeFactor = 2.5,
                            nextReviewEpochMs = System.currentTimeMillis()
                        )
                    )
                }
                _actionMessage.value = "${drafts.size} flashcards gerados com IA!"
            } catch (e: TimeoutCancellationException) {
                _actionMessage.value = "Tempo limite excedido ao gerar flashcards."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Flashcard generation failed", e)
                _actionMessage.value = e.localizedMessage ?: "Erro ao gerar flashcards."
            } finally {
                _isGeneratingFlashcards.value = false
            }
        }
    }

    // SM-2 Spaced Repetition review update: quality 1 = Hard/Again, 3 = Good, 5 = Mastered
    fun reviewFlashcard(card: FirestoreFlashcard, quality: Int, markMastered: Boolean = false) {
        viewModelScope.launch {
            val prevRep = card.repetitions.toInt()
            val prevInterval = card.intervalDays.toInt().coerceAtLeast(1)
            val prevEase = card.easeFactor.coerceIn(1.3, 4.0)

            val newRep = if (quality < 3) 0 else prevRep + 1
            val newInterval = when {
                quality < 3 -> 1
                newRep == 1 -> 1
                newRep == 2 -> 6
                else -> (prevInterval * prevEase).toInt().coerceAtLeast(1)
            }
            val newEase = (prevEase + (0.1 - (5 - quality) * (0.08 + (5 - quality) * 0.02))).coerceIn(1.3, 3.5)
            val nextReviewMs = if (quality < 3) {
                System.currentTimeMillis() + 10 * 60_000L // 10 minutes
            } else {
                System.currentTimeMillis() + newInterval * 86_400_000L
            }

            val res = repository.updateFlashcardReview(
                cardId = card.id,
                front = card.front,
                back = card.back,
                extraExplanation = card.extraExplanation,
                difficulty = card.difficulty,
                mastered = markMastered || card.mastered,
                repetitions = newRep.toLong(),
                intervalDays = newInterval.toLong(),
                easeFactor = newEase,
                nextReviewEpochMs = nextReviewMs,
                isOnline = isOnline.value
            )
            if (res.isFailure) {
                _actionMessage.value = res.exceptionOrNull()?.localizedMessage ?: "Erro ao atualizar revisão."
            }
        }
    }
}
