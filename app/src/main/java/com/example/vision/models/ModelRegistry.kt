package com.example.vision.models

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.model.ModelDownloadState
import com.example.domain.model.ModelSpec
import com.example.domain.model.ModelStatus
import com.example.domain.model.ModelTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections

sealed interface ModelImportResult {
    data class Success(val spec: ModelSpec) : ModelImportResult
    data class Rejected(val reason: String) : ModelImportResult
}

object ModelCompatibilityValidator {
    private val supportedExtensions = setOf("tflite", "task", "onnx", "ptl")

    fun validate(fileName: String, sizeBytes: Long, headerBytes: ByteArray): Pair<Boolean, String> {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext !in supportedExtensions) {
            return false to "Unsupported format '.$ext'. Expected .tflite, .task, .onnx, or .ptl."
        }
        if (sizeBytes < 64L) {
            return false to "File is too small ($sizeBytes bytes) to be a valid neural network model."
        }
        if (sizeBytes > 250L * 1024L * 1024L) {
            return false to "File exceeds 250 MB mobile memory limit."
        }
        // Check FlatBuffer TFLite magic marker at offset 4 ("TFL3") when extension is .tflite
        if (ext == "tflite" && headerBytes.size >= 8) {
            val magic = String(headerBytes, 4, 4, Charsets.US_ASCII)
            if (magic != "TFL3") {
                return false to "Invalid LiteRT/TFLite header (expected 'TFL3' FlatBuffer signature)."
            }
        }
        return true to "Compatible $ext model package verified."
    }

    fun inferTaskFromName(fileName: String): ModelTask {
        val lower = fileName.lowercase()
        return when {
            "yolo" in lower || "det" in lower || "ssd" in lower -> ModelTask.OBJECT_DETECTION
            "pose" in lower || "hand" in lower || "gesture" in lower -> ModelTask.POSE
            "seg" in lower || "deeplab" in lower -> ModelTask.SEGMENTATION
            "face" in lower -> ModelTask.FACE_ANALYSIS
            "ocr" in lower || "text" in lower -> ModelTask.OCR
            else -> ModelTask.CLASSIFICATION
        }
    }
}

class ModelRegistry(private val context: Context) {

