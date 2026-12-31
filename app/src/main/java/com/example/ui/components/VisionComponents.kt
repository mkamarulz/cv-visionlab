package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.domain.model.DetectedBox
import com.example.domain.model.ModelStatus
import com.example.domain.model.PoseOutput
import com.example.domain.model.TrackedObject
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun ModuleTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(4.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        actions()
    }
}

@Composable
fun TelemetryPill(
    label: String,
    color: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = color.copy(alpha = 0.14f)
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
fun ModelStatusBadge(status: ModelStatus) {
    val color = when (status) {
        ModelStatus.READY, ModelStatus.DOWNLOADED -> MaterialTheme.colorScheme.secondary
        ModelStatus.CLOUD_READY, ModelStatus.DOWNLOADING -> MaterialTheme.colorScheme.primary
        ModelStatus.IMPORTED -> MaterialTheme.colorScheme.tertiary
        ModelStatus.NOT_INSTALLED -> MaterialTheme.colorScheme.outline
    }
    TelemetryPill(label = status.label.uppercase(), color = color)
}

@Composable
fun MetricReadoutCard(
    label: String,
    value: String,
    unit: String = "",
    accent: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.headlineSmall,
                    color = accent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                if (unit.isNotEmpty()) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun SourceImageToolbar(
    onPickPhoto: () -> Unit,
    onLoadSampleDesk: () -> Unit,
    onLoadPattern: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Button(
            onClick = onPickPhoto,
            modifier = Modifier
                .weight(1f)
                .testTag("pick_photo_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = ButtonDefaults.ContentPadding
        ) {
            Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Gallery", maxLines = 1)
        }
        OutlinedButton(
            onClick = onLoadSampleDesk,
            modifier = Modifier
                .weight(1f)
                .testTag("load_sample_desk_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sample", maxLines = 1)
        }
        if (onLoadPattern != null) {
            OutlinedButton(
                onClick = onLoadPattern,
                modifier = Modifier
                    .weight(1f)
                    .testTag("load_pattern_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.GridOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Pattern", maxLines = 1)
            }
        }
    }
}

@Composable
fun BeforeAfterSplitView(
    original: Bitmap,
    processed: Bitmap,
    modifier: Modifier = Modifier
) {
    var splitFraction by remember { mutableFloatStateOf(0.5f) }
    val origImg = remember(original) { original.asImageBitmap() }
    val procImg = remember(processed) { processed.asImageBitmap() }
    val dividerColor = MaterialTheme.colorScheme.primary
    val aspect = (original.width.toFloat() / original.height.toFloat()).coerceIn(0.65f, 1.85f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    splitFraction = (change.position.x / size.width.toFloat()).coerceIn(0.05f, 0.95f)
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.roundToInt()
            val h = size.height.roundToInt()
            val dstSize = IntSize(w, h)
            // Draw original on right/full
            drawImage(origImg, dstOffset = IntOffset.Zero, dstSize = dstSize)
            // Draw processed clipped to left fraction
            val splitX = size.width * splitFraction
            clipRect(left = 0f, top = 0f, right = splitX, bottom = size.height) {
                drawImage(procImg, dstOffset = IntOffset.Zero, dstSize = dstSize)
            }
            // Divider line
            drawLine(
                color = dividerColor,
                start = Offset(splitX, 0f),
                end = Offset(splitX, size.height),
                strokeWidth = 3.dp.toPx()
            )
            drawCircle(
                color = dividerColor,
                radius = 12.dp.toPx(),
                center = Offset(splitX, size.height / 2f)
            )
            drawCircle(
                color = Color(0xFF0B0F14),
                radius = 6.dp.toPx(),
                center = Offset(splitX, size.height / 2f)
            )
        }
        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp)
        ) {
            Text(
                "PROCESSED",
                style = MaterialTheme.typography.labelSmall,
                color = dividerColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
        Surface(
            color = Color.Black.copy(alpha = 0.65f),
            shape = RoundedCornerShape(6.dp),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
        ) {
            Text(
                "ORIGINAL",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
fun DetectionOverlayImage(
    bitmap: Bitmap,
    boxes: List<DetectedBox>,
    modifier: Modifier = Modifier
) {
    val img = remember(bitmap) { bitmap.asImageBitmap() }
    val boxColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val aspect = (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.65f, 1.85f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
    ) {
        Image(
            bitmap = img,
            contentDescription = "Analyzed image with bounding boxes",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / bitmap.width.toFloat()
            val sy = size.height / bitmap.height.toFloat()
            boxes.forEachIndexed { i, box ->
                val color = if (i % 2 == 0) boxColor else accentColor
                val l = box.bounds.left * sx
                val t = box.bounds.top * sy
                val r = box.bounds.right * sx
                val b = box.bounds.bottom * sy
                val w = (r - l).coerceAtLeast(4f)
                val h = (b - t).coerceAtLeast(4f)
                drawRect(
                    color = color.copy(alpha = 0.14f),
                    topLeft = Offset(l, t),
                    size = Size(w, h)
                )
                drawRect(
                    color = color,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    style = Stroke(width = 2.5.dp.toPx())
                )
                // Crisp corner brackets
                val corner = min(18.dp.toPx(), min(w, h) * 0.25f)
                val strokeW = 4.dp.toPx()
                drawLine(color, Offset(l, t), Offset(l + corner, t), strokeW)
                drawLine(color, Offset(l, t), Offset(l, t + corner), strokeW)
                drawLine(color, Offset(r, t), Offset(r - corner, t), strokeW)
                drawLine(color, Offset(r, t), Offset(r, t + corner), strokeW)
                drawLine(color, Offset(l, b), Offset(l + corner, b), strokeW)
                drawLine(color, Offset(l, b), Offset(l, b - corner), strokeW)
                drawLine(color, Offset(r, b), Offset(r - corner, b), strokeW)
                drawLine(color, Offset(r, b), Offset(r, b - corner), strokeW)
            }
        }
    }
}

@Composable
fun TrackingOverlayCanvas(
    tracks: List<TrackedObject>,
    frameWidth: Float,
    frameHeight: Float,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF00D4FF),
        Color(0xFF10E59D),
        Color(0xFFFFB020),
        Color(0xFFFF5C6C),
        Color(0xFF8B9CFF)
    )
    Canvas(modifier = modifier) {
        if (frameWidth <= 0f || frameHeight <= 0f) return@Canvas
        val sx = size.width / frameWidth
        val sy = size.height / frameHeight
        tracks.forEach { track ->
            val c = palette[(track.id - 1).coerceAtLeast(0) % palette.size]
            val l = track.bounds.left * sx
            val t = track.bounds.top * sy
            val w = (track.bounds.width() * sx).coerceAtLeast(4f)
            val h = (track.bounds.height() * sy).coerceAtLeast(4f)
            drawRect(
                color = c,
                topLeft = Offset(l, t),
                size = Size(w, h),
                style = Stroke(width = 2.5.dp.toPx())
            )
            if (track.trajectory.size >= 2) {
                val path = Path().apply {
                    moveTo(track.trajectory.first().first * sx, track.trajectory.first().second * sy)
                    track.trajectory.drop(1).forEach { (px, py) ->
                        lineTo(px * sx, py * sy)
                    }
                }
                drawPath(
                    path = path,
                    color = c.copy(alpha = 0.85f),
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            drawCircle(
                color = c,
                radius = 5.dp.toPx(),
                center = Offset(track.bounds.centerX() * sx, track.bounds.centerY() * sy)
            )
        }
    }
}

@Composable
fun PoseOverlayImage(
    bitmap: Bitmap,
    pose: PoseOutput,
    modifier: Modifier = Modifier
) {
    val img = remember(bitmap) { bitmap.asImageBitmap() }
    val boneColor = MaterialTheme.colorScheme.primary
    val jointColor = MaterialTheme.colorScheme.secondary
    val aspect = (bitmap.width.toFloat() / bitmap.height.toFloat()).coerceIn(0.65f, 1.85f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
    ) {
        Image(
            bitmap = img,
            contentDescription = "Pose estimation result",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sx = size.width / pose.imageWidth.coerceAtLeast(1).toFloat()
            val sy = size.height / pose.imageHeight.coerceAtLeast(1).toFloat()
            pose.connections.forEach { conn ->
                drawLine(
                    color = boneColor,
                    start = Offset(conn.start.x * sx, conn.start.y * sy),
                    end = Offset(conn.end.x * sx, conn.end.y * sy),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            pose.landmarks.filter { it.inFrameLikelihood > 0.3f }.forEach { pt ->
                drawCircle(
                    color = jointColor,
                    radius = 5.dp.toPx(),
                    center = Offset(pt.x * sx, pt.y * sy)
                )
            }
        }
    }
}

@Composable
fun CameraPermissionCard(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Camera Access Required",
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Grant camera permission for live CameraX preview, real-time filtering, object tracking, and frame capture. Frames stay local unless you send them to Gemini.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier.testTag("grant_camera_permission_button")
            ) {
                Text("Grant Camera Permission")
            }
        }
    }
}

@Composable
fun EmptyStatePanel(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = CircleShape,
            modifier = Modifier.size(60.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, actionText: String? = null, onAction: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (actionText != null && onAction != null) {
            androidx.compose.material3.TextButton(onClick = onAction) {
                Text(actionText, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}
