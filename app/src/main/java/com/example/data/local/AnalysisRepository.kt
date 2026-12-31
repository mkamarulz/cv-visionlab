package com.example.data.local

import com.example.domain.model.AnalyticsSummary
import com.example.domain.model.ModulePerformanceStat
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AnalysisRepository(private val dao: AnalysisDao) {

    val allRecords: Flow<List<AnalysisEntity>> = dao.observeAll()

    fun recentRecords(limit: Int = 5): Flow<List<AnalysisEntity>> = dao.observeRecent(limit)

    fun recordsByModule(moduleType: String): Flow<List<AnalysisEntity>> =
        dao.observeByModule(moduleType)

    val analyticsSummary: Flow<AnalyticsSummary> = allRecords.map { list ->
        if (list.isEmpty()) {
            AnalyticsSummary()
        } else {
            val confidenceEntries = list.filter { it.avgConfidence > 0f }
            val fpsEntries = list.filter { it.fps > 0f }
            AnalyticsSummary(
                totalAnalyses = list.size,
                totalObjectsDetected = list.sumOf { it.detectionCount },
                avgConfidence = if (confidenceEntries.isEmpty()) 0f
                else confidenceEntries.map { it.avgConfidence }.average().toFloat(),
                avgInferenceMs = list.map { it.processingDurationMs }.average().toFloat(),
                avgFps = if (fpsEntries.isEmpty()) 0f
                else fpsEntries.map { it.fps }.average().toFloat(),
                peakFps = fpsEntries.maxOfOrNull { it.fps } ?: 0f
            )
        }
    }

    val moduleStats: Flow<List<ModulePerformanceStat>> = allRecords.map { list ->
        list.groupBy { it.moduleType }
            .map { (module, items) ->
                val confItems = items.filter { it.avgConfidence > 0f }
                ModulePerformanceStat(
                    moduleType = module,
                    count = items.size,
                    avgMs = items.map { it.processingDurationMs }.average().toFloat(),
                    avgConfidence = if (confItems.isEmpty()) 0f
                    else confItems.map { it.avgConfidence }.average().toFloat()
                )
            }
            .sortedByDescending { it.count }
    }

    suspend fun recordAnalysis(
        moduleType: String,
        algorithmName: String,
        modelName: String,
        detectionResults: String,
        detectionCount: Int = 0,
        avgConfidence: Float = 0f,
        processingDurationMs: Long = 0L,
        fps: Float = if (processingDurationMs > 0L) (1000f / processingDurationMs).coerceAtMost(120f) else 0f,
        imageRef: String? = null
    ): Long {
        return dao.insert(
            AnalysisEntity(
                imageRef = imageRef,
                moduleType = moduleType,
                algorithmName = algorithmName,
                modelName = modelName,
                detectionResults = detectionResults,
                detectionCount = detectionCount,
                avgConfidence = avgConfidence,
                processingDurationMs = processingDurationMs,
                fps = fps
            )
        )
    }

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.deleteAll()
}