    private val modelsDir: File get() = File(context.filesDir, "models").apply { mkdirs() }
    private val batchDownloadMutex = Mutex()
    private val activeDownloadIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val builtInCatalog: List<ModelSpec> = listOf(
        ModelSpec(
            id = "visionlab_kernel_v1",
            name = "VisionLab Kernel Engine",
            version = "1.0.0",
            task = ModelTask.IMAGE_PROCESSING,
            runtime = "Kotlin / CPU SIMD",
            inputDimensions = "Dynamic ARGB_8888",
            status = ModelStatus.READY,
            notes = "Built-in OpenCV-compatible algorithms: Grayscale, Gaussian, Median, Canny, Otsu, Histogram Eq, Contours, Morphology."
        ),
        ModelSpec(
            id = "mlkit_labeling_default",
            name = "ML Kit Image Labeling",
            version = "17.0.9",
            task = ModelTask.CLASSIFICATION,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "Dynamic RGB",
            status = ModelStatus.READY,
            notes = "General-purpose 400+ label on-device image classifier."
        ),
        ModelSpec(
            id = "efficientnet_lite0_litert",
            name = "EfficientNet-Lite0 (LiteRT)",
            version = "Not installed",
            task = ModelTask.CLASSIFICATION,
            runtime = "Google LiteRT (.tflite)",
            inputDimensions = "224x224x3 INT8",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official ImageNet 1,000-class quantized classifier from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_classifier/efficientnet_lite0/int8/latest/efficientnet_lite0.tflite",
            downloadFileName = "efficientnet_lite0.tflite",
            expectedSizeBytes = 5_434_517L
        ),
        ModelSpec(
            id = "mlkit_object_detection",
            name = "ML Kit Object Detector",
            version = "17.0.2",
            task = ModelTask.OBJECT_DETECTION,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "Dynamic RGB",
            status = ModelStatus.READY,
            notes = "Multi-object localization with coarse classification labels."
        ),
        ModelSpec(
            id = "efficientdet_lite0_litert",
            name = "EfficientDet-Lite0 (LiteRT)",
            version = "Not installed",
            task = ModelTask.OBJECT_DETECTION,
            runtime = "Google LiteRT (.tflite)",
            inputDimensions = "320x320x3 INT8",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official COCO 80-class quantized object detector from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/object_detector/efficientdet_lite0/int8/latest/efficientdet_lite0.tflite",
            downloadFileName = "efficientdet_lite0.tflite",
            expectedSizeBytes = 4_602_795L
        ),
        ModelSpec(
            id = "yolo_litert_slot",
            name = "YOLO11n LiteRT (Custom)",
            version = "Manual import",
            task = ModelTask.OBJECT_DETECTION,
            runtime = "Google LiteRT (.tflite)",
            inputDimensions = "640x640x3 Float16",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Optional custom model slot. Import your own yolo11n.tflite to enable custom 80-class COCO detection."
        ),
        ModelSpec(
            id = "mlkit_face_mesh",
            name = "ML Kit Face Detection",
            version = "16.1.7",
            task = ModelTask.FACE_ANALYSIS,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "Dynamic RGB",
            status = ModelStatus.READY,
            notes = "Detects landmarks, contours, Euler head angles, and consent-gated geometry templates."
        ),
        ModelSpec(
            id = "mediapipe_face_landmarker",
            name = "MediaPipe Face Landmarker",
            version = "Not installed",
            task = ModelTask.FACE_ANALYSIS,
            runtime = "MediaPipe Tasks (.task)",
            inputDimensions = "256x256x3 Float16",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official 478-point 3D face mesh & blendshapes bundle from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/latest/face_landmarker.task",
            downloadFileName = "face_landmarker.task",
            expectedSizeBytes = 3_758_596L
        ),
        ModelSpec(
            id = "sort_tracker_v1",
            name = "SORT Multi-Object Tracker",
            version = "1.0.0",
            task = ModelTask.TRACKING,
            runtime = "Kotlin / IoU + Velocity",
            inputDimensions = "Normalized Boxes",
            status = ModelStatus.READY,
            notes = "Greedy IoU matching with damped velocity centroid prediction and persistent track IDs."
        ),
        ModelSpec(
            id = "mlkit_text_latin",
            name = "ML Kit Text Recognition",
            version = "16.0.1",
            task = ModelTask.OCR,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "Dynamic RGB",
            status = ModelStatus.READY,
            notes = "High-accuracy Latin script text detection and block extraction."
        ),
        ModelSpec(
            id = "mlkit_pose_base",
            name = "ML Kit Pose Detection",
            version = "18.0.0-beta5",
            task = ModelTask.POSE,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "256x256 RGB (internal)",
            status = ModelStatus.READY,
            notes = "33 full-body 3D landmarks for posture & exercise joint-angle analysis."
        ),
        ModelSpec(
            id = "mediapipe_pose_lite",
            name = "MediaPipe Pose Landmarker Lite",
            version = "Not installed",
            task = ModelTask.POSE,
            runtime = "MediaPipe Tasks (.task)",
            inputDimensions = "256x256x3 Float16",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official BlazePose Lite 33-point full-body task bundle from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/latest/pose_landmarker_lite.task",
            downloadFileName = "pose_landmarker_lite.task",
            expectedSizeBytes = 5_777_746L
        ),
        ModelSpec(
            id = "mediapipe_hands_slot",
            name = "MediaPipe Hand Landmarker",
            version = "Not installed",
            task = ModelTask.POSE,
            runtime = "MediaPipe Tasks (.task)",
            inputDimensions = "224x224x3 Float16",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official 21-point hand landmark & gesture task bundle from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/latest/hand_landmarker.task",
            downloadFileName = "hand_landmarker.task",
            expectedSizeBytes = 7_819_105L
        ),
        ModelSpec(
            id = "mlkit_selfie_seg",
            name = "ML Kit Selfie Segmentation",
            version = "16.0.0-beta6",
            task = ModelTask.SEGMENTATION,
            runtime = "Google ML Kit (On-Device)",
            inputDimensions = "256x256 RGB (internal)",
            status = ModelStatus.READY,
            notes = "Foreground/background alpha mask with pixel-area percentage analysis."
        ),
        ModelSpec(
            id = "deeplab_litert_slot",
            name = "DeepLabv3 Semantic (LiteRT)",
            version = "Not installed",
            task = ModelTask.SEGMENTATION,
            runtime = "Google LiteRT (.tflite)",
            inputDimensions = "257x257x3 Float32",
            status = ModelStatus.NOT_INSTALLED,
            notes = "Official multi-class semantic segmentation model from Google MediaPipe.",
            downloadUrl = "https://storage.googleapis.com/mediapipe-models/image_segmenter/deeplab_v3/float32/latest/deeplab_v3.tflite",
            downloadFileName = "deeplab_v3.tflite",
            expectedSizeBytes = 2_780_176L
        ),
        ModelSpec(
            id = "gemini_4_hydrogen",
            name = "Gemini 4 Hydrogen",
            version = "Cloud Managed",
            task = ModelTask.MULTIMODAL_AI,
            runtime = "Firebase AI Logic + App Check",
            inputDimensions = "Multimodal (Image + Text)",
            status = ModelStatus.CLOUD_READY,
            notes = "Primary multimodal model with ThinkingLevel.LOW and automatic failover to Gemini 3.5 Flash-Lite."
        ),
        ModelSpec(
            id = "gemini_35_flash_lite",
            name = "Gemini 3.5 Flash-Lite",
            version = "Cloud Managed",
            task = ModelTask.MULTIMODAL_AI,
            runtime = "Firebase AI Logic + App Check",
            inputDimensions = "Multimodal (Image + Text)",
            status = ModelStatus.CLOUD_READY,
            notes = "Ultra-fast fallback multimodal model using ThinkingLevel.MINIMAL."
        )
    )

