package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

enum class DifficultyLevel(val labelPt: String, val descriptionPt: String) {
    BASICO("Básico", "Explicações simples, linguagem acessível e exemplos do quotidiano"),
    INTERMEDIO("Intermédio", "Explicações detalhadas e terminologia técnica moderada"),
    AVANCADO("Avançado", "Explicações aprofundadas com rigor científico e técnico");

    companion object {
        fun fromRaw(raw: String): DifficultyLevel =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: INTERMEDIO
    }
}

enum class VisualStyle(val labelPt: String, val descriptionPt: String) {
    ACADEMICO("Académico", "Tipografia clássica, estrutura formal e referências destacadas"),
    MODERNO("Moderno", "Cartões limpos, destaques azul elétrico e leitura dinâmica"),
    TECNICO("Técnico", "Grelha de engenharia, fórmulas monoespaçadas e esquemas");

    companion object {
        fun fromRaw(raw: String): VisualStyle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MODERNO
    }
}

enum class DocumentSizePreset(val labelPt: String, val pagesRange: String, val defaultPages: Int) {
    RAPIDO("Resumo rápido", "2 a 5 páginas", 4),
    COMPLETO("Resumo completo", "6 a 15 páginas", 10),
    APOSTILA("Apostila detalhada", "16 a 30 páginas", 20),
    PERSONALIZADO("Personalizado", "Definir páginas", 8)
}

enum class ImageQuantityPreset(val labelPt: String, val defaultCount: Int) {
    POUCAS("Poucas imagens", 2),
    MEDIA("Quantidade média", 4),
    MUITAS("Muitas imagens", 6),
    PERSONALIZADO("Máximo personalizado", 3)
}

enum class TranscriptStatus(val labelPt: String, val badgeText: String) {
    FULL_CAPTIONS("Legendas oficiais/automáticas obtidas", "Transcrição completa"),
    AUDIO_TRANSCRIPTION("Transcrição direta do áudio autorizado", "Transcrição por áudio"),
    METADATA_ONLY("Sem legendas disponíveis — análise baseada em metadados/descrição", "Apenas metadados"),
    USER_PROVIDED("Transcrição/notas fornecidas pelo utilizador", "Notas do utilizador");

    companion object {
        fun fromRaw(raw: String): TranscriptStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: METADATA_ONLY
    }
}

data class DocumentGenerationOptions(
    val language: String = "Português",
    val difficulty: DifficultyLevel = DifficultyLevel.INTERMEDIO,
    val imagePreset: ImageQuantityPreset = ImageQuantityPreset.MEDIA,
    val customMaxImages: Int = 4,
    val sizePreset: DocumentSizePreset = DocumentSizePreset.COMPLETO,
    val customPages: Int = 8,
    val visualStyle: VisualStyle = VisualStyle.MODERNO,
    val includeExercises: Boolean = true,
    val includeAnswers: Boolean = true,
    val includeGlossary: Boolean = true,
    val includeReferences: Boolean = true,
    val includeConclusion: Boolean = true
) {
    val targetImages: Int
        get() = if (imagePreset == ImageQuantityPreset.PERSONALIZADO) customMaxImages.coerceIn(0, 8) else imagePreset.defaultCount

    val targetPages: Int
        get() = if (sizePreset == DocumentSizePreset.PERSONALIZADO) customPages.coerceIn(2, 35) else sizePreset.defaultPages
}

data class YouTubeVideoInfo(
    val videoId: String,
    val normalizedUrl: String,
    val title: String,
    val channelName: String,
    val durationSeconds: Int,
    val durationLabel: String,
    val thumbnailUrl: String,
    val description: String,
    val transcript: String,
    val transcriptStatus: TranscriptStatus,
    val limitationNote: String
)

data class ConceptExplanation(
    val term: String,
    val simpleExplanation: String,
    val technicalDefinition: String,
    val sourceTag: String = "Do vídeo"
)

