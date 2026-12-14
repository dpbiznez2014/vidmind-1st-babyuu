package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FirestoreStudyDocument
import com.example.domain.QuizEvaluationResult
import com.example.domain.QuizQuestionItem
import com.example.domain.QuizQuestionType
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ErrorRed
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.WorkUiState

@Composable
fun QuizScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    selectedDocId: String?,
    quizQuestionsState: WorkUiState<List<QuizQuestionItem>>,
    evaluations: List<QuizEvaluationResult>,
    isGrading: Boolean,
    onGenerateQuiz: (FirestoreStudyDocument) -> Unit,
    onSubmitAnswers: (FirestoreStudyDocument, Map<String, String>) -> Unit,
    onReviewInTutor: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var chosenDocId by remember(selectedDocId, documents) {
        mutableStateOf(selectedDocId ?: documents.firstOrNull()?.id)
    }
    val activeDoc = documents.firstOrNull { it.id == chosenDocId } ?: documents.firstOrNull()
    val userAnswers = remember(quizQuestionsState) { mutableStateMapOf<String, String>() }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Testes e Avaliações",
                isOnline = isOnline,
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OfflineNoticeBanner(isOnline = isOnline)

                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Selecionar Matéria para Avaliação", style = MaterialTheme.typography.titleMedium)
                            if (documents.isEmpty()) {
                                Text("Gera primeiro um resumo de vídeo para criar testes automáticos.", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    documents.forEach { d ->
                                        FilterChip(
                                            selected = activeDoc?.id == d.id,
                                            onClick = { chosenDocId = d.id },
                                            label = { Text(d.title.take(26)) }
                                        )
                                    }
                                }
                                Button(
                                    onClick = { activeDoc?.let(onGenerateQuiz) },
                                    enabled = isOnline && activeDoc != null && quizQuestionsState !is WorkUiState.Loading,
                                    modifier = Modifier.fillMaxWidth().height(50.dp).testTag("generate_quiz_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gerar Teste Completo (5 formatos)")
                                }
                            }
                        }
                    }

                    when (quizQuestionsState) {
                        is WorkUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(quizQuestionsState.statusMessage, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is WorkUiState.Error -> {
                            Text(quizQuestionsState.message, color = MaterialTheme.colorScheme.error)
                        }
                        is WorkUiState.Success -> {
                            val questions = quizQuestionsState.data

                            if (evaluations.isNotEmpty()) {
                                val correct = evaluations.count { it.isCorrect }
                                val percent = (correct * 100) / questions.size.coerceAtLeast(1)
                                val weakTopics = questions.zip(evaluations)
                                    .filter { !it.second.isCorrect }
                                    .map { it.first.topic }
                                    .distinct()

                                Card(
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = ElectricBlue.copy(alpha = 0.09f))
                                ) {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("Resultado da Avaliação", style = MaterialTheme.typography.titleLarge, color = ElectricBlue)
                                        Text(
                                            text = "Nota: $correct / ${questions.size}  ($percent%)",
                                            style = MaterialTheme.typography.headlineMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text("Certas: $correct · Erradas: ${questions.size - correct}", style = MaterialTheme.typography.bodyMedium)
                                        if (weakTopics.isNotEmpty()) {
                                            Text("Assuntos que precisam de revisão:", style = MaterialTheme.typography.titleSmall, color = SubtleViolet)
                                            weakTopics.forEach { t -> Text("• $t", style = MaterialTheme.typography.bodySmall) }
                                            activeDoc?.let { doc ->
                                                OutlinedButton(onClick = { onReviewInTutor(doc.id) }) {
                                                    Text("Rever estes assuntos com o Professor IA")
                                                }
                                            }
                                        } else {
                                            Text("Excelente domínio! Sem lacunas detetadas.", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                                        }
                                    }
                                }
                            }

                            questions.forEachIndexed { idx, q ->
                                val eval = evaluations.firstOrNull { it.questionId == q.id }
                                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text("Questão ${idx + 1} · ${q.type.labelPt}", style = MaterialTheme.typography.labelSmall, color = SubtleViolet)
                                            Text(q.topic, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Text(q.prompt, style = MaterialTheme.typography.titleSmall)

                                        when (q.type) {
                                            QuizQuestionType.MULTIPLE_CHOICE, QuizQuestionType.TRUE_FALSE -> {
                                                val opts = q.options.ifEmpty {
                                                    if (q.type == QuizQuestionType.TRUE_FALSE) listOf("Verdadeiro", "Falso") else emptyList()
                                                }
                                                opts.forEach { opt ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable(enabled = eval == null) { userAnswers[q.id] = opt },
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        RadioButton(
                                                            selected = userAnswers[q.id] == opt,
                                                            onClick = { if (eval == null) userAnswers[q.id] = opt }
                                                        )
                                                        Text(opt, style = MaterialTheme.typography.bodyMedium)
                                                    }
                                                }
                                            }
                                            QuizQuestionType.FILL_BLANK, QuizQuestionType.OPEN_ENDED, QuizQuestionType.MATH_PROBLEM -> {
                                                OutlinedTextField(
                                                    value = userAnswers[q.id].orEmpty(),
                                                    onValueChange = { if (eval == null) userAnswers[q.id] = it },
                                                    label = { Text("A tua resposta") },
                                                    minLines = if (q.type == QuizQuestionType.FILL_BLANK) 1 else 3,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                        }

                                        if (eval != null) {
                                            Surface(
                                                color = if (eval.isCorrect) SuccessGreen.copy(alpha = 0.12f) else ErrorRed.copy(alpha = 0.12f),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Icon(
                                                        imageVector = if (eval.isCorrect) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                                                        contentDescription = null,
                                                        tint = if (eval.isCorrect) SuccessGreen else ErrorRed
                                                    )
                                                    Text(eval.feedback, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (evaluations.isEmpty() && activeDoc != null) {
                                Button(
                                    onClick = { onSubmitAnswers(activeDoc, userAnswers.toMap()) },
                                    enabled = !isGrading,
                                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("submit_quiz_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SubtleViolet)
                                ) {
                                    if (isGrading) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("A corrigir com IA...")
                                    } else {
                                        Icon(Icons.Rounded.Quiz, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Corrigir Teste")
                                    }
                                }
                            }
                        }
                        WorkUiState.Idle -> {}
                    }
                }
            }
        }
    }
}
