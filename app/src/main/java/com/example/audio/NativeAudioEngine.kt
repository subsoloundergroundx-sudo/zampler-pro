package com.example.audio

import android.util.Log

/**
 * JNI Bridge to high-performance C++17 Oboe audio engine.
 * Thread-safe: All UI calls dispatch into lock-free SPSC queues or atomic variables.
 */
object NativeAudioEngine {
    private const val TAG = "NativeAudioEngine"
    private var isNativeLoaded = false

    init {
        try {
            System.loadLibrary("padforge_engine")
            isNativeLoaded = true
            Log.i(TAG, "Native audio engine library 'padforge_engine' loaded successfully.")
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "Native library not found on this architecture or running on host JVM: ${e.message}")
            isNativeLoaded = false
        }
    }

    val isAvailable: Boolean
        get() = isNativeLoaded

    // Native lifecycle
    external fun initEngine(): Boolean
    external fun startEngine(): Boolean
    external fun stopEngine()

    // Pad actions
    external fun triggerPad(padId: Int, velocity: Float, pitchRatio: Float)
    external fun stopPad(padId: Int)
    external fun loadPadSample(padId: Int, data: FloatArray, numFrames: Int, sampleRate: Int)
    external fun setPadCrop(padId: Int, startNorm: Float, endNorm: Float)
    external fun setPadLoop(padId: Int, loop: Boolean)
    external fun setPadOneShot(padId: Int, oneShot: Boolean)
    external fun setPadReverse(padId: Int, reverse: Boolean)
    external fun setPadBus(padId: Int, busId: Int)
    external fun setPadVolume(padId: Int, volume: Float)
    external fun setPadPan(padId: Int, pan: Float)
    external fun setPadPitch(padId: Int, pitchRatio: Float)

    // Global Transport
    external fun setTempo(bpm: Float)
    external fun setSwing(swing: Float)
    external fun setSeqStep(step: Int, padId: Int, active: Boolean, velocity: Float)
    external fun setSeqPlaying(playing: Boolean)
    external fun clearSequence()

    // Multi-Bus Mixer
    external fun setBusVolume(busId: Int, volume: Float)
    external fun setBusPan(busId: Int, pan: Float)
    external fun setBusMute(busId: Int, mute: Boolean)
    external fun setBusSolo(busId: Int, solo: Boolean)
    external fun setBusDpc(busId: Int, inGain: Float, thresh: Float, outGain: Float, enabled: Boolean)
    external fun setBusFilter(busId: Int, filterType: Int, cutoffHz: Float, resonance: Float)

    // Perform FX
    external fun setPerformFx(fxIndex: Int, amount: Float)

    // Real-time Atomics Readout
    external fun getBusPeak(busId: Int): Float
    external fun getMasterPeakL(): Float
    external fun getMasterPeakR(): Float
    external fun getCurrentStep(): Int
    external fun isSequencerPlaying(): Boolean
}
