package com.example.audio

import com.example.NativeEngine
import com.example.project.AutomationPoint
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.ui.components.AutomationTargetSpec
import com.example.ui.components.PatternBankUtils
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

enum class ConsolidationMode {
    RAW,
    WITH_FX,
    WITH_MASTER_FX
}

data class PatternRenderOptions(
    val includeInserts: Boolean,
    val includeSends: Boolean,
    val includeMasterFx: Boolean = false
)

sealed interface RenderDestination {
    data object ExternalExport : RenderDestination
    data class Pad(val padIndex: Int) : RenderDestination
}

sealed interface DropTarget {
    data class PatternSlot(val index: Int) : DropTarget
    data class Pad(val padIndex: Int) : DropTarget
}

data class PatternConsolidatePrompt(
    val sourceSlotIndex: Int,
    val targetPadIndex: Int
)

data class PatternDropPrompt(
    val sourceSlotIndex: Int,
    val targetSlotIndex: Int
)

data class RecordSongFinishPrompt(
    val filePath: String,
    val fileName: String
)

enum class MasterConsolidateTarget(val label: String) {
    NONE("OFF"),
    TIMELINE("TIMELINE"),
    PADS("PADS")
}

data class MasterRecorderConfig(
    val recordMasterBus: Boolean = true,
    val recordPadTriggers: Boolean = true,
    val recordMidiEvents: Boolean = true,
    val recordAutomationLanes: Boolean = true,
    val autoQuantizeEvents: Boolean = true,
    val countIn3s: Boolean = false,
    val consolidateTarget: MasterConsolidateTarget = MasterConsolidateTarget.NONE
)

enum class MasterExportFormat(
    val label: String,
    val nativeFmt: Int,
    val ext: String,
    val mimeType: String
) {
    WAV_16("WAV 16", NativeEngine.RENDER_FMT_WAV16, "wav", "audio/wav"),
    WAV_24("WAV 24", NativeEngine.RENDER_FMT_WAV24, "wav", "audio/wav"),
    WAV_32F("WAV 32f", NativeEngine.RENDER_FMT_WAV32F, "wav", "audio/wav"),
    MP3_320("MP3 320", NativeEngine.RENDER_FMT_MP3_320, "mp3", "audio/mpeg"),
    MP3_192("MP3 192", NativeEngine.RENDER_FMT_MP3_192, "mp3", "audio/mpeg"),
    MP3_128("MP3 128", NativeEngine.RENDER_FMT_MP3_128, "mp3", "audio/mpeg")
}

data class CapturedPadEvent(
    val padIndex: Int,
    val velocity: Float,
    val pitchOffset: Float,
    val beatPos: Float,
    val isMidiEvent: Boolean
)

data class CapturedAutomationEvent(
    val spec: AutomationTargetSpec,
    val beatPos: Float,
    val valueNorm: Float
)

data class MasterEventLog(
    val noteEvents: List<CapturedPadEvent>,
    val automationEvents: List<CapturedAutomationEvent>,
    val durationBeats: Float
)

class MasterPerformanceCaptureSession {
    private val lock = Any()
    @Volatile
    var isRecording: Boolean = false
        private set
    @Volatile
    var config: MasterRecorderConfig = MasterRecorderConfig()
        private set
    @Volatile
    var liveVersion: Int = 0
        private set
    @Volatile
    var recordingStartBeat: Float = 0f
        private set
    private var startTimeNs: Long = 0L
    private var bpm: Float = 120f
    private var beatSupplier: (() -> Float)? = null
    // Pre-allocated primitive decimation table (zero Long/Float boxing during 120 Hz knob drags)
    private val autoCacheUsed = BooleanArray(AUTO_CACHE_CAP)
    private val autoCacheKeys = LongArray(AUTO_CACHE_CAP)
    private val autoCacheBeats = FloatArray(AUTO_CACHE_CAP)
    private val autoCacheVals = FloatArray(AUTO_CACHE_CAP)
    private var autoCacheCursor: Int = 0
    private val noteEvents = mutableListOf<CapturedPadEvent>()
    private val automationEvents = mutableListOf<CapturedAutomationEvent>()

