package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.core.AppDispatchers
import com.example.core.PerformanceScheduler
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ln

/**
 * Compact, mobile-first iZotope Ozone Exciter-inspired 3-band harmonic exciter popup.
 * Features:
 *  - Real-time 64-bin Pre/Post FFT spectrum reusing the lock-free C++ monitor ring
 *  - 3 color-coded live bands (LOW amber, MID cyan, HIGH magenta) whose color intensity reacts
 *    dynamically to drive & harmonic energy across Stereo, Mid, Side, or independent M/S modes
 *  - Switchable MIN (zero-latency LR4) / LIN (31-tap linear-phase FIR) crossover
 *  - 7 saturation algorithms: WARM, ANALOG, TAPE, TUBE, TRIODE, DIODE, DUAL TRIODE
 */
@Composable
fun ExciterXPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.EXCITER_X
    val v = LocalPadForgeVisuals.current
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"

    var selectedBand by remember(channelIndex, slotIndex) { mutableIntStateOf(1) } // Default MID

    val xovLoNorm = slot.params.getOrElse(0) { plugin.params[0].defaultNorm }
    val xovHiNorm = slot.params.getOrElse(1) { plugin.params[1].defaultNorm }
    val isLinearPhase = slot.params.getOrElse(2) { 0f } >= 0.5f
    val routeIdx = exciterXRouteIndex(slot.params.getOrElse(3) { 0f })
    val globalMix = slot.params.getOrElse(4) { 1f }
    val outGain = slot.params.getOrElse(5) { 0.5f }

    val loHz = exciterXLoFreqFromNorm(xovLoNorm)
    val hiHz = exciterXHiFreqFromNorm(xovHiNorm).coerceAtLeast(loHz * 1.45f)

    // Activate lock-free C++ FFT monitor ring while popup is visible
    DisposableEffect(channelIndex, slotIndex) {
        PerformanceScheduler.setPopupBoostActive(true)
        if (NativeEngine.isAvailable) {
            NativeEngine.setMixerEqMonitorSlot(channelIndex, slotIndex)
        }
        onDispose {
            PerformanceScheduler.setPopupBoostActive(false)
            if (NativeEngine.isAvailable) {
                NativeEngine.setMixerEqMonitorSlot(-1, -1)
            }
        }
    }

    // Pre-allocated telemetry buffers (zero per-frame heap allocation)
    val preSpec = remember { FloatArray(64) }
    val postSpec = remember { FloatArray(64) }
    val midRms3 = remember { FloatArray(3) }
    val sideRms3 = remember { FloatArray(3) }
    val excite3 = remember { FloatArray(3) }
    val rawTelemetry = remember { FloatArray(138) }
    var stereoRatio by remember { mutableFloatStateOf(0f) }
    var meterTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            if (isEngineRunning && !slot.bypassed && NativeEngine.isAvailable) {
                val ok = withContext(AppDispatchers.Telemetry) {
                    NativeEngine.readMixerEqTelemetry(rawTelemetry)
                }
                if (ok) {
                    applySpectrumBallistics(preSpec, rawTelemetry, targetOffset = 0, dtSec = 0.028f)
                    applySpectrumBallistics(postSpec, rawTelemetry, targetOffset = 64, dtSec = 0.028f)
                    for (b in 0 until 3) {
                        val m = rawTelemetry[128 + b].coerceIn(0f, 1.5f)
                        val s = rawTelemetry[131 + b].coerceIn(0f, 1.5f)
                        val ex = rawTelemetry[134 + b].coerceIn(0f, 1f)
                        midRms3[b] += (m - midRms3[b]) * 0.45f
                        sideRms3[b] += (s - sideRms3[b]) * 0.45f
                        excite3[b] += (ex - excite3[b]) * 0.48f
                    }
                    stereoRatio = rawTelemetry[137].coerceIn(0f, 1f)
                }
            } else {
                for (i in 0 until 64) {
                    preSpec[i] *= 0.80f
                    postSpec[i] *= 0.80f
                }
                for (b in 0 until 3) {
                    midRms3[b] *= 0.78f
                    sideRms3[b] *= 0.78f
                    excite3[b] *= 0.76f
                }
                stereoRatio *= 0.80f
            }
            meterTick++
            delay(if (isEngineRunning && !slot.bypassed) 28L else 80L)
        }
    }

    val bandBase = 6 + selectedBand * 6
    val bandColor = EXCITER_X_BAND_COLORS[selectedBand]
    val bandDrive = slot.params.getOrElse(bandBase + 0) { plugin.params[bandBase + 0].defaultNorm }
    val bandSatNorm = slot.params.getOrElse(bandBase + 1) { plugin.params[bandBase + 1].defaultNorm }
    val bandSatIdx = exciterXSatIndex(bandSatNorm)
    val bandMix = slot.params.getOrElse(bandBase + 2) { plugin.params[bandBase + 2].defaultNorm }
    val bandBal = slot.params.getOrElse(bandBase + 3) { plugin.params[bandBase + 3].defaultNorm }
    val bandDrvM = slot.params.getOrElse(bandBase + 4) { plugin.params[bandBase + 4].defaultNorm }
    val bandDrvS = slot.params.getOrElse(bandBase + 5) { plugin.params[bandBase + 5].defaultNorm }

    // Reusable paths & strokes (avoid allocations inside Canvas.onDraw)
    val prePath = remember { Path() }
    val postPath = remember { Path() }
    val fillPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val gridColor = v.borderColor.copy(alpha = 0.25f)
    val preStrokeColor = v.textSecondary.copy(alpha = 0.42f)
    val specHeight = if (isExpanded) 172.dp else 130.dp

    @Suppress("UNUSED_VARIABLE")
    val tickRead = meterTick

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(v.bgPanelDeep)
            .border(1.dp, v.borderColor.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("popup_exciter_x_body"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 1. Compact Header Strip: [EXCITER X + Stereo%] [MIN/LIN] [ST/MID/SIDE/M/S]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.padding(end = 6.dp)) {
                Text(
                    text = "EXCITER X",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    letterSpacing = 1.1.sp,
                    color = bandColor
                )
                Text(
                    text = "S:${(stereoRatio * 100f).toInt()}% • ${if (isLinearPhase) "FIR 31" else "LR4"}",
                    fontFamily = v.bodyFont,
                    fontSize = 8.sp,
                    color = v.textSecondary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Phase mode toggle (MIN / LIN)
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isLinearPhase) v.accentPrimary.copy(alpha = 0.22f) else v.bgPanel)
                        .border(1.dp, if (isLinearPhase) v.accentPrimary else v.borderColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onParamCommit(2, if (isLinearPhase) 0f else 1f) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .semantics { contentDescription = "Toggle crossover phase mode" }
                        .testTag("exciter_x_phase_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLinearPhase) "LIN" else "MIN",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isLinearPhase) v.accentPrimary else v.textPrimary
                    )
                }

                // Routing selector (ST / MID / SIDE / M/S)
                EXCITER_X_ROUTE_LABELS.forEachIndexed { idx, label ->
                    val selected = idx == routeIdx
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (selected) bandColor.copy(alpha = 0.24f) else v.bgPanel)
                            .border(1.dp, if (selected) bandColor else v.borderColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                            .clickable { onParamCommit(3, idx / 3f) }
                            .padding(horizontal = if (isNarrow) 5.dp else 7.dp, vertical = 5.dp)
                            .semantics { contentDescription = "Exciter X routing $label" }
                            .testTag("exciter_x_route_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) bandColor else v.textSecondary
                        )
                    }
                }
            }
        }

        // 2. Live 3-Band Reactive FFT Spectrum + Draggable Crossover Lines
        var draggingXov by remember { mutableIntStateOf(-1) } // 0 = LO, 1 = HI
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(specHeight)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xFF070A0F))
                .border(1.dp, v.borderColor.copy(alpha = 0.55f), RoundedCornerShape(7.dp))
                .pointerInput(loHz, hiHz) {
                    detectTapGestures { offset ->
                        if (size.width <= 0) return@detectTapGestures
                        val normX = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                        val loX = freqToLogNorm(loHz)
                        val hiX = freqToLogNorm(hiHz)
                        selectedBand = when {
                            normX < loX -> 0
                            normX < hiX -> 1
                            else -> 2
                        }
                    }
                }
                .pointerInput(loHz, hiHz) {
                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            if (size.width <= 0) return@detectHorizontalDragGestures
                            val nx = start.x / size.width.toFloat()
                            val loX = freqToLogNorm(loHz)
                            val hiX = freqToLogNorm(hiHz)
                            val dLo = abs(nx - loX)
                            val dHi = abs(nx - hiX)
                            draggingXov = when {
                                dLo < 0.08f && dLo <= dHi -> 0
                                dHi < 0.08f -> 1
                                else -> -1
                            }
                        },
                        onDragEnd = {
                            if (draggingXov == 0) onParamCommit(0, xovLoNorm)
                            else if (draggingXov == 1) onParamCommit(1, xovHiNorm)
                            draggingXov = -1
                        },
                        onDragCancel = { draggingXov = -1 },
                        onHorizontalDrag = { change, _ ->
                            if (draggingXov < 0 || size.width <= 0) return@detectHorizontalDragGestures
                            change.consume()
                            val nx = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            val hz = logNormToFreq(nx)
                            if (draggingXov == 0) {
                                onParamDrag(0, exciterXLoNormFromFreq(hz.coerceAtMost(hiHz / 1.5f)))
                            } else {
                                onParamDrag(1, exciterXHiNormFromFreq(hz.coerceAtLeast(loHz * 1.5f)))
                            }
                        }
                    )
                }
                .testTag("exciter_x_fft_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val xLo = freqToLogNorm(loHz) * w
                val xHi = freqToLogNorm(hiHz) * w

                // Reactive colored band washes (intensity grows with Drive + live harmonic energy)
                val bandEdges = floatArrayOf(0f, xLo, xHi, w)
                for (b in 0 until 3) {
                    val base = 6 + b * 6
                    val drvEff = if (routeIdx == 3) {
                        maxOf(
                            slot.params.getOrElse(base + 4) { 0f },
                            slot.params.getOrElse(base + 5) { 0f }
                        )
                    } else {
                        slot.params.getOrElse(base + 0) { 0f }
                    }
                    val glow = exciterXBandGlowIntensity(drvEff, excite3[b], b == selectedBand)
                    val bCol = EXCITER_X_BAND_COLORS[b]
                    val left = bandEdges[b]
                    val bw = (bandEdges[b + 1] - left).coerceAtLeast(1f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(bCol.copy(alpha = glow * 0.52f), bCol.copy(alpha = glow * 0.08f)),
                            startY = h,
                            endY = 0f
                        ),
                        topLeft = Offset(left, 0f),
                        size = Size(bw, h)
                    )
                    // Top accent meter strip per band (live Mid / Side glow)
                    val mLevel = midRms3[b].coerceIn(0f, 1f)
                    val sLevel = sideRms3[b].coerceIn(0f, 1f)
                    val meterFrac = when (routeIdx) {
                        1 -> mLevel
                        2 -> sLevel
                        else -> maxOf(mLevel, sLevel)
                    }
                    drawRect(
                        color = bCol.copy(alpha = (0.35f + glow * 0.65f).coerceIn(0f, 1f)),
                        topLeft = Offset(left, 0f),
                        size = Size(bw, (3.dp.toPx() + meterFrac * 4.dp.toPx()))
                    )
                    if (b == selectedBand) {
                        drawRect(
                            color = bCol.copy(alpha = 0.72f),
                            topLeft = Offset(left + 1f, 1f),
                            size = Size((bw - 2f).coerceAtLeast(1f), h - 2f),
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }

                // Subtle dB & octave grid
                for (i in 1..3) {
                    val y = h * (i / 4f)
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                }

                // Real-time Pre & Post FFT curves (zero allocation)
                prePath.reset()
                postPath.reset()
                fillPath.reset()
                val stepX = w / 63f
                for (i in 0 until 64) {
                    val x = i * stepX
                    val yPre = h - (preSpec[i].coerceIn(0f, 1f) * (h * 0.88f))
                    val yPost = h - (postSpec[i].coerceIn(0f, 1f) * (h * 0.88f))
                    if (i == 0) {
                        prePath.moveTo(x, yPre)
                        postPath.moveTo(x, yPost)
                        fillPath.moveTo(x, h)
                        fillPath.lineTo(x, yPost)
                    } else {
                        prePath.lineTo(x, yPre)
                        postPath.lineTo(x, yPost)
                        fillPath.lineTo(x, yPost)
                    }
                }
                fillPath.lineTo(w, h)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    path = prePath,
                    color = preStrokeColor,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dashEffect)
                )
                drawPath(
                    path = postPath,
                    color = Color.White.copy(alpha = 0.90f),
                    style = Stroke(width = 1.8.dp.toPx())
                )

                // Draggable crossover vertical markers
                drawLine(Color(0xFFFFD54F).copy(alpha = 0.8f), Offset(xLo, 0f), Offset(xLo, h), strokeWidth = 1.5.dp.toPx())
                drawLine(Color(0xFFE040FB).copy(alpha = 0.8f), Offset(xHi, 0f), Offset(xHi, h), strokeWidth = 1.5.dp.toPx())
                drawRoundRect(
                    color = Color(0xFFFFD54F),
                    topLeft = Offset(xLo - 5.dp.toPx(), h * 0.42f),
                    size = Size(10.dp.toPx(), 18.dp.toPx()),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawRoundRect(
                    color = Color(0xFFE040FB),
                    topLeft = Offset(xHi - 5.dp.toPx(), h * 0.42f),
                    size = Size(10.dp.toPx(), 18.dp.toPx()),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            // Compact crossover freq micro labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("20Hz", fontSize = 7.5.sp, color = Color.White.copy(alpha = 0.45f))
                Text(formatProEqFreq(loHz), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD54F))
                Text(formatProEqFreq(hiHz), fontSize = 7.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFFE040FB))
                Text("20k", fontSize = 7.5.sp, color = Color.White.copy(alpha = 0.45f))
            }
        }

        // 3. Band Selector Strip (LOW / MID / HIGH) with live reactive color glow
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            for (b in 0 until 3) {
                val bCol = EXCITER_X_BAND_COLORS[b]
                val isSel = b == selectedBand
                val base = 6 + b * 6
                val bDrv = if (routeIdx == 3) {
                    maxOf(slot.params.getOrElse(base + 4) { 0f }, slot.params.getOrElse(base + 5) { 0f })
                } else {
                    slot.params.getOrElse(base + 0) { 0f }
                }
                val glow = exciterXBandGlowIntensity(bDrv, excite3[b], isSel)
                val bSatShort = EXCITER_X_SAT_SHORT_LABELS[exciterXSatIndex(slot.params.getOrElse(base + 1) { 0f })]
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(bCol.copy(alpha = if (isSel) (0.20f + glow * 0.25f) else (0.06f + glow * 0.14f)))
                        .border(if (isSel) 1.5.dp else 1.dp, bCol.copy(alpha = if (isSel) 0.95f else 0.45f), RoundedCornerShape(6.dp))
                        .clickable { selectedBand = b }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("exciter_x_band_$b"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(bCol.copy(alpha = (0.45f + glow * 0.55f).coerceIn(0f, 1f)))
                        )
                        Text(
                            text = EXCITER_X_BAND_NAMES[b],
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = if (isSel) Color.White else bCol
                        )
                    }
                    Text(
                        text = "$bSatShort ${(bDrv * 100f).toInt()}%",
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = bCol
                    )
                }
            }
        }

        // 4. 7 Saturation Mode Chips (scroll-safe on narrow phones)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            EXCITER_X_SAT_SHORT_LABELS.forEachIndexed { idx, shortLbl ->
                val isSel = idx == bandSatIdx
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSel) bandColor.copy(alpha = 0.26f) else v.bgPanel)
                        .border(1.dp, if (isSel) bandColor else v.borderColor.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                        .clickable { onParamCommit(bandBase + 1, idx / 6f) }
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                        .semantics { contentDescription = "Saturation mode ${EXCITER_X_SAT_LABELS[idx]}" }
                        .testTag("exciter_x_sat_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shortLbl,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isSel) bandColor else v.textSecondary
                    )
                }
            }
        }

        // 5. Compact Knobs Row (adapts seamlessly to ST/MID/SIDE vs independent M/S mode)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(7.dp))
                .background(v.bgPanel.copy(alpha = 0.65f))
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val knobSize = if (isNarrow) 38.dp else 44.dp
            if (routeIdx == 3) {
                // Independent Mid & Side Drive controls per band
                ParamKnob(
                    paramId = -1,
                    label = "MID DRV",
                    valueRange = 0f..1f,
                    initial = bandDrvM,
                    defaultValue = plugin.params[bandBase + 4].defaultNorm,
                    displayFormatter = { "%.0f%%".format(it * 100f) },
                    accentColor = bandColor,
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag EXC ${EXCITER_X_BAND_NAMES[selectedBand]} MID DRV",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = bandBase + 4,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = bandDrvM,
                        colorHex = 0xFF00E5FFL
                    ),
                    onCustomChange = { onParamDrag(bandBase + 4, it) },
                    onValueChangeFinished = { onParamCommit(bandBase + 4, it) }
                )
                ParamKnob(
                    paramId = -1,
                    label = "SIDE DRV",
                    valueRange = 0f..1f,
                    initial = bandDrvS,
                    defaultValue = plugin.params[bandBase + 5].defaultNorm,
                    displayFormatter = { "%.0f%%".format(it * 100f) },
                    accentColor = Color(0xFFE040FB),
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag EXC ${EXCITER_X_BAND_NAMES[selectedBand]} SIDE DRV",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = bandBase + 5,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = bandDrvS,
                        colorHex = 0xFFE040FBL
                    ),
                    onCustomChange = { onParamDrag(bandBase + 5, it) },
                    onValueChangeFinished = { onParamCommit(bandBase + 5, it) }
                )
            } else {
                ParamKnob(
                    paramId = -1,
                    label = "DRIVE",
                    valueRange = 0f..1f,
                    initial = bandDrive,
                    defaultValue = plugin.params[bandBase + 0].defaultNorm,
                    displayFormatter = { "%.0f%%".format(it * 100f) },
                    accentColor = bandColor,
                    sizeDp = knobSize,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag EXC ${EXCITER_X_BAND_NAMES[selectedBand]} DRV",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = bandBase + 0,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = bandDrive,
                        colorHex = 0xFF00E5FFL
                    ),
                    onCustomChange = { onParamDrag(bandBase + 0, it) },
                    onValueChangeFinished = { onParamCommit(bandBase + 0, it) }
                )
                ParamKnob(
                    paramId = -1,
                    label = "M/S BAL",
                    valueRange = 0f..1f,
                    initial = bandBal,
                    defaultValue = 0.5f,
                    displayFormatter = { exciterXBalanceLabel(it) },
                    accentColor = bandColor,
                    sizeDp = knobSize,
                    onCustomChange = { onParamDrag(bandBase + 3, it) },
                    onValueChangeFinished = { onParamCommit(bandBase + 3, it) }
                )
            }

            ParamKnob(
                paramId = -1,
                label = "BAND MIX",
                valueRange = 0f..1f,
                initial = bandMix,
                defaultValue = plugin.params[bandBase + 2].defaultNorm,
                displayFormatter = { "%.0f%%".format(it * 100f) },
                accentColor = bandColor,
                sizeDp = knobSize,
                onCustomChange = { onParamDrag(bandBase + 2, it) },
                onValueChangeFinished = { onParamCommit(bandBase + 2, it) }
            )
            ParamKnob(
                paramId = -1,
                label = "MIX",
                valueRange = 0f..1f,
                initial = globalMix,
                defaultValue = 1f,
                displayFormatter = { "%.0f%%".format(it * 100f) },
                accentColor = v.accentSecondary,
                sizeDp = knobSize,
                onCustomChange = { onParamDrag(4, it) },
                onValueChangeFinished = { onParamCommit(4, it) }
            )
            ParamKnob(
                paramId = -1,
                label = "OUT",
                valueRange = 0f..1f,
                initial = outGain,
                defaultValue = 0.5f,
                displayFormatter = { "%+.1fdB".format((it - 0.5f) * 24f) },
                accentColor = v.accentPrimary,
                sizeDp = knobSize,
                onCustomChange = { onParamDrag(5, it) },
                onValueChangeFinished = { onParamCommit(5, it) }
            )
        }
    }
}

private fun freqToLogNorm(hz: Float): Float =
    (ln(hz.coerceIn(20f, 20000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)

private fun logNormToFreq(norm: Float): Float =
    (20.0 * Math.pow(1000.0, norm.coerceIn(0f, 1f).toDouble())).toFloat()
