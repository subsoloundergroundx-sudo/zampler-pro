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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.HelveticaFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

// Distinctive Goodhertz retro-analog cream/olive/charcoal/terracotta studio palette
private val GhzCreamPanel = Color(0xFFEEE8DA)
private val GhzSlatePanel = Color(0xFF282B2E)
private val GhzWarmInk = Color(0xFF24211D)
private val GhzMutedInk = Color(0xFF6B655B)
private val GhzAmber = Color(0xFFD99B26)
private val GhzOlive = Color(0xFF6A8A59)
private val GhzTerracotta = Color(0xFFD66A3E)
private val GhzMeterCream = Color(0xFFF6EFE0)

/**
 * Goodhertz Vulf Compressor-inspired retro analog popup with live swinging VU/GR meter
 * and compression transfer curve visualizer.
 */
@Composable
fun VulfCompPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.VULF_COMP
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val inPk = meters[0].coerceIn(0f, 1.5f)
    val gr = meters[2].coerceIn(0f, 1f)
    val wowLfo = meters[3].coerceIn(0f, 1f)
    val satAmt = meters[4].coerceIn(0f, 1f)

    val pComp = slot.params.getOrElse(0) { 0.45f }
    val curvePath = remember { Path() }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GhzCreamPanel)
            .border(1.5.dp, GhzWarmInk.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
            .padding(10.dp)
            .testTag("popup_vulf_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Retro Header Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "VULF COMPRESSOR",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = GhzWarmInk
                )
                Text(
                    text = "VINYL SP-303 • WOW & CRUSH",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 8.sp,
                    color = GhzMutedInk
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (satAmt > 0.1f && !slot.bypassed) GhzTerracotta else GhzWarmInk.copy(alpha = 0.12f))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "GR -%.1fdB".format(gr * 18f),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (satAmt > 0.1f && !slot.bypassed) Color.White else GhzWarmInk
                )
            }
        }

        // Visualizers: Analog VU/GR Needle + Transfer Curve
        val vizH = if (isExpanded) 120.dp else 90.dp
        Row(
            modifier = Modifier.fillMaxWidth().height(vizH),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Swinging VU / GR Meter
            Box(
                modifier = Modifier
                    .weight(1.2f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(GhzMeterCream)
                    .border(1.5.dp, GhzWarmInk.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                    .testTag("popup_vulf_vu")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.94f
                    val r = size.height * 0.72f

                    // Scale arc
                    drawArc(
                        color = GhzWarmInk.copy(alpha = 0.3f),
                        startAngle = 212f,
                        sweepAngle = 116f,
                        useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                    // Hot red zone arc
                    drawArc(
                        color = GhzTerracotta,
                        startAngle = 292f,
                        sweepAngle = 36f,
                        useCenter = false,
                        topLeft = Offset(cx - r, cy - r),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(width = 4.dp.toPx())
                    )
                    // Ticks
                    for (t in 0..8) {
                        val ang = Math.toRadians((212.0 + t * 14.5))
                        val inner = r - 7.dp.toPx()
                        val outer = r + 3.dp.toPx()
                        drawLine(
                            color = if (t >= 6) GhzTerracotta else GhzWarmInk,
                            start = Offset(cx + cos(ang).toFloat() * inner, cy + sin(ang).toFloat() * inner),
                            end = Offset(cx + cos(ang).toFloat() * outer, cy + sin(ang).toFloat() * outer),
                            strokeWidth = if (t % 2 == 0) 1.8.dp.toPx() else 1.dp.toPx()
                        )
                    }
                    // Needle driven by real-time GR (deflects right)
                    val needleNorm = if (slot.bypassed) 0f else gr.coerceIn(0f, 1f)
                    val needleDeg = 212.0 + needleNorm * 116.0
                    val nRad = Math.toRadians(needleDeg)
                    drawLine(
                        color = GhzWarmInk,
                        start = Offset(cx, cy),
                        end = Offset(cx + cos(nRad).toFloat() * (r + 2.dp.toPx()), cy + sin(nRad).toFloat() * (r + 2.dp.toPx())),
                        strokeWidth = 2.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawCircle(color = GhzAmber, radius = 5.dp.toPx(), center = Offset(cx, cy))
                }
                Text(
                    text = "VU / GR",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = GhzMutedInk,
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                )
                Text(
                    text = "WOW %.0f%%".format(wowLfo * 100f),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = GhzAmber,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                )
            }

            // Right: Compression Curve
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(GhzSlatePanel)
                    .border(1.dp, GhzWarmInk.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 7.dp.toPx()
                    val w = (size.width - pad * 2f).coerceAtLeast(1f)
                    val h = (size.height - pad * 2f).coerceAtLeast(1f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.18f),
                        start = Offset(pad, pad + h),
                        end = Offset(pad + w, pad),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dash
                    )
                    curvePath.reset()
                    for (i in 0..32) {
                        val frac = i / 32f
                        val inDb = -40f + frac * 40f
                        val outDb = evaluateVulfCompGainDb(inDb, pComp).coerceIn(-40f, 0f)
                        val px = pad + frac * w
                        val py = pad + h - ((outDb + 40f) / 40f) * h
                        if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                    }
                    drawPath(path = curvePath, color = GhzAmber, style = Stroke(width = 2.2.dp.toPx()))
                    if (!slot.bypassed && inPk > 0.01f) {
                        val dbIn = (20f * kotlin.math.log10(inPk.coerceAtLeast(0.01f))).coerceIn(-40f, 0f)
                        val dbOut = evaluateVulfCompGainDb(dbIn, pComp).coerceIn(-40f, 0f)
                        drawCircle(
                            color = Color.White,
                            radius = 3.5.dp.toPx(),
                            center = Offset(pad + ((dbIn + 40f) / 40f) * w, pad + h - ((dbOut + 40f) / 40f) * h)
                        )
                    }
                }
                Text(
                    text = "KNEE",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GhzSlatePanel)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            PluginMsRoutingBar(
                slot = slot,
                accentColor = GhzAmber,
                onSelectMode = { norm -> onParamCommit(MIXER_SLOT_MS_PARAM_INDEX, norm) }
            )
        }

        GhzKnobGrid(
            channelIndex = channelIndex,
            slotIndex = slotIndex,
            plugin = plugin,
            slot = slot,
            paramIndices = listOf(0, 1, 2, 3, 4, 5),
            accentColor = GhzAmber,
            isNarrow = isNarrow,
            isExpanded = isExpanded,
            onParamDrag = onParamDrag,
            onParamCommit = onParamCommit
        )
    }
}

