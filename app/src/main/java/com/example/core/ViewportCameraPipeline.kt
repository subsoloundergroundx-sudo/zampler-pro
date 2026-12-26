package com.example.core

import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Lock-free double-buffered camera snapshot for GPU-pipeline timelines and mixers.
 * Matches the Zampler gesture/LOD contract:
 *  - lodTier 0 = MACRO (quad only, minimal detail)
 *  - lodTier 1 = MID   (mipmap / active gesture fast path)
 *  - lodTier 2 = DETAIL (full peak waveform / high-res curves)
 */
class CameraSnapshot(
    var zoomX: Float = 36f,
    var zoomY: Float = 68f,
    var panX: Float = 0f,
    var panY: Float = 0f,
    var velX: Float = 0f,
    var lodTier: Int = 2,
    var gestureActive: Boolean = false,
    var seq: Long = 0L
) {
    fun copyFrom(src: CameraSnapshot) {
        zoomX = src.zoomX
        zoomY = src.zoomY
        panX = src.panX
        panY = src.panY
        velX = src.velX
        lodTier = src.lodTier
        gestureActive = src.gestureActive
        seq = src.seq
    }
}

/**
 * Pre-allocated pointer gesture accumulator updated solely on pointer callbacks
 * (zero mutex, zero heap allocations per move event).
 */
class GestureAccumulator {
    var pendingPinchRatio: Float = 1f
    var pendingDeltaX: Float = 0f
    var pendingDeltaY: Float = 0f
    var anchorNormX: Float = 0.5f
    var anchorNormY: Float = 0.5f
    var dirty: Boolean = false

    fun onPinchMove(scaleDelta: Float, focalX: Float, focalY: Float, viewportW: Float, viewportH: Float) {
        pendingPinchRatio *= scaleDelta.coerceIn(0.6f, 1.6f)
        anchorNormX = (focalX / max(1f, viewportW)).coerceIn(0f, 1f)
        anchorNormY = (focalY / max(1f, viewportH)).coerceIn(0f, 1f)
        dirty = true
    }

    fun onPanMove(dx: Float, dy: Float) {
        pendingDeltaX += dx
        pendingDeltaY += dy
        dirty = true
    }

    fun reset() {
        pendingPinchRatio = 1f
        pendingDeltaX = 0f
        pendingDeltaY = 0f
        dirty = false
    }
}

/**
 * Lock-free double-buffered CameraSnapshot controller with focal-point anchored pinch-to-zoom,
 * exponential fling inertia damping, and dynamic LOD selection.
 */
