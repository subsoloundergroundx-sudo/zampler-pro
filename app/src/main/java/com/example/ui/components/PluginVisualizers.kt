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
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
import com.example.project.MixerSlotConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

private val VisualizerBg = Color(0xFF0E0F13)
private val VisualizerBorder = Color(0xFF2B2F3A)
private val GridLineColor = Color.White.copy(alpha = 0.08f)

@Composable
private fun rememberSlotMeters(
    channelIndex: Int,
    slotIndex: Int,
    isEngineRunning: Boolean,
    bypassed: Boolean
): FloatArray {
    val meters = remember { FloatArray(5) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, bypassed) {
        while (isActive) {
            if (isEngineRunning && !bypassed && NativeEngine.isAvailable) {
                val polled = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
                for (i in 0 until 5) {
                    meters[i] = polled.getOrElse(i) { 0f }
                }
            } else {
                for (i in 0 until 5) {
                    meters[i] *= 0.80f
                }
            }
            tick++
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !bypassed))
        }
    }
    @Suppress("UNUSED_VARIABLE")
    val obs = tick
    return meters
}

@Composable
fun PluginMsRoutingBar(
    slot: MixerSlotConfig,
    accentColor: Color,
    onSelectMode: (Float) -> Unit
) {
    val curNorm = slot.params.getOrElse(MIXER_SLOT_MS_PARAM_INDEX) { 0f }
    val activeIdx = slotMsModeIndex(curNorm)
    val labels = listOf("ST" to 0.0f, "MID" to 0.5f, "SIDE" to 1.0f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(6.dp))
            .padding(2.dp)
            .testTag("plugin_ms_routing_bar"),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "CH",
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 8.sp,
            color = RetroTextSecondary,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        labels.forEachIndexed { idx, (label, normVal) ->
            val selected = activeIdx == idx
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (selected) accentColor else Color.Transparent)
                    .clickable { onSelectMode(normVal) }
                    .testTag("plugin_ms_mode_${label.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 9.sp,
                    color = if (selected) Color.Black else RetroTextSecondary
                )
            }
        }
    }
}

