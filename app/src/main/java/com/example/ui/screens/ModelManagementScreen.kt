package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VisionLabContainer
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.ModelStatus
import com.example.ui.components.ModelStatusBadge
import com.example.ui.components.ModuleTopBar
import com.example.vision.models.ModelImportResult
import com.example.vision.models.ModelRegistry
import kotlinx.coroutines.launch

@Composable
fun ModelManagementScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val models by container.modelRegistry.models.collectAsStateWithLifecycle()
    val downloadStates by container.modelRegistry.downloadStates.collectAsStateWithLifecycle()
    val isDownloadingAll by container.modelRegistry.isDownloadingAll.collectAsStateWithLifecycle()
    val downloadProgress by container.modelRegistry.downloadProgress.collectAsStateWithLifecycle()
    val autoDownloadEnabled by container.settingsRepository.autoDownloadModels
        .collectAsStateWithLifecycle(initialValue = true)
    val activeMap by container.settingsRepository.activeModelMap
        .collectAsStateWithLifecycle(initialValue = emptyMap())

    val downloadableModels = models.filter { it.isDownloadable }
    val downloadedCount = downloadableModels.count { it.status == ModelStatus.DOWNLOADED }
    val missingCount = downloadableModels.size - downloadedCount
    val totalCatalogSize = ModelRegistry.formatSize(container.modelRegistry.totalDownloadableBytes())

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = container.modelRegistry.importModel(uri)) {
                    is ModelImportResult.Success -> {
                        container.settingsRepository.setActiveModel(result.spec.task, result.spec.id)
                        Toast.makeText(context, "Imported & verified: ${result.spec.name}", Toast.LENGTH_LONG).show()
                    }
                    is ModelImportResult.Rejected -> {
                        Toast.makeText(context, "Rejected: ${result.reason}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Model Management",
            subtitle = "${models.size} slots • $downloadedCount/${downloadableModels.size} official models cached",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Auto-download & batch sync control card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Auto-download all models",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Automatically fetch missing official MediaPipe & LiteRT models ($totalCatalogSize total) on app launch.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = autoDownloadEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        container.settingsRepository.setAutoDownloadModels(enabled)
                                        if (enabled && container.modelRegistry.missingDownloadableModels().isNotEmpty()) {
                                            container.modelRegistry.downloadAllMissingModels()
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("auto_download_switch")
                            )
                        }

                        if (isDownloadingAll) {
                            val (done, total) = downloadProgress
                            val fraction = if (total > 0) done.toFloat() / total.toFloat() else 0f
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Downloading official models…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "$done / $total",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Button(
                            onClick = {
                                scope.launch {
                                    val count = container.modelRegistry.downloadAllMissingModels()
                                    val msg = if (count > 0) {
                                        "Downloaded $count model(s) successfully"
                                    } else {
                                        "All models already downloaded or offline"
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isDownloadingAll && missingCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("download_all_models_button")
                        ) {
                            if (isDownloadingAll) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Downloading Models…")
                            } else {
                                Icon(Icons.Outlined.CloudDownload, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (missingCount > 0) {
                                        "Download All Missing Models ($missingCount)"
                                    } else {
                                        "All Official Models Downloaded"
                                    }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("import_model_button")
                        ) {
                            Icon(Icons.Outlined.FileUpload, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import Custom Model (.tflite / .task / .onnx)")
                        }
                    }
                }
            }

            items(models, key = { it.id }) { spec ->
                val isSelected = activeMap[spec.task] == spec.id
                val dlState = downloadStates[spec.id] ?: ModelDownloadState.Idle
                val canSelect = spec.status != ModelStatus.NOT_INSTALLED && spec.status != ModelStatus.DOWNLOADING
                val canDeleteLocal = (!spec.isBuiltIn && spec.filePath != null) ||
                    (spec.isDownloadable && spec.status == ModelStatus.DOWNLOADED)

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        if (isSelected) 1.5.dp else 1.dp,
                        if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(spec.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    spec.task.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ModelStatusBadge(spec.status)
                        }
                        Spacer(Modifier.height(8.dp))
                        val sizeNote = if (spec.isDownloadable && spec.expectedSizeBytes > 0L) {
                            "  •  ${ModelRegistry.formatSize(spec.expectedSizeBytes)}"
                        } else {
                            ""
                        }
                        Text(
                            "Version: ${spec.version}  •  Runtime: ${spec.runtime}\nInput: ${spec.inputDimensions}$sizeNote",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (spec.notes.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                spec.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Per-model download progress / status feedback
                        when (dlState) {
                            is ModelDownloadState.Queued -> {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Queued for automatic download…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            is ModelDownloadState.Downloading -> {
                                Spacer(Modifier.height(8.dp))
                                val pct = (dlState.progress * 100).toInt()
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${ModelRegistry.formatSize(dlState.bytesRead)} / ${ModelRegistry.formatSize(dlState.totalBytes)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "$pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { dlState.progress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            is ModelDownloadState.Failed -> {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Download failed: ${dlState.error}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                            else -> Unit
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when {
                                canSelect -> {
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                container.settingsRepository.setActiveModel(spec.task, spec.id)
                                                Toast.makeText(
                                                    context,
                                                    "Active ${spec.task.displayName}: ${spec.name}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Outlined.CheckCircle,
                                                null,
                                                Modifier.size(16.dp),
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("Active")
                                        } else {
                                            Text("Select Active")
                                        }
                                    }
                                }
                                spec.isDownloadable && (dlState is ModelDownloadState.Downloading || dlState is ModelDownloadState.Queued) -> {
                                    Text(
                                        "Downloading to device…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                spec.isDownloadable -> {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                when (val res = container.modelRegistry.downloadModel(spec)) {
                                                    is ModelImportResult.Success -> {
                                                        Toast.makeText(
                                                            context,
                                                            "Downloaded ${res.spec.name}",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                    is ModelImportResult.Rejected -> {
                                                        Toast.makeText(
                                                            context,
                                                            "Failed: ${res.reason}",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("download_model_${spec.id}")
                                    ) {
                                        Icon(
                                            if (dlState is ModelDownloadState.Failed) Icons.Outlined.Refresh else Icons.Outlined.Download,
                                            null,
                                            Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            if (dlState is ModelDownloadState.Failed) {
                                                "Retry"
                                            } else {
                                                "Download (${ModelRegistry.formatSize(spec.expectedSizeBytes)})"
                                            }
                                        )
                                    }
                                }
                                else -> {
                                    Text(
                                        "Manual import required",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }

                            if (canDeleteLocal) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            if (spec.isDownloadable) {
                                                container.modelRegistry.deleteDownloadedModel(spec)
                                            } else {
                                                container.modelRegistry.removeImportedModel(spec)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("delete_model_${spec.id}")
                                ) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete local model",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
