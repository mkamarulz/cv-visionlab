package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Filter
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SportsMartialArts
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.PermissionStatus
import com.example.core.VisionLabContainer
import com.example.core.VisionPermissions
import com.example.domain.model.ModelStatus
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.TelemetryPill
import com.example.ui.navigation.VisionRoutes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class QuickModuleItem(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val tag: String
)

val visionQuickModules = listOf(
    QuickModuleItem(VisionRoutes.CAMERA, "Live Camera", "CameraX + FPS", Icons.Outlined.CameraAlt, "LIVE"),
    QuickModuleItem(VisionRoutes.PROCESSING, "Image Proc", "8 CV Filters", Icons.Outlined.Filter, "CPU"),
    QuickModuleItem(VisionRoutes.CLASSIFICATION, "Classify", "ML Kit Labels", Icons.Outlined.Tag, "ML"),
    QuickModuleItem(VisionRoutes.DETECTION, "Detection", "Boxes & Count", Icons.Outlined.CenterFocusStrong, "ML"),
    QuickModuleItem(VisionRoutes.FACE, "Face Lab", "Consent Vault", Icons.Outlined.Face, "SEC"),
    QuickModuleItem(VisionRoutes.TRACKING, "Tracking", "SORT IDs", Icons.Outlined.MyLocation, "TRK"),
    QuickModuleItem(VisionRoutes.OCR, "OCR Scan", "Text Extract", Icons.Outlined.DocumentScanner, "TXT"),
    QuickModuleItem(VisionRoutes.POSE, "Pose & Joint", "Angles & Cues", Icons.Outlined.SportsMartialArts, "KP"),
    QuickModuleItem(VisionRoutes.SEGMENTATION, "Segment", "Area Mask %", Icons.Outlined.Layers, "SEG"),
    QuickModuleItem(VisionRoutes.GEMINI, "Gemini AI", "Vision Chat", Icons.Outlined.AutoAwesome, "AI"),
    QuickModuleItem(VisionRoutes.MODELS, "Models", "Import .tflite", Icons.Outlined.Memory, "MGR"),
    QuickModuleItem(VisionRoutes.ANALYTICS, "Analytics", "FPS & Latency", Icons.Outlined.Analytics, "KPI")
)

