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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NativeEngine
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.xperiaSkeuomorphicBevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/**
 * Per-pad Mini Sidechain pop-up with live real-time oscilloscope visualizer:
 * - Top visualizer displays incoming trigger Key signal (primary), Target pad signal (soft),
 *   and top-down ducking Gain Reduction curve (secondary) with zero GC inside `Canvas`.
 * - Underneath: bank trigger selector + DUCK / REL / MASK / ADAPT sliders.
 */
@Composable
fun PadMiniSidechainPopup(
    targetPadIndex: Int,
    onStateChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val corner = v.cornerRadiusDp.coerceAtLeast(8.dp)
    val bankLabels = listOf("A", "B", "C", "D")

    var viewBank by remember(targetPadIndex) { mutableIntStateOf((targetPadIndex / 16).coerceIn(0, 3)) }
    var srcMask by remember(targetPadIndex) { mutableLongStateOf(NativeEngine.getPadSidechainMask(targetPadIndex)) }
    val initParams = remember(targetPadIndex) { NativeEngine.getPadSidechainParams(targetPadIndex) }
    var duckAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(0) { 0f }) }
    var releaseMs by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(1) { 120f }.coerceIn(15f, 600f)) }
    var maskAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(2) { 0f }) }
    var adaptAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(3) { 0f }) }

    // Pre-allocated real-time oscilloscope ring buffers (zero GC churn inside Canvas)
    val historyLen = 64
    val keyHist = remember(targetPadIndex) { FloatArray(historyLen) }
    val grHist = remember(targetPadIndex) { FloatArray(historyLen) }
    val targetHist = remember(targetPadIndex) { FloatArray(historyLen) }
    val telemetryBuf = remember(targetPadIndex) { FloatArray(3) }
    var writeHead by remember(targetPadIndex) { mutableIntStateOf(0) }
    var liveKey by remember(targetPadIndex) { mutableFloatStateOf(0f) }
    var liveGr by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(4) { 0f }) }
    var scopeTick by remember(targetPadIndex) { mutableIntStateOf(0) }

    val keyPath = remember { Path() }
    val targetPath = remember { Path() }
    val grPath = remember { Path() }
    val grFillPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 5f), 0f) }

    LaunchedEffect(targetPadIndex) {
        while (isActive) {
            val ok = NativeEngine.getPadSidechainTelemetry(targetPadIndex, telemetryBuf)
            val keyVal = if (ok) telemetryBuf[0].coerceIn(0f, 1.4f) else 0f
            val grVal = if (ok) telemetryBuf[1].coerceIn(0f, 1f) else NativeEngine.getPadSidechainGr(targetPadIndex).coerceIn(0f, 1f)
            val tgtVal = if (ok) telemetryBuf[2].coerceIn(0f, 1.4f) else 0f
            liveKey = keyVal
            liveGr = grVal
            val idx = writeHead % historyLen
            keyHist[idx] = keyVal
            grHist[idx] = grVal
            targetHist[idx] = tgtVal
            writeHead = (idx + 1) % historyLen
            scopeTick++
            delay(33L)
        }
    }

    fun pushParams() {
        NativeEngine.setPadSidechainParams(targetPadIndex, duckAmt, releaseMs, maskAmt, adaptAmt)
        onStateChanged()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.example.media.RegisterOverlayWindow()
        Column(
            modifier = Modifier
                .widthIn(min = 300.dp, max = 380.dp)
                .clip(RoundedCornerShape(corner))
                .background(v.bgPopup)
                .xperiaSkeuomorphicBevel(v.isSkeuomorphic, corner, glossAlpha = 0.14f)
                .border(1.dp, v.borderColor, RoundedCornerShape(corner))
                .padding(12.dp)
                .testTag("pad_mini_sidechain_popup"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                liveKey > 0.05f -> v.statusPositive
                                srcMask != 0L -> v.accentPrimary.copy(alpha = 0.6f)
                                else -> v.textSecondary.copy(alpha = 0.30f)
                            }
                        )
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "SIDECHAIN • PAD %02d".format(targetPadIndex + 1),
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        color = v.accentPrimary
                    )
                    Text(
                        text = "Live signal visualizer & multi-pad trigger",
                        fontFamily = v.bodyFont,
                        fontSize = 9.sp,
                        color = v.textSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgSurface)
                        .xperiaSkeuomorphicBevel(v.isSkeuomorphic, 6.dp, glossAlpha = 0.16f)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .clickable {
                            for (p in 0 until 64) {
                                if ((srcMask and (1L shl p)) != 0L) {
                                    NativeEngine.setPadSidechainSource(targetPadIndex, p, false)
                                }
                            }
                            srcMask = 0L
                            onStateChanged()
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("pad_sc_clear_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("CLR", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.textSecondary)
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgSurface)
                        .xperiaSkeuomorphicBevel(v.isSkeuomorphic, 6.dp, glossAlpha = 0.16f)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .clickable { onDismiss() }
                        .testTag("pad_sc_close_btn")
                        .semantics { contentDescription = "Close mini sidechain" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = v.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Live Sidechain Signal + Ducking GR Visualizer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(v.bgPanelDeep)
                    .border(1.dp, if (liveKey > 0.04f) v.accentPrimary.copy(alpha = 0.72f) else v.borderColor, RoundedCornerShape(8.dp))
                    .testTag("pad_sc_visualizer")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = scopeTick
                    val w = size.width
                    val h = size.height

                    // Horizontal dB grid lines
                    for (g in 1..3) {
                        val gy = h * (g / 4f)
                        drawLine(
                            color = v.gridLineSubtle,
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Duck depth ceiling guide
                    val depthLineY = duckAmt.coerceIn(0f, 1f) * (h * 0.85f)
                    if (duckAmt > 0.01f) {
                        drawLine(
                            color = Color(0xFFFFD54F).copy(alpha = 0.50f),
                            start = Offset(0f, depthLineY),
                            end = Offset(w, depthLineY),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dashEffect
                        )
                    }

                    val stepX = w / (historyLen - 1).coerceAtLeast(1).toFloat()
                    keyPath.reset()
                    targetPath.reset()
                    grPath.reset()
                    grFillPath.reset()
                    grFillPath.moveTo(0f, 0f)

                    for (i in 0 until historyLen) {
                        val idx = (writeHead + i) % historyLen
                        val x = i * stepX
                        val ky = h - (keyHist[idx] / 1.4f) * (h * 0.88f)
                        val ty = h - (targetHist[idx] / 1.4f) * (h * 0.84f)
                        val gy = grHist[idx].coerceIn(0f, 1f) * (h * 0.85f)
                        if (i == 0) {
                            keyPath.moveTo(x, ky)
                            targetPath.moveTo(x, ty)
                            grPath.moveTo(x, gy)
                        } else {
                            keyPath.lineTo(x, ky)
                            targetPath.lineTo(x, ty)
                            grPath.lineTo(x, gy)
                        }
                        grFillPath.lineTo(x, gy)
                    }
                    grFillPath.lineTo(w, 0f)
                    grFillPath.close()

                    // Soft target pad signal envelope
                    drawPath(
                        path = targetPath,
                        color = v.textSecondary.copy(alpha = 0.42f),
                        style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Incoming key trigger waveform
                    drawPath(
                        path = keyPath,
                        color = v.accentPrimary.copy(alpha = 0.90f),
                        style = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round)
                    )
                    // Top-down ducking Gain Reduction curtain
                    drawPath(
                        path = grFillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                v.accentSecondary.copy(alpha = 0.48f),
                                v.accentSecondary.copy(alpha = 0.05f)
                            ),
                            startY = 0f,
                            endY = h
                        )
                    )
                    drawPath(
                        path = grPath,
                        color = v.accentSecondary,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // Compact telemetry readout overlay
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (liveKey > 0.03f) "KEY ACTIVE" else "KEY • TARGET",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (liveKey > 0.03f) v.accentPrimary else v.textSecondary
                    )
                    Text(
                        text = "GR -${(liveGr * 24f).roundToInt()} dB",
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Black,
                        color = v.accentSecondary
                    )
                }
            }

            // DUCK / RELEASE / MASK / ADAPT sliders cleanly underneath the visualizer
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.bgPanel)
                    .border(1.dp, v.borderColor.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ScSliderRow("DUCK", duckAmt, 0f..1f, "${(duckAmt * 100).roundToInt()}%", v.accentPrimary, "pad_sc_duck") {
                    duckAmt = it; pushParams()
                }
                ScSliderRow("REL", releaseMs, 15f..600f, "${releaseMs.roundToInt()}ms", v.accentPrimary, "pad_sc_rel") {
                    releaseMs = it; pushParams()
                }
                ScSliderRow("MASK", maskAmt, 0f..1f, "${(maskAmt * 100).roundToInt()}%", v.accentSecondary, "pad_sc_mask") {
                    maskAmt = it; pushParams()
                }
                ScSliderRow("ADAPT", adaptAmt, 0f..1f, "${(adaptAmt * 100).roundToInt()}%", Color(0xFF22C55E), "pad_sc_adapt") {
                    adaptAmt = it; pushParams()
                }
            }

            // Bank Tabs (A/B/C/D)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                bankLabels.forEachIndexed { bIdx, bLabel ->
                    val sel = viewBank == bIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minHeight = 40.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(if (sel) v.accentPrimary else v.bgSurface)
                            .xperiaSkeuomorphicBevel(v.isSkeuomorphic, 5.dp, glossAlpha = if (sel) 0.22f else 0.14f)
                            .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(5.dp))
                            .clickable { viewBank = bIdx }
                            .testTag("pad_sc_bank_$bIdx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "BANK $bLabel",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) v.onAccentPrimary else v.textSecondary
                        )
                    }
                }
            }

            // 4x4 Multi-Source Trigger Pad Toggle Grid
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 4) {
                            val padIdx = viewBank * 16 + row * 4 + col
                            val isSelf = padIdx == targetPadIndex
                            val isSrc = (srcMask and (1L shl padIdx)) != 0L
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minHeight = 38.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        when {
                                            isSelf -> v.bgPrimary
                                            isSrc -> v.accentPrimary
                                            else -> v.bgSurface
                                        }
                                    )
                                    .xperiaSkeuomorphicBevel(v.isSkeuomorphic && !isSelf, 5.dp, glossAlpha = if (isSrc) 0.22f else 0.12f)
                                    .border(
                                        1.dp,
                                        if (isSrc) v.accentPrimary else v.borderColor,
                                        RoundedCornerShape(5.dp)
                                    )
                                    .clickable(enabled = !isSelf) {
                                        val next = !isSrc
                                        NativeEngine.setPadSidechainSource(targetPadIndex, padIdx, next)
                                        srcMask = if (next) (srcMask or (1L shl padIdx)) else (srcMask and (1L shl padIdx).inv())
                                        onStateChanged()
                                    }
                                    .testTag("pad_sc_src_$padIdx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isSelf) "SELF" else "P${padIdx + 1}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelf -> v.textSecondary.copy(alpha = 0.4f)
                                        isSrc -> v.onAccentPrimary
                                        else -> v.textPrimary
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    accent: Color,
    testTag: String,
    onChange: (Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = v.textSecondary,
            modifier = Modifier.widthIn(min = 38.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = v.borderColor
            ),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .testTag(testTag)
        )
        Text(
            text = readout,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.widthIn(min = 40.dp)
        )
    }
}
