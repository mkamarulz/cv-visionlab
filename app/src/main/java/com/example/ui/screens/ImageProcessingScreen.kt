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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.domain.model.FilterParameters
import com.example.domain.model.ImageFilterType
import com.example.domain.model.MorphOperation
import com.example.domain.model.ProcessingOutput
import com.example.ui.components.BeforeAfterSplitView
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import kotlinx.coroutines.launch

@Composable
fun ImageProcessingScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedFilter by remember { mutableStateOf(ImageFilterType.CANNY_EDGE) }
    var params by remember { mutableStateOf(FilterParameters()) }
    var output by remember { mutableStateOf<ProcessingOutput?>(null) }
    var isProcessing by remember { mutableStateOf(false) }
    var sideBySideMode by remember { mutableStateOf(true) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ImageUtils.decodeUri(context, uri, maxDim = 640)?.let { sourceBitmap = it }
            }
        }
    }

    // Default to calibration pattern on first entry so all 8 filters are immediately interactive
    LaunchedEffect(Unit) {
        if (sourceBitmap == null) {
            sourceBitmap = ImageUtils.generateCalibrationPattern(640, 480)
        }
    }

    // Re-run filter automatically whenever source, algorithm, or parameters change
    LaunchedEffect(sourceBitmap, selectedFilter, params) {
        val src = sourceBitmap ?: return@LaunchedEffect
        isProcessing = true
        output = container.imageProcessor.apply(src, selectedFilter, params)
        isProcessing = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Image Processing",
            subtitle = container.imageProcessor.backendName,
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                SourceImageToolbar(
                    onPickPhoto = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onLoadSampleDesk = {
                        scope.launch {
                            ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 640)?.let {
                                sourceBitmap = it
                            }
                        }
                    },
                    onLoadPattern = {
                        sourceBitmap = ImageUtils.generateCalibrationPattern(640, 480)
                    }
                )
            }

            // Comparison Mode Toggle
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sideBySideMode,
                        onClick = { sideBySideMode = true },
                        leadingIcon = { Icon(Icons.Outlined.ViewColumn, null, Modifier.size(16.dp)) },
                        label = { Text("Side by Side") }
                    )
                    FilterChip(
                        selected = !sideBySideMode,
                        onClick = { sideBySideMode = false },
                        leadingIcon = { Icon(Icons.Outlined.Compare, null, Modifier.size(16.dp)) },
                        label = { Text("Split Slider") }
                    )
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(start = 8.dp)
                                .size(22.dp)
                                .align(Alignment.CenterVertically),
                            strokeWidth = 2.dp
                        )
                    }
                }
            }

            // Image Comparison Viewport
            item {
                val src = sourceBitmap
                val out = output
                if (src != null && out != null) {
                    if (sideBySideMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val aspect = (src.width.toFloat() / src.height.toFloat()).coerceIn(0.75f, 1.6f)
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    bitmap = src.asImageBitmap(),
                                    contentDescription = "Original image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.height(4.dp))
                                Text("ORIGINAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Image(
                                    bitmap = out.bitmap.asImageBitmap(),
                                    contentDescription = "Processed image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(aspect)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(selectedFilter.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else {
                        BeforeAfterSplitView(original = src, processed = out.bitmap)
                    }
                }
            }

            // Telemetry Metrics
            item {
                val out = output
                if (out != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricReadoutCard(
                            label = "Duration",
                            value = "${out.durationMs}",
                            unit = "ms",
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        MetricReadoutCard(
                            label = if (selectedFilter == ImageFilterType.CONTOUR_DETECTION) "Contours" else "Resolution",
                            value = if (selectedFilter == ImageFilterType.CONTOUR_DETECTION) "${out.contourCount}" else "${out.bitmap.width}×${out.bitmap.height}",
                            accent = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        out.summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 8 Filter Algorithm Chips
            item {
                Text("Algorithm", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ImageFilterType.entries) { filter ->
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(selectedFilter.shortDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // Dynamic Parameter Controls
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when (selectedFilter) {
                            ImageFilterType.GAUSSIAN_BLUR, ImageFilterType.MEDIAN_FILTER -> {
                                val maxR = if (selectedFilter == ImageFilterType.MEDIAN_FILTER) 3f else 6f
                                Text("Kernel Size: ${params.kernelRadius * 2 + 1}×${params.kernelRadius * 2 + 1}", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = params.kernelRadius.coerceAtMost(maxR.toInt()).toFloat(),
                                    onValueChange = { params = params.copy(kernelRadius = it.toInt()) },
                                    valueRange = 1f..maxR,
                                    steps = (maxR - 2).toInt().coerceAtLeast(0)
                                )
                            }

                            ImageFilterType.CANNY_EDGE, ImageFilterType.CONTOUR_DETECTION -> {
                                Text("Low Threshold: ${params.lowThreshold}", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = params.lowThreshold.toFloat(),
                                    onValueChange = {
                                        val low = it.toInt()
                                        params = params.copy(lowThreshold = low, highThreshold = maxOf(params.highThreshold, low + 20))
                                    },
                                    valueRange = 15f..150f
                                )
                                Text("High Threshold: ${params.highThreshold}", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = params.highThreshold.toFloat(),
                                    onValueChange = { params = params.copy(highThreshold = it.toInt()) },
                                    valueRange = 40f..240f
                                )
                            }

                            ImageFilterType.THRESHOLD -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Auto Otsu Threshold", style = MaterialTheme.typography.bodyMedium)
                                    Switch(
                                        checked = params.useOtsu,
                                        onCheckedChange = { params = params.copy(useOtsu = it) }
                                    )
                                }
                                if (!params.useOtsu) {
                                    Text("Manual Cutoff: ${params.binaryThreshold}", style = MaterialTheme.typography.labelMedium)
                                    Slider(
                                        value = params.binaryThreshold.toFloat(),
                                        onValueChange = { params = params.copy(binaryThreshold = it.toInt()) },
                                        valueRange = 10f..245f
                                    )
                                }
                            }

                            ImageFilterType.MORPHOLOGY -> {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(MorphOperation.entries) { op ->
                                        FilterChip(
                                            selected = params.morphOperation == op,
                                            onClick = { params = params.copy(morphOperation = op) },
                                            label = { Text(op.label) }
                                        )
                                    }
                                }
                                Text("Structuring Kernel: ${params.kernelRadius.coerceAtMost(3) * 2 + 1}×${params.kernelRadius.coerceAtMost(3) * 2 + 1}", style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = params.kernelRadius.coerceAtMost(3).toFloat(),
                                    onValueChange = { params = params.copy(kernelRadius = it.toInt()) },
                                    valueRange = 1f..3f,
                                    steps = 1
                                )
                            }

                            ImageFilterType.GRAYSCALE, ImageFilterType.HISTOGRAM_EQ -> {
                                Text(
                                    "Deterministic transform — no tunable parameters required.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Save to Room Database
            item {
                Button(
                    onClick = {
                        val out = output ?: return@Button
                        scope.launch {
                            val savedPath = ImageUtils.saveCaptureToInternal(context, out.bitmap, "proc")
                            container.analysisRepository.recordAnalysis(
                                moduleType = "Processing",
                                algorithmName = selectedFilter.label,
                                modelName = container.imageProcessor.backendName,
                                detectionResults = out.summary,
                                detectionCount = out.contourCount,
                                processingDurationMs = out.durationMs,
                                imageRef = savedPath
                            )
                            Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = output != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_processing_result_button")
                ) {
                    Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Result to History")
                }
            }
        }
    }
}
