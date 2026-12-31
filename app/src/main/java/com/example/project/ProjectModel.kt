package com.example.project

import com.example.PadMode

data class ProjectMetadata(
    val version: Int = 1,
    val name: String = "Untitled Project",
    val updatedAt: Long = System.currentTimeMillis(),
    val bpm: Float = 120.0f,
    val swing: Float = 0.0f,
    val patternLength: Int = 16,
    val masterVolume: Float = 0.95f
)

data class PadEqConfig(
    val enabled: Boolean = true,
    val lowFreq: Float = 100f,
    val lowGainDb: Float = 0f,
    val midFreq: Float = 1000f,
    val midGainDb: Float = 0f,
    val midQ: Float = 1.4f,
    val highFreq: Float = 6500f,
    val highGainDb: Float = 0f,
    val lowDynamic: Boolean = false,
    val lowDynThresholdDb: Float = -18f,
    val lowDynRangeDb: Float = -6f,
    val lowMask: Boolean = false,
    val lowMaskSens: Float = 0.45f,
    val midDynamic: Boolean = false,
    val midDynThresholdDb: Float = -18f,
    val midDynRangeDb: Float = -6f,
    val midMask: Boolean = false,
    val midMaskSens: Float = 0.45f,
    val highDynamic: Boolean = false,
    val highDynThresholdDb: Float = -18f,
    val highDynRangeDb: Float = -6f,
    val highMask: Boolean = false,
    val highMaskSens: Float = 0.45f
)

data class PadProjectConfig(
    val padIndex: Int,
    val name: String,
    val isLoaded: Boolean = false,
    val isBuiltin: Boolean = false,
    val sampleFileName: String = "",
    val mode: PadMode = PadMode.ONE_SHOT,
    val pitchSemitones: Float = 0.0f,
    val gain: Float = 0.9f,
    val pan: Float = 0.0f,
    val attackMs: Float = 2.0f,
    val releaseMs: Float = 50.0f,
    val chokeGroup: Int = -1,
    val startFrame: Int = 0,
    val endFrame: Int = 0,
    val durationSec: Float = 0.0f,
    val mixerChannel: Int = -1, // -1 = MAIN, 0..9 = CH 1..CH 10
    val stretchEnabled: Boolean = false,
    val stretchBeats: Float = 16.0f,
    val midiKeyboardMode: Boolean = false,
    val rootNote: String = "C",
    val scale: String = "PENTATONIC_MINOR",
    val eq: PadEqConfig = PadEqConfig(),
    val isSynfonex: Boolean = false,
    val synfonexPresetId: Int = 0,
    val waveformPeaks: List<Float> = emptyList()
)

data class MixerSlotConfig(
    val slotIndex: Int,
    val pluginType: Int = 0,
    val bypassed: Boolean = false,
    val params: List<Float> = listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
)

data class MixerChannelConfig(
    val channelIndex: Int,
    val volume: Float = 0.85f,
    val pan: Float = 0.0f,
    val mute: Boolean = false,
    val solo: Boolean = false,
    val slots: List<MixerSlotConfig> = emptyList(),
    val panY: Float = 0.0f,
    val panZ: Float = 0.0f
)

data class FxPreset(
    val name: String,
    val category: String = "USER",
    val description: String = "",
    val params: Map<String, Float> = emptyMap()
)

data class SequenceNote(
    val padIndex: Int,
    val tick: Int,              // 0..255 (32nd-note grid: step16 * 2, up to 8 bars)
    val velocity: Float = 0.95f,
    val shift: Float = 0.0f,    // -0.50f (50% early) .. +0.75f (+70% FL-style late)
    val durationTicks: Int = 2, // 1..256 ticks (default 2 = one 16th step)
    val pitchOffset: Int = 0,   // -24..+24 semitones for melodic Piano Roll playback
    val isSlide: Boolean = false // FL Studio-style glide/slide note flag
)

data class PatternSlotConfig(
    val index: Int,
    val lengthSteps: Int = 16,  // 8 (1/2 BAR), 16 (1 BAR), 32 (2 BARS), 64 (4 BARS), 128 (8 BARS)
    val notes: List<SequenceNote> = emptyList()
)

