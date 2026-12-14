package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.FirestoreFlashcard
import com.example.domain.FirestoreStudyDocument
import com.example.domain.FlashcardDifficulty
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber

@Composable
fun FlashcardsScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    flashcards: List<FirestoreFlashcard>,
    selectedDocId: String?,
    isGenerating: Boolean,
    actionMessage: String?,
    onClearMessage: () -> Unit,
    onGenerateForDoc: (FirestoreStudyDocument) -> Unit,
    onCreateManual: (String, String, String, String, String, FlashcardDifficulty) -> Unit,
    onReviewCard: (FirestoreFlashcard, Int, Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var filterMode by remember { mutableStateOf("DUE") } // DUE, ALL, MASTERED
    var currentIndex by remember { mutableIntStateOf(0) }
    var flipped by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }

    var manualFront by remember { mutableStateOf("") }
    var manualBack by remember { mutableStateOf("") }
    var manualExtra by remember { mutableStateOf("") }
    var manualDifficulty by remember { mutableStateOf(FlashcardDifficulty.MEDIO) }

    val activeDoc = remember(documents, selectedDocId) {
        documents.firstOrNull { it.id == selectedDocId } ?: documents.firstOrNull()
    }

    val filteredCards = remember(flashcards, filterMode) {
        val now = System.currentTimeMillis()
        when (filterMode) {
            "DUE" -> flashcards.filter { !it.mastered && it.nextReviewEpochMs <= now + 60_000L }
                .ifEmpty { flashcards.filter { !it.mastered } }
            "MASTERED" -> flashcards.filter { it.mastered }
            else -> flashcards
        }
    }

    val safeIndex = currentIndex.coerceIn(0, (filteredCards.size - 1).coerceAtLeast(0))
    val currentCard = filteredCards.getOrNull(safeIndex)

    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "flashcard_flip"
    )

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Flashcards Inteligentes",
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

                    // Creation Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { activeDoc?.let(onGenerateForDoc) },
                            enabled = isOnline && activeDoc != null && !isGenerating,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("auto_generate_flashcards_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                        ) {
                            if (isGenerating) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("A gerar...")
                            } else {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Gerar da Apostila")
                            }
                        }
                        OutlinedButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("create_manual_flashcard_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Criar Manual")
                        }
                    }

                    if (actionMessage != null) {
                        Surface(
                            color = ElectricBlue.copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().clickable { onClearMessage() }
                        ) {
                            Text(actionMessage, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
                        }
                    }

                    // Filter Strip
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filterMode == "DUE",
                            onClick = { filterMode = "DUE"; currentIndex = 0; flipped = false },
                            label = { Text("Revisão Espaçada (${flashcards.count { !it.mastered }})") }
                        )
                        FilterChip(
                            selected = filterMode == "ALL",
                            onClick = { filterMode = "ALL"; currentIndex = 0; flipped = false },
                            label = { Text("Todos (${flashcards.size})") }
                        )
                        FilterChip(
                            selected = filterMode == "MASTERED",
                            onClick = { filterMode = "MASTERED"; currentIndex = 0; flipped = false },
                            label = { Text("Dominados (${flashcards.count { it.mastered }})") }
                        )
                    }

                    if (currentCard == null) {
                        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.Style, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(40.dp))
                                Text("Sem cartões nesta vista", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Gera flashcards automaticamente a partir de uma apostila ou cria um cartão manual.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Cartão ${safeIndex + 1} de ${filteredCards.size} · ${currentCard.documentTitle}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Interactive Flip Card
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(270.dp)
                                .graphicsLayer {
                                    rotationY = rotation
                                    cameraDistance = 12f * density
                                }
                                .clickable { flipped = !flipped }
                                .testTag("flashcard_flip_card"),
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (rotation <= 90f) MaterialTheme.colorScheme.surface else ElectricBlue.copy(alpha = 0.08f)
                            )
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(22.dp)
                                    .graphicsLayer {
                                        if (rotation > 90f) rotationY = 180f
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                if (rotation <= 90f) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(color = SubtleViolet.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                                                Text(
                                                    text = FlashcardDifficulty.fromRaw(currentCard.difficulty).labelPt,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SubtleViolet,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (currentCard.mastered) {
                                                Icon(Icons.Rounded.CheckCircle, contentDescription = "Dominado", tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                        Text(
                                            text = currentCard.front,
                                            style = MaterialTheme.typography.titleLarge,
                                            textAlign = TextAlign.Center
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.Flip, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(16.dp))
                                            Text("Toca para ver a resposta", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                        }
                                    }
                                } else {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text("RESPOSTA", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                                        Text(
                                            text = currentCard.back,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = TextAlign.Center
                                        )
                                        if (currentCard.extraExplanation.isNotBlank()) {
                                            Text(
                                                text = currentCard.extraExplanation,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Spaced Repetition Rating Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onReviewCard(currentCard, 1, false)
                                    flipped = false
                                    currentIndex = (safeIndex + 1) % filteredCards.size.coerceAtLeast(1)
                                },
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text("Difícil", color = WarningAmber)
                            }
                            Button(
                                onClick = {
                                    onReviewCard(currentCard, 3, false)
                                    flipped = false
                                    currentIndex = (safeIndex + 1) % filteredCards.size.coerceAtLeast(1)
                                },
                                modifier = Modifier.weight(1f).height(48.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                            ) {
                                Text("Bom (${currentCard.intervalDays}d)")
                            }
                            Button(
                                onClick = {
                                    onReviewCard(currentCard, 5, true)
                                    flipped = false
                                    currentIndex = (safeIndex + 1) % filteredCards.size.coerceAtLeast(1)
                                },
                                modifier = Modifier.weight(1f).height(48.dp).testTag("master_flashcard_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen)
                            ) {
                                Text("Domino!")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Novo Flashcard Manual") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = manualFront,
                        onValueChange = { manualFront = it },
                        label = { Text("Pergunta (Frente)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualBack,
                        onValueChange = { manualBack = it },
                        label = { Text("Resposta (Verso)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = manualExtra,
                        onValueChange = { manualExtra = it },
                        label = { Text("Explicação adicional (opcional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FlashcardDifficulty.entries.forEach { d ->
                            FilterChip(
                                selected = manualDifficulty == d,
                                onClick = { manualDifficulty = d },
                                label = { Text(d.labelPt) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateManual(
                        activeDoc?.id ?: "",
                        activeDoc?.title ?: "Cartão Manual",
                        manualFront,
                        manualBack,
                        manualExtra,
                        manualDifficulty
                    )
                    manualFront = ""
                    manualBack = ""
                    manualExtra = ""
                    showCreateDialog = false
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancelar") }
            }
        )
    }
}
