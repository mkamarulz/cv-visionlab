package com.example.vision.tracking

import android.graphics.RectF
import com.example.domain.interfaces.ObjectTracker
import com.example.domain.model.DetectedBox
import com.example.domain.model.TrackedObject
import com.example.domain.model.TrackingSnapshot
import kotlin.math.max
import kotlin.math.min

/**
 * SORT-inspired multi-object tracker using IoU greedy matching and constant-velocity
 * centroid prediction for smooth ID persistence and trajectory tracking across frames.
 */
class SortObjectTracker(
    private val iouThreshold: Float = 0.25f,
    private val maxMissedFrames: Int = 8,
    private val maxTrailPoints: Int = 24
) : ObjectTracker {

    override val algorithmName: String = "SORT (IoU + Velocity Centroid)"

    private class InternalTrack(
        val id: Int,
        var label: String,
        var confidence: Float,
        var bounds: RectF,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var ageFrames: Int = 1,
        var missedFrames: Int = 0,
        val trail: ArrayDeque<Pair<Float, Float>> = ArrayDeque()
    )

    private val tracks = mutableListOf<InternalTrack>()
    private var nextTrackId = 1
    private var frameCounter = 0

    override fun update(detections: List<DetectedBox>): TrackingSnapshot {
        frameCounter++

        // 1. Predict next bounding box position via constant velocity
        val predicted = tracks.map { track ->
            RectF(
                track.bounds.left + track.vx,
                track.bounds.top + track.vy,
                track.bounds.right + track.vx,
                track.bounds.bottom + track.vy
            )
        }

        // 2. Build IoU candidate pairs sorted descending
        data class Match(val trackIdx: Int, val detIdx: Int, val iou: Float)
        val candidates = mutableListOf<Match>()
        for (ti in tracks.indices) {
            for (di in detections.indices) {
                val iou = computeIoU(predicted[ti], detections[di].bounds)
                if (iou >= iouThreshold) {
                    candidates.add(Match(ti, di, iou))
                }
            }
        }
        candidates.sortByDescending { it.iou }

        val matchedTracks = mutableSetOf<Int>()
        val matchedDets = mutableSetOf<Int>()

        for (m in candidates) {
            if (m.trackIdx in matchedTracks || m.detIdx in matchedDets) continue
            matchedTracks.add(m.trackIdx)
            matchedDets.add(m.detIdx)
            val track = tracks[m.trackIdx]
            val det = detections[m.detIdx]
            val prevCx = track.bounds.centerX()
            val prevCy = track.bounds.centerY()
            val newCx = det.bounds.centerX()
            val newCy = det.bounds.centerY()
            // Damped velocity update
            track.vx = 0.5f * track.vx + 0.5f * (newCx - prevCx)
            track.vy = 0.5f * track.vy + 0.5f * (newCy - prevCy)
            track.bounds = RectF(det.bounds)
            track.label = det.label
            track.confidence = det.confidence
            track.ageFrames++
            track.missedFrames = 0
            track.trail.addLast(newCx to newCy)
            while (track.trail.size > maxTrailPoints) track.trail.removeFirst()
        }

        // 3. Age unmatched tracks and prune expired ones
        val iterator = tracks.iterator()
        var idx = 0
        while (iterator.hasNext()) {
            val track = iterator.next()
            if (idx !in matchedTracks) {
                track.missedFrames++
                track.bounds = predicted[idx]
                if (track.missedFrames > maxMissedFrames) {
                    iterator.remove()
                }
            }
            idx++
        }

        // 4. Spawn new tracks for unmatched detections
        for (di in detections.indices) {
            if (di in matchedDets) continue
            val det = detections[di]
            val newId = nextTrackId++
            val trail = ArrayDeque<Pair<Float, Float>>().apply {
                addLast(det.bounds.centerX() to det.bounds.centerY())
            }
            tracks.add(
                InternalTrack(
                    id = newId,
                    label = det.label,
                    confidence = det.confidence,
                    bounds = RectF(det.bounds),
                    trail = trail
                )
            )
        }

        val activeSnapshot = tracks
            .filter { it.missedFrames <= 2 }
            .map {
                TrackedObject(
                    id = it.id,
                    label = it.label,
                    confidence = it.confidence,
                    bounds = RectF(it.bounds),
                    trajectory = it.trail.toList(),
                    ageFrames = it.ageFrames,
                    missedFrames = it.missedFrames
                )
            }

        return TrackingSnapshot(
            activeTracks = activeSnapshot,
            totalUniqueCount = nextTrackId - 1,
            frameIndex = frameCounter
        )
    }

    override fun reset() {
        tracks.clear()
        nextTrackId = 1
        frameCounter = 0
    }

    companion object {
        fun computeIoU(a: RectF, b: RectF): Float {
            val left = max(a.left, b.left)
            val top = max(a.top, b.top)
            val right = min(a.right, b.right)
            val bottom = min(a.bottom, b.bottom)
            if (right <= left || bottom <= top) return 0f
            val intersection = (right - left) * (bottom - top)
            val areaA = max(0f, a.right - a.left) * max(0f, a.bottom - a.top)
            val areaB = max(0f, b.right - b.left) * max(0f, b.bottom - b.top)
            val union = areaA + areaB - intersection
            return if (union > 0f) intersection / union else 0f
        }
    }
}