    private val catalogFileNames: Set<String> = builtInCatalog
        .mapNotNull { it.downloadFileName }
        .toSet()

    private val _downloadStates = MutableStateFlow<Map<String, ModelDownloadState>>(emptyMap())
    val downloadStates: StateFlow<Map<String, ModelDownloadState>> = _downloadStates.asStateFlow()

    private val _isDownloadingAll = MutableStateFlow(false)
    val isDownloadingAll: StateFlow<Boolean> = _isDownloadingAll.asStateFlow()

    private val _downloadProgress = MutableStateFlow(0 to 0)
    val downloadProgress: StateFlow<Pair<Int, Int>> = _downloadProgress.asStateFlow()

    private val _models = MutableStateFlow(resolveBuiltInModels() + scanImportedModels())
    val models: StateFlow<List<ModelSpec>> = _models.asStateFlow()

    val downloadableCatalog: List<ModelSpec>
        get() = builtInCatalog.filter { it.isDownloadable }

    fun missingDownloadableModels(): List<ModelSpec> =
        downloadableCatalog.filter { spec ->
            val fileName = spec.downloadFileName ?: return@filter false
            val target = File(modelsDir, fileName)
            !(target.isFile && target.length() >= 64L)
        }

    fun totalDownloadableBytes(): Long = downloadableCatalog.sumOf { it.expectedSizeBytes }

    fun refresh() {
        _models.value = resolveBuiltInModels() + scanImportedModels()
    }

