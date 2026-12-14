package com.example.data.export

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.domain.DiagramSpec
import com.example.domain.StudyDocumentContent
import com.example.domain.VideoComparisonContent
import com.example.domain.VisualStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.sin

private const val A4_WIDTH = 595
private const val A4_HEIGHT = 842
private const val MARGIN_H = 44f
private const val MARGIN_TOP = 54f
private const val MARGIN_BOTTOM = 52f
private const val CONTENT_WIDTH = (A4_WIDTH - 2 * MARGIN_H).toInt()

class PdfExporter(private val context: Context) {

    data class ExportedPdfResult(
        val file: File,
        val pageCount: Int
    )

    private data class StyleColors(
        val primary: Int,
        val accent: Int,
        val headingBg: Int,
        val cardBg: Int,
        val aiBadgeBg: Int,
        val textPrimary: Int,
        val textMuted: Int,
        val serifHeadings: Boolean
    )

    private fun styleColors(style: VisualStyle): StyleColors = when (style) {
        VisualStyle.ACADEMICO -> StyleColors(
            primary = Color.parseColor("#0B1630"),
            accent = Color.parseColor("#4F46E5"),
            headingBg = Color.parseColor("#EEF2FF"),
            cardBg = Color.parseColor("#F8FAFC"),
            aiBadgeBg = Color.parseColor("#F3E8FF"),
            textPrimary = Color.parseColor("#0F172A"),
            textMuted = Color.parseColor("#475569"),
            serifHeadings = true
        )
        VisualStyle.MODERNO -> StyleColors(
            primary = Color.parseColor("#1D4ED8"),
            accent = Color.parseColor("#7C3AED"),
            headingBg = Color.parseColor("#DBEAFE"),
            cardBg = Color.parseColor("#F1F5F9"),
            aiBadgeBg = Color.parseColor("#EDE9FE"),
            textPrimary = Color.parseColor("#0F172A"),
            textMuted = Color.parseColor("#334155"),
            serifHeadings = false
        )
        VisualStyle.TECNICO -> StyleColors(
            primary = Color.parseColor("#0F172A"),
            accent = Color.parseColor("#0284C7"),
            headingBg = Color.parseColor("#E0F2FE"),
            cardBg = Color.parseColor("#F8FAFC"),
            aiBadgeBg = Color.parseColor("#F5F3FF"),
            textPrimary = Color.parseColor("#090D16"),
            textMuted = Color.parseColor("#334155"),
            serifHeadings = false
        )
    }

