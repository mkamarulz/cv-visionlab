package com.example.domain.model

import android.graphics.Bitmap
import android.graphics.RectF

enum class ImageFilterType(val label: String, val shortDesc: String) {
    GRAYSCALE("Grayscale", "Weighted luminance conversion (BT.601)"),
    GAUSSIAN_BLUR("Gaussian Blur", "Separable 2D smoothing kernel"),
    MEDIAN_FILTER("Median Filter", "Salt-and-pepper impulse denoising"),
    CANNY_EDGE("Canny Edge", "Sobel + NMS + hysteresis edge map"),
    THRESHOLD("Threshold", "Binary or Otsu adaptive segmentation"),
    HISTOGRAM_EQ("Histogram Eq", "CDF luminance contrast equalization"),
    CONTOUR_DETECTION("Contours", "Edge boundary & box extraction"),
    MORPHOLOGY("Morphology", "Erode, dilate, open, or close ops")
}

enum class MorphOperation(val label: String) {
    ERODE("Erode"),
    DILATE("Dilate"),
    OPEN("Open"),
    CLOSE("Close")
}

data class FilterParameters(
    val kernelRadius: Int = 2,
    val lowThreshold: Int = 45,
    val highThreshold: Int = 110,
    val binaryThreshold: Int = 128,
    val useOtsu: Boolean = true,
    val morphOperation: MorphOperation = MorphOperation.DILATE
)

data class ContourBox(
    val bounds: RectF,
    val pixelCount: Int
)

data class ProcessingOutput(
    val bitmap: Bitmap,
    val durationMs: Long,
    val contourCount: Int = 0,
    val contours: List<ContourBox> = emptyList(),
    val computedThreshold: Int? = null,
    val summary: String = ""
)

data class ClassificationLabel(
    val label: String,
    val confidence: Float,
    val index: Int = 0
)

data class ClassificationOutput(
    val labels: List<ClassificationLabel>,
    val durationMs: Long,
    val modelName: String
)

data class DetectedBox(
    val label: String,
    val confidence: Float,
    val bounds: RectF,
    val trackingId: Int? = null
)

data class DetectionOutput(
    val detections: List<DetectedBox>,
    val imageWidth: Int,
    val imageHeight: Int,
    val durationMs: Long,
    val modelName: String
)

data class TrackedObject(
    val id: Int,
    val label: String,
    val confidence: Float,
    val bounds: RectF,
    val trajectory: List<Pair<Float, Float>>,
    val ageFrames: Int,
    val missedFrames: Int
)

data class TrackingSnapshot(
    val activeTracks: List<TrackedObject>,
    val totalUniqueCount: Int,
    val frameIndex: Int
)

data class TextBlockResult(
    val text: String,
    val bounds: RectF
)

data class OcrOutput(
    val fullText: String,
    val blocks: List<TextBlockResult>,
    val imageWidth: Int,
    val imageHeight: Int,
    val durationMs: Long,
    val modelName: String
)

data class FaceLandmarkPoint(
    val name: String,
    val x: Float,
    val y: Float
)

data class AnalyzedFace(
    val bounds: RectF,
    val headEulerX: Float,
    val headEulerY: Float,
    val headEulerZ: Float,
    val smilingProbability: Float?,
    val leftEyeOpenProbability: Float?,
    val rightEyeOpenProbability: Float?,
    val landmarks: List<FaceLandmarkPoint>,
    val contourPoints: List<Pair<Float, Float>>,
    val geometryVector: FloatArray
)

data class FaceAnalysisOutput(
    val faces: List<AnalyzedFace>,
    val imageWidth: Int,
    val imageHeight: Int,
    val durationMs: Long,
    val modelName: String
)

data class PosePoint(
    val name: String,
    val x: Float,
    val y: Float,
    val inFrameLikelihood: Float
)

data class PoseConnection(
    val start: PosePoint,
    val end: PosePoint
)

data class PoseOutput(
    val landmarks: List<PosePoint>,
    val connections: List<PoseConnection>,
    val kneeAngleDeg: Float?,
    val elbowAngleDeg: Float?,
    val postureCue: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val durationMs: Long,
    val modelName: String
)

data class SegmentationOutput(
    val overlayBitmap: Bitmap,
    val foregroundPercent: Float,
    val backgroundPercent: Float,
    val durationMs: Long,
    val modelName: String
)

enum class ModelTask(val displayName: String) {
    IMAGE_PROCESSING("Image Processing"),
    CLASSIFICATION("Image Classification"),
    OBJECT_DETECTION("Object Detection"),
    FACE_ANALYSIS("Face Analysis"),
    TRACKING("Object Tracking"),
    OCR("Text Recognition (OCR)"),
    POSE("Pose & Gesture"),
    SEGMENTATION("Segmentation"),
    MULTIMODAL_AI("Gemini Vision AI")
}

enum class ModelStatus(val label: String) {
    READY("Ready"),
    CLOUD_READY("Cloud Ready"),
    DOWNLOADING("Downloading"),
    DOWNLOADED("Downloaded"),
    NOT_INSTALLED("Not Installed"),
    IMPORTED("Imported")
}

sealed interface ModelDownloadState {
    data object Idle : ModelDownloadState
    data object Queued : ModelDownloadState
    data class Downloading(
        val progress: Float,
        val bytesRead: Long,
        val totalBytes: Long
    ) : ModelDownloadState
    data object Completed : ModelDownloadState
    data class Failed(val error: String) : ModelDownloadState
}

data class ModelSpec(
    val id: String,
    val name: String,
    val version: String,
    val task: ModelTask,
    val runtime: String,
    val inputDimensions: String,
    val status: ModelStatus,
    val isBuiltIn: Boolean = true,
    val filePath: String? = null,
    val notes: String = "",
    val downloadUrl: String? = null,
    val downloadFileName: String? = null,
    val expectedSizeBytes: Long = 0L
) {
    val isDownloadable: Boolean
        get() = !downloadUrl.isNullOrBlank() && !downloadFileName.isNullOrBlank()
}

data class ChatTurn(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

sealed interface AsyncUiState<out T> {
    data object Idle : AsyncUiState<Nothing>
    data object Loading : AsyncUiState<Nothing>
    data class Success<T>(val data: T) : AsyncUiState<T>
    data class Error(val message: String) : AsyncUiState<Nothing>
}

data class AnalyticsSummary(
    val totalAnalyses: Int = 0,
    val totalObjectsDetected: Int = 0,
    val avgConfidence: Float = 0f,
    val avgInferenceMs: Float = 0f,
    val avgFps: Float = 0f,
    val peakFps: Float = 0f
)

data class ModulePerformanceStat(
    val moduleType: String,
    val count: Int,
    val avgMs: Float,
    val avgConfidence: Float
)
