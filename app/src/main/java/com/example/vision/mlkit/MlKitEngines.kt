package com.example.vision.mlkit

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import com.example.domain.interfaces.FaceAnalyzer
import com.example.domain.interfaces.ImageClassifier
import com.example.domain.interfaces.ImageSegmenter
import com.example.domain.interfaces.ObjectDetector
import com.example.domain.interfaces.PoseEstimator
import com.example.domain.interfaces.TextRecognizerEngine
import com.example.domain.model.AnalyzedFace
import com.example.domain.model.ClassificationLabel
import com.example.domain.model.ClassificationOutput
import com.example.domain.model.DetectedBox
import com.example.domain.model.DetectionOutput
import com.example.domain.model.FaceAnalysisOutput
import com.example.domain.model.FaceLandmarkPoint
import com.example.domain.model.OcrOutput
import com.example.domain.model.PoseConnection
import com.example.domain.model.PoseOutput
import com.example.domain.model.PosePoint
import com.example.domain.model.SegmentationOutput
import com.example.domain.model.TextBlockResult
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.max
import kotlin.math.sqrt

private suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { error ->
        if (cont.isActive) cont.resumeWithException(error)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.cancel()
    }
}

class MlKitImageClassifier : ImageClassifier {
    override val modelName: String = "ML Kit Image Labeling 17.0.9"

    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.35f)
                .build()
        )
    }

    override suspend fun classify(bitmap: Bitmap): ClassificationOutput {
        val start = System.nanoTime()
        val results = labeler.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        return ClassificationOutput(
            labels = results.sortedByDescending { it.confidence }.map {
                ClassificationLabel(
                    label = it.text,
                    confidence = it.confidence,
                    index = it.index
                )
            },
            durationMs = ms,
            modelName = modelName
        )
    }
}

class MlKitObjectDetector : ObjectDetector {
    override val modelName: String = "ML Kit Object Detector 17.0.2"

    private val singleImageDetector by lazy {
        ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.SINGLE_IMAGE_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build()
        )
    }

    private val streamDetector by lazy {
        ObjectDetection.getClient(
            ObjectDetectorOptions.Builder()
                .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                .enableMultipleObjects()
                .enableClassification()
                .build()
        )
    }

    override suspend fun detect(bitmap: Bitmap, streamMode: Boolean): DetectionOutput {
        val start = System.nanoTime()
        val detector = if (streamMode) streamDetector else singleImageDetector
        val objects = detector.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        val boxes = objects.map { obj ->
            val topLabel = obj.labels.maxByOrNull { it.confidence }
            DetectedBox(
                label = topLabel?.text ?: "Object",
                confidence = topLabel?.confidence ?: 0.5f,
                bounds = RectF(obj.boundingBox),
                trackingId = obj.trackingId
            )
        }
        return DetectionOutput(
            detections = boxes,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            durationMs = ms,
            modelName = modelName
        )
    }
}

class MlKitFaceAnalyzer : FaceAnalyzer {
    override val modelName: String = "ML Kit Face Detection 16.1.7"

    private val detector by lazy {
        FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                .build()
        )
    }

    override suspend fun analyze(bitmap: Bitmap): FaceAnalysisOutput {
        val start = System.nanoTime()
        val faces = detector.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)

        val landmarkTypes = listOf(
            FaceLandmark.LEFT_EYE to "L Eye",
            FaceLandmark.RIGHT_EYE to "R Eye",
            FaceLandmark.NOSE_BASE to "Nose",
            FaceLandmark.LEFT_CHEEK to "L Cheek",
            FaceLandmark.RIGHT_CHEEK to "R Cheek",
            FaceLandmark.MOUTH_LEFT to "L Mouth",
            FaceLandmark.MOUTH_RIGHT to "R Mouth",
            FaceLandmark.MOUTH_BOTTOM to "Mouth Btm"
        )

        val analyzed = faces.map { face ->
            val box = RectF(face.boundingBox)
            val points = landmarkTypes.mapNotNull { (type, label) ->
                face.getLandmark(type)?.let {
                    FaceLandmarkPoint(label, it.position.x, it.position.y)
                }
            }
            val contourPts = face.getContour(FaceContour.FACE)?.points
                ?.map { it.x to it.y } ?: emptyList()

            // Normalized geometry ratio vector for local consent-gated verification demo
            val bw = max(1f, box.width())
            val bh = max(1f, box.height())
            val vector = mutableListOf<Float>()
            for ((type, _) in landmarkTypes) {
                val lm = face.getLandmark(type)
                if (lm != null) {
                    vector.add((lm.position.x - box.left) / bw)
                    vector.add((lm.position.y - box.top) / bh)
                } else {
                    vector.add(0f)
                    vector.add(0f)
                }
            }
            AnalyzedFace(
                bounds = box,
                headEulerX = face.headEulerAngleX,
                headEulerY = face.headEulerAngleY,
                headEulerZ = face.headEulerAngleZ,
                smilingProbability = face.smilingProbability,
                leftEyeOpenProbability = face.leftEyeOpenProbability,
                rightEyeOpenProbability = face.rightEyeOpenProbability,
                landmarks = points,
                contourPoints = contourPts,
                geometryVector = vector.toFloatArray()
            )
        }

        return FaceAnalysisOutput(
            faces = analyzed,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            durationMs = ms,
            modelName = modelName
        )
    }
}

