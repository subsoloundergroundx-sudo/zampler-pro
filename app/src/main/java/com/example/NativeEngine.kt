package com.example

import android.util.Log
import java.nio.ByteBuffer

enum class PadMode(val id: Int, val label: String) {
    ONE_SHOT(0, "ONE-SHOT"),
    GATE(1, "GATE"),
    LOOP(2, "LOOP");

    companion object {
        fun fromId(id: Int): PadMode = values().find { it.id == id } ?: ONE_SHOT
    }
}

object NativeEngine {
    private const val TAG = "NativeEngine"
    private var isLoaded = false

    // Global Parameter ID Constants matching C++ GlobalParamId enum
    const val PARAM_MASTER_GAIN = 0
    const val PARAM_FILTER_CUTOFF = 1
    const val PARAM_FILTER_RES = 2
    const val PARAM_MASTER_PITCH = 3
    const val PARAM_BITCRUSH = 4
    const val PARAM_DRIVE = 5
    const val PARAM_REVERB = 6
    const val PARAM_DELAY = 7
    const val PARAM_TEMPO = 8
    const val PARAM_SWING = 9

    // 1. Filter Effect (Andy Simper SVF)
    const val PARAM_FILTER_BYPASS = 10
    const val PARAM_FILTER_TYPE = 11 // 0.0 = Low-pass, 1.0 = High-pass
    const val PARAM_FILTER_WET = 12

    // 2. Bitcrush Effect (Quantization & Downsample)
    const val PARAM_CRUSH_BYPASS = 13
    const val PARAM_CRUSH_RATE = 14
    const val PARAM_CRUSH_WET = 15

    // 3. Delay Effect (Stereo Feedback Delay)
    const val PARAM_DELAY_BYPASS = 16
    const val PARAM_DELAY_FEEDBACK = 17
    const val PARAM_DELAY_WET = 18

    // 4. Reverb Effect (Schroeder-Moorer Freeverb Network)
    const val PARAM_REVERB_BYPASS = 19
    const val PARAM_REVERB_DAMP = 20
    const val PARAM_REVERB_WET = 21

    // 5. Dynamic Range Compressor
    const val PARAM_COMP_BYPASS = 22
    const val PARAM_COMP_THRESH = 23
    const val PARAM_COMP_RATIO = 24
    const val PARAM_COMP_ATTACK = 25
    const val PARAM_COMP_RELEASE = 26
    const val PARAM_COMP_MAKEUP = 27
    const val PARAM_COMP_WET = 28
    const val PARAM_TOUCH_VELOCITY = 29

    // Pad Parameter ID Constants matching C++ PadParamId enum
    const val PAD_PARAM_MODE = 10
    const val PAD_PARAM_PITCH = 11
    const val PAD_PARAM_GAIN = 12
    const val PAD_PARAM_PAN = 13
    const val PAD_PARAM_ATTACK = 14
    const val PAD_PARAM_RELEASE = 15
    const val PAD_PARAM_CHOKE = 16
    const val PAD_PARAM_START_FRAME = 17
    const val PAD_PARAM_END_FRAME = 18
    const val PAD_PARAM_MIXER_CH = 19
    const val PAD_PARAM_STRETCH_EN = 20
    const val PAD_PARAM_STRETCH_BEATS = 21
    const val PAD_PARAM_EQ_ENABLED = 22
    const val PAD_PARAM_EQ_LOW_FREQ = 23
    const val PAD_PARAM_EQ_LOW_GAIN = 24
    const val PAD_PARAM_EQ_MID_FREQ = 25
    const val PAD_PARAM_EQ_MID_GAIN = 26
    const val PAD_PARAM_EQ_MID_Q = 27
    const val PAD_PARAM_EQ_HIGH_FREQ = 28
    const val PAD_PARAM_EQ_HIGH_GAIN = 29
    const val PAD_PARAM_EQ_LOW_DYN = 30
    const val PAD_PARAM_EQ_LOW_DYN_THRESH = 31
    const val PAD_PARAM_EQ_LOW_DYN_RANGE = 32
    const val PAD_PARAM_EQ_LOW_MASK = 33
    const val PAD_PARAM_EQ_LOW_MASK_SENS = 34
    const val PAD_PARAM_EQ_MID_DYN = 35
    const val PAD_PARAM_EQ_MID_DYN_THRESH = 36
    const val PAD_PARAM_EQ_MID_DYN_RANGE = 37
    const val PAD_PARAM_EQ_MID_MASK = 38
    const val PAD_PARAM_EQ_MID_MASK_SENS = 39
    const val PAD_PARAM_EQ_HIGH_DYN = 40
    const val PAD_PARAM_EQ_HIGH_DYN_THRESH = 41
    const val PAD_PARAM_EQ_HIGH_DYN_RANGE = 42
    const val PAD_PARAM_EQ_HIGH_MASK = 43
    const val PAD_PARAM_EQ_HIGH_MASK_SENS = 44
    const val PAD_PARAM_DECAY = 45
    const val PAD_PARAM_SUSTAIN = 46
    const val PAD_PARAM_FILTER_CUTOFF = 47
    const val PAD_PARAM_FILTER_RES = 48

    const val NUM_PADS = 64
    const val NUM_PAD_BANKS = 4
    const val PADS_PER_BANK = 16
    const val MAX_STEPS = 256
    const val MAX_TICKS = 512

    const val NUM_MIXER_CHANNELS = 10
    const val MASTER_BUS_CHANNEL = 10
    const val TOTAL_MIXER_BUSES = 11
    const val NUM_MIXER_SLOTS = 10

    const val MAX_TIMELINE_TRACKS = 8
    const val TIMELINE_PARAM_START_BEAT = 0
    const val TIMELINE_PARAM_SOURCE_BPM = 1
    const val TIMELINE_PARAM_GAIN = 2
    const val TIMELINE_PARAM_MUTE = 3
    const val TIMELINE_PARAM_STRETCH = 4
    const val TIMELINE_PARAM_TRIM_START = 5
    const val TIMELINE_PARAM_TRIM_END = 6
    const val TIMELINE_PARAM_LENGTH_BEATS = 7
    const val TIMELINE_PARAM_LOOP = 8
    const val TIMELINE_PARAM_PITCH = 9
    const val TIMELINE_PARAM_PAN = 10
    const val TIMELINE_PARAM_SOLO = 11
    const val TIMELINE_PARAM_BYPASS_MASTER_FX = 12
    const val TIMELINE_PARAM_MIXER_CH = 13

    const val RENDER_MODE_TIMELINE = 0
    const val RENDER_MODE_PATTERN = 1
    const val RENDER_FMT_WAV16 = 0
    const val RENDER_FMT_WAV24 = 1
    const val RENDER_FMT_MP3_320 = 2
    const val RENDER_FMT_MP3_192 = 3
    const val RENDER_FMT_WAV32F = 4
    const val RENDER_FMT_MP3_128 = 5

    const val INTERP_LINEAR = 0
    const val INTERP_HERMITE6 = 1
    const val INTERP_SINC64 = 2
    const val INTERP_SINC512 = 3

    const val TAIL_LEAVE = 0
    const val TAIL_CUT = 1
    const val TAIL_WRAP = 2

    init {
        try {
            System.loadLibrary("padengine")
            isLoaded = true
            Log.i(TAG, "Native library 'padengine' loaded successfully.")
        } catch (e: UnsatisfiedLinkError) {
            Log.e(TAG, "Failed to load 'padengine'", e)
            isLoaded = false
        }
    }

    val isAvailable: Boolean
        get() = isLoaded