    suspend fun downloadModel(spec: ModelSpec): ModelImportResult = withContext(Dispatchers.IO) {
        val urlString = spec.downloadUrl
            ?: return@withContext ModelImportResult.Rejected("Model does not have a download URL.")
        val fileName = spec.downloadFileName
            ?: return@withContext ModelImportResult.Rejected("Model does not have a target filename.")

        val target = File(modelsDir, fileName)
        if (target.isFile && target.length() >= 64L) {
            updateDownloadState(spec.id, ModelDownloadState.Completed)
            refresh()
            return@withContext ModelImportResult.Success(
                spec.copy(
                    status = ModelStatus.DOWNLOADED,
                    version = formatSize(target.length()),
                    filePath = target.absolutePath
                )
            )
        }

        if (!activeDownloadIds.add(spec.id)) {
            return@withContext ModelImportResult.Rejected("Download already in progress for ${spec.name}.")
        }

        val tmpFile = File(modelsDir, "$fileName.tmp")
        var connection: HttpURLConnection? = null
        try {
            updateDownloadState(
                spec.id,
                ModelDownloadState.Downloading(
                    progress = 0f,
                    bytesRead = 0L,
                    totalBytes = spec.expectedSizeBytes
                )
            )
            refresh()

            connection = openConnectionWithRedirects(urlString)
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("HTTP $responseCode from model server")
            }

            val totalBytes = connection.contentLengthLong
                .takeIf { it > 0L }
                ?: spec.expectedSizeBytes

            var bytesRead = 0L
            var lastReportMs = 0L
            val buffer = ByteArray(16 * 1024)

            connection.inputStream.use { input ->
                FileOutputStream(tmpFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        bytesRead += read
                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 100L || (totalBytes > 0L && bytesRead >= totalBytes)) {
                            lastReportMs = now
                            val fraction = if (totalBytes > 0L) {
                                (bytesRead.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            updateDownloadState(
                                spec.id,
                                ModelDownloadState.Downloading(
                                    progress = fraction,
                                    bytesRead = bytesRead,
                                    totalBytes = totalBytes
                                )
                            )
                        }
                    }
                    output.flush()
                }
            }

            val header = ByteArray(16)
            val headerLen = FileInputStream(tmpFile).use { it.read(header) }
            val trimmedHeader = if (headerLen > 0) header.copyOf(headerLen) else ByteArray(0)
            val (valid, message) = ModelCompatibilityValidator.validate(fileName, tmpFile.length(), trimmedHeader)
            if (!valid) {
                tmpFile.delete()
                throw IllegalStateException(message)
            }

            if (target.exists()) target.delete()
            val moved = tmpFile.renameTo(target)
            if (!moved) {
                tmpFile.copyTo(target, overwrite = true)
                tmpFile.delete()
            }

            val resolvedSpec = spec.copy(
                status = ModelStatus.DOWNLOADED,
                version = formatSize(target.length()),
                filePath = target.absolutePath
            )
            updateDownloadState(spec.id, ModelDownloadState.Completed)
            refresh()
            ModelImportResult.Success(resolvedSpec)
        } catch (t: Throwable) {
            if (tmpFile.exists()) tmpFile.delete()
            val reason = t.message?.takeIf { it.isNotBlank() } ?: t.javaClass.simpleName
            updateDownloadState(spec.id, ModelDownloadState.Failed(reason))
            refresh()
            ModelImportResult.Rejected(reason)
        } finally {
            connection?.disconnect()
            activeDownloadIds.remove(spec.id)
        }
    }

    suspend fun downloadAllMissingModels(): Int = withContext(Dispatchers.IO) {
        if (!batchDownloadMutex.tryLock()) return@withContext 0
        var downloadedCount = 0
        try {
            val missing = missingDownloadableModels()
            if (missing.isEmpty()) {
                _downloadProgress.value = downloadableCatalog.size to downloadableCatalog.size
                return@withContext 0
            }

            _isDownloadingAll.value = true
            _downloadProgress.value = 0 to missing.size

            missing.forEach { spec ->
                if (_downloadStates.value[spec.id] !is ModelDownloadState.Downloading) {
                    updateDownloadState(spec.id, ModelDownloadState.Queued)
                }
            }
            refresh()

            missing.forEachIndexed { index, spec ->
                val result = downloadModel(spec)
                if (result is ModelImportResult.Success) {
                    downloadedCount++
                }
                _downloadProgress.value = (index + 1) to missing.size
            }
            downloadedCount
        } finally {
            _isDownloadingAll.value = false
            batchDownloadMutex.unlock()
            refresh()
        }
    }

    suspend fun deleteDownloadedModel(spec: ModelSpec) = withContext(Dispatchers.IO) {
        val fileName = spec.downloadFileName ?: return@withContext
        val target = File(modelsDir, fileName)
        if (target.exists()) target.delete()
        val tmp = File(modelsDir, "$fileName.tmp")
        if (tmp.exists()) tmp.delete()
        updateDownloadState(spec.id, ModelDownloadState.Idle)
        refresh()
    }

    suspend fun importModel(uri: Uri): ModelImportResult = withContext(Dispatchers.IO) {
        val (fileName, reportedSize) = queryDisplayInfo(uri)
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val header = ByteArray(16)
        val headerRead = context.contentResolver.openInputStream(uri)?.use { stream ->
            stream.read(header)
        } ?: 0
        val trimmedHeader = if (headerRead > 0) header.copyOf(headerRead) else ByteArray(0)

        val (ok, message) = ModelCompatibilityValidator.validate(safeName, reportedSize, trimmedHeader)
        if (!ok) {
            return@withContext ModelImportResult.Rejected(message)
        }

        val target = File(modelsDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
        } ?: return@withContext ModelImportResult.Rejected("Could not open selected file.")

        val task = ModelCompatibilityValidator.inferTaskFromName(safeName)
        val spec = ModelSpec(
            id = "imported_${target.name}",
            name = target.nameWithoutExtension,
            version = formatSize(target.length()),
            task = task,
            runtime = "Imported (.${target.extension.lowercase()})",
            inputDimensions = "Inspect model metadata",
            status = ModelStatus.IMPORTED,
            isBuiltIn = false,
            filePath = target.absolutePath,
            notes = "Validated and imported locally. Ready for compatible runtime loader."
        )
        refresh()
        ModelImportResult.Success(spec)
    }

    suspend fun removeImportedModel(spec: ModelSpec) = withContext(Dispatchers.IO) {
        if (!spec.isBuiltIn && spec.filePath != null) {
            File(spec.filePath).delete()
            refresh()
        }
    }

    private fun openConnectionWithRedirects(initialUrl: String, maxRedirects: Int = 5): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(maxRedirects) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "VisionLab-Android/1.0")
            }
            val code = conn.responseCode
            if (code in setOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header (HTTP $code)")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while downloading model")
    }

    private fun updateDownloadState(modelId: String, state: ModelDownloadState) {
        _downloadStates.update { current ->
            current + (modelId to state)
        }
    }

    private fun resolveBuiltInModels(): List<ModelSpec> {
        val stateMap = _downloadStates.value
        return builtInCatalog.map { spec ->
            val fileName = spec.downloadFileName
            if (fileName != null) {
                val file = File(modelsDir, fileName)
                if (file.isFile && file.length() >= 64L) {
                    spec.copy(
                        status = ModelStatus.DOWNLOADED,
                        version = formatSize(file.length()),
                        filePath = file.absolutePath
                    )
                } else {
                    val dlState = stateMap[spec.id]
                    if (dlState is ModelDownloadState.Downloading || dlState is ModelDownloadState.Queued) {
                        spec.copy(status = ModelStatus.DOWNLOADING, version = "Downloading…")
                    } else {
                        spec
                    }
                }
            } else {
                spec
            }
        }
    }

    private fun scanImportedModels(): List<ModelSpec> {
        val files = modelsDir.listFiles().orEmpty()
        return files
            .filter { it.isFile && it.name !in catalogFileNames && !it.name.endsWith(".tmp") }
            .map { f ->
                ModelSpec(
                    id = "imported_${f.name}",
                    name = f.nameWithoutExtension,
                    version = formatSize(f.length()),
                    task = ModelCompatibilityValidator.inferTaskFromName(f.name),
                    runtime = "Imported (.${f.extension.lowercase()})",
                    inputDimensions = "User-supplied",
                    status = ModelStatus.IMPORTED,
                    isBuiltIn = false,
                    filePath = f.absolutePath,
                    notes = "Stored in app-private models directory."
                )
            }
    }

    private fun queryDisplayInfo(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "model.tflite"
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    companion object {
        fun formatSize(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            return if (mb >= 1.0) "%.1f MB".format(mb) else "%.0f KB".format(kb)
        }
    }
}
