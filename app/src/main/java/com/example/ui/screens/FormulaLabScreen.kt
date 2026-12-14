package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.domain.FormulaAnalysisResult
import com.example.ui.components.OfflineNoticeBanner
import com.example.ui.components.VideoMindTopBar
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.WarningAmber
import com.example.ui.viewmodel.WorkUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FormulaLabScreen(
    isOnline: Boolean,
    formulaState: WorkUiState<FormulaAnalysisResult>,
    onAnalyzeFormula: (Bitmap?, ByteArray?, String, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var manualText by remember { mutableStateOf("") }
    var pickedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pickedPdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pickedPdfName by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker (Google Play policy compliant)
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPdfBytes = null
            pickedPdfName = null
            pickedBitmap = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val src = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(src) { decoder, _, _ -> decoder.isMutableRequired = true }
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pickedBitmap = null
            pickedPdfBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            pickedPdfName = uri.lastPathSegment ?: "documento.pdf"
        }
    }

    Scaffold(
        topBar = {
            VideoMindTopBar(
                title = "Reconhecimento de Fórmulas",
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
                            Text("Carregar Imagem, PDF ou Escrever Fórmula", style = MaterialTheme.typography.titleMedium)

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    },
                                    modifier = Modifier.weight(1f).testTag("pick_formula_image_button")
                                ) {
                                    Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Imagem")
                                }
                                OutlinedButton(
                                    onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                                    modifier = Modifier.weight(1f).testTag("pick_formula_pdf_button")
                                ) {
                                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("PDF")
                                }
                            }

                            pickedBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Imagem da fórmula selecionada",
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
                                        .clip(RoundedCornerShape(14.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            pickedPdfName?.let { name ->
                                Text("PDF anexado: $name", style = MaterialTheme.typography.bodySmall, color = ElectricBlue)
                            }

                            OutlinedTextField(
                                value = manualText,
                                onValueChange = { manualText = it },
                                label = { Text("Fórmula ou enunciado (opcional se anexou imagem/PDF)") },
                                placeholder = { Text("Ex.: F = G * (m1 * m2) / r^2  ou  ∫(2x + 3)dx") },
                                minLines = 2,
                                modifier = Modifier.fillMaxWidth().testTag("formula_manual_input")
                            )

                            Button(
                                onClick = { onAnalyzeFormula(pickedBitmap, pickedPdfBytes, manualText, "Português") },
                                enabled = isOnline && formulaState !is WorkUiState.Loading,
                                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("analyze_formula_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = SubtleViolet)
                            ) {
                                Icon(Icons.Rounded.Functions, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Reconhecer, Converter LaTeX e Resolver")
                            }
                        }
                    }

                    when (formulaState) {
                        is WorkUiState.Loading -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                Text(formulaState.statusMessage)
                            }
                        }
                        is WorkUiState.Error -> {
                            Text(formulaState.message, color = MaterialTheme.colorScheme.error)
                        }
                        is WorkUiState.Success -> {
                            val res = formulaState.data
                            Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(res.formulaTitle, style = MaterialTheme.typography.titleLarge, color = ElectricBlue)
                                    Text(res.recognizedPlain, style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Monospace)

                                    Surface(
                                        color = ElectricBlue.copy(alpha = 0.08f),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("LaTeX", style = MaterialTheme.typography.labelSmall, color = SubtleViolet)
                                                Text(res.latexCode, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
                                            }
                                            IconButton(onClick = { clipboard.setText(AnnotatedString(res.latexCode)) }) {
                                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copiar LaTeX")
                                            }
                                        }
                                    }

                                    if (res.mathematicalSymbols.isNotEmpty()) {
                                        Text("Símbolos Identificados", style = MaterialTheme.typography.titleSmall)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            res.mathematicalSymbols.forEach { sym ->
                                                AssistChip(onClick = {}, label = { Text(sym, style = MaterialTheme.typography.labelSmall) })
                                            }
                                        }
                                    }

                                    if (res.variables.isNotEmpty()) {
                                        Text("Variáveis e Unidades de Medida", style = MaterialTheme.typography.titleSmall)
                                        res.variables.forEach { v ->
                                            Text("• ${v.symbol}: ${v.meaning} (${v.unit})", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }

                                    if (res.stepByStepSolution.isNotEmpty()) {
                                        Text("Resolução Passo a Passo", style = MaterialTheme.typography.titleSmall)
                                        res.stepByStepSolution.forEachIndexed { idx, step ->
                                            Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }

                                    if (res.practicalExamples.isNotEmpty()) {
                                        Text("Exemplos Práticos", style = MaterialTheme.typography.titleSmall)
                                        res.practicalExamples.forEach { ex ->
                                            Text("• $ex", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }

                                    if (res.transcriptionWarnings.isNotEmpty()) {
                                        Surface(
                                            color = WarningAmber.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                    Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(18.dp))
                                                    Text("Verificação de Transcrição", style = MaterialTheme.typography.titleSmall)
                                                }
                                                res.transcriptionWarnings.forEach { w ->
                                                    Text("• $w", style = MaterialTheme.typography.bodySmall)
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
