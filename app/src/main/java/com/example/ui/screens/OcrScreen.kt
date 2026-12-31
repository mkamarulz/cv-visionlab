package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.domain.model.AsyncUiState
import com.example.domain.model.DetectedBox
import com.example.domain.model.OcrOutput
import com.example.ui.components.DetectionOverlayImage
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import kotlinx.coroutines.launch

@Composable
fun OcrScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var state by remember { mutableStateOf<AsyncUiState<OcrOutput>>(AsyncUiState.Idle) }

    fun scan(target: Bitmap) {
        bitmap = target
        scope.launch {
            state = AsyncUiState.Loading
            runCatching { container.textRecognizer.recognize(target) }
                .onSuccess { state = AsyncUiState.Success(it) }
                .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "OCR failed") }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { ImageUtils.decodeUri(context, uri, 1280)?.let { scan(it) } }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "OCR Text Scanner",
            subtitle = container.textRecognizer.modelName,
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
                            ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 1280)?.let { scan(it) }
                        }
                    }
                )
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
                            "Tap Sample to extract real text from the built-in engineering notebook image, or choose a photo from Gallery.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Recognizing text blocks…")
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error)
                }
                is AsyncUiState.Success -> {
                    val out = cur.data
                    bitmap?.let { bmp ->
                        item {
                            val boxes = out.blocks.mapIndexed { idx, b ->
                                DetectedBox(label = "Block ${idx + 1}", confidence = 1f, bounds = b.bounds)
                            }
                            DetectionOverlayImage(bitmap = bmp, boxes = boxes)
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Blocks", "${out.blocks.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Chars", "${out.fullText.length}", accent = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Latency", "${out.durationMs}", "ms", MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = out.fullText.ifBlank { "No readable text found in image." },
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .padding(14.dp)
                                    .testTag("ocr_extracted_text")
                            )
                        }
                    }
                    if (out.fullText.isNotBlank()) {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("VisionLab OCR", out.fullText))
                                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.weight(1f).testTag("ocr_copy_button")
                                ) {
                                    Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, out.fullText)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Export extracted text"))
                                    },
                                    modifier = Modifier.weight(1f).testTag("ocr_export_button")
                                ) {
                                    Icon(Icons.Outlined.Share, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export")
                                }
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = {
                                scope.launch {
                                    container.analysisRepository.recordAnalysis(
                                        moduleType = "OCR",
                                        algorithmName = "Latin Text Recognition",
                                        modelName = out.modelName,
                                        detectionResults = out.fullText.take(180).ifBlank { "No text found" },
                                        detectionCount = out.blocks.size,
                                        processingDurationMs = out.durationMs
                                    )
                                    Toast.makeText(context, "Saved to Room history", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Save, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save OCR Result")
                        }
                    }
                }
            }
        }
    }
}
