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
 * Dynamic CPU & rendering priority scheduler.
 * Keeps audio DSP untouched on its own C++ real-time thread while giving full
 * UI/telemetry priority ONLY to the active tab (plus open floating popups),
 * aggressively throttling background tabs to free CPU/GPU on mid-range phones.
 */
object PerformanceScheduler {
    private val _workspace = MutableStateFlow(ActiveWorkspace.PADS)
    val workspace: StateFlow<ActiveWorkspace> = _workspace.asStateFlow()

    private val _lowPowerTheme = MutableStateFlow(false)
    private val _liteMode = MutableStateFlow(false)
    val liteMode: StateFlow<Boolean> = _liteMode.asStateFlow()
    fun setLiteMode(enabled: Boolean) { _liteMode.value = enabled }
    val lowPowerTheme: StateFlow<Boolean> = _lowPowerTheme.asStateFlow()

    private val _popupBoostActive = MutableStateFlow(false)
    val popupBoostActive: StateFlow<Boolean> = _popupBoostActive.asStateFlow()

    private val _heavyGestureActive = MutableStateFlow(false)
    val heavyGestureActive: StateFlow<Boolean> = _heavyGestureActive.asStateFlow()

    fun setHeavyGestureActive(active: Boolean) {
        if (_heavyGestureActive.value != active) {
            _heavyGestureActive.value = active
        }
    }

    fun isHeavyGestureActive(): Boolean = _heavyGestureActive.value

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

    fun setPopupBoostActive(active: Boolean) {
        if (_popupBoostActive.value != active) {
            _popupBoostActive.value = active
        }
    }

    /**
     * Returns true when the given [target] workspace is currently focused (or boosted by a popup).
     */
    fun isPriorityWorkspace(target: ActiveWorkspace): Boolean =
        _workspace.value == target || _popupBoostActive.value

    /**
     * Per-subsystem polling gates so inactive tabs suspend high-rate metering immediately.
     */
    fun shouldPollMixMeters(): Boolean =
        _workspace.value == ActiveWorkspace.MIXER || _popupBoostActive.value

    fun shouldPollPadEq(): Boolean =
        _workspace.value == ActiveWorkspace.PADS || _popupBoostActive.value

    fun shouldPollTimeline(): Boolean =
        _workspace.value == ActiveWorkspace.TIMELINE || _workspace.value == ActiveWorkspace.SEQUENCER

    fun shouldThrottleBackground(): Boolean =
        (_lowPowerTheme.value || _liteMode.value) || _workspace.value == ActiveWorkspace.BROWSER || _workspace.value == ActiveWorkspace.MIXDOWN

    /**
     * Returns the optimal JNI telemetry polling interval (ms) for the active workspace.
     * Active tabs run crisply; inactive background tabs throttle aggressively.
     */
    fun telemetryIntervalMs(
        workspace: ActiveWorkspace = _workspace.value,
        isPlaying: Boolean,
        lowPower: Boolean = (_lowPowerTheme.value || _liteMode.value)
    ): Long {
        if (_heavyGestureActive.value) return 120L
        if (_popupBoostActive.value && isPlaying) return 32L
        if (!isPlaying) return if (lowPower) 220L else 140L
        val base = when (workspace) {
            ActiveWorkspace.PIANO_ROLL -> 52L
            ActiveWorkspace.SEQUENCER -> 40L
            ActiveWorkspace.TIMELINE -> 33L
            ActiveWorkspace.BROWSER -> 240L
            ActiveWorkspace.MIXDOWN -> 140L
            ActiveWorkspace.MIXER -> 36L
            ActiveWorkspace.PADS -> 36L
        }
        return if (lowPower) (base * 1.45f).toLong().coerceAtMost(260L) else base
    }

    /**
     * Subsystem-specific interval helper: full rate when active, deep sleep when hidden.
     */
    fun subsystemIntervalMs(
        subsystem: ActiveWorkspace,
        isPlaying: Boolean
    ): Long {
        if (_popupBoostActive.value && isPlaying) return 24L
        return if (_workspace.value == subsystem) {
            telemetryIntervalMs(subsystem, isPlaying)
        } else {
            // Background tab: drastically throttled
            if (isPlaying) 280L else 500L
        }
    }

    /**
     * Heavy editors and 8-bit Lite mode pause animated GIF/video wallpapers to free
     * GPU fill-rate and decoder CPU for instant touch/pinch/scroll feedback.
     */
    fun shouldPauseAnimatedBackground(
        workspace: ActiveWorkspace = _workspace.value,
        lowPower: Boolean = (_lowPowerTheme.value || _liteMode.value)
    ): Boolean = lowPower || workspace == ActiveWorkspace.PIANO_ROLL ||
        workspace == ActiveWorkspace.TIMELINE ||
        workspace == ActiveWorkspace.SEQUENCER

    /**
     * Whether decorative live-tile pulses or ambient shaders should run.
     */
    fun allowAmbientEffects(
        workspace: ActiveWorkspace = _workspace.value,
        lowPower: Boolean = (_lowPowerTheme.value || _liteMode.value)
    ): Boolean = !lowPower && (workspace == ActiveWorkspace.PADS || workspace == ActiveWorkspace.MIXER)
}
