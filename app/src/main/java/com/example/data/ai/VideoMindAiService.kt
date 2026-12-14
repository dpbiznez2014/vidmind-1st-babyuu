package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.domain.ComparisonTableRow
import com.example.domain.DifficultyLevel
import com.example.domain.DocumentGenerationOptions
import com.example.domain.FlashcardDifficulty
import com.example.domain.FormulaAnalysisResult
import com.example.domain.FormulaVariable
import com.example.domain.PresentationSlide
import com.example.domain.QuizEvaluationResult
import com.example.domain.QuizQuestionItem
import com.example.domain.QuizQuestionType
import com.example.domain.StudyDocumentContent
import com.example.domain.VideoComparisonContent
import com.example.domain.VideoSummaryEntry
import com.example.domain.YouTubeVideoInfo
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "VideoMindAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val IMAGE_TIMEOUT_MS = 60_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class GeneratedFlashcardDraft(
    val front: String,
    val back: String,
    val extraExplanation: String,
    val difficulty: FlashcardDifficulty
)

class VideoMindAiService {

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun buildTextModels(
        systemText: String? = null,
        schema: Schema? = null,
        maxTokens: Int = 8192
    ): Pair<GenerativeModel, GenerativeModel> {
        val sysContent = systemText?.let { content { text(it) } }
        val primary = Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = generationConfig {
                if (schema != null) {
                    responseMimeType = "application/json"
                    responseSchema = schema
                }
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            },
            systemInstruction = sysContent
        )
        val fallback = Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                if (schema != null) {
                    responseMimeType = "application/json"
                    responseSchema = schema
                }
                maxOutputTokens = maxTokens
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = sysContent
        )
        return primary to fallback
    }

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    // --- 1. Study Document Schema & Generation ---

    private val studyDocumentSchema by lazy {
        val conceptSchema = Schema.obj(
            properties = mapOf(
                "term" to Schema.string("Concept or term name"),
                "simpleExplanation" to Schema.string("Clear accessible explanation"),
                "technicalDefinition" to Schema.string("Formal or scientific definition"),
                "sourceTag" to Schema.string("Either 'Do vídeo' or 'Exemplo IA'")
            )
        )
        val formulaSchema = Schema.obj(
            properties = mapOf(
                "name" to Schema.string("Formula name"),
                "expressionPlain" to Schema.string("Readable mathematical equation"),
                "expressionLatex" to Schema.string("LaTeX representation"),
                "variablesExplanation" to Schema.array(Schema.string(), "Meaning of each variable"),
                "unitsOfMeasure" to Schema.string("SI or standard units"),
                "workedExample" to Schema.string("Step-by-step example"),
                "sourceTag" to Schema.string("Either 'Do vídeo' or 'Exemplo IA'")
            )
        )
        val diagramNodeSchema = Schema.obj(
            properties = mapOf(
                "id" to Schema.string("Short node identifier like n1"),
                "label" to Schema.string("Component or part name"),
                "role" to Schema.string("Short annotation of function"),
                "highlightCircle" to Schema.boolean("True to highlight this component with a focus circle")
            )
        )
        val diagramEdgeSchema = Schema.obj(
            properties = mapOf(
                "fromId" to Schema.string("Source node id"),
                "toId" to Schema.string("Target node id"),
                "arrowLabel" to Schema.string("Relationship or flow label on the arrow")
            )
        )
        val diagramSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Diagram title"),
                "caption" to Schema.string("Detailed explanatory caption"),
                "domain" to Schema.string("Subject area e.g. Engenharia, Física, Biologia, Matemática, Informática"),
                "diagramType" to Schema.string("Type e.g. Esquema Técnico, Diagrama de Forças, Fluxograma, Anatomia"),
                "visualPrompt" to Schema.string("Detailed prompt to generate an annotated educational illustration"),
                "components" to Schema.array(diagramNodeSchema, "3 to 5 labeled diagram components"),
                "connections" to Schema.array(diagramEdgeSchema, "2 to 5 directional arrow connections")
            )
        )
        val chapterSchema = Schema.obj(
            properties = mapOf(
                "chapterNumber" to Schema.integer("Sequential chapter number starting at 1"),
                "title" to Schema.string("Chapter title"),
                "timestampRange" to Schema.string("Video timestamp range or section marker"),
                "summary" to Schema.string("Concise chapter overview"),
                "detailedExplanation" to Schema.string("Thorough explanation calibrated to difficulty and document size"),
                "keyConcepts" to Schema.array(conceptSchema),
                "formulas" to Schema.array(formulaSchema),
                "originalVideoExamples" to Schema.array(Schema.string(), "Examples explicitly mentioned in the video"),
                "aiPedagogicalExamples" to Schema.array(Schema.string(), "Additional examples clearly authored by AI to aid understanding"),
                "diagram" to diagramSchema
            ),
            optionalProperties = listOf("diagram", "formulas")
        )
        val exerciseSchema = Schema.obj(
            properties = mapOf(
                "question" to Schema.string(),
                "difficultyLabel" to Schema.string(),
                "stepByStepSolution" to Schema.string(),
                "finalAnswer" to Schema.string()
            )
        )
        val glossarySchema = Schema.obj(
            properties = mapOf(
                "term" to Schema.string(),
                "definition" to Schema.string()
            )
        )
        val referenceSchema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string(),
                "detail" to Schema.string()
            )
        )
        Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Document main title"),
                "subtitle" to Schema.string("Descriptive subtitle"),
                "executiveSummary" to Schema.string("High-level summary of the video"),
                "transcriptLimitationNotice" to Schema.string("Transparent statement of transcript availability and distinction between video content and AI examples"),
                "mainTopics" to Schema.array(Schema.string()),
                "chapters" to Schema.array(chapterSchema),
                "exercises" to Schema.array(exerciseSchema),
                "glossary" to Schema.array(glossarySchema),
                "references" to Schema.array(referenceSchema),
                "conclusionTakeaways" to Schema.array(Schema.string()),
                "nextStudySteps" to Schema.array(Schema.string())
            )
        )
    }

    suspend fun generateStudyDocument(
        video: YouTubeVideoInfo,
        options: DocumentGenerationOptions,
        onProgressChars: (Int) -> Unit = {}
    ): StudyDocumentContent {
        val systemText = """
            És o motor pedagógico do VideoMind IA.
            Regras de rigor absoluto:
            1. NUNCA inventes factos como se tivessem sido ditos no vídeo.
            2. Baseia-te exclusivamente na transcrição e nos metadados fornecidos.
            3. Se a transcrição for parcial ou baseada apenas em metadados, declara-o com clareza em `transcriptLimitationNotice`.
            4. Distingue sempre exemplos originais do vídeo (`originalVideoExamples`) de exemplos pedagógicos adicionados pela IA (`aiPedagogicalExamples`), marcando `sourceTag` como 'Do vídeo' ou 'Exemplo IA'.
            5. Cria diagramas educativos técnicos relevantes para o tema em `diagram` (no máximo ${options.targetImages} capítulos com diagrama), com componentes reais e conexões claras. Nunca cries diagramas meramente decorativos.
            6. Escreve todo o conteúdo no idioma: ${options.language}.
        """.trimIndent()

        val chapterTarget = when (options.targetPages) {
            in 1..5 -> "3 capítulos concisos"
            in 6..15 -> "4 a 5 capítulos completos"
            else -> "6 a 8 capítulos aprofundados"
        }

        val transcriptExcerpt = video.transcript.take(18_000).ifBlank { "(Sem transcrição textual disponível)" }
        val prompt = """
            Gera um documento de estudo estruturado em JSON para o seguinte vídeo do YouTube:
            - Título do vídeo: ${video.title}
            - Canal: ${video.channelName}
            - Duração: ${video.durationLabel}
            - URL: ${video.normalizedUrl}
            - Estado da transcrição: ${video.transcriptStatus.labelPt} (${video.limitationNote})
            - Descrição disponível: ${video.description.take(2500)}

            Transcrição / Conteúdo fonte:
            $transcriptExcerpt

            Configuração solicitada pelo utilizador:
            - Idioma de saída: ${options.language}
            - Nível de dificuldade: ${options.difficulty.labelPt} (${options.difficulty.descriptionPt})
            - Estilo visual/tom: ${options.visualStyle.labelPt} (${options.visualStyle.descriptionPt})
            - Extensão alvo: ${options.sizePreset.labelPt} (~${options.targetPages} páginas, estruturado em $chapterTarget)
            - Quantidade máxima de diagramas educativos: ${options.targetImages}
            - Incluir exercícios: ${if (options.includeExercises) "Sim (3 a 5 exercícios)" else "Não (lista vazia)"}
            - Incluir respostas/soluções: ${if (options.includeAnswers) "Sim" else "Não (deixa finalAnswer e stepByStepSolution vazios)"}
            - Incluir glossário: ${if (options.includeGlossary) "Sim (5 a 10 termos)" else "Não (lista vazia)"}
            - Incluir referências: ${if (options.includeReferences) "Sim" else "Não (lista vazia)"}
            - Incluir conclusão: ${if (options.includeConclusion) "Sim" else "Não (listas vazias)"}
        """.trimIndent()

        val (primary, fallback) = buildTextModels(
            systemText = systemText,
            schema = studyDocumentSchema,
            maxTokens = 8192
        )

        val jsonString = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onProgressChars(buffer.length)
                }
            }
            buffer.toString()
        }
        if (jsonString.isBlank()) {
            throw IllegalStateException("O modelo devolveu uma resposta vazia ao gerar o documento.")
        }
        return StudyDocumentContent.fromJsonString(jsonString)
    }

    // --- 2. Audio Transcription (when YouTube captions unavailable & user provides authorized audio) ---

    suspend fun transcribeAudioBytes(audioBytes: ByteArray, mimeType: String, language: String): String {
        if (audioBytes.size > 19 * 1024 * 1024) {
            throw IllegalArgumentException("O ficheiro de áudio excede o limite de 19 MB para processamento direto.")
        }
        val (primary, fallback) = buildTextModels(maxTokens = 4096)
        val prompt = content {
            inlineData(audioBytes, mimeType)
            text(
                "Transcreve fielmente este áudio no idioma $language com marcações de tempo aproximadas [MM:SS]. " +
                    "Se houver fórmulas ou termos técnicos, transcreve-os com rigor sem inventar conteúdo."
            )
        }
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim()
        }
    }

    // --- 3. Educational Image Generation (Nano Banana 2.1) ---

    suspend fun generateEducationalDiagramBitmap(diagramPrompt: String): Bitmap {
        val fullPrompt = "Clean educational technical schematic diagram on pure white background, crisp arrows, circled focal highlights, high-contrast labels in clear sans-serif style, textbook illustration quality: $diagramPrompt"
        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = imageModel.generateContent(fullPrompt)
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            imagePart?.image ?: throw IllegalStateException("Não foi devolvida nenhuma imagem pelo modelo Nano Banana.")
        }
    }

    // --- 4. Virtual Professor AI Streaming Chat ---

    fun streamTutorResponse(
        documentTitle: String,
        documentContent: StudyDocumentContent,
        historyTurns: List<Pair<String, String>>,
        userMessage: String
    ): Flow<String> = flow {
        val docContext = buildString {
            appendLine("Documento: $documentTitle")
            appendLine("Resumo: ${documentContent.executiveSummary}")
            documentContent.chapters.forEachIndexed { idx, ch ->
                val approxPage = idx + 3
                appendLine("[Secção: Capítulo ${ch.chapterNumber} - ${ch.title} | Página estimada $approxPage | Tempo ${ch.timestampRange}]")
                appendLine(ch.summary)
                appendLine(ch.detailedExplanation)
                ch.formulas.forEach { f ->
                    appendLine("Fórmula ${f.name}: ${f.expressionPlain} (LaTeX: ${f.expressionLatex}) | Unidades: ${f.unitsOfMeasure}")
                }
            }
            if (documentContent.glossary.isNotEmpty()) {
                appendLine("[Secção: Glossário]")
                documentContent.glossary.forEach { appendLine("${it.term}: ${it.definition}") }
            }
        }.take(24_000)

        val systemText = """
            És o Professor Virtual IA do VideoMind IA.
            Respondes exclusivamente com rigor pedagógico com base no documento gerado abaixo.
            Sempre que possível, indica explicitamente a secção, o capítulo e a página estimada relacionada com a tua resposta (ex.: "Capítulo 2 · Pág. 4").
            Se o utilizador pedir explicações mais simples, exemplos práticos, resolução passo a passo de fórmulas, explicação de uma página específica ou exercícios adicionais, adapta a resposta mantendo fidelidade ao documento e assinalando quando criares um exercício/exemplo extra pela IA.
            
            CONTEÚDO DO DOCUMENTO:
            $docContext
        """.trimIndent()

        val (primary, fallback) = buildTextModels(systemText = systemText, maxTokens = 4096)
        val chatHistory: List<Content> = historyTurns.map { (role, text) ->
            val normalizedRole = if (role.equals("MODEL", ignoreCase = true)) "model" else "user"
            content(normalizedRole) { text(text) }
        }

        val accumulated = StringBuilder()
        runWithFallback(primary, fallback) { model ->
            accumulated.clear()
            val chat = model.startChat(history = chatHistory)
            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }
    }

    // --- 5. PDF Text Extraction for Audio Reading ---

    suspend fun extractReadableScriptFromPdf(pdfBytes: ByteArray, language: String): String {
        if (pdfBytes.size > 19 * 1024 * 1024) {
            throw IllegalArgumentException("O PDF selecionado excede 19 MB.")
        }
        val (primary, fallback) = buildTextModels(maxTokens = 8192)
        val prompt = content {
            inlineData(pdfBytes, "application/pdf")
            text(
                "Extrai e organiza todo o texto deste documento PDF em formato de leitura fluida e natural para Text-to-Speech no idioma $language. " +
                    "Converte fórmulas matemáticas para leitura falada clara e remove cabeçalhos repetitivos ou números de página soltos."
            )
        }
        return runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim()
        }
    }

    // --- 6. Flashcards Generation ---

    private val flashcardsSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "cards" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "front" to Schema.string("Question or concept prompt on front"),
                            "back" to Schema.string("Clear direct answer on back"),
                            "extraExplanation" to Schema.string("Optional deeper mnemonic or note"),
                            "difficulty" to Schema.enumeration(listOf("FACIL", "MEDIO", "DIFICIL"))
                        )
                    )
                )
            )
        )
    }

    suspend fun generateFlashcardsFromDocument(
        docTitle: String,
        docContent: StudyDocumentContent,
        count: Int = 8
    ): List<GeneratedFlashcardDraft> {
        val (primary, fallback) = buildTextModels(schema = flashcardsSchema, maxTokens = 4096)
        val prompt = """
            Cria exatamente $count flashcards inteligentes de memorização com base no documento "$docTitle".
            Mistura dificuldades (FACIL, MEDIO, DIFICIL).
            Conteúdo:
            ${docContent.toPlainStudyText().take(15_000)}
        """.trimIndent()

        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val arr = JSONObject(raw).optJSONArray("cards") ?: JSONArray()
        return (0 until arr.length()).map { idx ->
            val o = arr.getJSONObject(idx)
            GeneratedFlashcardDraft(
                front = o.optString("front"),
                back = o.optString("back"),
                extraExplanation = o.optString("extraExplanation"),
                difficulty = FlashcardDifficulty.fromRaw(o.optString("difficulty"))
            )
        }
    }

    // --- 7. Quizzes & Evaluations ---

    private val quizSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "questions" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "id" to Schema.string(),
                            "type" to Schema.enumeration(
                                listOf("MULTIPLE_CHOICE", "TRUE_FALSE", "FILL_BLANK", "OPEN_ENDED", "MATH_PROBLEM")
                            ),
                            "topic" to Schema.string("Chapter or concept name"),
                            "prompt" to Schema.string("Question text; for FILL_BLANK use _____ for the blank"),
                            "options" to Schema.array(Schema.string(), "4 options for MULTIPLE_CHOICE, ['Verdadeiro','Falso'] for TRUE_FALSE, empty for others"),
                            "correctAnswer" to Schema.string(),
                            "explanation" to Schema.string("Why this answer is correct")
                        )
                    )
                )
            )
        )
    }

    suspend fun generateQuizFromDocument(
        docTitle: String,
        docContent: StudyDocumentContent,
        questionCount: Int = 6
    ): List<QuizQuestionItem> {
        val (primary, fallback) = buildTextModels(schema = quizSchema, maxTokens = 4096)
        val prompt = """
            Cria um teste diagnóstico com $questionCount perguntas baseado no documento "$docTitle".
            Inclui variedade entre os tipos: MULTIPLE_CHOICE, TRUE_FALSE, FILL_BLANK, OPEN_ENDED e MATH_PROBLEM (se houver conteúdo quantitativo/lógico; caso contrário usa OPEN_ENDED).
            Conteúdo do documento:
            ${docContent.toPlainStudyText().take(15_000)}
        """.trimIndent()

        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val arr = JSONObject(raw).optJSONArray("questions") ?: JSONArray()
        return (0 until arr.length()).map { idx ->
            val o = arr.getJSONObject(idx)
            val optsArr = o.optJSONArray("options") ?: JSONArray()
            val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
            QuizQuestionItem(
                id = o.optString("id", "q_${idx + 1}"),
                type = QuizQuestionType.fromRaw(o.optString("type")),
                topic = o.optString("topic", "Geral"),
                prompt = o.optString("prompt"),
                options = opts,
                correctAnswer = o.optString("correctAnswer"),
                explanation = o.optString("explanation")
            )
        }
    }

    private val gradeOpenSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "isCorrect" to Schema.boolean(),
                "feedback" to Schema.string("Constructive feedback in Portuguese")
            )
        )
    }

    suspend fun evaluateOpenAnswer(
        question: QuizQuestionItem,
        userAnswer: String
    ): QuizEvaluationResult {
        if (userAnswer.isBlank()) {
            return QuizEvaluationResult(question.id, userAnswer, false, "Resposta em branco. Solução esperada: ${question.correctAnswer}")
        }
        val (primary, fallback) = buildTextModels(schema = gradeOpenSchema, maxTokens = 1024)
        val prompt = """
            Avalia a resposta do aluno com justiça pedagógica.
            Pergunta (${question.type.labelPt}): ${question.prompt}
            Resposta de referência: ${question.correctAnswer}
            Explicação: ${question.explanation}
            Resposta do aluno: $userAnswer
        """.trimIndent()
        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val json = JSONObject(raw)
        return QuizEvaluationResult(
            questionId = question.id,
            userAnswer = userAnswer,
            isCorrect = json.optBoolean("isCorrect", false),
            feedback = json.optString("feedback", question.explanation)
        )
    }

    // --- 8. Multi-Video Comparison ---

    private val comparisonSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "overallTitle" to Schema.string(),
                "executiveVerdict" to Schema.string(),
                "individualSummaries" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "title" to Schema.string(),
                            "channel" to Schema.string(),
                            "mainFocus" to Schema.string(),
                            "approachStyle" to Schema.string()
                        )
                    )
                ),
                "commonTopics" to Schema.array(Schema.string()),
                "keyDifferences" to Schema.array(Schema.string()),
                "explanationComparison" to Schema.string(),
                "complementaryInsights" to Schema.array(Schema.string()),
                "comparisonTable" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "aspect" to Schema.string(),
                            "perVideoValues" to Schema.array(Schema.string())
                        )
                    )
                )
            )
        )
    }

    suspend fun compareVideos(videos: List<YouTubeVideoInfo>, language: String = "Português"): VideoComparisonContent {
        val (primary, fallback) = buildTextModels(schema = comparisonSchema, maxTokens = 8192)
        val videosText = videos.mapIndexed { idx, v ->
            """
            === VÍDEO ${idx + 1} ===
            Título: ${v.title}
            Canal: ${v.channelName}
            Duração: ${v.durationLabel}
            Estado transcrição: ${v.transcriptStatus.labelPt}
            Descrição: ${v.description.take(1500)}
            Transcrição: ${v.transcript.take(7000).ifBlank { "(Sem legendas disponíveis)" }}
            """.trimIndent()
        }.joinToString("\n\n")

        val prompt = """
            Compara criticamente estes ${videos.size} vídeos do YouTube em $language.
            Não inventes factos fora dos dados fornecidos.
            Preenche `comparisonTable` onde cada linha tem `perVideoValues` com exatamente ${videos.size} valores (um por vídeo, na mesma ordem).
            
            $videosText
        """.trimIndent()

        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        return VideoComparisonContent.fromJsonString(raw)
    }

    // --- 9. Mathematical Formula Recognition & Analysis ---

    private val formulaSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "formulaTitle" to Schema.string(),
                "recognizedPlain" to Schema.string("Unicode readable math formula"),
                "latexCode" to Schema.string("Valid LaTeX formula string"),
                "mathematicalSymbols" to Schema.array(Schema.string(), "Identified symbols & operators"),
                "variables" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "symbol" to Schema.string(),
                            "meaning" to Schema.string(),
                            "unit" to Schema.string("Standard unit of measure")
                        )
                    )
                ),
                "stepByStepSolution" to Schema.array(Schema.string(), "Detailed step-by-step solving procedure"),
                "practicalExamples" to Schema.array(Schema.string(), "Concrete numeric examples"),
                "transcriptionWarnings" to Schema.array(Schema.string(), "Potential OCR/transcription ambiguities or errors noticed")
            )
        )
    }

    suspend fun analyzeFormula(
        bitmap: Bitmap? = null,
        pdfBytes: ByteArray? = null,
        manualText: String = "",
        language: String = "Português"
    ): FormulaAnalysisResult {
        val (primary, fallback) = buildTextModels(schema = formulaSchema, maxTokens = 4096)
        val multimodalPrompt = content {
            if (bitmap != null) image(bitmap)
            if (pdfBytes != null) inlineData(pdfBytes, "application/pdf")
            text(
                """
                Analisa rigorosamente a fórmula ou problema matemático fornecido (em imagem, PDF ou texto) no idioma $language.
                Texto adicional do utilizador: ${manualText.ifBlank { "(nenhum)" }}
                Tarefas obrigatórias:
                1. Reconhecer a fórmula e converter para LaTeX preciso.
                2. Identificar todos os símbolos matemáticos presentes.
                3. Explicar cada variável e respetivas unidades de medida.
                4. Resolver passo a passo (ou demonstrar a derivação/aplicação passo a passo).
                5. Criar exemplos práticos com números.
                6. Identificar possíveis erros ou ambiguidades de transcrição/OCR na entrada.
                """.trimIndent()
            )
        }
        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(multimodalPrompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val o = JSONObject(raw)
        val varsArr = o.optJSONArray("variables") ?: JSONArray()
        val vars = (0 until varsArr.length()).map { i ->
            val v = varsArr.getJSONObject(i)
            FormulaVariable(
                symbol = v.optString("symbol"),
                meaning = v.optString("meaning"),
                unit = v.optString("unit")
            )
        }
        fun arrList(key: String): List<String> {
            val a = o.optJSONArray(key) ?: return emptyList()
            return (0 until a.length()).mapNotNull { a.optString(it).takeIf { s -> s.isNotBlank() } }
        }
        return FormulaAnalysisResult(
            formulaTitle = o.optString("formulaTitle", "Fórmula Reconhecida"),
            recognizedPlain = o.optString("recognizedPlain"),
            latexCode = o.optString("latexCode"),
            mathematicalSymbols = arrList("mathematicalSymbols"),
            variables = vars,
            stepByStepSolution = arrList("stepByStepSolution"),
            practicalExamples = arrList("practicalExamples"),
            transcriptionWarnings = arrList("transcriptionWarnings")
        )
    }

    // --- 10. PowerPoint Presentation Generation ---

    private val presentationSchema by lazy {
        Schema.obj(
            properties = mapOf(
                "slides" to Schema.array(
                    Schema.obj(
                        properties = mapOf(
                            "slideNumber" to Schema.integer(),
                            "sectionType" to Schema.string("Capa, Introdução, Objectivos, Desenvolvimento, Diagrama, Fórmulas, Conclusão, ou Referências"),
                            "title" to Schema.string(),
                            "subtitle" to Schema.string(),
                            "bulletPoints" to Schema.array(Schema.string()),
                            "formulaOrHighlight" to Schema.string(),
                            "diagramSuggestion" to Schema.string(),
                            "speakerNotes" to Schema.string()
                        )
                    )
                )
            )
        )
    }

    suspend fun generatePresentationSlides(
        sourceTitle: String,
        sourceText: String,
        slideCount: Int,
        theme: String,
        language: String,
        difficulty: DifficultyLevel
    ): List<PresentationSlide> {
        val (primary, fallback) = buildTextModels(schema = presentationSchema, maxTokens = 8192)
        val prompt = """
            Cria uma apresentação PowerPoint educativa com exatamente $slideCount slides sobre "$sourceTitle".
            Idioma: $language. Nível: ${difficulty.labelPt}. Tema visual: $theme.
            Estrutura obrigatória: Capa, Introdução, Objectivos, Desenvolvimento (com sugestões de diagramas e fórmulas quando aplicável), Conclusão e Referências.
            Conteúdo base:
            ${sourceText.take(16_000)}
        """.trimIndent()

        val raw = runWithFallback(primary, fallback) { model ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
            sb.toString()
        }
        val arr = JSONObject(raw).optJSONArray("slides") ?: JSONArray()
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val bulletsArr = o.optJSONArray("bulletPoints") ?: JSONArray()
            val bullets = (0 until bulletsArr.length()).map { bulletsArr.getString(it) }
            PresentationSlide(
                slideNumber = o.optInt("slideNumber", i + 1),
                sectionType = o.optString("sectionType", "Desenvolvimento"),
                title = o.optString("title"),
                subtitle = o.optString("subtitle"),
                bulletPoints = bullets,
                formulaOrHighlight = o.optString("formulaOrHighlight"),
                diagramSuggestion = o.optString("diagramSuggestion"),
                speakerNotes = o.optString("speakerNotes")
            )
        }
    }
}
