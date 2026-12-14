package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.FirestoreStudyDocument
import com.example.domain.FirestoreTutorMessage
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet

@Composable
fun TutorChatScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    selectedDocId: String?,
    messages: List<FirestoreTutorMessage>,
    streamingReply: String?,
    tutorError: String?,
    onSelectDocument: (String) -> Unit,
    onSendPrompt: (FirestoreStudyDocument, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val activeDoc = remember(documents, selectedDocId) {
        documents.firstOrNull { it.id == selectedDocId } ?: documents.firstOrNull()
    }
    var inputText by remember { mutableStateOf("") }

    LaunchedEffect(activeDoc?.id) {
        activeDoc?.let { onSelectDocument(it.id) }
    }

    val quickPrompts = listOf(
        "Explica este documento de forma mais simples",
        "Dá-me um exemplo prático do tema principal",
        "Explica as fórmulas passo a passo",
        "Cria 3 exercícios adicionais com solução",
        "O que aborda a página 3 / Capítulo 1?"
    )

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Professor Virtual IA",
                isOnline = isOnline,
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OfflineNoticeBanner(isOnline = isOnline)

                if (documents.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Psychology, contentDescription = null, tint = SubtleViolet, modifier = Modifier.size(40.dp))
                            Text("Gera primeiro uma apostila de um vídeo", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "O Professor Virtual analisa o conteúdo do documento gerado e responde citando secções e páginas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    // Document Selector Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        documents.forEach { doc ->
                            FilterChip(
                                selected = activeDoc?.id == doc.id,
                                onClick = { onSelectDocument(doc.id) },
                                label = { Text(doc.title.take(26)) }
                            )
                        }
                    }

                    // Quick Action Prompts
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPrompts.forEach { qp ->
                            AssistChip(
                                onClick = {
                                    if (activeDoc != null && isOnline && streamingReply == null) {
                                        onSendPrompt(activeDoc, qp)
                                    }
                                },
                                label = { Text(qp, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    // Chat Messages
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (messages.isEmpty() && streamingReply == null) {
                            item {
                                Surface(
                                    color = SubtleViolet.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(16.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "Olá! Conheço toda a apostila \"${activeDoc?.title}\". Podes pedir resumos simples, exemplos práticos, explicação de fórmulas, exercícios extras ou perguntar sobre uma página específica.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            }
                        }

                        items(messages, key = { it.id }) { msg ->
                            val isUser = msg.role == "USER"
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = if (isUser) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isUser) ElectricBlue else MaterialTheme.colorScheme.surface
                                    ),
                                    modifier = Modifier.widthIn(max = 520.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (!isUser && msg.citedSection.isNotBlank()) {
                                            Surface(
                                                color = SubtleViolet.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = "Ref.: ${msg.citedSection}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SubtleViolet,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        if (streamingReply != null) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Text(
                                        text = streamingReply.ifBlank { "A pensar com base no documento..." },
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (tutorError != null) {
                        Text(tutorError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }

                    // Input Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            placeholder = { Text("Pergunta ao Professor Virtual...") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tutor_input_field"),
                            shape = RoundedCornerShape(16.dp),
                            maxLines = 3
                        )
                        IconButton(
                            onClick = {
                                val doc = activeDoc ?: return@IconButton
                                val txt = inputText.trim()
                                if (txt.isNotBlank()) {
                                    inputText = ""
                                    onSendPrompt(doc, txt)
                                }
                            },
                            enabled = activeDoc != null && isOnline && streamingReply == null && inputText.isNotBlank(),
                            modifier = Modifier
                                .size(50.dp)
                                .testTag("tutor_send_button"),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = ElectricBlue,
                                contentColor = Color.White
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar pergunta")
                        }
                    }
                }
            }
        }
    }
}