class MlKitTextRecognizer : TextRecognizerEngine {
    override val modelName: String = "ML Kit Text Recognition (Latin) 16.0.1"

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognize(bitmap: Bitmap): OcrOutput {
        val start = System.nanoTime()
        val result = recognizer.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
        val blocks = result.textBlocks.mapNotNull { block ->
            block.boundingBox?.let { rect ->
                TextBlockResult(
                    text = block.text,
                    bounds = RectF(rect)
                )
            }
        }
        return OcrOutput(
            fullText = result.text.trim(),
            blocks = blocks,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            durationMs = ms,
            modelName = modelName
        )
    }
}

class MlKitPoseEstimator : PoseEstimator {
    override val modelName: String = "ML Kit Pose Detection 18.0.0-beta5"

    private val detector by lazy {
        PoseDetection.getClient(
            PoseDetectorOptions.Builder()
                .setDetectorMode(PoseDetectorOptions.SINGLE_IMAGE_MODE)
                .build()
        )
    }

    private val bonePairs = listOf(
        PoseLandmark.LEFT_SHOULDER to PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_ELBOW,
        PoseLandmark.LEFT_ELBOW to PoseLandmark.LEFT_WRIST,
        PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_ELBOW,
        PoseLandmark.RIGHT_ELBOW to PoseLandmark.RIGHT_WRIST,
        PoseLandmark.LEFT_SHOULDER to PoseLandmark.LEFT_HIP,
        PoseLandmark.RIGHT_SHOULDER to PoseLandmark.RIGHT_HIP,
        PoseLandmark.LEFT_HIP to PoseLandmark.RIGHT_HIP,
        PoseLandmark.LEFT_HIP to PoseLandmark.LEFT_KNEE,
        PoseLandmark.LEFT_KNEE to PoseLandmark.LEFT_ANKLE,
        PoseLandmark.RIGHT_HIP to PoseLandmark.RIGHT_KNEE,
        PoseLandmark.RIGHT_KNEE to PoseLandmark.RIGHT_ANKLE
    )

    override suspend fun estimate(bitmap: Bitmap): PoseOutput {
        val start = System.nanoTime()
        val pose = detector.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)

        val pointMap = mutableMapOf<Int, PosePoint>()
        val allPoints = pose.allPoseLandmarks.map { lm ->
            val p = PosePoint(
                name = landmarkName(lm.landmarkType),
                x = lm.position.x,
                y = lm.position.y,
                inFrameLikelihood = lm.inFrameLikelihood
            )
            pointMap[lm.landmarkType] = p
            p
        }

        val connections = bonePairs.mapNotNull { (a, b) ->
            val pa = pointMap[a]
            val pb = pointMap[b]
            if (pa != null && pb != null && pa.inFrameLikelihood > 0.3f && pb.inFrameLikelihood > 0.3f) {
                PoseConnection(pa, pb)
            } else null
        }

        val elbowAngle = computeAngle(
            pointMap[PoseLandmark.RIGHT_SHOULDER],
            pointMap[PoseLandmark.RIGHT_ELBOW],
            pointMap[PoseLandmark.RIGHT_WRIST]
        ) ?: computeAngle(
            pointMap[PoseLandmark.LEFT_SHOULDER],
            pointMap[PoseLandmark.LEFT_ELBOW],
            pointMap[PoseLandmark.LEFT_WRIST]
        )

        val kneeAngle = computeAngle(
            pointMap[PoseLandmark.RIGHT_HIP],
            pointMap[PoseLandmark.RIGHT_KNEE],
            pointMap[PoseLandmark.RIGHT_ANKLE]
        ) ?: computeAngle(
            pointMap[PoseLandmark.LEFT_HIP],
            pointMap[PoseLandmark.LEFT_KNEE],
            pointMap[PoseLandmark.LEFT_ANKLE]
        )

