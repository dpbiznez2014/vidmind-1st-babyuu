package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.VideoMindAiService
import com.example.data.export.PdfExporter
import com.example.data.export.PptxExporter
import com.example.data.firebase.FirestoreStudyRepository
import com.example.data.local.OfflineExportedFileEntity
import com.example.data.youtube.YouTubeExtractor
import com.example.domain.DifficultyLevel
import com.example.domain.DocumentGenerationOptions
import com.example.domain.FirestoreComparison
import com.example.domain.FirestorePresentation
import com.example.domain.FirestoreQuizAttempt
import com.example.domain.FirestoreStudyDocument
import com.example.domain.FirestoreTutorMessage
import com.example.domain.FormulaAnalysisResult
import com.example.domain.PresentationSlide
import com.example.domain.QuizEvaluationResult
import com.example.domain.QuizQuestionItem
import com.example.domain.QuizQuestionType
import com.example.domain.StudyDocumentContent
import com.example.domain.TranscriptStatus
import com.example.domain.VideoComparisonContent
import com.example.domain.VisualStyle
import com.example.domain.YouTubeVideoInfo
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private const val TAG = "StudioToolsVM"

sealed interface WorkUiState<out T> {
    data object Idle : WorkUiState<Nothing>
    data class Loading(val statusMessage: String) : WorkUiState<Nothing>
    data class Success<T>(val data: T) : WorkUiState<T>
    data class Error(val message: String) : WorkUiState<Nothing>
}

data class ActiveDocumentSession(
    val firestoreDocId: String,
    val videoInfo: YouTubeVideoInfo?,
    val options: DocumentGenerationOptions,
    val content: StudyDocumentContent,
    val exportedPdfFile: File? = null,
    val exportedPdfPages: Int = 0
)