    // JNI external functions
    external fun ping(): String
    external fun initEngine(): Boolean
    external fun nativeStart(): Boolean
    external fun nativeStop()
    external fun nativeSetPreferredAudioConfig(sampleRate: Int, framesPerBurst: Int)
    external fun nativeRestartStream(sampleRate: Int, framesPerBurst: Int): Boolean
    external fun nativeSetBitPerfectMode(enabled: Boolean, dacSampleRateHz: Int)
    external fun nativeIsBitPerfectMode(): Boolean
    external fun nativeGetAudioStreamStatus(): IntArray
    external fun nativeSetSmartDisableEnabled(enabled: Boolean)
    external fun nativeIsSmartDisableEnabled(): Boolean
    external fun nativeGetSmartDisableStatus(): IntArray
    external fun nativeSetSmartHyperFocusEnabled(enabled: Boolean)
    external fun nativeIsSmartHyperFocusEnabled(): Boolean
    external fun nativeTriggerPad(index: Int, velocity: Float): Boolean
    external fun nativeTriggerPadPitched(index: Int, velocity: Float, pitchOffset: Float): Boolean
    external fun nativeReleasePad(index: Int): Boolean
    external fun nativeSetParam(id: Int, value: Float): Boolean
    external fun nativeGetParam(id: Int): Float
    external fun nativeSetPadParam(padIndex: Int, paramId: Int, value: Float): Boolean
    external fun nativeLoadSample(padIndex: Int, byteBuffer: ByteBuffer, frames: Int, sampleRate: Int): Boolean
    external fun nativeClearPad(padIndex: Int): Boolean
    external fun nativeDrainFreeQueue()
    external fun nativeIsPadLoaded(padIndex: Int): Boolean
    external fun nativeGetPadFrames(padIndex: Int): Int
    external fun nativeStopAll(): Boolean
    external fun nativeGetLatencyMillis(): Float
    external fun nativeGetXRunCount(): Int
    external fun nativeGetCpuLoad(): Float
    external fun nativeGetPeakLevel(): Float
    external fun nativeIsRunning(): Boolean
    external fun nativeGetBufferSize(): Int
    external fun nativeGetSampleRate(): Int
    external fun nativeGetActiveVoiceCount(): Int
    external fun nativeGetPadMode(padIndex: Int): Int
    external fun nativeGetPadPitch(padIndex: Int): Float
    external fun nativeGetPadGain(padIndex: Int): Float
    external fun nativeGetPadPan(padIndex: Int): Float
    external fun nativeGetPadChoke(padIndex: Int): Int
    external fun nativeGetPadStartFrame(padIndex: Int): Int
    external fun nativeGetPadEndFrame(padIndex: Int): Int
    external fun nativeGetPadSampleRate(padIndex: Int): Int
    external fun nativeGetPadPlayhead(padIndex: Int): Float
    external fun nativeSetPadBounds(padIndex: Int, startFrame: Int, endFrame: Int): Boolean
    external fun nativeFindZeroCrossing(padIndex: Int, targetFrame: Int, searchRadius: Int): Int
    external fun nativeGetWaveformPeaks(padIndex: Int, numPoints: Int): FloatArray?
    external fun nativeGetWaveformDetail(padIndex: Int, numPoints: Int): FloatArray?
    external fun nativeGetWaveformSamplesRange(padIndex: Int, startFrame: Int, frameCount: Int, outCount: Int): FloatArray?
    external fun nativeReadLiveScopeStereo(outL: FloatArray, outR: FloatArray): Boolean
    external fun nativeGetPadSidechainTelemetry(targetPad: Int, out3: FloatArray): Boolean
    external fun nativeGetActivePadPlaybackMask(): Long
    external fun nativeNormalizeSample(padIndex: Int): Boolean
    external fun nativeReverseSample(padIndex: Int): Boolean
    external fun nativeFadeSample(padIndex: Int, isFadeIn: Boolean, fadeFrames: Int): Boolean
    external fun nativeSavePadToWav(padIndex: Int, filePath: String): Boolean
    external fun nativeSetPlaying(play: Boolean): Boolean
    external fun nativeIsPlaying(): Boolean
    external fun nativeSetRecording(rec: Boolean): Boolean
    external fun nativeIsRecording(): Boolean
    external fun nativeSetRecQuantizeMode(mode: Int)
    external fun nativeGetRecQuantizeMode(): Int
    external fun nativeSetBpm(bpm: Float): Boolean
    external fun nativeGetBpm(): Float
    external fun nativeSetSwing(swing: Float): Boolean
    external fun nativeGetSwing(): Float
    external fun nativeSetPatternLength(length: Int): Boolean
    external fun nativeGetPatternLength(): Int
    external fun nativeGetCurrentStep(): Int
    external fun nativeSetMetronome(enable: Boolean)
    external fun nativeIsMetronomeEnabled(): Boolean
    external fun nativeSetStep(pad: Int, step: Int, active: Boolean, velocity: Float): Boolean
    external fun nativeSetStepExtended(pad: Int, tick: Int, active: Boolean, velocity: Float, shift: Float, durationTicks: Int): Boolean
    external fun nativeSetStepShift(pad: Int, tick: Int, shift: Float): Boolean
    external fun nativeGetStepActive(pad: Int, step: Int): Boolean
    external fun nativeGetStepVelocity(pad: Int, step: Int): Float
    external fun nativeGetStepShift(pad: Int, tick: Int): Float
    external fun nativeGetStepDurationTicks(pad: Int, tick: Int): Int
    external fun nativeGetPlayheadStepFloat(): Float
    external fun nativeApplyPatternSnapshot(
        lengthSteps: Int,
        pads: IntArray,
        ticks: IntArray,
        velocities: FloatArray,
        shifts: FloatArray,
        durationTicks: IntArray,
        pitchOffsets: FloatArray
    ): Boolean
    external fun nativeExportActiveNotesFlat(): FloatArray?
    external fun nativeClearPattern(): Boolean
    external fun nativeClearPadPattern(pad: Int): Boolean
    external fun nativeLoadPresetPattern(presetId: Int): Boolean
    external fun nativeGetPatternVersion(): Int

    // Per-Pad EQ, BPM Stretch & Mixer Bus JNI
    external fun nativeGetPadMixerChannel(padIndex: Int): Int
    external fun nativeIsPadStretchEnabled(padIndex: Int): Boolean
    external fun nativeGetPadStretchBeats(padIndex: Int): Float
    external fun nativeIsPadEqEnabled(padIndex: Int): Boolean
    external fun nativeGetPadEqParam(padIndex: Int, eqParamId: Int): Float
    external fun nativeSetEqMonitorPad(padIndex: Int)
    external fun nativeReadLiveEqTelemetry(out134: FloatArray): Boolean

    // 10-Channel x 10-Slot Mixer JNI
    external fun nativeSetMixerChannelVolume(ch: Int, vol: Float): Boolean
    external fun nativeGetMixerChannelVolume(ch: Int): Float
    external fun nativeSetMixerChannelPan(ch: Int, pan: Float): Boolean
    external fun nativeGetMixerChannelPan(ch: Int): Float
    external fun nativeSetMixerChannelSpatialPan(ch: Int, x: Float, y: Float, z: Float): Boolean
    external fun nativeGetMixerChannelPanY(ch: Int): Float
    external fun nativeGetMixerChannelPanZ(ch: Int): Float
    external fun nativeSetMixerChannelMute(ch: Int, mute: Boolean): Boolean
    external fun nativeGetMixerChannelMute(ch: Int): Boolean
    external fun nativeSetMixerChannelSolo(ch: Int, solo: Boolean): Boolean
    external fun nativeGetMixerChannelSolo(ch: Int): Boolean
    external fun nativeGetMixerChannelPeak(ch: Int): Float
    external fun nativeGetMixerChannelPeakL(ch: Int): Float
    external fun nativeGetMixerChannelPeakR(ch: Int): Float
    external fun nativeGetMasterPeakL(): Float
    external fun nativeGetMasterPeakR(): Float
    external fun nativeSetMixerSlotPlugin(ch: Int, slot: Int, pluginType: Int): Boolean
    external fun nativeGetMixerSlotPlugin(ch: Int, slot: Int): Int
    external fun nativeSetMixerSlotBypass(ch: Int, slot: Int, bypassed: Boolean): Boolean
    external fun nativeGetMixerSlotBypass(ch: Int, slot: Int): Boolean
    external fun nativeSetMixerSlotParam(ch: Int, slot: Int, paramIdx: Int, normValue: Float): Boolean
    external fun nativeGetMixerSlotParam(ch: Int, slot: Int, paramIdx: Int): Float
    external fun nativeGetMixerSlotMeters(ch: Int, slot: Int): FloatArray?
    external fun nativeSetMixerEqMonitorSlot(ch: Int, slot: Int)
    external fun nativeReadMixerEqTelemetry(out138: FloatArray): Boolean
    external fun nativeGetOttMeters(ch: Int, slot: Int): FloatArray?
    external fun nativeGetSidechainMeters(ch: Int, slot: Int): FloatArray?

