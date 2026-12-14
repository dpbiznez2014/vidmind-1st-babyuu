package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.VideoComparisonContent
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.components.openExportedFile
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.viewmodel.WorkUiState
import java.io.File

@Composable
fun CompareVideosScreen(
    isOnline: Boolean,
    comparisonState: WorkUiState<Pair<VideoComparisonContent, File?>>,
    onCompareVideos: (List<String>, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    val urls = remember { mutableStateListOf("", "") }
    var language by remember { mutableStateOf("Português") }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Comparação de Vídeos",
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
                            Text("Insere 2 ou mais links do YouTube", style = MaterialTheme.typography.titleMedium)
                            urls.forEachIndexed { idx, value ->
                                OutlinedTextField(
                                    value = value,
                                    onValueChange = { urls[idx] = it },
                                    label = { Text("Vídeo ${idx + 1}") },
                                    placeholder = { Text("https://www.youtube.com/watch?v=...") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("compare_url_input_$idx"),
                                    shape = RoundedCornerShape(14.dp)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (urls.size < 5) {
                                    OutlinedButton(onClick = { urls.add("") }, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Adicionar vídeo")
                                    }
                                }
                                Button(
                                    onClick = { onCompareVideos(urls.toList(), language) },
                                    enabled = isOnline && comparisonState !is WorkUiState.Loading,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("run_compare_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                                ) {
                                    Icon(Icons.Rounded.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Comparar com IA")
                                }
                            }
                        }
                    }

                    when (comparisonState) {
                        is WorkUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(comparisonState.statusMessage)
                            }
                        }
                        is WorkUiState.Error -> {
                            Text(comparisonState.message, color = MaterialTheme.colorScheme.error)
                        }
                        is WorkUiState.Success -> {
                            val (report, pdfFile) = comparisonState.data
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(report.overallTitle, style = MaterialTheme.typography.titleLarge, color = ElectricBlue)
                                    Text(report.executiveVerdict, style = MaterialTheme.typography.bodyMedium)

                                    if (pdfFile != null) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { openExportedFile(context, pdfFile, "application/pdf") }) {
                                                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Abrir PDF Conjunto")
                                            }
                                            OutlinedButton(onClick = { shareExportedFile(context, pdfFile, "application/pdf") }) {
                                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Partilhar")
                                            }
                                        }
                                    }
                                }
                            }

                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Análise Individual", style = MaterialTheme.typography.titleMedium)
                                    report.individualSummaries.forEachIndexed { idx, s ->
                                        Surface(color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(10.dp)) {
                                                Text("${idx + 1}. ${s.title}", style = MaterialTheme.typography.titleSmall)
                                                Text("${s.channel} · Estilo: ${s.approachStyle}", style = MaterialTheme.typography.labelSmall, color = SubtleViolet)
                                                Text(s.mainFocus, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }

                                    Text("Assuntos Comuns", style = MaterialTheme.typography.titleMedium)
                                    report.commonTopics.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                                    Text("Diferenças Principais", style = MaterialTheme.typography.titleMedium)
                                    report.keyDifferences.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }

                                    Text("Comparação das Explicações", style = MaterialTheme.typography.titleMedium)
                                    Text(report.explanationComparison, style = MaterialTheme.typography.bodySmall)

                                    Text("Informações Complementares", style = MaterialTheme.typography.titleMedium)
                                    report.complementaryInsights.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                                }
                            }

                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Tabela Comparativa", style = MaterialTheme.typography.titleMedium)
                                    report.comparisonTable.forEach { row ->
                                        Surface(
                                            color = ElectricBlue.copy(alpha = 0.07f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(row.aspect, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                row.perVideoValues.forEachIndexed { idx, v ->
                                                    Text("Vídeo ${idx + 1}: $v", style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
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
