package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.FirestoreFlashcard
import com.example.domain.FirestoreQuizAttempt
import com.example.domain.FirestoreStudyDocument
import com.example.ui.components.ConnectivityPill
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindBrandLogo
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.LibraryUiState

data class DashboardModuleAction(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tint: Color,
    val testTag: String,
    val onClick: () -> Unit
)

@Composable
fun DashboardScreen(
    userName: String,
    isOnline: Boolean,
    themeMode: ThemeMode,
    documentsState: LibraryUiState<List<FirestoreStudyDocument>>,
    flashcardsState: LibraryUiState<List<FirestoreFlashcard>>,
    quizAttemptsState: LibraryUiState<List<FirestoreQuizAttempt>>,
    offlineDocsCount: Int,
    exportedFilesCount: Int,
    onToggleTheme: () -> Unit,
    onSignOut: () -> Unit,
    onStartYoutubeToPdf: (String) -> Unit,
    onOpenDocument: (FirestoreStudyDocument) -> Unit,
    onNavigateAudio: () -> Unit,
    onNavigateTutor: () -> Unit,
    onNavigateFlashcards: () -> Unit,
    onNavigateQuiz: () -> Unit,
    onNavigateCompare: () -> Unit,
    onNavigateFormulas: () -> Unit,
    onNavigatePowerPoint: () -> Unit,
    onNavigateLibrary: () -> Unit
) {
    var quickUrl by remember { mutableStateOf("") }

    val docs = (documentsState as? LibraryUiState.Success)?.data ?: emptyList()
    val cards = (flashcardsState as? LibraryUiState.Success)?.data ?: emptyList()
    val quizzes = (quizAttemptsState as? LibraryUiState.Success)?.data ?: emptyList()

    val masteredCount = cards.count { it.mastered }
    val masteryRatio = if (cards.isEmpty()) 0f else masteredCount.toFloat() / cards.size.toFloat()
    val avgQuizPercent = if (quizzes.isEmpty()) 0 else quizzes.map { it.scorePercent.toInt() }.average().toInt()

    val modules = remember(onStartYoutubeToPdf, onNavigateAudio, onNavigateTutor, onNavigateFlashcards, onNavigateQuiz, onNavigateCompare, onNavigateFormulas, onNavigatePowerPoint, onNavigateLibrary) {
        listOf(
            DashboardModuleAction("yt", "Resumir vídeo", "YouTube para PDF A4", Icons.Rounded.PictureAsPdf, ElectricBlue, "btn_resumir_video") {
                onStartYoutubeToPdf("")
            },
            DashboardModuleAction("aud", "PDF para áudio", "Voz natural & MP3/WAV", Icons.Rounded.GraphicEq, Color(0xFF0284C7), "btn_pdf_audio", onNavigateAudio),
            DashboardModuleAction("tut", "Professor virtual", "Chat citado por página", Icons.Rounded.Psychology, SubtleViolet, "btn_professor_virtual", onNavigateTutor),
            DashboardModuleAction("fc", "Criar flashcards", "Repetição espaçada", Icons.Rounded.Style, Color(0xFF059669), "btn_criar_flashcards", onNavigateFlashcards),
            DashboardModuleAction("qz", "Fazer teste", "5 tipos de questões", Icons.Rounded.Quiz, Color(0xFFD97706), "btn_fazer_teste", onNavigateQuiz),
            DashboardModuleAction("cmp", "Comparar vídeos", "Tabela & PDF conjunto", Icons.Rounded.CompareArrows, Color(0xFF2563EB), "btn_comparar_videos", onNavigateCompare),
            DashboardModuleAction("frm", "Reconhecer fórmulas", "LaTeX, variáveis & passos", Icons.Rounded.Functions, Color(0xFF7C3AED), "btn_reconhecer_formulas", onNavigateFormulas),
            DashboardModuleAction("ppt", "Criar PowerPoint", "Exportar slides .PPTX", Icons.Rounded.Slideshow, Color(0xFFDC2626), "btn_criar_powerpoint", onNavigatePowerPoint),
            DashboardModuleAction("lib", "Minha biblioteca", "Guardados & Modo Offline", Icons.Rounded.FolderSpecial, Color(0xFF0F766E), "btn_minha_biblioteca", onNavigateLibrary)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 92.dp)
    ) {
        // Branded Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(DeepNavy, Color(0xFF142D6B))
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 18.dp)
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .align(Alignment.Center)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VideoMindBrandLogo(onDark = true, large = false)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ConnectivityPill(isOnline = isOnline)
                            IconButton(
                                onClick = onToggleTheme,
                                modifier = Modifier.testTag("theme_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (themeMode == ThemeMode.DARK) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                    contentDescription = "Alternar tema claro ou escuro",
                                    tint = Color.White
                                )
                            }
                            IconButton(
                                onClick = onSignOut,
                                modifier = Modifier.testTag("sign_out_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                                    contentDescription = "Terminar sessão",
                                    tint = Color.White
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Olá, ${userName.substringBefore(" ").ifBlank { "Estudante" }}",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Aprende mais. Compreende melhor. Em menos tempo.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFBFDBFE)
                            )
                        }
                        Image(
                            painter = painterResource(id = R.drawable.img_hero_learning),
                            contentDescription = "Ilustração VideoMind IA",
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                    }

                    // Quick YouTube Link Action Bar
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = quickUrl,
                                onValueChange = { quickUrl = it },
                                placeholder = {
                                    Text(
                                        "Cola aqui o link do YouTube (ex.: https://youtu.be/...)",
                                        color = Color(0xFFCBD5E1),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.OndemandVideo, contentDescription = null, tint = Color(0xFF93C5FD))
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dashboard_youtube_url_input"),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF60A5FA),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.3f),
                                    cursorColor = Color.White
                                )
                            )
                            Button(
                                onClick = { onStartYoutubeToPdf(quickUrl) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_generate_material_button"),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricBlue,
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gerar material de estudo")
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 840.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OfflineNoticeBanner(isOnline = isOnline)

                    // Study Progress Summary Cards
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatTile(
                            label = "Vídeos analisados",
                            value = "${docs.size}",
                            sub = "$offlineDocsCount offline",
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Progresso estudo",
                            value = "${(masteryRatio * 100).toInt()}%",
                            sub = "$masteredCount/${cards.size} cartões",
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Média testes",
                            value = if (quizzes.isEmpty()) "—" else "$avgQuizPercent%",
                            sub = "$exportedFilesCount ficheiros",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (cards.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Domínio dos Flashcards", style = MaterialTheme.typography.labelMedium)
                                Text("${(masteryRatio * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricBlue)
                            }
                            LinearProgressIndicator(
                                progress = { masteryRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                                color = ElectricBlue,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        }
                    }

                    // 9 Core Tools Grid
                    Text(
                        text = "Ferramentas Inteligentes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val columns = if (maxWidth > 600.dp) 3 else 2
                        val rows = modules.chunked(columns)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            rows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowItems.forEach { mod ->
                                        ModuleTileCard(
                                            action = mod,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    repeat(columns - rowItems.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }

                    // Recent Documents Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Documentos Recentes",
                            style = MaterialTheme.typography.titleLarge
                        )
                        if (docs.isNotEmpty()) {
                            Text(
                                text = "Ver todos (${docs.size})",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricBlue,
                                modifier = Modifier
                                    .clickable(onClick = onNavigateLibrary)
                                    .padding(4.dp)
                            )
                        }
                    }
                }
            }
        }

        if (docs.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Description,
                                contentDescription = null,
                                tint = ElectricBlue,
                                modifier = Modifier.size(36.dp)
                            )
                            Text("Ainda não há documentos gerados", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Cola um link do YouTube acima para criar a tua primeira apostila PDF ilustrada.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(docs.take(4), key = { it.id }) { doc ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth()
                            .clickable { onOpenDocument(doc) }
                            .testTag("recent_doc_card_${doc.id}"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = ElectricBlue.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = ElectricBlue)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = doc.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${doc.channelName} · ${doc.durationLabel} · ${doc.language}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (doc.offlineDownloaded) {
                                Icon(
                                    imageVector = Icons.Rounded.OfflinePin,
                                    contentDescription = "Disponível offline",
                                    tint = SuccessGreen,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Learning History (Recent Quiz Attempts)
        if (quizzes.isNotEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 840.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Histórico de Aprendizagem", style = MaterialTheme.typography.titleLarge)
                        quizzes.take(3).forEach { q ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(q.documentTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${q.correctCount}/${q.totalQuestions} corretas" +
                                                if (q.weakTopics.isNotEmpty()) " · Rever: ${q.weakTopics.joinToString(", ")}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        color = if (q.scorePercent >= 70) SuccessGreen.copy(alpha = 0.14f) else ElectricBlue.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = "${q.scorePercent}%",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (q.scorePercent >= 70) SuccessGreen else ElectricBlue,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Text(value, style = MaterialTheme.typography.headlineMedium, color = ElectricBlue)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

@Composable
private fun ModuleTileCard(
    action: DashboardModuleAction,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(108.dp)
            .clickable(onClick = action.onClick)
            .testTag(action.testTag),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(action.tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.title,
                    tint = action.tint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = action.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = action.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