/**
 * Goodhertz Tape / Wow Control-inspired Reel-to-Reel popup with dual animated tape spools.
 */
@Composable
fun GhzTapePopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.GHZ_TAPE
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val satAmt = meters[2].coerceIn(0f, 1f)
    val wowPhase = meters[3].coerceIn(0f, 1f)
    val flutAmt = meters[4].coerceIn(0f, 1f)

    val pSpeed = slot.params.getOrElse(5) { 0.50f }
    val pDrive = slot.params.getOrElse(0) { 0.35f }
    var localSpeed by remember(slot.pluginType, pSpeed) { mutableFloatStateOf(pSpeed) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GhzCreamPanel)
            .border(1.5.dp, GhzOlive.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(10.dp)
            .testTag("popup_ghz_tape_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "GHZ TAPE",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = GhzWarmInk
                )
                Text(
                    text = "REEL-TO-REEL • HYSTERESIS & FLUTTER",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 8.sp,
                    color = GhzMutedInk
                )
            }
            Text(
                text = "SAT %.0f%%".format(satAmt * 100f),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = GhzOlive
            )
        }

        // Animated Reel-to-Reel Tape Deck Visualizer
        val deckH = if (isExpanded) 124.dp else 94.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(deckH)
                .clip(RoundedCornerShape(7.dp))
                .background(GhzSlatePanel)
                .border(1.5.dp, GhzWarmInk.copy(alpha = 0.45f), RoundedCornerShape(7.dp))
                .testTag("popup_ghz_tape_reels")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val h = size.height
                val w = size.width
                val r = (h * 0.34f).coerceAtMost(w * 0.19f)
                val cy = h * 0.50f
                val leftCx = w * 0.27f
                val rightCx = w * 0.73f
                val speedMult = when (ghzSpeedIndex(localSpeed)) { 0 -> 1f; 1 -> 1.5f; else -> 2.4f }
                val baseAngle = if (slot.bypassed) 0f else (wowPhase * 2f * PI.toFloat() * speedMult)
                val wobbleY = if (slot.bypassed) 0f else sin(wowPhase * 12f) * flutAmt * 3.dp.toPx()

                // Tape bridge connecting reels
                drawLine(
                    color = Color(0xFF4F4639),
                    start = Offset(leftCx, cy + r * 0.85f + wobbleY),
                    end = Offset(rightCx, cy + r * 0.85f - wobbleY),
                    strokeWidth = 3.dp.toPx()
                )
                // Head block
                drawRect(
                    color = GhzOlive.copy(alpha = 0.85f),
                    topLeft = Offset(w * 0.44f, cy + r * 0.52f),
                    size = Size(w * 0.12f, h * 0.26f)
                )

                listOf(leftCx, rightCx).forEachIndexed { idx, cx ->
                    val ang = baseAngle + idx * 0.8f
                    drawCircle(color = Color(0xFF14171A), radius = r + 3.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(color = Color(0xFFDCD5C4), radius = r * 0.92f, center = Offset(cx, cy))
                    drawCircle(
                        color = GhzWarmInk.copy(alpha = 0.28f),
                        radius = r * (0.45f + pDrive * 0.18f),
                        center = Offset(cx, cy)
                    )
                    // 3 spinning flange spokes
                    for (s in 0 until 3) {
                        val a = ang + s * (2f * PI.toFloat() / 3f)
                        val ex = cx + cos(a) * r * 0.80f
                        val ey = cy + sin(a) * r * 0.80f
                        drawLine(
                            color = GhzSlatePanel,
                            start = Offset(cx, cy),
                            end = Offset(ex, ey),
                            strokeWidth = 5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    drawCircle(color = GhzOlive, radius = r * 0.24f, center = Offset(cx, cy))
                    drawCircle(color = GhzSlatePanel, radius = r * 0.10f, center = Offset(cx, cy))
                }
            }
            Text(
                text = ghzSpeedLabel(localSpeed),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = GhzOlive,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 5.dp)
            )
        }

        // Speed selector pills: 7.5 / 15 / 30 IPS
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            listOf(0.0f to "7.5 IPS", 0.5f to "15 IPS", 1.0f to "30 IPS").forEach { (norm, label) ->
                val sel = ghzSpeedIndex(localSpeed) == ghzSpeedIndex(norm)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) GhzOlive.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.55f))
                        .border(1.2.dp, if (sel) GhzOlive else GhzWarmInk.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .clickable {
                            localSpeed = norm
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                        .testTag("popup_tape_speed_${label.replace(" ", "_").lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (sel) GhzOlive else GhzWarmInk
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GhzSlatePanel)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            PluginMsRoutingBar(
                slot = slot,
                accentColor = GhzOlive,
                onSelectMode = { norm -> onParamCommit(MIXER_SLOT_MS_PARAM_INDEX, norm) }
            )
        }

        GhzKnobGrid(
            channelIndex = channelIndex,
            slotIndex = slotIndex,
            plugin = plugin,
            slot = slot,
            paramIndices = listOf(0, 1, 2, 3, 4, 6, 7),
            accentColor = GhzOlive,
            isNarrow = isNarrow,
            isExpanded = isExpanded,
            onParamDrag = onParamDrag,
            onParamCommit = onParamCommit
        )
    }
}

