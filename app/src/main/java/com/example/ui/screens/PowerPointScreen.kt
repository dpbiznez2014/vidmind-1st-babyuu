package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DifficultyLevel
import com.example.domain.FirestoreStudyDocument
import com.example.domain.PresentationSlide
import com.example.domain.StudyDocumentContent
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.components.openExportedFile
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.viewmodel.WorkUiState
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PowerPointScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    selectedDocId: String?,
    presentationState: WorkUiState<Pair<List<PresentationSlide>, File>>,
    onGenerateSlides: (String, String, Int, String, String, DifficultyLevel) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var chosenDocId by remember(selectedDocId, documents) {
        mutableStateOf(selectedDocId ?: documents.firstOrNull()?.id)
    }
    val activeDoc = documents.firstOrNull { it.id == chosenDocId }
    var customTopic by remember { mutableStateOf("") }
    var slideCount by remember { mutableIntStateOf(8) }
    var themeName by remember { mutableStateOf("Azul Executivo") }
    var language by remember { mutableStateOf("Português") }
    var difficulty by remember { mutableStateOf(DifficultyLevel.INTERMEDIO) }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Criar PowerPoint (.PPTX)",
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
                            Text("Fonte da Apresentação", style = MaterialTheme.typography.titleMedium)
                            if (documents.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    documents.forEach { d ->
                                        FilterChip(
                                            selected = chosenDocId == d.id,
                                            onClick = { chosenDocId = d.id },
                                            label = { Text(d.title.take(24)) }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = customTopic,
                                onValueChange = { customTopic = it },
                                label = { Text("Notas ou tema adicional (opcional)") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text("Número de slides: $slideCount", style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = slideCount.toFloat(),
                                onValueChange = { slideCount = it.toInt() },
                                valueRange = 5f..15f,
                                steps = 9
                            )

                            Text("Tema Visual", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Azul Executivo", "Académico Clássico", "Dark Tech").forEach { th ->
                                    FilterChip(
                                        selected = themeName == th,
                                        onClick = { themeName = th },
                                        label = { Text(th) }
                                    )
                                }
                            }

                            Text("Idioma e Dificuldade", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Português", "Inglês", "Francês", "Espanhol").forEach { lang ->
                                    FilterChip(selected = language == lang, onClick = { language = lang }, label = { Text(lang) })
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DifficultyLevel.entries.forEach { lvl ->
                                    FilterChip(selected = difficulty == lvl, onClick = { difficulty = lvl }, label = { Text(lvl.labelPt) })
                                }
                            }

                            Button(
                                onClick = {
                                    val title = activeDoc?.title ?: customTopic.take(40).ifBlank { "Apresentação VideoMind IA" }
                                    val baseText = activeDoc?.let {
                                        StudyDocumentContent.fromJsonString(it.contentJson).toPlainStudyText()
                                    }.orEmpty() + "\n" + customTopic
                                    onGenerateSlides(title, baseText.trim(), slideCount, themeName, language, difficulty)
                                },
                                enabled = isOnline && presentationState !is WorkUiState.Loading,
                                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("generate_pptx_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                            ) {
                                Icon(Icons.Rounded.Slideshow, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gerar Apresentação PPTX")
                            }
                        }
                    }

                    when (presentationState) {
                        is WorkUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(presentationState.statusMessage)
                            }
                        }
                        is WorkUiState.Error -> {
                            Text(presentationState.message, color = MaterialTheme.colorScheme.error)
                        }
                        is WorkUiState.Success -> {
                            val (slides, pptxFile) = presentationState.data
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        openExportedFile(
                                            context,
                                            pptxFile,
                                            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                        )
                                    },
                                    modifier = Modifier.weight(1f).testTag("open_pptx_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SubtleViolet)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Abrir .PPTX")
                                }
                                OutlinedButton(
                                    onClick = {
                                        shareExportedFile(
                                            context,
                                            pptxFile,
                                            "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Descarregar / Partilhar")
                                }
                            }

                            slides.forEach { slide ->
                                val isDarkSlide = themeName.contains("Dark")
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isDarkSlide) DeepNavy else MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "SLIDE ${slide.slideNumber} · ${slide.sectionType.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isDarkSlide) Color(0xFF93C5FD) else ElectricBlue
                                        )
                                        Text(
                                            text = slide.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isDarkSlide) Color.White else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (slide.subtitle.isNotBlank()) {
                                            Text(
                                                text = slide.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isDarkSlide) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        slide.bulletPoints.forEach { b ->
                                            Text(
                                                text = "• $b",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isDarkSlide) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                        if (slide.formulaOrHighlight.isNotBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .background(ElectricBlue.copy(alpha = 0.12f), RoundedCornerShape(8.dp))
                                                    .padding(8.dp)
                                            ) {
                                                Text(
                                                    text = "Destaque/Fórmula: ${slide.formulaOrHighlight}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (isDarkSlide) Color.White else ElectricBlue
                                                )
                                            }
                                        }
                                        if (slide.diagramSuggestion.isNotBlank()) {
                                            Text(
                                                text = "Diagrama: ${slide.diagramSuggestion}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SubtleViolet
                                            )
                                        }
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
