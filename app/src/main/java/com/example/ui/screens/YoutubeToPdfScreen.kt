package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.WarningAmber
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.domain.DifficultyLevel
import com.example.domain.DocumentGenerationOptions
import com.example.domain.DocumentSizePreset
import com.example.domain.ImageQuantityPreset
import com.example.domain.TranscriptStatus
import com.example.domain.VisualStyle
import com.example.domain.YouTubeVideoInfo
import com.example.ui.components.EducationalDiagramCard
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.components.openExportedFile
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.ActiveDocumentSession
import com.example.ui.viewmodel.WorkUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YoutubeToPdfScreen(
    isOnline: Boolean,
    urlInput: String,
    options: DocumentGenerationOptions,
    videoPreviewState: WorkUiState<YouTubeVideoInfo>,
    docGenState: WorkUiState<ActiveDocumentSession>,
    diagramGeneratingChapter: Int?,
    diagramImageErrors: Map<Int, String>,
    isExportingPdf: Boolean,
    onUrlChange: (String) -> Unit,
    onAnalyzeUrl: (String) -> Unit,
    onAttachAudioBytes: (ByteArray, String) -> Unit,
    onAttachManualNotes: (String) -> Unit,
    onUpdateOptions: ((DocumentGenerationOptions) -> DocumentGenerationOptions) -> Unit,
    onGenerateDocument: () -> Unit,
    onGenerateDiagramImage: (Int) -> Unit,
    onEditDocument: (String, String) -> Unit,
    onExportPdf: () -> Unit,
    onOpenInTutor: (String) -> Unit,
    onOpenInAudio: (String) -> Unit,
    onOpenInFlashcards: (String) -> Unit,
    onOpenInQuiz: (String) -> Unit,
    onOpenInPowerPoint: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var showNotesDialog by remember { mutableStateOf(false) }
    var manualNotesText by remember { mutableStateOf("") }
    var showEditDialog by remember { mutableStateOf(false) }
    var editTitle by remember { mutableStateOf("") }
    var editSummary by remember { mutableStateOf("") }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            val mime = context.contentResolver.getType(uri) ?: "audio/mpeg"
            if (bytes != null) {
                onAttachAudioBytes(bytes, mime)
            }
        }
    }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "YouTube para PDF A4",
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
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 840.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    OfflineNoticeBanner(isOnline = isOnline)

                    // 1. URL Input & Analysis Card
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("1. Link do vídeo do YouTube", style = MaterialTheme.typography.titleMedium)
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = onUrlChange,
                                label = { Text("URL público do YouTube") },
                                placeholder = { Text("https://www.youtube.com/watch?v=...") },
                                leadingIcon = { Icon(Icons.Rounded.OndemandVideo, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("youtube_url_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { onAnalyzeUrl(urlInput) },
                                    enabled = isOnline && videoPreviewState !is WorkUiState.Loading,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("validate_youtube_button")
                                ) {
                                    Text("Validar e extrair legendas")
                                }
                            }

                            when (videoPreviewState) {
                                is WorkUiState.Loading -> {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                        Text(videoPreviewState.statusMessage, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                is WorkUiState.Error -> {
                                    Text(
                                        text = videoPreviewState.message,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                is WorkUiState.Success -> {
                                    val info = videoPreviewState.data
                                    VideoPreviewBanner(
                                        info = info,
                                        onUploadAudio = { audioPicker.launch(arrayOf("audio/*")) },
                                        onAddManualNotes = { showNotesDialog = true }
                                    )
                                }
                                WorkUiState.Idle -> {}
                            }
                        }
                    }

                    // 2. Document Customization Options
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text("2. Personalização da Apostila PDF (A4)", style = MaterialTheme.typography.titleMedium)

                            Text("Idioma", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Português", "Inglês", "Francês", "Espanhol", "Alemão", "Italiano").forEach { lang ->
                                    FilterChip(
                                        selected = options.language == lang,
                                        onClick = { onUpdateOptions { it.copy(language = lang) } },
                                        label = { Text(lang) }
                                    )
                                }
                            }

                            Text("Nível de Dificuldade", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DifficultyLevel.entries.forEach { lvl ->
                                    FilterChip(
                                        selected = options.difficulty == lvl,
                                        onClick = { onUpdateOptions { it.copy(difficulty = lvl) } },
                                        label = { Text(lvl.labelPt) }
                                    )
                                }
                            }

                            Text("Quantidade de Imagens / Diagramas", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ImageQuantityPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = options.imagePreset == preset,
                                        onClick = { onUpdateOptions { it.copy(imagePreset = preset) } },
                                        label = { Text(preset.labelPt) }
                                    )
                                }
                            }
                            if (options.imagePreset == ImageQuantityPreset.PERSONALIZADO) {
                                Text("Máximo de diagramas: ${options.customMaxImages}", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = options.customMaxImages.toFloat(),
                                    onValueChange = { v -> onUpdateOptions { it.copy(customMaxImages = v.toInt()) } },
                                    valueRange = 0f..8f,
                                    steps = 7
                                )
                            }

                            Text("Tamanho do Documento", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                DocumentSizePreset.entries.forEach { sz ->
                                    FilterChip(
                                        selected = options.sizePreset == sz,
                                        onClick = { onUpdateOptions { it.copy(sizePreset = sz) } },
                                        label = { Text("${sz.labelPt} (${sz.pagesRange})") }
                                    )
                                }
                            }
                            if (options.sizePreset == DocumentSizePreset.PERSONALIZADO) {
                                Text("Páginas alvo: ${options.customPages}", style = MaterialTheme.typography.bodySmall)
                                Slider(
                                    value = options.customPages.toFloat(),
                                    onValueChange = { v -> onUpdateOptions { it.copy(customPages = v.toInt()) } },
                                    valueRange = 2f..30f
                                )
                            }

                            Text("Estilo Visual (PDF A4 Vertical · Índice Automático)", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                VisualStyle.entries.forEach { st ->
                                    FilterChip(
                                        selected = options.visualStyle == st,
                                        onClick = { onUpdateOptions { it.copy(visualStyle = st) } },
                                        label = { Text(st.labelPt) }
                                    )
                                }
                            }

                            Text("Secções Adicionais", style = MaterialTheme.typography.labelLarge)
                            OptionToggleRow("Incluir exercícios", options.includeExercises) { v ->
                                onUpdateOptions { it.copy(includeExercises = v) }
                            }
                            OptionToggleRow("Incluir respostas e resoluções", options.includeAnswers) { v ->
                                onUpdateOptions { it.copy(includeAnswers = v) }
                            }
                            OptionToggleRow("Incluir glossário", options.includeGlossary) { v ->
                                onUpdateOptions { it.copy(includeGlossary = v) }
                            }
                            OptionToggleRow("Incluir referências", options.includeReferences) { v ->
                                onUpdateOptions { it.copy(includeReferences = v) }
                            }
                            OptionToggleRow("Incluir conclusão", options.includeConclusion) { v ->
                                onUpdateOptions { it.copy(includeConclusion = v) }
                            }

                            Button(
                                onClick = onGenerateDocument,
                                enabled = isOnline && docGenState !is WorkUiState.Loading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("generate_study_material_button"),
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gerar material de estudo", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }

                    // 3. Generation Progress / Error / Rendered Study Document
                    when (docGenState) {
                        is WorkUiState.Loading -> {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                colors = CardDefaults.cardColors(containerColor = ElectricBlue.copy(alpha = 0.08f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), color = ElectricBlue)
                                    Column {
                                        Text("A construir apostila inteligente...", style = MaterialTheme.typography.titleSmall)
                                        Text(docGenState.statusMessage, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        is WorkUiState.Error -> {
                            Surface(
                                color = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = docGenState.message,
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                        }
                        is WorkUiState.Success -> {
                            val session = docGenState.data
                            StudyDocumentViewer(
                                session = session,
                                diagramGeneratingChapter = diagramGeneratingChapter,
                                diagramImageErrors = diagramImageErrors,
                                isExportingPdf = isExportingPdf,
                                onEditClick = {
                                    editTitle = session.content.title
                                    editSummary = session.content.executiveSummary
                                    showEditDialog = true
                                },
                                onExportPdf = onExportPdf,
                                onOpenPdf = {
                                    session.exportedPdfFile?.let { file ->
                                        openExportedFile(context, file, "application/pdf")
                                    }
                                },
                                onSharePdf = {
                                    session.exportedPdfFile?.let { file ->
                                        shareExportedFile(context, file, "application/pdf")
                                    }
                                },
                                onGenerateDiagramImage = onGenerateDiagramImage,
                                onOpenInTutor = { onOpenInTutor(session.firestoreDocId) },
                                onOpenInAudio = { onOpenInAudio(session.firestoreDocId) },
                                onOpenInFlashcards = { onOpenInFlashcards(session.firestoreDocId) },
                                onOpenInQuiz = { onOpenInQuiz(session.firestoreDocId) },
                                onOpenInPowerPoint = { onOpenInPowerPoint(session.firestoreDocId) }
                            )
                        }
                        WorkUiState.Idle -> {}
                    }
                }
            }
        }
    }

    if (showNotesDialog) {
        AlertDialog(
            onDismissRequest = { showNotesDialog = false },
            title = { Text("Adicionar Transcrição ou Notas") },
            text = {
                OutlinedTextField(
                    value = manualNotesText,
                    onValueChange = { manualNotesText = it },
                    label = { Text("Cola a transcrição ou texto do vídeo") },
                    minLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAttachManualNotes(manualNotesText)
                    showNotesDialog = false
                }) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showNotesDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (showEditDialog) {
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Editar Documento") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("Título") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editSummary,
                        onValueChange = { editSummary = it },
                        label = { Text("Resumo Executivo") },
                        minLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditDocument(editTitle, editSummary)
                    showEditDialog = false
                }) { Text("Guardar alterações") }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun VideoPreviewBanner(
    info: YouTubeVideoInfo,
    onUploadAudio: () -> Unit,
    onAddManualNotes: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = info.thumbnailUrl,
                    contentDescription = info.title,
                    modifier = Modifier
                        .size(width = 110.dp, height = 68.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(info.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                    Text("${info.channelName} · ${info.durationLabel}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val isFull = info.transcriptStatus == TranscriptStatus.FULL_CAPTIONS ||
                info.transcriptStatus == TranscriptStatus.AUDIO_TRANSCRIPTION ||
                info.transcriptStatus == TranscriptStatus.USER_PROVIDED
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (isFull) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = if (isFull) SuccessGreen else WarningAmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(info.limitationNote, style = MaterialTheme.typography.bodySmall)
            }
            if (info.transcriptStatus == TranscriptStatus.METADATA_ONLY) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onUploadAudio, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Transcrever áudio")
                    }
                    OutlinedButton(onClick = onAddManualNotes, modifier = Modifier.weight(1f)) {
                        Text("Colar notas")
                    }
                }
            }
        }
    }
}

