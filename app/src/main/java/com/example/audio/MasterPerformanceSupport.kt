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
    WITH_FX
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

data class MasterRecorderConfig(
    val recordMasterBus: Boolean = true,
    val recordPadTriggers: Boolean = true,
    val recordMidiEvents: Boolean = true,
    val recordAutomationLanes: Boolean = true,
    val autoQuantizeEvents: Boolean = true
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
    private var startTimeNs: Long = 0L
    private var bpm: Float = 120f
    private val noteEvents = mutableListOf<CapturedPadEvent>()
    private val automationEvents = mutableListOf<CapturedAutomationEvent>()

    fun start(cfg: MasterRecorderConfig, projectBpm: Float) {
        synchronized(lock) {
            config = cfg
            bpm = projectBpm.coerceIn(40f, 300f)
            startTimeNs = System.nanoTime()
            noteEvents.clear()
            automationEvents.clear()
            isRecording = true
        }
    }

    private fun currentElapsedBeatsLocked(): Float {
        val elapsedSec = ((System.nanoTime() - startTimeNs).coerceAtLeast(0L)) / 1_000_000_000.0
        return (elapsedSec * (bpm / 60.0)).toFloat().coerceAtLeast(0f)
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
            val beat = beatOverride ?: currentElapsedBeatsLocked()
            noteEvents.add(
                CapturedPadEvent(
                    padIndex = padIndex.coerceIn(0, NativeEngine.NUM_PADS - 1),
                    velocity = velocity.coerceIn(0.05f, 1.0f),
                    pitchOffset = pitchOffset.coerceIn(-36f, 36f),
                    beatPos = beat.coerceAtLeast(0f),
                    isMidiEvent = isMidiSource
                )
            )
        }
    }

    fun recordAutomation(spec: AutomationTargetSpec, beatOverride: Float? = null) {
        if (!isRecording || !config.recordAutomationLanes) return
        synchronized(lock) {
            if (!isRecording) return
            val beat = beatOverride ?: currentElapsedBeatsLocked()
            automationEvents.add(
                CapturedAutomationEvent(
                    spec = spec,
                    beatPos = beat.coerceAtLeast(0f),
                    valueNorm = spec.currentNormalized()
                )
            )
        }
    }

    fun stop(durationBeatsOverride: Float? = null): MasterEventLog {
        synchronized(lock) {
            val dur = durationBeatsOverride ?: currentElapsedBeatsLocked()
            isRecording = false
            val out = MasterEventLog(
                noteEvents = noteEvents.toList(),
                automationEvents = automationEvents.toList(),
                durationBeats = dur.coerceAtLeast(0.25f)
            )
            noteEvents.clear()
            automationEvents.clear()
            return out
        }
    }

    fun cancel() {
        synchronized(lock) {
            isRecording = false
            noteEvents.clear()
            automationEvents.clear()
        }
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
        val applyFx = (mode == ConsolidationMode.WITH_FX)
        return PatternRenderOptions(
            includeInserts = applyFx,
            includeSends = applyFx,
            includeMasterFx = false
        )
    }

    fun patternExportBaseName(patternName: String, mode: ConsolidationMode): String {
        val safe = patternName.trim().ifBlank { "pattern" }.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        return "${safe}_${mode.name.lowercase()}"
    }

    fun masterExportFileName(ext: String): String = "zampler_master_performance.${ext.lowercase()}"

    fun commitEventsToTimeline(
        patternBank: List<PatternSlotConfig>,
        preferredPatternIndex: Int,
        timelinePatternClips: List<TimelinePatternClip>,
        timelineAutomationClips: List<TimelineAutomationClip>,
        timelineLanes: List<TimelineLaneConfig>,
        log: MasterEventLog,
        autoQuantize: Boolean
    ): MasterCommitResult {
        var newBank = patternBank
        var committedPatIdx: Int? = null
        var newPatClips = timelinePatternClips

        if (log.noteEvents.isNotEmpty()) {
            val targetIdx = if (patternBank.getOrNull(preferredPatternIndex)?.notes?.isEmpty() == true) {
                preferredPatternIndex
            } else {
                PatternBankUtils.findNextEmptySlotIndex(patternBank, preferredPatternIndex)
                    ?: preferredPatternIndex.coerceIn(0, (patternBank.size - 1).coerceAtLeast(0))
            }
            val maxBeat = max(log.durationBeats, (log.noteEvents.maxOfOrNull { it.beatPos } ?: 0f) + 0.5f)
            val neededSteps = (ceil(maxBeat * 4f).toInt()).coerceIn(16, PatternBankUtils.MAX_STEPS)
            val normalizedLen = when {
                neededSteps <= 16 -> 16
                neededSteps <= 32 -> 32
                neededSteps <= 64 -> 64
                else -> 128
            }
            val maxTicks = normalizedLen * 2
            val convertedNotes = log.noteEvents.map { ev ->
                val rawFloatStep = ev.beatPos * 4f
                val (tick, shift) = if (autoQuantize) {
                    val quantizedStep = rawFloatStep.roundToInt().coerceIn(0, normalizedLen - 1)
                    (quantizedStep * 2) to 0f
                } else {
                    PatternBankUtils.floatStepToTickAndShift(rawFloatStep, normalizedLen)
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
            val clipStart = (timelinePatternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f)
            newPatClips = timelinePatternClips + TimelinePatternClip(
                clipId = UUID.randomUUID().toString(),
                patternIndex = targetIdx,
                laneIndex = laneIdx,
                startBeat = if (timelinePatternClips.isEmpty()) 0f else clipStart,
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
            val clipsToAdd = grouped.values.map { events ->
                val spec = events.first().spec
                val rawLen = max(log.durationBeats, (events.maxOfOrNull { it.beatPos } ?: 0f) + 0.25f)
                val clipLen = (ceil(rawLen * 4f) / 4f).coerceAtLeast(1f)
                val pts = events.map { ev ->
                    val offset = if (autoQuantize) {
                        ((ev.beatPos * 4f).roundToInt() / 4f).coerceIn(0f, clipLen)
                    } else {
                        ev.beatPos.coerceIn(0f, clipLen)
                    }
                    AutomationPoint(beatOffset = offset, valueNorm = ev.valueNorm.coerceIn(0f, 1f))
                }.sortedBy { it.beatOffset }
                    .fold(mutableListOf<AutomationPoint>()) { acc, p ->
                        if (acc.isNotEmpty() && kotlin.math.abs(acc.last().beatOffset - p.beatOffset) < 0.05f) {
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
                    startBeat = 0f,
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