    // Master LUFS / Phase Correlation & Timeline Clips JNI
    external fun nativeGetMasterLufs(): Float
    external fun nativeGetMasterCorrelation(): Float
    external fun nativeGetTimelinePlayheadBeat(): Float
    external fun nativeLoadTimelineClip(trackIdx: Int, byteBuffer: ByteBuffer, frames: Int, sampleRate: Int): Boolean
    external fun nativeClearTimelineClip(trackIdx: Int): Boolean
    external fun nativeSetTimelineTrackParam(trackIdx: Int, paramId: Int, value: Float): Boolean
    external fun nativeGetTimelineTrackParam(trackIdx: Int, paramId: Int): Float
    external fun nativeIsTimelineTrackLoaded(trackIdx: Int): Boolean
    external fun nativeGetTimelineTrackFrames(trackIdx: Int): Int
    external fun nativeGetTimelineTrackSampleRate(trackIdx: Int): Int
    external fun nativeSaveTimelineClipToWav(trackIdx: Int, filePath: String): Boolean
    external fun nativeSetTimelineSongMode(songMode: Boolean)
    external fun nativeIsTimelineSongMode(): Boolean
    external fun nativeSetTimelineLoop(loopEnabled: Boolean, loopEndBeat: Float)
    external fun nativeSeekTimelineBeat(beat: Float): Boolean
    external fun nativeSetTimelinePatternSlot(
        slotIdx: Int,
        lengthSteps: Int,
        pads: IntArray,
        ticks: IntArray,
        velocities: FloatArray,
        shifts: FloatArray,
        durationTicks: IntArray,
        pitchOffsets: FloatArray
    )
    external fun nativeSetTimelinePatternClips(
        patIndices: IntArray,
        startBeats: FloatArray,
        lengthBeats: FloatArray,
        mutes: IntArray
    )
    external fun nativeLoadAndPlayPreview(byteBuffer: ByteBuffer, frames: Int, sampleRate: Int, loop: Boolean): Boolean
    external fun nativeStopPreview(): Boolean
    external fun nativeSeekPreview(normPos: Float): Boolean
    external fun nativeSetPreviewLoop(loop: Boolean)
    external fun nativeSetPreviewVolume(vol: Float)
    external fun nativeIsPreviewPlaying(): Boolean
    external fun nativeGetPreviewPositionNorm(): Float
    external fun nativeRenderOfflineToFile(
        filePath: String,
        mode: Int,
        format: Int,
        repeatCount: Int,
        tailSeconds: Float,
        normalize: Boolean,
        includeMasterFx: Boolean
    ): Boolean
    external fun nativeRenderOfflineToFileEx(
        filePath: String,
        mode: Int,
        format: Int,
        targetSampleRate: Int,
        interpolationMode: Int,
        oversampleFactor: Int,
        tailMode: Int,
        tailSeconds: Float,
        ditherEnabled: Boolean,
        normalize: Boolean,
        includeMasterFx: Boolean,
        repeatCount: Int
    ): Boolean
    external fun nativeSetLiveOversampling(factor: Int)
    external fun nativeGetLiveOversampling(): Int
    external fun nativeGetRenderProgress(): Float
    external fun nativeCancelOfflineRender()
    external fun nativeSwapPads(padA: Int, padB: Int): Boolean
    external fun nativeCopyPad(srcIdx: Int, dstIdx: Int): Boolean
    external fun nativeMergePads(srcIdx: Int, dstIdx: Int): Boolean
    external fun nativeAppendPadToEnd(srcIdx: Int, dstIdx: Int): Boolean
    external fun nativeCloneTimelineClip(srcTrackIdx: Int, dstTrackIdx: Int): Boolean
    external fun nativeSetActivePatternIndex(idx: Int)
    external fun nativeSetTimelineAutomationClips(
        targetTypes: IntArray,
        targetIds: IntArray,
        targetSubIds: IntArray,
        targetParamIds: IntArray,
        startBeats: FloatArray,
        lengthBeats: FloatArray,
        minVals: FloatArray,
        maxVals: FloatArray,
        mutes: IntArray,
        pointCounts: IntArray,
        flatPointBeats: FloatArray,
        flatPointValues: FloatArray,
        patternIndices: IntArray
    )
    external fun nativeRenderPatternToFile(
        slotIdx: Int,
        filePath: String,
        format: Int,
        includeInsertsAndSends: Boolean,
        includeMasterFx: Boolean,
        targetSampleRate: Int,
        interpolationMode: Int,
        oversampleFactor: Int,
        tailSeconds: Float,
        ditherEnabled: Boolean,
        normalize: Boolean,
        repeatCount: Int
    ): Boolean
    external fun nativeConsolidatePatternToPad(
        slotIdx: Int,
        targetPadIdx: Int,
        includeInsertsAndSends: Boolean,
        includeMasterFx: Boolean,
        targetSampleRate: Int
    ): Boolean

    external fun nativeConsolidatePatternToPadWithMipmap(
        slotIdx: Int,
        targetPadIdx: Int,
        includeInsertsAndSends: Boolean,
        includeMasterFx: Boolean,
        targetSampleRate: Int,
        tailMs: Float,
        maxTailFlushMs: Float,
        preserveLoopMode: Boolean
    ): FloatArray?
    external fun nativeStartMasterRecording(tempRawPath: String, recordMasterBus: Boolean): Boolean
    external fun nativeStopMasterRecordingAndExport(
        outFilePath: String,
        format: Int,
        targetSampleRate: Int,
        normalize: Boolean
    ): Boolean
    external fun nativeCancelMasterRecording()
    external fun nativeIsMasterRecording(): Boolean
    external fun nativeGetMasterRecordedFrames(): Long
    external fun nativePinBackgroundThreadToEfficiencyCores(): Boolean
    external fun nativeIsAudioThreadPinnedToBigCores(): Boolean
    external fun nativeGetCpuTopologySummary(): String

    @Volatile
    private var fixedVelocity: Float = 1.0f

    fun setFixedVelocity(velocity: Float) {
        val clamped = velocity.coerceIn(0.1f, 1.0f)
        fixedVelocity = clamped
        if (isLoaded) nativeSetParam(PARAM_TOUCH_VELOCITY, clamped)
    }

    fun getFixedVelocity(): Float = fixedVelocity

    fun setAudioDefaults(sampleRate: Int, framesPerBurst: Int) {
        if (isLoaded) nativeSetPreferredAudioConfig(sampleRate, framesPerBurst)
    }

    fun restartStream(sampleRate: Int, framesPerBurst: Int): Boolean {
        return if (isLoaded) nativeRestartStream(sampleRate, framesPerBurst) else false
    }

    data class AudioStreamStatus(
        val sampleRate: Int = 48000,
        val framesPerBurst: Int = 192,
        val isExclusive: Boolean = false,
        val apiName: String = "AUTO",
        val bitPerfectEnabled: Boolean = false
    )

    fun setBitPerfectMode(enabled: Boolean, dacSampleRateHz: Int = 0) {
        if (isLoaded) nativeSetBitPerfectMode(enabled, dacSampleRateHz)
    }

    fun isBitPerfectMode(): Boolean = if (isLoaded) nativeIsBitPerfectMode() else false

    fun getAudioStreamStatus(): AudioStreamStatus {
        if (!isLoaded) return AudioStreamStatus()
        val raw = runCatching { nativeGetAudioStreamStatus() }.getOrNull() ?: return AudioStreamStatus()
        if (raw.size < 5) return AudioStreamStatus()
        val apiLabel = when (raw[3]) {
            2 -> "AAudio"
            1 -> "OpenSL"
            else -> "AUTO"
        }
        return AudioStreamStatus(
            sampleRate = raw[0],
            framesPerBurst = raw[1],
            isExclusive = raw[2] == 1,
            apiName = apiLabel,
            bitPerfectEnabled = raw[4] == 1
        )
    }

    data class SmartDisableStatus(
        val enabled: Boolean = true,
        val sleepingPlugins: Int = 0,
        val activePlugins: Int = 0
    )

    fun setSmartDisableEnabled(enabled: Boolean) {
        if (isLoaded) nativeSetSmartDisableEnabled(enabled)
    }

    fun isSmartDisableEnabled(): Boolean = if (isLoaded) nativeIsSmartDisableEnabled() else true

    fun setSmartHyperFocusEnabled(enabled: Boolean) {
        if (isLoaded) nativeSetSmartHyperFocusEnabled(enabled)
    }

    fun isSmartHyperFocusEnabled(): Boolean = if (isLoaded) nativeIsSmartHyperFocusEnabled() else false

    fun getSmartDisableStatus(): SmartDisableStatus {
        if (!isLoaded) return SmartDisableStatus()
        val raw = runCatching { nativeGetSmartDisableStatus() }.getOrNull() ?: return SmartDisableStatus()
        if (raw.size < 3) return SmartDisableStatus()
        return SmartDisableStatus(
            enabled = raw[0] == 1,
            sleepingPlugins = raw[1].coerceAtLeast(0),
            activePlugins = raw[2].coerceAtLeast(0)
        )
    }

    // Safe wrappers that guard against missing native libs
    fun start(): Boolean {
        return if (isLoaded) {
            initEngine()
            nativeStart()
        } else false
    }

    fun stop() {
        if (isLoaded) nativeStop()
    }

    @Volatile
    var onPadTriggerListener: ((padIndex: Int, velocity: Float, pitchOffset: Float) -> Unit)? = null

    fun triggerPad(index: Int, velocity: Float = 1.0f, pitchOffset: Float = 0.0f): Boolean {
        val ok = if (isLoaded) {
            if (pitchOffset != 0.0f) nativeTriggerPadPitched(index, velocity, pitchOffset)
            else nativeTriggerPad(index, velocity)
        } else false
        onPadTriggerListener?.invoke(index, velocity, pitchOffset)
        return ok
    }

    fun releasePad(index: Int): Boolean {
        return if (isLoaded) nativeReleasePad(index) else false
    }

    fun setParam(id: Int, value: Float): Boolean {
        return if (isLoaded) nativeSetParam(id, value) else false
    }

    fun getParam(id: Int): Float {
        return if (isLoaded) nativeGetParam(id) else 0.0f
    }

    fun setEffectBypass(bypassParamId: Int, bypassed: Boolean): Boolean {
        return setParam(bypassParamId, if (bypassed) 1.0f else 0.0f)
    }

    fun isEffectBypassed(bypassParamId: Int): Boolean {
        return getParam(bypassParamId) > 0.5f
    }

