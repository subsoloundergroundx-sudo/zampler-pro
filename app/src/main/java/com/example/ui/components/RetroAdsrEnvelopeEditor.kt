package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.PadUiModel
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure math helpers for ADSR envelope timing and Filter curve mapping (shared with unit tests).
 */
fun adsrMsToNorm(ms: Float, maxMs: Float = 2000f): Float {
    val safe = ms.coerceIn(2f, maxMs)
    return (ln(safe / 2f) / ln(maxMs / 2f)).coerceIn(0f, 1f)
}

fun adsrNormToMs(norm: Float, maxMs: Float = 2000f): Float =
    (2f * (maxMs / 2f).pow(norm.coerceIn(0f, 1f))).coerceIn(2f, maxMs)

fun filterCutoffToNorm(hz: Float): Float =
    (ln(hz.coerceIn(40f, 20000f) / 40f) / ln(500f)).coerceIn(0f, 1f)

fun filterNormToCutoff(norm: Float): Float =
    (40f * 500f.pow(norm.coerceIn(0f, 1f))).coerceIn(40f, 20000f)

/**
 * Evaluates a 2nd-order SVF Low-Pass magnitude response (in dB) for the retro filter graph.
 */
fun evaluateRetroLpDb(freqHz: Float, cutoffHz: Float, resNorm: Float): Float {
    val fc = cutoffHz.coerceIn(40f, 20000f)
    val ratio = (freqHz.coerceIn(20f, 20000f) / fc).toDouble()
    val r2 = ratio * ratio
    val q = 0.707 + resNorm.coerceIn(0f, 0.92f).toDouble() * 5.2
    val realPart = 1.0 - r2
    val imagPart = ratio / q
    val mag = (1.0 / sqrt((realPart * realPart + imagPart * imagPart).coerceAtLeast(1e-6)))
    return (20.0 * log10(mag.coerceAtLeast(1e-4))).toFloat().coerceIn(-30f, 18f)
}

/**
 * Dedicated retro CRT-styled ADSR Envelope & Filter Response Graph Editor.
 * Interactive touch-dragging directly edits pad Attack, Decay, Sustain, Release, Cutoff, and Resonance
 * and sends updates lock-free to the C++ audio engine.
 */