data class FormulaBlock(
    val name: String,
    val expressionPlain: String,
    val expressionLatex: String,
    val variablesExplanation: List<String>,
    val unitsOfMeasure: String,
    val workedExample: String,
    val sourceTag: String = "Do vídeo"
)

data class DiagramNode(
    val id: String,
    val label: String,
    val role: String,
    val highlightCircle: Boolean = false
)

data class DiagramEdge(
    val fromId: String,
    val toId: String,
    val arrowLabel: String
)

data class DiagramSpec(
    val title: String,
    val caption: String,
    val domain: String,
    val diagramType: String,
    val visualPrompt: String,
    val components: List<DiagramNode>,
    val connections: List<DiagramEdge>,
    val localImagePath: String? = null
)

data class StudyChapter(
    val chapterNumber: Int,
    val title: String,
    val timestampRange: String,
    val summary: String,
    val detailedExplanation: String,
    val keyConcepts: List<ConceptExplanation>,
    val formulas: List<FormulaBlock>,
    val originalVideoExamples: List<String>,
    val aiPedagogicalExamples: List<String>,
    val diagram: DiagramSpec?
)

data class ExerciseItem(
    val question: String,
    val difficultyLabel: String,
    val stepByStepSolution: String,
    val finalAnswer: String
)

data class GlossaryItem(
    val term: String,
    val definition: String
)

data class ReferenceItem(
    val title: String,
    val detail: String
)