    private fun clearAutoCacheLocked() {
        autoCacheUsed.fill(false)
        autoCacheCursor = 0
    }

    private fun findAutoCacheSlotLocked(key: Long): Int {
        for (i in 0 until AUTO_CACHE_CAP) {
            if (autoCacheUsed[i] && autoCacheKeys[i] == key) return i
        }
        return -1
    }

    private fun putAutoCacheLocked(slot: Int, key: Long, beat: Float, norm: Float) {
        val target = if (slot >= 0) slot else {
            var freeIdx = -1
            for (i in 0 until AUTO_CACHE_CAP) {
                if (!autoCacheUsed[i]) {
                    freeIdx = i
                    break
                }
            }
            if (freeIdx >= 0) freeIdx else {
                val evict = autoCacheCursor
                autoCacheCursor = (autoCacheCursor + 1) % AUTO_CACHE_CAP
                evict
            }
        }
        autoCacheUsed[target] = true
        autoCacheKeys[target] = key
        autoCacheBeats[target] = beat
        autoCacheVals[target] = norm
    }

    fun start(
        cfg: MasterRecorderConfig,
        projectBpm: Float,
        startBeat: Float = 0f,
        playheadBeatSupplier: (() -> Float)? = null
    ) {
        synchronized(lock) {
            config = cfg
            bpm = projectBpm.coerceIn(40f, 300f)
            startTimeNs = System.nanoTime()
            recordingStartBeat = startBeat.coerceAtLeast(0f)
            beatSupplier = playheadBeatSupplier
            clearAutoCacheLocked()
            noteEvents.clear()
            automationEvents.clear()
            liveVersion++
            isRecording = true
        }
    }

    fun updateBpm(projectBpm: Float) {
        synchronized(lock) {
            bpm = projectBpm.coerceIn(40f, 300f)
        }
    }

    private fun currentBeatLocked(): Float {
        val elapsedSec = ((System.nanoTime() - startTimeNs).coerceAtLeast(0L)) / 1_000_000_000.0
        val wallBeat = recordingStartBeat + (elapsedSec * (bpm / 60.0)).toFloat().coerceAtLeast(0f)
        val supplied = beatSupplier?.invoke()
        // Prefer exact C++ audio playhead when playing/valid; fall back to monotonic wall clock when stopped
        return if (supplied != null && supplied > 0f && supplied.isFinite()) {
            supplied
        } else {
            wallBeat
        }
    }

    private fun specHashKey(spec: AutomationTargetSpec): Long {
        var h = spec.targetType.ordinal.toLong()
        h = h * 31L + (spec.targetId + 17)
        h = h * 31L + (spec.targetSubId + 31)
        h = h * 31L + (spec.targetParamId + 53)
        return h
    }

    fun recordTrigger(
        padIndex: Int,
        velocity: Float,
        pitchOffset: Float,
        isMidiSource: Boolean = pitchOffset != 0f,
        beatOverride: Float? = null
    ) {
        if (!isRecording) return
        val cfg = config
        val allowed = if (isMidiSource) cfg.recordMidiEvents else cfg.recordPadTriggers
        if (!allowed) return
        synchronized(lock) {
            if (!isRecording) return
            val beat = (beatOverride ?: currentBeatLocked()).coerceAtLeast(0f)
            noteEvents.add(
                CapturedPadEvent(
                    padIndex = padIndex.coerceIn(0, NativeEngine.NUM_PADS - 1),
                    velocity = velocity.coerceIn(0.05f, 1.0f),
                    pitchOffset = pitchOffset.coerceIn(-36f, 36f),
                    beatPos = beat,
                    isMidiEvent = isMidiSource
                )
            )
            liveVersion++
        }
    }

