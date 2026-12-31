package com.example.ui.screens

import android.Manifest
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.ImageUtils
import com.example.core.PermissionStatus
import com.example.core.VisionLabContainer
import com.example.core.VisionPermissions
import com.example.domain.model.TrackingSnapshot
import com.example.ui.components.CameraPermissionCard
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import com.example.ui.components.TrackingOverlayCanvas
import com.example.vision.tracking.SortObjectTracker
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@Composable
fun ObjectTrackingScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val tracker = remember { SortObjectTracker() }

    var cameraGranted by remember {
        mutableStateOf(VisionPermissions.cameraStatus(context) == PermissionStatus.GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> cameraGranted = granted }

    var snapshot by remember { mutableStateOf(TrackingSnapshot(emptyList(), 0, 0)) }
    var frameW by remember { mutableIntStateOf(480) }
    var frameH by remember { mutableIntStateOf(640) }
    val busy = remember { AtomicBoolean(false) }
    val executor = remember { Executors.newSingleThreadExecutor() }

    DisposableEffect(Unit) {
        onDispose { executor.shutdown() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Object Tracking",
            subtitle = tracker.algorithmName,
            onBack = onBack
        )

        if (!cameraGranted) {
            Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                CameraPermissionCard(onRequestPermission = { permLauncher.launch(Manifest.permission.CAMERA) })
            }
            return@Column
        }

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
            DisposableEffect(lifecycleOwner) {
                val future = ProcessCameraProvider.getInstance(context)
                future.addListener({
                    try {
                        val provider = future.get()
                        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysis.setAnalyzer(executor) { proxy ->
                            if (busy.compareAndSet(false, true)) {
                                try {
                                    val bmp = ImageUtils.imageProxyToBitmap(proxy, maxDim = 480)
                                    if (bmp != null) {
                                        frameW = bmp.width
                                        frameH = bmp.height
                                        val det = runBlocking {
                                            container.objectDetector.detect(bmp, streamMode = true)
                                        }
                                        snapshot = tracker.update(det.detections)
                                    }
                                } catch (e: Exception) {
                                    Log.e("Tracking", "Track frame failed", e)
                                } finally {
                                    busy.set(false)
                                }
                            }
                            proxy.close()
                        }
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    } catch (e: Exception) {
                        Log.e("Tracking", "Bind failed", e)
                    }
                }, ContextCompat.getMainExecutor(context))
                onDispose { runCatching { future.get().unbindAll() } }
            }

            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            TrackingOverlayCanvas(
                tracks = snapshot.activeTracks,
                frameWidth = frameW.toFloat(),
                frameHeight = frameH.toFloat(),
                modifier = Modifier.fillMaxSize()
            )
        }

        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricReadoutCard("Active IDs", "${snapshot.activeTracks.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                MetricReadoutCard("Unique Count", "${snapshot.totalUniqueCount}", accent = MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                MetricReadoutCard("Frames", "${snapshot.frameIndex}", accent = MaterialTheme.colorScheme.tertiary, modifier = Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        tracker.reset()
                        snapshot = TrackingSnapshot(emptyList(), 0, 0)
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Reset Counter") }
                Button(
                    onClick = {
                        scope.launch {
                            container.analysisRepository.recordAnalysis(
                                moduleType = "Tracking",
                                algorithmName = tracker.algorithmName,
                                modelName = container.objectDetector.modelName,
                                detectionResults = "${snapshot.totalUniqueCount} unique objects across ${snapshot.frameIndex} frames",
                                detectionCount = snapshot.totalUniqueCount
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("Log Session") }
            }
            if (snapshot.activeTracks.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        snapshot.activeTracks.joinToString(" • ") { "ID#${it.id} ${it.label}" },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}