class ViewportCameraController(
    initialZoomX: Float = 36f,
    initialZoomY: Float = 68f,
    private val minZoomX: Float = 16f,
    private val maxZoomX: Float = 220f,
    private val minZoomY: Float = 44f,
    private val maxZoomY: Float = 112f,
    private val damping: Float = 6.5f
) {
    val accumulator = GestureAccumulator()
    private val buffers = arrayOf(
        CameraSnapshot(zoomX = initialZoomX, zoomY = initialZoomY),
        CameraSnapshot(zoomX = initialZoomX, zoomY = initialZoomY)
    )
    private val publishedReadIdx = AtomicInteger(0)

    fun current(): CameraSnapshot = buffers[publishedReadIdx.get()]

    fun setGestureEnd(flingVelocityX: Float) {
        val curr = current()
        curr.velX = flingVelocityX
        curr.gestureActive = abs(flingVelocityX) > 12f
        if (!curr.gestureActive) {
            PerformanceScheduler.setHeavyGestureActive(false)
        }
    }

    fun clearGestureActive() {
        val readIdx = publishedReadIdx.get()
        val writeIdx = 1 - readIdx
        val next = buffers[writeIdx]
        next.copyFrom(buffers[readIdx])
        next.gestureActive = false
        next.lodTier = selectLodTier(next.zoomX, false)
        next.seq += 1L
        publishedReadIdx.set(writeIdx)
        PerformanceScheduler.setHeavyGestureActive(false)
    }

    /**
     * Publishes the next double-buffered CameraSnapshot keeping the exact world coordinate
     * under the user's pinch focal point anchored in place (zero jump!).
     */
    fun publishFrame(
        dtSec: Float,
        viewportW: Float,
        maxPanX: Float,
        maxPanY: Float,
        density: Float
    ): CameraSnapshot {
        val readIdx = publishedReadIdx.get()
        val writeIdx = 1 - readIdx
        val curr = buffers[readIdx]
        val next = buffers[writeIdx]
        next.copyFrom(curr)

        val safeVw = max(1f, viewportW)
        val safeDt = dtSec.coerceIn(0.001f, 0.05f)

        if (accumulator.dirty) {
            val oldZoomX = next.zoomX
            val oldPxPerBeat = max(1f, oldZoomX * density)
            val newZoomX = (oldZoomX * accumulator.pendingPinchRatio).coerceIn(minZoomX, maxZoomX)
            val newPxPerBeat = max(1f, newZoomX * density)

            val yLerp = 1f + (accumulator.pendingPinchRatio - 1f) * 0.35f
            next.zoomX = newZoomX
            next.zoomY = (next.zoomY * yLerp).coerceIn(minZoomY, maxZoomY)

            // Keep pinch focal point anchored to the exact same beat/sample
            val anchorPx = accumulator.anchorNormX * safeVw
            val worldAnchorBeat = (anchorPx + next.panX) / oldPxPerBeat
            val anchoredPanX = worldAnchorBeat * newPxPerBeat - anchorPx - accumulator.pendingDeltaX
            next.panX = anchoredPanX.coerceIn(0f, max(0f, maxPanX))
            next.panY = (next.panY - accumulator.pendingDeltaY).coerceIn(0f, max(0f, maxPanY))

            next.gestureActive = true
            next.velX = 0f
            accumulator.reset()
            PerformanceScheduler.setHeavyGestureActive(true)
        } else if (abs(next.velX) > 6f) {
            next.panX = (next.panX + next.velX * safeDt).coerceIn(0f, max(0f, maxPanX))
            next.velX *= exp(-damping * safeDt)
            next.gestureActive = true
        } else {
            next.velX = 0f
            if (next.gestureActive) {
                next.gestureActive = false
                PerformanceScheduler.setHeavyGestureActive(false)
            }
        }

        next.lodTier = selectLodTier(next.zoomX, next.gestureActive)
        next.seq += 1L
        publishedReadIdx.set(writeIdx)
        return next
    }

    fun syncFromExternal(zoomX: Float, zoomY: Float, panX: Float, panY: Float) {
        val curr = current()
        curr.zoomX = zoomX.coerceIn(minZoomX, maxZoomX)
        curr.zoomY = zoomY.coerceIn(minZoomY, maxZoomY)
        curr.panX = max(0f, panX)
        curr.panY = max(0f, panY)
        curr.lodTier = selectLodTier(curr.zoomX, curr.gestureActive)
    }

    companion object {
        const val LOD_MACRO = 0
        const val LOD_MID = 1
        const val LOD_DETAIL = 2

        fun selectLodTier(zoomX: Float, gestureActive: Boolean): Int = when {
            zoomX < 22f -> LOD_MACRO
            gestureActive || zoomX < 48f -> LOD_MID
            else -> LOD_DETAIL
        }
    }
}

/**
 * Binary-search helper returning the slice of sorted items whose beat range overlaps
 * [viewStartBeat, viewEndBeat]. Avoids allocating intermediate lists when scanning large timelines.
 */
fun isBeatRangeVisible(
    startBeat: Float,
    lengthBeats: Float,
    viewStartBeat: Float,
    viewEndBeat: Float,
    marginBeats: Float = 2f
): Boolean {
    val endBeat = startBeat + max(0.25f, lengthBeats)
    return endBeat >= (viewStartBeat - marginBeats) && startBeat <= (viewEndBeat + marginBeats)
}
