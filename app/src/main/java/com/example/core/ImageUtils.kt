package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.camera.core.ImageProxy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

private const val TAG = "ImageUtils"

object ImageUtils {

    suspend fun decodeUri(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

                var sampleSize = 1
                while (max(bounds.outWidth, bounds.outHeight) / sampleSize > maxDim * 2) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val decoded = context.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, opts)
                } ?: return@withContext null
                scaleDownIfNeeded(decoded, maxDim)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode URI: $uri", e)
                null
            }
        }

    suspend fun decodeDrawable(
        context: Context,
        @DrawableRes resId: Int,
        maxDim: Int = 1024
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            val decoded = BitmapFactory.decodeResource(context.resources, resId, opts)
                ?: return@withContext null
            scaleDownIfNeeded(decoded, maxDim)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to decode drawable $resId", e)
            null
        }
    }

    fun scaleDownIfNeeded(source: Bitmap, maxDim: Int): Bitmap {
        val largest = max(source.width, source.height)
        if (largest <= maxDim) return source
        val scale = maxDim.toFloat() / largest.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    /** Ensures JPEG byte size stays comfortably below Gemini's 20MB inline limit. */
    fun prepareForGemini(source: Bitmap, maxDim: Int = 1024): Bitmap {
        val scaled = scaleDownIfNeeded(source, maxDim)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return if (out.size() > 12_000_000) scaleDownIfNeeded(scaled, 768) else scaled
    }

    suspend fun saveCaptureToInternal(
        context: Context,
        bitmap: Bitmap,
        prefix: String = "vision"
    ): String? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.filesDir, "captures").apply { mkdirs() }
            val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(file).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            }
            file.absolutePath
        } catch (e: Exception) {
            Log.e(TAG, "Failed to save capture", e)
            null
        }
    }

    fun imageProxyToBitmap(image: ImageProxy, maxDim: Int = 480): Bitmap? {
        return try {
            val raw = image.toBitmap()
            val rotated = if (image.imageInfo.rotationDegrees != 0) {
                val matrix = Matrix().apply {
                    postRotate(image.imageInfo.rotationDegrees.toFloat())
                }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
            } else {
                raw
            }
            scaleDownIfNeeded(rotated, maxDim)
        } catch (e: Exception) {
            Log.e(TAG, "imageProxyToBitmap failed", e)
            null
        }
    }

    /**
     * Generates a clean deterministic calibration test card bitmap containing high-contrast
     * geometric shapes, gradients, noise flecks, and grid lines for validating image processing
     * filters (edge detection, contours, thresholding, median denoising, morphology).
     */
    fun generateCalibrationPattern(width: Int = 640, height: Int = 480): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(18, 24, 34))

        val gridPaint = Paint().apply {
            color = Color.rgb(42, 56, 74)
            strokeWidth = 1.5f
        }
        val step = 40
        for (x in 0..width step step) {
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), height.toFloat(), gridPaint)
        }
        for (y in 0..height step step) {
            canvas.drawLine(0f, y.toFloat(), width.toFloat(), y.toFloat(), gridPaint)
        }

        val rectPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(0, 212, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(60f, 70f, 220f, 210f), 16f, 16f, rectPaint)

        val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 229, 157)
            style = Paint.Style.FILL
        }
        canvas.drawCircle(420f, 155f, 72f, circlePaint)

        val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 176, 32)
            style = Paint.Style.STROKE
            strokeWidth = 18f
        }
        canvas.drawCircle(420f, 155f, 102f, ringPaint)

        val triPath = Path().apply {
            moveTo(180f, 270f)
            lineTo(310f, 430f)
            lineTo(75f, 430f)
            close()
        }
        val triPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(240, 245, 252)
            style = Paint.Style.FILL
        }
        canvas.drawPath(triPath, triPaint)

        val barPaint = Paint()
        for (i in 0 until 8) {
            val shade = (i * 34).coerceAtMost(255)
            barPaint.color = Color.rgb(shade, shade, shade)
            canvas.drawRect(360f + i * 28f, 310f, 386f + i * 28f, 425f, barPaint)
        }

        // Deterministic salt-and-pepper specks to demonstrate Median Filtering
        val speckPaint = Paint()
        var seed = 42
        repeat(160) {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val sx = (seed % width).toFloat()
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            val sy = (seed % height).toFloat()
            speckPaint.color = if (it % 2 == 0) Color.WHITE else Color.BLACK
            canvas.drawRect(sx, sy, sx + 3f, sy + 3f, speckPaint)
        }

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(200, 220, 240)
            textSize = 24f
            isFakeBoldText = true
        }
        canvas.drawText("CALIBRATION TARGET", 356f, 294f, labelPaint)
        return bmp
    }
}