data class StudyDocumentContent(
    val title: String,
    val subtitle: String,
    val executiveSummary: String,
    val transcriptLimitationNotice: String,
    val mainTopics: List<String>,
    val chapters: List<StudyChapter>,
    val exercises: List<ExerciseItem>,
    val glossary: List<GlossaryItem>,
    val references: List<ReferenceItem>,
    val conclusionTakeaways: List<String>,
    val nextStudySteps: List<String>
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("title", title)
        root.put("subtitle", subtitle)
        root.put("executiveSummary", executiveSummary)
        root.put("transcriptLimitationNotice", transcriptLimitationNotice)
        root.put("mainTopics", JSONArray(mainTopics))

        val chArr = JSONArray()
        chapters.forEach { ch ->
            val chObj = JSONObject().apply {
                put("chapterNumber", ch.chapterNumber)
                put("title", ch.title)
                put("timestampRange", ch.timestampRange)
                put("summary", ch.summary)
                put("detailedExplanation", ch.detailedExplanation)
                put("originalVideoExamples", JSONArray(ch.originalVideoExamples))
                put("aiPedagogicalExamples", JSONArray(ch.aiPedagogicalExamples))
                put("keyConcepts", JSONArray().apply {
                    ch.keyConcepts.forEach { c ->
                        put(JSONObject().apply {
                            put("term", c.term)
                            put("simpleExplanation", c.simpleExplanation)
                            put("technicalDefinition", c.technicalDefinition)
                            put("sourceTag", c.sourceTag)
                        })
                    }
                })
                put("formulas", JSONArray().apply {
                    ch.formulas.forEach { f ->
                        put(JSONObject().apply {
                            put("name", f.name)
                            put("expressionPlain", f.expressionPlain)
                            put("expressionLatex", f.expressionLatex)
                            put("variablesExplanation", JSONArray(f.variablesExplanation))
                            put("unitsOfMeasure", f.unitsOfMeasure)
                            put("workedExample", f.workedExample)
                            put("sourceTag", f.sourceTag)
                        })
                    }
                })
                if (ch.diagram != null) {
                    put("diagram", JSONObject().apply {
                        put("title", ch.diagram.title)
                        put("caption", ch.diagram.caption)
                        put("domain", ch.diagram.domain)
                        put("diagramType", ch.diagram.diagramType)
                        put("visualPrompt", ch.diagram.visualPrompt)
                        put("localImagePath", ch.diagram.localImagePath ?: JSONObject.NULL)
                        put("components", JSONArray().apply {
                            ch.diagram.components.forEach { n ->
                                put(JSONObject().apply {
                                    put("id", n.id)
                                    put("label", n.label)
                                    put("role", n.role)
                                    put("highlightCircle", n.highlightCircle)
                                })
                            }
                        })
                        put("connections", JSONArray().apply {
                            ch.diagram.connections.forEach { e ->
                                put(JSONObject().apply {
                                    put("fromId", e.fromId)
                                    put("toId", e.toId)
                                    put("arrowLabel", e.arrowLabel)
                                })
                            }
                        })
                    })
                }
            }
            chArr.put(chObj)
        }
        root.put("chapters", chArr)

        root.put("exercises", JSONArray().apply {
            exercises.forEach { ex ->
                put(JSONObject().apply {
                    put("question", ex.question)
                    put("difficultyLabel", ex.difficultyLabel)
                    put("stepByStepSolution", ex.stepByStepSolution)
                    put("finalAnswer", ex.finalAnswer)
                })
            }
        })

        root.put("glossary", JSONArray().apply {
            glossary.forEach { g ->
                put(JSONObject().apply {
                    put("term", g.term)
                    put("definition", g.definition)
                })
            }
        })

        root.put("references", JSONArray().apply {
            references.forEach { r ->
                put(JSONObject().apply {
                    put("title", r.title)
                    put("detail", r.detail)
                })
            }
        })

        root.put("conclusionTakeaways", JSONArray(conclusionTakeaways))
        root.put("nextStudySteps", JSONArray(nextStudySteps))
        return root.toString()
    }

    fun toPlainStudyText(): String = buildString {
        appendLine(title)
        appendLine(subtitle)
        appendLine()
        appendLine(executiveSummary)
        appendLine()
        chapters.forEach { ch ->
            appendLine("Capítulo ${ch.chapterNumber}: ${ch.title} (${ch.timestampRange})")
            appendLine(ch.summary)
            appendLine(ch.detailedExplanation)
            ch.keyConcepts.forEach { c ->
                appendLine("${c.term}: ${c.simpleExplanation}. ${c.technicalDefinition}")
            }
            ch.formulas.forEach { f ->
                appendLine("Fórmula ${f.name}: ${f.expressionPlain}. Unidades: ${f.unitsOfMeasure}. Exemplo: ${f.workedExample}")
            }
            ch.originalVideoExamples.forEach { appendLine("Exemplo do vídeo: $it") }
            ch.aiPedagogicalExamples.forEach { appendLine("Exemplo complementar gerado pela IA: $it") }
            appendLine()
        }
        if (conclusionTakeaways.isNotEmpty()) {
            appendLine("Conclusões:")
            conclusionTakeaways.forEach { appendLine(it) }
        }
    }

    companion object {
        fun fromJsonString(raw: String): StudyDocumentContent {
            val root = JSONObject(raw)
            val mainTopics = root.optStringList("mainTopics")

            val chaptersJson = root.optJSONArray("chapters") ?: JSONArray()
            val chapters = (0 until chaptersJson.length()).map { idx ->
                val ch = chaptersJson.getJSONObject(idx)
                val conceptsArr = ch.optJSONArray("keyConcepts") ?: JSONArray()
                val concepts = (0 until conceptsArr.length()).map { cIdx ->
                    val c = conceptsArr.getJSONObject(cIdx)
                    ConceptExplanation(
                        term = c.optString("term"),
                        simpleExplanation = c.optString("simpleExplanation"),
                        technicalDefinition = c.optString("technicalDefinition"),
                        sourceTag = c.optString("sourceTag", "Do vídeo")
                    )
                }
                val formulasArr = ch.optJSONArray("formulas") ?: JSONArray()
                val formulas = (0 until formulasArr.length()).map { fIdx ->
                    val f = formulasArr.getJSONObject(fIdx)
                    FormulaBlock(
                        name = f.optString("name"),
                        expressionPlain = f.optString("expressionPlain"),
                        expressionLatex = f.optString("expressionLatex"),
                        variablesExplanation = f.optStringList("variablesExplanation"),
                        unitsOfMeasure = f.optString("unitsOfMeasure"),
                        workedExample = f.optString("workedExample"),
                        sourceTag = f.optString("sourceTag", "Do vídeo")
                    )
                }
                val diagObj = ch.optJSONObject("diagram")
                val diagram = diagObj?.let { d ->
                    val compArr = d.optJSONArray("components") ?: JSONArray()
                    val components = (0 until compArr.length()).map { nIdx ->
                        val n = compArr.getJSONObject(nIdx)
                        DiagramNode(
                            id = n.optString("id", "n$nIdx"),
                            label = n.optString("label"),
                            role = n.optString("role"),
                            highlightCircle = n.optBoolean("highlightCircle", false)
                        )
                    }
                    val connArr = d.optJSONArray("connections") ?: JSONArray()
                    val connections = (0 until connArr.length()).map { eIdx ->
                        val e = connArr.getJSONObject(eIdx)
                        DiagramEdge(
                            fromId = e.optString("fromId"),
                            toId = e.optString("toId"),
                            arrowLabel = e.optString("arrowLabel")
                        )
                    }
                    val localPath = if (d.isNull("localImagePath")) null else d.optString("localImagePath").takeIf { it.isNotBlank() }
                    DiagramSpec(
                        title = d.optString("title"),
                        caption = d.optString("caption"),
                        domain = d.optString("domain", "Geral"),
                        diagramType = d.optString("diagramType", "Esquema"),
                        visualPrompt = d.optString("visualPrompt"),
                        components = components,
                        connections = connections,
                        localImagePath = localPath
                    )
                }
                StudyChapter(
                    chapterNumber = ch.optInt("chapterNumber", idx + 1),
                    title = ch.optString("title", "Capítulo ${idx + 1}"),
                    timestampRange = ch.optString("timestampRange", "00:00"),
                    summary = ch.optString("summary"),
                    detailedExplanation = ch.optString("detailedExplanation"),
                    keyConcepts = concepts,
                    formulas = formulas,
                    originalVideoExamples = ch.optStringList("originalVideoExamples"),
                    aiPedagogicalExamples = ch.optStringList("aiPedagogicalExamples"),
                    diagram = diagram
                )
            }

            val exArr = root.optJSONArray("exercises") ?: JSONArray()
            val exercises = (0 until exArr.length()).map { idx ->
                val ex = exArr.getJSONObject(idx)
                ExerciseItem(
                    question = ex.optString("question"),
                    difficultyLabel = ex.optString("difficultyLabel", "Intermédio"),
                    stepByStepSolution = ex.optString("stepByStepSolution"),
                    finalAnswer = ex.optString("finalAnswer")
                )
            }

            val glArr = root.optJSONArray("glossary") ?: JSONArray()
            val glossary = (0 until glArr.length()).map { idx ->
                val g = glArr.getJSONObject(idx)
                GlossaryItem(g.optString("term"), g.optString("definition"))
            }

            val refArr = root.optJSONArray("references") ?: JSONArray()
            val references = (0 until refArr.length()).map { idx ->
                val r = refArr.getJSONObject(idx)
                ReferenceItem(r.optString("title"), r.optString("detail"))
            }

            return StudyDocumentContent(
                title = root.optString("title", "Documento de Estudo"),
                subtitle = root.optString("subtitle"),
                executiveSummary = root.optString("executiveSummary"),
                transcriptLimitationNotice = root.optString("transcriptLimitationNotice"),
                mainTopics = mainTopics,
                chapters = chapters,
                exercises = exercises,
                glossary = glossary,
                references = references,
                conclusionTakeaways = root.optStringList("conclusionTakeaways"),
                nextStudySteps = root.optStringList("nextStudySteps")
            )
        }
    }
}