@Composable
private fun OptionToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudyDocumentViewer(
    session: ActiveDocumentSession,
    diagramGeneratingChapter: Int?,
    diagramImageErrors: Map<Int, String>,
    isExportingPdf: Boolean,
    onEditClick: () -> Unit,
    onExportPdf: () -> Unit,
    onOpenPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onGenerateDiagramImage: (Int) -> Unit,
    onOpenInTutor: () -> Unit,
    onOpenInAudio: () -> Unit,
    onOpenInFlashcards: () -> Unit,
    onOpenInQuiz: () -> Unit,
    onOpenInPowerPoint: () -> Unit
) {
    val doc = session.content
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Document Header & PDF Export Actions
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("APOSTILA GERADA · ${session.options.visualStyle.labelPt.uppercase()}", style = MaterialTheme.typography.labelSmall, color = ElectricBlue)
                        Text(doc.title, style = MaterialTheme.typography.headlineSmall)
                        if (doc.subtitle.isNotBlank()) {
                            Text(doc.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    OutlinedButton(onClick = onEditClick, modifier = Modifier.testTag("edit_document_button")) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Editar", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Editar")
                    }
                }

                Surface(
                    color = SubtleViolet.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = doc.transcriptLimitationNotice,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(doc.executiveSummary, style = MaterialTheme.typography.bodyMedium)

                // PDF Actions Row
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onExportPdf,
                        enabled = !isExportingPdf,
                        modifier = Modifier.testTag("export_pdf_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isExportingPdf) "A compilar PDF..." else "Gerar/Atualizar PDF A4")
                    }
                    if (session.exportedPdfFile != null) {
                        OutlinedButton(onClick = onOpenPdf, modifier = Modifier.testTag("open_pdf_button")) {
                            Text("Abrir PDF (${session.exportedPdfPages.takeIf { it > 0 } ?: "A4"} págs)")
                        }
                        OutlinedButton(onClick = onSharePdf, modifier = Modifier.testTag("share_pdf_button")) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Descarregar / Partilhar")
                        }
                    }
                }

                // Cross-module quick launches
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onOpenInTutor) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Professor IA")
                    }
                    OutlinedButton(onClick = onOpenInAudio) {
                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ouvir Áudio")
                    }
                    OutlinedButton(onClick = onOpenInFlashcards) {
                        Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Flashcards")
                    }
                    OutlinedButton(onClick = onOpenInQuiz) {
                        Icon(Icons.Rounded.Quiz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Fazer Teste")
                    }
                    OutlinedButton(onClick = onOpenInPowerPoint) {
                        Icon(Icons.Rounded.Slideshow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("PowerPoint")
                    }
                }
            }
        }

        // Chapters
        doc.chapters.forEach { ch ->
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "CAPÍTULO ${ch.chapterNumber} · ${ch.timestampRange}",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricBlue
                    )
                    Text(ch.title, style = MaterialTheme.typography.titleLarge)
                    Text(ch.summary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(ch.detailedExplanation, style = MaterialTheme.typography.bodyMedium)

                    if (ch.diagram != null) {
                        EducationalDiagramCard(
                            diagram = ch.diagram,
                            isGeneratingAiImage = diagramGeneratingChapter == ch.chapterNumber,
                            aiImageError = diagramImageErrors[ch.chapterNumber],
                            onGenerateAiImage = { onGenerateDiagramImage(ch.chapterNumber) }
                        )
                    }

                    ch.keyConcepts.forEach { concept ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                    Text(concept.term, style = MaterialTheme.typography.titleSmall, color = ElectricBlue)
                                    Text(concept.sourceTag, style = MaterialTheme.typography.labelSmall, color = SubtleViolet)
                                }
                                Text("Simples: ${concept.simpleExplanation}", style = MaterialTheme.typography.bodySmall)
                                Text("Técnico: ${concept.technicalDefinition}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    ch.formulas.forEach { f ->
                        Surface(
                            color = ElectricBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("${f.name} [${f.sourceTag}]", style = MaterialTheme.typography.titleSmall)
                                Text(f.expressionPlain, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                                Text("LaTeX: ${f.expressionLatex}", style = MaterialTheme.typography.labelSmall, color = SubtleViolet)
                                Text("Unidades: ${f.unitsOfMeasure}", style = MaterialTheme.typography.bodySmall)
                                f.variablesExplanation.forEach { v -> Text("• $v", style = MaterialTheme.typography.bodySmall) }
                                Text("Exemplo: ${f.workedExample}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }

                    if (ch.originalVideoExamples.isNotEmpty()) {
                        Text("Exemplos do Vídeo Original", style = MaterialTheme.typography.titleSmall)
                        ch.originalVideoExamples.forEach { ex ->
                            Text("• $ex", style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    if (ch.aiPedagogicalExamples.isNotEmpty()) {
                        Surface(
                            color = SubtleViolet.copy(alpha = 0.1f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Exemplos Pedagógicos (IA)", style = MaterialTheme.typography.titleSmall, color = SubtleViolet)
                                ch.aiPedagogicalExamples.forEach { ex ->
                                    Text("• $ex", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (doc.exercises.isNotEmpty()) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Exercícios", style = MaterialTheme.typography.titleLarge)
                    doc.exercises.forEachIndexed { idx, ex ->
                        Text("${idx + 1}. (${ex.difficultyLabel}) ${ex.question}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        if (ex.finalAnswer.isNotBlank()) {
                            Text("Resolução: ${ex.stepByStepSolution}\nResposta: ${ex.finalAnswer}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        if (doc.glossary.isNotEmpty()) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Glossário", style = MaterialTheme.typography.titleLarge)
                    doc.glossary.forEach { g ->
                        Text("${g.term}: ${g.definition}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (doc.conclusionTakeaways.isNotEmpty()) {
            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Conclusão", style = MaterialTheme.typography.titleLarge)
                    doc.conclusionTakeaways.forEach { Text("✓ $it", style = MaterialTheme.typography.bodySmall) }
                    if (doc.references.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Referências", style = MaterialTheme.typography.titleSmall)
                        doc.references.forEach { Text("• ${it.title} — ${it.detail}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}
