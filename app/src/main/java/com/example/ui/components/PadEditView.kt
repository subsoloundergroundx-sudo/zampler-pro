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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroGlassSurface
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val NUM_PEAK_POINTS = 2000

@Composable
fun PadEditView(
    padIndex: Int,
    padModel: PadUiModel,
    onClose: () -> Unit,
    onSampleModified: (newDurationSec: Float, newWaveform: FloatArray) -> Unit
) {
    val context = LocalContext.current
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

    // Background loader for waveform min/max peaks
    fun loadPeaks() {
        isLoadingPeaks = true
        coroutineScope.launch {
            val extractedPeaks = withContext(Dispatchers.Default) {
                NativeEngine.getWaveformPeaks(padIndex, NUM_PEAK_POINTS)
            }
            totalFrames = NativeEngine.getPadFrames(padIndex).coerceAtLeast(1)
            startFrame = NativeEngine.getPadStartFrame(padIndex).coerceIn(0, totalFrames - 1)
            val currentEnd = NativeEngine.getPadEndFrame(padIndex)
            endFrame = if (currentEnd > startFrame && currentEnd <= totalFrames) currentEnd else totalFrames

            peaks = extractedPeaks
            isLoadingPeaks = false

            // Also generate compact 36-point overview for Pad Grid
            if (extractedPeaks != null) {
                val miniOverview = FloatArray(36) { step ->
                    val peakIdx = (step * (NUM_PEAK_POINTS / 36)).coerceIn(0, NUM_PEAK_POINTS - 1)
                    val maxVal = extractedPeaks[peakIdx * 2 + 1]
                    val minVal = extractedPeaks[peakIdx * 2]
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
        color = RetroDarkBg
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
                    .clip(RoundedCornerShape(8.dp))
                    .background(RetroPanelBg)
                    .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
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
                            .background(PastelMint)
                    )
                    Text(
                        text = "PAD %02d // WAVE EDIT".format(padIndex + 1),
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = PastelMint
                    )
                    Text(
                        text = "[%s]".format(padModel.name),
                        fontFamily = HelveticaFontFamily,
                        fontSize = 11.sp,
                        color = RetroTextSecondary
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
                        tint = RetroTextPrimary,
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
                    .clip(RoundedCornerShape(6.dp))
                    .background(RetroGlassSurface)
                    .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "START: %06d (%dms)".format(startFrame, startMs),
                        fontFamily = HelveticaFontFamily,
                        fontSize = 10.sp,
                        color = PastelMint
                    )
                    Text(
                        text = "END:   %06d (%dms)".format(endFrame, endMs),
                        fontFamily = HelveticaFontFamily,
                        fontSize = 10.sp,
                        color = PastelPink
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
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = PastelYellow
                    )
                    Text(
                        text = "TOT: %dms (%dHz)".format(totalMs, sampleRate),
                        fontFamily = HelveticaFontFamily,
                        fontSize = 10.sp,
                        color = RetroTextDisabled
                    )
                }
            }

            // Main Interactive Waveform Display with Zero-Allocation Canvas & Draggable Touch Handles
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RetroPanelBg)
                    .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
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
                                color = PastelMint,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = if (isProcessingDsp) "DSP PROCESSING PCM..." else "COMPUTING PEAKS...",
                                fontFamily = HelveticaFontFamily,
                                fontSize = 10.sp,
                                color = PastelMint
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
                            fontFamily = HelveticaFontFamily,
                            fontSize = 12.sp,
                            color = RetroTextDisabled
                        )
                    }
                } else {
                    val currentPeaks = peaks!!

                    // 1. Zero-Allocation Canvas: Draws grid, waveform peaks, selection highlight, and playhead
                    Canvas(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        val w = size.width
                        val h = size.height
                        val midY = h * 0.5f

                        // Subtle 8-Bit Oscilloscope Grid Lines
                        val gridCols = 8
                        for (g in 1 until gridCols) {
                            val gx = g * (w / gridCols)
                            drawLine(
                                color = RetroBorder.copy(alpha = 0.4f),
                                start = Offset(gx, 0f),
                                end = Offset(gx, h),
                                strokeWidth = 1f
                            )
                        }
                        drawLine(
                            color = RetroBorder.copy(alpha = 0.7f),
                            start = Offset(0f, midY),
                            end = Offset(w, midY),
                            strokeWidth = 1f
                        )

                        // Selection Region Highlight
                        val startRatio = (startFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                        val endRatio = (endFrame.toFloat() / totalFrames.toFloat()).coerceIn(0f, 1f)
                        val selStartX = startRatio * w
                        val selEndX = endRatio * w

                        if (selEndX > selStartX) {
                            drawRect(
                                color = PastelMint.copy(alpha = 0.12f),
                                topLeft = Offset(selStartX, 0f),
                                size = Size(selEndX - selStartX, h)
                            )
                        }

                        // Dimmed unselected regions
                        if (selStartX > 0f) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.35f),
                                topLeft = Offset(0f, 0f),
                                size = Size(selStartX, h)
                            )
                        }
                        if (selEndX < w) {
                            drawRect(
                                color = Color.Black.copy(alpha = 0.35f),
                                topLeft = Offset(selEndX, 0f),
                                size = Size(w - selEndX, h)
                            )
                        }

                        // Draw Waveform Peak Vertical Columns
                        val colStep = w / NUM_PEAK_POINTS.toFloat()
                        val halfH = (h * 0.46f)

                        for (p in 0 until NUM_PEAK_POINTS) {
                            val x = p * colStep
                            val minVal = currentPeaks[p * 2]
                            val maxVal = currentPeaks[p * 2 + 1]

                            val isInsideSelection = x in selStartX..selEndX
                            val colColor = if (isInsideSelection) PastelMint else RetroTextDisabled.copy(alpha = 0.55f)

                            val yTop = midY - (maxVal * halfH)
                            val yBottom = midY - (minVal * halfH)

                            drawLine(
                                color = colColor,
                                start = Offset(x, yTop),
                                end = Offset(x, yBottom),
                                strokeWidth = maxOf(1f, colStep)
                            )
                        }

                        // Real-time Playhead Indicator (Zero lock polling at 30 fps)
                        if (playheadPosition in 0.0f..1.0f) {
                            val playheadX = playheadPosition * w
                            drawLine(
                                color = PastelYellow,
                                start = Offset(playheadX, 0f),
                                end = Offset(playheadX, h),
                                strokeWidth = 2.dp.toPx()
                            )
                            drawCircle(
                                color = PastelYellow,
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
                                .background(PastelMint)
                        )
                        // Top Handle Badge [▶]
                        HandleBadge(
                            label = "▶",
                            color = PastelMint,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        // Bottom Handle Badge [▶]
                        HandleBadge(
                            label = "▶",
                            color = PastelMint,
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
                                .background(PastelPink)
                        )
                        // Top Handle Badge [◀]
                        HandleBadge(
                            label = "◀",
                            color = PastelPink,
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                        // Bottom Handle Badge [◀]
                        HandleBadge(
                            label = "◀",
                            color = PastelPink,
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
                    color = if (snapZeroCrossing) PastelMint else RetroTextDisabled,
                    isActive = snapZeroCrossing,
                    modifier = Modifier.weight(1f),
                    testTag = "toggle_snap_zero",
                    onClick = { snapZeroCrossing = !snapZeroCrossing }
                )

                // Reset Selection to Full Sample
                RetroButton(
                    text = "SELECT ALL",
                    color = PastelBlue,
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
                    color = RetroPlayGreen,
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
                    color = RetroRecordRed,
                    modifier = Modifier.weight(0.8f),
                    testTag = "stop_preview_button",
                    onClick = {
                        NativeEngine.stopAll()
                    }
                )

                // Mode Selector Toggle: ONE-SHOT / GATE / LOOP
                RetroButton(
                    text = padModel.mode.label,
                    color = PastelYellow,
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
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = RetroTextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // NORMALIZE (Peak = 0.95)
                RetroButton(
                    text = "NORMALIZE",
                    color = PastelMint,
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
                    color = PastelPink,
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
                    color = PastelBlue,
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
                    color = PastelYellow,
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
    Box(
        modifier = modifier
            .padding(vertical = 2.dp)
            .size(20.dp, 16.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(color)
            .border(1.dp, RetroDarkBg, RoundedCornerShape(3.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = RetroDarkBg,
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
    Surface(
        modifier = modifier
            .height(48.dp) // Minimum 48dp touch target
            .clip(RoundedCornerShape(6.dp))
            .border(
                1.dp,
                if (isActive) color else RetroBorder,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onClick)
            .testTag(testTag),
        color = if (isActive) color.copy(alpha = 0.16f) else RetroGlassSurface
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = color,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