fun JSONObject.optStringList(key: String): List<String> {
    val arr = optJSONArray(key) ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i -> arr.optString(i).takeIf { it.isNotBlank() } }
}

// --- Firestore DTO Models (No `is` Boolean prefixes, all defaults, @Keep, @IgnoreExtraProperties) ---

@Keep
@IgnoreExtraProperties
data class FirestoreStudyDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val videoUrl: String = "",
    val title: String = "",
    val channelName: String = "",
    val durationLabel: String = "",
    val language: String = "Português",
    val difficulty: String = DifficultyLevel.INTERMEDIO.name,
    val visualStyle: String = VisualStyle.MODERNO.name,
    val transcriptStatus: String = TranscriptStatus.FULL_CAPTIONS.name,
    val contentJson: String = "{}",
    val pageCountEstimate: Long = 5L,
    val diagramCount: Long = 0L,
    val offlineDownloaded: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class FlashcardDifficulty(val labelPt: String) {
    FACIL("Fácil"),
    MEDIO("Médio"),
    DIFICIL("Difícil");

    companion object {
        fun fromRaw(raw: String): FlashcardDifficulty =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MEDIO
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreFlashcard(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val documentTitle: String = "",
    val front: String = "",
    val back: String = "",
    val extraExplanation: String = "",
    val difficulty: String = FlashcardDifficulty.MEDIO.name,
    val mastered: Boolean = false,
    val repetitions: Long = 0L,
    val intervalDays: Long = 1L,
    val easeFactor: Double = 2.5,
    val nextReviewEpochMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreQuizAttempt(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val documentTitle: String = "",
    val totalQuestions: Long = 0L,
    val correctCount: Long = 0L,
    val scorePercent: Long = 0L,
    val weakTopics: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreTutorMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val documentId: String = "",
    val role: String = "USER",
    val text: String = "",
    val citedSection: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestorePresentation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceTitle: String = "",
    val theme: String = "Azul Executivo",
    val language: String = "Português",
    val difficulty: String = "Intermédio",
    val slideCount: Long = 8L,
    val slidesJson: String = "[]",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreComparison(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val videoCount: Long = 2L,
    val comparisonJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- Quiz, Comparison, Formula & PowerPoint Domain Models ---

enum class QuizQuestionType(val labelPt: String) {
    MULTIPLE_CHOICE("Escolha múltipla"),
    TRUE_FALSE("Verdadeiro ou falso"),
    FILL_BLANK("Preenchimento de espaços"),
    OPEN_ENDED("Pergunta aberta"),
    MATH_PROBLEM("Problema matemático");

    companion object {
        fun fromRaw(raw: String): QuizQuestionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MULTIPLE_CHOICE
    }
}

data class QuizQuestionItem(
    val id: String,
    val type: QuizQuestionType,
    val topic: String,
    val prompt: String,
    val options: List<String>,
    val correctAnswer: String,
    val explanation: String
)

data class QuizEvaluationResult(
    val questionId: String,
    val userAnswer: String,
    val isCorrect: Boolean,
    val feedback: String
)

data class ComparisonTableRow(
    val aspect: String,
    val perVideoValues: List<String>
)

data class VideoSummaryEntry(
    val title: String,
    val channel: String,
    val mainFocus: String,
    val approachStyle: String
)

data class VideoComparisonContent(
    val overallTitle: String,
    val executiveVerdict: String,
    val individualSummaries: List<VideoSummaryEntry>,
    val commonTopics: List<String>,
    val keyDifferences: List<String>,
    val explanationComparison: String,
    val complementaryInsights: List<String>,
    val comparisonTable: List<ComparisonTableRow>
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("overallTitle", overallTitle)
        root.put("executiveVerdict", executiveVerdict)
        root.put("commonTopics", JSONArray(commonTopics))
        root.put("keyDifferences", JSONArray(keyDifferences))
        root.put("explanationComparison", explanationComparison)
        root.put("complementaryInsights", JSONArray(complementaryInsights))
        root.put("individualSummaries", JSONArray().apply {
            individualSummaries.forEach { s ->
                put(JSONObject().apply {
                    put("title", s.title)
                    put("channel", s.channel)
                    put("mainFocus", s.mainFocus)
                    put("approachStyle", s.approachStyle)
                })
            }
        })
        root.put("comparisonTable", JSONArray().apply {
            comparisonTable.forEach { row ->
                put(JSONObject().apply {
                    put("aspect", row.aspect)
                    put("perVideoValues", JSONArray(row.perVideoValues))
                })
            }
        })
        return root.toString()
    }

    companion object {
        fun fromJsonString(raw: String): VideoComparisonContent {
            val root = JSONObject(raw)
            val sumArr = root.optJSONArray("individualSummaries") ?: JSONArray()
            val summaries = (0 until sumArr.length()).map { i ->
                val o = sumArr.getJSONObject(i)
                VideoSummaryEntry(
                    title = o.optString("title"),
                    channel = o.optString("channel"),
                    mainFocus = o.optString("mainFocus"),
                    approachStyle = o.optString("approachStyle")
                )
            }
            val tblArr = root.optJSONArray("comparisonTable") ?: JSONArray()
            val table = (0 until tblArr.length()).map { i ->
                val o = tblArr.getJSONObject(i)
                ComparisonTableRow(
                    aspect = o.optString("aspect"),
                    perVideoValues = o.optStringList("perVideoValues")
                )
            }
            return VideoComparisonContent(
                overallTitle = root.optString("overallTitle", "Comparação de Vídeos"),
                executiveVerdict = root.optString("executiveVerdict"),
                individualSummaries = summaries,
                commonTopics = root.optStringList("commonTopics"),
                keyDifferences = root.optStringList("keyDifferences"),
                explanationComparison = root.optString("explanationComparison"),
                complementaryInsights = root.optStringList("complementaryInsights"),
                comparisonTable = table
            )
        }
    }
}

data class FormulaVariable(
    val symbol: String,
    val meaning: String,
    val unit: String
)

data class FormulaAnalysisResult(
    val formulaTitle: String,
    val recognizedPlain: String,
    val latexCode: String,
    val mathematicalSymbols: List<String>,
    val variables: List<FormulaVariable>,
    val stepByStepSolution: List<String>,
    val practicalExamples: List<String>,
    val transcriptionWarnings: List<String>
)

data class PresentationSlide(
    val slideNumber: Int,
    val sectionType: String,
    val title: String,
    val subtitle: String,
    val bulletPoints: List<String>,
    val formulaOrHighlight: String,
    val diagramSuggestion: String,
    val speakerNotes: String
) {
    companion object {
        fun listToJson(slides: List<PresentationSlide>): String = JSONArray().apply {
            slides.forEach { s ->
                put(JSONObject().apply {
                    put("slideNumber", s.slideNumber)
                    put("sectionType", s.sectionType)
                    put("title", s.title)
                    put("subtitle", s.subtitle)
                    put("bulletPoints", JSONArray(s.bulletPoints))
                    put("formulaOrHighlight", s.formulaOrHighlight)
                    put("diagramSuggestion", s.diagramSuggestion)
                    put("speakerNotes", s.speakerNotes)
                })
            }
        }.toString()

        fun listFromJson(raw: String): List<PresentationSlide> {
            val arr = JSONArray(raw)
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                PresentationSlide(
                    slideNumber = o.optInt("slideNumber", i + 1),
                    sectionType = o.optString("sectionType", "Desenvolvimento"),
                    title = o.optString("title"),
                    subtitle = o.optString("subtitle"),
                    bulletPoints = o.optStringList("bulletPoints"),
                    formulaOrHighlight = o.optString("formulaOrHighlight"),
                    diagramSuggestion = o.optString("diagramSuggestion"),
                    speakerNotes = o.optString("speakerNotes")
                )
            }
        }
    }
}
