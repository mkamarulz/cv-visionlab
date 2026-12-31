package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.domain.model.AsyncUiState
import com.example.domain.model.SegmentationOutput
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import kotlinx.coroutines.launch

@Composable
fun SegmentationScreen(
    container: VisionLabContainer,
    onOpenModelManager: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<AsyncUiState<SegmentationOutput>>(AsyncUiState.Idle) }

    fun runSeg(bmp: Bitmap) {
        scope.launch {
            state = AsyncUiState.Loading
            runCatching { container.imageSegmenter.segment(bmp) }
                .onSuccess { state = AsyncUiState.Success(it) }
                .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "Segmentation failed") }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { ImageUtils.decodeUri(context, uri, 960)?.let { runSeg(it) } }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Image Segmentation",
            subtitle = container.imageSegmenter.modelName,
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
                            ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 960)?.let { runSeg(it) }
                        }
                    }
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Memory, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Multi-class DeepLabv3+ LiteRT slot is not installed. Foreground/background area mask runs via ML Kit Selfie Segmentation.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenModelManager) { Text("Import") }
                    }
                }
            }

            when (val cur = state) {
                is AsyncUiState.Idle -> item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Pick a portrait or subject photo to generate a cyan alpha segmentation mask and calculate foreground/background area coverage.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Generating segmentation mask…")
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error)
                }
                is AsyncUiState.Success -> {
                    val out = cur.data
                    item {
                        val aspect = (out.overlayBitmap.width.toFloat() / out.overlayBitmap.height.toFloat()).coerceIn(0.65f, 1.8f)
                        Image(
                            bitmap = out.overlayBitmap.asImageBitmap(),
                            contentDescription = "Segmentation mask overlay",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(aspect)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Foreground", "${"%.1f".format(out.foregroundPercent)}", "%", MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Background", "${"%.1f".format(out.backgroundPercent)}", "%", MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Latency", "${out.durationMs}", "ms", MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text("AREA RATIO", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(6.dp))
                                LinearProgressIndicator(
                                    progress = { (out.foregroundPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))
                                )
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    container.analysisRepository.recordAnalysis(
                                        moduleType = "Segment",
                                        algorithmName = "Foreground Segmentation Mask",
                                        modelName = out.modelName,
                                        detectionResults = "Foreground ${"%.1f".format(out.foregroundPercent)}% / Background ${"%.1f".format(out.backgroundPercent)}%",
                                        processingDurationMs = out.durationMs
                                    )
                                    Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Segmentation Result")
                        }
                    }
                }
            }
        }
    }
}
