package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineExportedFileEntity
import com.example.domain.FirestoreComparison
import com.example.domain.FirestorePresentation
import com.example.domain.FirestoreStudyDocument
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.components.openExportedFile
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import java.io.File

@Composable
fun LibraryScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    presentations: List<FirestorePresentation>,
    comparisons: List<FirestoreComparison>,
    exportedFiles: List<OfflineExportedFileEntity>,
    onOpenDocument: (FirestoreStudyDocument) -> Unit,
    onToggleOffline: (FirestoreStudyDocument) -> Unit,
    onDeleteDocument: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Apostilas (${documents.size})", "Ficheiros (${exportedFiles.size})", "Slides & Comp.")

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Minha Biblioteca",
                isOnline = isOnline,
                onBack = onBack
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(modifier = Modifier.widthIn(max = 840.dp).fillMaxSize()) {
                OfflineNoticeBanner(isOnline = isOnline, modifier = Modifier.padding(12.dp))

                TabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (selectedTab) {
                        0 -> {
                            if (documents.isEmpty()) {
                                item {
                                    EmptyLibraryCard("Nenhuma apostila guardada", "As apostilas geradas a partir de vídeos ficam disponíveis aqui e podem ser guardadas offline.")
                                }
                            } else {
                                items(documents, key = { it.id }) { doc ->
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable { onOpenDocument(doc) },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = ElectricBlue)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(doc.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${doc.channelName} · ${doc.language} · ${doc.pageCountEstimate} págs",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            IconButton(onClick = { onToggleOffline(doc) }) {
                                                Icon(
                                                    imageVector = if (doc.offlineDownloaded) Icons.Rounded.OfflinePin else Icons.Rounded.DownloadForOffline,
                                                    contentDescription = "Alternar modo offline",
                                                    tint = if (doc.offlineDownloaded) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (isOnline) {
                                                IconButton(onClick = { onDeleteDocument(doc.id) }) {
                                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            if (exportedFiles.isEmpty()) {
                                item {
                                    EmptyLibraryCard("Sem PDFs, PPTXs ou Áudios exportados", "Quando exportares uma apostila PDF, apresentação PowerPoint ou áudio, o ficheiro aparece aqui pronto para abrir offline.")
                                }
                            } else {
                                items(exportedFiles, key = { it.id }) { f ->
                                    val mime = when (f.fileType) {
                                        "PPTX" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                        "AUDIO" -> "audio/wav"
                                        else -> "application/pdf"
                                    }
                                    val icon = when (f.fileType) {
                                        "PPTX" -> Icons.Rounded.Slideshow
                                        "AUDIO" -> Icons.Rounded.GraphicEq
                                        else -> Icons.Rounded.PictureAsPdf
                                    }
                                    Card(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            val file = File(f.filePath)
                                            if (file.exists()) openExportedFile(context, file, mime)
                                        },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(icon, contentDescription = null, tint = SubtleViolet)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(f.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("${f.fileType} · ${(f.sizeBytes / 1024).coerceAtLeast(1)} KB · Offline OK", style = MaterialTheme.typography.bodySmall, color = SuccessGreen)
                                            }
                                            IconButton(onClick = {
                                                val file = File(f.filePath)
                                                if (file.exists()) shareExportedFile(context, file, mime)
                                            }) {
                                                Icon(Icons.Rounded.Share, contentDescription = "Partilhar")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            if (presentations.isEmpty() && comparisons.isEmpty()) {
                                item {
                                    EmptyLibraryCard("Sem apresentações ou comparações", "Cria apresentações PowerPoint ou compara vídeos do YouTube para vê-los sincronizados aqui.")
                                }
                            } else {
                                items(presentations, key = { it.id }) { deck ->
                                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Slideshow, contentDescription = null, tint = ElectricBlue)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(deck.sourceTitle, style = MaterialTheme.typography.titleSmall)
                                                Text("${deck.slideCount} slides · Tema ${deck.theme} · ${deck.language}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.Rounded.CloudDone, contentDescription = "Sincronizado", tint = SuccessGreen, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                items(comparisons, key = { it.id }) { cmp ->
                                    Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = SubtleViolet)
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(cmp.title, style = MaterialTheme.typography.titleSmall)
                                                Text("Comparação de ${cmp.videoCount} vídeos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Icon(Icons.Rounded.CloudDone, contentDescription = "Sincronizado", tint = SuccessGreen, modifier = Modifier.size(18.dp))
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
}

@Composable
private fun EmptyLibraryCard(title: String, body: String) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.FolderSpecial, contentDescription = null, tint = ElectricBlue, modifier = Modifier.size(36.dp))
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
