package com.example.domain.interfaces

import android.graphics.Bitmap
import com.example.domain.model.ClassificationOutput
import com.example.domain.model.DetectedBox
import com.example.domain.model.DetectionOutput
import com.example.domain.model.FaceAnalysisOutput
import com.example.domain.model.FilterParameters
import com.example.domain.model.ImageFilterType
import com.example.domain.model.OcrOutput
import com.example.domain.model.PoseOutput
import com.example.domain.model.ProcessingOutput
import com.example.domain.model.SegmentationOutput
import com.example.domain.model.TrackingSnapshot
import kotlinx.coroutines.flow.Flow

/**
 * Pluggable inference and processing interfaces so algorithms and runtimes
 * (OpenCV native SDK, LiteRT/YOLO, MediaPipe Tasks, ML Kit) can be swapped
 * without modifying presentation code.
 */
interface ImageProcessor {
    val backendName: String
    suspend fun apply(
        source: Bitmap,
        filter: ImageFilterType,
        params: FilterParameters = FilterParameters()
    ): ProcessingOutput
}

interface ImageClassifier {
    val modelName: String
    suspend fun classify(bitmap: Bitmap): ClassificationOutput
}

interface ObjectDetector {
    val modelName: String
    suspend fun detect(bitmap: Bitmap, streamMode: Boolean = false): DetectionOutput
}

interface FaceAnalyzer {
    val modelName: String
    suspend fun analyze(bitmap: Bitmap): FaceAnalysisOutput
}

interface ObjectTracker {
    val algorithmName: String
    fun update(detections: List<DetectedBox>): TrackingSnapshot
    fun reset()
}

interface TextRecognizerEngine {
    val modelName: String
    suspend fun recognize(bitmap: Bitmap): OcrOutput
}

interface PoseEstimator {
    val modelName: String
    suspend fun estimate(bitmap: Bitmap): PoseOutput
}

interface ImageSegmenter {
    val modelName: String
    suspend fun segment(bitmap: Bitmap): SegmentationOutput
}

interface AiVisionAssistant {
    val primaryModelName: String
    fun analyzeImageStream(
        bitmap: Bitmap?,
        prompt: String,
        historyPairs: List<Pair<Boolean, String>> = emptyList()
    ): Flow<String>
}
