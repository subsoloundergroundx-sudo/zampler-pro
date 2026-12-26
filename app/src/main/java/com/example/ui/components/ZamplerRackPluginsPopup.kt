package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/**
 * Clean, flat, objective plugin popup bodies for the 3 Zampler Rack processors:
 * - Puncher (Zynaptiq-style transient shaper + harmonic bias)
 * - Transient Stereo (Ozone-style transient-aware Mid/Side width enhancer)
 * - Karburator (Faturator-style saturator + 4 modes + Color tilt + Stereo Turbo + Mono-Guard)
 *
 * Every continuous parameter uses ParamSlider with AutomationTargetType.MIXER_SLOT_PARAM,
 * giving instant long-press Automation Clip & global XYZ Dynamic Pad support.
 */
@Composable
fun PuncherPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.PUNCHER
    val accent = plugin.accentColor
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning)

    val p0 = slot.params.getOrElse(0) { 0.50f }
    val p1 = slot.params.getOrElse(1) { 0.50f }
    val p2 = slot.params.getOrElse(2) { 0.50f }
    val p3 = slot.params.getOrElse(3) { 1.00f }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("puncher_popup_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Compact telemetry bar: IN, OUT, TRANSIENT, SUSTAIN
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(v.bgPrimary)
                .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RackMeterBar("IN", meters[0], v.textSecondary, Modifier.weight(1f))
            RackMeterBar("TRN", meters[2], accent, Modifier.weight(1f))
            RackMeterBar("SUS", meters[3], v.accentSecondary, Modifier.weight(1f))
            RackMeterBar("OUT", meters[1], v.textPrimary, Modifier.weight(1f))
        }

        ParamSlider(
            paramId = -1,
            label = "ATTACK",
            valueRange = 0f..1f,
            initial = p0,
            defaultValue = 0.50f,
            displayFormatter = { "%+.0f%%".format((it - 0.5f) * 200f) },
            accentColor = accent,
            automationSpec = slotAutoSpec("PUNCHER ATK", channelIndex, slotIndex, 0, p0, accent),
            onCustomChange = { onParamDrag(0, it) },
            onValueChangeFinished = { onParamCommit(0, it) }
        )
        ParamSlider(
            paramId = -1,
            label = "SUSTAIN",
            valueRange = 0f..1f,
            initial = p1,
            defaultValue = 0.50f,
            displayFormatter = { "%+.0f%%".format((it - 0.5f) * 200f) },
            accentColor = accent,
            automationSpec = slotAutoSpec("PUNCHER SUS", channelIndex, slotIndex, 1, p1, accent),
            onCustomChange = { onParamDrag(1, it) },
            onValueChangeFinished = { onParamCommit(1, it) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamSlider(
                paramId = -1,
                label = "BIAS",
                valueRange = 0f..1f,
                initial = p2,
                defaultValue = 0.50f,
                accentColor = accent,
                automationSpec = slotAutoSpec("PUNCHER BIAS", channelIndex, slotIndex, 2, p2, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(2, it) },
                onValueChangeFinished = { onParamCommit(2, it) }
            )
            ParamSlider(
                paramId = -1,
                label = "MIX",
                valueRange = 0f..1f,
                initial = p3,
                defaultValue = 1.00f,
                accentColor = accent,
                automationSpec = slotAutoSpec("PUNCHER MIX", channelIndex, slotIndex, 3, p3, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(3, it) },
                onValueChangeFinished = { onParamCommit(3, it) }
            )
        }
    }
}

