package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VisionLabContainer
import com.example.data.local.AnalysisEntity
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.TelemetryPill
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    container: VisionLabContainer,
    onBack: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val allRecords by container.analysisRepository.allRecords
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var query by remember { mutableStateOf("") }
    var selectedModule by remember { mutableStateOf("All") }
    var inspected by remember { mutableStateOf<AnalysisEntity?>(null) }
    var confirmClear by remember { mutableStateOf(false) }

    val modules = remember(allRecords) {
        listOf("All") + allRecords.map { it.moduleType }.distinct().sorted()
    }
    val filtered = remember(allRecords, query, selectedModule) {
        allRecords.filter { rec ->
            val modMatch = selectedModule == "All" || rec.moduleType == selectedModule
            val qMatch = query.isBlank() ||
                rec.algorithmName.contains(query, ignoreCase = true) ||
                rec.detectionResults.contains(query, ignoreCase = true) ||
                rec.modelName.contains(query, ignoreCase = true)
            modMatch && qMatch
        }
    }

    inspected?.let { rec ->
        val fmt = SimpleDateFormat("MMM d, yyyy • HH:mm:ss", Locale.getDefault())
        AlertDialog(
            onDismissRequest = { inspected = null },
            title = { Text(rec.algorithmName) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ID: #${rec.id} • ${rec.moduleType}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("Time: ${fmt.format(Date(rec.timestamp))}", style = MaterialTheme.typography.bodySmall)
                    Text("Model: ${rec.modelName}", style = MaterialTheme.typography.bodySmall)
                    Text("Duration: ${rec.processingDurationMs} ms • Detections: ${rec.detectionCount}", style = MaterialTheme.typography.bodySmall)
                    if (!rec.imageRef.isNullOrBlank()) {
                        Text("Image Ref: ${rec.imageRef.substringAfterLast('/')}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(rec.detectionResults, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspected = null }) { Text("Close") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            container.analysisRepository.deleteById(rec.id)
                            inspected = null
                        }
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            }
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear Analysis History?") },
            text = { Text("This permanently deletes all ${allRecords.size} local Room database records.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            container.analysisRepository.clearAll()
                            confirmClear = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete All") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "History",
            subtitle = "${allRecords.size} local Room records",
            onBack = onBack,
            actions = {
                if (allRecords.isNotEmpty()) {
                    IconButton(
                        onClick = { confirmClear = true },
                        modifier = Modifier.testTag("clear_history_button")
                    ) {
                        Icon(Icons.Outlined.DeleteSweep, contentDescription = "Clear all history", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )
        Column(Modifier.padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                placeholder = { Text("Search algorithm, model, or result…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(modules) { mod ->
                    FilterChip(
                        selected = selectedModule == mod,
                        onClick = { selectedModule = mod },
                        label = { Text(mod) }
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (filtered.isEmpty()) {
            EmptyStatePanel(
                icon = Icons.Outlined.History,
                title = "No Records Found",
                description = if (allRecords.isEmpty()) "Run any VisionLab module and save results to store them locally in Room."
                else "No history entries match your current filter."
            )
        } else {
            val timeFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filtered, key = { it.id }) { rec ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { inspected = rec }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(rec.algorithmName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    TelemetryPill(label = rec.moduleType.uppercase(), color = MaterialTheme.colorScheme.primary)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    rec.detectionResults,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "#${rec.id} • ${rec.processingDurationMs} ms • ${timeFmt.format(Date(rec.timestamp))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            IconButton(onClick = { scope.launch { container.analysisRepository.deleteById(rec.id) } }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete record", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}
