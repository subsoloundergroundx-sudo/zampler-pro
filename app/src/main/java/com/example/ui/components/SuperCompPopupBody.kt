package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.core.PerformanceScheduler
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.log10

private val RCOMP_CHASSIS_TOP = Color(0xFF3E444E)
private val RCOMP_CHASSIS_BOT = Color(0xFF252A32)
private val RCOMP_SCREEN_BG = Color(0xFF10161D)
private val RCOMP_GR_ORANGE = Color(0xFFFF7A2F)
private val RCOMP_GR_RED = Color(0xFFFF3B30)
private val RCOMP_METER_GREEN = Color(0xFF34D399)
private val RCOMP_METER_YELLOW = Color(0xFFFBBF24)
private val RCOMP_WARM_AMBER = Color(0xFFFFB020)
private val RCOMP_OPTO_CYAN = Color(0xFF38BDF8)

/**
 * SuperComp — Waves RCompressor-inspired mobile pop-up UI:
 * Brushed-silver/graphite chassis, classic vertical IN / downward GR / OUT meters,
 * live soft-knee transfer curve (expansion <1:1 and compression >1:1), and
 * OPTO/ELECTRO, SMOOTH/WARM, ARC/MAN hardware toggle pills.
 */
@Composable
fun SuperCompPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.SUPER_COMP

    val pThresh = slot.params.getOrElse(0) { 0.667f }
    val pRatio = slot.params.getOrElse(1) { 0.34f }
    val pAttack = slot.params.getOrElse(2) { 0.35f }
    val pRelease = slot.params.getOrElse(3) { 0.36f }
    val pGain = slot.params.getOrElse(4) { 0.50f }
    val isArc = slot.params.getOrElse(5) { 1.0f } >= 0.5f
    val isElectro = slot.params.getOrElse(6) { 0.0f } >= 0.5f
    val isWarm = slot.params.getOrElse(7) { 1.0f } >= 0.5f
    val pKnee = slot.params.getOrElse(8) { 0.50f }
    val pMix = slot.params.getOrElse(9) { 1.0f }

    var liveIn by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveOut by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveGrNorm by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveArcNorm by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveWarm by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            if (isEngineRunning && !slot.bypassed) {
                val m = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
                liveIn = m.getOrElse(0) { 0f }.coerceIn(0f, 1.5f)
                liveOut = m.getOrElse(1) { 0f }.coerceIn(0f, 1.5f)
                liveGrNorm = m.getOrElse(2) { 0f }.coerceIn(0f, 1f)
                liveArcNorm = m.getOrElse(3) { 0f }.coerceIn(0f, 1f)
                liveWarm = m.getOrElse(4) { 0f }.coerceIn(0f, 1f)
            } else {
                liveIn *= 0.8f
                liveOut *= 0.8f
                liveGrNorm *= 0.8f
                liveArcNorm *= 0.8f
                liveWarm *= 0.8f
            }
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !slot.bypassed))
        }
    }

    val threshDb = -60f + pThresh * 60f
    val ratio = superCompRatioFromNorm(pRatio)
    val kneeDb = pKnee * 12f
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
    val curvePath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(listOf(RCOMP_CHASSIS_TOP, RCOMP_CHASSIS_BOT)))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp))
            .padding(8.dp)
            .testTag("popup_super_comp_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header badge row: classic RComp model tags + live GR readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "SUPERCOMP",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFFF3F4F6)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(RCOMP_GR_ORANGE.copy(alpha = 0.2f))
                        .border(0.8.dp, RCOMP_GR_ORANGE.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = if (ratio < 0.99f) "EXP %.2f:1".format(ratio) else "%.1f:1".format(ratio),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = RCOMP_GR_ORANGE
                    )
                }
            }
            Text(
                text = "GR -%.1fdB".format(liveGrNorm * 24f),
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (liveGrNorm > 0.04f && !slot.bypassed) RCOMP_GR_ORANGE else Color(0xFF9CA3AF)
            )
        }

        // Classic RComp Display Section: [Transfer Curve Screen] + [IN | GR | OUT Vertical Ladder Meters]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isExpanded) 132.dp else 108.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Live Transfer Curve Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(RCOMP_SCREEN_BG)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                    val w = size.width
                    val h = size.height
                    // Grid (-60..0 dB)
                    for (g in 1..3) {
                        val frac = g / 4f
                        drawLine(
                            color = Color.White.copy(alpha = 0.08f),
                            start = Offset(0f, h * frac),
                            end = Offset(w, h * frac),
                            strokeWidth = 1f
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.08f),
                            start = Offset(w * frac, 0f),
                            end = Offset(w * frac, h),
                            strokeWidth = 1f
                        )
                    }
                    // Unity diagonal
                    drawLine(
                        color = Color.White.copy(alpha = 0.22f),
                        start = Offset(0f, h),
                        end = Offset(w, 0f),
                        strokeWidth = 1.2f,
                        pathEffect = dashEffect
                    )
                    // Threshold vertical guide
                    val tx = ((threshDb + 60f) / 60f).coerceIn(0f, 1f) * w
                    drawLine(
                        color = RCOMP_GR_ORANGE.copy(alpha = 0.45f),
                        start = Offset(tx, 0f),
                        end = Offset(tx, h),
                        strokeWidth = 1.2f
                    )

                    // Transfer curve
                    curvePath.reset()
                    val steps = 48
                    for (s in 0..steps) {
                        val frac = s / steps.toFloat()
                        val inDb = -60f + frac * 60f
                        val outDb = evaluateSuperCompCurveDb(inDb, threshDb, ratio, kneeDb).coerceIn(-60f, 0f)
                        val px = frac * w
                        val py = h - ((outDb + 60f) / 60f) * h
                        if (s == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                    }
                    val curveCol = if (slot.bypassed) Color.Gray else if (isWarm) RCOMP_GR_ORANGE else RCOMP_OPTO_CYAN
                    drawPath(
                        path = curvePath,
                        color = curveCol,
                        style = Stroke(width = 2.4.dp.toPx())
                    )

                    // Live operating point dot
                    if (!slot.bypassed && liveIn > 0.002f) {
                        val inDb = (20f * log10(liveIn.coerceAtLeast(1e-4f))).coerceIn(-60f, 0f)
                        val outDb = evaluateSuperCompCurveDb(inDb, threshDb, ratio, kneeDb).coerceIn(-60f, 0f)
                        val dotX = ((inDb + 60f) / 60f) * w
                        val dotY = h - ((outDb + 60f) / 60f) * h
                        drawCircle(color = curveCol.copy(alpha = 0.35f), radius = 7.dp.toPx(), center = Offset(dotX, dotY))
                        drawCircle(color = Color.White, radius = 3.2.dp.toPx(), center = Offset(dotX, dotY))
                    }
                }
                Text(
                    text = "T %.0fdB  K %.0fdB".format(threshDb, kneeDb),
                    fontFamily = v.bodyFont,
                    fontSize = 8.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
                if (isWarm && liveWarm > 0.02f && !slot.bypassed) {
                    Text(
                        text = "WARM",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        color = RCOMP_WARM_AMBER,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    )
                }
            }

            // Dual Vertical Ladder Meters: IN | GR (downward orange/red!) | OUT
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(7.dp))
                    .background(RCOMP_SCREEN_BG)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                RCompVerticalMeter(label = "IN", value = (liveIn / 1.2f).coerceIn(0f, 1f), isDownwardGr = false)
                RCompVerticalMeter(label = "GR", value = liveGrNorm, isDownwardGr = true)
                RCompVerticalMeter(label = "OUT", value = (liveOut / 1.2f).coerceIn(0f, 1f), isDownwardGr = false)
            }
        }

        // Classic RComp Toggle Strip: [OPTO / ELECTRO] [SMOOTH / WARM] [ARC / MAN]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            RCompModePill(
                modifier = Modifier.weight(1f),
                label = if (isElectro) "ELECTRO" else "OPTO",
                subLabel = "TYPE",
                active = true,
                accentColor = if (isElectro) RCOMP_GR_ORANGE else RCOMP_OPTO_CYAN,
                testTag = "popup_scmp_mode_btn",
                onClick = {
                    val next = if (isElectro) 0f else 1f
                    onParamDrag(6, next)
                    onParamCommit(6, next)
                }
            )
            RCompModePill(
                modifier = Modifier.weight(1f),
                label = if (isWarm) "WARM" else "SMOOTH",
                subLabel = "COLOR",
                active = isWarm,
                accentColor = RCOMP_WARM_AMBER,
                testTag = "popup_scmp_char_btn",
                onClick = {
                    val next = if (isWarm) 0f else 1f
                    onParamDrag(7, next)
                    onParamCommit(7, next)
                }
            )
            RCompModePill(
                modifier = Modifier.weight(1f),
                label = if (isArc) "ARC ON" else "MANUAL",
                subLabel = if (isArc && liveArcNorm > 0.1f) "AUTO" else "REL",
                active = isArc,
                accentColor = RCOMP_METER_GREEN,
                testTag = "popup_scmp_arc_btn",
                onClick = {
                    val next = if (isArc) 0f else 1f
                    onParamDrag(5, next)
                    onParamCommit(5, next)
                }
            )
        }

        // Row 1 Knobs: THRESH | RATIO | ATTACK | RELEASE
        val knobSize = if (isNarrow) 42.dp else if (isExpanded) 50.dp else 46.dp
        val row1 = listOf(0 to pThresh, 1 to pRatio, 2 to pAttack, 3 to pRelease)
        val row2 = listOf(4 to pGain, 8 to pKnee, 9 to pMix)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            row1.forEach { (pIdx, valNow) ->
                val spec = plugin.params[pIdx]
                ParamKnob(
                    paramId = -1,
                    label = spec.name,
                    valueRange = 0f..1f,
                    initial = valNow,
                    defaultValue = spec.defaultNorm,
                    displayFormatter = spec.formatter,
                    accentColor = if (pIdx == 0 || pIdx == 1) RCOMP_GR_ORANGE else RCOMP_OPTO_CYAN,
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag SUPERCOMP ${spec.name}",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = pIdx,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = valNow,
                        colorHex = 0xFFFF8C42L
                    ),
                    onCustomChange = { nv -> onParamDrag(pIdx, nv) },
                    onValueChangeFinished = { nv -> onParamCommit(pIdx, nv) }
                )
            }
        }

        // Row 2 Knobs: GAIN | KNEE | MIX
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            row2.forEach { (pIdx, valNow) ->
                val spec = plugin.params[pIdx]
                ParamKnob(
                    paramId = -1,
                    label = spec.name,
                    valueRange = 0f..1f,
                    initial = valNow,
                    defaultValue = spec.defaultNorm,
                    displayFormatter = spec.formatter,
                    accentColor = if (pIdx == 4) RCOMP_METER_GREEN else Color(0xFFCBD5E1),
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag SUPERCOMP ${spec.name}",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = pIdx,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = valNow,
                        colorHex = 0xFFFF8C42L
                    ),
                    onCustomChange = { nv -> onParamDrag(pIdx, nv) },
                    onValueChangeFinished = { nv -> onParamCommit(pIdx, nv) }
                )
            }
        }
    }
}

