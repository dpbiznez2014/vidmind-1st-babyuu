package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.domain.DiagramSpec
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.SubtleViolet
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.WarningAmber
import java.io.File
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun VideoMindBrandLogo(
    onDark: Boolean = false,
    large: Boolean = false,
    modifier: Modifier = Modifier
) {
    val titleColor = if (onDark) Color.White else MaterialTheme.colorScheme.onBackground
    val markSize = if (large) 44.dp else 32.dp
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(markSize)
                .clip(RoundedCornerShape(if (large) 13.dp else 10.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(DeepNavy, ElectricBlue, SubtleViolet)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(markSize * 0.65f)) {
                val w = size.width
                val h = size.height
                // Play triangle fused with neural node ring
                val triangle = Path().apply {
                    moveTo(w * 0.22f, h * 0.16f)
                    lineTo(w * 0.86f, h * 0.50f)
                    lineTo(w * 0.22f, h * 0.84f)
                    close()
                }
                drawPath(triangle, color = Color.White, style = Stroke(width = w * 0.11f))
                drawCircle(color = Color(0xFF38BDF8), radius = w * 0.11f, center = Offset(w * 0.44f, h * 0.50f))
                drawCircle(color = Color.White, radius = w * 0.07f, center = Offset(w * 0.82f, h * 0.22f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "VideoMind",
                style = if (large) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor
            )
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                color = ElectricBlue.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "IA",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (onDark) Color(0xFF93C5FD) else ElectricBlue,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoMindTopBar(
    title: String,
    isOnline: Boolean,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    TopAppBar(
        title = {
            Text(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.titleLarge
            )
        },
        navigationIcon = {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("top_bar_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar"
                    )
                }
            }
        },
        actions = {
            ConnectivityPill(isOnline = isOnline)
            actions()
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface
        )
    )
}

@Composable
fun ConnectivityPill(isOnline: Boolean) {
    val tint = if (isOnline) SuccessGreen else WarningAmber
    val label = if (isOnline) "Online" else "Offline"
    Surface(
        color = tint.copy(alpha = 0.14f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.padding(end = 6.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.CloudOff,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
fun OfflineNoticeBanner(isOnline: Boolean, modifier: Modifier = Modifier) {
    if (isOnline) return
    Surface(
        color = WarningAmber.copy(alpha = 0.16f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = "Modo Offline",
                tint = WarningAmber
            )
            Text(
                text = "Modo Offline ativo: podes consultar os documentos, PDFs, áudios e flashcards guardados. Novas análises por IA requerem internet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EducationalDiagramCard(
    diagram: DiagramSpec,
    isGeneratingAiImage: Boolean,
    aiImageError: String?,
    onGenerateAiImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(diagram.localImagePath) {
        diagram.localImagePath?.let { path ->
            val f = File(path)
            if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${diagram.domain.uppercase()} · ${diagram.diagramType}",
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleViolet
                    )
                    Text(
                        text = diagram.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = diagram.caption,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White),
                    contentScale = ContentScale.Fit
                )
            } else {
                // High-contrast interactive schematic canvas with directional arrows & highlight circles
                SchematicDiagramCanvas(diagram = diagram)
            }

            Text(
                text = "Legenda: ${diagram.caption}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Component legend with numbered callouts
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                diagram.components.forEachIndexed { idx, comp ->
                    Surface(
                        color = if (comp.highlightCircle) ElectricBlue.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(
                            width = 1.dp,
                            color = if (comp.highlightCircle) ElectricBlue else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (comp.highlightCircle) SubtleViolet else ElectricBlue),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                            Column {
                                Text(
                                    text = comp.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = comp.role,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (aiImageError != null) {
                Text(
                    text = "Ilustração IA: $aiImageError",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            OutlinedButton(
                onClick = onGenerateAiImage,
                enabled = !isGeneratingAiImage,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_diagram_image_button")
            ) {
                if (isGeneratingAiImage) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("A gerar ilustração educativa IA (30-60s)...")
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (bitmap == null) "Gerar Ilustração IA (Nano Banana)" else "Regenerar Ilustração IA")
                }
            }
        }
    }
}

@Composable
private fun SchematicDiagramCanvas(diagram: DiagramSpec) {
    val primaryColor = ElectricBlue
    val accentColor = SubtleViolet
    val surfaceColor = MaterialTheme.colorScheme.surface
    val borderColor = MaterialTheme.colorScheme.outline

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(surfaceColor)
            .border(1.dp, borderColor.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(14.dp)) {
            val nodes = diagram.components.take(5)
            if (nodes.isEmpty()) return@Canvas

            val cx = size.width / 2f
            val cy = size.height / 2f
            val rx = size.width * 0.34f
            val ry = size.height * 0.32f
            val positions = mutableMapOf<String, Offset>()

            nodes.forEachIndexed { idx, node ->
                val angle = -Math.PI / 2 + (2 * Math.PI * idx / nodes.size)
                val pos = if (nodes.size == 1) Offset(cx, cy) else Offset(
                    cx + (rx * cos(angle)).toFloat(),
                    cy + (ry * sin(angle)).toFloat()
                )
                positions[node.id] = pos
            }

            // Connections with directional arrowheads
            diagram.connections.forEach { edge ->
                val p1 = positions[edge.fromId]
                val p2 = positions[edge.toId]
                if (p1 != null && p2 != null) {
                    drawLine(
                        color = accentColor,
                        start = p1,
                        end = p2,
                        strokeWidth = 4f
                    )
                    val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
                    val arrowLen = 16f
                    val mid = Offset((p1.x + p2.x) / 2f, (p1.y + p2.y) / 2f)
                    val a1 = Offset(
                        (mid.x - arrowLen * cos(angle - Math.PI / 6)).toFloat(),
                        (mid.y - arrowLen * sin(angle - Math.PI / 6)).toFloat()
                    )
                    val a2 = Offset(
                        (mid.x - arrowLen * cos(angle + Math.PI / 6)).toFloat(),
                        (mid.y - arrowLen * sin(angle + Math.PI / 6)).toFloat()
                    )
                    drawLine(color = accentColor, start = mid, end = a1, strokeWidth = 4f)
                    drawLine(color = accentColor, start = mid, end = a2, strokeWidth = 4f)
                }
            }

            // Nodes + highlight rings
            nodes.forEach { node ->
                val pos = positions[node.id] ?: return@forEach
                val boxW = 110f
                val boxH = 44f
                val topLeft = Offset(pos.x - boxW / 2f, pos.y - boxH / 2f)
                if (node.highlightCircle) {
                    drawCircle(
                        color = accentColor.copy(alpha = 0.22f),
                        radius = 48f,
                        center = pos
                    )
                    drawCircle(
                        color = accentColor,
                        radius = 48f,
                        center = pos,
                        style = Stroke(width = 3f)
                    )
                }
                drawRoundRect(
                    color = primaryColor,
                    topLeft = topLeft,
                    size = Size(boxW, boxH),
                    cornerRadius = CornerRadius(14f, 14f)
                )
            }
        }

        // Overlay crisp accessible labels for each node index
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
        ) {
            Text(
                text = "Setas = Fluxo/Relação · Círculos roxos = Elementos-chave",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

fun shareExportedFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Partilhar ou guardar ficheiro"))
}

fun openExportedFile(context: Context, file: File, mimeType: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        shareExportedFile(context, file, mimeType)
    }
}