    fun recordAutomation(spec: AutomationTargetSpec, beatOverride: Float? = null) {
        if (!isRecording || !config.recordAutomationLanes) return
        synchronized(lock) {
            if (!isRecording) return
            val beat = (beatOverride ?: currentBeatLocked()).coerceAtLeast(0f)
            val norm = spec.currentNormalized().coerceIn(0f, 1f)
            val key = specHashKey(spec)
            val slot = findAutoCacheSlotLocked(key)
            if (slot >= 0 &&
                kotlin.math.abs(beat - autoCacheBeats[slot]) < 0.02f &&
                kotlin.math.abs(norm - autoCacheVals[slot]) < 0.005f
            ) {
                return
            }
            putAutoCacheLocked(slot, key, beat, norm)
            automationEvents.add(
                CapturedAutomationEvent(
                    spec = spec,
                    beatPos = beat,
                    valueNorm = norm
                )
            )
            liveVersion++
        }
    }

    fun liveSnapshot(): MasterEventLog {
        synchronized(lock) {
            val endBeat = currentBeatLocked()
            val dur = (endBeat - recordingStartBeat).coerceAtLeast(0.25f)
            return MasterEventLog(
                noteEvents = noteEvents.toList(),
                automationEvents = automationEvents.toList(),
                durationBeats = dur
            )
        }
    }

    fun stop(durationBeatsOverride: Float? = null): MasterEventLog {
        synchronized(lock) {
            val endBeat = currentBeatLocked()
            val dur = durationBeatsOverride ?: (endBeat - recordingStartBeat).coerceAtLeast(0.25f)
            isRecording = false
            val out = MasterEventLog(
                noteEvents = noteEvents.toList(),
                automationEvents = automationEvents.toList(),
                durationBeats = dur.coerceAtLeast(0.25f)
            )
            noteEvents.clear()
            automationEvents.clear()
            clearAutoCacheLocked()
            beatSupplier = null
            liveVersion++
            return out
        }
    }

    fun cancel() {
        synchronized(lock) {
            isRecording = false
            noteEvents.clear()
            automationEvents.clear()
            clearAutoCacheLocked()
            beatSupplier = null
            liveVersion++
        }
    }

    companion object {
        private const val AUTO_CACHE_CAP = 64
    }
}

data class MasterCommitResult(
    val updatedPatternBank: List<PatternSlotConfig>,
    val committedPatternIndex: Int?,
    val updatedPatternClips: List<TimelinePatternClip>,
    val updatedAutomationClips: List<TimelineAutomationClip>
)

object MasterTimelineCommitter {

    fun resolveConsolidationOptions(mode: ConsolidationMode): PatternRenderOptions {
        val applyChannelFx = (mode == ConsolidationMode.WITH_FX || mode == ConsolidationMode.WITH_MASTER_FX)
        val applyMasterFx = (mode == ConsolidationMode.WITH_MASTER_FX)
        return PatternRenderOptions(
            includeInserts = applyChannelFx,
            includeSends = applyChannelFx,
            includeMasterFx = applyMasterFx
        )
    }

    fun patternExportBaseName(patternName: String, mode: ConsolidationMode): String {
        val safe = patternName.trim().ifBlank { "pattern" }.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        return "${safe}_${mode.name.lowercase()}"
    }

    fun masterExportFileName(ext: String): String = "zampler_master_performance.${ext.lowercase()}"

    fun recQuantModeToSnapBeats(qMode: Int): Float = when (qMode) {
        NativeEngine.REC_QUANT_FREE -> 0f
        NativeEngine.REC_QUANT_1_32 -> 0.125f
        NativeEngine.REC_QUANT_1_16 -> 0.25f
        NativeEngine.REC_QUANT_1_8 -> 0.5f
        NativeEngine.REC_QUANT_1_4 -> 1.0f
        NativeEngine.REC_QUANT_1_2 -> 2.0f
        NativeEngine.REC_QUANT_BAR -> 4.0f
        else -> 0.25f
    }

