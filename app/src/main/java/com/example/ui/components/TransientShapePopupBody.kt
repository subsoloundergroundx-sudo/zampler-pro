package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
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

private val TRN_MINT = Color(0xFF00F0B5)
private val TRN_AMBER = Color(0xFFFFB020)
private val TRN_CYAN = Color(0xFF38BDF8)
private val TRN_BG = Color(0xFF0B1117)

/**
 * TransientShape — dual-envelope transient/sustain shaper with real-time
 * scrolling oscilloscope visualizer (pre-allocated ring buffers, zero GC inside onDraw).
 */
@Composable
fun TransientShapePopupBody(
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
    val plugin = MixerPluginId.TRANSIENT_SHAPE

    val pAttack = slot.params.getOrElse(0) { 0.50f }
    val pSustain = slot.params.getOrElse(1) { 0.50f }
    val pSpeed = slot.params.getOrElse(2) { 0.40f }
    val pFocus = slot.params.getOrElse(3) { 0.50f }
    val pClip = slot.params.getOrElse(4) { 0.35f }
    val pMix = slot.params.getOrElse(5) { 1.00f }
    val pOut = slot.params.getOrElse(6) { 0.50f }

    // Pre-allocated ring buffers for smooth zero-allocation oscilloscope drawing
    val historyLen = 64
    val inHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val trnHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val susHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val deltaHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) { 0.5f } }
    var writeHead by remember(channelIndex, slotIndex) { mutableIntStateOf(0) }
    var liveTrn by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveSus by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveDeltaDb by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var tick by remember(channelIndex, slotIndex) { mutableIntStateOf(0) }

    val trnPath = remember { Path() }
    val susPath = remember { Path() }
    val deltaPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            val idx = writeHead % historyLen
            if (isEngineRunning && !slot.bypassed) {
                val m = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
                val inPk = m.getOrElse(0) { 0f }.coerceIn(0f, 1.4f)
                val trn = m.getOrElse(2) { 0f }.coerceIn(0f, 1f)
                val sus = m.getOrElse(3) { 0f }.coerceIn(0f, 1f)
                val dNorm = m.getOrElse(4) { 0.5f }.coerceIn(0f, 1f)
                inHist[idx] = inPk
                trnHist[idx] = trn
                susHist[idx] = sus
                deltaHist[idx] = dNorm
                liveTrn = trn
                liveSus = sus
                liveDeltaDb = (dNorm - 0.5f) * 36f
            } else {
                inHist[idx] = 0f
                trnHist[idx] = 0f
                susHist[idx] = 0f
                deltaHist[idx] = 0.5f
                liveTrn *= 0.78f
                liveSus *= 0.78f
                liveDeltaDb *= 0.78f
            }
            writeHead = (idx + 1) % historyLen
            tick++
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !slot.bypassed))
        }
    }

    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
    val knobSize = if (isNarrow) 42.dp else if (isExpanded) 50.dp else 46.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_transient_shape_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live Scrolling Transient / Sustain Oscilloscope
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isExpanded) 136.dp else 112.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(TRN_BG)
                .border(1.dp, v.borderColor, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 6.dp)) {
                val _t = tick
                val w = size.width
                val h = size.height
                val midY = h * 0.5f
                val stepX = w / (historyLen - 1).coerceAtLeast(1)

                // Zero reference center line
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1f,
                    pathEffect = dashEffect
                )

                trnPath.reset()
                susPath.reset()
                deltaPath.reset()

                for (i in 0 until historyLen) {
                    val sampleIdx = (writeHead + i) % historyLen
                    val x = i * stepX
                    val inAmp = (inHist[sampleIdx] / 1.25f).coerceIn(0f, 1f) * (h * 0.44f)
                    if (inAmp > 1.5f) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.18f),
                            start = Offset(x, midY - inAmp),
                            end = Offset(x, midY + inAmp),
                            strokeWidth = 2.2f
                        )
                    }

                    val tY = h - trnHist[sampleIdx] * (h * 0.85f)
                    val sY = h - susHist[sampleIdx] * (h * 0.72f)
                    val dY = midY - (deltaHist[sampleIdx] - 0.5f) * (h * 0.86f)
                    if (i == 0) {
                        trnPath.moveTo(x, tY)
                        susPath.moveTo(x, sY)
                        deltaPath.moveTo(x, dY)
                    } else {
                        trnPath.lineTo(x, tY)
                        susPath.lineTo(x, sY)
                        deltaPath.lineTo(x, dY)
                    }
                }

                // Sustain body trace (amber)
                drawPath(path = susPath, color = TRN_AMBER.copy(alpha = 0.78f), style = Stroke(width = 1.8.dp.toPx()))
                // Transient spike trace (mint)
                drawPath(path = trnPath, color = TRN_MINT, style = Stroke(width = 2.2.dp.toPx()))
                // Applied gain-delta curve (cyan)
                drawPath(path = deltaPath, color = TRN_CYAN.copy(alpha = 0.9f), style = Stroke(width = 1.6.dp.toPx()))
            }

            // Legend top-left
            Row(
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("ATK", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = TRN_MINT)
                Text("SUS", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = TRN_AMBER)
                Text("GAIN", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = TRN_CYAN)
            }

            // Live gain delta badge top-right
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "%+.1fdB".format(liveDeltaDb),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = if (liveTrn > 0.05f || liveSus > 0.05f) TRN_MINT else v.textSecondary
                )
            }
        }

        // Detector Focus Pills: [LOW] [FULL] [HIGH]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0.0f to "LOW PUNCH", 0.5f to "FULL BAND", 1.0f to "HI SNAP").forEach { (norm, label) ->
                val selected = kotlin.math.abs(pFocus - norm) < 0.24f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (selected) TRN_MINT.copy(alpha = 0.20f) else v.bgPanelElevated)
                        .border(1.dp, if (selected) TRN_MINT else v.borderColor, RoundedCornerShape(7.dp))
                        .clickable {
                            onParamDrag(3, norm)
                            onParamCommit(3, norm)
                        }
                        .testTag("popup_trn_focus_${label.lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (selected) TRN_MINT else v.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Row 1: ATTACK | SUSTAIN | SPEED
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(0 to pAttack, 1 to pSustain, 2 to pSpeed).forEach { (pIdx, curVal) ->
                val spec = plugin.params[pIdx]
                val accent = when (pIdx) {
                    0 -> TRN_MINT
                    1 -> TRN_AMBER
                    else -> TRN_CYAN
                }
                ParamKnob(
                    paramId = -1,
                    label = spec.name,
                    valueRange = 0f..1f,
                    initial = curVal,
                    defaultValue = spec.defaultNorm,
                    displayFormatter = spec.formatter,
                    accentColor = accent,
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag TRN SHAPE ${spec.name}",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = pIdx,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = curVal,
                        colorHex = 0xFF00F0B5L
                    ),
                    onCustomChange = { nv -> onParamDrag(pIdx, nv) },
                    onValueChangeFinished = { nv -> onParamCommit(pIdx, nv) }
                )
            }
        }

        // Row 2: CLIP | MIX | OUT
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf(4 to pClip, 5 to pMix, 6 to pOut).forEach { (pIdx, curVal) ->
                val spec = plugin.params[pIdx]
                ParamKnob(
                    paramId = -1,
                    label = spec.name,
                    valueRange = 0f..1f,
                    initial = curVal,
                    defaultValue = spec.defaultNorm,
                    displayFormatter = spec.formatter,
                    accentColor = if (pIdx == 4) Color(0xFFFF7A2F) else v.textSecondary,
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag TRN SHAPE ${spec.name}",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = pIdx,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = curVal,
                        colorHex = 0xFF00F0B5L
                    ),
                    onCustomChange = { nv -> onParamDrag(pIdx, nv) },
                    onValueChangeFinished = { nv -> onParamCommit(pIdx, nv) }
                )
            }
        }
    }
}
