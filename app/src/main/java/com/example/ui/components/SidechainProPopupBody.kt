package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.PadUiModel
import com.example.core.PerformanceScheduler
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs

private val SC_SOOTHE_COLOR = Color(0xFFFF8A65)
private val SC_GULLFOSS_RECOVER = Color(0xFF39D9B6)
private val SC_GULLFOSS_TAME = Color(0xFFFF6B81)

/**
 * Upgraded Sidechain Pro popup:
 * - DUCK: classic punchy broadband sidechain pumping with live Key vs GR oscilloscope trace
 * - SOOTHE: Soothe2-style dynamic resonance suppression (keyed OR Master self-analysis)
 * - GULLFOSS: Adaptive perceptual EQ (dynamic Recover + Tame balance)
 */
@Composable
fun SidechainProPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    pads: Map<Int, PadUiModel>,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.SIDECHAIN
    val pSens = slot.params.getOrElse(0) { 0.62f }
    val pDepth = slot.params.getOrElse(1) { 0.85f }
    val pAtt = slot.params.getOrElse(2) { 0.04f }
    val pRel = slot.params.getOrElse(3) { 0.28f }
    val pMode = slot.params.getOrElse(4) { 0.00f }
    val pSource = slot.params.getOrElse(5) { 11f / 74f }
    val pPhase = slot.params.getOrElse(6) { 0.50f }
    val pMask = slot.params.getOrElse(7) { 0.00f }

    var localMode by remember(slot.pluginType, pMode) { mutableFloatStateOf(pMode) }
    var localPhase by remember(slot.pluginType, pPhase) { mutableFloatStateOf(pPhase) }
    var localSourceCode by remember(slot.pluginType, pSource) {
        mutableIntStateOf(sidechainSourceCodeFromNorm(pSource))
    }
    var showSourceMenu by remember { mutableStateOf(false) }
    var keyBankFilter by remember { mutableIntStateOf(0) }

    // Pre-allocated oscilloscope ring buffers (zero GC churn inside Canvas)
    val historyLen = 56
    val keyHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val grHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val outHist = remember(channelIndex, slotIndex) { FloatArray(historyLen) }
    val bandDeltas = remember(channelIndex, slotIndex) { FloatArray(4) }
    var writeHead by remember(channelIndex, slotIndex) { mutableIntStateOf(0) }
    var liveKeyPeak by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveBroadGr by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var livePhaseCorr by remember(channelIndex, slotIndex) { mutableFloatStateOf(1f) }
    var liveMaskGr by remember(channelIndex, slotIndex) { mutableFloatStateOf(0f) }
    var liveKeyActive by remember(channelIndex, slotIndex) { mutableStateOf(false) }
    var meterTick by remember(channelIndex, slotIndex) { mutableIntStateOf(0) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            if (isEngineRunning && !slot.bypassed) {
                val m = NativeEngine.getSidechainMeters(channelIndex, slotIndex)
                val kp = m.getOrElse(0) { 0f }.coerceIn(0f, 1.5f)
                val gr = m.getOrElse(1) { 0f }.coerceIn(0f, 1f)
                val outPk = m.getOrElse(6) { 0f }.coerceIn(0f, 1.5f)
                liveKeyPeak = kp
                liveBroadGr = gr
                liveKeyActive = m.getOrElse(8) { 0f } > 0.5f || kp > 0.01f
                livePhaseCorr = m.getOrElse(10) { 1f }.coerceIn(-1f, 1f)
                liveMaskGr = m.getOrElse(11) { 0f }.coerceIn(0f, 1f)
                for (b in 0 until 4) {
                    bandDeltas[b] = m.getOrElse(2 + b) { 0f }.coerceIn(-1f, 1f)
                }
                val idx = writeHead % historyLen
                keyHist[idx] = kp
                grHist[idx] = gr
                outHist[idx] = outPk
                writeHead = (idx + 1) % historyLen
            } else {
                liveKeyPeak *= 0.8f
                liveBroadGr *= 0.8f
                liveMaskGr *= 0.8f
                liveKeyActive = false
                for (b in 0 until 4) bandDeltas[b] *= 0.8f
                val idx = writeHead % historyLen
                keyHist[idx] = liveKeyPeak
                grHist[idx] = liveBroadGr
                outHist[idx] = 0f
                writeHead = (idx + 1) % historyLen
            }
            meterTick++
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !slot.bypassed))
        }
    }

    val modeIdx = when {
        localMode < 0.25f -> 0
        localMode < 0.75f -> 1
        else -> 2
    }
    val modeAccent = when (modeIdx) {
        0 -> v.accentSecondary
        1 -> SC_SOOTHE_COLOR
        else -> SC_GULLFOSS_RECOVER
    }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }
    val keyPath = remember { Path() }
    val grPath = remember { Path() }
    val grFillPath = remember { Path() }
    val curvePath = remember { Path() }
    val recoverFill = remember { Path() }
    val tameFill = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_sidechain_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Segmented Mode Selector: [DUCK] [SOOTHE] [GULLFOSS]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf(
                Triple(0.0f, "DUCK", v.accentSecondary),
                Triple(0.5f, "SOOTHE", SC_SOOTHE_COLOR),
                Triple(1.0f, "GULLFOSS", SC_GULLFOSS_RECOVER)
            ).forEach { (norm, label, color) ->
                val isSelected = abs(localMode - norm) < 0.24f
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) color.copy(alpha = 0.24f) else v.bgPanelElevated)
                        .border(1.2.dp, if (isSelected) color else v.borderColor, RoundedCornerShape(6.dp))
                        .clickable {
                            localMode = norm
                            onParamDrag(4, norm)
                            onParamCommit(4, norm)
                        }
                        .testTag("popup_sc_mode_${label.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isSelected) color else v.textSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Plain-language active mode subtitle
        Text(
            text = sidechainModeSubtitle(localMode),
            fontFamily = v.bodyFont,
            fontSize = 9.sp,
            color = modeAccent.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // Key Source Selector with Live Signal LED
        Box(modifier = Modifier.fillMaxWidth()) {
            val srcName = if (localSourceCode == 0 && modeIdx != 0) {
                if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "SELF (MASTER)" else "SELF (INTERNAL)"
            } else {
                sidechainSourceLabel(localSourceCode)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.bgPanelDeep)
                    .border(1.dp, if (liveKeyActive) modeAccent.copy(alpha = 0.8f) else v.borderColor, RoundedCornerShape(6.dp))
                    .clickable { showSourceMenu = true }
                    .padding(horizontal = 10.dp)
                    .testTag("popup_sc_source_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    slot.bypassed -> v.textSecondary.copy(alpha = 0.35f)
                                    liveKeyPeak > 0.04f -> v.statusPositive
                                    liveKeyActive -> modeAccent.copy(alpha = 0.6f)
                                    else -> v.textSecondary.copy(alpha = 0.25f)
                                }
                            )
                    )
                    Column {
                        Text(
                            text = if (modeIdx == 0) "SIDECHAIN KEY INPUT" else "DETECTOR SOURCE",
                            fontFamily = v.bodyFont,
                            fontSize = 7.sp,
                            color = v.textSecondary
                        )
                        Text(
                            text = srcName,
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (localSourceCode == 0 && modeIdx == 0) v.textSecondary.copy(alpha = 0.45f) else v.accentPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select Sidechain Key Source",
                    tint = modeAccent,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = showSourceMenu,
                onDismissRequest = { showSourceMenu = false },
                containerColor = v.bgPopup
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (bank in 0 until 4) {
                        val isSel = keyBankFilter == bank
                        val accent = when (bank) {
                            0 -> v.accentPrimary
                            1 -> v.accentSecondary
                            2 -> v.accentRecord
                            else -> v.textPrimary
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSel) accent.copy(alpha = 0.25f) else v.bgPanelDeep)
                                .border(1.dp, if (isSel) accent else v.borderColor, RoundedCornerShape(4.dp))
                                .clickable { keyBankFilter = bank },
                            contentAlignment = Alignment.Center
                        ) {
                            PlayStationGlyph(bank = bank, tint = accent, glyphSize = 13.dp)
                        }
                    }
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (modeIdx == 0) "OFF (NO KEY)" else "SELF (ANALYZE THIS BUS)",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = if (modeIdx == 0) v.textSecondary else modeAccent
                        )
                    },
                    onClick = {
                        showSourceMenu = false
                        localSourceCode = 0
                        val norm = sidechainSourceNormFromCode(0)
                        onParamDrag(5, norm)
                        onParamCommit(5, norm)
                    }
                )
                val bankOffset = keyBankFilter * 16
                for (localIdx in 0 until 16) {
                    val pIdx = bankOffset + localIdx
                    val code = 11 + pIdx
                    val pModel = pads[pIdx]
                    val pTitle = if (pModel != null && pModel.isLoaded) pModel.name else "EMPTY"
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${padSymbolLabel(pIdx)} • $pTitle",
                                fontFamily = v.bodyFont,
                                fontWeight = if (localSourceCode == code) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp,
                                color = if (localSourceCode == code) v.accentPrimary else v.textPrimary
                            )
                        },
                        onClick = {
                            showSourceMenu = false
                            localSourceCode = code
                            val norm = sidechainSourceNormFromCode(code)
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                    )
                }
                for (c in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    if (c == channelIndex) continue
                    val code = 1 + c
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "CHANNEL ${c + 1} BUS",
                                fontFamily = v.bodyFont,
                                fontWeight = if (localSourceCode == code) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp,
                                color = if (localSourceCode == code) v.accentSecondary else v.textPrimary
                            )
                        },
                        onClick = {
                            showSourceMenu = false
                            localSourceCode = code
                            val norm = sidechainSourceNormFromCode(code)
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                    )
                }
            }
        }

        // Professional Real-Time Sidechain Visualizer (Mode-specific)
        val scopeHeight = if (isExpanded) 154.dp else 112.dp
        @Suppress("UNUSED_VARIABLE")
        val tick = meterTick
        val threshLineNorm = (1f - pSens.coerceIn(0f, 1f)) * 0.85f + 0.08f

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(scopeHeight)
                .clip(RoundedCornerShape(7.dp))
                .background(v.bgPanelDeep)
                .border(1.dp, v.borderColor, RoundedCornerShape(7.dp))
                .testTag("popup_sc_visualizer")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Horizontal dB gridlines
                for (g in 1..3) {
                    val gy = h * (g / 4f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.07f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (modeIdx == 0) {
                    // DUCK Mode: Scrolling Key Signal (cyan) vs Threshold (dashed) vs GR Duck Curve (coral)
                    val thrY = h - (threshLineNorm * h * 0.86f)
                    drawLine(
                        color = Color(0xFFFFD54F).copy(alpha = 0.55f),
                        start = Offset(0f, thrY),
                        end = Offset(w, thrY),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    val stepX = w / (historyLen - 1).coerceAtLeast(1).toFloat()
                    keyPath.reset()
                    grPath.reset()
                    grFillPath.reset()
                    grFillPath.moveTo(0f, 0f)

                    for (i in 0 until historyLen) {
                        val idx = (writeHead + i) % historyLen
                        val x = i * stepX
                        val kp = keyHist[idx].coerceIn(0f, 1.2f)
                        val gr = grHist[idx].coerceIn(0f, 1f)
                        val ky = h - (kp / 1.2f) * (h * 0.88f)
                        val gy = gr * (h * 0.86f)

                        if (i == 0) {
                            keyPath.moveTo(x, ky)
                            grPath.moveTo(x, gy)
                            grFillPath.lineTo(x, gy)
                        } else {
                            keyPath.lineTo(x, ky)
                            grPath.lineTo(x, gy)
                            grFillPath.lineTo(x, gy)
                        }
                    }
                    grFillPath.lineTo(w, 0f)
                    grFillPath.close()

                    // Key Input waveform trace
                    drawPath(
                        path = keyPath,
                        color = v.accentPrimary.copy(alpha = if (slot.bypassed) 0.2f else 0.78f),
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    // Ducking Gain Reduction Curtain (top-down!)
                    drawPath(
                        path = grFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                v.accentSecondary.copy(alpha = if (slot.bypassed) 0.08f else 0.50f),
                                v.accentSecondary.copy(alpha = 0.05f)
                            ),
                            startY = 0f,
                            endY = h
                        )
                    )
                    drawPath(
                        path = grPath,
                        color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.4f) else v.accentSecondary,
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                } else if (modeIdx == 1) {
                    // SOOTHE2 Mode: 4-band dynamic resonance suppression dips hanging from 0 dB
                    val colW = w / 4f
                    for (b in 1 until 4) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.1f),
                            start = Offset(b * colW, 0f),
                            end = Offset(b * colW, h),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    curvePath.reset()
                    grFillPath.reset()
                    val ys = FloatArray(4) { b -> abs(bandDeltas[b]).coerceIn(0f, 1f) * h * 0.85f }
                    val xs = FloatArray(6) {
                        when (it) {
                            0 -> 0f; 5 -> w; else -> (it - 0.5f) * colW
                        }
                    }
                    val py = FloatArray(6) {
                        when (it) {
                            0 -> ys[0] * 0.6f; 5 -> ys[3] * 0.6f; else -> ys[it - 1]
                        }
                    }
                    curvePath.moveTo(xs[0], py[0])
                    grFillPath.moveTo(0f, 0f)
                    grFillPath.lineTo(xs[0], py[0])
                    for (i in 1 until 6) {
                        val cx = (xs[i - 1] + xs[i]) * 0.5f
                        curvePath.cubicTo(cx, py[i - 1], cx, py[i], xs[i], py[i])
                        grFillPath.cubicTo(cx, py[i - 1], cx, py[i], xs[i], py[i])
                    }
                    grFillPath.lineTo(w, 0f)
                    grFillPath.close()

                    drawPath(
                        path = grFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(SC_SOOTHE_COLOR.copy(alpha = 0.62f), SC_SOOTHE_COLOR.copy(alpha = 0.08f))
                        )
                    )
                    drawPath(
                        path = curvePath,
                        color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.4f) else SC_SOOTHE_COLOR,
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                } else {
                    // GULLFOSS Mode: Bipolar Recover (+dB upward teal) & Tame (-dB downward coral)
                    val midY = h * 0.5f
                    drawLine(
                        color = v.gridLineStrong,
                        start = Offset(0f, midY),
                        end = Offset(w, midY),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    val colW = w / 4f
                    val ys = FloatArray(4) { b -> midY - bandDeltas[b].coerceIn(-1f, 1f) * (h * 0.44f) }
                    val xs = FloatArray(6) {
                        when (it) {
                            0 -> 0f; 5 -> w; else -> (it - 0.5f) * colW
                        }
                    }
                    val py = FloatArray(6) {
                        when (it) {
                            0 -> midY + (ys[0] - midY) * 0.55f
                            5 -> midY + (ys[3] - midY) * 0.55f
                            else -> ys[it - 1]
                        }
                    }
                    curvePath.reset()
                    recoverFill.reset()
                    tameFill.reset()
                    curvePath.moveTo(xs[0], py[0])
                    recoverFill.moveTo(0f, midY)
                    tameFill.moveTo(0f, midY)
                    for (i in 0 until 6) {
                        if (i > 0) {
                            val cx = (xs[i - 1] + xs[i]) * 0.5f
                            curvePath.cubicTo(cx, py[i - 1], cx, py[i], xs[i], py[i])
                        }
                        val recY = py[i].coerceAtMost(midY)
                        val tameY = py[i].coerceAtLeast(midY)
                        recoverFill.lineTo(xs[i], recY)
                        tameFill.lineTo(xs[i], tameY)
                    }
                    recoverFill.lineTo(w, midY); recoverFill.close()
                    tameFill.lineTo(w, midY); tameFill.close()

                    drawPath(path = recoverFill, color = SC_GULLFOSS_RECOVER.copy(alpha = 0.28f))
                    drawPath(path = tameFill, color = SC_GULLFOSS_TAME.copy(alpha = 0.28f))
                    drawPath(
                        path = curvePath,
                        color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.4f) else v.textPrimary,
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                    for (b in 0 until 4) {
                        val d = bandDeltas[b]
                        val dotColor = if (d >= 0f) SC_GULLFOSS_RECOVER else SC_GULLFOSS_TAME
                        drawCircle(color = dotColor, radius = 4.dp.toPx(), center = Offset(xs[b + 1], py[b + 1]))
                    }
                }
            }

            // Legend Top-Left
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (modeIdx == 0) {
                    ScLegendDot("KEY", v.accentPrimary)
                    ScLegendDot("DUCK GR", v.accentSecondary)
                } else if (modeIdx == 1) {
                    ScLegendDot("RESONANCE CUT", SC_SOOTHE_COLOR)
                } else {
                    ScLegendDot("RECOVER +", SC_GULLFOSS_RECOVER)
                    ScLegendDot("TAME -", SC_GULLFOSS_TAME)
                }
            }

            // Live dB GR badge Top-Right
            val grDb = -(liveBroadGr * if (modeIdx == 0) 28f else 12f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(v.bgPopup.copy(alpha = 0.85f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (modeIdx == 2) "BAL %+.1fdB".format(bandDeltas.maxByOrNull { abs(it) }?.times(12f) ?: 0f)
                    else "GR %.1fdB".format(grDb),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = if (liveBroadGr > 0.04f && !slot.bypassed) modeAccent else v.textSecondary
                )
            }

            // Axis labels Bottom
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val labels = if (modeIdx == 0) listOf("OLD", "KEY TRACE", "NOW")
                else listOf("SUB <180", "LOW-M", "HI-M", "AIR >3.6k")
                labels.forEach { lbl ->
                    Text(
                        text = lbl,
                        fontFamily = v.bodyFont,
                        fontSize = 7.sp,
                        color = v.textSecondary.copy(alpha = 0.7f)
                    )
                }
            }
        }

        // 4 Knobs: SENS, DEPTH, ATT, REL
        val knobLabels = when (modeIdx) {
            2 -> listOf("BIAS", "AMOUNT", "SMOOTH", "SPEED")
            1 -> listOf("SHARP", "DEPTH", "ATT", "REL")
            else -> listOf("SENS", "DEPTH", "ATT", "REL")
        }
        val knobVals = listOf(pSens, pDepth, pAtt, pRel)
        val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"

        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (r in 0..1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (c in 0..1) {
                            val pIdx = r * 2 + c
                            val spec = plugin.params[pIdx]
                            ParamKnob(
                                paramId = -1,
                                label = knobLabels[pIdx],
                                valueRange = 0f..1f,
                                initial = knobVals[pIdx],
                                defaultValue = spec.defaultNorm,
                                displayFormatter = spec.formatter,
                                accentColor = if (pIdx == 1) modeAccent else v.accentPrimary,
                                sizeDp = 44.dp,
                                automationSpec = AutomationTargetSpec(
                                    label = "$chTag SIDECHAIN ${knobLabels[pIdx]}",
                                    targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                    targetId = channelIndex,
                                    targetSubId = slotIndex,
                                    targetParamId = pIdx,
                                    minValue = 0f,
                                    maxValue = 1f,
                                    currentValue = knobVals[pIdx],
                                    colorHex = 0xFFE95678L
                                ),
                                onCustomChange = { v -> onParamDrag(pIdx, v) },
                                onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (pIdx in 0..3) {
                    val spec = plugin.params[pIdx]
                    ParamKnob(
                        paramId = -1,
                        label = knobLabels[pIdx],
                        valueRange = 0f..1f,
                        initial = knobVals[pIdx],
                        defaultValue = spec.defaultNorm,
                        displayFormatter = spec.formatter,
                        accentColor = if (pIdx == 1) modeAccent else v.accentPrimary,
                        sizeDp = if (isExpanded) 52.dp else 48.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag SIDECHAIN ${knobLabels[pIdx]}",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = pIdx,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = knobVals[pIdx],
                            colorHex = 0xFFE95678L
                        ),
                        onCustomChange = { v -> onParamDrag(pIdx, v) },
                        onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                    )
                }
            }
        }

        // DUCK Phase Alignment + Trackspacer-style Spectral Masking strip
        if (modeIdx == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(v.bgPanelDeep)
                    .border(1.dp, v.borderColor, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PHASE SYNC",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = v.textSecondary
                        )
                        val corrColor = when {
                            livePhaseCorr >= 0.2f -> v.statusPositive
                            livePhaseCorr >= -0.2f -> Color(0xFFFFD54F)
                            else -> Color(0xFFFF5252)
                        }
                        Text(
                            text = "φ %+.2f".format(livePhaseCorr),
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = if (liveKeyActive && !slot.bypassed) corrColor else v.textSecondary.copy(alpha = 0.6f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(0.0f to "OFF", 0.5f to "ALIGN", 1.0f to "INV").forEach { (norm, lbl) ->
                            val selected = abs(localPhase - norm) < 0.24f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) v.accentSecondary.copy(alpha = 0.25f) else v.bgPanelElevated)
                                    .border(1.dp, if (selected) v.accentSecondary else v.borderColor, RoundedCornerShape(6.dp))
                                    .clickable {
                                        localPhase = norm
                                        onParamDrag(6, norm)
                                        onParamCommit(6, norm)
                                    }
                                    .testTag("popup_sc_phase_${lbl.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontFamily = v.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (selected) v.accentSecondary else v.textSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Spectral Key Mask blend knob (carves incoming key spectrum in 4 phase-aligned LR2 bands)
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ParamKnob(
                        paramId = -1,
                        label = "MASK",
                        valueRange = 0f..1f,
                        initial = pMask,
                        defaultValue = 0.0f,
                        displayFormatter = { "%.0f%%".format(it * 100f) },
                        accentColor = if (liveMaskGr > 0.04f) Color(0xFF39D9B6) else v.accentSecondary,
                        sizeDp = if (isNarrow) 44.dp else 48.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag SIDECHAIN MASK",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = 7,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = pMask,
                            colorHex = 0xFF39D9B6L
                        ),
                        onCustomChange = { v -> onParamDrag(7, v) },
                        onValueChangeFinished = { v -> onParamCommit(7, v) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ScLegendDot(label: String, color: Color) {
    val v = LocalPadForgeVisuals.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(color))
        Text(
            text = label,
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 7.sp,
            color = v.textSecondary
        )
    }
}