/**
 * Goodhertz Tupe-inspired Dual-Stage Tube + Tape Saturation popup with glowing vacuum tube
 * filament and real-time asymmetric harmonic transfer curve.
 */
@Composable
fun GhzTupePopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.GHZ_TUPE
    val meters = rememberSlotMeters(channelIndex, slotIndex, isEngineRunning, slot.bypassed)
    val inPk = meters[0].coerceIn(0f, 1.5f)
    val tubeGlow = meters[2].coerceIn(0f, 1f)
    val thdAmt = meters[4].coerceIn(0f, 1f)

    val pDrive = slot.params.getOrElse(0) { 0.32f }
    val pTube = slot.params.getOrElse(1) { 0.55f }
    val pTape = slot.params.getOrElse(2) { 0.42f }
    val pBias = slot.params.getOrElse(4) { 0.52f }
    val pMode = slot.params.getOrElse(5) { 1.00f }
    var localMode by remember(slot.pluginType, pMode) { mutableFloatStateOf(pMode) }
    val modeIdx = ghzTupeModeIndex(localMode)

    val curvePath = remember { Path() }
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(GhzCreamPanel)
            .border(1.5.dp, GhzTerracotta.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .padding(10.dp)
            .testTag("popup_ghz_tupe_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "GHZ TUPE",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = GhzWarmInk
                )
                Text(
                    text = "DUAL-STAGE TUBE + TAPE • EMPHASIS",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 8.sp,
                    color = GhzMutedInk
                )
            }
            Text(
                text = "THD %.0f%%".format(thdAmt * 100f),
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = GhzTerracotta
            )
        }

        // Visualizers: Glowing Vacuum Tube + Asymmetric Transfer Curve
        val vizH = if (isExpanded) 128.dp else 94.dp
        Row(
            modifier = Modifier.fillMaxWidth().height(vizH),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Vacuum Tube Filament Lamp
            Box(
                modifier = Modifier
                    .weight(0.75f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF1A1614))
                    .border(1.5.dp, GhzWarmInk.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                    .testTag("popup_ghz_tupe_lamp"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.50f
                    val glow = if (slot.bypassed) 0.05f else (0.22f + tubeGlow * 0.78f + pDrive * 0.2f).coerceIn(0f, 1f)
                    val radius = size.minDimension * (0.28f + glow * 0.18f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFFFE082).copy(alpha = glow),
                                GhzTerracotta.copy(alpha = glow * 0.55f),
                                Color.Transparent
                            ),
                            center = Offset(cx, cy),
                            radius = radius * 1.9f
                        ),
                        center = Offset(cx, cy),
                        radius = radius * 1.9f
                    )
                    // Glass tube envelope
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.22f),
                        topLeft = Offset(cx - radius * 0.72f, cy - size.height * 0.36f),
                        size = Size(radius * 1.44f, size.height * 0.72f),
                        style = Stroke(width = 1.6.dp.toPx()),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius * 0.6f, radius * 0.6f)
                    )
                    // Hot filament wires
                    drawLine(
                        color = Color(0xFFFFD54F).copy(alpha = glow),
                        start = Offset(cx - 5.dp.toPx(), cy - size.height * 0.18f),
                        end = Offset(cx - 5.dp.toPx(), cy + size.height * 0.18f),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = Color(0xFFFFB74D).copy(alpha = glow),
                        start = Offset(cx + 5.dp.toPx(), cy - size.height * 0.18f),
                        end = Offset(cx + 5.dp.toPx(), cy + size.height * 0.18f),
                        strokeWidth = 2.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
                Text(
                    text = "VALVE",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = Color(0xFFFFD54F).copy(alpha = 0.7f),
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)
                )
            }

            // Asymmetric Harmonic Transfer Curve (-1..+1)
            Box(
                modifier = Modifier
                    .weight(1.35f)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(6.dp))
                    .background(GhzSlatePanel)
                    .border(1.dp, GhzWarmInk.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                    .testTag("popup_ghz_tupe_curve")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val pad = 8.dp.toPx()
                    val w = (size.width - pad * 2f).coerceAtLeast(1f)
                    val h = (size.height - pad * 2f).coerceAtLeast(1f)
                    val cx = pad + w * 0.5f
                    val cy = pad + h * 0.5f
                    drawLine(Color.White.copy(alpha = 0.12f), Offset(pad, cy), Offset(pad + w, cy), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.12f), Offset(cx, pad), Offset(cx, pad + h), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.18f), Offset(pad, pad + h), Offset(pad + w, pad), 1.dp.toPx(), pathEffect = dash)

                    curvePath.reset()
                    for (i in 0..48) {
                        val x = -1.2f + (i / 48f) * 2.4f
                        val y = evaluateGhzTupeCurve(x, pDrive, pTube, pTape, pBias, modeIdx)
                        val px = cx + (x / 1.2f) * (w * 0.48f)
                        val py = cy - (y / 1.2f) * (h * 0.48f)
                        if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                    }
                    drawPath(
                        path = curvePath,
                        color = if (slot.bypassed) Color.Gray else GhzTerracotta,
                        style = Stroke(width = 2.4.dp.toPx())
                    )
                    if (!slot.bypassed && inPk > 0.01f) {
                        val dotX = inPk.coerceIn(0f, 1.2f)
                        val dotY = evaluateGhzTupeCurve(dotX, pDrive, pTube, pTape, pBias, modeIdx)
                        drawCircle(
                            color = Color(0xFFFFE082),
                            radius = 3.8.dp.toPx(),
                            center = Offset(cx + (dotX / 1.2f) * (w * 0.48f), cy - (dotY / 1.2f) * (h * 0.48f))
                        )
                    }
                }
                Text(
                    text = "HARMONIC TRANSFER",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.align(Alignment.TopStart).padding(5.dp)
                )
            }
        }

        // Character Mode Pills: OPTO / TRIODE / TAPE / BOTH
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            GHZ_TUPE_MODE_LABELS.forEachIndexed { idx, label ->
                val norm = idx / 3f
                val sel = modeIdx == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (sel) GhzTerracotta.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.55f))
                        .border(1.2.dp, if (sel) GhzTerracotta else GhzWarmInk.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                        .clickable {
                            localMode = norm
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                        .testTag("popup_tupe_mode_${label.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (sel) GhzTerracotta else GhzWarmInk
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(GhzSlatePanel)
                .padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            PluginMsRoutingBar(
                slot = slot,
                accentColor = GhzTerracotta,
                onSelectMode = { norm -> onParamCommit(MIXER_SLOT_MS_PARAM_INDEX, norm) }
            )
        }

        GhzKnobGrid(
            channelIndex = channelIndex,
            slotIndex = slotIndex,
            plugin = plugin,
            slot = slot,
            paramIndices = listOf(0, 1, 2, 3, 4, 6, 7),
            accentColor = GhzTerracotta,
            isNarrow = isNarrow,
            isExpanded = isExpanded,
            onParamDrag = onParamDrag,
            onParamCommit = onParamCommit
        )
    }
}

@Composable
private fun GhzKnobGrid(
    channelIndex: Int,
    slotIndex: Int,
    plugin: MixerPluginId,
    slot: MixerSlotConfig,
    paramIndices: List<Int>,
    accentColor: Color,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
    val perRow = if (isNarrow) 3 else 4
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        paramIndices.chunked(perRow).forEach { rowParams ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(GhzSlatePanel)
                    .padding(vertical = 6.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                rowParams.forEach { pIdx ->
                    val spec = plugin.params[pIdx]
                    val curVal = slot.params.getOrElse(pIdx) { spec.defaultNorm }
                    ParamKnob(
                        paramId = -1,
                        label = spec.name,
                        valueRange = 0f..1f,
                        initial = curVal,
                        defaultValue = spec.defaultNorm,
                        displayFormatter = spec.formatter,
                        accentColor = accentColor,
                        sizeDp = if (isExpanded) 50.dp else 44.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag ${plugin.shortName} ${spec.name}",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = pIdx,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = curVal,
                            colorHex = 0xFFD99B26L
                        ),
                        onCustomChange = { v -> onParamDrag(pIdx, v) },
                        onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                    )
                }
            }
        }
    }
}