    suspend fun exportStudyDocumentToPdf(
        docId: String,
        videoTitle: String,
        channelName: String,
        durationLabel: String,
        language: String,
        difficultyLabel: String,
        visualStyle: VisualStyle,
        content: StudyDocumentContent
    ): ExportedPdfResult = withContext(Dispatchers.IO) {
        val colors = styleColors(visualStyle)

        // Pass 1: measure chapter start pages accurately so TOC has exact page numbers
        val chapterStartPages = renderInternal(
            colors = colors,
            videoTitle = videoTitle,
            channelName = channelName,
            durationLabel = durationLabel,
            language = language,
            difficultyLabel = difficultyLabel,
            content = content,
            knownChapterPages = emptyMap(),
            totalPagesKnown = 0,
            writeToDocument = null
        ).chapterPages

        // Calculate total pages from Pass 1
        val pass1Total = renderInternal(
            colors = colors,
            videoTitle = videoTitle,
            channelName = channelName,
            durationLabel = durationLabel,
            language = language,
            difficultyLabel = difficultyLabel,
            content = content,
            knownChapterPages = chapterStartPages,
            totalPagesKnown = 0,
            writeToDocument = null
        ).totalPages

        // Pass 2: real PDF rendering
        val pdfDocument = PdfDocument()
        renderInternal(
            colors = colors,
            videoTitle = videoTitle,
            channelName = channelName,
            durationLabel = durationLabel,
            language = language,
            difficultyLabel = difficultyLabel,
            content = content,
            knownChapterPages = chapterStartPages,
            totalPagesKnown = pass1Total,
            writeToDocument = pdfDocument
        )

        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val safeName = content.title.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32).ifBlank { "apostila" }
        val outFile = File(exportsDir, "VideoMind_${safeName}_$docId.pdf")
        FileOutputStream(outFile).use { fos ->
            pdfDocument.writeTo(fos)
        }
        pdfDocument.close()
        ExportedPdfResult(outFile, pass1Total)
    }

    private data class RenderMetrics(
        val totalPages: Int,
        val chapterPages: Map<Int, Int>
    )

    private fun renderInternal(
        colors: StyleColors,
        videoTitle: String,
        channelName: String,
        durationLabel: String,
        language: String,
        difficultyLabel: String,
        content: StudyDocumentContent,
        knownChapterPages: Map<Int, Int>,
        totalPagesKnown: Int,
        writeToDocument: PdfDocument?
    ): RenderMetrics {
        val headingFace = if (colors.serifHeadings) Typeface.SERIF else Typeface.SANS_SERIF
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primary
            textSize = 21f
            typeface = Typeface.create(headingFace, Typeface.BOLD)
        }
        val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primary
            textSize = 15f
            typeface = Typeface.create(headingFace, Typeface.BOLD)
        }
        val h3Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.accent
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 10.5f
            typeface = Typeface.SANS_SERIF
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textMuted
            textSize = 9.5f
            typeface = Typeface.SANS_SERIF
        }
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primary
            textSize = 10f
            typeface = Typeface.MONOSPACE
        }

        var pageNumber = 0
        var currentPage: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = MARGIN_TOP
        val chapterPages = mutableMapOf<Int, Int>()

        fun finishCurrentPage() {
            val page = currentPage ?: return
            val c = canvas ?: return
            // Footer with page numbering
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colors.textMuted
                textSize = 8.5f
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }
            c.drawLine(MARGIN_H, A4_HEIGHT - 36f, A4_WIDTH - MARGIN_H, A4_HEIGHT - 36f, linePaint)
            c.drawText("VideoMind IA · Material Educativo A4", MARGIN_H, A4_HEIGHT - 22f, footerPaint)
            val pageStr = if (totalPagesKnown > 0) "Página $pageNumber de $totalPagesKnown" else "Página $pageNumber"
            val strW = footerPaint.measureText(pageStr)
            c.drawText(pageStr, A4_WIDTH - MARGIN_H - strW, A4_HEIGHT - 22f, footerPaint)
            writeToDocument?.finishPage(page)
            currentPage = null
            canvas = null
        }

        fun startNewPage() {
            finishCurrentPage()
            pageNumber++
            if (writeToDocument != null) {
                val info = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNumber).create()
                val page = writeToDocument.startPage(info)
                currentPage = page
                canvas = page.canvas
                // Running top bar
                val topBar = Paint().apply { color = colors.primary }
                canvas?.drawRect(0f, 0f, A4_WIDTH.toFloat(), 10f, topBar)
                val headerTxt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.textMuted
                    textSize = 8f
                }
                canvas?.drawText("VideoMind IA  |  ${content.title.take(55)}", MARGIN_H, 28f, headerTxt)
            }
            y = MARGIN_TOP
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > A4_HEIGHT - MARGIN_BOTTOM) {
                startNewPage()
            }
        }

        fun drawWrappedText(text: String, paint: TextPaint, indent: Float = 0f, spacingAfter: Float = 6f) {
            if (text.isBlank()) return
            val width = (CONTENT_WIDTH - indent).toInt().coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()
            var lineIdx = 0
            while (lineIdx < layout.lineCount) {
                val avail = (A4_HEIGHT - MARGIN_BOTTOM) - y
                val lineHeight = layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)
                if (avail < lineHeight + 6f) {
                    startNewPage()
                }
                val startLine = lineIdx
                var chunkHeight = 0f
                while (lineIdx < layout.lineCount) {
                    val lh = (layout.getLineBottom(lineIdx) - layout.getLineTop(lineIdx)).toFloat()
                    if (y + chunkHeight + lh > A4_HEIGHT - MARGIN_BOTTOM && lineIdx > startLine) break
                    chunkHeight += lh
                    lineIdx++
                }
                val startOffset = layout.getLineStart(startLine)
                val endOffset = layout.getLineEnd(lineIdx - 1)
                val subText = text.substring(startOffset, endOffset)
                val subLayout = StaticLayout.Builder.obtain(subText, 0, subText.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2f, 1.15f)
                    .build()
                canvas?.save()
                canvas?.translate(MARGIN_H + indent, y)
                subLayout.draw(canvas)
                canvas?.restore()
                y += subLayout.height
            }
            y += spacingAfter
        }

        fun drawBoxedParagraph(
            header: String,
            body: String,
            bgColor: Int,
            borderColor: Int,
            bodyTextPaint: TextPaint = bodyPaint
        ) {
            val boxWidth = CONTENT_WIDTH - 20
            val headerLayout = StaticLayout.Builder.obtain(header, 0, header.length, h3Paint, boxWidth).build()
            val bodyLayout = StaticLayout.Builder.obtain(body, 0, body.length, bodyTextPaint, boxWidth)
                .setLineSpacing(2f, 1.15f).build()
            val totalH = headerLayout.height + bodyLayout.height + 20f
            if (totalH < A4_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM) {
                ensureSpace(totalH + 6f)
                val rect = RectF(MARGIN_H, y, A4_WIDTH - MARGIN_H, y + totalH)
                canvas?.let { c ->
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
                    c.drawRoundRect(rect, 8f, 8f, bgPaint)
                    val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = borderColor }
                    c.drawRect(MARGIN_H, y + 4f, MARGIN_H + 4f, y + totalH - 4f, barPaint)
                    c.save()
                    c.translate(MARGIN_H + 12f, y + 8f)
                    headerLayout.draw(c)
                    c.translate(0f, headerLayout.height + 4f)
                    bodyLayout.draw(c)
                    c.restore()
                }
                y += totalH + 8f
            } else {
                drawWrappedText(header, h3Paint, spacingAfter = 2f)
                drawWrappedText(body, bodyTextPaint, indent = 8f, spacingAfter = 8f)
            }
        }

        fun drawDiagram(diagram: DiagramSpec) {
            val imgBitmap = diagram.localImagePath?.let { path ->
                val f = File(path)
                if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
            }

            if (imgBitmap != null) {
                val targetW = CONTENT_WIDTH.toFloat()
                val scale = targetW / imgBitmap.width.toFloat()
                val targetH = (imgBitmap.height * scale).coerceAtMost(240f)
                ensureSpace(targetH + 54f)
                canvas?.let { c ->
                    val dst = RectF(MARGIN_H, y, MARGIN_H + targetW, y + targetH)
                    c.drawBitmap(imgBitmap, null, dst, null)
                }
                y += targetH + 6f
                drawWrappedText("Figura: ${diagram.title} — ${diagram.caption}", mutedPaint, spacingAfter = 10f)
                return
            }

            // Draw crisp structured schematic diagram with nodes, circles, and directional arrows
            val boxH = 190f
            ensureSpace(boxH + 46f)
            canvas?.let { c ->
                val rect = RectF(MARGIN_H, y, A4_WIDTH - MARGIN_H, y + boxH)
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.primary
                    style = Paint.Style.STROKE
                    strokeWidth = 1.4f
                }
                c.drawRoundRect(rect, 10f, 10f, bgPaint)
                c.drawRoundRect(rect, 10f, 10f, borderPaint)

                val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.primary
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                c.drawText("[${diagram.diagramType}] ${diagram.title}", MARGIN_H + 12f, y + 18f, badgePaint)

                val nodes = diagram.components.take(5)
                if (nodes.isNotEmpty()) {
                    val centerX = MARGIN_H + CONTENT_WIDTH / 2f
                    val centerY = y + boxH / 2f + 8f
                    val rx = CONTENT_WIDTH * 0.34f
                    val ry = 54f
                    val positions = mutableMapOf<String, Pair<Float, Float>>()

                    nodes.forEachIndexed { idx, node ->
                        val angle = -Math.PI / 2 + (2 * Math.PI * idx / nodes.size)
                        val nx = if (nodes.size == 1) centerX else centerX + (rx * cos(angle)).toFloat()
                        val ny = if (nodes.size == 1) centerY else centerY + (ry * sin(angle)).toFloat()
                        positions[node.id] = nx to ny
                    }

                    // Draw arrows
                    val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colors.accent
                        strokeWidth = 1.6f
                        style = Paint.Style.STROKE
                    }
                    val arrowLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = colors.accent
                        textSize = 7.5f
                    }
                    diagram.connections.forEach { edge ->
                        val from = positions[edge.fromId]
                        val to = positions[edge.toId]
                        if (from != null && to != null) {
                            c.drawLine(from.first, from.second, to.first, to.second, arrowPaint)
                            val mx = (from.first + to.first) / 2f
                            val my = (from.second + to.second) / 2f - 4f
                            c.drawText(edge.arrowLabel.take(16), mx - 18f, my, arrowLabelPaint)
                        }
                    }

                    // Draw component nodes & highlight circles
                    nodes.forEach { node ->
                        val pos = positions[node.id] ?: return@forEach
                        val nodeW = 92f
                        val nodeH = 30f
                        val nodeRect = RectF(pos.first - nodeW / 2f, pos.second - nodeH / 2f, pos.first + nodeW / 2f, pos.second + nodeH / 2f)
                        val fillP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (node.highlightCircle) colors.headingBg else Color.WHITE
                        }
                        val strokeP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = if (node.highlightCircle) colors.accent else colors.primary
                            style = Paint.Style.STROKE
                            strokeWidth = if (node.highlightCircle) 2.2f else 1.2f
                        }
                        c.drawRoundRect(nodeRect, 6f, 6f, fillP)
                        c.drawRoundRect(nodeRect, 6f, 6f, strokeP)
                        if (node.highlightCircle) {
                            val circleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                color = colors.accent
                                style = Paint.Style.STROKE
                                strokeWidth = 1.1f
                            }
                            c.drawCircle(pos.first + nodeW / 2f - 6f, pos.second - nodeH / 2f + 6f, 5f, circleP)
                        }
                        val txtP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = colors.textPrimary
                            textSize = 8f
                            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                        }
                        c.drawText(node.label.take(15), nodeRect.left + 6f, nodeRect.top + 13f, txtP)
                        val roleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = colors.textMuted
                            textSize = 6.8f
                        }
                        c.drawText(node.role.take(18), nodeRect.left + 6f, nodeRect.top + 23f, roleP)
                    }
                }
            }
            y += boxH + 5f
            drawWrappedText("Legenda (${diagram.domain}): ${diagram.caption}", mutedPaint, spacingAfter = 10f)
        }

        // --- PAGE 1: COVER + EXECUTIVE SUMMARY + TABLE OF CONTENTS ---
        startNewPage()
        canvas?.let { c ->
            val bannerRect = RectF(MARGIN_H, y, A4_WIDTH - MARGIN_H, y + 116f)
            val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.primary }
            c.drawRoundRect(bannerRect, 12f, 12f, bannerPaint)

            val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#93C5FD")
                textSize = 10f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            c.drawText("VIDEOMIND IA  ·  APOSTILA DE ESTUDO ILUSTRADA", MARGIN_H + 18f, y + 26f, brandPaint)

            val coverTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
                typeface = Typeface.create(headingFace, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                content.title, 0, content.title.length, coverTitlePaint, CONTENT_WIDTH - 36
            ).setMaxLines(2).build()
            c.save()
            c.translate(MARGIN_H + 18f, y + 38f)
            titleLayout.draw(c)
            c.restore()

            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                textSize = 9.5f
            }
            c.drawText(
                "$channelName  ·  $durationLabel  ·  $language  ·  Nível $difficultyLabel",
                MARGIN_H + 18f,
                y + 100f,
                metaPaint
            )
        }
        y += 130f

        drawWrappedText("Fonte original: $videoTitle", mutedPaint, spacingAfter = 8f)
        drawBoxedParagraph(
            header = "Nota de Transparência e Fidelidade ao Vídeo",
            body = content.transcriptLimitationNotice.ifBlank {
                "Documento estruturado com base na transcrição obtida. Exemplos complementares da IA estão identificados."
            },
            bgColor = colors.headingBg,
            borderColor = colors.accent
        )

        drawWrappedText("Resumo Executivo", h2Paint, spacingAfter = 4f)
        drawWrappedText(content.executiveSummary, bodyPaint, spacingAfter = 10f)

        if (content.mainTopics.isNotEmpty()) {
            drawWrappedText("Principais Assuntos Abordados", h3Paint, spacingAfter = 4f)
            content.mainTopics.forEach { topic ->
                drawWrappedText("• $topic", bodyPaint, indent = 8f, spacingAfter = 2f)
            }
            y += 6f
        }

        // Índice Automático
        drawWrappedText("Índice Automático", h2Paint, spacingAfter = 6f)
        content.chapters.forEach { ch ->
            val pNum = knownChapterPages[ch.chapterNumber]?.toString() ?: "..."
            drawWrappedText(
                "Capítulo ${ch.chapterNumber}: ${ch.title}  (${ch.timestampRange})  ...................  Pág. $pNum",
                bodyPaint,
                indent = 6f,
                spacingAfter = 3f
            )
        }
        if (content.exercises.isNotEmpty()) {
            drawWrappedText("Exercícios Práticos e Soluções", bodyPaint, indent = 6f, spacingAfter = 3f)
        }
        if (content.glossary.isNotEmpty()) {
            drawWrappedText("Glossário de Termos", bodyPaint, indent = 6f, spacingAfter = 3f)
        }
        if (content.conclusionTakeaways.isNotEmpty()) {
            drawWrappedText("Conclusão e Próximos Passos", bodyPaint, indent = 6f, spacingAfter = 3f)
        }

        // --- CHAPTERS ---
        content.chapters.forEach { ch ->
            startNewPage()
            chapterPages[ch.chapterNumber] = pageNumber
            drawWrappedText("CAPÍTULO ${ch.chapterNumber}  ·  ${ch.timestampRange}", h3Paint, spacingAfter = 2f)
            drawWrappedText(ch.title, titlePaint, spacingAfter = 6f)
            drawWrappedText(ch.summary, mutedPaint, spacingAfter = 8f)
            drawWrappedText(ch.detailedExplanation, bodyPaint, spacingAfter = 10f)

            if (ch.diagram != null) {
                drawDiagram(ch.diagram)
            }

            if (ch.keyConcepts.isNotEmpty()) {
                drawWrappedText("Conceitos-Chave", h2Paint, spacingAfter = 4f)
                ch.keyConcepts.forEach { c ->
                    drawBoxedParagraph(
                        header = "${c.term} [${c.sourceTag}]",
                        body = "Explicação simples: ${c.simpleExplanation}\nDefinição técnica: ${c.technicalDefinition}",
                        bgColor = colors.cardBg,
                        borderColor = colors.primary
                    )
                }
            }

            if (ch.formulas.isNotEmpty()) {
                drawWrappedText("Fórmulas e Relações Matemáticas", h2Paint, spacingAfter = 4f)
                ch.formulas.forEach { f ->
                    val varsText = f.variablesExplanation.joinToString("\n• ", prefix = "• ")
                    drawBoxedParagraph(
                        header = "${f.name} [${f.sourceTag}]",
                        body = "Expressão: ${f.expressionPlain}\nLaTeX: ${f.expressionLatex}\nUnidades: ${f.unitsOfMeasure}\nVariáveis:\n$varsText\nExemplo: ${f.workedExample}",
                        bgColor = colors.headingBg,
                        borderColor = colors.accent,
                        bodyTextPaint = monoPaint
                    )
                }
            }

            if (ch.originalVideoExamples.isNotEmpty()) {
                drawWrappedText("Exemplos do Vídeo Original", h3Paint, spacingAfter = 3f)
                ch.originalVideoExamples.forEach { ex ->
                    drawWrappedText("• $ex", bodyPaint, indent = 8f, spacingAfter = 3f)
                }
                y += 4f
            }

            if (ch.aiPedagogicalExamples.isNotEmpty()) {
                drawBoxedParagraph(
                    header = "Exemplos Pedagógicos Adicionados pela IA",
                    body = ch.aiPedagogicalExamples.joinToString("\n• ", prefix = "• "),
                    bgColor = colors.aiBadgeBg,
                    borderColor = colors.accent
                )
            }
        }

        // --- EXERCISES ---
        if (content.exercises.isNotEmpty()) {
            startNewPage()
            drawWrappedText("Exercícios de Consolidação", titlePaint, spacingAfter = 8f)
            content.exercises.forEachIndexed { idx, ex ->
                val sol = if (ex.finalAnswer.isNotBlank() || ex.stepByStepSolution.isNotBlank()) {
                    "\nResolução: ${ex.stepByStepSolution}\nResposta final: ${ex.finalAnswer}"
                } else ""
                drawBoxedParagraph(
                    header = "Exercício ${idx + 1} (${ex.difficultyLabel})",
                    body = "${ex.question}$sol",
                    bgColor = colors.cardBg,
                    borderColor = colors.primary
                )
            }
        }

        // --- GLOSSARY ---
        if (content.glossary.isNotEmpty()) {
            ensureSpace(80f)
            drawWrappedText("Glossário", titlePaint, spacingAfter = 6f)
            content.glossary.forEach { g ->
                drawWrappedText("${g.term}: ${g.definition}", bodyPaint, indent = 4f, spacingAfter = 4f)
            }
            y += 6f
        }

        // --- CONCLUSION & REFERENCES ---
        if (content.conclusionTakeaways.isNotEmpty()) {
            ensureSpace(80f)
            drawWrappedText("Conclusão e Pontos-Chave", titlePaint, spacingAfter = 6f)
            content.conclusionTakeaways.forEach { t ->
                drawWrappedText("✓ $t", bodyPaint, indent = 6f, spacingAfter = 4f)
            }
            if (content.nextStudySteps.isNotEmpty()) {
                drawWrappedText("Próximos Passos Recomendados", h3Paint, spacingAfter = 3f)
                content.nextStudySteps.forEach { step ->
                    drawWrappedText("→ $step", bodyPaint, indent = 8f, spacingAfter = 3f)
                }
            }
            y += 6f
        }

        if (content.references.isNotEmpty()) {
            ensureSpace(60f)
            drawWrappedText("Referências", h2Paint, spacingAfter = 4f)
            content.references.forEach { r ->
                drawWrappedText("• ${r.title} — ${r.detail}", mutedPaint, indent = 6f, spacingAfter = 3f)
            }
        }

        finishCurrentPage()
        return RenderMetrics(totalPages = pageNumber, chapterPages = chapterPages)
    }

    suspend fun exportComparisonToPdf(
        comparisonId: String,
        comparison: VideoComparisonContent,
        videoTitles: List<String>
    ): ExportedPdfResult = withContext(Dispatchers.IO) {
        val pdf = PdfDocument()
        val colors = styleColors(VisualStyle.MODERNO)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.primary
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val h2Paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.accent
            textSize = 14f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colors.textPrimary
            textSize = 10.5f
            typeface = Typeface.SANS_SERIF
        }

        var pageNum = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = MARGIN_TOP

        fun finishPage() {
            page?.let { p ->
                val fp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.textMuted; textSize = 8.5f }
                canvas?.drawText("VideoMind IA · Comparação de Vídeos · Pág. $pageNum", MARGIN_H, A4_HEIGHT - 22f, fp)
                pdf.finishPage(p)
            }
            page = null
            canvas = null
        }

        fun nextPage() {
            finishPage()
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
            canvas = page?.canvas
            y = MARGIN_TOP
        }

        fun drawText(txt: String, paint: TextPaint, spacing: Float = 6f) {
            if (txt.isBlank()) return
            val layout = StaticLayout.Builder.obtain(txt, 0, txt.length, paint, CONTENT_WIDTH)
                .setLineSpacing(2f, 1.15f).build()
            if (y + layout.height > A4_HEIGHT - MARGIN_BOTTOM) {
                nextPage()
            }
            canvas?.save()
            canvas?.translate(MARGIN_H, y)
            layout.draw(canvas)
            canvas?.restore()
            y += layout.height + spacing
        }

        nextPage()
        drawText("VideoMind IA — Relatório Comparativo de Vídeos", h2Paint, 4f)
        drawText(comparison.overallTitle, titlePaint, 8f)
        drawText(comparison.executiveVerdict, bodyPaint, 10f)

        drawText("Vídeos Analisados", h2Paint, 4f)
        comparison.individualSummaries.forEachIndexed { idx, s ->
            drawText("${idx + 1}. ${s.title} (${s.channel})\nFoco: ${s.mainFocus} | Estilo: ${s.approachStyle}", bodyPaint, 6f)
        }

        drawText("Assuntos Comuns", h2Paint, 4f)
        comparison.commonTopics.forEach { drawText("• $it", bodyPaint, 3f) }

        drawText("Principais Diferenças", h2Paint, 4f)
        comparison.keyDifferences.forEach { drawText("• $it", bodyPaint, 3f) }

        drawText("Comparação de Explicações", h2Paint, 4f)
        drawText(comparison.explanationComparison, bodyPaint, 8f)

        drawText("Informações Complementares", h2Paint, 4f)
        comparison.complementaryInsights.forEach { drawText("• $it", bodyPaint, 3f) }

        drawText("Tabela Comparativa", h2Paint, 6f)
        comparison.comparisonTable.forEach { row ->
            val valuesJoined = row.perVideoValues.mapIndexed { i, v ->
                val label = videoTitles.getOrNull(i)?.take(24) ?: "Vídeo ${i + 1}"
                "$label: $v"
            }.joinToString("\n")
            drawText("${row.aspect}\n$valuesJoined", bodyPaint, 6f)
        }

        finishPage()
        val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, "VideoMind_Comparacao_$comparisonId.pdf")
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        ExportedPdfResult(outFile, pageNum)
    }
}
