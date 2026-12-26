package com.example.audio

import com.example.NativeEngine
import com.example.project.PatternSlotConfig
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig

object TimelineArrangementSync {
    fun syncToNative(
        patternBank: List<PatternSlotConfig>,
        patternClips: List<TimelinePatternClip>,
        lanes: List<TimelineLaneConfig>,
        audioTracks: List<TimelineTrackConfig>,
        automationClips: List<TimelineAutomationClip> = emptyList()
    ) {
        val anyLaneSolo = lanes.any { it.solo }
        val laneActiveMap = lanes.associate { lane ->
            val enabled = !lane.mute && (!anyLaneSolo || lane.solo)
            lane.laneIndex to enabled
        }

        // Sync lane mute/solo onto audio tracks
        audioTracks.forEach { track ->
            val laneEnabled = laneActiveMap[track.laneIndex] ?: true
            val effectiveMute = track.mute || !laneEnabled
            NativeEngine.setTimelineTrackParam(
                track.trackIndex,
                NativeEngine.TIMELINE_PARAM_MUTE,
                if (effectiveMute) 1f else 0f
            )
            NativeEngine.setTimelineTrackParam(
                track.trackIndex,
                NativeEngine.TIMELINE_PARAM_SOLO,
                if (track.solo) 1f else 0f
            )
        }

        // Push all referenced pattern slots (and active slots) to timeline pattern bank in C++
        patternBank.forEach { slot ->
            NativeEngine.setTimelinePatternSlot(
                slotIdx = slot.index,
                lengthSteps = slot.lengthSteps,
                pads = slot.notes.map { it.padIndex }.toIntArray(),
                ticks = slot.notes.map { it.tick }.toIntArray(),
                velocities = slot.notes.map { it.velocity }.toFloatArray(),
                shifts = slot.notes.map { it.shift }.toFloatArray(),
                durationTicks = slot.notes.map { it.durationTicks }.toIntArray(),
                pitchOffsets = slot.notes.map { it.pitchOffset.toFloat() }.toFloatArray()
            )
        }

        // Push timeline pattern clips with effective mute (clip.mute || lane muted/un-soloed)
        val patIndices = IntArray(patternClips.size)
        val startBeats = FloatArray(patternClips.size)
        val lengthBeats = FloatArray(patternClips.size)
        val mutes = IntArray(patternClips.size)
        patternClips.forEachIndexed { idx, clip ->
            val laneEnabled = laneActiveMap[clip.laneIndex] ?: true
            patIndices[idx] = clip.patternIndex
            startBeats[idx] = clip.startBeat
            lengthBeats[idx] = clip.lengthBeats
            mutes[idx] = if (clip.mute || !laneEnabled) 1 else 0
        }
        NativeEngine.setTimelinePatternClips(patIndices, startBeats, lengthBeats, mutes)

        syncAutomationToNative(automationClips, lanes)
    }

    fun syncAutomationToNative(
        automationClips: List<TimelineAutomationClip>,
        lanes: List<TimelineLaneConfig> = emptyList()
    ) {
        val anyLaneSolo = lanes.any { it.solo }
        val laneActiveMap = lanes.associate { lane ->
            val enabled = !lane.mute && (!anyLaneSolo || lane.solo)
            lane.laneIndex to enabled
        }

        val capped = automationClips.take(32)
        val count = capped.size
        val targetTypes = IntArray(count)
        val targetIds = IntArray(count)
        val targetSubIds = IntArray(count)
        val targetParamIds = IntArray(count)
        val startBeats = FloatArray(count)
        val lengthBeats = FloatArray(count)
        val minVals = FloatArray(count)
        val maxVals = FloatArray(count)
        val mutes = IntArray(count)
        val pointCounts = IntArray(count)
        val patternIndices = IntArray(count) { -1 }

        val flatBeatsList = ArrayList<Float>(count * 8)
        val flatValsList = ArrayList<Float>(count * 8)

        capped.forEachIndexed { idx, clip ->
            val patIdx = clip.patternIndex
            val laneEnabled = if (patIdx != null) true else (laneActiveMap[clip.laneIndex] ?: true)
            targetTypes[idx] = clip.targetType.nativeId
            targetIds[idx] = clip.targetId
            targetSubIds[idx] = clip.targetSubId
            targetParamIds[idx] = clip.targetParamId
            startBeats[idx] = clip.startBeat.coerceAtLeast(0f)
            lengthBeats[idx] = clip.lengthBeats.coerceAtLeast(0.25f)
            minVals[idx] = clip.minValue
            maxVals[idx] = clip.maxValue
            mutes[idx] = if (clip.mute || !laneEnabled) 1 else 0
            patternIndices[idx] = patIdx ?: -1

            val sortedPts = clip.points
                .sortedBy { it.beatOffset }
                .take(64)
            pointCounts[idx] = sortedPts.size
            sortedPts.forEach { pt ->
                flatBeatsList.add(pt.beatOffset.coerceIn(0f, lengthBeats[idx]))
                flatValsList.add(pt.valueNorm.coerceIn(0f, 1f))
            }
        }

        NativeEngine.setTimelineAutomationClips(
            targetTypes = targetTypes,
            targetIds = targetIds,
            targetSubIds = targetSubIds,
            targetParamIds = targetParamIds,
            startBeats = startBeats,
            lengthBeats = lengthBeats,
            minVals = minVals,
            maxVals = maxVals,
            mutes = mutes,
            pointCounts = pointCounts,
            flatPointBeats = flatBeatsList.toFloatArray(),
            flatPointValues = flatValsList.toFloatArray(),
            patternIndices = patternIndices
        )
    }
}