@Composable
fun RetroAdsrEnvelopeEditor(
    pad: PadUiModel,
    onUpdatePad: (PadUiModel) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    val v = LocalPadForgeVisuals.current
    // 0 = VOL ENV (ADSR), 1 = FILTER (LP Cutoff + Res)
    var mode by remember(pad.index) { mutableIntStateOf(0) }

    var attackMs by remember(pad.index, pad.attackMs) { mutableFloatStateOf(pad.attackMs.coerceIn(2f, 2000f)) }
    var decayMs by remember(pad.index, pad.decayMs) { mutableFloatStateOf(pad.decayMs.coerceIn(5f, 3000f)) }
    var sustain by remember(pad.index, pad.sustain) { mutableFloatStateOf(pad.sustain.coerceIn(0f, 1f)) }
    var releaseMs by remember(pad.index, pad.releaseMs) { mutableFloatStateOf(pad.releaseMs.coerceIn(2f, 4000f)) }
    var cutoffHz by remember(pad.index, pad.filterCutoffHz) { mutableFloatStateOf(pad.filterCutoffHz.coerceIn(40f, 20000f)) }
    var filterRes by remember(pad.index, pad.filterRes) { mutableFloatStateOf(pad.filterRes.coerceIn(0f, 0.92f)) }
    var activeNode by remember(pad.index) { mutableIntStateOf(-1) }

    val strokePath = remember { Path() }
    val fillPath = remember { Path() }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

    val crtBg = Color(0xFF0A110E)
    val phosphor = if (mode == 0) Color(0xFF39FF9C) else Color(0xFFFFCA42)
    val gridLine = phosphor.copy(alpha = 0.14f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF13181A))
            .border(1.dp, v.editorAccent.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(if (compact) 4.dp else 8.dp)
            .testTag("retro_adsr_editor"),
        verticalArrangement = Arrangement.spacedBy(if (compact) 3.dp else 6.dp)
    ) {
        // Header + Mode Switch + Readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0 to "VOL ENV", 1 to "FILTER").forEach { (idx, label) ->
                val sel = mode == idx
                val col = if (idx == 0) Color(0xFF39FF9C) else Color(0xFFFFCA42)
                Box(
                    modifier = Modifier
                        .height(48.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (sel) col.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.35f))
                        .border(1.dp, if (sel) col else Color.White.copy(alpha = 0.18f), RoundedCornerShape(5.dp))
                        .clickable { mode = idx }
                        .padding(horizontal = 10.dp)
                        .testTag("adsr_mode_${label.lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (sel) col else Color.White.copy(alpha = 0.65f)
                    )
                }
            }
            Text(
                text = if (mode == 0) {
                    "A %.0f D %.0f S %.0f%% R %.0f".format(attackMs, decayMs, sustain * 100f, releaseMs)
                } else {
                    val hzTxt = if (cutoffHz >= 1000f) "%.1fkHz".format(cutoffHz / 1000f) else "%.0fHz".format(cutoffHz)
                    "LP $hzTxt  RES %.0f%%".format(filterRes * 100f)
                },
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = if (compact) 8.sp else 9.sp,
                color = phosphor,
                maxLines = 1,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
        }

        // Interactive CRT Phosphor Graph Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compact) Modifier.weight(1f) else Modifier.height(148.dp))
                .clip(RoundedCornerShape(5.dp))
                .background(crtBg)
                .border(1.dp, phosphor.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                .pointerInput(pad.index, mode) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (mode == 0) {
                                val ax = adsrMsToNorm(attackMs, 2000f) * (w * 0.24f) + w * 0.04f
                                val dx = ax + adsrMsToNorm(decayMs, 3000f) * (w * 0.26f)
                                val sx = dx + w * 0.16f
                                val rx = (sx + adsrMsToNorm(releaseMs, 4000f) * (w * 0.26f)).coerceAtMost(w - 8f)
                                val sy = (1f - sustain) * (h * 0.78f) + h * 0.11f
                                val nodes = listOf(
                                    Offset(ax, h * 0.11f),
                                    Offset(dx, sy),
                                    Offset(sx, sy),
                                    Offset(rx, h * 0.89f)
                                )
                                activeNode = nodes.indices.minByOrNull { (nodes[it] - start).getDistance() } ?: 0
                            } else {
                                activeNode = 10
                            }
                        },
                        onDragEnd = {
                            activeNode = -1
                            onUpdatePad(
                                pad.copy(
                                    attackMs = attackMs,
                                    decayMs = decayMs,
                                    sustain = sustain,
                                    releaseMs = releaseMs,
                                    filterCutoffHz = cutoffHz,
                                    filterRes = filterRes
                                )
                            )
                        },
                        onDragCancel = { activeNode = -1 },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (mode == 0) {
                                val px = change.position.x
                                val py = change.position.y
                                when (activeNode) {
                                    0 -> { // Attack node
                                        val norm = ((px - w * 0.04f) / (w * 0.24f)).coerceIn(0f, 1f)
                                        attackMs = adsrNormToMs(norm, 2000f)
                                        NativeEngine.setPadAttack(pad.index, attackMs)
                                    }
                                    1 -> { // Decay + Sustain node
                                        val ax = adsrMsToNorm(attackMs, 2000f) * (w * 0.24f) + w * 0.04f
                                        val norm = ((px - ax) / (w * 0.26f)).coerceIn(0f, 1f)
                                        decayMs = adsrNormToMs(norm, 3000f).coerceAtLeast(5f)
                                        sustain = (1f - (py - h * 0.11f) / (h * 0.78f)).coerceIn(0f, 1f)
                                        NativeEngine.setPadDecay(pad.index, decayMs)
                                        NativeEngine.setPadSustain(pad.index, sustain)
                                    }
                                    2 -> { // Sustain level drag
                                        sustain = (1f - (py - h * 0.11f) / (h * 0.78f)).coerceIn(0f, 1f)
                                        NativeEngine.setPadSustain(pad.index, sustain)
                                    }
                                    3 -> { // Release node
                                        val ax = adsrMsToNorm(attackMs, 2000f) * (w * 0.24f) + w * 0.04f
                                        val dx = ax + adsrMsToNorm(decayMs, 3000f) * (w * 0.26f)
                                        val sx = dx + w * 0.16f
                                        val norm = ((px - sx) / (w * 0.26f)).coerceIn(0f, 1f)
                                        releaseMs = adsrNormToMs(norm, 4000f)
                                        NativeEngine.setPadRelease(pad.index, releaseMs)
                                    }
                                }
                            } else {
                                // Filter Cutoff (X) & Resonance (Y)
                                val nextCut = filterNormToCutoff((filterCutoffToNorm(cutoffHz) + dragAmount.x / w).coerceIn(0f, 1f))
                                val nextRes = (filterRes - dragAmount.y / h * 1.15f).coerceIn(0f, 0.92f)
                                cutoffHz = nextCut
                                filterRes = nextRes
                                NativeEngine.setPadFilterCutoff(pad.index, nextCut)
                                NativeEngine.setPadFilterRes(pad.index, nextRes)
                            }
                        }
                    )
                }
                .testTag("retro_adsr_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val topY = h * 0.11f
                val botY = h * 0.89f
                val usableH = botY - topY

                // Retro CRT Grid (horizontal + vertical scanlines)
                for (r in 1..3) {
                    val gy = topY + usableH * (r / 4f)
                    drawLine(gridLine, Offset(0f, gy), Offset(w, gy), 1.dp.toPx())
                }
                for (c in 1..7) {
                    val gx = w * (c / 8f)
                    drawLine(gridLine, Offset(gx, 0f), Offset(gx, h), 1.dp.toPx())
                }

                strokePath.reset()
                fillPath.reset()

                if (mode == 0) {
                    // ADSR curve coordinates
                    val x0 = w * 0.04f
                    val ax = x0 + adsrMsToNorm(attackMs, 2000f) * (w * 0.24f)
                    val dx = ax + adsrMsToNorm(decayMs, 3000f) * (w * 0.26f)
                    val sx = dx + w * 0.16f
                    val rx = (sx + adsrMsToNorm(releaseMs, 4000f) * (w * 0.26f)).coerceAtMost(w - 8f)
                    val sy = botY - sustain * usableH

                    // Exponential curved decay & release feel (fill and stroke matched)
                    val dCtrlX = ax + (dx - ax) * 0.35f
                    val dCtrlY = sy + (topY - sy) * 0.25f
                    val rCtrlX = sx + (rx - sx) * 0.35f
                    val rCtrlY = botY - (botY - sy) * 0.28f

                    fillPath.moveTo(x0, botY)
                    fillPath.lineTo(ax, topY)
                    fillPath.quadraticTo(dCtrlX, dCtrlY, dx, sy)
                    fillPath.lineTo(sx, sy)
                    fillPath.quadraticTo(rCtrlX, rCtrlY, rx, botY)
                    fillPath.close()

                    strokePath.moveTo(x0, botY)
                    strokePath.lineTo(ax, topY)
                    strokePath.quadraticTo(dCtrlX, dCtrlY, dx, sy)
                    strokePath.lineTo(sx, sy)
                    strokePath.quadraticTo(rCtrlX, rCtrlY, rx, botY)

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(phosphor.copy(alpha = 0.28f), Color.Transparent),
                            startY = topY,
                            endY = botY
                        )
                    )
                    // Glow halo + sharp CRT line
                    drawPath(strokePath, phosphor.copy(alpha = 0.28f), style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(strokePath, phosphor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

                    // Draggable Nodes A, D, S, R
                    listOf(
                        Offset(ax, topY),
                        Offset(dx, sy),
                        Offset(sx, sy),
                        Offset(rx, botY)
                    ).forEachIndexed { idx, pt ->
                        val isSel = activeNode == idx
                        drawCircle(phosphor.copy(alpha = 0.3f), radius = (if (isSel) 11.dp else 7.dp).toPx(), center = pt)
                        drawCircle(Color(0xFF0A110E), radius = 4.5.dp.toPx(), center = pt)
                        drawCircle(phosphor, radius = 4.5.dp.toPx(), center = pt, style = Stroke(width = 2.dp.toPx()))
                    }
                } else {
                    // Retro Filter Magnitude Response Graph (40 Hz .. 20 kHz)
                    val zeroDbY = topY + usableH * 0.38f
                    drawLine(phosphor.copy(alpha = 0.32f), Offset(0f, zeroDbY), Offset(w, zeroDbY), 1.dp.toPx(), pathEffect = dash)
                    val steps = 56
                    for (i in 0..steps) {
                        val frac = i / steps.toFloat()
                        val freq = 20f * 1000f.pow(frac)
                        val db = evaluateRetroLpDb(freq, cutoffHz, filterRes)
                        val py = (zeroDbY - (db / 32f) * usableH).coerceIn(topY, botY)
                        val px = frac * w
                        if (i == 0) {
                            strokePath.moveTo(px, py)
                            fillPath.moveTo(px, botY)
                            fillPath.lineTo(px, py)
                        } else {
                            strokePath.lineTo(px, py)
                            fillPath.lineTo(px, py)
                        }
                    }
                    fillPath.lineTo(w, botY)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(phosphor.copy(alpha = 0.30f), Color.Transparent),
                            startY = topY,
                            endY = botY
                        )
                    )
                    drawPath(strokePath, phosphor.copy(alpha = 0.28f), style = Stroke(width = 5.dp.toPx()))
                    drawPath(strokePath, phosphor, style = Stroke(width = 2.2.dp.toPx()))

                    val cutX = (ln(cutoffHz.coerceIn(20f, 20000f) / 20f) / ln(1000f)) * w
                    val cutDb = evaluateRetroLpDb(cutoffHz, cutoffHz, filterRes)
                    val cutY = (zeroDbY - (cutDb / 32f) * usableH).coerceIn(topY, botY)
                    drawCircle(phosphor.copy(alpha = 0.32f), radius = 10.dp.toPx(), center = Offset(cutX, cutY))
                    drawCircle(Color(0xFF0A110E), radius = 5.dp.toPx(), center = Offset(cutX, cutY))
                    drawCircle(phosphor, radius = 5.dp.toPx(), center = Offset(cutX, cutY), style = Stroke(width = 2.dp.toPx()))
                }
            }
            Text(
                text = if (mode == 0) "DRAG A • D • S • R" else "DRAG CUTOFF / RES",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 7.sp,
                color = phosphor.copy(alpha = 0.58f),
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 6.dp, bottom = 3.dp)
            )
        }
    }
}
