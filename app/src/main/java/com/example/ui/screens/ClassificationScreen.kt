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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.domain.model.ClassificationOutput
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import kotlinx.coroutines.launch

@Composable
fun ClassificationScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var state by remember { mutableStateOf<AsyncUiState<ClassificationOutput>>(AsyncUiState.Idle) }

    fun classify(target: Bitmap) {
        bitmap = target
        scope.launch {
            state = AsyncUiState.Loading
            runCatching { container.imageClassifier.classify(target) }
                .onSuccess { state = AsyncUiState.Success(it) }
                .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "Classification failed") }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { ImageUtils.decodeUri(context, uri, 960)?.let { classify(it) } }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Image Classification",
            subtitle = container.imageClassifier.modelName,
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
                            ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 960)?.let { classify(it) }
                        }
                    }
                )
            }
            bitmap?.let { bmp ->
                item {
                    val aspect = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.75f, 1.8f)
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Image to classify",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(aspect)
                            .clip(RoundedCornerShape(16.dp))
                    )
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
                            "Select a photo from Gallery or tap Sample to run on-device ML Kit image labeling.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Running on-device classification…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
                is AsyncUiState.Success -> {
                    val res = cur.data
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Labels", "${res.labels.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Latency", "${res.durationMs}", "ms", MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                        }
                    }
                    if (res.labels.isEmpty()) {
                        item { Text("No labels exceeded the 35% confidence threshold.", style = MaterialTheme.typography.bodyMedium) }
                    } else {
                        items(res.labels) { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(item.label, style = MaterialTheme.typography.titleSmall)
                                        Text("${(item.confidence * 100).toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    LinearProgressIndicator(
                                        progress = { item.confidence.coerceIn(0f, 1f) },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }
                        }
                        item {
                            Button(
                                onClick = {
                                    scope.launch {
                                        val top = res.labels.take(4).joinToString { "${it.label} (${(it.confidence * 100).toInt()}%)" }
                                        val avg = res.labels.map { it.confidence }.average().toFloat()
                                        container.analysisRepository.recordAnalysis(
                                            moduleType = "Classify",
                                            algorithmName = "Image Labeling",
                                            modelName = res.modelName,
                                            detectionResults = top,
                                            detectionCount = res.labels.size,
                                            avgConfidence = avg,
                                            processingDurationMs = res.durationMs
                                        )
                                        Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save Classification to History")
                            }
                        }
                    }
                }
            }
        }
    }
}
