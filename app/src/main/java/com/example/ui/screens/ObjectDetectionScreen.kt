package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.domain.model.AsyncUiState
import com.example.domain.model.DetectionOutput
import com.example.ui.components.DetectionOverlayImage
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import com.example.ui.components.TelemetryPill
import kotlinx.coroutines.launch

@Composable
fun ObjectDetectionScreen(
    container: VisionLabContainer,
    onOpenModelManager: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var state by remember { mutableStateOf<AsyncUiState<DetectionOutput>>(AsyncUiState.Idle) }

    fun runDetection(target: Bitmap) {
        bitmap = target
        scope.launch {
            state = AsyncUiState.Loading
            runCatching { container.objectDetector.detect(target, streamMode = false) }
                .onSuccess { state = AsyncUiState.Success(it) }
                .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "Detection failed") }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { ImageUtils.decodeUri(context, uri, 960)?.let { runDetection(it) } }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Object Detection",
            subtitle = container.objectDetector.modelName,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SourceImageToolbar(
                    onPickPhoto = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onLoadSampleDesk = {
                        scope.launch {
                            ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 960)?.let { runDetection(it) }
                        }
                    }
                )
            }

            // Explicit honest status banner for optional YOLO LiteRT slot
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Memory, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "YOLO11n LiteRT slot is not installed. Using live on-device ML Kit Object Detector.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenModelManager) {
                            Text("Import")
                        }
                    }
                }
            }

            when (val cur = state) {
                is AsyncUiState.Idle -> item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            "Select an image or load the Sample Desk photo to detect objects and draw bounding boxes.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Localizing objects…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error)
                }
                is AsyncUiState.Success -> {
                    val out = cur.data
                    bitmap?.let { bmp ->
                        item { DetectionOverlayImage(bitmap = bmp, boxes = out.detections) }
                    }
                    item {
                        val avgConf = if (out.detections.isEmpty()) 0f else out.detections.map { it.confidence }.average().toFloat()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Detected", "${out.detections.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Avg Conf", if (avgConf > 0) "${(avgConf * 100).toInt()}" else "—", if (avgConf > 0) "%" else "", MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Latency", "${out.durationMs}", "ms", MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                        }
                    }
                    itemsIndexed(out.detections) { idx, det ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("#${idx + 1} ${det.label}", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Box [${det.bounds.left.toInt()}, ${det.bounds.top.toInt()}, ${det.bounds.right.toInt()}, ${det.bounds.bottom.toInt()}]",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TelemetryPill(label = "${(det.confidence * 100).toInt()}%", color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    val summary = if (out.detections.isEmpty()) "0 objects detected"
                                    else out.detections.joinToString { "${it.label} (${(it.confidence * 100).toInt()}%)" }
                                    val avgConf = if (out.detections.isEmpty()) 0f else out.detections.map { it.confidence }.average().toFloat()
                                    container.analysisRepository.recordAnalysis(
                                        moduleType = "Detection",
                                        algorithmName = "Object Detection",
                                        modelName = out.modelName,
                                        detectionResults = summary,
                                        detectionCount = out.detections.size,
                                        avgConfidence = avgConf,
                                        processingDurationMs = out.durationMs
                                    )
                                    Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Detection Result")
                        }
                    }
                }
            }
        }
    }
}
