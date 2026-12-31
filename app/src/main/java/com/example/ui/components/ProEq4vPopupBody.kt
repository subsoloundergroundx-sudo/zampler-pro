package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.withFrameNanos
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
import kotlin.math.hypot

/**
 * FabFilter Pro-Q 3-inspired floating touch EQ with Mid/Side per-band processing,
 * real-time 1024-pt Radix-2 FFT analyzer, and live dynamic Resonance Suppression.
 */
@Composable
fun ProEq4vPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.PRO_EQ_4V
    val v = LocalPadForgeVisuals.current
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"

    // Read synced defaults from slot.params (length up to 24)
    val bandFreqs = remember(channelIndex, slotIndex) { FloatArray(4) }
    val bandGains = remember(channelIndex, slotIndex) { FloatArray(4) }
    val bandQs = remember(channelIndex, slotIndex) { FloatArray(4) }
    val bandMs = remember(channelIndex, slotIndex) { FloatArray(4) }
    val bandShapes = remember(channelIndex, slotIndex) { FloatArray(4) }

    var paramRev by remember { mutableIntStateOf(0) }
    var selectedBand by remember { mutableIntStateOf(1) }
    var isDraggingNode by remember { mutableStateOf(false) }

    // Keep local drag arrays synchronized when slot.params changes externally (reset/load)
    LaunchedEffect(slot.params) {
        if (!isDraggingNode) {
            for (b in 0 until 4) {
                bandFreqs[b] = slot.params.getOrElse(b * 4 + 0) { plugin.params[b * 4 + 0].defaultNorm }
                bandGains[b] = slot.params.getOrElse(b * 4 + 1) { plugin.params[b * 4 + 1].defaultNorm }
                bandQs[b] = slot.params.getOrElse(b * 4 + 2) { plugin.params[b * 4 + 2].defaultNorm }
                bandMs[b] = slot.params.getOrElse(b * 4 + 3) { plugin.params[b * 4 + 3].defaultNorm }
                bandShapes[b] = slot.params.getOrElse(16 + b) { plugin.params[16 + b].defaultNorm }
            }
            paramRev++
        }
    }

    var resAmt by remember(channelIndex, slotIndex, slot.params) {
        mutableFloatStateOf(slot.params.getOrElse(20) { plugin.params[20].defaultNorm })
    }
    var resSens by remember(channelIndex, slotIndex, slot.params) {
        mutableFloatStateOf(slot.params.getOrElse(21) { plugin.params[21].defaultNorm })
    }
    var outGain by remember(channelIndex, slotIndex, slot.params) {
        mutableFloatStateOf(slot.params.getOrElse(22) { plugin.params[22].defaultNorm })
    }
    var monitorNorm by remember(channelIndex, slotIndex, slot.params) {
        mutableFloatStateOf(slot.params.getOrElse(23) { plugin.params[23].defaultNorm })
    }

    // Activate lock-free C++ FFT monitor ring & high-priority scheduler boost while popup is visible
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

    // Real-time FFT & resonance telemetry locked to display refresh (60/90/120Hz via withFrameNanos)
    val preSpec = remember { FloatArray(64) }
    val postSpec = remember { FloatArray(64) }
    val peakHoldSpec = remember { FloatArray(64) }
    val resCutDb6 = remember { FloatArray(6) }
    val rawTelemetry = remember { FloatArray(138) }
    val meterTick = remember { mutableIntStateOf(0) }
    val curveTick = remember { mutableIntStateOf(0) }
    var midRms by remember { mutableFloatStateOf(0f) }
    var sideRms by remember { mutableFloatStateOf(0f) }
    var totalSupDb by remember { mutableFloatStateOf(0f) }
    var lastSlowHudNs by remember { mutableStateOf(0L) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        var lastNanos = withFrameNanos { it }
        while (isActive) {
            if (isEngineRunning && !slot.bypassed && NativeEngine.isAvailable) {
                val nowNanos = withFrameNanos { it }
                val dtSec = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                lastNanos = nowNanos
                val ok = withContext(AppDispatchers.Telemetry) {
                    NativeEngine.readMixerEqTelemetry(rawTelemetry)
                }
                if (ok) {
                    applySpectrumBallistics(preSpec, rawTelemetry, targetOffset = 0, dtSec = dtSec)
                    applySpectrumBallistics(postSpec, rawTelemetry, targetOffset = 64, dtSec = dtSec)
                    val holdDrop = dtSec * 0.24f
                    for (i in 0 until 64) {
                        val p = postSpec[i]
                        peakHoldSpec[i] = if (p >= peakHoldSpec[i]) p else (peakHoldSpec[i] - holdDrop).coerceAtLeast(p)
                    }
                    for (r in 0 until 6) {
                        val tgt = rawTelemetry[128 + r]
                        resCutDb6[r] += (tgt - resCutDb6[r]) * 0.55f
                        if (abs(resCutDb6[r]) < 0.04f) resCutDb6[r] = 0f
                    }
                    // Throttle text/bar HUD recomposition (~20Hz) while Canvas FFT runs at full 60/120Hz!
                    if (nowNanos - lastSlowHudNs >= 50_000_000L) {
                        lastSlowHudNs = nowNanos
                        midRms = rawTelemetry[134].coerceIn(0f, 1.5f)
                        sideRms = rawTelemetry[135].coerceIn(0f, 1.5f)
                        totalSupDb = rawTelemetry[136].coerceIn(0f, 18f)
                    }
                    meterTick.intValue++
                }
            } else {
                var anyActive = false
                for (i in 0 until 64) {
                    preSpec[i] *= 0.80f
                    postSpec[i] *= 0.80f
                    peakHoldSpec[i] *= 0.84f
                    if (peakHoldSpec[i] > 0.002f || preSpec[i] > 0.002f) anyActive = true
                }
                for (r in 0 until 6) {
                    resCutDb6[r] *= 0.78f
                    if (abs(resCutDb6[r]) > 0.05f) anyActive = true
                }
                if (midRms > 0.002f) midRms *= 0.80f else midRms = 0f
                if (sideRms > 0.002f) sideRms *= 0.80f else sideRms = 0f
                if (totalSupDb > 0.05f) totalSupDb *= 0.78f else totalSupDb = 0f
                if (anyActive) meterTick.intValue++
                delay(45L)
            }
        }
    }

    val eqBg = v.bgPanelDeep
    val eqBorder = v.borderColor
    val goldCurve = v.accentPrimary
    val resPurple = v.accentRecord
    val fftPostColor = v.accentSecondary
    val dashedEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }
    val dottedEffect = remember { PathEffect.dashPathEffect(floatArrayOf(3f, 5f), 0f) }
    val prePath = remember { Path() }
    val preFill = remember { Path() }
    val postPath = remember { Path() }
    val postFill = remember { Path() }
    val peakPath = remember { Path() }
    val compositeStroke = remember { Path() }
    val compositeFill = remember { Path() }
    val resTop = remember { Path() }
    val resFill = remember { Path() }
    val selectedBandPath = remember { Path() }
    val selectedBandFill = remember { Path() }
    val staticYBuf = remember { FloatArray(113) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_pro_eq_4v_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Top Strip: Live Mid/Side Monitor Audition + Balance Meter + Suppression Peak
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                val modes = listOf("ST" to 0f, "MID" to 0.5f, "SIDE" to 1f)
                modes.forEach { (lbl, normVal) ->
                    val isSel = proEqMsLabel(monitorNorm) == lbl
                    val chipAccent = when (lbl) {
                        "MID" -> Color(0xFF4FC3F7)
                        "SIDE" -> Color(0xFFCE93D8)
                        else -> goldCurve
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) chipAccent else v.bgPrimary)
                            .border(1.dp, if (isSel) chipAccent else eqBorder, RoundedCornerShape(6.dp))
                            .clickable {
                                monitorNorm = normVal
                                onParamDrag(23, normVal)
                                onParamCommit(23, normVal)
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("pro_eq_mon_${lbl.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (isSel) Color.Black else v.textPrimary
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = if (totalSupDb > 0.1f && !slot.bypassed) "RES -%.1fdB".format(totalSupDb) else "RES IDLE",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = if (totalSupDb > 0.1f && !slot.bypassed) resPurple else v.textSecondary
                )
                // Compact M/S ratio meter bar
                val msTotal = (midRms + sideRms).coerceAtLeast(0.001f)
                val sideFrac = (sideRms / msTotal).coerceIn(0f, 1f)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("M", fontFamily = v.bodyFont, fontSize = 7.sp, color = Color(0xFF4FC3F7))
                    Box(
                        modifier = Modifier
                            .width(54.dp)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF4FC3F7).copy(alpha = 0.25f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(1f - sideFrac)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF4FC3F7))
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxWidth(sideFrac)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFFCE93D8))
                        )
                    }
                    Text("S", fontFamily = v.bodyFont, fontSize = 7.sp, color = Color(0xFFCE93D8))
                }
            }
        }

        // 2. Interactive FabFilter Pro-Q 3 Touch Analyzer Canvas
        val graphHeight = if (isExpanded) 216.dp else 166.dp
        var canvasSize by remember { mutableStateOf(IntSize(320, 180)) }

        @Suppress("UNUSED_VARIABLE")
        val rev = paramRev

        val selColor = PRO_EQ_BAND_COLORS[selectedBand.coerceIn(0, 3)]
        val selFreqHz = proEqFreqFromNorm(bandFreqs[selectedBand])
        val selGainDb = proEqGainFromNorm(bandGains[selectedBand])
        val selQ = proEqQFromNorm(bandQs[selectedBand])
        val selMsIdx = proEqMsIndex(bandMs[selectedBand])
        val selShapeIdx = proEqShapeIndex(bandShapes[selectedBand])

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(graphHeight)
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF101622), eqBg, Color(0xFF0A0D14))
                    )
                )
                .border(1.2.dp, eqBorder, RoundedCornerShape(8.dp))
                .onSizeChanged { canvasSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { pos ->
                            val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                            var best = selectedBand
                            var bestDist = Float.MAX_VALUE
                            for (b in 0 until 4) {
                                val bx = bandFreqs[b] * w
                                val by = (0.5f - (proEqGainFromNorm(bandGains[b]) / 42f)) * h
                                val d = hypot(pos.x - bx, pos.y - by)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = b
                                }
                            }
                            selectedBand = best
                        },
                        onDoubleTap = { pos ->
                            val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                            var best = selectedBand
                            var bestDist = Float.MAX_VALUE
                            for (b in 0 until 4) {
                                val bx = bandFreqs[b] * w
                                val by = (0.5f - (proEqGainFromNorm(bandGains[b]) / 42f)) * h
                                val d = hypot(pos.x - bx, pos.y - by)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = b
                                }
                            }
                            selectedBand = best
                            bandGains[best] = 0.5f
                            paramRev++
                            onParamDrag(best * 4 + 1, 0.5f)
                            onParamCommit(best * 4 + 1, 0.5f)
                        }
                    )
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                            var best = selectedBand
                            var bestDist = Float.MAX_VALUE
                            for (b in 0 until 4) {
                                val bx = bandFreqs[b] * w
                                val by = (0.5f - (proEqGainFromNorm(bandGains[b]) / 42f)) * h
                                val d = hypot(start.x - bx, start.y - by)
                                if (d < bestDist) {
                                    bestDist = d
                                    best = b
                                }
                            }
                            selectedBand = best
                            isDraggingNode = true
                        },
                        onDragEnd = {
                            isDraggingNode = false
                            val b = selectedBand
                            paramRev++
                            onParamCommit(b * 4 + 0, bandFreqs[b])
                            onParamCommit(b * 4 + 1, bandGains[b])
                        },
                        onDragCancel = {
                            isDraggingNode = false
                            paramRev++
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = canvasSize.width.toFloat().coerceAtLeast(1f)
                            val h = canvasSize.height.toFloat().coerceAtLeast(1f)
                            val b = selectedBand
                            val nf = (change.position.x / w).coerceIn(0f, 1f)
                            val db = ((0.5f - (change.position.y / h)) * 42f).coerceIn(-18f, 18f)
                            val ng = proEqNormFromGain(db)
                            bandFreqs[b] = nf
                            bandGains[b] = ng
                            // Invalidate ONLY the Canvas draw phase for silky 0-lag finger tracking!
                            curveTick.intValue++
                            if (NativeEngine.isAvailable) {
                                NativeEngine.setMixerSlotParam(channelIndex, slotIndex, b * 4 + 0, nf)
                                NativeEngine.setMixerSlotParam(channelIndex, slotIndex, b * 4 + 1, ng)
                            } else {
                                onParamDrag(b * 4 + 0, nf)
                                onParamDrag(b * 4 + 1, ng)
                            }
                        }
                    )
                }
                .testTag("pro_eq_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Read frame ticks strictly inside draw scope to avoid recomposing knobs/chips!
                @Suppress("UNUSED_VARIABLE")
                val fftFrame = meterTick.intValue
                @Suppress("UNUSED_VARIABLE")
                val dragFrame = curveTick.intValue
                val w = size.width
                val h = size.height
                val zeroY = h * 0.5f
                val maxDbSpan = 21f // +/- 21dB visual viewport (+/-18dB draggable)

                // Horizontal dB Gridlines (+12, +6, 0, -6, -12)
                for (dbLine in listOf(-12f, -6f, 0f, 6f, 12f)) {
                    val y = zeroY - (dbLine / maxDbSpan) * zeroY
                    drawLine(
                        color = if (dbLine == 0f) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (dbLine == 0f) 1.2.dp.toPx() else 1.dp.toPx()
                    )
                }

                // Vertical Log Frequency Gridlines
                for (hz in listOf(50f, 100f, 200f, 500f, 1000f, 2000f, 5000f, 10000f)) {
                    val x = proEqNormFromFreq(hz) * w
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Live Pre-EQ FFT silhouette (subtle warm/neutral reference)
                prePath.reset()
                preFill.reset()
                for (k in 0 until 64) {
                    val x = (k / 63f) * w
                    val y = h - preSpec[k].coerceIn(0f, 1f) * (h * 0.92f)
                    if (k == 0) {
                        prePath.moveTo(x, y)
                        preFill.moveTo(0f, h)
                        preFill.lineTo(x, y)
                    } else {
                        prePath.lineTo(x, y)
                        preFill.lineTo(x, y)
                    }
                }
                preFill.lineTo(w, h)
                preFill.close()
                drawPath(
                    path = preFill,
                    color = v.textPrimary.copy(alpha = 0.08f)
                )
                drawPath(
                    path = prePath,
                    color = v.textPrimary.copy(alpha = 0.24f),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Live Post-EQ FFT spectrum (high-contrast luminous theme accent fill + peak hold)
                postPath.reset()
                postFill.reset()
                peakPath.reset()
                for (k in 0 until 64) {
                    val x = (k / 63f) * w
                    val y = h - postSpec[k].coerceIn(0f, 1f) * (h * 0.92f)
                    val py = h - peakHoldSpec[k].coerceIn(0f, 1f) * (h * 0.92f)
                    if (k == 0) {
                        postPath.moveTo(x, y)
                        peakPath.moveTo(x, py)
                        postFill.moveTo(0f, h)
                        postFill.lineTo(x, y)
                    } else {
                        postPath.lineTo(x, y)
                        peakPath.lineTo(x, py)
                        postFill.lineTo(x, y)
                    }
                }
                postFill.lineTo(w, h)
                postFill.close()
                drawPath(
                    path = postFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            fftPostColor.copy(alpha = if (slot.bypassed) 0.06f else 0.36f),
                            fftPostColor.copy(alpha = if (slot.bypassed) 0.02f else 0.06f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    path = postPath,
                    color = fftPostColor.copy(alpha = if (slot.bypassed) 0.20f else 0.88f),
                    style = Stroke(width = 1.6.dp.toPx())
                )
                drawPath(
                    path = peakPath,
                    color = fftPostColor.copy(alpha = if (slot.bypassed) 0.08f else 0.42f),
                    style = Stroke(width = 1.dp.toPx())
                )

                // Precompute 4 band responses across 112 horizontal samples (smoother high-freq bells, zero alloc)
                val steps = 112
                val resSharp = 3.2f + resSens * 4.5f
                compositeStroke.reset()
                compositeFill.reset()
                resTop.reset()
                resFill.reset()
                selectedBandPath.reset()
                selectedBandFill.reset()
                var anyResActive = false

                for (i in 0..steps) {
                    val frac = i / steps.toFloat()
                    val freq = proEqFreqFromNorm(frac)
                    val x = frac * w

                    var sumDb = 0f
                    var selDb = 0f
                    for (b in 0 until 4) {
                        val bDb = evaluateProEqBandDb(
                            freqHz = freq,
                            bandFreqHz = proEqFreqFromNorm(bandFreqs[b]),
                            gainDb = proEqGainFromNorm(bandGains[b]),
                            qVal = proEqQFromNorm(bandQs[b]),
                            shapeIdx = proEqShapeIndex(bandShapes[b]),
                            bandIdx = b
                        )
                        sumDb += bDb
                        if (b == selectedBand) selDb = bDb
                    }

                    val resDipDb = if (!slot.bypassed && resAmt > 0.01f) {
                        evaluateProEqResSuppressionDb(freq, resCutDb6, resSharp)
                    } else 0f
                    if (resDipDb < -0.1f) anyResActive = true

                    val yStatic = (zeroY - (sumDb / maxDbSpan) * zeroY).coerceIn(2f, h - 2f)
                    staticYBuf[i] = yStatic
                    val yWithRes = (zeroY - ((sumDb + resDipDb) / maxDbSpan) * zeroY).coerceIn(2f, h - 2f)
                    val ySel = (zeroY - (selDb / maxDbSpan) * zeroY).coerceIn(2f, h - 2f)

                    if (i == 0) {
                        compositeStroke.moveTo(x, yStatic)
                        compositeFill.moveTo(x, zeroY)
                        compositeFill.lineTo(x, yStatic)

                        selectedBandPath.moveTo(x, ySel)
                        selectedBandFill.moveTo(x, zeroY)
                        selectedBandFill.lineTo(x, ySel)

                        resTop.moveTo(x, yWithRes)
                        resFill.moveTo(x, yStatic)
                        resFill.lineTo(x, yWithRes)
                    } else {
                        compositeStroke.lineTo(x, yStatic)
                        compositeFill.lineTo(x, yStatic)

                        selectedBandPath.lineTo(x, ySel)
                        selectedBandFill.lineTo(x, ySel)

                        resTop.lineTo(x, yWithRes)
                        resFill.lineTo(x, yWithRes)
                    }
                }
                compositeFill.lineTo(w, zeroY)
                compositeFill.close()

                selectedBandFill.lineTo(w, zeroY)
                selectedBandFill.close()

                // Close resonance dip fill back along cached static curve (zero extra biquad evaluations)
                for (i in steps downTo 0) {
                    resFill.lineTo((i / steps.toFloat()) * w, staticYBuf[i])
                }
                resFill.close()

                // Selected band soft highlight ribbon
                val selCurveEffect = when (selMsIdx) {
                    1 -> dashedEffect
                    2 -> dottedEffect
                    else -> null
                }
                drawPath(
                    path = selectedBandFill,
                    color = selColor.copy(alpha = if (slot.bypassed) 0.04f else 0.17f)
                )
                drawPath(
                    path = selectedBandPath,
                    color = selColor.copy(alpha = if (slot.bypassed) 0.25f else 0.72f),
                    style = Stroke(width = 1.4.dp.toPx(), pathEffect = selCurveEffect)
                )

                // Live Resonance Suppression purple dip ribbon
                if (anyResActive) {
                    drawPath(
                        path = resFill,
                        color = resPurple.copy(alpha = 0.34f)
                    )
                    drawPath(
                        path = resTop,
                        color = resPurple.copy(alpha = 0.92f),
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }

                // Golden-Amber FabFilter Pro-Q 3 Composite Curve
                drawPath(
                    path = compositeFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            (if (slot.bypassed) v.textSecondary.copy(alpha = 0.55f) else goldCurve).copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    path = compositeStroke,
                    color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.55f) else goldCurve,
                    style = Stroke(width = 2.3.dp.toPx())
                )

                // Draw interactive Band Nodes (1..4) with M/S rings & glow
                for (b in 0 until 4) {
                    val col = PRO_EQ_BAND_COLORS[b]
                    val bx = bandFreqs[b] * w
                    val by = (zeroY - (proEqGainFromNorm(bandGains[b]) / maxDbSpan) * zeroY).coerceIn(10f, h - 10f)
                    val isSel = (b == selectedBand)
                    val msI = proEqMsIndex(bandMs[b])

                    if (isSel) {
                        drawCircle(
                            color = col.copy(alpha = 0.28f),
                            radius = 15.dp.toPx(),
                            center = Offset(bx, by)
                        )
                    }
                    // Outer M/S halo ring
                    if (msI != 0) {
                        drawCircle(
                            color = if (msI == 1) Color(0xFF4FC3F7) else Color(0xFFCE93D8),
                            radius = if (isSel) 10.5.dp.toPx() else 8.5.dp.toPx(),
                            center = Offset(bx, by),
                            style = Stroke(
                                width = 1.5.dp.toPx(),
                                pathEffect = if (msI == 2) dottedEffect else null
                            )
                        )
                    }
                    drawCircle(
                        color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.55f) else col,
                        radius = if (isSel) 7.5.dp.toPx() else 6.dp.toPx(),
                        center = Offset(bx, by)
                    )
                    drawCircle(
                        color = Color(0xFF0A0D14),
                        radius = if (isSel) 3.dp.toPx() else 2.2.dp.toPx(),
                        center = Offset(bx, by)
                    )
                }
            }

            // Minimal bottom frequency scale labels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("20", "100", "500", "1k", "5k", "20k").forEach { lbl ->
                    Text(
                        text = lbl,
                        fontFamily = v.bodyFont,
                        fontSize = 7.sp,
                        color = Color.White.copy(alpha = 0.42f)
                    )
                }
            }

            // Active Band Floating Readout Pill (Pro-Q 3 style)
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, selColor.copy(alpha = 0.6f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "B${selectedBand + 1} ${proEqShapeLabel(bandShapes[selectedBand], selectedBand)} • ${formatProEqFreq(selFreqHz)} • %+.1fdB • Q%.2f • %s".format(
                        selGainDb,
                        selQ,
                        proEqMsLabel(bandMs[selectedBand])
                    ),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = selColor
                )
            }
        }

        // 3. Band Selector Pills (1..4) + Shape + Per-Band M/S Mode (all >= 48dp touch height)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (b in 0 until 4) {
                val bCol = PRO_EQ_BAND_COLORS[b]
                val isSel = b == selectedBand
                Box(
                    modifier = Modifier
                        .weight(0.7f)
                        .sizeIn(minWidth = 40.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSel) bCol.copy(alpha = 0.24f) else v.bgPrimary)
                        .border(1.2.dp, if (isSel) bCol else eqBorder, RoundedCornerShape(6.dp))
                        .clickable { selectedBand = b }
                        .testTag("pro_eq_band_${b + 1}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(bCol))
                        Text(
                            text = "${b + 1}",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isSel) Color.White else v.textSecondary
                        )
                    }
                }
            }

            // Cycle Shape: BELL -> L-SHF -> H-SHF -> CUT
            Box(
                modifier = Modifier
                    .weight(1.25f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.bgPrimary)
                    .border(1.dp, selColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                    .clickable {
                        val nextIdx = (selShapeIdx + 1) % 4
                        val nextNorm = when (nextIdx) {
                            0 -> 0.00f
                            1 -> 0.33f
                            2 -> 0.66f
                            else -> 1.00f
                        }
                        bandShapes[selectedBand] = nextNorm
                        paramRev++
                        onParamDrag(16 + selectedBand, nextNorm)
                        onParamCommit(16 + selectedBand, nextNorm)
                    }
                    .testTag("pro_eq_shape_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = proEqShapeLabel(bandShapes[selectedBand], selectedBand),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = selColor
                )
            }

            // Cycle M/S Routing for Selected Band: ST -> MID -> SIDE
            Box(
                modifier = Modifier
                    .weight(1.1f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when (selMsIdx) {
                            1 -> Color(0xFF4FC3F7).copy(alpha = 0.2f)
                            2 -> Color(0xFFCE93D8).copy(alpha = 0.2f)
                            else -> v.bgPrimary
                        }
                    )
                    .border(
                        1.dp,
                        when (selMsIdx) {
                            1 -> Color(0xFF4FC3F7)
                            2 -> Color(0xFFCE93D8)
                            else -> eqBorder
                        },
                        RoundedCornerShape(6.dp)
                    )
                    .clickable {
                        val nextMs = when (selMsIdx) {
                            0 -> 0.5f
                            1 -> 1.0f
                            else -> 0.0f
                        }
                        bandMs[selectedBand] = nextMs
                        paramRev++
                        onParamDrag(selectedBand * 4 + 3, nextMs)
                        onParamCommit(selectedBand * 4 + 3, nextMs)
                    }
                    .testTag("pro_eq_ms_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = proEqMsLabel(bandMs[selectedBand]),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = when (selMsIdx) {
                        1 -> Color(0xFF4FC3F7)
                        2 -> Color(0xFFCE93D8)
                        else -> v.textPrimary
                    }
                )
            }
        }

        // 4. Compact Knobs: [Selected Band: FREQ, GAIN, Q] + [Global: RES, SENS, OUT]
        val knobList = listOf(
            Triple(selectedBand * 4 + 0, bandFreqs[selectedBand], selColor) to ("FREQ" to plugin.params[selectedBand * 4 + 0].formatter),
            Triple(selectedBand * 4 + 1, bandGains[selectedBand], selColor) to ("GAIN" to plugin.params[selectedBand * 4 + 1].formatter),
            Triple(selectedBand * 4 + 2, bandQs[selectedBand], selColor) to ("Q" to plugin.params[selectedBand * 4 + 2].formatter),
            Triple(20, resAmt, resPurple) to ("RES" to plugin.params[20].formatter),
            Triple(21, resSens, v.accentPrimary) to ("SENS" to plugin.params[21].formatter),
            Triple(22, outGain, goldCurve) to ("OUT" to plugin.params[22].formatter)
        )

        val renderKnob: @Composable (Triple<Int, Float, Color>, Pair<String, (Float) -> String>) -> Unit =
            { (pIdx, curVal, kCol), (kLabel, fmt) ->
                ParamKnob(
                    paramId = -1,
                    label = kLabel,
                    valueRange = 0f..1f,
                    initial = curVal,
                    defaultValue = plugin.params[pIdx].defaultNorm,
                    displayFormatter = fmt,
                    accentColor = kCol,
                    sizeDp = if (isExpanded) 46.dp else 40.dp,
                    automationSpec = AutomationTargetSpec(
                        label = "$chTag ${plugin.shortName} $kLabel",
                        targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                        targetId = channelIndex,
                        targetSubId = slotIndex,
                        targetParamId = pIdx,
                        minValue = 0f,
                        maxValue = 1f,
                        currentValue = curVal,
                        colorHex = 0xFFFFD54FL
                    ),
                    onCustomChange = { v ->
                        when {
                            pIdx == selectedBand * 4 + 0 -> { bandFreqs[selectedBand] = v; paramRev++ }
                            pIdx == selectedBand * 4 + 1 -> { bandGains[selectedBand] = v; paramRev++ }
                            pIdx == selectedBand * 4 + 2 -> { bandQs[selectedBand] = v; paramRev++ }
                            pIdx == 20 -> resAmt = v
                            pIdx == 21 -> resSens = v
                            pIdx == 22 -> outGain = v
                        }
                        onParamDrag(pIdx, v)
                    },
                    onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                )
            }

        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    knobList.take(3).forEach { (triple, pair) -> renderKnob(triple, pair) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    knobList.drop(3).forEach { (triple, pair) -> renderKnob(triple, pair) }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                knobList.forEach { (triple, pair) -> renderKnob(triple, pair) }
            }
        }
    }
}
