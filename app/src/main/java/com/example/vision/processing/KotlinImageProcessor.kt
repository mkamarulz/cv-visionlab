package com.example.vision.processing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import com.example.domain.interfaces.ImageProcessor
import com.example.domain.model.ContourBox
import com.example.domain.model.FilterParameters
import com.example.domain.model.ImageFilterType
import com.example.domain.model.MorphOperation
import com.example.domain.model.ProcessingOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure Kotlin/Android pixel-level computer vision filter engine implementing all 8
 * core OpenCV-style operations. Runs natively on Dispatchers.Default and under Robolectric JVM tests.
 */
class KotlinImageProcessor : ImageProcessor {

    override val backendName: String = "VisionLab Kernel Engine v1.0 (OpenCV-Compatible)"

    override suspend fun apply(
        source: Bitmap,
        filter: ImageFilterType,
        params: FilterParameters
    ): ProcessingOutput = withContext(Dispatchers.Default) {
        val startNs = System.nanoTime()
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val result = when (filter) {
            ImageFilterType.GRAYSCALE -> {
                val gray = toGrayscaleArray(pixels)
                val out = grayToBitmap(gray, w, h)
                ProcessingOutput(
                    bitmap = out,
                    durationMs = elapsedMs(startNs),
                    summary = "Luminance mean: ${gray.average().roundToInt()}/255"
                )
            }

            ImageFilterType.GAUSSIAN_BLUR -> {
                val r = params.kernelRadius.coerceIn(1, 6)
                val outPixels = gaussianBlurRgb(pixels, w, h, r)
                val out = pixelsToBitmap(outPixels, w, h)
                ProcessingOutput(
                    bitmap = out,
                    durationMs = elapsedMs(startNs),
                    summary = "Separable Gaussian kernel ${r * 2 + 1}x${r * 2 + 1}"
                )
            }

            ImageFilterType.MEDIAN_FILTER -> {
                val r = params.kernelRadius.coerceIn(1, 3)
                val outPixels = medianFilterRgb(pixels, w, h, r)
                val out = pixelsToBitmap(outPixels, w, h)
                ProcessingOutput(
                    bitmap = out,
                    durationMs = elapsedMs(startNs),
                    summary = "Rank-order median window ${r * 2 + 1}x${r * 2 + 1}"
                )
            }

            ImageFilterType.CANNY_EDGE -> {
                val gray = toGrayscaleArray(pixels)
                val edges = cannyEdges(gray, w, h, params.lowThreshold, params.highThreshold)
                val edgePixels = edges.count { it > 0 }
                val out = grayToBitmap(edges, w, h)
                val density = (edgePixels * 100f / (w * h))
                ProcessingOutput(
                    bitmap = out,
                    durationMs = elapsedMs(startNs),
                    summary = "Edges: ${"%.1f".format(density)}% (${params.lowThreshold}/${params.highThreshold})"
                )
            }

            ImageFilterType.THRESHOLD -> {
                val gray = toGrayscaleArray(pixels)
                val t = if (params.useOtsu) computeOtsuThreshold(gray) else params.binaryThreshold.coerceIn(0, 255)
                val binary = IntArray(gray.size) { if (gray[it] >= t) 255 else 0 }
                val fgPct = binary.count { it == 255 } * 100f / binary.size
                ProcessingOutput(
                    bitmap = grayToBitmap(binary, w, h),
                    durationMs = elapsedMs(startNs),
                    computedThreshold = t,
                    summary = "${if (params.useOtsu) "Otsu" else "Binary"} T=$t • FG ${"%.1f".format(fgPct)}%"
                )
            }

            ImageFilterType.HISTOGRAM_EQ -> {
                val eqPixels = histogramEqualizeRgb(pixels)
                ProcessingOutput(
                    bitmap = pixelsToBitmap(eqPixels, w, h),
                    durationMs = elapsedMs(startNs),
                    summary = "CDF luminance equalization applied"
                )
            }

            ImageFilterType.CONTOUR_DETECTION -> {
                val gray = toGrayscaleArray(pixels)
                val edges = cannyEdges(gray, w, h, params.lowThreshold, params.highThreshold)
                val contours = extractContourBoxes(edges, w, h, minPixels = 20)
                val out = source.copy(Bitmap.Config.ARGB_8888, true)
                val canvas = Canvas(out)
                // Overlay subtle edge pixels + bounding boxes
                val edgeOverlay = IntArray(w * h) { i ->
                    if (edges[i] > 0) Color.argb(185, 0, 212, 255) else Color.TRANSPARENT
                }
                val edgeBmp = pixelsToBitmap(edgeOverlay, w, h)
                canvas.drawBitmap(edgeBmp, 0f, 0f, null)

                val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(16, 229, 157)
                    style = Paint.Style.STROKE
                    strokeWidth = max(2f, w / 240f)
                }
                contours.take(40).forEach { box ->
                    canvas.drawRect(box.bounds, boxPaint)
                }
                ProcessingOutput(
                    bitmap = out,
                    durationMs = elapsedMs(startNs),
                    contourCount = contours.size,
                    contours = contours,
                    summary = "${contours.size} contours extracted"
                )
            }

            ImageFilterType.MORPHOLOGY -> {
                val gray = toGrayscaleArray(pixels)
                val t = if (params.useOtsu) computeOtsuThreshold(gray) else params.binaryThreshold
                val binary = IntArray(gray.size) { if (gray[it] >= t) 255 else 0 }
                val r = params.kernelRadius.coerceIn(1, 3)
                val morphed = when (params.morphOperation) {
                    MorphOperation.ERODE -> erodeBinary(binary, w, h, r)
                    MorphOperation.DILATE -> dilateBinary(binary, w, h, r)
                    MorphOperation.OPEN -> dilateBinary(erodeBinary(binary, w, h, r), w, h, r)
                    MorphOperation.CLOSE -> erodeBinary(dilateBinary(binary, w, h, r), w, h, r)
                }
                ProcessingOutput(
                    bitmap = grayToBitmap(morphed, w, h),
                    durationMs = elapsedMs(startNs),
                    computedThreshold = t,
                    summary = "${params.morphOperation.label} (${r * 2 + 1}x${r * 2 + 1}, T=$t)"
                )
            }
        }
        result
    }

    internal fun toGrayscaleArray(pixels: IntArray): IntArray = IntArray(pixels.size) { i ->
        val c = pixels[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
    }

    internal fun computeOtsuThreshold(gray: IntArray): Int {
        val hist = IntArray(256)
        for (v in gray) hist[v.coerceIn(0, 255)]++
        val total = gray.size
        var sum = 0.0
        for (t in 0..255) sum += t * hist[t]
        var sumB = 0.0
        var wB = 0
        var maxVar = -1.0
        var threshold = 128
        for (t in 0..255) {
            wB += hist[t]
            if (wB == 0) continue
            val wF = total - wB
            if (wF == 0) break
            sumB += t * hist[t]
            val mB = sumB / wB
            val mF = (sum - sumB) / wF
            val between = wB.toDouble() * wF.toDouble() * (mB - mF) * (mB - mF)
            if (between > maxVar) {
                maxVar = between
                threshold = t
            }
        }
        return threshold
    }

    private fun gaussianKernel(radius: Int): FloatArray {
        val sigma = max(0.8f, radius * 0.55f)
        val size = radius * 2 + 1
        val kernel = FloatArray(size)
        var sum = 0f
        for (i in 0 until size) {
            val x = (i - radius).toFloat()
            val v = exp(-(x * x) / (2f * sigma * sigma))
            kernel[i] = v
            sum += v
        }
        for (i in kernel.indices) kernel[i] /= sum
        return kernel
    }

    private fun gaussianBlurRgb(pixels: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val kernel = gaussianKernel(radius)
        val temp = IntArray(pixels.size)
        val out = IntArray(pixels.size)

        // Horizontal pass
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var r = 0f
                var g = 0f
                var b = 0f
                for (k in -radius..radius) {
                    val sx = (x + k).coerceIn(0, w - 1)
                    val p = pixels[rowOff + sx]
                    val wt = kernel[k + radius]
                    r += ((p shr 16) and 0xFF) * wt
                    g += ((p shr 8) and 0xFF) * wt
                    b += (p and 0xFF) * wt
                }
                temp[rowOff + x] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255)
                )
            }
        }
        // Vertical pass
        for (y in 0 until h) {
            for (x in 0 until w) {
                var r = 0f
                var g = 0f
                var b = 0f
                for (k in -radius..radius) {
                    val sy = (y + k).coerceIn(0, h - 1)
                    val p = temp[sy * w + x]
                    val wt = kernel[k + radius]
                    r += ((p shr 16) and 0xFF) * wt
                    g += ((p shr 8) and 0xFF) * wt
                    b += (p and 0xFF) * wt
                }
                out[y * w + x] = Color.rgb(
                    r.roundToInt().coerceIn(0, 255),
                    g.roundToInt().coerceIn(0, 255),
                    b.roundToInt().coerceIn(0, 255)
                )
            }
        }
        return out
    }

    private fun gaussianBlurGray(gray: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val kernel = gaussianKernel(radius)
        val temp = FloatArray(gray.size)
        val out = IntArray(gray.size)
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var acc = 0f
                for (k in -radius..radius) {
                    acc += gray[rowOff + (x + k).coerceIn(0, w - 1)] * kernel[k + radius]
                }
                temp[rowOff + x] = acc
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var acc = 0f
                for (k in -radius..radius) {
                    acc += temp[(y + k).coerceIn(0, h - 1) * w + x] * kernel[k + radius]
                }
                out[y * w + x] = acc.roundToInt().coerceIn(0, 255)
            }
        }
        return out
    }

    private fun medianFilterRgb(pixels: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val size = (radius * 2 + 1) * (radius * 2 + 1)
        val mid = size / 2
        val rs = IntArray(size)
        val gs = IntArray(size)
        val bs = IntArray(size)
        val out = IntArray(pixels.size)

        for (y in 0 until h) {
            for (x in 0 until w) {
                var idx = 0
                for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val rowOff = sy * w
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val p = pixels[rowOff + sx]
                        rs[idx] = (p shr 16) and 0xFF
                        gs[idx] = (p shr 8) and 0xFF
                        bs[idx] = p and 0xFF
                        idx++
                    }
                }
                rs.sort()
                gs.sort()
                bs.sort()
                out[y * w + x] = Color.rgb(rs[mid], gs[mid], bs[mid])
            }
        }
        return out
    }

    internal fun cannyEdges(
        gray: IntArray,
        w: Int,
        h: Int,
        lowThreshold: Int,
        highThreshold: Int
    ): IntArray {
        val blurred = gaussianBlurGray(gray, w, h, 1)
        val mag = FloatArray(w * h)
        val dir = ByteArray(w * h)

        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val tl = blurred[(y - 1) * w + (x - 1)]
                val tc = blurred[(y - 1) * w + x]
                val tr = blurred[(y - 1) * w + (x + 1)]
                val ml = blurred[y * w + (x - 1)]
                val mr = blurred[y * w + (x + 1)]
                val bl = blurred[(y + 1) * w + (x - 1)]
                val bc = blurred[(y + 1) * w + x]
                val br = blurred[(y + 1) * w + (x + 1)]

                val gx = (-tl + tr - 2 * ml + 2 * mr - bl + br).toFloat()
                val gy = (-tl - 2 * tc - tr + bl + 2 * bc + br).toFloat()
                val idx = y * w + x
                mag[idx] = hypot(gx, gy)

                var angle = atan2(gy, gx) * (180.0 / PI)
                if (angle < 0) angle += 180.0
                dir[idx] = when {
                    angle < 22.5 || angle >= 157.5 -> 0
                    angle < 67.5 -> 1
                    angle < 112.5 -> 2
                    else -> 3
                }.toByte()
            }
        }

        // Non-maximum suppression
        val nms = FloatArray(w * h)
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val m = mag[idx]
                val (n1, n2) = when (dir[idx].toInt()) {
                    0 -> mag[idx - 1] to mag[idx + 1]
                    1 -> mag[(y - 1) * w + (x + 1)] to mag[(y + 1) * w + (x - 1)]
                    2 -> mag[(y - 1) * w + x] to mag[(y + 1) * w + x]
                    else -> mag[(y - 1) * w + (x - 1)] to mag[(y + 1) * w + (x + 1)]
                }
                nms[idx] = if (m >= n1 && m >= n2) m else 0f
            }
        }

        // Double threshold + hysteresis
        val low = lowThreshold.coerceIn(5, 250).toFloat()
        val high = highThreshold.coerceIn(lowThreshold + 5, 400).toFloat()
        val out = IntArray(w * h)
        val STRONG = 255
        val WEAK = 128
        for (i in nms.indices) {
            out[i] = when {
                nms[i] >= high -> STRONG
                nms[i] >= low -> WEAK
                else -> 0
            }
        }
        val queue = ArrayDeque<Int>()
        for (i in out.indices) {
            if (out[i] == STRONG) queue.add(i)
        }
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            for (dy in -1..1) {
                val ny = y + dy
                if (ny !in 0 until h) continue
                for (dx in -1..1) {
                    val nx = x + dx
                    if (nx !in 0 until w) continue
                    val nIdx = ny * w + nx
                    if (out[nIdx] == WEAK) {
                        out[nIdx] = STRONG
                        queue.add(nIdx)
                    }
                }
            }
        }
        for (i in out.indices) {
            if (out[i] != STRONG) out[i] = 0
        }
        return out
    }

    private fun histogramEqualizeRgb(pixels: IntArray): IntArray {
        val gray = toGrayscaleArray(pixels)
        val hist = IntArray(256)
        for (v in gray) hist[v]++
        val cdf = IntArray(256)
        var running = 0
        var cdfMin = -1
        for (i in 0..255) {
            running += hist[i]
            cdf[i] = running
            if (cdfMin == -1 && running > 0) cdfMin = running
        }
        val denom = max(1, pixels.size - cdfMin).toFloat()
        val lut = IntArray(256) { i ->
            (((cdf[i] - cdfMin) / denom) * 255f).roundToInt().coerceIn(0, 255)
        }
        return IntArray(pixels.size) { i ->
            val p = pixels[i]
            val yOld = gray[i]
            val yNew = lut[yOld]
            val ratio = if (yOld > 0) yNew.toFloat() / yOld.toFloat() else 1f
            val r = (((p shr 16) and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
            val g = (((p shr 8) and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
            val b = ((p and 0xFF) * ratio).roundToInt().coerceIn(0, 255)
            Color.rgb(r, g, b)
        }
    }

    internal fun extractContourBoxes(
        edges: IntArray,
        w: Int,
        h: Int,
        minPixels: Int = 20
    ): List<ContourBox> {
        val visited = BooleanArray(w * h)
        val boxes = mutableListOf<ContourBox>()
        val stack = IntArray(w * h)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val start = y * w + x
                if (edges[start] == 0 || visited[start]) continue
                var sp = 0
                stack[sp++] = start
                visited[start] = true
                var minX = x
                var maxX = x
                var minY = y
                var maxY = y
                var count = 0

                while (sp > 0) {
                    val idx = stack[--sp]
                    val cx = idx % w
                    val cy = idx / w
                    count++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    for (dy in -1..1) {
                        val ny = cy + dy
                        if (ny !in 0 until h) continue
                        val rowOff = ny * w
                        for (dx in -1..1) {
                            val nx = cx + dx
                            if (nx !in 0 until w) continue
                            val nIdx = rowOff + nx
                            if (edges[nIdx] != 0 && !visited[nIdx]) {
                                visited[nIdx] = true
                                stack[sp++] = nIdx
                            }
                        }
                    }
                }
                if (count >= minPixels && (maxX - minX) >= 8 && (maxY - minY) >= 8) {
                    boxes.add(
                        ContourBox(
                            bounds = RectF(
                                minX.toFloat(),
                                minY.toFloat(),
                                maxX.toFloat(),
                                maxY.toFloat()
                            ),
                            pixelCount = count
                        )
                    )
                }
            }
        }
        return boxes.sortedByDescending { it.pixelCount }
    }

    private fun erodeBinary(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var allFg = true
                outer@ for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val rowOff = sy * w
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        if (src[rowOff + sx] == 0) {
                            allFg = false
                            break@outer
                        }
                    }
                }
                out[y * w + x] = if (allFg) 255 else 0
            }
        }
        return out
    }

    private fun dilateBinary(src: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var anyFg = false
                outer@ for (dy in -radius..radius) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val rowOff = sy * w
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        if (src[rowOff + sx] != 0) {
                            anyFg = true
                            break@outer
                        }
                    }
                }
                out[y * w + x] = if (anyFg) 255 else 0
            }
        }
        return out
    }

    private fun grayToBitmap(gray: IntArray, w: Int, h: Int): Bitmap {
        val pixels = IntArray(gray.size) { i ->
            val v = gray[i].coerceIn(0, 255)
            Color.rgb(v, v, v)
        }
        return pixelsToBitmap(pixels, w, h)
    }

    private fun pixelsToBitmap(pixels: IntArray, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, w, 0, 0, w, h)
        return bmp
    }

    private fun elapsedMs(startNs: Long): Long =
        ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
}
