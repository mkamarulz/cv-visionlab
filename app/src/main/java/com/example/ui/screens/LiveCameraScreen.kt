package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.ImageUtils
import com.example.core.PermissionStatus
import com.example.core.VisionLabContainer
import com.example.core.VisionPermissions
import com.example.domain.model.FilterParameters
import com.example.domain.model.ImageFilterType
import com.example.ui.components.CameraPermissionCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.TelemetryPill
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "LiveCameraScreen"

@Composable
fun LiveCameraScreen(
    container: VisionLabContainer,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var cameraGranted by remember {
        mutableStateOf(VisionPermissions.cameraStatus(context) == PermissionStatus.GRANTED)
    }
    var audioGranted by remember {
        mutableStateOf(VisionPermissions.audioStatus(context) == PermissionStatus.GRANTED)
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        cameraGranted = grants[Manifest.permission.CAMERA] == true ||
            VisionPermissions.cameraStatus(context) == PermissionStatus.GRANTED
        audioGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            VisionPermissions.audioStatus(context) == PermissionStatus.GRANTED
    }

    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var selectedFilter by remember { mutableStateOf<ImageFilterType?>(null) }
    var processedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var fps by remember { mutableFloatStateOf(0f) }
    var latencyMs by remember { mutableLongStateOf(0L) }
    var isRecording by remember { mutableStateOf(false) }
    var activeRecording by remember { mutableStateOf<Recording?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var videoCapture by remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    var lastFrameAtNs by remember { mutableLongStateOf(0L) }
    val busy = remember { AtomicBoolean(false) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose {
            activeRecording?.stop()
            analysisExecutor.shutdown()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Live Camera",
            subtitle = if (selectedFilter == null) "CameraX Preview • Raw Stream"
            else "Real-time ${selectedFilter!!.label}",
            onBack = onBack,
            actions = {
                if (cameraGranted) {
                    IconButton(
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                                CameraSelector.LENS_FACING_FRONT
                            else CameraSelector.LENS_FACING_BACK
                        },
                        modifier = Modifier.testTag("switch_camera_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cameraswitch,
                            contentDescription = "Switch front or rear camera"
                        )
                    }
                }
            }
        )

        if (!cameraGranted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                CameraPermissionCard(
                    onRequestPermission = {
                        permLauncher.launch(
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO
                            )
                        )
                    }
                )
            }
            return@Column
        }

        // Camera Preview + Optional Real-time Processed Overlay
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.Black)
        ) {
            val previewView = remember {
                PreviewView(context).apply {
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }

            DisposableEffect(lensFacing, lifecycleOwner) {
                val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
                val listener = Runnable {
                    try {
                        val provider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val capture = ImageCapture.Builder()
                            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                            .build()
                        val recorder = Recorder.Builder()
                            .setQualitySelector(QualitySelector.from(Quality.SD))
                            .build()
                        val video = VideoCapture.withOutput(recorder)
                        val analyzer = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()

                        analyzer.setAnalyzer(analysisExecutor) { proxy ->
                            val now = System.nanoTime()
                            val dtMs = if (lastFrameAtNs > 0L) (now - lastFrameAtNs) / 1_000_000f else 0f
                            lastFrameAtNs = now
                            if (dtMs > 0f) {
                                val instantFps = (1000f / dtMs).coerceIn(0f, 120f)
                                fps = if (fps == 0f) instantFps else fps * 0.7f + instantFps * 0.3f
                            }

                            val activeFilter = selectedFilter
                            if (activeFilter != null && busy.compareAndSet(false, true)) {
                                try {
                                    val start = System.nanoTime()
                                    val bmp = ImageUtils.imageProxyToBitmap(proxy, maxDim = 320)
                                    if (bmp != null) {
                                        val output = runBlocking(Dispatchers.Default) {
                                            container.imageProcessor.apply(bmp, activeFilter, FilterParameters())
                                        }
                                        val elapsed = (System.nanoTime() - start) / 1_000_000L
                                        latencyMs = elapsed
                                        processedBitmap = output.bitmap
                                    }
                                } catch (e: Exception) {
                                    Log.e(TAG, "Frame processing failed", e)
                                } finally {
                                    busy.set(false)
                                }
                            } else if (activeFilter == null) {
                                latencyMs = 0L
                                processedBitmap = null
                            }
                            proxy.close()
                        }

                        val selector = CameraSelector.Builder()
                            .requireLensFacing(lensFacing)
                            .build()

                        provider.unbindAll()
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            capture,
                            video,
                            analyzer
                        )
                        imageCapture = capture
                        videoCapture = video
                    } catch (e: Exception) {
                        Log.e(TAG, "CameraX binding failed", e)
                        Toast.makeText(context, "Camera error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
                }
                cameraProviderFuture.addListener(listener, ContextCompat.getMainExecutor(context))
                onDispose {
                    runCatching { cameraProviderFuture.get().unbindAll() }
                }
            }

            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            if (selectedFilter != null && processedBitmap != null) {
                Image(
                    bitmap = processedBitmap!!.asImageBitmap(),
                    contentDescription = "Real-time processed camera frame",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // HUD Telemetry Overlay
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryPill(
                    label = "${"%.1f".format(fps)} FPS",
                    color = Color(0xFF10E59D),
                    containerColor = Color.Black.copy(alpha = 0.65f)
                )
                if (selectedFilter != null) {
                    TelemetryPill(
                        label = "${latencyMs} ms",
                        color = Color(0xFF00D4FF),
                        containerColor = Color.Black.copy(alpha = 0.65f)
                    )
                }
                if (isRecording) {
                    TelemetryPill(
                        label = "REC",
                        color = Color(0xFFFF5C6C),
                        containerColor = Color.Black.copy(alpha = 0.7f)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Filter Mode Chips
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == null,
                    onClick = {
                        selectedFilter = null
                        processedBitmap = null
                    },
                    label = { Text("Raw") }
                )
            }
            items(
                listOf(
                    ImageFilterType.GRAYSCALE,
                    ImageFilterType.CANNY_EDGE,
                    ImageFilterType.THRESHOLD,
                    ImageFilterType.HISTOGRAM_EQ,
                    ImageFilterType.CONTOUR_DETECTION
                )
            ) { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label) }
                )
            }
        }

        // Capture & Record Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Video Record Button
            Surface(
                onClick = {
                    val vc = videoCapture ?: return@Surface
                    if (isRecording) {
                        activeRecording?.stop()
                        activeRecording = null
                        isRecording = false
                    } else {
                        val file = File(context.filesDir, "captures/vid_${System.currentTimeMillis()}.mp4").apply {
                            parentFile?.mkdirs()
                        }
                        val outputOpts = FileOutputOptions.Builder(file).build()
                        val prep = vc.output.prepareRecording(context, outputOpts)
                        @SuppressLint("MissingPermission")
                        val withAudio = if (audioGranted) prep.withAudioEnabled() else prep
                        activeRecording = withAudio.start(ContextCompat.getMainExecutor(context)) { event ->
                            when (event) {
                                is VideoRecordEvent.Start -> isRecording = true
                                is VideoRecordEvent.Finalize -> {
                                    isRecording = false
                                    if (!event.hasError()) {
                                        Toast.makeText(context, "Saved video clip", Toast.LENGTH_SHORT).show()
                                        scope.launch {
                                            container.analysisRepository.recordAnalysis(
                                                moduleType = "Camera",
                                                algorithmName = "Video Capture",
                                                modelName = "CameraX VideoCapture",
                                                detectionResults = "Recorded clip: ${file.name}",
                                                processingDurationMs = latencyMs,
                                                fps = fps,
                                                imageRef = file.absolutePath
                                            )
                                        }
                                    } else {
                                        Toast.makeText(context, "Recording failed", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    }
                },
                shape = CircleShape,
                color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .size(56.dp)
                    .testTag("record_video_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isRecording) Icons.Outlined.Stop else Icons.Outlined.FiberManualRecord,
                        contentDescription = if (isRecording) "Stop recording" else "Start recording",
                        tint = if (isRecording) Color.White else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }

            // Shutter Capture Button
            Surface(
                onClick = {
                    val ic = imageCapture ?: return@Surface
                    val file = File(context.filesDir, "captures/cap_${System.currentTimeMillis()}.jpg").apply {
                        parentFile?.mkdirs()
                    }
                    val opts = ImageCapture.OutputFileOptions.Builder(file).build()
                    ic.takePicture(
                        opts,
                        ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                Toast.makeText(context, "Frame captured & logged", Toast.LENGTH_SHORT).show()
                                scope.launch {
                                    container.analysisRepository.recordAnalysis(
                                        moduleType = "Camera",
                                        algorithmName = selectedFilter?.label ?: "Raw Frame Capture",
                                        modelName = "CameraX ImageCapture",
                                        detectionResults = "Captured ${file.name} @ ${"%.1f".format(fps)} FPS",
                                        processingDurationMs = latencyMs,
                                        fps = fps,
                                        imageRef = file.absolutePath
                                    )
                                }
                            }

                            override fun onError(exception: ImageCaptureException) {
                                Log.e(TAG, "Capture error", exception)
                                Toast.makeText(context, "Capture failed: ${exception.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(68.dp)
                    .testTag("capture_photo_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoCamera,
                        contentDescription = "Capture photo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            // Save processed snapshot shortcut
            Surface(
                onClick = {
                    val snap = processedBitmap
                    if (snap == null) {
                        Toast.makeText(context, "Select a live filter first", Toast.LENGTH_SHORT).show()
                    } else {
                        scope.launch {
                            val path = withContext(Dispatchers.IO) {
                                ImageUtils.saveCaptureToInternal(context, snap, "filtered")
                            }
                            container.analysisRepository.recordAnalysis(
                                moduleType = "Camera",
                                algorithmName = selectedFilter?.label ?: "Filter Snapshot",
                                modelName = container.imageProcessor.backendName,
                                detectionResults = "Saved filtered snapshot (${snap.width}x${snap.height})",
                                processingDurationMs = latencyMs,
                                fps = fps,
                                imageRef = path
                            )
                            Toast.makeText(context, "Filtered snapshot saved", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.size(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "LOG",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