        val cue = when {
            allPoints.isEmpty() -> "No human pose detected in frame."
            kneeAngle != null && kneeAngle < 105f -> "Deep squat / bent knee detected (${kneeAngle.toInt()}°)"
            elbowAngle != null && elbowAngle < 85f -> "Flexed arm / curl position (${elbowAngle.toInt()}°)"
            elbowAngle != null && elbowAngle > 155f -> "Arm extended (${elbowAngle.toInt()}°)"
            else -> "Neutral upright posture detected (${allPoints.size} keypoints)"
        }

        return PoseOutput(
            landmarks = allPoints,
            connections = connections,
            kneeAngleDeg = kneeAngle,
            elbowAngleDeg = elbowAngle,
            postureCue = cue,
            imageWidth = bitmap.width,
            imageHeight = bitmap.height,
            durationMs = ms,
            modelName = modelName
        )
    }

    private fun computeAngle(a: PosePoint?, b: PosePoint?, c: PosePoint?): Float? {
        if (a == null || b == null || c == null) return null
        if (a.inFrameLikelihood < 0.3f || b.inFrameLikelihood < 0.3f || c.inFrameLikelihood < 0.3f) return null
        val abx = a.x - b.x
        val aby = a.y - b.y
        val cbx = c.x - b.x
        val cby = c.y - b.y
        val mag = sqrt(abx * abx + aby * aby) * sqrt(cbx * cbx + cby * cby)
        if (mag < 1e-4f) return null
        val cosVal = ((abx * cbx + aby * cby) / mag).coerceIn(-1f, 1f)
        return (acos(cosVal) * (180.0 / PI)).toFloat()
    }

    private fun landmarkName(type: Int): String = when (type) {
        PoseLandmark.NOSE -> "Nose"
        PoseLandmark.LEFT_SHOULDER -> "L Shoulder"
        PoseLandmark.RIGHT_SHOULDER -> "R Shoulder"
        PoseLandmark.LEFT_ELBOW -> "L Elbow"
        PoseLandmark.RIGHT_ELBOW -> "R Elbow"
        PoseLandmark.LEFT_WRIST -> "L Wrist"
        PoseLandmark.RIGHT_WRIST -> "R Wrist"
        PoseLandmark.LEFT_HIP -> "L Hip"
        PoseLandmark.RIGHT_HIP -> "R Hip"
        PoseLandmark.LEFT_KNEE -> "L Knee"
        PoseLandmark.RIGHT_KNEE -> "R Knee"
        PoseLandmark.LEFT_ANKLE -> "L Ankle"
        PoseLandmark.RIGHT_ANKLE -> "R Ankle"
        else -> "KP-$type"
    }
}

class MlKitImageSegmenter : ImageSegmenter {
    override val modelName: String = "ML Kit Selfie Segmentation 16.0.0-beta6"

    private val segmenter by lazy {
        Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .enableRawSizeMask()
                .build()
        )
    }

    override suspend fun segment(bitmap: Bitmap): SegmentationOutput {
        val start = System.nanoTime()
        val mask = segmenter.process(InputImage.fromBitmap(bitmap, 0)).awaitTask()
        return withContext(Dispatchers.Default) {
            val mw = mask.width
            val mh = mask.height
            val buf = mask.buffer
            buf.rewind()
            val maskPixels = IntArray(mw * mh)
            var fgCount = 0
            for (i in 0 until mw * mh) {
                val conf = buf.float
                if (conf >= 0.5f) {
                    fgCount++
                    val alpha = (conf * 135f).toInt().coerceIn(60, 150)
                    maskPixels[i] = Color.argb(alpha, 0, 212, 255)
                } else {
                    maskPixels[i] = Color.argb(125, 11, 15, 20)
                }
            }
            val maskBmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888).apply {
                setPixels(maskPixels, 0, mw, 0, 0, mw, mh)
            }
            val scaledMask = Bitmap.createScaledBitmap(maskBmp, bitmap.width, bitmap.height, true)
            val composed = bitmap.copy(Bitmap.Config.ARGB_8888, true)
            android.graphics.Canvas(composed).drawBitmap(scaledMask, 0f, 0f, null)

            val total = max(1, mw * mh)
            val fgPct = fgCount * 100f / total
            val ms = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            SegmentationOutput(
                overlayBitmap = composed,
                foregroundPercent = fgPct,
                backgroundPercent = (100f - fgPct).coerceAtLeast(0f),
                durationMs = ms,
                modelName = modelName
            )
        }
    }
}