@Composable
fun TransientStereoPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.TRANSIENT_STEREO
    val accent = plugin.accentColor
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning)

    val p0 = slot.params.getOrElse(0) { 0.25f }
    val p1 = slot.params.getOrElse(1) { 0.65f }
    val p2 = slot.params.getOrElse(2) { 0.50f }
    val p3 = slot.params.getOrElse(3) { 1.00f }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("transient_stereo_popup_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(v.bgPrimary)
                .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RackMeterBar("TRN", meters[2], accent, Modifier.weight(1f))
            RackMeterBar("WIDTH", meters[3], v.accentPrimary, Modifier.weight(1f))
            RackMeterBar("SIDE", meters[4], v.accentSecondary, Modifier.weight(1f))
            RackMeterBar("OUT", meters[1], v.textPrimary, Modifier.weight(1f))
        }

        ParamSlider(
            paramId = -1,
            label = "TRN WIDTH",
            valueRange = 0f..1f,
            initial = p1,
            defaultValue = 0.65f,
            displayFormatter = { "%.0f%%".format(it * 200f) },
            accentColor = accent,
            automationSpec = slotAutoSpec("TRN ST PEAK", channelIndex, slotIndex, 1, p1, accent),
            onCustomChange = { onParamDrag(1, it) },
            onValueChangeFinished = { onParamCommit(1, it) }
        )
        ParamSlider(
            paramId = -1,
            label = "BODY WIDTH",
            valueRange = 0f..1f,
            initial = p2,
            defaultValue = 0.50f,
            displayFormatter = { "%.0f%%".format(it * 200f) },
            accentColor = accent,
            automationSpec = slotAutoSpec("TRN ST BODY", channelIndex, slotIndex, 2, p2, accent),
            onCustomChange = { onParamDrag(2, it) },
            onValueChangeFinished = { onParamCommit(2, it) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamSlider(
                paramId = -1,
                label = "THRESH",
                valueRange = 0f..1f,
                initial = p0,
                defaultValue = 0.25f,
                accentColor = accent,
                automationSpec = slotAutoSpec("TRN ST THR", channelIndex, slotIndex, 0, p0, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(0, it) },
                onValueChangeFinished = { onParamCommit(0, it) }
            )
            ParamSlider(
                paramId = -1,
                label = "MIX",
                valueRange = 0f..1f,
                initial = p3,
                defaultValue = 1.00f,
                accentColor = accent,
                automationSpec = slotAutoSpec("TRN ST MIX", channelIndex, slotIndex, 3, p3, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(3, it) },
                onValueChangeFinished = { onParamCommit(3, it) }
            )
        }
    }
}