data class TimelineTrackConfig(
    val trackIndex: Int,
    val name: String = "TRACK",
    val fileName: String = "",
    val detectedBpm: Float = 120.0f,
    val bpmConfidence: Float = 0.0f,
    val sourceBpm: Float = 120.0f,
    val startBeat: Float = 0.0f,
    val gain: Float = 0.90f,
    val mute: Boolean = false,
    val stretchEnabled: Boolean = true,
    val isLoaded: Boolean = false,
    val durationSec: Float = 0.0f,
    val laneIndex: Int = trackIndex,
    val trimStartNorm: Float = 0.0f,
    val trimEndNorm: Float = 1.0f,
    val lengthBeats: Float = 0.0f,
    val loopClip: Boolean = false,
    val pitchSemitones: Float = 0.0f,
    val pan: Float = 0.0f,
    val solo: Boolean = false,
    val unrouted: Boolean = false,
    val bypassMasterFx: Boolean = false,
    val waveformPeaks: List<Float> = emptyList(),
    // FL Studio Native Sampler Editor fields
    val stretchMode: String = "Resample",
    val stretchMul: Float = 1.0f,
    val startOffsetNorm: Float = 0.0f,
    val inFadeNorm: Float = 0.0f,
    val outFadeNorm: Float = 0.0f,
    val crossfadeNorm: Float = 0.0f,
    val trimEdgeNorm: Float = 0.0f,
    val reverse: Boolean = false,
    val normalize: Boolean = false,
    val removeDcOffset: Boolean = false,
    val reversePolarity: Boolean = false,
    val fadeStereo: Boolean = false,
    val swapStereo: Boolean = false,
    val pitchRangeSemitones: Int = 2,
    val mixerTrack: Int = 0,
    val sampleId: String = ""
)

data class TimelineLaneConfig(
    val laneIndex: Int,
    val name: String = "Track ${laneIndex + 1}",
    val mute: Boolean = false,
    val solo: Boolean = false,
    val colorIndex: Int = laneIndex % 8
)

data class TimelinePatternClip(
    val clipId: String,
    val laneIndex: Int = 0,
    val patternIndex: Int = 0,
    val startBeat: Float = 0.0f,
    val lengthBeats: Float = 4.0f,
    val mute: Boolean = false,
    val customName: String = ""
)

enum class AutomationTargetType(val nativeId: Int, val shortLabel: String) {
    GLOBAL_PARAM(0, "FX"),
    PAD_GAIN(1, "PAD VOL"),
    PAD_PITCH(2, "PAD PIT"),
    PAD_PAN(3, "PAD PAN"),
    MIXER_CH_VOL(4, "CH VOL"),
    MIXER_CH_PAN(5, "CH PAN"),
    MIXER_SLOT_PARAM(6, "VST"),
    TIMELINE_TRACK_GAIN(7, "TRK VOL"),
    TIMELINE_TRACK_PITCH(8, "TRK PIT"),
    TIMELINE_TRACK_PAN(9, "TRK PAN"),
    SYNFONEX_PARAM(10, "SX");

    companion object {
        fun fromNativeId(id: Int): AutomationTargetType =
            entries.firstOrNull { it.nativeId == id } ?: GLOBAL_PARAM
    }
}

data class AutomationPoint(
    val beatOffset: Float,
    val valueNorm: Float
)

data class TimelineAutomationClip(
    val clipId: String,
    val name: String,
    val laneIndex: Int = 0,
    val startBeat: Float = 0.0f,
    val lengthBeats: Float = 4.0f,
    val targetType: AutomationTargetType = AutomationTargetType.GLOBAL_PARAM,
    val targetId: Int = 0,
    val targetSubId: Int = 0,
    val targetParamId: Int = 0,
    val minValue: Float = 0.0f,
    val maxValue: Float = 1.0f,
    val points: List<AutomationPoint> = listOf(
        AutomationPoint(0.0f, 0.5f),
        AutomationPoint(4.0f, 0.5f)
    ),
    val mute: Boolean = false,
    val colorHex: Long = 0xFFFFB300,
    /** null = Global Timeline Auto Clip; 0..23 = Pattern-Exclusive Auto Clip linked to that Pattern. */
    val patternIndex: Int? = null
)

fun defaultTimelineLanes(): List<TimelineLaneConfig> =
    (0 until 8).map { TimelineLaneConfig(laneIndex = it, name = "Track ${it + 1}", colorIndex = it % 8) }

data class ProjectData(
    val metadata: ProjectMetadata,
    val pads: List<PadProjectConfig>,
    val fxParams: Map<Int, Float>,
    val patterns: Map<Int, List<Pair<Int, Float>>>, // padIndex -> list of (stepIndex, velocity)
    val mixerChannels: List<MixerChannelConfig> = emptyList(),
    val patternBank: List<PatternSlotConfig> = emptyList(),
    val activePatternIndex: Int = 0,
    val timelineTracks: List<TimelineTrackConfig> = emptyList(),
    val timelineLanes: List<TimelineLaneConfig> = emptyList(),
    val timelinePatternClips: List<TimelinePatternClip> = emptyList(),
    val timelineAutomationClips: List<TimelineAutomationClip> = emptyList()
)
