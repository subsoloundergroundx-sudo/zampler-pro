package com.example.ui.components

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.PadMode
import com.example.PadUiModel
import com.example.core.PerformanceScheduler
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

private const val NUM_PEAK_POINTS = 2000

@Composable
fun PadEditView(
    padIndex: Int,
    padModel: PadUiModel,
    onClose: () -> Unit,
    onSampleModified: (newDurationSec: Float, newWaveform: FloatArray) -> Unit,
    onUpdatePad: ((PadUiModel) -> Unit)? = null
) {
    val context = LocalContext.current
    val v = LocalPadForgeVisuals.current
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    // Audio Frame Bounds State
    var totalFrames by remember(padIndex) { mutableIntStateOf(NativeEngine.getPadFrames(padIndex).coerceAtLeast(1)) }
    var startFrame by remember(padIndex) { mutableIntStateOf(NativeEngine.getPadStartFrame(padIndex)) }
    var endFrame by remember(padIndex) {
        val loadedEnd = NativeEngine.getPadEndFrame(padIndex)
        mutableIntStateOf(if (loadedEnd > 0) loadedEnd else totalFrames)
    }
    val sampleRate = remember(padIndex) { NativeEngine.getPadSampleRate(padIndex).coerceAtLeast(8000) }

    // Waveform Peaks (~2000 min/max float pairs)
    var peaks by remember(padIndex) { mutableStateOf<FloatArray?>(null) }
    var isLoadingPeaks by remember(padIndex) { mutableStateOf(true) }
    var isProcessingDsp by remember { mutableStateOf(false) }

    // Zero-crossing Snapping Toggle
    var snapZeroCrossing by remember { mutableStateOf(false) }

    // Real-time Playhead polled at 30 fps (normalized 0.0..1.0 or -1.0)
    var playheadPosition by remember { mutableFloatStateOf(-1.0f) }

    // Background loader for detailed waveform min/max/rms peaks
    fun loadPeaks() {
        isLoadingPeaks = true
        coroutineScope.launch {
            val extractedPeaks = withContext(Dispatchers.Default) {
                NativeEngine.getWaveformDetail(padIndex, NUM_PEAK_POINTS)?.takeIf { it.isNotEmpty() }
                    ?: NativeEngine.getWaveformPeaks(padIndex, NUM_PEAK_POINTS)
            }
            totalFrames = NativeEngine.getPadFrames(padIndex).coerceAtLeast(1)
            startFrame = NativeEngine.getPadStartFrame(padIndex).coerceIn(0, totalFrames - 1)
            val currentEnd = NativeEngine.getPadEndFrame(padIndex)
            endFrame = if (currentEnd > startFrame && currentEnd <= totalFrames) currentEnd else totalFrames

            peaks = extractedPeaks
            isLoadingPeaks = false

            // Also generate compact 36-point overview for Pad Grid
            if (extractedPeaks != null && extractedPeaks.isNotEmpty()) {
                val isDetailRms = extractedPeaks.size >= 300 && (extractedPeaks.size % 3 == 0)
                val stride = if (isDetailRms) 3 else 2
                val totalCols = extractedPeaks.size / stride
                val miniOverview = FloatArray(36) { step ->
                    val peakIdx = (step * (totalCols / 36.0)).toInt().coerceIn(0, (totalCols - 1).coerceAtLeast(0))
                    val minVal = extractedPeaks[peakIdx * stride]
                    val maxVal = extractedPeaks[peakIdx * stride + 1]
                    maxOf(maxVal, -minVal).coerceIn(0.08f, 1.0f)
                }
                val durationSec = totalFrames.toFloat() / sampleRate.toFloat()
                onSampleModified(durationSec, miniOverview)
            }
        }
    }

    LaunchedEffect(padIndex) {
        loadPeaks()
    }

    // 30 fps Polling Loop for Real-time Playhead Indicator
    LaunchedEffect(padIndex) {
        while (isActive) {
            playheadPosition = NativeEngine.getPadPlayhead(padIndex)
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = true))
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("pad_edit_view"),
        color = v.bgPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .background(v.bgPanel)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(v.editorAccent)
                    )
                    Text(
                        text = "PAD %02d // WAVE EDIT".format(padIndex + 1),
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = v.editorAccent
                    )
                    Text(
                        text = "[%s]".format(padModel.name),
                        fontFamily = v.bodyFont,
                        fontSize = 11.sp,
                        color = v.textSecondary
                    )
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("close_edit_view_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close waveform editor",
                        tint = v.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Real-time Readouts: Start Frame/Time, End Frame/Time, Duration
            val startMs = (startFrame.toFloat() / sampleRate.toFloat() * 1000f).roundToInt()
            val endMs = (endFrame.toFloat() / sampleRate.toFloat() * 1000f).roundToInt()
            val selectionFrames = (endFrame - startFrame).coerceAtLeast(0)
            val selectionMs = (selectionFrames.toFloat() / sampleRate.toFloat() * 1000f).roundToInt()
            val totalMs = (totalFrames.toFloat() / sampleRate.toFloat() * 1000f).roundToInt()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .background(v.bgPanelElevated)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "START: %06d (%dms)".format(startFrame, startMs),
                        fontFamily = v.bodyFont,
                        fontSize = 10.sp,
                        color = v.statusPositive
                    )
                    Text(
                        text = "END:   %06d (%dms)".format(endFrame, endMs),
                        fontFamily = v.bodyFont,
                        fontSize = 10.sp,
                        color = v.editorSecondaryAccent
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "SEL: %dms [%.1f%%]".format(
                            selectionMs,
                            if (totalFrames > 0) (selectionFrames.toFloat() / totalFrames.toFloat() * 100f) else 0f
                        ),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = v.statusWarning
                    )
                    Text(
                        text = "TOT: %dms (%dHz)".format(totalMs, sampleRate),
                        fontFamily = v.bodyFont,
                        fontSize = 10.sp,
                        color = v.textSecondary
                    )
                }
            }

            // Main Interactive Waveform Display with Zero-Allocation Canvas & Draggable Touch Handles
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(v.editorWaveformBg)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(8.dp))
                    .testTag("waveform_container")
            ) {
                val containerWidthPx = constraints.maxWidth.toFloat()
                val containerHeightPx = constraints.maxHeight.toFloat()
                val containerWidthDp = maxWidth

                if (isLoadingPeaks || isProcessingDsp) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(28.dp),
                                color = v.editorAccent,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = if (isProcessingDsp) "DSP PROCESSING PCM..." else "COMPUTING PEAKS...",
                                fontFamily = v.bodyFont,
                                fontSize = 10.sp,
                                color = v.editorAccent
                            )
                        }
                    }
                } else if (peaks == null || totalFrames <= 0) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "NO AUDIO BUFFER LOADED",
                            fontFamily = v.bodyFont,
                            fontSize = 12.sp,
                            color = v.textSecondary
                        )
                    }
                } else {
                    val currentPeaks = peaks!!

                    // 1. Cached Koala-style min/max envelope + real RMS density core (0 redraws per playhead tick!)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithCache {
                                val w = size.width
                                val h = size.height
                                val midY = h * 0.5f
                                val halfH = h * 0.46f
                                val isDetailRms = currentPeaks.size >= 300 && (currentPeaks.size % 3 == 0)
                                val cols = if (isDetailRms) currentPeaks.size / 3 else currentPeaks.size / 2
                                val pxCols = if (cols > 0 && w >= 4f) cols.coerceAtMost(w.toInt().coerceIn(128, 1800)) else 0

                                val peakPath = Path()
                                val rmsPath = Path()
                                val spikeX = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                                val spikeTop = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                                val spikeBot = if (pxCols > 0) FloatArray(pxCols) else FloatArray(0)
                                var spikeCount = 0

                                if (pxCols > 1) {
                                    val stepX = w / (pxCols - 1).toFloat()
                                    val minArr = FloatArray(pxCols)
                                    val maxArr = FloatArray(pxCols)
                                    val rmsArr = FloatArray(pxCols)

                                    for (px in 0 until pxCols) {
                                        val c0 = (px * cols) / pxCols
                                        val c1 = (((px + 1) * cols) / pxCols).coerceAtLeast(c0 + 1).coerceAtMost(cols)
                                        var bMin = 0f
                                        var bMax = 0f
                                        var bRms = 0f
                                        for (c in c0 until c1) {
                                            if (isDetailRms) {
                                                val mn = currentPeaks[c * 3].coerceIn(-1f, 0f)
                                                val mx = currentPeaks[c * 3 + 1].coerceIn(0f, 1f)
                                                val rm = currentPeaks[c * 3 + 2].coerceIn(0f, 1f)
                                                if (mn < bMin) bMin = mn
                                                if (mx > bMax) bMax = mx
                                                if (rm > bRms) bRms = rm
                                            } else {
                                                val mn = currentPeaks[c * 2].coerceIn(-1f, 0f)
                                                val mx = currentPeaks[c * 2 + 1].coerceIn(0f, 1f)
                                                if (mn < bMin) bMin = mn
                                                if (mx > bMax) bMax = mx
                                                val est = (mx - mn) * 0.30f
                                                if (est > bRms) bRms = est
                                            }
                                        }
                                        minArr[px] = bMin
                                        maxArr[px] = bMax
                                        rmsArr[px] = bRms.coerceAtMost(maxOf(-bMin, bMax))
                                    }

                                    peakPath.moveTo(0f, midY - maxArr[0] * halfH)
                                    for (px in 1 until pxCols) {
                                        peakPath.lineTo(px * stepX, midY - maxArr[px] * halfH)
                                    }
                                    for (px in pxCols - 1 downTo 0) {
                                        peakPath.lineTo(px * stepX, midY - minArr[px] * halfH)
                                    }
                                    peakPath.close()

                                    rmsPath.moveTo(0f, midY - rmsArr[0] * halfH)
                                    for (px in 1 until pxCols) {
                                        rmsPath.lineTo(px * stepX, midY - rmsArr[px] * halfH)
                                    }
                                    for (px in pxCols - 1 downTo 0) {
                                        rmsPath.lineTo(px * stepX, midY + rmsArr[px] * halfH)
                                    }
                                    rmsPath.close()

                                    for (px in 0 until pxCols) {
                                        if ((maxArr[px] - minArr[px]) > rmsArr[px] * 2.15f + 0.03f) {
                                            spikeX[spikeCount] = px * stepX
                                            spikeTop[spikeCount] = midY - maxArr[px] * halfH
                                            spikeBot[spikeCount] = midY - minArr[px] * halfH
                                            spikeCount++
                                        }
                                    }
                                }

                                val accent = v.editorAccent
                                val secAccent = v.editorSecondaryAccent
                                val gridColor = v.editorBorder.copy(alpha = 0.42f)
                                val axisColor = v.editorBorder.copy(alpha = 0.78f)
                                val peakDimFill = accent.copy(alpha = 0.16f)
                                val rmsDimFill = accent.copy(alpha = 0.28f)
                                val peakActiveFill = accent.copy(alpha = 0.42f)
                                val peakContour = accent.copy(alpha = 0.90f)
                                val spikeColor = accent.copy(alpha = 0.72f)
                                val strokePeak = Stroke(width = 1.dp.toPx())
                                val hairlinePx = 1.dp.toPx()

                                onDrawBehind {
                                    // Subtle oscilloscope grid
                                    val gridCols = 8
                                    for (g in 1 until gridCols) {
                                        val gx = g * (w / gridCols)
                                        drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
                                    }
                                    drawLine(axisColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1f)

                                    val startRatio = (startFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                                    val endRatio = (endFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                                    val selStartX = startRatio * w
                                    val selEndX = endRatio * w

                                    if (selEndX > selStartX) {
                                        drawRect(
                                            color = secAccent.copy(alpha = 0.12f),
                                            topLeft = Offset(selStartX, 0f),
                                            size = Size(selEndX - selStartX, h)
                                        )
                                    }

                                    if (pxCols > 1) {
                                        drawPath(peakPath, color = peakDimFill)
                                        drawPath(rmsPath, color = rmsDimFill)

                                        clipRect(left = selStartX, top = 0f, right = selEndX, bottom = h) {
                                            drawPath(peakPath, color = peakActiveFill)
                                            drawPath(peakPath, color = peakContour, style = strokePeak)
                                            drawPath(rmsPath, color = accent)
                                            for (i in 0 until spikeCount) {
                                                val sx = spikeX[i]
                                                if (sx in selStartX..selEndX) {
                                                    drawLine(spikeColor, Offset(sx, spikeTop[i]), Offset(sx, spikeBot[i]), strokeWidth = hairlinePx)
                                                }
                                            }
                                            drawLine(Color.White.copy(alpha = 0.22f), Offset(selStartX, midY), Offset(selEndX, midY), strokeWidth = 1.dp.toPx())
                                        }
                                    }

                                    // Dim unselected overlays
                                    if (selStartX > 0f) {
                                        drawRect(Color.Black.copy(alpha = 0.30f), Offset(0f, 0f), Size(selStartX, h))
                                    }
                                    if (selEndX < w) {
                                        drawRect(Color.Black.copy(alpha = 0.30f), Offset(selEndX, 0f), Size(w - selEndX, h))
                                    }
                                }
                            }
                    )

                    // 1b. Isolated sibling playhead Canvas (only redraws 1 vertical line at 30fps!)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        if (playheadPosition in 0.0f..1.0f) {
                            val playheadX = playheadPosition * size.width
                            drawLine(
                                color = v.editorSecondaryAccent,
                                start = Offset(playheadX, 0f),
                                end = Offset(playheadX, size.height),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawCircle(
                                color = v.editorSecondaryAccent,
                                radius = 4.dp.toPx(),
                                center = Offset(playheadX, 6.dp.toPx())
                            )
                        }
                    }

                    // 2. Start Draggable Handle (Visual 2dp vertical line + 8-bit arrow badge, Hit Area >= 48dp)
                    val startFraction = (startFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                    val startHandleXDp = containerWidthDp * startFraction

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (with(density) { startHandleXDp.toPx() } - with(density) { 24.dp.toPx() }).roundToInt(),
                                    y = 0
                                )
                            }
                            .width(48.dp)
                            .fillMaxHeight()
                            .testTag("start_handle_touch_area")
                            .pointerInput(totalFrames, snapZeroCrossing, containerWidthPx) {
                                var accumX = 0f
                                detectDragGestures(
                                    onDragStart = {
                                        accumX = (startFrame.toFloat() / totalFrames.toFloat().coerceAtLeast(1f)) * containerWidthPx
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    accumX = (accumX + dragAmount.x).coerceIn(0f, containerWidthPx)
                                    val newFraction = (accumX / containerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    var newFrame = (newFraction * totalFrames).roundToInt()
                                    newFrame = newFrame.coerceIn(0, (endFrame - 32).coerceAtLeast(0))

                                    if (snapZeroCrossing) {
                                        newFrame = NativeEngine.findZeroCrossing(padIndex, newFrame, 400)
                                            .coerceIn(0, (endFrame - 32).coerceAtLeast(0))
                                    }

                                    startFrame = newFrame
                                    NativeEngine.setPadBounds(padIndex, startFrame, endFrame)
                                }
                            }
                    ) {
                        // Visual 2dp Line
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .align(Alignment.Center)
                                .background(v.statusPositive)
                        )
                        // Top Handle Badge [▶]
                        HandleBadge(
                            label = "▶",
                            color = v.statusPositive,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        // Bottom Handle Badge [▶]
                        HandleBadge(
                            label = "▶",
                            color = v.statusPositive,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }

                    // 3. End Draggable Handle (Visual 2dp vertical line + 8-bit arrow badge, Hit Area >= 48dp)
                    val endFraction = (endFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                    val endHandleXDp = containerWidthDp * endFraction

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (with(density) { endHandleXDp.toPx() } - with(density) { 24.dp.toPx() }).roundToInt(),
                                    y = 0
                                )
                            }
                            .width(48.dp)
                            .fillMaxHeight()
                            .testTag("end_handle_touch_area")
                            .pointerInput(totalFrames, snapZeroCrossing, containerWidthPx) {
                                var accumX = containerWidthPx
                                detectDragGestures(
                                    onDragStart = {
                                        accumX = (endFrame.toFloat() / totalFrames.toFloat().coerceAtLeast(1f)) * containerWidthPx
                                    }
                                ) { change, dragAmount ->
                                    change.consume()
                                    accumX = (accumX + dragAmount.x).coerceIn(0f, containerWidthPx)
                                    val newFraction = (accumX / containerWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    var newFrame = (newFraction * totalFrames).roundToInt()
                                    newFrame = newFrame.coerceIn((startFrame + 32).coerceAtMost(totalFrames), totalFrames)

                                    if (snapZeroCrossing) {
                                        newFrame = NativeEngine.findZeroCrossing(padIndex, newFrame, 400)
                                            .coerceIn((startFrame + 32).coerceAtMost(totalFrames), totalFrames)
                                    }

                                    endFrame = newFrame
                                    NativeEngine.setPadBounds(padIndex, startFrame, endFrame)
                                }
                            }
                    ) {
                        // Visual 2dp Line
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .align(Alignment.Center)
                                .background(v.editorSecondaryAccent)
                        )
                        // Top Handle Badge [◀]
                        HandleBadge(
                            label = "◀",
                            color = v.editorSecondaryAccent,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        // Bottom Handle Badge [◀]
                        HandleBadge(
                            label = "◀",
                            color = v.editorSecondaryAccent,
                            modifier = Modifier.align(Alignment.BottomCenter)
                        )
                    }
                }
            }

            // Quick Trimming Presets: [RESET FULL], [SNAP ZERO: ON/OFF], [LOOP MODE]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Snap to Zero Crossing Toggle
                RetroButton(
                    text = if (snapZeroCrossing) "SNAP ZERO: ON" else "SNAP ZERO: OFF",
                    color = if (snapZeroCrossing) v.statusPositive else v.textSecondary,
                    isActive = snapZeroCrossing,
                    modifier = Modifier.weight(1f),
                    testTag = "toggle_snap_zero",
                    onClick = { snapZeroCrossing = !snapZeroCrossing }
                )

                // Reset Selection to Full Sample
                RetroButton(
                    text = "SELECT ALL",
                    color = v.accentPrimary,
                    modifier = Modifier.weight(1f),
                    testTag = "select_all_button",
                    onClick = {
                        startFrame = 0
                        endFrame = totalFrames
                        NativeEngine.setPadBounds(padIndex, 0, totalFrames)
                    }
                )
            }

            // Transport & Preview Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Preview Pad Button
                RetroButton(
                    text = "▶ PREVIEW",
                    color = v.statusPositive,
                    isActive = true,
                    modifier = Modifier.weight(1.2f),
                    testTag = "preview_pad_button",
                    onClick = {
                        NativeEngine.triggerPad(padIndex, 1.0f)
                    }
                )

                // Stop All Audio
                RetroButton(
                    text = "■ STOP",
                    color = v.accentRecord,
                    modifier = Modifier.weight(0.8f),
                    testTag = "stop_preview_button",
                    onClick = {
                        NativeEngine.stopAll()
                    }
                )

                // Mode Selector Toggle: ONE-SHOT / GATE / LOOP
                RetroButton(
                    text = padModel.mode.label,
                    color = v.statusWarning,
                    modifier = Modifier.weight(1f),
                    testTag = "cycle_pad_mode_button",
                    onClick = {
                        val nextMode = when (padModel.mode) {
                            PadMode.ONE_SHOT -> PadMode.GATE
                            PadMode.GATE -> PadMode.LOOP
                            PadMode.LOOP -> PadMode.ONE_SHOT
                        }
                        NativeEngine.setPadMode(padIndex, nextMode)
                    }
                )
            }

            // Waveform DSP Operations: NORMALIZE, REVERSE, FADE IN, FADE OUT
            Text(
                text = "OFFLINE DSP OPERATIONS (LOCK-FREE SAMPLE SWAP)",
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = v.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )

            // Retro CRT Volume ADSR Envelope & Filter Response Graph Editor
            RetroAdsrEnvelopeEditor(
                pad = padModel,
                compact = false,
                onUpdatePad = { updated -> onUpdatePad?.invoke(updated) }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // NORMALIZE (Peak = 0.95)
                RetroButton(
                    text = "NORMALIZE",
                    color = v.statusPositive,
                    modifier = Modifier.weight(1f),
                    testTag = "normalize_sample_button",
                    onClick = {
                        isProcessingDsp = true
                        coroutineScope.launch {
                            val success = withContext(Dispatchers.Default) {
                                NativeEngine.normalizeSample(padIndex)
                            }
                            if (success) {
                                loadPeaks()
                                Toast.makeText(context, "Sample Normalized to 0.95", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to normalize", Toast.LENGTH_SHORT).show()
                            }
                            isProcessingDsp = false
                        }
                    }
                )

                // REVERSE
                RetroButton(
                    text = "REVERSE",
                    color = v.editorSecondaryAccent,
                    modifier = Modifier.weight(1f),
                    testTag = "reverse_sample_button",
                    onClick = {
                        isProcessingDsp = true
                        coroutineScope.launch {
                            val success = withContext(Dispatchers.Default) {
                                NativeEngine.reverseSample(padIndex)
                            }
                            if (success) {
                                loadPeaks()
                                Toast.makeText(context, "Sample Reversed", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Failed to reverse", Toast.LENGTH_SHORT).show()
                            }
                            isProcessingDsp = false
                        }
                    }
                )

                // FADE IN
                RetroButton(
                    text = "FADE IN",
                    color = v.accentPrimary,
                    modifier = Modifier.weight(1f),
                    testTag = "fade_in_button",
                    onClick = {
                        isProcessingDsp = true
                        coroutineScope.launch {
                            val fadeLen = (sampleRate * 0.05f).toInt() // 50ms fade
                            val success = withContext(Dispatchers.Default) {
                                NativeEngine.fadeSample(padIndex, isFadeIn = true, fadeFrames = fadeLen)
                            }
                            if (success) {
                                loadPeaks()
                                Toast.makeText(context, "Fade In Applied (50ms)", Toast.LENGTH_SHORT).show()
                            }
                            isProcessingDsp = false
                        }
                    }
                )

                // FADE OUT
                RetroButton(
                    text = "FADE OUT",
                    color = v.statusWarning,
                    modifier = Modifier.weight(1f),
                    testTag = "fade_out_button",
                    onClick = {
                        isProcessingDsp = true
                        coroutineScope.launch {
                            val fadeLen = (sampleRate * 0.05f).toInt() // 50ms fade
                            val success = withContext(Dispatchers.Default) {
                                NativeEngine.fadeSample(padIndex, isFadeIn = false, fadeFrames = fadeLen)
                            }
                            if (success) {
                                loadPeaks()
                                Toast.makeText(context, "Fade Out Applied (50ms)", Toast.LENGTH_SHORT).show()
                            }
                            isProcessingDsp = false
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun HandleBadge(
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .padding(vertical = 2.dp)
            .size(20.dp, 16.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color)
            .border(1.dp, v.bgPrimary, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = v.bgPrimary,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun RetroButton(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    isActive: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val r = v.cornerRadiusDp.coerceAtLeast(3.dp)
    Surface(
        modifier = modifier
            .height(48.dp) // Minimum 48dp touch target
            .clip(RoundedCornerShape(r))
            .border(
                1.dp,
                if (isActive) color else v.borderColor,
                RoundedCornerShape(r)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (isActive) color.copy(alpha = 0.16f) else v.bgPanelElevated
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
