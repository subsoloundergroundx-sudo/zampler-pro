package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.NativeEngine
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.xperiaSkeuomorphicBevel
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Floating real-time stereo X-Y Vectorscope (Lissajous phase scope) widget.
 * - Zero allocations inside `onDraw` / frame loop (reuses pre-allocated `FloatArray` + `Path`).
 * - Click-through in Play Mode so pads/controls behind a transparent overlay remain fully playable.
 * - Draggable, pinch-resizable, and opacity-adjustable (`10%..100%`) in Layout Edit Mode.
 */
@Composable
fun VectorscopeWidgetOverlay(
    config: VisualizerWidgetConfig,
    isEditMode: Boolean,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    onUpdatePlacement: (xFrac: Float, yFrac: Float, scale: Float) -> Unit,
    onUpdateOpacity: (Float) -> Unit,
    onTogglePin: () -> Unit = {},
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!config.vectorscopeEnabled) return
    val isPinned = config.vectorscopePinned
    val canMove = isEditMode || !isPinned
    val v = LocalPadForgeVisuals.current
    val baseSizePx = (viewportWidthPx * 0.42f).coerceIn(220f, 440f)
    val scale = config.vectorscopeScale.coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE)
    val widthPx = baseSizePx * scale
    val heightPx = baseSizePx * scale + if (isEditMode) 118f else 0f
    val maxSlackX = (viewportWidthPx - widthPx).coerceAtLeast(1f)
    val maxSlackY = (viewportHeightPx - heightPx).coerceAtLeast(1f)

    var dragDx by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var pinchScale by remember { mutableFloatStateOf(1f) }

    val latestConfig by rememberUpdatedState(config)
    val latestOnPlacement by rememberUpdatedState(onUpdatePlacement)

    // Pre-allocated audio buffers (zero GC per frame)
    val sampleCount = 256
    val bufL = remember { FloatArray(sampleCount) }
    val bufR = remember { FloatArray(sampleCount) }
    val tracePath = remember { Path() }
    var frameTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos {
                NativeEngine.readLiveScopeStereo(bufL, bufR)
                frameTick++
            }
        }
    }

    val curX = (config.vectorscopePosXFrac * maxSlackX + dragDx).coerceIn(0f, maxSlackX)
    val curY = (config.vectorscopePosYFrac * maxSlackY + dragDy).coerceIn(0f, maxSlackY)
    val corner = v.cornerRadiusDp.coerceAtLeast(6.dp)
    val bgAlpha = (config.vectorscopeOpacity.coerceIn(0.10f, 1.0f) * 0.80f)
    val traceAlpha = config.vectorscopeOpacity.coerceIn(0.15f, 1.0f)

    val rootMod = modifier
        .offset { IntOffset(curX.roundToInt(), curY.roundToInt()) }
        .zIndex(if (isEditMode) 68f else 18f)
        .graphicsLayer {
            scaleX = pinchScale
            scaleY = pinchScale
        }
        .width((156f * scale).coerceIn(108f, 260f).dp)
        .clip(RoundedCornerShape(corner))
        .background(v.bgPanelDeep.copy(alpha = bgAlpha))
        .xperiaSkeuomorphicBevel(
            enabled = v.isSkeuomorphic && bgAlpha > 0.25f,
            cornerRadius = corner,
            glossAlpha = 0.14f
        )
        .border(
            width = if (isEditMode) 1.5.dp else 1.dp,
            color = if (isEditMode) v.accentPrimary else v.borderColor.copy(alpha = (traceAlpha * 0.85f).coerceIn(0.25f, 0.9f)),
            shape = RoundedCornerShape(corner)
        )
        .then(
            if (canMove) {
                Modifier
                    .pointerInput(maxSlackX, maxSlackY) {
                        detectDragGestures(
                            onDrag = { change, amount ->
                                change.consume()
                                dragDx += amount.x
                                dragDy += amount.y
                            },
                            onDragEnd = {
                                val nx = ((latestConfig.vectorscopePosXFrac * maxSlackX + dragDx) / maxSlackX).coerceIn(0f, 1f)
                                val ny = ((latestConfig.vectorscopePosYFrac * maxSlackY + dragDy) / maxSlackY).coerceIn(0f, 1f)
                                dragDx = 0f
                                dragDy = 0f
                                latestOnPlacement(nx, ny, latestConfig.vectorscopeScale)
                            },
                            onDragCancel = {
                                dragDx = 0f
                                dragDy = 0f
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var pinching = false
                            var s = latestConfig.vectorscopeScale
                            while (true) {
                                val evt = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = evt.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    val z = evt.calculateZoom()
                                    if (abs(z - 1f) > 0.005f) {
                                        pinching = true
                                        s = (s * z).coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE)
                                        pinchScale = (s / latestConfig.vectorscopeScale.coerceAtLeast(0.4f)).coerceIn(0.6f, 1.8f)
                                        evt.changes.forEach { it.consume() }
                                    }
                                } else if (pressed == 0) {
                                    if (pinching) {
                                        pinchScale = 1f
                                        latestOnPlacement(latestConfig.vectorscopePosXFrac, latestConfig.vectorscopePosYFrac, s)
                                    }
                                    break
                                }
                            }
                        }
                    }
            } else Modifier
        )
        .testTag("widget_vectorscope")

    Column(modifier = rootMod) {
        if (isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(v.bgPanel.copy(alpha = 0.88f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "VEC ${(config.vectorscopeOpacity * 100f).roundToInt()}%",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 8.sp,
                    color = v.accentPrimary,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onRemove() }
                        .semantics { contentDescription = "Remover widget Vectorscope" }
                        .testTag("widget_vectorscope_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = v.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }

        val scopeDp = (146f * scale).coerceIn(96f, 240f).dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(scopeDp)
                .padding(4.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val r = min(w, h) * 0.45f
                val gridColor = v.textSecondary.copy(alpha = 0.22f * traceAlpha)

                // Polar crosshair + 45° diagonal stereo guides (L / R / M / S)
                drawCircle(color = gridColor, radius = r, center = Offset(cx, cy), style = Stroke(width = 1.dp.toPx()))
                drawCircle(color = gridColor.copy(alpha = gridColor.alpha * 0.55f), radius = r * 0.55f, center = Offset(cx, cy), style = Stroke(width = 0.8.dp.toPx()))
                val diag = r * 0.7071f
                drawLine(gridColor, Offset(cx - diag, cy - diag), Offset(cx + diag, cy + diag), strokeWidth = 0.8.dp.toPx())
                drawLine(gridColor, Offset(cx - diag, cy + diag), Offset(cx + diag, cy - diag), strokeWidth = 0.8.dp.toPx())
                drawLine(gridColor, Offset(cx, cy - r), Offset(cx, cy + r), strokeWidth = 0.8.dp.toPx())
                drawLine(gridColor, Offset(cx - r, cy), Offset(cx + r, cy), strokeWidth = 0.8.dp.toPx())

                // Lissajous X-Y path (Mid on Y, Side on X)
                tracePath.reset()
                var maxAmp = 0f
                for (i in 0 until sampleCount) {
                    val l = bufL[i]
                    val rv = bufR[i]
                    val a = abs(l) + abs(rv)
                    if (a > maxAmp) maxAmp = a
                    val x = cx + ((rv - l) * 0.7071f) * r * 1.15f
                    val y = cy - ((l + rv) * 0.7071f) * r * 1.15f
                    if (i == 0) tracePath.moveTo(x, y) else tracePath.lineTo(x, y)
                }

                val hasSignal = maxAmp > 0.004f
                if (hasSignal) {
                    drawPath(
                        path = tracePath,
                        color = v.accentPrimary.copy(alpha = 0.30f * traceAlpha),
                        style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = tracePath,
                        color = v.accentSecondary.copy(alpha = 0.90f * traceAlpha),
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                } else {
                    drawCircle(
                        color = v.accentPrimary.copy(alpha = 0.45f * traceAlpha),
                        radius = 3.dp.toPx(),
                        center = Offset(cx, cy)
                    )
                }
            }

            // Pin / Unpin button (48dp touch target) always accessible to lock or release widget position
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isPinned) v.accentPrimary.copy(alpha = 0.85f) else v.bgPanel.copy(alpha = 0.55f))
                    .clickable { onTogglePin() }
                    .semantics { contentDescription = if (isPinned) "Desafixar Vectorscope" else "Fixar Vectorscope" }
                    .testTag("widget_vectorscope_pin"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = if (isPinned) v.onAccentPrimary else v.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }

            if (!isEditMode) {
                Text(
                    text = if (isPinned) "XY PIN" else "XY",
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    color = v.textSecondary.copy(alpha = 0.65f * traceAlpha),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(2.dp)
                )
            }
        }

        if (isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(v.bgPanel.copy(alpha = 0.90f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("α", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.textSecondary)
                Slider(
                    value = config.vectorscopeOpacity.coerceIn(0.10f, 1.0f),
                    onValueChange = onUpdateOpacity,
                    valueRange = 0.10f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = v.accentPrimary,
                        activeTrackColor = v.accentPrimary,
                        inactiveTrackColor = v.borderColor
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(30.dp)
                        .semantics { contentDescription = "Transparência do Vectorscope" }
                        .testTag("widget_vectorscope_opacity_slider")
                )
            }
        }
    }
}

/**
 * Floating real-time scrolling Oscilloscope widget.
 * - Speed multiplier: `1x, 2x, 3x, 5x, 6x` (samples decimated/swept across the window smoothly).
 * - Target frame rate: `30 FPS` or `60 FPS`.
 * - Zero GC inside `onDraw` and frame loop (reuses pre-allocated `FloatArray` + `Path`).
 */
@Composable
fun OscilloscopeWidgetOverlay(
    config: VisualizerWidgetConfig,
    isEditMode: Boolean,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    onUpdatePlacement: (xFrac: Float, yFrac: Float, scale: Float) -> Unit,
    onUpdateSpeed: (Int) -> Unit,
    onUpdateFps: (Int) -> Unit,
    onTogglePin: () -> Unit = {},
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!config.oscilloscopeEnabled) return
    val isPinned = config.oscilloscopePinned
    val canMove = isEditMode || !isPinned
    val v = LocalPadForgeVisuals.current
    val scale = config.oscilloscopeScale.coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE)
    val baseWPx = (viewportWidthPx * 0.46f).coerceIn(240f, 520f)
    val widthPx = baseWPx * scale
    val heightPx = (140f * scale) + if (isEditMode) 150f else 0f
    val maxSlackX = (viewportWidthPx - widthPx).coerceAtLeast(1f)
    val maxSlackY = (viewportHeightPx - heightPx).coerceAtLeast(1f)

    var dragDx by remember { mutableFloatStateOf(0f) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var pinchScale by remember { mutableFloatStateOf(1f) }

    val latestConfig by rememberUpdatedState(config)
    val latestOnPlacement by rememberUpdatedState(onUpdatePlacement)

    // Pre-allocated rolling audio buffers (zero GC churn per frame)
    val ringSize = 256
    val rawL = remember { FloatArray(512) }
    val rawR = remember { FloatArray(512) }
    val scrollWave = remember { FloatArray(ringSize) }
    val wavePath = remember { Path() }
    val fillPath = remember { Path() }
    var scrollHead by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableIntStateOf(0) }

    val targetFps = if (config.oscilloscopeFps == 30) 30 else 60
    val speedX = config.oscilloscopeSpeedX.coerceIn(1, 6)

    LaunchedEffect(targetFps, speedX) {
        val minIntervalNs = if (targetFps == 30) 31_000_000L else 14_000_000L
        var lastNs = 0L
        while (isActive) {
            withFrameNanos { nowNs ->
                if (nowNs - lastNs >= minIntervalNs) {
                    lastNs = nowNs
                    NativeEngine.readLiveScopeStereo(rawL, rawR)
                    // Append `speedX` fresh waveform slices into the rolling buffer each frame
                    val step = (rawL.size / (speedX * 2).coerceAtLeast(1)).coerceAtLeast(1)
                    var h = scrollHead
                    for (k in 0 until (speedX * 2)) {
                        val srcIdx = (rawL.size - 1 - ((speedX * 2 - 1 - k) * step)).coerceIn(0, rawL.lastIndex)
                        scrollWave[h] = (rawL[srcIdx] + rawR[srcIdx]) * 0.5f
                        h = (h + 1) % ringSize
                    }
                    scrollHead = h
                    frameTick++
                }
            }
        }
    }

    val curX = (config.oscilloscopePosXFrac * maxSlackX + dragDx).coerceIn(0f, maxSlackX)
    val curY = (config.oscilloscopePosYFrac * maxSlackY + dragDy).coerceIn(0f, maxSlackY)
    val corner = v.cornerRadiusDp.coerceAtLeast(6.dp)

    val rootMod = modifier
        .offset { IntOffset(curX.roundToInt(), curY.roundToInt()) }
        .zIndex(if (isEditMode) 69f else 19f)
        .graphicsLayer {
            scaleX = pinchScale
            scaleY = pinchScale
        }
        .width((184f * scale).coerceIn(132f, 300f).dp)
        .clip(RoundedCornerShape(corner))
        .background(v.bgPanelDeep.copy(alpha = 0.84f))
        .xperiaSkeuomorphicBevel(
            enabled = v.isSkeuomorphic,
            cornerRadius = corner,
            glossAlpha = 0.14f
        )
        .border(
            width = if (isEditMode) 1.5.dp else 1.dp,
            color = if (isEditMode) v.accentPrimary else v.borderColor.copy(alpha = 0.78f),
            shape = RoundedCornerShape(corner)
        )
        .then(
            if (canMove) {
                Modifier
                    .pointerInput(maxSlackX, maxSlackY) {
                        detectDragGestures(
                            onDrag = { change, amount ->
                                change.consume()
                                dragDx += amount.x
                                dragDy += amount.y
                            },
                            onDragEnd = {
                                val nx = ((latestConfig.oscilloscopePosXFrac * maxSlackX + dragDx) / maxSlackX).coerceIn(0f, 1f)
                                val ny = ((latestConfig.oscilloscopePosYFrac * maxSlackY + dragDy) / maxSlackY).coerceIn(0f, 1f)
                                dragDx = 0f
                                dragDy = 0f
                                latestOnPlacement(nx, ny, latestConfig.oscilloscopeScale)
                            },
                            onDragCancel = {
                                dragDx = 0f
                                dragDy = 0f
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var pinching = false
                            var s = latestConfig.oscilloscopeScale
                            while (true) {
                                val evt = awaitPointerEvent(PointerEventPass.Initial)
                                val pressed = evt.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    val z = evt.calculateZoom()
                                    if (abs(z - 1f) > 0.005f) {
                                        pinching = true
                                        s = (s * z).coerceIn(MIN_VISUALIZER_SCALE, MAX_VISUALIZER_SCALE)
                                        pinchScale = (s / latestConfig.oscilloscopeScale.coerceAtLeast(0.4f)).coerceIn(0.6f, 1.8f)
                                        evt.changes.forEach { it.consume() }
                                    }
                                } else if (pressed == 0) {
                                    if (pinching) {
                                        pinchScale = 1f
                                        latestOnPlacement(latestConfig.oscilloscopePosXFrac, latestConfig.oscilloscopePosYFrac, s)
                                    }
                                    break
                                }
                            }
                        }
                    }
            } else Modifier
        )
        .testTag("widget_oscilloscope")

    Column(modifier = rootMod) {
        if (isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(v.bgPanel.copy(alpha = 0.90f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "OSC ${speedX}x • ${targetFps}FPS",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 8.sp,
                    color = v.accentPrimary,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(28.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onRemove() }
                        .semantics { contentDescription = "Remover widget Osciloscópio" }
                        .testTag("widget_oscilloscope_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = v.textSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((78f * scale).coerceIn(56f, 140f).dp)
                .padding(horizontal = 4.dp, vertical = 3.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                @Suppress("UNUSED_VARIABLE")
                val tick = frameTick
                val w = size.width
                val h = size.height
                val midY = h * 0.5f

                // Center baseline + subtle amplitude guide lines
                val gridCol = v.textSecondary.copy(alpha = 0.16f)
                drawLine(gridCol, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.dp.toPx())
                drawLine(gridCol.copy(alpha = 0.10f), Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 0.8.dp.toPx())
                drawLine(gridCol.copy(alpha = 0.10f), Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 0.8.dp.toPx())

                // Scrolling time-domain waveform
                wavePath.reset()
                fillPath.reset()
                fillPath.moveTo(0f, midY)
                val stepX = w / (ringSize - 1).coerceAtLeast(1).toFloat()
                val ampPx = h * 0.44f
                for (i in 0 until ringSize) {
                    val idx = (scrollHead + i) % ringSize
                    val x = i * stepX
                    val y = midY - scrollWave[idx].coerceIn(-1.1f, 1.1f) * ampPx
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                fillPath.lineTo(w, midY)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            v.accentPrimary.copy(alpha = 0.24f),
                            v.accentPrimary.copy(alpha = 0.04f),
                            v.accentPrimary.copy(alpha = 0.24f)
                        ),
                        startY = 0f,
                        endY = h
                    )
                )
                drawPath(
                    path = wavePath,
                    color = v.accentPrimary,
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Pin / Unpin button (48dp touch target) always accessible to lock or release widget position
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isPinned) v.accentPrimary.copy(alpha = 0.85f) else v.bgPanel.copy(alpha = 0.55f))
                    .clickable { onTogglePin() }
                    .semantics { contentDescription = if (isPinned) "Desafixar Osciloscópio" else "Fixar Osciloscópio" }
                    .testTag("widget_oscilloscope_pin"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.PushPin,
                    contentDescription = null,
                    tint = if (isPinned) v.onAccentPrimary else v.textSecondary,
                    modifier = Modifier.size(13.dp)
                )
            }

            if (!isEditMode) {
                Text(
                    text = "${speedX}x • ${targetFps}${if (isPinned) " PIN" else ""}",
                    fontSize = 7.sp,
                    fontWeight = FontWeight.Bold,
                    color = v.textSecondary.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                )
            }
        }

        if (isEditMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(v.bgPanel.copy(alpha = 0.90f))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ALLOWED_OSCILLOSCOPE_SPEEDS.forEach { sp ->
                    val sel = speedX == sp
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(26.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) v.accentPrimary else v.bgSurface)
                            .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(4.dp))
                            .clickable { onUpdateSpeed(sp) }
                            .testTag("widget_osc_speed_${sp}x"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${sp}x",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) v.onAccentPrimary else v.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(v.bgPanel.copy(alpha = 0.90f))
                    .padding(start = 4.dp, end = 4.dp, bottom = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ALLOWED_OSCILLOSCOPE_FPS.forEach { fps ->
                    val sel = targetFps == fps
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) v.accentSecondary else v.bgSurface)
                            .border(1.dp, if (sel) v.accentSecondary else v.borderColor, RoundedCornerShape(4.dp))
                            .clickable { onUpdateFps(fps) }
                            .testTag("widget_osc_fps_$fps"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${fps} FPS",
                            fontSize = 7.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) v.onAccentSecondary else v.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