    fun loadSample(padIndex: Int, byteBuffer: ByteBuffer, frames: Int, sampleRate: Int): Boolean {
        return if (isLoaded) nativeLoadSample(padIndex, byteBuffer, frames, sampleRate) else false
    }

    fun clearPad(padIndex: Int): Boolean {
        return if (isLoaded) nativeClearPad(padIndex) else false
    }

    fun isPadLoaded(padIndex: Int): Boolean {
        return if (isLoaded) nativeIsPadLoaded(padIndex) else false
    }

    fun getPadFrames(padIndex: Int): Int {
        return if (isLoaded) nativeGetPadFrames(padIndex) else 0
    }

    fun drainFreeQueue() {
        if (isLoaded) nativeDrainFreeQueue()
    }

    fun setMasterGain(gain: Float): Boolean {
        return setParam(PARAM_MASTER_GAIN, gain)
    }

    fun setPadParam(padIndex: Int, paramId: Int, value: Float): Boolean {
        return if (isLoaded) nativeSetPadParam(padIndex, paramId, value) else false
    }

    fun setPadMode(padIndex: Int, mode: PadMode): Boolean {
        return setPadParam(padIndex, PAD_PARAM_MODE, mode.id.toFloat())
    }

    fun setPadPitch(padIndex: Int, semitones: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_PITCH, semitones)
    }

    fun setPadGain(padIndex: Int, gain: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_GAIN, gain)
    }

    fun setPadPan(padIndex: Int, pan: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_PAN, pan)
    }

    fun setPadAttack(padIndex: Int, attackMs: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_ATTACK, attackMs)
    }

    fun setPadDecay(padIndex: Int, decayMs: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_DECAY, decayMs.coerceIn(5f, 4000f))
    }

    fun setPadSustain(padIndex: Int, sustain: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_SUSTAIN, sustain.coerceIn(0f, 1f))
    }

    fun setPadRelease(padIndex: Int, releaseMs: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_RELEASE, releaseMs)
    }

    fun setPadFilterCutoff(padIndex: Int, cutoffHz: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_FILTER_CUTOFF, cutoffHz.coerceIn(40f, 20000f))
    }

    fun setPadFilterRes(padIndex: Int, resonance: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_FILTER_RES, resonance.coerceIn(0f, 0.92f))
    }

    fun setPadChoke(padIndex: Int, chokeGroup: Int): Boolean {
        return setPadParam(padIndex, PAD_PARAM_CHOKE, chokeGroup.toFloat())
    }

    fun setPadMixerChannel(padIndex: Int, channel: Int): Boolean {
        return setPadParam(padIndex, PAD_PARAM_MIXER_CH, channel.toFloat())
    }

    fun setPadStretchEnabled(padIndex: Int, enabled: Boolean): Boolean {
        return setPadParam(padIndex, PAD_PARAM_STRETCH_EN, if (enabled) 1.0f else 0.0f)
    }

    fun setPadStretchBeats(padIndex: Int, beats: Float): Boolean {
        return setPadParam(padIndex, PAD_PARAM_STRETCH_BEATS, beats)
    }

    fun setPadEqEnabled(padIndex: Int, enabled: Boolean): Boolean {
        return setPadParam(padIndex, PAD_PARAM_EQ_ENABLED, if (enabled) 1.0f else 0.0f)
    }

    fun setPadEqLow(padIndex: Int, freqHz: Float, gainDb: Float): Boolean {
        val f = setPadParam(padIndex, PAD_PARAM_EQ_LOW_FREQ, freqHz)
        val g = setPadParam(padIndex, PAD_PARAM_EQ_LOW_GAIN, gainDb)
        return f && g
    }

    fun setPadEqMid(padIndex: Int, freqHz: Float, gainDb: Float, q: Float): Boolean {
        val f = setPadParam(padIndex, PAD_PARAM_EQ_MID_FREQ, freqHz)
        val g = setPadParam(padIndex, PAD_PARAM_EQ_MID_GAIN, gainDb)
        val qOk = setPadParam(padIndex, PAD_PARAM_EQ_MID_Q, q)
        return f && g && qOk
    }

    fun setPadEqHigh(padIndex: Int, freqHz: Float, gainDb: Float): Boolean {
        val f = setPadParam(padIndex, PAD_PARAM_EQ_HIGH_FREQ, freqHz)
        val g = setPadParam(padIndex, PAD_PARAM_EQ_HIGH_GAIN, gainDb)
        return f && g
    }

    fun setPadEqDynamic(padIndex: Int, band: Int, enabled: Boolean, thresholdDb: Float, rangeDb: Float): Boolean {
        val enId = when (band) { 0 -> PAD_PARAM_EQ_LOW_DYN; 1 -> PAD_PARAM_EQ_MID_DYN; else -> PAD_PARAM_EQ_HIGH_DYN }
        val thId = when (band) { 0 -> PAD_PARAM_EQ_LOW_DYN_THRESH; 1 -> PAD_PARAM_EQ_MID_DYN_THRESH; else -> PAD_PARAM_EQ_HIGH_DYN_THRESH }
        val rgId = when (band) { 0 -> PAD_PARAM_EQ_LOW_DYN_RANGE; 1 -> PAD_PARAM_EQ_MID_DYN_RANGE; else -> PAD_PARAM_EQ_HIGH_DYN_RANGE }
        return setPadParam(padIndex, enId, if (enabled) 1f else 0f) &&
            setPadParam(padIndex, thId, thresholdDb) &&
            setPadParam(padIndex, rgId, rangeDb)
    }

    fun setPadEqMask(padIndex: Int, band: Int, enabled: Boolean, sensitivity: Float): Boolean {
        val enId = when (band) { 0 -> PAD_PARAM_EQ_LOW_MASK; 1 -> PAD_PARAM_EQ_MID_MASK; else -> PAD_PARAM_EQ_HIGH_MASK }
        val sId = when (band) { 0 -> PAD_PARAM_EQ_LOW_MASK_SENS; 1 -> PAD_PARAM_EQ_MID_MASK_SENS; else -> PAD_PARAM_EQ_HIGH_MASK_SENS }
        return setPadParam(padIndex, enId, if (enabled) 1f else 0f) &&
            setPadParam(padIndex, sId, sensitivity)
    }

    fun setEqMonitorPad(padIndex: Int) {
        if (isLoaded) nativeSetEqMonitorPad(padIndex)
    }

    fun readLiveEqTelemetry(out134: FloatArray): Boolean {
        return if (isLoaded && out134.size >= 134) nativeReadLiveEqTelemetry(out134) else false
    }

    fun resetPadEq(padIndex: Int): Boolean {
        val e = setPadEqEnabled(padIndex, true)
        val l = setPadEqLow(padIndex, 100f, 0f)
        val m = setPadEqMid(padIndex, 1000f, 0f, 1.4f)
        val h = setPadEqHigh(padIndex, 6500f, 0f)
        for (b in 0..2) {
            setPadEqDynamic(padIndex, b, false, -18f, -6f)
            setPadEqMask(padIndex, b, false, 0.45f)
        }
        return e && l && m && h
    }

    fun getPadMixerChannel(padIndex: Int): Int = if (isLoaded) nativeGetPadMixerChannel(padIndex) else -1
    fun isPadStretchEnabled(padIndex: Int): Boolean = if (isLoaded) nativeIsPadStretchEnabled(padIndex) else false
    fun getPadStretchBeats(padIndex: Int): Float = if (isLoaded) nativeGetPadStretchBeats(padIndex) else 16.0f
    fun isPadEqEnabled(padIndex: Int): Boolean = if (isLoaded) nativeIsPadEqEnabled(padIndex) else true
    fun getPadEqParam(padIndex: Int, eqParamId: Int): Float = if (isLoaded) nativeGetPadEqParam(padIndex, eqParamId) else 0.0f

    // 10-Channel Mixer & 10 Plugin Slots
    fun setMixerChannelVolume(ch: Int, vol: Float): Boolean = if (isLoaded) nativeSetMixerChannelVolume(ch, vol) else false
    fun getMixerChannelVolume(ch: Int): Float = if (isLoaded) nativeGetMixerChannelVolume(ch) else 0.85f
    fun setMixerChannelPan(ch: Int, pan: Float): Boolean = if (isLoaded) nativeSetMixerChannelPan(ch, pan) else false
    fun getMixerChannelPan(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPan(ch) else 0.0f
    fun setMixerChannelSpatialPan(ch: Int, x: Float, y: Float, z: Float): Boolean =
        if (isLoaded) nativeSetMixerChannelSpatialPan(ch, x, y, z) else false
    fun getMixerChannelPanY(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPanY(ch) else 0.0f
    fun getMixerChannelPanZ(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPanZ(ch) else 0.0f
    fun setMixerChannelMute(ch: Int, mute: Boolean): Boolean = if (isLoaded) nativeSetMixerChannelMute(ch, mute) else false
    fun getMixerChannelMute(ch: Int): Boolean = if (isLoaded) nativeGetMixerChannelMute(ch) else false
    fun setMixerChannelSolo(ch: Int, solo: Boolean): Boolean = if (isLoaded) nativeSetMixerChannelSolo(ch, solo) else false
    fun getMixerChannelSolo(ch: Int): Boolean = if (isLoaded) nativeGetMixerChannelSolo(ch) else false
    fun getMixerChannelPeak(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPeak(ch) else 0.0f
    fun getMixerChannelPeakL(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPeakL(ch) else 0.0f
    fun getMixerChannelPeakR(ch: Int): Float = if (isLoaded) nativeGetMixerChannelPeakR(ch) else 0.0f
    fun getMasterPeakL(): Float = if (isLoaded) nativeGetMasterPeakL() else 0.0f
    fun getMasterPeakR(): Float = if (isLoaded) nativeGetMasterPeakR() else 0.0f
    fun getMasterLufs(): Float = if (isLoaded) nativeGetMasterLufs() else -70.0f
    fun getMasterCorrelation(): Float = if (isLoaded) nativeGetMasterCorrelation() else 1.0f
    fun getTimelinePlayheadBeat(): Float = if (isLoaded) nativeGetTimelinePlayheadBeat() else 0.0f

    fun loadTimelineClip(trackIdx: Int, byteBuffer: ByteBuffer, frames: Int, sampleRate: Int): Boolean =
        if (isLoaded) nativeLoadTimelineClip(trackIdx, byteBuffer, frames, sampleRate) else false
    fun clearTimelineClip(trackIdx: Int): Boolean =
        if (isLoaded) nativeClearTimelineClip(trackIdx) else false
    fun setTimelineTrackParam(trackIdx: Int, paramId: Int, value: Float): Boolean =
        if (isLoaded) nativeSetTimelineTrackParam(trackIdx, paramId, value) else false
    fun getTimelineTrackParam(trackIdx: Int, paramId: Int): Float =
        if (isLoaded) nativeGetTimelineTrackParam(trackIdx, paramId) else 0.0f
    fun isTimelineTrackLoaded(trackIdx: Int): Boolean =
        if (isLoaded) nativeIsTimelineTrackLoaded(trackIdx) else false
    fun getTimelineTrackFrames(trackIdx: Int): Int =
        if (isLoaded) nativeGetTimelineTrackFrames(trackIdx) else 0
    fun getTimelineTrackSampleRate(trackIdx: Int): Int =
        if (isLoaded) nativeGetTimelineTrackSampleRate(trackIdx) else 48000
    fun saveTimelineClipToWav(trackIdx: Int, filePath: String): Boolean =
        if (isLoaded) nativeSaveTimelineClipToWav(trackIdx, filePath) else false
    fun setTimelineSongMode(songMode: Boolean) {
        if (isLoaded) nativeSetTimelineSongMode(songMode)
    }
    fun isTimelineSongMode(): Boolean = if (isLoaded) nativeIsTimelineSongMode() else false
    fun setTimelineLoop(loopEnabled: Boolean, loopEndBeat: Float) {
        if (isLoaded) nativeSetTimelineLoop(loopEnabled, loopEndBeat)
    }
    fun seekTimelineBeat(beat: Float): Boolean =
        if (isLoaded) nativeSeekTimelineBeat(beat) else false
    fun setTimelinePatternSlot(
        slotIdx: Int,
        lengthSteps: Int,
        pads: IntArray,
        ticks: IntArray,
        velocities: FloatArray,
        shifts: FloatArray,
        durationTicks: IntArray,
        pitchOffsets: FloatArray
    ) {
        if (isLoaded) {
            nativeSetTimelinePatternSlot(slotIdx, lengthSteps, pads, ticks, velocities, shifts, durationTicks, pitchOffsets)
        }
    }
    fun setTimelinePatternClips(
        patIndices: IntArray,
        startBeats: FloatArray,
        lengthBeats: FloatArray,
        mutes: IntArray
    ) {
        if (isLoaded) nativeSetTimelinePatternClips(patIndices, startBeats, lengthBeats, mutes)
    }

    fun loadAndPlayPreview(byteBuffer: ByteBuffer, frames: Int, sampleRate: Int, loop: Boolean): Boolean =
        if (isLoaded) nativeLoadAndPlayPreview(byteBuffer, frames, sampleRate, loop) else false
    fun stopPreview(): Boolean = if (isLoaded) nativeStopPreview() else false
    fun seekPreview(normPos: Float): Boolean = if (isLoaded) nativeSeekPreview(normPos) else false
    fun setPreviewLoop(loop: Boolean) { if (isLoaded) nativeSetPreviewLoop(loop) }
    fun setPreviewVolume(vol: Float) { if (isLoaded) nativeSetPreviewVolume(vol) }
    fun isPreviewPlaying(): Boolean = if (isLoaded) nativeIsPreviewPlaying() else false
    fun getPreviewPositionNorm(): Float = if (isLoaded) nativeGetPreviewPositionNorm() else 0.0f

    fun renderOfflineToFile(
        filePath: String,
        mode: Int,
        format: Int,
        repeatCount: Int = 1,
        tailSeconds: Float = 2.0f,
        normalize: Boolean = true,
        includeMasterFx: Boolean = true
    ): Boolean = if (isLoaded) {
        nativeRenderOfflineToFile(filePath, mode, format, repeatCount, tailSeconds, normalize, includeMasterFx)
    } else false

    fun renderOfflineToFileEx(
        filePath: String,
        mode: Int,
        format: Int,
        targetSampleRate: Int = 48000,
        interpolationMode: Int = INTERP_SINC512,
        oversampleFactor: Int = 1,
        tailMode: Int = TAIL_LEAVE,
        tailSeconds: Float = 2.0f,
        ditherEnabled: Boolean = true,
        normalize: Boolean = true,
        includeMasterFx: Boolean = true,
        repeatCount: Int = 1
    ): Boolean = if (isLoaded) {
        nativeRenderOfflineToFileEx(
            filePath, mode, format, targetSampleRate, interpolationMode,
            oversampleFactor, tailMode, tailSeconds, ditherEnabled, normalize,
            includeMasterFx, repeatCount
        )
    } else false

    @Volatile
    var maxPluginQualityEnabled: Boolean = true
        private set

    fun enableMaxPluginQuality(enabled: Boolean) {
        maxPluginQualityEnabled = enabled
    }

    fun offlineRenderHighQuality(
        filePath: String,
        mode: Int,
        format: Int,
        targetSampleRate: Int = 48000,
        repeatCount: Int = 1,
        tailMode: Int = TAIL_LEAVE,
        tailSeconds: Float = 2.0f,
        ditherEnabled: Boolean = true,
        normalize: Boolean = true,
        includeMasterFx: Boolean = true
    ): Boolean {
        val interp = if (maxPluginQualityEnabled) INTERP_SINC512 else INTERP_HERMITE6
        val osFactor = if (maxPluginQualityEnabled) 4 else 2
        return renderOfflineToFileEx(
            filePath = filePath,
            mode = mode,
            format = format,
            targetSampleRate = targetSampleRate,
            interpolationMode = interp,
            oversampleFactor = osFactor,
            tailMode = tailMode,
            tailSeconds = tailSeconds,
            ditherEnabled = ditherEnabled,
            normalize = normalize,
            includeMasterFx = includeMasterFx,
            repeatCount = repeatCount
        )
    }

    fun setLiveOversampling(factor: Int) {
        if (isLoaded) nativeSetLiveOversampling(factor.coerceIn(1, 2))
    }

    fun getLiveOversampling(): Int = if (isLoaded) nativeGetLiveOversampling() else 1

    fun getRenderProgress(): Float = if (isLoaded) nativeGetRenderProgress() else 0.0f
    fun cancelOfflineRender() { if (isLoaded) nativeCancelOfflineRender() }

    fun swapPads(padA: Int, padB: Int): Boolean =
        if (isLoaded) nativeSwapPads(padA, padB) else false
    fun copyPad(srcIdx: Int, dstIdx: Int): Boolean =
        if (isLoaded) nativeCopyPad(srcIdx, dstIdx) else false
    fun mergePads(srcIdx: Int, dstIdx: Int): Boolean =
        if (isLoaded) nativeMergePads(srcIdx, dstIdx) else false
    fun appendPadToEnd(srcIdx: Int, dstIdx: Int): Boolean =
        if (isLoaded) nativeAppendPadToEnd(srcIdx, dstIdx) else false
    fun cloneTimelineClip(srcTrackIdx: Int, dstTrackIdx: Int): Boolean =
        if (isLoaded) nativeCloneTimelineClip(srcTrackIdx, dstTrackIdx) else false

    fun renderPatternToFile(
        slotIdx: Int,
        filePath: String,
        format: Int = RENDER_FMT_WAV16,
        includeInsertsAndSends: Boolean = true,
        includeMasterFx: Boolean = false,
        targetSampleRate: Int = 48000,
        interpolationMode: Int = INTERP_SINC512,
        oversampleFactor: Int = 1,
        tailSeconds: Float = if (includeInsertsAndSends) 1.5f else 0.02f,
        ditherEnabled: Boolean = true,
        normalize: Boolean = true,
        repeatCount: Int = 1
    ): Boolean = if (isLoaded) {
        nativeRenderPatternToFile(
            slotIdx, filePath, format, includeInsertsAndSends, includeMasterFx,
            targetSampleRate, interpolationMode, oversampleFactor,
            tailSeconds, ditherEnabled, normalize, repeatCount
        )
    } else false

    fun consolidatePatternToPad(
        slotIdx: Int,
        targetPadIdx: Int,
        includeInsertsAndSends: Boolean,
        includeMasterFx: Boolean = false,
        targetSampleRate: Int = 48000
    ): Boolean = if (isLoaded) {
        nativeConsolidatePatternToPad(
            slotIdx, targetPadIdx, includeInsertsAndSends, includeMasterFx, targetSampleRate
        )
    } else false

    data class ConsolidatePadResult(
        val frames: Int,
        val peaks64: FloatArray,
        val peaks256: FloatArray,
        val peaks1024: FloatArray
    )

    fun consolidatePatternToPadWithMipmap(
        slotIdx: Int,
        targetPadIdx: Int,
        includeInsertsAndSends: Boolean,
        includeMasterFx: Boolean = false,
        targetSampleRate: Int = 48000,
        tailMs: Float = 250f,
        maxTailFlushMs: Float = 2000f,
        preserveLoopMode: Boolean = true
    ): ConsolidatePadResult? {
        if (!isLoaded) return null
        val packed = nativeConsolidatePatternToPadWithMipmap(
            slotIdx, targetPadIdx, includeInsertsAndSends, includeMasterFx,
            targetSampleRate, tailMs, maxTailFlushMs, preserveLoopMode
        ) ?: return null
        if (packed.size < 1 + 64 + 256 + 1024) return null
        val frames = packed[0].toInt()
        if (frames <= 0) return null
        return ConsolidatePadResult(
            frames = frames,
            peaks64 = packed.copyOfRange(1, 1 + 64),
            peaks256 = packed.copyOfRange(1 + 64, 1 + 64 + 256),
            peaks1024 = packed.copyOfRange(1 + 64 + 256, 1 + 64 + 256 + 1024)
        )
    }

    fun startMasterRecording(tempRawPath: String, recordMasterBus: Boolean): Boolean =
        if (isLoaded) nativeStartMasterRecording(tempRawPath, recordMasterBus) else false

    fun stopMasterRecordingAndExport(
        outFilePath: String,
        format: Int,
        targetSampleRate: Int = 48000,
        normalize: Boolean = true
    ): Boolean = if (isLoaded) {
        nativeStopMasterRecordingAndExport(outFilePath, format, targetSampleRate, normalize)
    } else false

    fun cancelMasterRecording() {
        if (isLoaded) nativeCancelMasterRecording()
    }

    fun isMasterRecording(): Boolean = if (isLoaded) nativeIsMasterRecording() else false
    fun getMasterRecordedFrames(): Long = if (isLoaded) nativeGetMasterRecordedFrames() else 0L

    /** Biases the calling background worker thread (e.g. Smart BPM / decoding) to efficiency cores. */
    fun pinCurrentThreadToEfficiencyCores(): Boolean =
        if (isLoaded) nativePinBackgroundThreadToEfficiencyCores() else false

    fun isAudioThreadPinnedToBigCores(): Boolean =
        if (isLoaded) nativeIsAudioThreadPinnedToBigCores() else false

    fun getCpuTopologySummary(): String =
        if (isLoaded) nativeGetCpuTopologySummary() else "CPU topology: JVM/test mode"
    fun setActivePatternIndex(idx: Int) {
        if (isLoaded) nativeSetActivePatternIndex(idx)
    }

    fun setTimelineAutomationClips(
        targetTypes: IntArray,
        targetIds: IntArray,
        targetSubIds: IntArray,
        targetParamIds: IntArray,
        startBeats: FloatArray,
        lengthBeats: FloatArray,
        minVals: FloatArray,
        maxVals: FloatArray,
        mutes: IntArray,
        pointCounts: IntArray,
        flatPointBeats: FloatArray,
        flatPointValues: FloatArray,
        patternIndices: IntArray = IntArray(targetTypes.size) { -1 }
    ) {
        if (isLoaded) {
            nativeSetTimelineAutomationClips(
                targetTypes, targetIds, targetSubIds, targetParamIds,
                startBeats, lengthBeats, minVals, maxVals,
                mutes, pointCounts, flatPointBeats, flatPointValues,
                patternIndices
            )
        }
    }

    fun setMixerSlotPlugin(ch: Int, slot: Int, pluginType: Int): Boolean =
        if (isLoaded) nativeSetMixerSlotPlugin(ch, slot, pluginType) else false
    fun getMixerSlotPlugin(ch: Int, slot: Int): Int =
        if (isLoaded) nativeGetMixerSlotPlugin(ch, slot) else 0
    fun setMixerSlotBypass(ch: Int, slot: Int, bypassed: Boolean): Boolean =
        if (isLoaded) nativeSetMixerSlotBypass(ch, slot, bypassed) else false
    fun getMixerSlotBypass(ch: Int, slot: Int): Boolean =
        if (isLoaded) nativeGetMixerSlotBypass(ch, slot) else false
    fun setMixerSlotParam(ch: Int, slot: Int, paramIdx: Int, normValue: Float): Boolean =
        if (isLoaded) nativeSetMixerSlotParam(ch, slot, paramIdx, normValue) else false
    fun getMixerSlotParam(ch: Int, slot: Int, paramIdx: Int): Float =
        if (isLoaded) nativeGetMixerSlotParam(ch, slot, paramIdx) else 0.5f
    fun getMixerSlotMeters(ch: Int, slot: Int): FloatArray =
        if (isLoaded) (nativeGetMixerSlotMeters(ch, slot) ?: FloatArray(5)) else FloatArray(5)
    fun setMixerEqMonitorSlot(ch: Int, slot: Int) {
        if (isLoaded) nativeSetMixerEqMonitorSlot(ch, slot)
    }
    fun readMixerEqTelemetry(out138: FloatArray): Boolean =
        if (isLoaded && out138.size >= 138) nativeReadMixerEqTelemetry(out138) else false
    fun getOttMeters(ch: Int, slot: Int): FloatArray =
        if (isLoaded) (nativeGetOttMeters(ch, slot) ?: FloatArray(9)) else FloatArray(9)
    fun getSidechainMeters(ch: Int, slot: Int): FloatArray =
        if (isLoaded) (nativeGetSidechainMeters(ch, slot) ?: FloatArray(10)) else FloatArray(10)

    fun stopAll(): Boolean {
        return if (isLoaded) nativeStopAll() else false
    }

    fun getLatencyMillis(): Float = if (isLoaded) nativeGetLatencyMillis() else 0.0f
    fun getXRunCount(): Int = if (isLoaded) nativeGetXRunCount() else 0
    fun getCpuLoad(): Float = if (isLoaded) nativeGetCpuLoad() else 0.0f
    fun getPeakLevel(): Float = if (isLoaded) nativeGetPeakLevel() else 0.0f
    fun isRunning(): Boolean = if (isLoaded) nativeIsRunning() else false
    fun getBufferSize(): Int = if (isLoaded) nativeGetBufferSize() else 0
    fun getSampleRate(): Int = if (isLoaded) nativeGetSampleRate() else 48000
    fun getActiveVoiceCount(): Int = if (isLoaded) nativeGetActiveVoiceCount() else 0
    fun getPadMode(padIndex: Int): PadMode = if (isLoaded) PadMode.fromId(nativeGetPadMode(padIndex)) else PadMode.ONE_SHOT
    fun getPadPitch(padIndex: Int): Float = if (isLoaded) nativeGetPadPitch(padIndex) else 0.0f
    fun getPadGain(padIndex: Int): Float = if (isLoaded) nativeGetPadGain(padIndex) else 0.9f
    fun getPadPan(padIndex: Int): Float = if (isLoaded) nativeGetPadPan(padIndex) else 0.0f
    fun getPadChoke(padIndex: Int): Int = if (isLoaded) nativeGetPadChoke(padIndex) else -1
    fun getPadStartFrame(padIndex: Int): Int = if (isLoaded) nativeGetPadStartFrame(padIndex) else 0
    fun getPadEndFrame(padIndex: Int): Int = if (isLoaded) nativeGetPadEndFrame(padIndex) else 0
    fun getPadSampleRate(padIndex: Int): Int = if (isLoaded) nativeGetPadSampleRate(padIndex) else 48000
    fun getPadPlayhead(padIndex: Int): Float = if (isLoaded) nativeGetPadPlayhead(padIndex) else -1.0f
    fun setPadBounds(padIndex: Int, startFrame: Int, endFrame: Int): Boolean =
        if (isLoaded) nativeSetPadBounds(padIndex, startFrame, endFrame) else false
    fun findZeroCrossing(padIndex: Int, targetFrame: Int, searchRadius: Int = 400): Int =
        if (isLoaded) nativeFindZeroCrossing(padIndex, targetFrame, searchRadius) else targetFrame
    fun getWaveformPeaks(padIndex: Int, numPoints: Int = 2000): FloatArray? =
        if (isLoaded) nativeGetWaveformPeaks(padIndex, numPoints) else null
    fun getWaveformDetail(padIndex: Int, numPoints: Int = 1024): FloatArray? =
        if (isLoaded) nativeGetWaveformDetail(padIndex, numPoints) else null
    fun normalizeSample(padIndex: Int): Boolean = if (isLoaded) nativeNormalizeSample(padIndex) else false
    fun reverseSample(padIndex: Int): Boolean = if (isLoaded) nativeReverseSample(padIndex) else false
    fun fadeSample(padIndex: Int, isFadeIn: Boolean, fadeFrames: Int = 2400): Boolean =
        if (isLoaded) nativeFadeSample(padIndex, isFadeIn, fadeFrames) else false
    fun savePadToWav(padIndex: Int, filePath: String): Boolean =
        if (isLoaded) nativeSavePadToWav(padIndex, filePath) else false

    // Sequencer & Live Record Controls
    fun setPlaying(play: Boolean): Boolean = if (isLoaded) nativeSetPlaying(play) else false
    fun isPlaying(): Boolean = if (isLoaded) nativeIsPlaying() else false
    const val REC_QUANT_FREE = 0
    const val REC_QUANT_1_16 = 1
    const val REC_QUANT_1_32 = 2
    const val REC_QUANT_1_8 = 3
    const val REC_QUANT_1_4 = 4
    const val REC_QUANT_1_2 = 5
    const val REC_QUANT_BAR = 6
    fun setRecording(rec: Boolean): Boolean = if (isLoaded) nativeSetRecording(rec) else false
    fun isRecording(): Boolean = if (isLoaded) nativeIsRecording() else false
    fun setRecQuantizeMode(mode: Int) { if (isLoaded) nativeSetRecQuantizeMode(mode.coerceIn(0, 6)) }
    fun getRecQuantizeMode(): Int = if (isLoaded) nativeGetRecQuantizeMode() else REC_QUANT_1_16
    fun getActivePadPlaybackMask(): Long = if (isLoaded) nativeGetActivePadPlaybackMask() else 0L
    fun setBpm(bpm: Float): Boolean = if (isLoaded) nativeSetBpm(bpm) else false
    fun getBpm(): Float = if (isLoaded) nativeGetBpm() else 120.0f
    fun setSwing(swing: Float): Boolean = if (isLoaded) nativeSetSwing(swing) else false
    fun getSwing(): Float = if (isLoaded) nativeGetSwing() else 0.0f
    fun setPatternLength(length: Int): Boolean = if (isLoaded) nativeSetPatternLength(length) else false
    fun getPatternLength(): Int = if (isLoaded) nativeGetPatternLength() else 16
    fun getCurrentStep(): Int = if (isLoaded) nativeGetCurrentStep() else 0
    fun setMetronome(enable: Boolean) { if (isLoaded) nativeSetMetronome(enable) }
    fun isMetronomeEnabled(): Boolean = if (isLoaded) nativeIsMetronomeEnabled() else false
    fun setStep(pad: Int, step: Int, active: Boolean, velocity: Float = 1.0f): Boolean =
        if (isLoaded) nativeSetStep(pad, step, active, velocity) else false
    fun setStepExtended(
        pad: Int,
        tick: Int,
        active: Boolean,
        velocity: Float = 1.0f,
        shift: Float = 0.0f,
        durationTicks: Int = 2
    ): Boolean = if (isLoaded) nativeSetStepExtended(pad, tick, active, velocity, shift, durationTicks) else false
    fun setStepShift(pad: Int, tick: Int, shift: Float): Boolean =
        if (isLoaded) nativeSetStepShift(pad, tick, shift) else false
    fun getStepActive(pad: Int, step: Int): Boolean = if (isLoaded) nativeGetStepActive(pad, step) else false
    fun getStepVelocity(pad: Int, step: Int): Float = if (isLoaded) nativeGetStepVelocity(pad, step) else 1.0f
    fun getStepShift(pad: Int, tick: Int): Float = if (isLoaded) nativeGetStepShift(pad, tick) else 0.0f
    fun getStepDurationTicks(pad: Int, tick: Int): Int = if (isLoaded) nativeGetStepDurationTicks(pad, tick) else 2
    fun getPlayheadStepFloat(): Float = if (isLoaded) nativeGetPlayheadStepFloat() else 0.0f
    fun applyPatternSnapshot(
        lengthSteps: Int,
        pads: IntArray,
        ticks: IntArray,
        velocities: FloatArray,
        shifts: FloatArray,
        durationTicks: IntArray,
        pitchOffsets: FloatArray = FloatArray(pads.size)
    ): Boolean = if (isLoaded) {
        nativeApplyPatternSnapshot(lengthSteps, pads, ticks, velocities, shifts, durationTicks, pitchOffsets)
    } else false
    fun exportActiveNotesFlat(): FloatArray =
        if (isLoaded) (nativeExportActiveNotesFlat() ?: FloatArray(0)) else FloatArray(0)
    fun clearPattern(): Boolean = if (isLoaded) nativeClearPattern() else false
    fun clearPadPattern(pad: Int): Boolean = if (isLoaded) nativeClearPadPattern(pad) else false
    fun loadPresetPattern(presetId: Int): Boolean = if (isLoaded) nativeLoadPresetPattern(presetId) else false
    fun getPatternVersion(): Int = if (isLoaded) nativeGetPatternVersion() else 0

    // Pattern Snapshot JSON Export / Import (Pure Kotlin, preserves shift, duration, pitchOffset)
    fun exportPatternJson(): String {
        val root = org.json.JSONObject()
        root.put("version", 2)
        root.put("bpm", getBpm().toDouble())
        root.put("swing", getSwing().toDouble())
        val length = getPatternLength()
        root.put("patternLength", length)

        val flat = exportActiveNotesFlat()
        val tracksArray = org.json.JSONArray()
        for (pad in 0 until NUM_PADS) {
            val padObj = org.json.JSONObject()
            padObj.put("padIndex", pad)
            val stepsArray = org.json.JSONArray()
            var idx = 0
            while (idx + 5 < flat.size) {
                if (flat[idx].toInt() == pad) {
                    val tick = flat[idx + 1].toInt()
                    val vel = flat[idx + 2]
                    val sh = flat[idx + 3]
                    val dur = flat[idx + 4].toInt()
                    val pitch = flat[idx + 5].toInt()
                    val stepObj = org.json.JSONObject()
                    stepObj.put("step", tick / 2)
                    stepObj.put("tick", tick)
                    stepObj.put("velocity", vel.toDouble())
                    stepObj.put("shift", sh.toDouble())
                    stepObj.put("durationTicks", dur)
                    if (pitch != 0) stepObj.put("pitchOffset", pitch)
                    stepsArray.put(stepObj)
                }
                idx += 6
            }
            if (stepsArray.length() > 0) {
                padObj.put("steps", stepsArray)
                tracksArray.put(padObj)
            }
        }
        root.put("tracks", tracksArray)
        return root.toString(2)
    }

    fun importPatternJson(jsonStr: String): Boolean {
        return try {
            val root = org.json.JSONObject(jsonStr)
            val bpm = root.optDouble("bpm", 120.0).toFloat()
            val swing = root.optDouble("swing", 0.0).toFloat()
            val length = root.optInt("patternLength", 16).coerceIn(8, MAX_STEPS)

            setBpm(bpm)
            setSwing(swing)
            setPatternLength(length)
            clearPattern()

            val tracksArray = root.optJSONArray("tracks") ?: return true
            val padsList = mutableListOf<Int>()
            val ticksList = mutableListOf<Int>()
            val velsList = mutableListOf<Float>()
            val shiftsList = mutableListOf<Float>()
            val dursList = mutableListOf<Int>()
            val pitchesList = mutableListOf<Float>()

            for (t in 0 until tracksArray.length()) {
                val padObj = tracksArray.getJSONObject(t)
                val padIndex = padObj.getInt("padIndex").coerceIn(0, NUM_PADS - 1)
                val stepsArray = padObj.optJSONArray("steps") ?: continue
                for (s in 0 until stepsArray.length()) {
                    val stepObj = stepsArray.getJSONObject(s)
                    val tick = if (stepObj.has("tick")) stepObj.getInt("tick") else stepObj.getInt("step") * 2
                    val vel = stepObj.optDouble("velocity", 1.0).toFloat()
                    val sh = stepObj.optDouble("shift", 0.0).toFloat()
                    val dur = stepObj.optInt("durationTicks", 2)
                    val pitch = stepObj.optDouble("pitchOffset", 0.0).toFloat()
                    padsList.add(padIndex)
                    ticksList.add(tick.coerceIn(0, MAX_TICKS - 1))
                    velsList.add(vel.coerceIn(0.05f, 1.0f))
                    shiftsList.add(sh.coerceIn(-0.50f, 0.75f))
                    dursList.add(dur.coerceIn(1, MAX_TICKS))
                    pitchesList.add(pitch)
                }
            }
            applyPatternSnapshot(
                lengthSteps = length,
                pads = padsList.toIntArray(),
                ticks = ticksList.toIntArray(),
                velocities = velsList.toFloatArray(),
                shifts = shiftsList.toFloatArray(),
                durationTicks = dursList.toIntArray(),
                pitchOffsets = pitchesList.toFloatArray()
            )
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to import pattern JSON", e)
            false
        }
    }

    // =========================================================================
    // SYNFONEX 3-Oscillator Wavetable Synth Plugin API
    // =========================================================================
    const val SX_OSC1_MORPH = 0
    const val SX_OSC1_PITCH = 1
    const val SX_OSC1_LEVEL = 2
    const val SX_OSC1_ACTIVE = 3
    const val SX_OSC2_MORPH = 4
    const val SX_OSC2_PITCH = 5
    const val SX_OSC2_LEVEL = 6
    const val SX_OSC2_ACTIVE = 7
    const val SX_OSC3_MORPH = 8
    const val SX_OSC3_PITCH = 9
    const val SX_OSC3_LEVEL = 10
    const val SX_OSC3_ACTIVE = 11
    const val SX_FILTER_CUTOFF = 12
    const val SX_FILTER_RES = 13
    const val SX_DRIVE = 14
    const val SX_XYZ_X = 15
    const val SX_XYZ_Y = 16
    const val SX_XYZ_Z = 17
    const val SX_ATTACK_MS = 18
    const val SX_DECAY_MS = 19
    const val SX_SUSTAIN = 20
    const val SX_RELEASE_MS = 21

    const val SX_SCOPE_PATTERN = 0
    const val SX_SCOPE_TIMELINE = 1

    val SYNFONEX_PRESET_NAMES = listOf(
        "INIT", "PADS", "808", "CHILLWAVE", "PLUCK", "LEAD", "BASS", "KEYS"
    )

    private external fun nativeSetSynfonexEnabled(padIndex: Int, enabled: Boolean)
    private external fun nativeIsSynfonexEnabled(padIndex: Int): Boolean
    private external fun nativeSetSynfonexParam(padIndex: Int, paramId: Int, value: Float)
    private external fun nativeGetSynfonexParam(padIndex: Int, paramId: Int): Float
    private external fun nativeLoadSynfonexPreset(padIndex: Int, presetId: Int)
    private external fun nativePushSynfonexAutoEvent(padIndex: Int, paramId: Int, tickPos: Double, value: Float, scope: Int): Boolean

    fun setSynfonexEnabled(padIndex: Int, enabled: Boolean) {
        if (!isAvailable) return
        nativeSetSynfonexEnabled(padIndex, enabled)
    }

    fun isSynfonexEnabled(padIndex: Int): Boolean =
        if (isAvailable) nativeIsSynfonexEnabled(padIndex) else false

    fun setSynfonexParam(padIndex: Int, paramId: Int, value: Float) {
        if (!isAvailable) return
        nativeSetSynfonexParam(padIndex, paramId, value)
    }

    fun getSynfonexParam(padIndex: Int, paramId: Int): Float =
        if (isAvailable) nativeGetSynfonexParam(padIndex, paramId) else 0f

    fun loadSynfonexPreset(padIndex: Int, presetId: Int) {
        if (!isAvailable) return
        nativeLoadSynfonexPreset(padIndex, presetId)
    }

    fun pushSynfonexAutoEvent(padIndex: Int, paramId: Int, tickPos: Double, value: Float, scope: Int): Boolean =
        if (isAvailable) nativePushSynfonexAutoEvent(padIndex, paramId, tickPos, value, scope) else false

    fun getWaveformSamplesRange(padIndex: Int, startFrame: Int, frameCount: Int, outCount: Int): FloatArray? =
        if (isLoaded) nativeGetWaveformSamplesRange(padIndex, startFrame, frameCount, outCount) else null

    // =========================================================================
    // Per-Pad Mini Sidechain (Duck + Mask + Adaptive Gullfoss EQ)
    // =========================================================================
    private external fun nativeSetPadSidechainSource(targetPad: Int, sourcePad: Int, enabled: Boolean)
    private external fun nativeGetPadSidechainMask(targetPad: Int): Long
    private external fun nativeSetPadSidechainParams(targetPad: Int, duckAmt: Float, releaseMs: Float, maskAmt: Float, adaptAmt: Float)
    private external fun nativeGetPadSidechainParams(targetPad: Int): FloatArray?
    private external fun nativeGetPadSidechainGr(targetPad: Int): Float

    fun setPadSidechainSource(targetPad: Int, sourcePad: Int, enabled: Boolean) {
        if (!isAvailable) return
        nativeSetPadSidechainSource(targetPad, sourcePad, enabled)
    }

    fun getPadSidechainMask(targetPad: Int): Long =
        if (isAvailable) nativeGetPadSidechainMask(targetPad) else 0L

    fun setPadSidechainParams(targetPad: Int, duckAmt: Float, releaseMs: Float, maskAmt: Float, adaptAmt: Float) {
        if (!isAvailable) return
        nativeSetPadSidechainParams(targetPad, duckAmt, releaseMs, maskAmt, adaptAmt)
    }

    fun getPadSidechainParams(targetPad: Int): FloatArray =
        if (isAvailable) nativeGetPadSidechainParams(targetPad) ?: floatArrayOf(0f, 120f, 0f, 0f, 0f)
        else floatArrayOf(0f, 120f, 0f, 0f, 0f)

    fun getPadSidechainGr(targetPad: Int): Float =
        if (isAvailable) nativeGetPadSidechainGr(targetPad) else 0f

    fun getPadSidechainTelemetry(targetPad: Int, out3: FloatArray): Boolean {
        if (out3.size < 3) return false
        if (!isAvailable) {
            out3[0] = 0f; out3[1] = 0f; out3[2] = 0f
            return false
        }
        return nativeGetPadSidechainTelemetry(targetPad, out3)
    }

    fun readLiveScopeStereo(outL: FloatArray, outR: FloatArray): Boolean {
        if (!isAvailable || outL.isEmpty() || outR.isEmpty()) return false
        return nativeReadLiveScopeStereo(outL, outR)
    }

    // =========================================================================
    // In-App Recorder Master PCM Tap & Unified Rust Bridge (ABI v3)
    // =========================================================================
    private external fun nativeStartInAppRecAudioTap(): Boolean
    private external fun nativeStopInAppRecAudioTap()
    private external fun nativeDrainInAppRecAudio(outInterleaved: FloatArray, maxFloats: Int): Int
    private external fun nativeGetInAppRecAudioDropped(): Long
    private external fun nativeGetInAppRecAudioSampleRate(): Int
    private external fun nativeGetRustBridgeInfo(): String
    private external fun nativeGetRustAbiVersion(): Int
    private external fun nativeIsRustCoreLinked(): Boolean
    private external fun nativeSetRustRecorderConfig(
        fps: Int, codec: Int, width: Int, height: Int,
        bitrateMbps: Int, ringMb: Int, sampleRateHz: Int, appOnly: Boolean
    )
    private external fun nativeUpdateRustRecorderTelemetry(stats9: LongArray)
    private external fun nativeGetRustRecorderStats(): LongArray?

    fun startInAppRecAudioTap(): Boolean =
        if (isAvailable) nativeStartInAppRecAudioTap() else false

    fun stopInAppRecAudioTap() {
        if (isAvailable) nativeStopInAppRecAudioTap()
    }

    fun drainInAppRecAudio(outInterleaved: FloatArray, maxFloats: Int = outInterleaved.size): Int =
        if (isAvailable && outInterleaved.isNotEmpty() && maxFloats > 0) {
            nativeDrainInAppRecAudio(outInterleaved, maxFloats.coerceAtMost(outInterleaved.size))
        } else 0

    fun getInAppRecAudioDropped(): Long =
        if (isAvailable) nativeGetInAppRecAudioDropped() else 0L

    fun getInAppRecAudioSampleRate(): Int =
        if (isAvailable) nativeGetInAppRecAudioSampleRate() else 48000

    fun getRustBridgeInfo(): String =
        if (isAvailable) nativeGetRustBridgeInfo() else "JVM_TEST|ABI=3|COMPAT=1|CRATES=zampler-ffi(unlinked)"

    fun getRustAbiVersion(): Int =
        if (isAvailable) nativeGetRustAbiVersion() else 3

    fun isRustCoreLinked(): Boolean =
        if (isAvailable) nativeIsRustCoreLinked() else false

    fun setRustRecorderConfig(
        fps: Int, codec: Int, width: Int, height: Int,
        bitrateMbps: Int, ringMb: Int, sampleRateHz: Int, appOnly: Boolean
    ) {
        if (isAvailable) {
            nativeSetRustRecorderConfig(fps, codec, width, height, bitrateMbps, ringMb, sampleRateHz, appOnly)
        }
    }

    fun updateRustRecorderTelemetry(stats9: LongArray) {
        if (isAvailable && stats9.size >= 9) {
            nativeUpdateRustRecorderTelemetry(stats9)
        }
    }

    fun getRustRecorderStats(): LongArray =
        if (isAvailable) (nativeGetRustRecorderStats() ?: LongArray(9)) else LongArray(9)
}