@Composable
fun HomeDashboardScreen(
    container: VisionLabContainer,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val context = LocalContext.current
    val cameraGranted = VisionPermissions.cameraStatus(context) == PermissionStatus.GRANTED
    val hasHardware = VisionPermissions.hasCameraHardware(context)
    val recent by container.analysisRepository.recentRecords(4)
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val summary by container.analysisRepository.analyticsSummary
        .collectAsStateWithLifecycle(initialValue = com.example.domain.model.AnalyticsSummary())
    val models by container.modelRegistry.models.collectAsStateWithLifecycle()
    val isDownloadingAll by container.modelRegistry.isDownloadingAll.collectAsStateWithLifecycle()
    val downloadProgress by container.modelRegistry.downloadProgress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val downloadableCount = models.count { it.isDownloadable }
    val missingDownloadCount = models.count { it.isDownloadable && it.status != ModelStatus.DOWNLOADED }
    val readyCount = models.count {
        it.status == ModelStatus.READY ||
            it.status == ModelStatus.CLOUD_READY ||
            it.status == ModelStatus.IMPORTED ||
            it.status == ModelStatus.DOWNLOADED
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_dashboard_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Brand Top Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "VisionLab",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "COMPUTER VISION WORKBENCH",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = "Toggle theme",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Optical Hero Banner
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clickable { onNavigate(VisionRoutes.CAMERA) },
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(R.drawable.vision_hero_banner),
                        contentDescription = "VisionLab optical lens schematic",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xFF0B0F14).copy(alpha = 0.92f),
                                        Color(0xFF0B0F14).copy(alpha = 0.45f),
                                        Color(0xFF0B0F14).copy(alpha = 0.2f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TelemetryPill(
                                label = when {
                                    !hasHardware -> "NO CAMERA HW"
                                    cameraGranted -> "CAM READY"
                                    else -> "CAM LOCKED"
                                },
                                color = if (cameraGranted) Color(0xFF10E59D) else Color(0xFFFFB020)
                            )
                            TelemetryPill(
                                label = "$readyCount/${models.size} MODELS",
                                color = Color(0xFF00D4FF)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Optical Pipeline",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = Color.White
                                )
                                Text(
                                    text = "CameraX preview, real-time filtering & FPS telemetry",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFCBD5E1)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF00D4FF),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Open Live Camera",
                                        tint = Color(0xFF001F28)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // KPI Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricReadoutCard(
                    label = "Analyses",
                    value = "${summary.totalAnalyses}",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                MetricReadoutCard(
                    label = "Objects",
                    value = "${summary.totalObjectsDetected}",
                    accent = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                MetricReadoutCard(
                    label = "Avg Latency",
                    value = if (summary.avgInferenceMs > 0f) "${summary.avgInferenceMs.toInt()}" else "—",
                    unit = if (summary.avgInferenceMs > 0f) "ms" else "",
                    accent = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Model Auto-Download Status Banner
        if (isDownloadingAll || missingDownloadCount > 0) {
            item {
                val (done, total) = downloadProgress
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(VisionRoutes.MODELS) }
                        .testTag("home_model_download_banner"),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isDownloadingAll) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudDownload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isDownloadingAll) {
                                            "Downloading CV models ($done/$total)…"
                                        } else {
                                            "$missingDownloadCount of $downloadableCount CV models ready to download"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isDownloadingAll) {
                                            "Caching official MediaPipe & LiteRT bundles"
                                        } else {
                                            "Tap to manage or fetch all offline models"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!isDownloadingAll) {
                                TextButton(
                                    onClick = {
                                        scope.launch { container.modelRegistry.downloadAllMissingModels() }
                                    },
                                    modifier = Modifier.testTag("home_download_all_button")
                                ) {
                                    Text("Download")
                                }
                            }
                        }
                        if (isDownloadingAll) {
                            val fraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Vision Modules Grid (2 rows scrollable or 3-col grid)
        item {
            SectionHeader(
                title = "Vision Modules",
                actionText = "View All",
                onAction = { onNavigate(VisionRoutes.LAB) }
            )
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                visionQuickModules.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            ModuleTile(
                                item = item,
                                onClick = { onNavigate(item.route) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }

        // Active Models Horizontal Strip
        item {
            SectionHeader(
                title = "Active Runtime Stack",
                actionText = "Manage",
                onAction = { onNavigate(VisionRoutes.MODELS) }
            )
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(models.take(7), key = { it.id }) { model ->
                    Surface(
                        modifier = Modifier
                            .width(205.dp)
                            .clickable { onNavigate(VisionRoutes.MODELS) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = model.task.displayName.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = model.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${model.status.label} • ${model.inputDimensions}",
                                style = MaterialTheme.typography.labelSmall,
                                color = when (model.status) {
                                    ModelStatus.READY, ModelStatus.DOWNLOADED -> MaterialTheme.colorScheme.secondary
                                    ModelStatus.CLOUD_READY, ModelStatus.DOWNLOADING -> MaterialTheme.colorScheme.primary
                                    ModelStatus.IMPORTED -> MaterialTheme.colorScheme.tertiary
                                    ModelStatus.NOT_INSTALLED -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Analyses
        item {
            SectionHeader(
                title = "Recent Analysis",
                actionText = if (recent.isNotEmpty()) "History" else null,
                onAction = { onNavigate(VisionRoutes.HISTORY) }
            )
        }
        if (recent.isEmpty()) {
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Filter,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Ready for your first scan",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Try Image Processing or OCR with the built-in Sample Desk image.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            items(recent, key = { it.id }) { rec ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(VisionRoutes.HISTORY) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    rec.algorithmName,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                TelemetryPill(
                                    label = rec.moduleType.uppercase(),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                rec.detectionResults,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${rec.processingDurationMs} ms",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(rec.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun ModuleTile(
    item: QuickModuleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(98.dp)
            .clickable(onClick = onClick)
            .testTag("module_tile_${item.route}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Text(
                    text = item.tag,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
