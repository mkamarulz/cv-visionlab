package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.VisionLabContainer
import com.example.domain.model.AnalyticsSummary
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.SectionHeader

@Composable
fun AnalyticsScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val summary by container.analysisRepository.analyticsSummary
        .collectAsStateWithLifecycle(initialValue = AnalyticsSummary())
    val moduleStats by container.analysisRepository.moduleStats
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val records by container.analysisRepository.allRecords
        .collectAsStateWithLifecycle(initialValue = emptyList())

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Analytics",
            subtitle = "Live Room telemetry & inference benchmarks",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricReadoutCard("Total Runs", "${summary.totalAnalyses}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                    MetricReadoutCard("Objects", "${summary.totalObjectsDetected}", accent = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricReadoutCard(
                        "Avg Conf",
                        if (summary.avgConfidence > 0f) "${(summary.avgConfidence * 100).toInt()}" else "—",
                        if (summary.avgConfidence > 0f) "%" else "",
                        MaterialTheme.colorScheme.secondary,
                        Modifier.weight(1f)
                    )
                    MetricReadoutCard(
                        "Avg Time",
                        if (summary.avgInferenceMs > 0f) "${summary.avgInferenceMs.toInt()}" else "—",
                        if (summary.avgInferenceMs > 0f) "ms" else "",
                        MaterialTheme.colorScheme.tertiary,
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricReadoutCard(
                        "Avg FPS",
                        if (summary.avgFps > 0f) "${"%.1f".format(summary.avgFps)}" else "—",
                        accent = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricReadoutCard(
                        "Peak FPS",
                        if (summary.peakFps > 0f) "${"%.1f".format(summary.peakFps)}" else "—",
                        accent = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (records.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Analytics,
                        title = "No Telemetry Data Yet",
                        description = "Save analyses from Camera, Image Processing, Detection, OCR, or Gemini to populate real performance charts."
                    )
                }
            } else {
                // Latency Bar Chart (Compose Canvas)
                item {
                    SectionHeader(title = "Recent Inference Latency (ms)")
                    Spacer(Modifier.height(6.dp))
                    val sample = records.take(12).reversed()
                    val maxMs = (sample.maxOfOrNull { it.processingDurationMs } ?: 1L).coerceAtLeast(1L).toFloat()
                    val barColor = MaterialTheme.colorScheme.primary
                    val gridColor = MaterialTheme.colorScheme.outlineVariant
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .padding(16.dp)
                        ) {
                            // Subtle baseline grid lines
                            for (g in 0..2) {
                                val gy = size.height * (g / 2f)
                                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx())
                            }
                            val slotW = size.width / sample.size.coerceAtLeast(1)
                            val barW = (slotW * 0.62f).coerceAtLeast(6f)
                            sample.forEachIndexed { idx, rec ->
                                val ratio = (rec.processingDurationMs.toFloat() / maxMs).coerceIn(0.05f, 1f)
                                val bh = size.height * ratio
                                val x = idx * slotW + (slotW - barW) / 2f
                                drawRoundRect(
                                    color = barColor,
                                    topLeft = Offset(x, size.height - bh),
                                    size = Size(barW, bh),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                        }
                    }
                }

                item { SectionHeader(title = "Module Breakdown") }
                val maxCount = (moduleStats.maxOfOrNull { it.count } ?: 1).coerceAtLeast(1).toFloat()
                items(moduleStats, key = { it.moduleType }) { stat ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(stat.moduleType, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${stat.count} runs • ${stat.avgMs.toInt()} ms avg",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (stat.count / maxCount).coerceIn(0.05f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}
