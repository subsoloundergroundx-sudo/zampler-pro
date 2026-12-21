package com.example.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Identifies the primary active workspace so the UI and telemetry scheduler can
 * dynamically prioritize rendering budget for the active screen on mid-range Android devices.
 */
enum class ActiveWorkspace {
    PADS,
    SEQUENCER,
    PIANO_ROLL,
    MIXER,
    TIMELINE,
    BROWSER,
    MIXDOWN
}

/**
 * Dynamic CPU & rendering throttle scheduler.
 * Keeps audio DSP untouched on its own C++ real-time thread while reducing
 * off-screen metering, FFT polling, and animated background overhead when
 * the user is inside heavy gesture editors (Piano Roll, Sequencer, Timeline)
 * or using the lightweight 8-bit theme mode.
 */
object PerformanceScheduler {
    private val _workspace = MutableStateFlow(ActiveWorkspace.PADS)
    val workspace: StateFlow<ActiveWorkspace> = _workspace.asStateFlow()

    private val _lowPowerTheme = MutableStateFlow(false)
    val lowPowerTheme: StateFlow<Boolean> = _lowPowerTheme.asStateFlow()

    fun setWorkspace(workspace: ActiveWorkspace) {
        if (_workspace.value != workspace) {
            _workspace.value = workspace
        }
    }

    fun setLowPowerTheme(enabled: Boolean) {
        if (_lowPowerTheme.value != enabled) {
            _lowPowerTheme.value = enabled
        }
    }

    /**
     * Returns the optimal JNI telemetry polling interval (ms) for the active workspace.
     * Heavy touch/gesture canvases prioritize 60fps UI responsiveness over background metering.
     */
    fun telemetryIntervalMs(
        workspace: ActiveWorkspace = _workspace.value,
        isPlaying: Boolean,
        lowPower: Boolean = _lowPowerTheme.value
    ): Long {
        if (!isPlaying) return if (lowPower) 180L else 110L
        val base = when (workspace) {
            ActiveWorkspace.PIANO_ROLL -> 64L
            ActiveWorkspace.SEQUENCER -> 56L
            ActiveWorkspace.TIMELINE -> 50L
            ActiveWorkspace.BROWSER -> 140L
            ActiveWorkspace.MIXDOWN -> 80L
            ActiveWorkspace.MIXER -> 33L
            ActiveWorkspace.PADS -> 33L
        }
        return if (lowPower) (base * 1.45f).toLong().coerceAtMost(200L) else base
    }

    /**
     * Heavy editors and 8-bit Lite mode pause animated GIF/video wallpapers to free
     * GPU fill-rate and decoder CPU for instant touch/pinch/scroll feedback.
     */
    fun shouldPauseAnimatedBackground(
        workspace: ActiveWorkspace = _workspace.value,
        lowPower: Boolean = _lowPowerTheme.value
    ): Boolean = lowPower || workspace == ActiveWorkspace.PIANO_ROLL ||
        workspace == ActiveWorkspace.TIMELINE ||
        workspace == ActiveWorkspace.SEQUENCER

    /**
     * Whether decorative live-tile pulses or ambient shaders should run.
     */
    fun allowAmbientEffects(
        workspace: ActiveWorkspace = _workspace.value,
        lowPower: Boolean = _lowPowerTheme.value
    ): Boolean = !lowPower && (workspace == ActiveWorkspace.PADS || workspace == ActiveWorkspace.MIXER)
}