@Composable
private fun RCompVerticalMeter(
    label: String,
    value: Float,
    isDownwardGr: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxHeight()
    ) {
        Canvas(
            modifier = Modifier
                .width(12.dp)
                .weight(1f)
                .clip(RoundedCornerShape(3.dp))
                .background(Color(0xFF0A0F14))
        ) {
            val w = size.width
            val h = size.height
            val segs = 14
            val gap = 2f
            val segH = ((h - gap * (segs - 1)) / segs).coerceAtLeast(2f)
            val litCount = (value.coerceIn(0f, 1f) * segs).toInt()
            for (s in 0 until segs) {
                val y = if (isDownwardGr) {
                    s * (segH + gap)
                } else {
                    h - (s + 1) * segH - s * gap
                }
                val lit = s < litCount
                val segColor = if (isDownwardGr) {
                    if (s >= segs - 4) RCOMP_GR_RED else RCOMP_GR_ORANGE
                } else {
                    when {
                        s >= segs - 2 -> RCOMP_GR_RED
                        s >= segs - 5 -> RCOMP_METER_YELLOW
                        else -> RCOMP_METER_GREEN
                    }
                }
                drawRoundRect(
                    color = if (lit) segColor else Color.White.copy(alpha = 0.08f),
                    topLeft = Offset(1f, y),
                    size = Size(w - 2f, segH),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
        }
        Text(
            text = label,
            fontSize = 7.sp,
            fontWeight = FontWeight.Bold,
            color = if (isDownwardGr) RCOMP_GR_ORANGE else Color(0xFF94A3B8)
        )
    }
}

@Composable
private fun RCompModePill(
    modifier: Modifier,
    label: String,
    subLabel: String,
    active: Boolean,
    accentColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) accentColor.copy(alpha = 0.22f) else Color(0xFF1F252D))
            .border(1.dp, if (active) accentColor.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f), RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = "$subLabel $label" }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = subLabel,
                fontSize = 7.sp,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1
            )
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = if (active) accentColor else Color(0xFFCBD5E1),
                maxLines = 1
            )
        }
    }
}
