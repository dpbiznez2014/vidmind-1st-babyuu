package com.example.ui.screens

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.FirestoreStudyDocument
import com.example.domain.StudyDocumentContent
import com.example.ui.components.VideoMindTopBar
import com.example.ui.components.shareExportedFile
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfAudioScreen(
    isOnline: Boolean,
    documents: List<FirestoreStudyDocument>,
    selectedDocId: String?,
    onExtractExternalPdfScript: suspend (ByteArray, String) -> Result<String>,
    onRegisterAudioExport: (String, File) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedLanguage by remember { mutableStateOf("Português") }
    var voiceGender by remember { mutableStateOf("Padrão") } // Padrão, Feminina, Masculina
    var speechRate by remember { mutableFloatStateOf(1.0f) }

    var sourceTitle by remember { mutableStateOf("") }
    var fullText by remember { mutableStateOf("") }
    var chunks by remember { mutableStateOf<List<String>>(emptyList()) }
    var currentChunkIdx by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var isExtractingPdf by remember { mutableStateOf(false) }
    var isSynthesizingFile by remember { mutableStateOf(false) }
    var exportedAudioFile by remember { mutableStateOf<File?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    var ttsReady by remember { mutableStateOf(false) }
    var availableVoices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    val ttsHolder = remember { arrayOfNulls<TextToSpeech>(1) }

    fun loadDocumentText(doc: FirestoreStudyDocument) {
        try {
            val content = StudyDocumentContent.fromJsonString(doc.contentJson)
            sourceTitle = doc.title
            fullText = content.toPlainStudyText()
            chunks = fullText.split(Regex("(?<=\\.)\\s+|\\n+"))
                .map { it.trim() }
                .filter { it.isNotBlank() }
            currentChunkIdx = 0
            isPlaying = false
            ttsHolder[0]?.stop()
            exportedAudioFile = null
        } catch (e: Exception) {
            statusError = e.localizedMessage
        }
    }

    LaunchedEffect(documents, selectedDocId) {
        if (fullText.isBlank() && documents.isNotEmpty()) {
            val doc = documents.firstOrNull { it.id == selectedDocId } ?: documents.first()
            loadDocumentText(doc)
        }
    }

    DisposableEffect(Unit) {
        lateinit var engine: TextToSpeech
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                availableVoices = engine.voices?.toList() ?: emptyList()
            }
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (utteranceId == "export_audio") {
                    isSynthesizingFile = false
                } else if (utteranceId?.startsWith("chunk_") == true) {
                    val finishedIdx = utteranceId.removePrefix("chunk_").toIntOrNull() ?: return
                    if (isPlaying && finishedIdx + 1 < chunks.size) {
                        currentChunkIdx = finishedIdx + 1
                        engine.speak(chunks[currentChunkIdx], TextToSpeech.QUEUE_FLUSH, null, "chunk_$currentChunkIdx")
                    } else if (finishedIdx + 1 >= chunks.size) {
                        isPlaying = false
                    }
                }
            }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                isPlaying = false
                isSynthesizingFile = false
            }
        })
        ttsHolder[0] = engine
        onDispose {
            engine.stop()
            engine.shutdown()
        }
    }

    fun applyTtsConfig() {
        val tts = ttsHolder[0] ?: return
        val locale = when (selectedLanguage) {
            "Inglês" -> Locale.US
            "Francês" -> Locale.FRENCH
            "Espanhol" -> Locale("es", "ES")
            else -> Locale("pt", "PT")
        }
        tts.language = locale
        tts.setSpeechRate(speechRate)
        val langVoices = availableVoices.filter { it.locale.language == locale.language }
        val pickedVoice = when (voiceGender) {
            "Feminina" -> langVoices.firstOrNull { "female" in it.name.lowercase() || "ptf" in it.name.lowercase() || "sfg" in it.name.lowercase() }
            "Masculina" -> langVoices.firstOrNull { "male" in it.name.lowercase() || "ptm" in it.name.lowercase() || "iom" in it.name.lowercase() }
            else -> null
        }
        if (pickedVoice != null) {
            tts.voice = pickedVoice
        }
    }

    fun speakFromIndex(index: Int) {
        val tts = ttsHolder[0] ?: return
        if (!ttsReady || chunks.isEmpty()) return
        applyTtsConfig()
        val safeIdx = index.coerceIn(0, chunks.lastIndex)
        currentChunkIdx = safeIdx
        isPlaying = true
        tts.speak(chunks[safeIdx], TextToSpeech.QUEUE_FLUSH, null, "chunk_$safeIdx")
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExtractingPdf = true
                statusError = null
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val res = onExtractExternalPdfScript(bytes, selectedLanguage)
                    res.fold(
                        onSuccess = { script ->
                            sourceTitle = "PDF Externo Carregado"
                            fullText = script
                            chunks = script.split(Regex("(?<=\\.)\\s+|\\n+")).map { it.trim() }.filter { it.isNotBlank() }
                            currentChunkIdx = 0
                            isPlaying = false
                        },
                        onFailure = { statusError = it.localizedMessage ?: "Erro ao ler PDF." }
                    )
                }
                isExtractingPdf = false
            }
        }
    }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "PDF para Áudio",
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Source Selection Card
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Selecionar Documento ou Carregar PDF", style = MaterialTheme.typography.titleMedium)
                            if (documents.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    documents.forEach { doc ->
                                        FilterChip(
                                            selected = sourceTitle == doc.title,
                                            onClick = { loadDocumentText(doc) },
                                            label = { Text(doc.title.take(26)) }
                                        )
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                enabled = isOnline && !isExtractingPdf,
                                modifier = Modifier.fillMaxWidth().testTag("pick_external_pdf_audio_button")
                            ) {
                                if (isExtractingPdf) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("A extrair texto natural do PDF...")
                                } else {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Carregar PDF externo do dispositivo")
                                }
                            }
                        }
                    }

                    // Voice & Speed Controls
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Configurações de Voz e Idioma", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Português", "Inglês", "Francês", "Espanhol").forEach { lang ->
                                    FilterChip(
                                        selected = selectedLanguage == lang,
                                        onClick = {
                                            selectedLanguage = lang
                                            if (isPlaying) speakFromIndex(currentChunkIdx)
                                        },
                                        label = { Text(lang) }
                                    )
                                }
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("Padrão", "Feminina", "Masculina").forEach { gender ->
                                    FilterChip(
                                        selected = voiceGender == gender,
                                        onClick = {
                                            voiceGender = gender
                                            if (isPlaying) speakFromIndex(currentChunkIdx)
                                        },
                                        label = { Text("Voz $gender") }
                                    )
                                }
                            }
                            Text("Velocidade de reprodução: ${speechRate}x", style = MaterialTheme.typography.labelLarge)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { rate ->
                                    FilterChip(
                                        selected = speechRate == rate,
                                        onClick = {
                                            speechRate = rate
                                            if (isPlaying) speakFromIndex(currentChunkIdx)
                                        },
                                        label = { Text("${rate}x") }
                                    )
                                }
                            }
                        }
                    }

                    // Audio Player Card
                    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricBlue)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sourceTitle.ifBlank { "Nenhum documento selecionado" }, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (chunks.isEmpty()) "Seleciona um documento acima" else "Segmento ${currentChunkIdx + 1} de ${chunks.size}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (chunks.isNotEmpty()) {
                                LinearProgressIndicator(
                                    progress = { (currentChunkIdx + 1).toFloat() / chunks.size.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = ElectricBlue
                                )
                                Surface(
                                    color = SubtleViolet.copy(alpha = 0.08f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = chunks[currentChunkIdx],
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { speakFromIndex((currentChunkIdx - 1).coerceAtLeast(0)) },
                                    enabled = chunks.isNotEmpty(),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.FastRewind, contentDescription = "Retroceder")
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                FilledIconButton(
                                    onClick = {
                                        if (isPlaying) {
                                            isPlaying = false
                                            ttsHolder[0]?.stop()
                                        } else {
                                            speakFromIndex(currentChunkIdx)
                                        }
                                    },
                                    enabled = ttsReady && chunks.isNotEmpty(),
                                    modifier = Modifier.size(62.dp).testTag("audio_play_pause_button"),
                                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = ElectricBlue)
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pausar" else "Reproduzir",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                IconButton(
                                    onClick = { speakFromIndex((currentChunkIdx + 1).coerceAtMost((chunks.size - 1).coerceAtLeast(0))) },
                                    enabled = chunks.isNotEmpty(),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Rounded.FastForward, contentDescription = "Avançar")
                                }
                            }

                            if (statusError != null) {
                                Text(statusError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = {
                                        val tts = ttsHolder[0] ?: return@Button
                                        if (fullText.isBlank()) return@Button
                                        applyTtsConfig()
                                        isSynthesizingFile = true
                                        val audioDir = File(context.filesDir, "audio").apply { mkdirs() }
                                        val outFile = File(audioDir, "VideoMind_Audio_${System.currentTimeMillis()}.wav")
                                        val textSlice = fullText.take(3800) // Android TTS synthesizeToFile safe chunk length
                                        val res = tts.synthesizeToFile(textSlice, Bundle(), outFile, "export_audio")
                                        if (res == TextToSpeech.SUCCESS) {
                                            exportedAudioFile = outFile
                                            onRegisterAudioExport("${sourceTitle.take(24)}.wav", outFile)
                                        } else {
                                            isSynthesizingFile = false
                                            statusError = "Não foi possível exportar o áudio neste dispositivo."
                                        }
                                    },
                                    enabled = ttsReady && fullText.isNotBlank() && !isSynthesizingFile,
                                    modifier = Modifier.weight(1f).testTag("export_audio_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = SubtleViolet)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isSynthesizingFile) "A gerar áudio..." else "Gerar Ficheiro Áudio")
                                }
                                if (exportedAudioFile != null) {
                                    OutlinedButton(
                                        onClick = { shareExportedFile(context, exportedAudioFile!!, "audio/wav") },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Guardar / Partilhar")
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