@Composable
fun ReverbVisualizerCard(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean
) {
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val roomSize = slot.params.getOrElse(0) { 0.55f }.coerceIn(0f, 1f)
    val damping = slot.params.getOrElse(1) { 0.45f }.coerceIn(0f, 1f)
    val tail = slot.params.getOrElse(2) { 0.60f }.coerceIn(0f, 1f)
    val wet = slot.params.getOrElse(3) { 0.30f }.coerceIn(0f, 1f)
    val curvePath = remember { Path() }
    val fillPath = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("viz_reverb"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "HALL DECAY • ${(roomSize * 100).toInt()}%",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = PastelMint
            )
            Text(
                text = "WET ${(wet * 100).toInt()}% • IN ${(meters[0] * 100).toInt()}%",
                fontFamily = HelveticaFontFamily,
                fontSize = 8.sp,
                color = RetroTextSecondary
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width
            val h = size.height
            val decayRate = 4.6f - (roomSize * 2.8f + tail * 1.1f).coerceAtMost(3.8f)
            val dampCut = 1f - damping * 0.55f
            val wetEnergy = (meters[2].coerceIn(0f, 1f) * 0.7f + meters[1].coerceIn(0f, 1f) * 0.3f).coerceIn(0f, 1f)

            for (g in 1..3) {
                val y = h * g / 4f
                drawLine(GridLineColor, Offset(0f, y), Offset(w, y), 1f)
            }

            // Early reflection impulses
            val barCount = 24
            val stepW = w / barCount.toFloat()
            for (i in 0 until barCount) {
                val t = i.toFloat() / barCount.toFloat()
                val env = exp(-t * decayRate)
                val hf = 0.55f + 0.45f * sin(i * 1.73f + roomSize * 4f).let { abs(it) } * dampCut
                val amp = (env * hf * (0.45f + wet * 0.55f) + wetEnergy * env * 0.35f).coerceIn(0.03f, 1f)
                val barH = amp * (h - 8f)
                drawRect(
                    color = PastelMint.copy(alpha = 0.20f + 0.45f * amp),
                    topLeft = Offset(i * stepW + 1f, h - barH),
                    size = Size((stepW - 2.5f).coerceAtLeast(1.5f), barH)
                )
            }

            // Smooth decay envelope curve
            curvePath.reset()
            fillPath.reset()
            val samples = 36
            fillPath.moveTo(0f, h)
            for (i in 0..samples) {
                val t = i.toFloat() / samples.toFloat()
                val x = t * w
                val env = exp(-t * decayRate) * (0.5f + wet * 0.5f + wetEnergy * 0.25f)
                val y = h - env.coerceIn(0f, 1f) * (h - 10f) - 2f
                if (i == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            fillPath.lineTo(w, h)
            fillPath.close()
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(listOf(PastelMint.copy(alpha = 0.22f), Color.Transparent))
            )
            drawPath(path = curvePath, color = PastelMint, style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Composable
fun LimiterVisualizerCard(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean
) {
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val ceilDb = -12f + slot.params.getOrElse(0) { 0.90f }.coerceIn(0f, 1f) * 12f
    val gainDb = slot.params.getOrElse(1) { 0.25f }.coerceIn(0f, 1f) * 12f
    val ceilingLin = 10f.pow(ceilDb * 0.05f).coerceIn(0.15f, 1f)
    val inPk = meters[0].coerceIn(0f, 1.4f)
    val grNorm = meters[2].coerceIn(0f, 1f)
    val grDb = if (grNorm > 0.002f) -24f * grNorm else 0f
    val curvePath = remember { Path() }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("viz_limiter"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "CEIL %.1fdB • +%.1fdB".format(ceilDb, gainDb),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = KoalaCoral
            )
            Text(
                text = "GR %.1fdB".format(grDb),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = if (grNorm > 0.05f) PastelYellow else RetroTextSecondary
            )
        }
        Row(modifier = Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(modifier = Modifier.weight(1f).fillMaxSize()) {
                val w = size.width
                val h = size.height
                val ceilY = h * (1f - ceilingLin)

                drawLine(GridLineColor, Offset(0f, h), Offset(w, 0f), 1f, pathEffect = dash)
                drawLine(KoalaCoral.copy(alpha = 0.65f), Offset(0f, ceilY), Offset(w, ceilY), 1.5f, pathEffect = dash)

                // Brickwall transfer curve
                curvePath.reset()
                val kneeX = (ceilingLin / 10f.pow(gainDb * 0.05f).coerceAtLeast(1f)).coerceIn(0f, 1f) * w
                curvePath.moveTo(0f, h)
                curvePath.lineTo(kneeX, ceilY)
                curvePath.lineTo(w, ceilY)
                drawPath(curvePath, color = KoalaCoral, style = Stroke(width = 2.2.dp.toPx()))

                // Live input peak dot
                val dotIn = (inPk / 1.4f).coerceIn(0f, 1f)
                val dotOut = (inPk * 10f.pow(gainDb * 0.05f)).coerceAtMost(ceilingLin)
                val dx = dotIn * w
                val dy = h * (1f - dotOut.coerceIn(0f, 1f))
                drawCircle(color = PastelYellow.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = Offset(dx, dy))
                drawCircle(color = PastelYellow, radius = 4.dp.toPx(), center = Offset(dx, dy))
            }

            // Vertical GR meter bar
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Canvas(modifier = Modifier.height(78.dp).padding(horizontal = 2.dp)) {
                    val bw = 12.dp.toPx()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.08f),
                        topLeft = Offset(-bw / 2f, 0f),
                        size = Size(bw, size.height),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    val grH = size.height * grNorm
                    drawRoundRect(
                        color = if (grNorm > 0.45f) KoalaCoral else PastelYellow,
                        topLeft = Offset(-bw / 2f, 0f),
                        size = Size(bw, grH),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
                Text("GR", fontFamily = HelveticaFontFamily, fontSize = 7.sp, color = RetroTextSecondary)
            }
        }
    }
}

@Composable
fun ChorusVisualizerCard(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean
) {
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val rate = slot.params.getOrElse(0) { 0.25f }.coerceIn(0f, 1f)
    val depth = slot.params.getOrElse(1) { 0.50f }.coerceIn(0f, 1f)
    val wet = slot.params.getOrElse(3) { 0.50f }.coerceIn(0f, 1f)
    val phase = meters[0]
    val pathL = remember { Path() }
    val pathR = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("viz_chorus"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "STEREO LFO • %.1fHz".format(0.1f + rate * 4.9f),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = RetroPlayGreen
            )
            Text(
                text = "DEPTH ${(depth * 100).toInt()}% • WET ${(wet * 100).toInt()}%",
                fontFamily = HelveticaFontFamily,
                fontSize = 8.sp,
                color = RetroTextSecondary
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(86.dp)) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f
            val amp = (h * 0.40f) * (0.20f + depth * 0.80f)
            val cycles = 1.5f + rate * 2.5f
            val phRad = phase * 2f * PI.toFloat()

            drawLine(GridLineColor, Offset(0f, midY), Offset(w, midY), 1f)
            pathL.reset()
            pathR.reset()
            val steps = 48
            for (i in 0..steps) {
                val t = i.toFloat() / steps.toFloat()
                val x = t * w
                val ang = t * cycles * 2f * PI.toFloat() + phRad
                val yL = midY - sin(ang.toDouble()).toFloat() * amp
                val yR = midY - cos(ang.toDouble()).toFloat() * amp
                if (i == 0) {
                    pathL.moveTo(x, yL)
                    pathR.moveTo(x, yR)
                } else {
                    pathL.lineTo(x, yL)
                    pathR.lineTo(x, yR)
                }
            }
            drawPath(pathL, color = RetroPlayGreen, style = Stroke(width = 2.dp.toPx()))
            drawPath(pathR, color = KoalaCyan.copy(alpha = 0.85f), style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Composable
fun AutoPanVisualizerCard(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean
) {
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val rate = slot.params.getOrElse(0) { 0.35f }.coerceIn(0f, 1f)
    val depth = slot.params.getOrElse(1) { 0.65f }.coerceIn(0f, 1f)
    val isTrem = slot.params.getOrElse(2) { 0f } > 0.5f
    val gL = meters[1].coerceIn(0f, 1.2f)
    val gR = meters[2].coerceIn(0f, 1.2f)
    val panPos = ((gR - gL) / (gL + gR + 0.001f)).coerceIn(-1f, 1f)
    val wavePath = remember { Path() }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("viz_autopan"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "${if (isTrem) "TREMOLO" else "AUTO-PAN"} • %.1fHz".format(0.2f + rate * 9.8f),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = PastelYellow
            )
            Text(
                text = "L ${(gL * 100).toInt()}% • R ${(gR * 100).toInt()}%",
                fontFamily = HelveticaFontFamily,
                fontSize = 8.sp,
                color = RetroTextSecondary
            )
        }
        Canvas(modifier = Modifier.fillMaxWidth().height(84.dp)) {
            val w = size.width
            val h = size.height
            val trackY = h * 0.32f
            val centerX = w * 0.5f

            // L - C - R pendulum track
            drawLine(Color.White.copy(alpha = 0.2f), Offset(18f, trackY), Offset(w - 18f, trackY), 2.dp.toPx())
            val ballX = centerX + panPos * (w * 0.5f - 24f)
            drawCircle(PastelYellow.copy(alpha = 0.28f), radius = 14.dp.toPx(), center = Offset(ballX, trackY))
            drawCircle(PastelYellow, radius = 6.dp.toPx(), center = Offset(ballX, trackY))

            // Modulation envelope preview
            val modTop = h * 0.56f
            val modH = h * 0.38f
            val ph = meters[0] * 2f * PI.toFloat()
            wavePath.reset()
            val n = 40
            for (i in 0..n) {
                val t = i.toFloat() / n.toFloat()
                val x = t * w
                val v = 0.5f + 0.5f * sin((t * 3f * 2f * PI + ph).toDouble()).toFloat() * depth
                val y = modTop + (1f - v) * modH
                if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
            }
            drawPath(wavePath, color = PastelYellow.copy(alpha = 0.8f), style = Stroke(width = 1.8.dp.toPx()))
        }
    }
}

@Composable
fun SaturatorVisualizerCard(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    onSelectMode: (Float) -> Unit
) {
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val driveNorm = slot.params.getOrElse(0) { 0.35f }.coerceIn(0f, 1f)
    val drive = 1f + driveNorm * 9f
    val modeNorm = slot.params.getOrElse(4) { 0f }
    val modeIdx = saturatorModeIndex(modeNorm)
    val inPk = meters[0].coerceIn(0f, 1f)
    val curvePath = remember { Path() }
    val linearPath = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(VisualizerBg)
            .border(1.dp, VisualizerBorder, RoundedCornerShape(8.dp))
            .padding(8.dp)
            .testTag("viz_saturator"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // 4-Mode Pill Selector: TAPE / TUBE / VCA / TURBO
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SATURATOR_MODE_LABELS.forEachIndexed { idx, label ->
                val selected = modeIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(if (selected) PastelPink else RetroDarkBg)
                        .border(1.dp, if (selected) PastelPink else VisualizerBorder, RoundedCornerShape(5.dp))
                        .clickable { onSelectMode(idx.toFloat() / 3f) }
                        .testTag("saturator_mode_${label.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        color = if (selected) Color.Black else RetroTextSecondary
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = "${SATURATOR_MODE_LABELS[modeIdx]} • %.1fx DRIVE".format(drive),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = PastelPink
            )
            Text(
                text = "IN ${(inPk * 100).toInt()}% • OUT ${(meters[1] * 100).toInt().coerceAtMost(150)}%",
                fontFamily = HelveticaFontFamily,
                fontSize = 8.sp,
                color = RetroTextSecondary
            )
        }

        Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f
            val cy = h * 0.5f

            // Axes + linear reference
            drawLine(GridLineColor, Offset(cx, 0f), Offset(cx, h), 1f)
            drawLine(GridLineColor, Offset(0f, cy), Offset(w, cy), 1f)
            drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, h), Offset(w, 0f), 1f, pathEffect = linearPath)

            // Live waveshaper transfer curve
            curvePath.reset()
            val samples = 60
            for (i in 0..samples) {
                val nx = -1f + 2f * (i.toFloat() / samples.toFloat())
                val ny = saturatorShapeSample(nx * drive, modeIdx).coerceIn(-1.05f, 1.05f)
                val x = cx + nx * (w * 0.48f)
                val y = cy - ny * (h * 0.44f)
                if (i == 0) curvePath.moveTo(x, y) else curvePath.lineTo(x, y)
            }
            drawPath(curvePath, color = PastelPink, style = Stroke(width = 2.4.dp.toPx()))

            // Live input/output operating point dot
            val opX = cx + inPk * (w * 0.48f)
            val opY = cy - saturatorShapeSample(inPk * drive, modeIdx).coerceIn(-1f, 1f) * (h * 0.44f)
            drawCircle(PastelYellow.copy(alpha = 0.30f), radius = 8.dp.toPx(), center = Offset(opX, opY))
            drawCircle(PastelYellow, radius = 3.5.dp.toPx(), center = Offset(opX, opY))
        }
    }
}
