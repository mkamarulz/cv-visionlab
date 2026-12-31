package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "analysis_records")
data class AnalysisEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val imageRef: String? = null,
    val moduleType: String,
    val algorithmName: String,
    val modelName: String,
    val detectionResults: String,
    val detectionCount: Int = 0,
    val avgConfidence: Float = 0f,
    val processingDurationMs: Long = 0L,
    val fps: Float = 0f
)