    fun timelineSnapToRecQuantMode(snap: com.example.ui.components.TimelineSnap, pxPerBeatDp: Float = 36f): Int {
        if (snap == com.example.ui.components.TimelineSnap.NONE) return NativeEngine.REC_QUANT_FREE
        val beats = com.example.ui.components.effectiveTimelineSnapBeats(snap, pxPerBeatDp)
        return when {
            beats <= 0f -> NativeEngine.REC_QUANT_FREE
            beats <= 0.16f -> NativeEngine.REC_QUANT_1_32
            beats <= 0.35f -> NativeEngine.REC_QUANT_1_16
            beats <= 0.75f -> NativeEngine.REC_QUANT_1_8
            beats <= 1.5f -> NativeEngine.REC_QUANT_1_4
            beats <= 3.0f -> NativeEngine.REC_QUANT_1_2
            else -> NativeEngine.REC_QUANT_BAR
        }
    }

    fun commitEventsToTimeline(
        patternBank: List<PatternSlotConfig>,
        preferredPatternIndex: Int,
        timelinePatternClips: List<TimelinePatternClip>,
        timelineAutomationClips: List<TimelineAutomationClip>,
        timelineLanes: List<TimelineLaneConfig>,
        log: MasterEventLog,
        autoQuantize: Boolean,
        originBeat: Float? = null,
        quantizeMode: Int? = null,
        commitNotes: Boolean = true,
        snapBeatsOverride: Float? = null
    ): MasterCommitResult {
        var newBank = patternBank
        var committedPatIdx: Int? = null
        var newPatClips = timelinePatternClips
        val baseBeat = originBeat?.coerceAtLeast(0f)
        val effectiveQuantMode = quantizeMode ?: if (autoQuantize) NativeEngine.REC_QUANT_1_16 else NativeEngine.REC_QUANT_FREE
        val effectiveSnapBeats = (snapBeatsOverride ?: recQuantModeToSnapBeats(effectiveQuantMode)).coerceAtLeast(0f)
        val isFreeMode = !autoQuantize || effectiveQuantMode == NativeEngine.REC_QUANT_FREE || effectiveSnapBeats <= 0f

        if (commitNotes && log.noteEvents.isNotEmpty()) {
            val targetIdx = if (patternBank.getOrNull(preferredPatternIndex)?.notes?.isEmpty() == true) {
                preferredPatternIndex
            } else {
                PatternBankUtils.findNextEmptySlotIndex(patternBank, preferredPatternIndex)
                    ?: preferredPatternIndex.coerceIn(0, (patternBank.size - 1).coerceAtLeast(0))
            }
            val relNotes = if (baseBeat != null) {
                log.noteEvents.map { it.copy(beatPos = (it.beatPos - baseBeat).coerceAtLeast(0f)) }
            } else {
                log.noteEvents
            }
            val maxBeat = max(log.durationBeats, (relNotes.maxOfOrNull { it.beatPos } ?: 0f) + 0.5f)
            val neededSteps = (ceil(maxBeat * 4f).toInt()).coerceIn(16, PatternBankUtils.MAX_STEPS)
            val normalizedLen = when {
                neededSteps <= 16 -> 16
                neededSteps <= 32 -> 32
                neededSteps <= 64 -> 64
                else -> 128
            }
            val maxTicks = normalizedLen * 2
            val convertedNotes = relNotes.map { ev ->
                val rawFloatStep = ev.beatPos * 4f
                val (tick, shift) = if (isFreeMode) {
                    // FREE / NONE mode: preserve exact unquantized continuous micro-timing!
                    PatternBankUtils.floatStepToTickAndShift(rawFloatStep, normalizedLen)
                } else {
                    val snappedBeat = ((ev.beatPos / effectiveSnapBeats).roundToInt() * effectiveSnapBeats).coerceAtLeast(0f)
                    val snappedTick = (snappedBeat * 8f).roundToInt().coerceIn(0, maxTicks - 1)
                    snappedTick to 0f
                }
                SequenceNote(
                    padIndex = ev.padIndex,
                    tick = tick.coerceIn(0, maxTicks - 1),
                    velocity = ev.velocity,
                    shift = shift,
                    durationTicks = 2,
                    pitchOffset = ev.pitchOffset.roundToInt()
                )
            }
            val newSlot = PatternSlotConfig(
                index = targetIdx,
                lengthSteps = normalizedLen,
                notes = convertedNotes
            )
            newBank = patternBank.mapIndexed { idx, s -> if (idx == targetIdx) newSlot else s }
            committedPatIdx = targetIdx

            val laneIdx = timelineLanes.firstOrNull { !it.mute }?.laneIndex ?: 0
            val clipBeats = (normalizedLen / 4f).coerceAtLeast(1f)
            val clipStart = baseBeat
                ?: if (timelinePatternClips.isEmpty()) 0f
                else (timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f)
            newPatClips = timelinePatternClips + TimelinePatternClip(
                clipId = UUID.randomUUID().toString(),
                patternIndex = targetIdx,
                laneIndex = laneIdx,
                startBeat = clipStart,
                lengthBeats = clipBeats
            )
        }

        var newAutoClips = timelineAutomationClips
        if (log.automationEvents.isNotEmpty()) {
            val grouped = log.automationEvents.groupBy {
                listOf(
                    it.spec.targetType.ordinal,
                    it.spec.targetId,
                    it.spec.targetSubId,
                    it.spec.targetParamId
                )
            }
            val autoLaneIdx = timelineLanes.lastOrNull()?.laneIndex ?: 0
            val clipsToAdd = grouped.values.map { rawEvents ->
                val spec = rawEvents.first().spec
                val events = if (baseBeat != null) {
                    rawEvents.map { it.copy(beatPos = (it.beatPos - baseBeat).coerceAtLeast(0f)) }
                } else {
                    rawEvents
                }
                val rawLen = max(log.durationBeats, (events.maxOfOrNull { it.beatPos } ?: 0f) + 0.25f)
                val clipLen = (ceil(rawLen * 4f) / 4f).coerceAtLeast(1f)
                val dedupeEps = if (isFreeMode) 0.004f else 0.04f
                val pts = events.map { ev ->
                    val offset = if (isFreeMode) {
                        ev.beatPos.coerceIn(0f, clipLen)
                    } else {
                        ((ev.beatPos / effectiveSnapBeats).roundToInt() * effectiveSnapBeats).coerceIn(0f, clipLen)
                    }
                    AutomationPoint(beatOffset = offset, valueNorm = ev.valueNorm.coerceIn(0f, 1f))
                }.sortedBy { it.beatOffset }
                    .fold(mutableListOf<AutomationPoint>()) { acc, p ->
                        if (acc.isNotEmpty() && kotlin.math.abs(acc.last().beatOffset - p.beatOffset) < dedupeEps) {
                            acc[acc.lastIndex] = p
                        } else {
                            acc.add(p)
                        }
                        acc
                    }
                TimelineAutomationClip(
                    clipId = UUID.randomUUID().toString(),
                    name = spec.label,
                    laneIndex = autoLaneIdx,
                    startBeat = baseBeat ?: 0f,
                    lengthBeats = clipLen,
                    targetType = spec.targetType,
                    targetId = spec.targetId,
                    targetSubId = spec.targetSubId,
                    targetParamId = spec.targetParamId,
                    minValue = spec.minValue,
                    maxValue = spec.maxValue,
                    points = pts,
                    colorHex = spec.colorHex
                )
            }
            newAutoClips = timelineAutomationClips + clipsToAdd
        }

        return MasterCommitResult(
            updatedPatternBank = newBank,
            committedPatternIndex = committedPatIdx,
            updatedPatternClips = newPatClips,
            updatedAutomationClips = newAutoClips
        )
    }
}
