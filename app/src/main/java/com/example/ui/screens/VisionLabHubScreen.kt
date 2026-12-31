package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Filter
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.SportsMartialArts
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.TelemetryPill
import com.example.ui.navigation.VisionRoutes

private data class LabToolEntry(
    val code: String,
    val route: String,
    val title: String,
    val desc: String,
    val engine: String,
    val icon: ImageVector
)

private val labEntries = listOf(
    LabToolEntry("B", VisionRoutes.CAMERA, "Live Camera & Processing", "CameraX preview, front/rear lens, FPS overlay, photo & video capture", "CameraX 1.5", Icons.Outlined.CameraAlt),
    LabToolEntry("C", VisionRoutes.PROCESSING, "Image Processing Lab", "Grayscale, Gaussian, Median, Canny, Otsu Threshold, Histogram Eq, Contours, Morphology", "Kotlin Kernel", Icons.Outlined.Filter),
    LabToolEntry("D", VisionRoutes.CLASSIFICATION, "Image Classification", "Top class labels and confidence score ranking", "ML Kit Labeling", Icons.Outlined.Tag),
    LabToolEntry("E", VisionRoutes.DETECTION, "Object Detection", "Multi-object bounding boxes, counts, and custom YOLO LiteRT slot", "ML Kit + LiteRT", Icons.Outlined.CenterFocusStrong),
    LabToolEntry("F", VisionRoutes.FACE, "Face Analysis & Vault", "Landmarks, contours, head Euler angles, consent-gated AES-256-GCM vault", "ML Kit Face", Icons.Outlined.Face),
    LabToolEntry("G", VisionRoutes.TRACKING, "Multi-Object Tracking", "SORT IoU + velocity tracking, persistent IDs, trajectory paths, counting", "SORT Tracker", Icons.Outlined.MyLocation),
    LabToolEntry("H", VisionRoutes.OCR, "OCR Text Scanner", "Extract text blocks from photos, copy to clipboard, and export", "ML Kit OCR", Icons.Outlined.DocumentScanner),
    LabToolEntry("I", VisionRoutes.POSE, "Pose & Gesture Lab", "33-point skeleton, joint-angle exercise analysis & MediaPipe Hands slot", "ML Kit Pose", Icons.Outlined.SportsMartialArts),
    LabToolEntry("J", VisionRoutes.SEGMENTATION, "Image Segmentation", "Foreground/background mask overlay & pixel area analysis", "ML Kit Selfie", Icons.Outlined.Layers),
    LabToolEntry("K", VisionRoutes.GEMINI, "Gemini Vision Assistant", "Multimodal streaming descriptions, Q&A, and lab summaries", "Firebase AI Logic", Icons.Outlined.AutoAwesome),
    LabToolEntry("L", VisionRoutes.MODELS, "Model Management", "Inspect specs, select active models, import & validate .tflite/.task", "ModelRegistry", Icons.Outlined.Memory),
    LabToolEntry("M", VisionRoutes.ANALYTICS, "Performance Analytics", "Total analyses, objects, confidence, avg latency, FPS charts", "Room + Canvas", Icons.Outlined.Analytics),
    LabToolEntry("N", VisionRoutes.HISTORY, "Database & History", "Searchable Room history records with inspection & deletion", "Room 2.7", Icons.Outlined.History)
)

@Composable
fun VisionLabHubScreen(onNavigate: (String) -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Vision Lab",
            subtitle = "All computer vision & AI modules (B–N)"
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(labEntries, key = { it.route }) { entry ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(entry.route) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = entry.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${entry.code}. ${entry.title}",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            Text(
                                text = entry.desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                            Spacer(Modifier.size(6.dp))
                            TelemetryPill(label = entry.engine, color = MaterialTheme.colorScheme.secondary)
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Open ${entry.title}",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
