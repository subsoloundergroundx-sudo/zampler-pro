package com.example.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import com.example.NativeEngine
import kotlinx.coroutines.isActive
import kotlin.math.abs

/**
 * Pure frame-rate-independent PLL step helper for Ableton-smooth playhead interpolation.
 * Extrapolates forward by `dtSec * ratePerSec` between audio callbacks and gently corrects
 * drift toward [enginePos] without sawtooth snapping. Large jumps/loop wraps snap immediately.
 */
internal fun advanceSmoothPlayhead(
    current: Float,
    enginePos: Float,
    dtSec: Float,
    ratePerSec: Float,
    wrapLength: Float? = null,
    snapThreshold: Float = 0.75f,
    pullGain: Float = 0.28f
): Float {
    val safeDt = dtSec.coerceIn(0f, 0.05f)
    val extrapolated = if (wrapLength != null && wrapLength > 0.001f) {
        var next = current + safeDt * ratePerSec
        while (next >= wrapLength) next -= wrapLength
        while (next < 0f) next += wrapLength
        next
    } else {
        (current + safeDt * ratePerSec).coerceAtLeast(0f)
    }

    if (!enginePos.isFinite() || enginePos < 0f) return extrapolated

    val err = if (wrapLength != null && wrapLength > 0.001f) {
        var d = enginePos - extrapolated
        val half = wrapLength * 0.5f
        if (d > half) d -= wrapLength
        else if (d < -half) d += wrapLength
        d
    } else {
        enginePos - extrapolated
    }

    if (abs(err) > snapThreshold) return enginePos

    val corrected = extrapolated + err * pullGain.coerceIn(0.05f, 1.0f)
    return if (wrapLength != null && wrapLength > 0.001f) {
        var w = corrected % wrapLength
        if (w < 0f) w += wrapLength
        w
    } else {
        corrected.coerceAtLeast(0f)
    }
}

/**
 * Single `withFrameNanos`-driven smooth playhead in **beats** (reads native atomic lock-free
 * once per display frame — 60/90/120Hz GPU-only translation, zero coroutine restarts).
 */
@Composable
fun rememberSmoothPlayheadBeat(
    isPlaying: Boolean,
    fallbackBeat: Float,
    bpm: Float
): FloatState {
    val state = remember { mutableFloatStateOf(fallbackBeat) }
    val latestFallback by rememberUpdatedState(fallbackBeat)
    val latestBpm by rememberUpdatedState(bpm)

    if (!isPlaying && abs(state.floatValue - fallbackBeat) > 0.0005f) {
        state.floatValue = fallbackBeat
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            state.floatValue = latestFallback
            return@LaunchedEffect
        }
        var cur = if (NativeEngine.isAvailable) {
            NativeEngine.getTimelinePlayheadBeat().takeIf { it.isFinite() && it >= 0f } ?: latestFallback
        } else {
            latestFallback
        }
        state.floatValue = cur
        var lastNanos = withFrameNanos { it }
        while (isActive && isPlaying) {
            val nowNanos = withFrameNanos { it }
            val dtSec = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = nowNanos
            val curBpm = if (NativeEngine.isAvailable) {
                NativeEngine.getBpm().takeIf { it.isFinite() && it in 40f..240f } ?: latestBpm
            } else {
                latestBpm
            }
            val engBeat = if (NativeEngine.isAvailable) NativeEngine.getTimelinePlayheadBeat() else -1f
            cur = advanceSmoothPlayhead(
                current = cur,
                enginePos = engBeat,
                dtSec = dtSec,
                ratePerSec = curBpm.coerceIn(40f, 240f) / 60f,
                wrapLength = null,
                snapThreshold = 0.5f,
                pullGain = 0.30f
            )
            state.floatValue = cur
        }
    }
    return state
}

/**
 * Single `withFrameNanos`-driven smooth playhead in **16th-note steps** for Sequence & Piano Roll.
 * Never restarts on polled state updates; wraps smoothly across [lengthSteps].
 */
@Composable
fun rememberSmoothPlayheadStep(
    isPlaying: Boolean,
    fallbackStep: Float,
    lengthSteps: Int,
    bpm: Float? = null
): FloatState {
    val state = remember { mutableFloatStateOf(fallbackStep) }
    val latestFallback by rememberUpdatedState(fallbackStep)
    val latestLength by rememberUpdatedState(lengthSteps.coerceAtLeast(1).toFloat())
    val latestBpm by rememberUpdatedState(bpm ?: 120f)

    if (!isPlaying && abs(state.floatValue - fallbackStep) > 0.0005f) {
        state.floatValue = fallbackStep
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            state.floatValue = latestFallback
            return@LaunchedEffect
        }
        val initLen = latestLength
        var cur = if (NativeEngine.isAvailable) {
            NativeEngine.getPlayheadStepFloat().takeIf { it.isFinite() && it >= 0f } ?: latestFallback
        } else {
            latestFallback
        }
        state.floatValue = cur % initLen
        var lastNanos = withFrameNanos { it }
        while (isActive && isPlaying) {
            val nowNanos = withFrameNanos { it }
            val dtSec = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNanos = nowNanos
            val curBpm = if (NativeEngine.isAvailable) {
                NativeEngine.getBpm().takeIf { it.isFinite() && it in 40f..240f } ?: latestBpm
            } else {
                latestBpm
            }
            val engStep = if (NativeEngine.isAvailable) NativeEngine.getPlayheadStepFloat() else -1f
            cur = advanceSmoothPlayhead(
                current = cur,
                enginePos = engStep,
                dtSec = dtSec,
                ratePerSec = (curBpm.coerceIn(40f, 240f) / 60f) * 4f,
                wrapLength = latestLength,
                snapThreshold = 1.5f,
                pullGain = 0.30f
            )
            state.floatValue = cur
        }
    }
    return state
}
