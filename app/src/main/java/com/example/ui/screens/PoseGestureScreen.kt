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
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.domain.model.AsyncUiState
import com.example.domain.model.PoseOutput
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.PoseOverlayImage
import kotlinx.coroutines.launch

@Composable
fun PoseGestureScreen(
    container: VisionLabContainer,
    onOpenModelManager: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var state by remember { mutableStateOf<AsyncUiState<PoseOutput>>(AsyncUiState.Idle) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = ImageUtils.decodeUri(context, uri, 960) ?: return@launch
                bitmap = bmp
                state = AsyncUiState.Loading
                runCatching { container.poseEstimator.estimate(bmp) }
                    .onSuccess { state = AsyncUiState.Success(it) }
                    .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "Pose estimation failed") }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Pose & Gesture",
            subtitle = container.poseEstimator.modelName,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick Full-Body Photo for Pose Analysis")
                }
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
                            "MediaPipe Hands (.task) is not installed. Body skeleton & joint-angle cues run live via ML Kit Pose.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onOpenModelManager) { Text("Models") }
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
                            "Select a photo showing a person to extract 33 skeletal keypoints, elbow/knee angles, and exercise posture cues.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Estimating body landmarks…")
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error)
                }
                is AsyncUiState.Success -> {
                    val out = cur.data
                    bitmap?.let { bmp ->
                        item { PoseOverlayImage(bitmap = bmp, pose = out) }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Keypoints", "${out.landmarks.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Elbow", out.elbowAngleDeg?.let { "${it.toInt()}°" } ?: "—", accent = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Knee", out.kneeAngleDeg?.let { "${it.toInt()}°" } ?: "—", accent = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text("EXERCISE ANALYSIS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(out.postureCue, style = MaterialTheme.typography.titleSmall)
                                Text("Inference time: ${out.durationMs} ms", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    container.analysisRepository.recordAnalysis(
                                        moduleType = "Pose",
                                        algorithmName = "Body Pose Landmarks",
                                        modelName = out.modelName,
                                        detectionResults = out.postureCue,
                                        detectionCount = out.landmarks.size,
                                        processingDurationMs = out.durationMs
                                    )
                                    Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Pose Analysis")
                        }
                    }
                }
            }
        }
    }
}