@Composable
fun KarburatorPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.KARBURATOR
    val accent = plugin.accentColor
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning)

    var modeNorm by remember(channelIndex, slotIndex, slot.params.getOrNull(0)) {
        mutableFloatStateOf(slot.params.getOrElse(0) { 0.333f })
    }
    val modeIdx = karburatorModeIndex(modeNorm)
    val p1 = slot.params.getOrElse(1) { 0.35f }
    val p2 = slot.params.getOrElse(2) { 0.50f }
    val p3 = slot.params.getOrElse(3) { 0.00f }
    val p4 = slot.params.getOrElse(4) { 1.00f }
    val p5 = slot.params.getOrElse(5) { 0.55f }

    val corrVal = (meters[3] * 2f - 1f).coerceIn(-1f, 1f)
    val guardActive = meters[4] > 0.04f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("karburator_popup_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 4 Saturation Mode Selector: FUZZ | TUBE | TAPE | SP404
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(v.bgPrimary)
                .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            KARBURATOR_MODE_LABELS.forEachIndexed { idx, label ->
                val sel = modeIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 40.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) accent else Color.Transparent)
                        .clickable {
                            val norm = idx / 3f
                            modeNorm = norm
                            onParamDrag(0, norm)
                            onParamCommit(0, norm)
                        }
                        .testTag("karburator_mode_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (sel) Color(0xFF0A0A0A) else v.textSecondary
                    )
                }
            }
        }

        // Phase Correlation & Auto Mono-Guard telemetry strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(v.bgPrimary)
                .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RackMeterBar("DRV", meters[2], accent, Modifier.weight(1f))
            RackMeterBar(
                label = "CORR %+.2f".format(corrVal),
                value = meters[3],
                color = if (corrVal < 0f) v.accentRecord else Color(0xFF22C55E),
                modifier = Modifier.weight(1.3f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (guardActive) v.accentRecord.copy(alpha = 0.22f) else v.bgSurface)
                    .border(1.dp, if (guardActive) v.accentRecord else v.borderColor, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = if (guardActive) "GUARD ${(meters[4] * 100).roundToInt()}%" else "PHASE OK",
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (guardActive) v.accentRecord else v.textSecondary
                )
            }
        }

        ParamSlider(
            paramId = -1,
            label = "DRIVE",
            valueRange = 0f..1f,
            initial = p1,
            defaultValue = 0.35f,
            accentColor = accent,
            automationSpec = slotAutoSpec("KARB DRIVE", channelIndex, slotIndex, 1, p1, accent),
            onCustomChange = { onParamDrag(1, it) },
            onValueChangeFinished = { onParamCommit(1, it) }
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamSlider(
                paramId = -1,
                label = "COLOR",
                valueRange = 0f..1f,
                initial = p2,
                defaultValue = 0.50f,
                displayFormatter = { "%+.0f%%".format((it - 0.5f) * 200f) },
                accentColor = accent,
                automationSpec = slotAutoSpec("KARB COLOR", channelIndex, slotIndex, 2, p2, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(2, it) },
                onValueChangeFinished = { onParamCommit(2, it) }
            )
            ParamSlider(
                paramId = -1,
                label = "TURBO",
                valueRange = 0f..1f,
                initial = p3,
                defaultValue = 0.00f,
                accentColor = accent,
                automationSpec = slotAutoSpec("KARB TURBO", channelIndex, slotIndex, 3, p3, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(3, it) },
                onValueChangeFinished = { onParamCommit(3, it) }
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ParamSlider(
                paramId = -1,
                label = "MIX",
                valueRange = 0f..1f,
                initial = p4,
                defaultValue = 1.00f,
                accentColor = accent,
                automationSpec = slotAutoSpec("KARB MIX", channelIndex, slotIndex, 4, p4, accent),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(4, it) },
                onValueChangeFinished = { onParamCommit(4, it) }
            )
            ParamSlider(
                paramId = -1,
                label = "SAFE",
                valueRange = 0f..1f,
                initial = p5,
                defaultValue = 0.55f,
                displayFormatter = { "%+.2f".format(it - 0.5f) },
                accentColor = v.accentSecondary,
                automationSpec = slotAutoSpec("KARB SAFE", channelIndex, slotIndex, 5, p5, v.accentSecondary),
                modifier = Modifier.weight(1f),
                onCustomChange = { onParamDrag(5, it) },
                onValueChangeFinished = { onParamCommit(5, it) }
            )
        }
    }
}

@Composable
private fun rememberSlotMeters(
    channelIndex: Int,
    slotIndex: Int,
    isEngineRunning: Boolean
): FloatArray {
    var meters by remember(channelIndex, slotIndex) { mutableStateOf(FloatArray(5)) }
    LaunchedEffect(channelIndex, slotIndex, isEngineRunning) {
        var frameCounter = 0
        while (isActive) {
            val heavyGesture = com.example.core.PerformanceScheduler.isHeavyGestureActive()
            if (isEngineRunning && NativeEngine.isAvailable && (!heavyGesture || (frameCounter % 3 == 0))) {
                meters = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
            }
            frameCounter++
            delay(if (heavyGesture) 48L else 40L)
        }
    }
    return meters
}

@Composable
private fun RackMeterBar(
    label: String,
    value: Float,
    color: Color,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            color = v.textSecondary,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(v.bgSurface)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(value.coerceIn(0f, 1f))
                    .height(6.dp)
                    .background(color)
            )
        }
    }
}

private fun slotAutoSpec(
    label: String,
    channelIndex: Int,
    slotIndex: Int,
    paramIndex: Int,
    value: Float,
    color: Color
): AutomationTargetSpec = AutomationTargetSpec(
    label = label,
    targetType = AutomationTargetType.MIXER_SLOT_PARAM,
    targetId = channelIndex,
    targetSubId = slotIndex,
    targetParamId = paramIndex,
    minValue = 0f,
    maxValue = 1f,
    currentValue = value,
    colorHex = (color.toArgb().toLong() and 0xFFFFFFFFL)
)
