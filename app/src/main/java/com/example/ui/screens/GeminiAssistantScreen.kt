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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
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
import com.example.domain.model.ChatTurn
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SourceImageToolbar
import com.example.ui.components.TelemetryPill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch

@Composable
fun GeminiAssistantScreen(
    container: VisionLabContainer,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var promptInput by remember { mutableStateOf("") }
    var isGenerating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var nextId by remember { mutableLongStateOf(1L) }
    val turns = remember { mutableStateListOf<ChatTurn>() }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                ImageUtils.decodeUri(context, uri, 1024)?.let { selectedBitmap = it }
            }
        }
    }

    fun sendPrompt(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || isGenerating) return
        errorMessage = null
        val historyPairs = turns.filter { !it.isStreaming }.map { it.isUser to it.text }
        val userId = nextId++
        val modelId = nextId++
        turns.add(ChatTurn(userId, isUser = true, text = trimmed))
        turns.add(ChatTurn(modelId, isUser = false, text = "", isStreaming = true))
        promptInput = ""
        isGenerating = true

        scope.launch {
            val start = System.nanoTime()
            try {
                var latestText = ""
                container.aiAssistant.analyzeImageStream(
                    bitmap = selectedBitmap,
                    prompt = trimmed,
                    historyPairs = historyPairs
                ).collect { streamed ->
                    latestText = streamed
                    val idx = turns.indexOfFirst { it.id == modelId }
                    if (idx >= 0) {
                        turns[idx] = turns[idx].copy(text = streamed, isStreaming = true)
                    }
                }
                val idx = turns.indexOfFirst { it.id == modelId }
                if (idx >= 0) {
                    turns[idx] = turns[idx].copy(text = latestText, isStreaming = false)
                }
                val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
                container.analysisRepository.recordAnalysis(
                    moduleType = "Gemini AI",
                    algorithmName = "Multimodal Vision Q&A",
                    modelName = container.aiAssistant.primaryModelName,
                    detectionResults = latestText.take(180),
                    processingDurationMs = ms
                )
            } catch (e: TimeoutCancellationException) {
                turns.removeAll { it.id == modelId && it.text.isBlank() }
                errorMessage = "Gemini timed out after fallback attempt. Please try again."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                turns.removeAll { it.id == modelId && it.text.isBlank() }
                errorMessage = e.localizedMessage ?: "Gemini request failed."
            } finally {
                isGenerating = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
    ) {
        ModuleTopBar(
            title = "Gemini Assistant",
            subtitle = "Firebase AI Logic • ${container.aiAssistant.primaryModelName}",
            onBack = onBack,
            actions = {
                TelemetryPill(label = "APP CHECK", color = MaterialTheme.colorScheme.secondary)
            }
        )

        // Image Attachment Controls
        Column(Modifier.padding(horizontal = 16.dp)) {
            SourceImageToolbar(
                onPickPhoto = {
                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onLoadSampleDesk = {
                    scope.launch {
                        ImageUtils.decodeDrawable(context, R.drawable.sample_vision_desk, 1024)?.let {
                            selectedBitmap = it
                        }
                    }
                }
            )
            selectedBitmap?.let { bmp ->
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Attached image for Gemini",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Attached Vision Input", style = MaterialTheme.typography.titleSmall)
                            Text("${bmp.width}×${bmp.height} px • JPEG optimized", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { selectedBitmap = null }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Remove attached image")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Chat Feed
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (turns.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.AutoAwesome,
                        title = "Ask Gemini About Any Image",
                        description = "Attach a photo or load Sample Desk, then ask Gemini to describe the scene, explain detected objects, or summarize findings."
                    )
                }
            }
            items(turns, key = { it.id }) { turn ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (turn.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        modifier = Modifier.widthIn(max = 310.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (turn.isUser) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (turn.isUser) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant
                        )
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            if (turn.text.isEmpty() && turn.isStreaming) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Text("Analyzing with Gemini…", style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                Text(
                                    text = turn.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (turn.isUser) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (!turn.isUser && !turn.isStreaming && turn.text.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            container.analysisRepository.recordAnalysis(
                                                moduleType = "Gemini AI",
                                                algorithmName = "Saved AI Summary",
                                                modelName = container.aiAssistant.primaryModelName,
                                                detectionResults = turn.text.take(240)
                                            )
                                            Toast.makeText(context, "Summary saved to Room", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                ) {
                                    Icon(Icons.Outlined.Save, contentDescription = "Save AI summary", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            errorMessage?.let { err ->
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }

        // Quick Prompt Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val presets = listOf(
                "Describe this image",
                "List objects & layout",
                "Read any visible text",
                "Best CV filter for this?"
            )
            items(presets) { preset ->
                AssistChip(
                    onClick = { sendPrompt(preset) },
                    enabled = !isGenerating,
                    label = { Text(preset, style = MaterialTheme.typography.labelMedium) }
                )
            }
        }

        // Input Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = promptInput,
                onValueChange = { promptInput = it },
                placeholder = { Text("Ask about this image or CV concept…") },
                singleLine = false,
                maxLines = 3,
                modifier = Modifier
                    .weight(1f)
                    .testTag("gemini_prompt_input")
            )
            IconButton(
                onClick = { sendPrompt(promptInput) },
                enabled = !isGenerating && promptInput.isNotBlank(),
                modifier = Modifier.testTag("gemini_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send prompt",
                    tint = if (promptInput.isNotBlank() && !isGenerating) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
