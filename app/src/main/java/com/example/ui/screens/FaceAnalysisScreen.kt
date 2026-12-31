package com.example.ui.screens

import android.graphics.Bitmap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ImageUtils
import com.example.core.VisionLabContainer
import com.example.data.security.EnrolledTemplateInfo
import com.example.data.security.VerificationMatch
import com.example.domain.model.AsyncUiState
import com.example.domain.model.FaceAnalysisOutput
import com.example.ui.components.MetricReadoutCard
import com.example.ui.components.ModuleTopBar
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FaceAnalysisScreen(
    container: VisionLabContainer,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val consentGranted by container.settingsRepository.biometricConsentGranted
        .collectAsStateWithLifecycle(initialValue = false)

    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var state by remember { mutableStateOf<AsyncUiState<FaceAnalysisOutput>>(AsyncUiState.Idle) }
    var templates by remember { mutableStateOf<List<EnrolledTemplateInfo>>(emptyList()) }
    var showConsentDialog by remember { mutableStateOf(false) }
    var enrollLabel by remember { mutableStateOf("") }
    var verifyResult by remember { mutableStateOf<VerificationMatch?>(null) }

    LaunchedEffect(Unit) {
        templates = container.biometricVault.listTemplates()
    }

    fun analyze(target: Bitmap) {
        bitmap = target
        verifyResult = null
        scope.launch {
            state = AsyncUiState.Loading
            runCatching { container.faceAnalyzer.analyze(target) }
                .onSuccess { out ->
                    state = AsyncUiState.Success(out)
                    container.analysisRepository.recordAnalysis(
                        moduleType = "Face",
                        algorithmName = "Face Landmarks & Alignment",
                        modelName = out.modelName,
                        detectionResults = "${out.faces.size} face(s) detected with landmarks & head angles",
                        detectionCount = out.faces.size,
                        processingDurationMs = out.durationMs
                    )
                }
                .onFailure { state = AsyncUiState.Error(it.localizedMessage ?: "Face analysis failed") }
        }
    }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch { ImageUtils.decodeUri(context, uri, 960)?.let { analyze(it) } }
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            icon = { Icon(Icons.Outlined.Lock, null) },
            title = { Text("Consent-Based Enrollment") },
            text = {
                Text(
                    "Biometric geometric templates are encrypted using Android Keystore AES-256-GCM and stored strictly inside this app's private vault. No recognition is performed without your explicit consent. You can delete templates anytime."
                )
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        container.settingsRepository.setBiometricConsent(true)
                        showConsentDialog = false
                    }
                }) { Text("I Consent") }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("Cancel") }
            }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ModuleTopBar(
            title = "Face Analysis",
            subtitle = "Landmarks, Alignment & Encrypted Vault",
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Pick Portrait Image from Gallery")
                }
            }

            // Privacy Guarantee Card
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.VerifiedUser, null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (consentGranted) "Enrollment consent active. Templates encrypted with Keystore AES-256-GCM."
                            else "Identity verification is locked until you explicitly grant consent.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            when (val cur = state) {
                is AsyncUiState.Idle -> {}
                is AsyncUiState.Loading -> item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Detecting faces, landmarks & pose angles…")
                    }
                }
                is AsyncUiState.Error -> item {
                    Text(cur.message, color = MaterialTheme.colorScheme.error)
                }
                is AsyncUiState.Success -> {
                    val out = cur.data
                    val bmp = bitmap
                    if (bmp != null) {
                        item {
                            val aspect = (bmp.width.toFloat() / bmp.height.toFloat()).coerceIn(0.65f, 1.8f)
                            val primary = MaterialTheme.colorScheme.primary
                            val secondary = MaterialTheme.colorScheme.secondary
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(aspect)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.Black)
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Face landmarks overlay",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Canvas(Modifier.fillMaxSize()) {
                                    val sx = size.width / out.imageWidth.coerceAtLeast(1)
                                    val sy = size.height / out.imageHeight.coerceAtLeast(1)
                                    out.faces.forEach { face ->
                                        drawRect(
                                            color = primary,
                                            topLeft = Offset(face.bounds.left * sx, face.bounds.top * sy),
                                            size = Size(face.bounds.width() * sx, face.bounds.height() * sy),
                                            style = Stroke(width = 2.5.dp.toPx())
                                        )
                                        face.contourPoints.forEach { (cx, cy) ->
                                            drawCircle(primary.copy(alpha = 0.7f), radius = 2.dp.toPx(), center = Offset(cx * sx, cy * sy))
                                        }
                                        face.landmarks.forEach { lm ->
                                            drawCircle(secondary, radius = 4.dp.toPx(), center = Offset(lm.x * sx, lm.y * sy))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            MetricReadoutCard("Faces", "${out.faces.size}", accent = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                            MetricReadoutCard("Latency", "${out.durationMs}", "ms", MaterialTheme.colorScheme.secondary, modifier = Modifier.weight(1f))
                        }
                    }

                    out.faces.firstOrNull()?.let { face ->
                        item {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Head Alignment Angles", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Pitch X: ${"%.1f".format(face.headEulerX)}°   Yaw Y: ${"%.1f".format(face.headEulerY)}°   Roll Z: ${"%.1f".format(face.headEulerZ)}°",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    face.smilingProbability?.let {
                                        Text("Smile prob: ${(it * 100).toInt()}% • Landmarks: ${face.landmarks.size}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    if (!consentGranted) {
                                        OutlinedButton(
                                            onClick = { showConsentDialog = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text("Enable Consent-Based Vault")
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = enrollLabel,
                                            onValueChange = { enrollLabel = it },
                                            label = { Text("Template Label") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        container.biometricVault.enrollTemplate(enrollLabel, face.geometryVector)
                                                        templates = container.biometricVault.listTemplates()
                                                        enrollLabel = ""
                                                        Toast.makeText(context, "Encrypted template enrolled", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Enroll") }
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        verifyResult = container.biometricVault.verify(face.geometryVector)
                                                        if (verifyResult == null) {
                                                            Toast.makeText(context, "No enrolled templates yet", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            ) { Text("Verify") }
                                        }
                                        verifyResult?.let { match ->
                                            Text(
                                                if (match.isMatch) "Match: ${match.matchedLabel} (${"%.1f".format(match.cosineSimilarity * 100)}%)"
                                                else "No match (closest: ${match.matchedLabel}, ${"%.1f".format(match.cosineSimilarity * 100)}%)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (match.isMatch) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Encrypted Templates List + Deletion Controls
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ENCRYPTED TEMPLATES (${templates.size})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (templates.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    container.biometricVault.deleteAll()
                                    templates = emptyList()
                                    verifyResult = null
                                }
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                        ) { Text("Delete All") }
                    }
                }
            }
            items(templates, key = { it.id }) { tpl ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(tpl.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "AES-256-GCM • ${tpl.dimensions} dims • ${SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(tpl.enrolledAtMs))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            scope.launch {
                                container.biometricVault.deleteTemplate(tpl.id)
                                templates = container.biometricVault.listTemplates()
                            }
                        }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete template", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
