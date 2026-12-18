package com.example.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.project.AutomationPoint
import com.example.project.AutomationTargetType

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
}

val LocalAutomationCreator = staticCompositionLocalOf<((AutomationTargetSpec) -> Unit)?> { null }
val LocalAutomationRecorder = staticCompositionLocalOf<((AutomationTargetSpec) -> Unit)?> { null }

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