class StudioToolsViewModel(
    private val currentUserId: String,
    private val appContext: Context,
    private val repository: FirestoreStudyRepository,
    private val aiService: VideoMindAiService,
    private val youtubeExtractor: YouTubeExtractor,
    private val pdfExporter: PdfExporter,
    private val pptxExporter: PptxExporter
) : ViewModel() {

    // --- 1. YouTube to PDF Pipeline ---
    private val _urlInput = MutableStateFlow("")
    val urlInput: StateFlow<String> = _urlInput.asStateFlow()

    private val _options = MutableStateFlow(DocumentGenerationOptions())
    val options: StateFlow<DocumentGenerationOptions> = _options.asStateFlow()

    private val _videoPreviewState = MutableStateFlow<WorkUiState<YouTubeVideoInfo>>(WorkUiState.Idle)
    val videoPreviewState: StateFlow<WorkUiState<YouTubeVideoInfo>> = _videoPreviewState.asStateFlow()

    private val _docGenState = MutableStateFlow<WorkUiState<ActiveDocumentSession>>(WorkUiState.Idle)
    val docGenState: StateFlow<WorkUiState<ActiveDocumentSession>> = _docGenState.asStateFlow()

    private val _diagramGeneratingChapter = MutableStateFlow<Int?>(null)
    val diagramGeneratingChapter: StateFlow<Int?> = _diagramGeneratingChapter.asStateFlow()

    private val _diagramImageErrors = MutableStateFlow<Map<Int, String>>(emptyMap())
    val diagramImageErrors: StateFlow<Map<Int, String>> = _diagramImageErrors.asStateFlow()

    private val _isExportingPdf = MutableStateFlow(false)
    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    fun updateUrlInput(url: String) {
        _urlInput.value = url
    }

    fun updateOptions(transform: (DocumentGenerationOptions) -> DocumentGenerationOptions) {
        _options.value = transform(_options.value)
    }

    fun analyzeYouTubeUrl(rawUrl: String = _urlInput.value) {
        _urlInput.value = rawUrl
        if (!youtubeExtractor.isValidYouTubeUrl(rawUrl)) {
            _videoPreviewState.value = WorkUiState.Error(
                "Link inválido. Cola um URL público do YouTube (ex.: https://www.youtube.com/watch?v=... ou https://youtu.be/...)."
            )
            return
        }
        viewModelScope.launch {
            _videoPreviewState.value = WorkUiState.Loading("A validar link e obter metadados e legendas do YouTube...")
            val res = youtubeExtractor.fetchVideoInfo(rawUrl, _options.value.language)
            _videoPreviewState.value = res.fold(
                onSuccess = { WorkUiState.Success(it) },
                onFailure = { WorkUiState.Error(it.localizedMessage ?: "Falha ao obter informações do vídeo.") }
            )
        }
    }

    fun transcribeFallbackAudio(audioBytes: ByteArray, mimeType: String) {
        val currentPreview = (_videoPreviewState.value as? WorkUiState.Success)?.data ?: return
        viewModelScope.launch {
            _videoPreviewState.value = WorkUiState.Loading("A transcrever áudio autorizado com IA...")
            try {
                val transcript = aiService.transcribeAudioBytes(audioBytes, mimeType, _options.value.language)
                _videoPreviewState.value = WorkUiState.Success(
                    currentPreview.copy(
                        transcript = transcript,
                        transcriptStatus = TranscriptStatus.AUDIO_TRANSCRIPTION,
                        limitationNote = "Transcrição obtida diretamente a partir do áudio autorizado fornecido."
                    )
                )
            } catch (e: TimeoutCancellationException) {
                _videoPreviewState.value = WorkUiState.Error("A transcrição do áudio excedeu o tempo limite.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio transcription failed", e)
                _videoPreviewState.value = WorkUiState.Error(e.localizedMessage ?: "Falha na transcrição do áudio.")
            }
        }
    }

    fun attachManualNotesToPreview(notes: String) {
        val currentPreview = (_videoPreviewState.value as? WorkUiState.Success)?.data ?: return
        if (notes.isBlank()) return
        _videoPreviewState.value = WorkUiState.Success(
            currentPreview.copy(
                transcript = notes.trim(),
                transcriptStatus = TranscriptStatus.USER_PROVIDED,
                limitationNote = "Conteúdo baseado nas notas/transcrição fornecidas pelo utilizador."
            )
        )
    }

    fun generateStudyDocument() {
        viewModelScope.launch {
            var preview = (_videoPreviewState.value as? WorkUiState.Success)?.data
            if (preview == null && youtubeExtractor.isValidYouTubeUrl(_urlInput.value)) {
                _docGenState.value = WorkUiState.Loading("A extrair título, duração e legendas do YouTube...")
                val fetched = youtubeExtractor.fetchVideoInfo(_urlInput.value, _options.value.language)
                if (fetched.isFailure) {
                    _docGenState.value = WorkUiState.Error(fetched.exceptionOrNull()?.localizedMessage ?: "URL inválido ou vídeo inacessível.")
                    return@launch
                }
                preview = fetched.getOrThrow()
                _videoPreviewState.value = WorkUiState.Success(preview)
            }

            if (preview == null) {
                _docGenState.value = WorkUiState.Error("Insere e valida primeiro um link público do YouTube.")
                return@launch
            }

            _docGenState.value = WorkUiState.Loading("A analisar conteúdo com VideoMind IA e estruturar capítulos...")
            try {
                val opts = _options.value
                val content = aiService.generateStudyDocument(preview, opts) { chars ->
                    _docGenState.value = WorkUiState.Loading("A redigir apostila ilustrada ($chars caracteres gerados)...")
                }

                val diagramCount = content.chapters.count { it.diagram != null }.toLong()
                val docId = "doc_${preview.videoId}_${System.currentTimeMillis()}"
                val fsDoc = FirestoreStudyDocument(
                    id = docId,
                    userId = currentUserId,
                    videoId = preview.videoId,
                    videoUrl = preview.normalizedUrl,
                    title = content.title,
                    channelName = preview.channelName,
                    durationLabel = preview.durationLabel,
                    language = opts.language,
                    difficulty = opts.difficulty.name,
                    visualStyle = opts.visualStyle.name,
                    transcriptStatus = preview.transcriptStatus.name,
                    contentJson = content.toJsonString(),
                    pageCountEstimate = opts.targetPages.toLong(),
                    diagramCount = diagramCount,
                    offlineDownloaded = true
                )
                val saveRes = repository.saveStudyDocument(fsDoc)
                val finalId = saveRes.getOrElse { docId }

                _docGenState.value = WorkUiState.Loading("A gerar ficheiro PDF A4 com índice automático...")
                val pdfResult = pdfExporter.exportStudyDocumentToPdf(
                    docId = finalId,
                    videoTitle = preview.title,
                    channelName = preview.channelName,
                    durationLabel = preview.durationLabel,
                    language = opts.language,
                    difficultyLabel = opts.difficulty.labelPt,
                    visualStyle = opts.visualStyle,
                    content = content
                )
                repository.registerExportedFile(
                    OfflineExportedFileEntity(
                        id = "pdf_$finalId",
                        userId = currentUserId,
                        title = "${content.title}.pdf",
                        fileType = "PDF",
                        filePath = pdfResult.file.absolutePath,
                        sizeBytes = pdfResult.file.length()
                    )
                )

                _docGenState.value = WorkUiState.Success(
                    ActiveDocumentSession(
                        firestoreDocId = finalId,
                        videoInfo = preview,
                        options = opts,
                        content = content,
                        exportedPdfFile = pdfResult.file,
                        exportedPdfPages = pdfResult.pageCount
                    )
                )
            } catch (e: TimeoutCancellationException) {
                _docGenState.value = WorkUiState.Error("A geração demorou mais do que o previsto. Tenta novamente ou reduz o tamanho da apostila.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Study document generation failed", e)
                _docGenState.value = WorkUiState.Error(e.localizedMessage ?: "Falha ao gerar o documento de estudo.")
            }
        }
    }

    fun openSavedDocument(doc: FirestoreStudyDocument) {
        try {
            val content = StudyDocumentContent.fromJsonString(doc.contentJson)
            val opts = DocumentGenerationOptions(
                language = doc.language,
                difficulty = DifficultyLevel.fromRaw(doc.difficulty),
                visualStyle = VisualStyle.fromRaw(doc.visualStyle)
            )
            val existingPdf = File(appContext.filesDir, "exports").listFiles()
                ?.firstOrNull { it.name.endsWith("_${doc.id}.pdf") }
            _docGenState.value = WorkUiState.Success(
                ActiveDocumentSession(
                    firestoreDocId = doc.id,
                    videoInfo = YouTubeVideoInfo(
                        videoId = doc.videoId,
                        normalizedUrl = doc.videoUrl,
                        title = doc.title,
                        channelName = doc.channelName,
                        durationSeconds = 0,
                        durationLabel = doc.durationLabel,
                        thumbnailUrl = "https://img.youtube.com/vi/${doc.videoId}/hqdefault.jpg",
                        description = "",
                        transcript = "",
                        transcriptStatus = TranscriptStatus.fromRaw(doc.transcriptStatus),
                        limitationNote = content.transcriptLimitationNotice
                    ),
                    options = opts,
                    content = content,
                    exportedPdfFile = existingPdf
                )
            )
        } catch (e: Exception) {
            _docGenState.value = WorkUiState.Error("Não foi possível abrir o documento: ${e.localizedMessage}")
        }
    }

    fun updateActiveDocumentSummaryAndTitle(newTitle: String, newExecutiveSummary: String) {
        val current = (_docGenState.value as? WorkUiState.Success)?.data ?: return
        val updatedContent = current.content.copy(
            title = newTitle.trim().ifBlank { current.content.title },
            executiveSummary = newExecutiveSummary.trim()
        )
        val updatedSession = current.copy(content = updatedContent)
        _docGenState.value = WorkUiState.Success(updatedSession)
        viewModelScope.launch {
            repository.updateStudyDocumentContent(
                docId = current.firestoreDocId,
                title = updatedContent.title,
                contentJson = updatedContent.toJsonString(),
                diagramCount = updatedContent.chapters.count { it.diagram != null }.toLong(),
                offlineDownloaded = true
            )
        }
    }

    fun generateAiDiagramImageForChapter(chapterNumber: Int) {
        val current = (_docGenState.value as? WorkUiState.Success)?.data ?: return
        val chapter = current.content.chapters.firstOrNull { it.chapterNumber == chapterNumber } ?: return
        val diagram = chapter.diagram ?: return

        viewModelScope.launch {
            _diagramGeneratingChapter.value = chapterNumber
            _diagramImageErrors.value = _diagramImageErrors.value - chapterNumber
            try {
                val bitmap = aiService.generateEducationalDiagramBitmap(diagram.visualPrompt.ifBlank { diagram.caption })
                val diagramsDir = File(appContext.filesDir, "diagrams").apply { mkdirs() }
                val outFile = File(diagramsDir, "diag_${current.firestoreDocId}_ch${chapterNumber}.png")
                withContext(Dispatchers.IO) {
                    FileOutputStream(outFile).use { fos ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
                    }
                }
                val newChapters = current.content.chapters.map { ch ->
                    if (ch.chapterNumber == chapterNumber && ch.diagram != null) {
                        ch.copy(diagram = ch.diagram.copy(localImagePath = outFile.absolutePath))
                    } else ch
                }
                val updatedContent = current.content.copy(chapters = newChapters)
                _docGenState.value = WorkUiState.Success(current.copy(content = updatedContent))
                repository.updateStudyDocumentContent(
                    docId = current.firestoreDocId,
                    title = updatedContent.title,
                    contentJson = updatedContent.toJsonString(),
                    diagramCount = updatedContent.chapters.count { it.diagram != null }.toLong(),
                    offlineDownloaded = true
                )
            } catch (e: TimeoutCancellationException) {
                _diagramImageErrors.value = _diagramImageErrors.value + (chapterNumber to "Tempo limite excedido (60s) ao gerar ilustração.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Diagram image generation failed", e)
                _diagramImageErrors.value = _diagramImageErrors.value + (chapterNumber to (e.localizedMessage ?: "Erro na geração de imagem IA."))
            } finally {
                _diagramGeneratingChapter.value = null
            }
        }
    }

    fun exportActiveDocumentPdf(onFinished: (File) -> Unit = {}) {
        val current = (_docGenState.value as? WorkUiState.Success)?.data ?: return
        viewModelScope.launch {
            _isExportingPdf.value = true
            try {
                val res = pdfExporter.exportStudyDocumentToPdf(
                    docId = current.firestoreDocId,
                    videoTitle = current.videoInfo?.title ?: current.content.title,
                    channelName = current.videoInfo?.channelName ?: "VideoMind IA",
                    durationLabel = current.videoInfo?.durationLabel ?: "",
                    language = current.options.language,
                    difficultyLabel = current.options.difficulty.labelPt,
                    visualStyle = current.options.visualStyle,
                    content = current.content
                )
                repository.registerExportedFile(
                    OfflineExportedFileEntity(
                        id = "pdf_${current.firestoreDocId}",
                        userId = currentUserId,
                        title = "${current.content.title}.pdf",
                        fileType = "PDF",
                        filePath = res.file.absolutePath,
                        sizeBytes = res.file.length()
                    )
                )
                _docGenState.value = WorkUiState.Success(
                    current.copy(exportedPdfFile = res.file, exportedPdfPages = res.pageCount)
                )
                onFinished(res.file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "PDF export failed", e)
            } finally {
                _isExportingPdf.value = false
            }
        }
    }

    // --- 2. Virtual Professor AI Chat ---
    private val _tutorMessages = MutableStateFlow<List<FirestoreTutorMessage>>(emptyList())
    val tutorMessages: StateFlow<List<FirestoreTutorMessage>> = _tutorMessages.asStateFlow()

    private val _tutorStreamingReply = MutableStateFlow<String?>(null)
    val tutorStreamingReply: StateFlow<String?> = _tutorStreamingReply.asStateFlow()

    private val _tutorError = MutableStateFlow<String?>(null)
    val tutorError: StateFlow<String?> = _tutorError.asStateFlow()

    private var tutorObserveJob: Job? = null

    fun loadTutorConversation(documentId: String) {
        tutorObserveJob?.cancel()
        tutorObserveJob = viewModelScope.launch {
            try {
                repository.observeTutorMessages(currentUserId, documentId).collect { msgs ->
                    _tutorMessages.value = msgs
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fe = generateSequence<Throwable>(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                _tutorError.value = fe?.localizedMessage ?: e.localizedMessage
            }
        }
    }

    fun sendTutorPrompt(doc: FirestoreStudyDocument, promptText: String) {
        if (promptText.isBlank()) return
        viewModelScope.launch {
            _tutorError.value = null
            _tutorStreamingReply.value = ""
            try {
                val content = StudyDocumentContent.fromJsonString(doc.contentJson)
                repository.saveTutorMessage(
                    FirestoreTutorMessage(
                        userId = currentUserId,
                        documentId = doc.id,
                        role = "USER",
                        text = promptText.trim(),
                        citedSection = ""
                    )
                )
                val historyTurns = _tutorMessages.value.takeLast(10).map { it.role to it.text }
                var latest = ""
                aiService.streamTutorResponse(
                    documentTitle = doc.title,
                    documentContent = content,
                    historyTurns = historyTurns,
                    userMessage = promptText.trim()
                ).collect { chunked ->
                    latest = chunked
                    _tutorStreamingReply.value = chunked
                }
                if (latest.isNotBlank()) {
                    val sectionMatch = Regex("""(Capítulo\s+\d+[^.\n]*|Pág\.\s*\d+)""").find(latest)?.value.orEmpty()
                    repository.saveTutorMessage(
                        FirestoreTutorMessage(
                            userId = currentUserId,
                            documentId = doc.id,
                            role = "MODEL",
                            text = latest,
                            citedSection = sectionMatch
                        )
                    )
                }
            } catch (e: TimeoutCancellationException) {
                _tutorError.value = "O Professor Virtual demorou demasiado a responder. Tenta novamente."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Tutor chat error", e)
                _tutorError.value = e.localizedMessage ?: "Erro ao comunicar com o Professor Virtual."
            } finally {
                _tutorStreamingReply.value = null
            }
        }
    }

    // --- 3. Quizzes & Evaluations ---
    private val _quizQuestions = MutableStateFlow<WorkUiState<List<QuizQuestionItem>>>(WorkUiState.Idle)
    val quizQuestions: StateFlow<WorkUiState<List<QuizQuestionItem>>> = _quizQuestions.asStateFlow()

    private val _quizEvaluations = MutableStateFlow<List<QuizEvaluationResult>>(emptyList())
    val quizEvaluations: StateFlow<List<QuizEvaluationResult>> = _quizEvaluations.asStateFlow()

    private val _isGradingQuiz = MutableStateFlow(false)
    val isGradingQuiz: StateFlow<Boolean> = _isGradingQuiz.asStateFlow()

    fun generateQuiz(doc: FirestoreStudyDocument, questionCount: Int = 6) {
        viewModelScope.launch {
            _quizEvaluations.value = emptyList()
            _quizQuestions.value = WorkUiState.Loading("A preparar avaliação personalizada com 5 formatos de perguntas...")
            try {
                val content = StudyDocumentContent.fromJsonString(doc.contentJson)
                val qs = aiService.generateQuizFromDocument(doc.title, content, questionCount)
                _quizQuestions.value = WorkUiState.Success(qs)
            } catch (e: TimeoutCancellationException) {
                _quizQuestions.value = WorkUiState.Error("Tempo limite excedido ao gerar o teste.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _quizQuestions.value = WorkUiState.Error(e.localizedMessage ?: "Erro ao gerar teste.")
            }
        }
    }

    fun submitQuizAnswers(doc: FirestoreStudyDocument, answers: Map<String, String>) {
        val questions = (_quizQuestions.value as? WorkUiState.Success)?.data ?: return
        viewModelScope.launch {
            _isGradingQuiz.value = true
            try {
                val results = questions.map { q ->
                    val userAns = answers[q.id].orEmpty().trim()
                    when (q.type) {
                        QuizQuestionType.MULTIPLE_CHOICE, QuizQuestionType.TRUE_FALSE -> {
                            val ok = userAns.equals(q.correctAnswer.trim(), ignoreCase = true)
                            QuizEvaluationResult(
                                questionId = q.id,
                                userAnswer = userAns,
                                isCorrect = ok,
                                feedback = if (ok) "Correto! ${q.explanation}" else "Resposta esperada: ${q.correctAnswer}. ${q.explanation}"
                            )
                        }
                        QuizQuestionType.FILL_BLANK -> {
                            val ok = userAns.equals(q.correctAnswer.trim(), ignoreCase = true) ||
                                (userAns.length >= 3 && q.correctAnswer.contains(userAns, ignoreCase = true))
                            if (ok) {
                                QuizEvaluationResult(q.id, userAns, true, "Correto! ${q.explanation}")
                            } else {
                                aiService.evaluateOpenAnswer(q, userAns)
                            }
                        }
                        QuizQuestionType.OPEN_ENDED, QuizQuestionType.MATH_PROBLEM -> {
                            aiService.evaluateOpenAnswer(q, userAns)
                        }
                    }
                }
                _quizEvaluations.value = results
                val correctCount = results.count { it.isCorrect }
                val percent = if (questions.isEmpty()) 0 else (correctCount * 100) / questions.size
                val weakTopics = questions.zip(results)
                    .filter { !it.second.isCorrect }
                    .map { it.first.topic }
                    .distinct()
                repository.saveQuizAttempt(
                    FirestoreQuizAttempt(
                        userId = currentUserId,
                        documentId = doc.id,
                        documentTitle = doc.title,
                        totalQuestions = questions.size.toLong(),
                        correctCount = correctCount.toLong(),
                        scorePercent = percent.toLong(),
                        weakTopics = weakTopics
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Grading quiz failed", e)
            } finally {
                _isGradingQuiz.value = false
            }
        }
    }

    // --- 4. Multi-Video Comparison ---
    private val _comparisonState = MutableStateFlow<WorkUiState<Pair<VideoComparisonContent, File?>>>(WorkUiState.Idle)
    val comparisonState: StateFlow<WorkUiState<Pair<VideoComparisonContent, File?>>> = _comparisonState.asStateFlow()

    fun compareYouTubeVideos(urls: List<String>, language: String) {
        val validUrls = urls.map { it.trim() }.filter { it.isNotBlank() }
        if (validUrls.size < 2) {
            _comparisonState.value = WorkUiState.Error("Insere pelo menos 2 links públicos do YouTube para comparar.")
            return
        }
        if (validUrls.any { !youtubeExtractor.isValidYouTubeUrl(it) }) {
            _comparisonState.value = WorkUiState.Error("Um ou mais links do YouTube são inválidos.")
            return
        }
        viewModelScope.launch {
            _comparisonState.value = WorkUiState.Loading("A extrair transcrições dos ${validUrls.size} vídeos...")
            try {
                val videos = validUrls.map { url ->
                    youtubeExtractor.fetchVideoInfo(url, language).getOrThrow()
                }
                _comparisonState.value = WorkUiState.Loading("A comparar conceitos, diferenças e explicações com IA...")
                val report = aiService.compareVideos(videos, language)
                val compId = "cmp_${System.currentTimeMillis()}"
                val pdf = pdfExporter.exportComparisonToPdf(compId, report, videos.map { it.title })
                repository.saveComparison(
                    FirestoreComparison(
                        id = compId,
                        userId = currentUserId,
                        title = report.overallTitle,
                        videoCount = videos.size.toLong(),
                        comparisonJson = report.toJsonString()
                    )
                )
                repository.registerExportedFile(
                    OfflineExportedFileEntity(
                        id = compId,
                        userId = currentUserId,
                        title = "Comparacao_${report.overallTitle.take(24)}.pdf",
                        fileType = "COMPARISON_PDF",
                        filePath = pdf.file.absolutePath,
                        sizeBytes = pdf.file.length()
                    )
                )
                _comparisonState.value = WorkUiState.Success(report to pdf.file)
            } catch (e: TimeoutCancellationException) {
                _comparisonState.value = WorkUiState.Error("Tempo limite excedido ao comparar os vídeos.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _comparisonState.value = WorkUiState.Error(e.localizedMessage ?: "Falha na comparação de vídeos.")
            }
        }
    }

    // --- 5. Formula Recognition Lab ---
    private val _formulaState = MutableStateFlow<WorkUiState<FormulaAnalysisResult>>(WorkUiState.Idle)
    val formulaState: StateFlow<WorkUiState<FormulaAnalysisResult>> = _formulaState.asStateFlow()

    fun analyzeFormulaInput(bitmap: Bitmap?, pdfBytes: ByteArray?, manualText: String, language: String) {
        if (bitmap == null && pdfBytes == null && manualText.isBlank()) {
            _formulaState.value = WorkUiState.Error("Seleciona uma imagem/PDF ou escreve uma fórmula para analisar.")
            return
        }
        viewModelScope.launch {
            _formulaState.value = WorkUiState.Loading("A reconhecer símbolos matemáticos e gerar LaTeX...")
            try {
                val res = aiService.analyzeFormula(bitmap, pdfBytes, manualText, language)
                _formulaState.value = WorkUiState.Success(res)
            } catch (e: TimeoutCancellationException) {
                _formulaState.value = WorkUiState.Error("Tempo limite excedido ao analisar a fórmula.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _formulaState.value = WorkUiState.Error(e.localizedMessage ?: "Erro ao reconhecer fórmula.")
            }
        }
    }

    // --- 6. PowerPoint PPTX Generator ---
    private val _presentationState = MutableStateFlow<WorkUiState<Pair<List<PresentationSlide>, File>>>(WorkUiState.Idle)
    val presentationState: StateFlow<WorkUiState<Pair<List<PresentationSlide>, File>>> = _presentationState.asStateFlow()

    fun generatePowerPointFromDocument(
        sourceTitle: String,
        sourceText: String,
        slideCount: Int,
        theme: String,
        language: String,
        difficulty: DifficultyLevel
    ) {
        if (sourceText.isBlank()) {
            _presentationState.value = WorkUiState.Error("Seleciona um documento ou cola conteúdo base para gerar os slides.")
            return
        }
        viewModelScope.launch {
            _presentationState.value = WorkUiState.Loading("A estruturar $slideCount slides com diagramas e fórmulas...")
            try {
                val slides = aiService.generatePresentationSlides(
                    sourceTitle = sourceTitle,
                    sourceText = sourceText,
                    slideCount = slideCount,
                    theme = theme,
                    language = language,
                    difficulty = difficulty
                )
                val deckId = "ppt_${UUID.randomUUID().toString().take(8)}"
                _presentationState.value = WorkUiState.Loading("A compilar ficheiro PowerPoint (.pptx)...")
                val pptxFile = pptxExporter.exportSlidesToPptx(deckId, sourceTitle, theme, slides)
                repository.savePresentation(
                    FirestorePresentation(
                        id = deckId,
                        userId = currentUserId,
                        sourceTitle = sourceTitle,
                        theme = theme,
                        language = language,
                        difficulty = difficulty.labelPt,
                        slideCount = slides.size.toLong(),
                        slidesJson = PresentationSlide.listToJson(slides)
                    )
                )
                repository.registerExportedFile(
                    OfflineExportedFileEntity(
                        id = deckId,
                        userId = currentUserId,
                        title = "${sourceTitle.take(28)}.pptx",
                        fileType = "PPTX",
                        filePath = pptxFile.absolutePath,
                        sizeBytes = pptxFile.length()
                    )
                )
                _presentationState.value = WorkUiState.Success(slides to pptxFile)
            } catch (e: TimeoutCancellationException) {
                _presentationState.value = WorkUiState.Error("Tempo limite excedido ao gerar a apresentação.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _presentationState.value = WorkUiState.Error(e.localizedMessage ?: "Erro ao gerar PowerPoint.")
            }
        }
    }

    // --- 7. PDF-to-Audio Script Extraction Helper ---
    suspend fun extractPdfScript(pdfBytes: ByteArray, language: String): Result<String> {
        return try {
            Result.success(aiService.extractReadableScriptFromPdf(pdfBytes, language))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun registerAudioExportFile(title: String, file: File) {
        viewModelScope.launch {
            repository.registerExportedFile(
                OfflineExportedFileEntity(
                    id = "aud_${System.currentTimeMillis()}",
                    userId = currentUserId,
                    title = title,
                    fileType = "AUDIO",
                    filePath = file.absolutePath,
                    sizeBytes = file.length()
                )
            )
        }
    }
}
