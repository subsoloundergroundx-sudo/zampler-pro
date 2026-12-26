package com.example.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.project.AutomationPoint
import com.example.project.AutomationTargetType
import com.example.project.TimelineAutomationClip

data class AutomationParamKey(
    val targetType: AutomationTargetType,
    val targetId: Int = 0,
    val targetSubId: Int = 0,
    val targetParamId: Int = 0
)

data class AutomationTargetSpec(
    val label: String,
    val targetType: AutomationTargetType,
    val targetId: Int = 0,
    val targetSubId: Int = 0,
    val targetParamId: Int = 0,
    val minValue: Float = 0.0f,
    val maxValue: Float = 1.0f,
    val currentValue: Float = 0.5f,
    val colorHex: Long = 0xFFFFB300L
) {
    fun currentNormalized(): Float {
        val span = (maxValue - minValue)
        if (kotlin.math.abs(span) < 1e-6f) return 0.5f
        return ((currentValue - minValue) / span).coerceIn(0f, 1f)
    }

    fun key(): AutomationParamKey = AutomationParamKey(
        targetType = targetType,
        targetId = targetId,
        targetSubId = targetSubId,
        targetParamId = targetParamId
    )
}

val LocalAutomationCreator = staticCompositionLocalOf<((AutomationTargetSpec) -> Unit)?> { null }
val LocalAutomationRecorder = staticCompositionLocalOf<((AutomationTargetSpec) -> Unit)?> { null }
val LocalXyzPadLauncher = staticCompositionLocalOf<((AutomationTargetSpec) -> Unit)?> { null }
val LocalLiveAutomationValues = compositionLocalOf<Map<AutomationParamKey, Float>> { emptyMap() }

fun createDefaultAutomationPoints(
    currentNorm: Float,
    lengthBeats: Float = 4.0f
): List<AutomationPoint> {
    val safeNorm = currentNorm.coerceIn(0f, 1f)
    val safeLen = lengthBeats.coerceAtLeast(0.25f)
    return listOf(
        AutomationPoint(0.0f, safeNorm),
        AutomationPoint(safeLen, safeNorm)
    )
}

fun evaluateAutomationNorm(points: List<AutomationPoint>, localBeat: Float): Float {
    if (points.isEmpty()) return 0.5f
    val sorted = points.sortedBy { it.beatOffset }
    if (localBeat <= sorted.first().beatOffset) return sorted.first().valueNorm
    if (localBeat >= sorted.last().beatOffset) return sorted.last().valueNorm
    for (i in 0 until sorted.size - 1) {
        val a = sorted[i]
        val b = sorted[i + 1]
        if (localBeat >= a.beatOffset && localBeat <= b.beatOffset) {
            val denom = (b.beatOffset - a.beatOffset).coerceAtLeast(0.0001f)
            val frac = ((localBeat - a.beatOffset) / denom).coerceIn(0f, 1f)
            return (a.valueNorm + (b.valueNorm - a.valueNorm) * frac).coerceIn(0f, 1f)
        }
    }
    return sorted.last().valueNorm
}

fun snapAutoClipBeat(rawBeat: Float, snapDivisionBeats: Float, maxBeats: Float): Float {
    val clamped = rawBeat.coerceIn(0f, maxBeats.coerceAtLeast(0.25f))
    if (snapDivisionBeats <= 0f) return clamped
    val snapped = kotlin.math.round(clamped / snapDivisionBeats) * snapDivisionBeats
    return snapped.coerceIn(0f, maxBeats.coerceAtLeast(0.25f))
}

fun evaluateAutomationClipsMap(
    clips: List<TimelineAutomationClip>,
    beat: Float,
    activePatternIndex: Int? = null,
    isSongMode: Boolean = true,
    patternLengthBeats: Float = 4.0f
): Map<AutomationParamKey, Float> {
    if (clips.isEmpty()) return emptyMap()
    val result = LinkedHashMap<AutomationParamKey, Float>()
    val passes = if (isSongMode) 1 else 2
    for (pass in 0 until passes) {
        val patternPass = (pass == 1)
        for (clip in clips) {
            if (clip.mute || clip.points.isEmpty()) continue
            val isPatternClip = (clip.patternIndex != null)
            if (isPatternClip != patternPass) continue
            val localBeat = if (isPatternClip) {
                if (activePatternIndex == null || clip.patternIndex != activePatternIndex) continue
                val wrapLen = clip.lengthBeats.coerceAtLeast(patternLengthBeats.coerceAtLeast(0.25f))
                ((beat % wrapLen) + wrapLen) % wrapLen
            } else {
                val endBeat = clip.startBeat + clip.lengthBeats
                if (beat < clip.startBeat || beat > endBeat) continue
                beat - clip.startBeat
            }
            val norm = evaluateAutomationNorm(clip.points, localBeat)
            val value = clip.minValue + norm * (clip.maxValue - clip.minValue)
            val key = AutomationParamKey(
                targetType = clip.targetType,
                targetId = clip.targetId,
                targetSubId = clip.targetSubId,
                targetParamId = clip.targetParamId
            )
            result[key] = value
        }
    }
    return result
}
