package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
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

/**
 * Xfer Records / Serum-inspired OTT 3-band Upward/Downward Multiband Compressor UI.
 * Displays the signature brushed gunmetal chassis, recessed dark LCD meter wells,
 * cyan/lime/orange LED telemetry, and direct touch-draggable H/M/L band lanes.
 */
@Composable
fun OttPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.OTT
    val v = LocalPadForgeVisuals.current
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"

    // Authentic Xfer / Serum palette
    val chassisTop = Color(0xFF2B313B)
    val chassisBottom = Color(0xFF1A1E24)
    val bezelBorder = Color(0xFF3F4755)
    val wellBg = Color(0xFF0C0F14)
    val wellBorder = Color(0xFF2A313D)
    val xferCyan = Color(0xFF29C7FF)
    val xferLime = Color(0xFF8CFF3B)
    val xferOrange = Color(0xFFFF9E2C)
    val xferRed = Color(0xFFFF4D4F)
    val lcdText = Color(0xFFD6E4F0)
    val lcdMuted = Color(0xFF708094)

    val pDepth = slot.params.getOrElse(0) { plugin.params[0].defaultNorm }
    val pTime = slot.params.getOrElse(1) { plugin.params[1].defaultNorm }
    val pIn = slot.params.getOrElse(2) { plugin.params[2].defaultNorm }
    val pOut = slot.params.getOrElse(3) { plugin.params[3].defaultNorm }
    val pUp = slot.params.getOrElse(4) { plugin.params[4].defaultNorm }
    val pDn = slot.params.getOrElse(5) { plugin.params[5].defaultNorm }

    // Local arrays for smooth zero-lag dragging of H/M/L band gains (6..8) & thresholds (9..11)
    val bandGains = remember(channelIndex, slotIndex) { FloatArray(3) { 0.5f } }
    val bandThresholds = remember(channelIndex, slotIndex) { FloatArray(3) { 0.5f } }
    var isDraggingBand by remember { mutableStateOf(false) }
    var bandRev by remember { mutableIntStateOf(0) }

    LaunchedEffect(slot.params) {
        if (!isDraggingBand) {
            for (b in 0 until 3) {
                bandGains[b] = slot.params.getOrElse(6 + b) { plugin.params[6 + b].defaultNorm }
                bandThresholds[b] = slot.params.getOrElse(9 + b) { plugin.params[9 + b].defaultNorm }
            }
            bandRev++
        }
    }

    // Live 3-band telemetry polled off main thread on AppDispatchers.Telemetry
    // Layout: [preL, preM, preH, postL, postM, postH, deltaL, deltaM, deltaH]
    val preMeters = remember { FloatArray(3) }
    val postMeters = remember { FloatArray(3) }
    val deltaMeters = remember { FloatArray(3) }
    var meterTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            if (isEngineRunning && !slot.bypassed && NativeEngine.isAvailable) {
                val raw = withContext(AppDispatchers.Telemetry) {
                    NativeEngine.getOttMeters(channelIndex, slotIndex)
                }
                for (b in 0 until 3) {
                    val pPre = raw.getOrElse(b) { 0f }.coerceIn(0f, 1.4f)
                    val pPost = raw.getOrElse(3 + b) { 0f }.coerceIn(0f, 1.4f)
                    val dlt = raw.getOrElse(6 + b) { 0f }.coerceIn(-1f, 1f)
                    preMeters[b] += (pPre - preMeters[b]) * (if (pPre > preMeters[b]) 0.65f else 0.25f)
                    postMeters[b] += (pPost - postMeters[b]) * (if (pPost > postMeters[b]) 0.65f else 0.25f)
                    deltaMeters[b] += (dlt - deltaMeters[b]) * 0.42f
                    if (abs(deltaMeters[b]) < 0.004f) deltaMeters[b] = 0f
                }
            } else {
                for (b in 0 until 3) {
                    preMeters[b] *= 0.80f
                    postMeters[b] *= 0.80f
                    deltaMeters[b] *= 0.78f
                }
            }
            meterTick++
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !slot.bypassed))
        }
    }

    @Suppress("UNUSED_VARIABLE")
    val rev = bandRev
    @Suppress("UNUSED_VARIABLE")
    val tick = 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(chassisTop, chassisBottom)))
            .border(1.5.dp, bezelBorder, RoundedCornerShape(8.dp))
            .padding(10.dp)
            .testTag("popup_ott_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Brushed Xfer Header Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(5.dp))
                .background(wellBg)
                .border(1.dp, wellBorder, RoundedCornerShape(5.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "OTT",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp,
                    letterSpacing = 2.sp,
                    color = xferCyan
                )
                Column {
                    Text(
                        text = "MULTIBAND UP/DOWN COMP",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = lcdText
                    )
                    Text(
                        text = "88 Hz  |  2.5 kHz  |  XFER MODE",
                        fontFamily = v.bodyFont,
                        fontSize = 7.sp,
                        color = lcdMuted
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "DPT ${(pDepth * 100f).toInt()}%",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = xferLime
                )
                Text(
                    text = "T ${ottTimePercent(pTime).toInt()}%",
                    fontFamily = v.bodyFont,
                    fontSize = 8.sp,
                    color = xferOrange
                )
            }
        }

        // 2. Signature 3-Band Stacked Visualizer Wells (H, M, L) — touch-drag H=threshold, V=gain
        val bandRows = listOf(
            Triple(2, "H", ">2.5k"),
            Triple(1, "M", "88-2.5k"),
            Triple(0, "L", "<88Hz")
        )
        val laneHeight = if (isExpanded) 48.dp else 40.dp

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(wellBg)
                .border(1.dp, wellBorder, RoundedCornerShape(6.dp))
                .padding(6.dp)
                .testTag("ott_bands_container"),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            bandRows.forEach { (bandIdx, shortLbl, freqLbl) ->
                val thrNorm = bandThresholds[bandIdx].coerceIn(0f, 1f)
                val gainNorm = bandGains[bandIdx].coerceIn(0f, 1f)
                val gainDb = (gainNorm - 0.5f) * 24f
                val preLvl = preMeters[bandIdx].coerceIn(0f, 1f)
                val postLvl = postMeters[bandIdx].coerceIn(0f, 1f)
                val delta = deltaMeters[bandIdx].coerceIn(-1f, 1f)
                var laneSize by remember { mutableStateOf(IntSize(280, 40)) }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(laneHeight.coerceAtLeast(48.dp)),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Band badge + readout
                    Column(
                        modifier = Modifier.width(44.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = shortLbl,
                            fontFamily = v.titleFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp,
                            color = if (slot.bypassed) lcdMuted else xferCyan
                        )
                        Text(
                            text = freqLbl,
                            fontFamily = v.bodyFont,
                            fontSize = 7.sp,
                            color = lcdMuted,
                            maxLines = 1
                        )
                    }

                    // Recessed interactive band meter bar (48dp touch target, 34dp visual well)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(laneHeight.coerceAtLeast(48.dp))
                            .onSizeChanged { laneSize = it }
                            .pointerInput(bandIdx) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        bandThresholds[bandIdx] = 0.5f
                                        bandGains[bandIdx] = 0.5f
                                        bandRev++
                                        onParamDrag(6 + bandIdx, 0.5f)
                                        onParamCommit(6 + bandIdx, 0.5f)
                                        onParamDrag(9 + bandIdx, 0.5f)
                                        onParamCommit(9 + bandIdx, 0.5f)
                                    }
                                )
                            }
                            .pointerInput(bandIdx) {
                                detectDragGestures(
                                    onDragStart = { isDraggingBand = true },
                                    onDragEnd = {
                                        isDraggingBand = false
                                        onParamCommit(9 + bandIdx, bandThresholds[bandIdx])
                                        onParamCommit(6 + bandIdx, bandGains[bandIdx])
                                    },
                                    onDragCancel = { isDraggingBand = false },
                                    onDrag = { change, dragAmt ->
                                        change.consume()
                                        val w = laneSize.width.toFloat().coerceAtLeast(1f)
                                        val newThr = (bandThresholds[bandIdx] + dragAmt.x / w).coerceIn(0f, 1f)
                                        val newGain = (bandGains[bandIdx] - dragAmt.y / 140f).coerceIn(0f, 1f)
                                        bandThresholds[bandIdx] = newThr
                                        bandGains[bandIdx] = newGain
                                        bandRev++
                                        onParamDrag(9 + bandIdx, newThr)
                                        onParamDrag(6 + bandIdx, newGain)
                                    }
                                )
                            }
                            .testTag("ott_band_lane_${shortLbl.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF07090D))
                                .border(1.dp, Color(0xFF232A35), RoundedCornerShape(4.dp))
                        ) {
                        Canvas(modifier = Modifier.fillMaxSize()) { val tickRead = meterTick;
                            val w = size.width
                            val h = size.height
                            val centerX = (0.2f + thrNorm * 0.6f) * w

                            // Subtle segmented LCD ticks
                            for (t in 1..7) {
                                val tx = w * (t / 8f)
                                drawLine(
                                    color = Color.White.copy(alpha = 0.05f),
                                    start = Offset(tx, 0f),
                                    end = Offset(tx, h),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }

                            // Lower strip: live pre-EQ input bar (dim slate)
                            val preW = (preLvl * w).coerceIn(0f, w)
                            if (preW > 1f) {
                                drawRect(
                                    color = Color.White.copy(alpha = 0.14f),
                                    topLeft = Offset(0f, h * 0.62f),
                                    size = Size(preW, h * 0.28f)
                                )
                            }

                            // Live post-OTT level bar (subtle cyan-to-lime edge)
                            val postW = (postLvl * w).coerceIn(0f, w)
                            if (postW > 1f && !slot.bypassed) {
                                drawRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(xferCyan.copy(alpha = 0.22f), xferLime.copy(alpha = 0.28f)),
                                        startX = 0f,
                                        endX = postW
                                    ),
                                    topLeft = Offset(0f, h * 0.12f),
                                    size = Size(postW, h * 0.44f)
                                )
                            }

                            // Signature bi-directional OTT compression delta bar around threshold center
                            // Positive delta (upward boost) extends LEFT in cyan->lime
                            // Negative delta (downward squash) extends RIGHT in orange->red
                            if (!slot.bypassed && abs(delta) > 0.008f) {
                                val barSpan = (abs(delta) * w * 0.48f).coerceAtLeast(2f)
                                if (delta > 0f) {
                                    val bx = (centerX - barSpan).coerceAtLeast(0f)
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(xferLime, xferCyan),
                                            startX = bx,
                                            endX = centerX
                                        ),
                                        topLeft = Offset(bx, h * 0.18f),
                                        size = Size((centerX - bx).coerceAtLeast(1f), h * 0.64f),
                                        cornerRadius = CornerRadius(3f, 3f)
                                    )
                                } else {
                                    val bw = barSpan.coerceAtMost(w - centerX)
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(xferOrange, xferRed),
                                            startX = centerX,
                                            endX = centerX + bw
                                        ),
                                        topLeft = Offset(centerX, h * 0.18f),
                                        size = Size(bw.coerceAtLeast(1f), h * 0.64f),
                                        cornerRadius = CornerRadius(3f, 3f)
                                    )
                                }
                            }

                            // Crisp white center threshold divider tick
                            drawLine(
                                color = if (slot.bypassed) lcdMuted else Color.White.copy(alpha = 0.92f),
                                start = Offset(centerX, 2.dp.toPx()),
                                end = Offset(centerX, h - 2.dp.toPx()),
                                strokeWidth = 2.dp.toPx()
                            )
                        }

                        // Compact overlay gain readout
                        Text(
                            text = "%+.1fdB".format(gainDb),
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = when {
                                abs(gainDb) < 0.2f -> lcdMuted
                                gainDb > 0f -> xferLime
                                else -> xferOrange
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 5.dp)
                        )
                        }
                    }
                }
            }

            // Legend row (Upward left / Downward right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "◄ UPWARD BOOST",
                    fontFamily = v.bodyFont,
                    fontSize = 7.sp,
                    color = xferCyan.copy(alpha = 0.8f)
                )
                Text(
                    text = "DRAG: H=THR  V=GAIN",
                    fontFamily = v.bodyFont,
                    fontSize = 7.sp,
                    color = lcdMuted
                )
                Text(
                    text = "DOWNWARD ►",
                    fontFamily = v.bodyFont,
                    fontSize = 7.sp,
                    color = xferOrange.copy(alpha = 0.8f)
                )
            }
        }

        // 3. Primary Xfer Rotary Controls: DEPTH, TIME, IN, OUT, UPWD, DNWD
        val knobs = listOf(
            Triple(0, pDepth, xferCyan),
            Triple(1, pTime, xferLime),
            Triple(2, pIn, lcdText),
            Triple(3, pOut, lcdText),
            Triple(4, pUp, xferCyan),
            Triple(5, pDn, xferOrange)
        )
        val knobSize = if (isExpanded) 48.dp else 40.dp

        @Composable
        fun renderKnob(item: Triple<Int, Float, Color>) {
            val (pIdx, curVal, accent) = item
            val spec = plugin.params[pIdx]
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
                    label = "$chTag ${plugin.shortName} ${spec.name}",
                    targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                    targetId = channelIndex,
                    targetSubId = slotIndex,
                    targetParamId = pIdx,
                    minValue = 0f,
                    maxValue = 1f,
                    currentValue = curVal,
                    colorHex = 0xFF29C7FFL
                ),
                onCustomChange = { v -> onParamDrag(pIdx, v) },
                onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
            )
        }

        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    knobs.take(3).forEach { renderKnob(it) }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    knobs.drop(3).forEach { renderKnob(it) }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    knobs.take(4).forEach { renderKnob(it) }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(5.dp))
                        .background(wellBg.copy(alpha = 0.72f))
                        .border(1.dp, wellBorder, RoundedCornerShape(5.dp))
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    renderKnob(knobs[4])
                    renderKnob(knobs[5])
                    // Compact L / M / H output gain knobs
                    listOf(6 to xferLime, 7 to xferCyan, 8 to xferOrange).forEach { (gIdx, gCol) ->
                        val gSpec = plugin.params[gIdx]
                        val curG = bandGains[gIdx - 6]
                        ParamKnob(
                            paramId = -1,
                            label = gSpec.name,
                            valueRange = 0f..1f,
                            initial = curG,
                            defaultValue = gSpec.defaultNorm,
                            displayFormatter = gSpec.formatter,
                            accentColor = gCol,
                            sizeDp = if (isExpanded) 42.dp else 36.dp,
                            automationSpec = AutomationTargetSpec(
                                label = "$chTag ${plugin.shortName} ${gSpec.name}",
                                targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                targetId = channelIndex,
                                targetSubId = slotIndex,
                                targetParamId = gIdx,
                                minValue = 0f,
                                maxValue = 1f,
                                currentValue = curG,
                                colorHex = 0xFF8CFF3BL
                            ),
                            onCustomChange = { v ->
                                bandGains[gIdx - 6] = v
                                bandRev++
                                onParamDrag(gIdx, v)
                            },
                            onValueChangeFinished = { v -> onParamCommit(gIdx, v) }
                        )
                    }
                }
            }
        }
    }
}
