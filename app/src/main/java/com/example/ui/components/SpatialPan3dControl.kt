package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.abs
import kotlin.math.roundToInt

private val SpatialAirColor = Color(0xFF4FC3F7)
private val SpatialLowColor = Color(0xFFFFB74D)

private fun spatialElevationColor(z: Float, centerColor: Color): Color {
    val cz = z.coerceIn(-1f, 1f)
    return when {
        cz >= 0f -> lerp(centerColor, SpatialAirColor, cz)
        else -> lerp(centerColor, SpatialLowColor, -cz)
    }
}

private fun compactSpatialLabel(x: Float, y: Float, z: Float): String {
    if (abs(x) < 0.04f && abs(y) < 0.04f && abs(z) < 0.04f) return "3D"
    return when {
        abs(x) >= abs(y) && abs(x) >= abs(z) -> {
            val pct = (abs(x) * 100f).roundToInt()
            if (x < 0f) "L$pct" else "R$pct"
        }
        abs(y) >= abs(z) -> {
            val pct = (abs(y) * 100f).roundToInt()
            if (y > 0f) "F$pct" else "B$pct"
        }
        else -> {
            val pct = (abs(z) * 100f).roundToInt()
            if (z > 0f) "Z+$pct" else "Z-$pct"
        }
    }
}

/**
 * Compact interactive 3D XYZ spatial radar placed at the bottom of each mixer channel strip.
 * - Drag horizontally/vertically for real-time X (L/R) and Y (Back/Front) positioning.
 * - Tap to open the expanded 3D Spatial Stage popup (full X/Y/Z + presets).
 * - Double-tap to reset (0, 0, 0).
 */
@Composable
fun MiniSpatialPan3dPad(
    channelIndex: Int,
    panX: Float,
    panY: Float,
    panZ: Float,
    isSmall: Boolean,
    isMedium: Boolean,
    onSpatialDrag: (x: Float, y: Float, z: Float) -> Unit,
    onSpatialCommit: (x: Float, y: Float, z: Float) -> Unit,
    onOpenPopup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val drawTick = remember { mutableIntStateOf(0) }
    var localX by remember(channelIndex, panX) { mutableFloatStateOf(panX.coerceIn(-1f, 1f)) }
    var localY by remember(channelIndex, panY) { mutableFloatStateOf(panY.coerceIn(-1f, 1f)) }
    val localZ = panZ.coerceIn(-1f, 1f)
    var padSize by remember { mutableStateOf(IntSize(48, 36)) }
    val isActive3d = abs(localX) > 0.03f || abs(localY) > 0.03f || abs(localZ) > 0.03f
    val corner = v.cornerRadiusDp.coerceAtLeast(3.dp)

    if (isSmall) {
        // Ultra-compact 36dp-wide live 3D radar badge for SMALL mixer strips
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(30.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(corner))
                .background(if (isActive3d) v.bgPanelDeep else v.bgSurface)
                .border(
                    1.dp,
                    if (isActive3d) spatialElevationColor(localZ, v.accentPrimary) else v.borderColor,
                    RoundedCornerShape(corner)
                )
                .clickable { onOpenPopup() }
                .semantics {
                    contentDescription = "Channel ${channelIndex + 1} 3D Spatial Pan X ${(localX * 100).roundToInt()} Y ${(localY * 100).roundToInt()} Z ${(localZ * 100).roundToInt()}"
                }
                .testTag("mixer_pan3d_$channelIndex"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                val w = size.width
                val h = size.height
                val cx = w * 0.5f
                val cy = h * 0.5f
                val r = minOf(w, h) * 0.42f
                drawCircle(
                    color = v.textSecondary.copy(alpha = 0.25f),
                    radius = r,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.9.dp.toPx())
                )
                val nx = cx + localX * r * 0.85f
                val ny = cy - localY * r * 0.85f
                val dotCol = spatialElevationColor(localZ, v.accentPrimary)
                val dotR = (2.6f + (localY + 1f) * 0.9f).dp.toPx()
                drawCircle(
                    color = dotCol.copy(alpha = 0.30f),
                    radius = dotR + 2.dp.toPx(),
                    center = Offset(nx, ny)
                )
                drawCircle(
                    color = dotCol,
                    radius = dotR,
                    center = Offset(nx, ny)
                )
            }
        }
        return
    }

    val padHeight = if (isMedium) 42.dp else 48.dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(padHeight)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(corner))
            .background(v.bgPanelDeep)
            .border(
                1.dp,
                if (isActive3d) spatialElevationColor(localZ, v.accentPrimary).copy(alpha = 0.85f) else v.borderColor,
                RoundedCornerShape(corner)
            )
            .onSizeChanged { padSize = it }
            .pointerInput(channelIndex, localZ) {
                detectTapGestures(
                    onTap = { onOpenPopup() },
                    onDoubleTap = {
                        localX = 0f
                        localY = 0f
                        drawTick.intValue++
                        onSpatialDrag(0f, 0f, 0f)
                        onSpatialCommit(0f, 0f, 0f)
                    }
                )
            }
            .pointerInput(channelIndex, localZ) {
                detectDragGestures(
                    onDragStart = { start ->
                        val w = padSize.width.toFloat().coerceAtLeast(1f)
                        val h = padSize.height.toFloat().coerceAtLeast(1f)
                        val nx = ((start.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = (1f - (start.y / h) * 2f).coerceIn(-1f, 1f)
                        localX = nx
                        localY = ny
                        drawTick.intValue++
                        onSpatialDrag(nx, ny, localZ)
                    },
                    onDragEnd = {
                        onSpatialCommit(localX, localY, localZ)
                    },
                    onDragCancel = {
                        onSpatialCommit(localX, localY, localZ)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val w = padSize.width.toFloat().coerceAtLeast(1f)
                        val h = padSize.height.toFloat().coerceAtLeast(1f)
                        val nx = ((change.position.x / w) * 2f - 1f).coerceIn(-1f, 1f)
                        val ny = (1f - (change.position.y / h) * 2f).coerceIn(-1f, 1f)
                        localX = nx
                        localY = ny
                        drawTick.intValue++
                        onSpatialDrag(nx, ny, localZ)
                    }
                )
            }
            .semantics {
                contentDescription = "Channel ${channelIndex + 1} 3D Spatial Pan X ${(localX * 100).roundToInt()} Y ${(localY * 100).roundToInt()} Z ${(localZ * 100).roundToInt()}"
            }
            .testTag("mixer_pan3d_$channelIndex")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val frame = drawTick.intValue
            val w = size.width
            val h = size.height
            val cx = (w - 4.dp.toPx()) * 0.5f
            val cy = h * 0.5f
            val maxR = minOf(cx, cy) * 0.86f

            // Subtle 3D room depth rings
            drawCircle(
                color = v.textSecondary.copy(alpha = 0.14f),
                radius = maxR,
                center = Offset(cx, cy),
                style = Stroke(width = 0.8.dp.toPx())
            )
            drawCircle(
                color = v.textSecondary.copy(alpha = 0.22f),
                radius = maxR * 0.5f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.8.dp.toPx())
            )
            drawLine(
                color = v.textSecondary.copy(alpha = 0.18f),
                start = Offset(cx - maxR, cy),
                end = Offset(cx + maxR, cy),
                strokeWidth = 0.8.dp.toPx()
            )
            drawLine(
                color = v.textSecondary.copy(alpha = 0.18f),
                start = Offset(cx, cy - maxR),
                end = Offset(cx, cy + maxR),
                strokeWidth = 0.8.dp.toPx()
            )

            // Active 3D sound sphere node (size tracks Y depth, hue tracks Z elevation)
            val dotX = (cx + localX * maxR).coerceIn(4f, w - 7.dp.toPx())
            val dotY = (cy - localY * maxR).coerceIn(4f, h - 4f)
            val dotCol = spatialElevationColor(localZ, v.accentPrimary)
            val dotRadius = (3.4f + (localY + 1f) * 1.4f).dp.toPx()

            drawCircle(
                color = dotCol.copy(alpha = 0.26f),
                radius = dotRadius + 3.dp.toPx(),
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = dotCol,
                radius = dotRadius,
                center = Offset(dotX, dotY)
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.82f),
                radius = dotRadius * 0.35f,
                center = Offset(dotX - dotRadius * 0.22f, dotY - dotRadius * 0.22f)
            )

            // Right-edge Z elevation slim indicator bar
            val barX = w - 3.dp.toPx()
            drawLine(
                color = v.textSecondary.copy(alpha = 0.22f),
                start = Offset(barX, 4.dp.toPx()),
                end = Offset(barX, h - 4.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )
            val zNorm = (localZ + 1f) * 0.5f
            val zY = (h - 4.dp.toPx()) - zNorm * (h - 8.dp.toPx())
            drawLine(
                color = dotCol,
                start = Offset(barX, cy),
                end = Offset(barX, zY),
                strokeWidth = 2.4.dp.toPx()
            )
        }

        // Tiny crisp corner label ("3D" / "L45" / "F60" / "Z+50")
        Text(
            text = compactSpatialLabel(localX, localY, localZ),
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 6.5.sp,
            color = if (isActive3d) spatialElevationColor(localZ, v.accentPrimary) else v.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Clip,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 3.dp, top = 1.dp)
        )
    }
}

/**
 * Expanded floating 3D Spatial Stage popup for precise X (L/R), Y (Back/Front), and Z (Low/Air)
 * placement of any of the 10 mixer channels.
 */
@Composable
fun SpatialPan3dPopup(
    channelIndex: Int,
    initialX: Float,
    initialY: Float,
    initialZ: Float,
    onSpatialDrag: (x: Float, y: Float, z: Float) -> Unit,
    onSpatialCommit: (x: Float, y: Float, z: Float) -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    var x by remember(channelIndex) { mutableFloatStateOf(initialX.coerceIn(-1f, 1f)) }
    var y by remember(channelIndex) { mutableFloatStateOf(initialY.coerceIn(-1f, 1f)) }
    var z by remember(channelIndex) { mutableFloatStateOf(initialZ.coerceIn(-1f, 1f)) }
    val drawTick = remember { mutableIntStateOf(0) }
    var stageSize by remember { mutableStateOf(IntSize(200, 200)) }
    var zBarSize by remember { mutableStateOf(IntSize(48, 200)) }

    val applyAndPush: (Float, Float, Float, Boolean) -> Unit = { nx, ny, nz, commit ->
        val cx = nx.coerceIn(-1f, 1f)
        val cy = ny.coerceIn(-1f, 1f)
        val cz = nz.coerceIn(-1f, 1f)
        x = cx
        y = cy
        z = cz
        drawTick.intValue++
        onSpatialDrag(cx, cy, cz)
        if (commit) onSpatialCommit(cx, cy, cz)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .width(340.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(v.bgPopup)
                .border(1.2.dp, spatialElevationColor(z, v.accentPrimary).copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                .padding(12.dp)
                .testTag("spatial_pan3d_popup"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "CH ${channelIndex + 1} • 3D SPATIAL PAN",
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = spatialElevationColor(z, v.accentPrimary)
                    )
                    Text(
                        text = "ITD • ILD • DEPTH • AIR ELEVATION",
                        fontFamily = v.bodyFont,
                        fontSize = 8.sp,
                        color = v.textSecondary
                    )
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .clickable { applyAndPush(0f, 0f, 0f, true) }
                        .padding(horizontal = 8.dp)
                        .testTag("spatial_pan3d_reset"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "RESET",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = v.textPrimary
                    )
                }
            }

            // Main XY Room Stage + Vertical Z Elevation Control
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // XY Stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(v.bgPanel, v.bgPanelDeep, Color(0xFF070A0F))
                            )
                        )
                        .border(1.dp, v.borderColor, RoundedCornerShape(8.dp))
                        .onSizeChanged { stageSize = it }
                        .pointerInput(channelIndex) {
                            detectTapGestures(
                                onTap = { pos ->
                                    val w = stageSize.width.toFloat().coerceAtLeast(1f)
                                    val h = stageSize.height.toFloat().coerceAtLeast(1f)
                                    applyAndPush((pos.x / w) * 2f - 1f, 1f - (pos.y / h) * 2f, z, true)
                                },
                                onDoubleTap = { applyAndPush(0f, 0f, 0f, true) }
                            )
                        }
                        .pointerInput(channelIndex) {
                            detectDragGestures(
                                onDragEnd = { onSpatialCommit(x, y, z) },
                                onDragCancel = { onSpatialCommit(x, y, z) },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = stageSize.width.toFloat().coerceAtLeast(1f)
                                    val h = stageSize.height.toFloat().coerceAtLeast(1f)
                                    applyAndPush((change.position.x / w) * 2f - 1f, 1f - (change.position.y / h) * 2f, z, false)
                                }
                            )
                        }
                        .testTag("spatial_pan3d_stage")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        @Suppress("UNUSED_VARIABLE")
                        val f = drawTick.intValue
                        val w = size.width
                        val h = size.height
                        val cx = w * 0.5f
                        val cy = h * 0.5f
                        val r = minOf(w, h) * 0.44f

                        // Perspective rings (front/mid/rear acoustic field)
                        for (scale in floatArrayOf(1f, 0.72f, 0.42f)) {
                            drawCircle(
                                color = v.textSecondary.copy(alpha = if (scale == 1f) 0.25f else 0.12f),
                                radius = r * scale,
                                center = Offset(cx, cy),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                        drawLine(
                            color = v.textSecondary.copy(alpha = 0.20f),
                            start = Offset(12f, cy),
                            end = Offset(w - 12f, cy),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = v.textSecondary.copy(alpha = 0.20f),
                            start = Offset(cx, 12f),
                            end = Offset(cx, h - 12f),
                            strokeWidth = 1.dp.toPx()
                        )

                        // Center listener head marker
                        drawCircle(
                            color = v.textSecondary.copy(alpha = 0.35f),
                            radius = 7.dp.toPx(),
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.5.dp.toPx())
                        )

                        val nodeX = ((x + 1f) * 0.5f * w).coerceIn(14f, w - 14f)
                        val nodeY = ((1f - y) * 0.5f * h).coerceIn(14f, h - 14f)
                        val nodeCol = spatialElevationColor(z, v.accentPrimary)
                        val nodeRadius = (9f + (y + 1f) * 4.5f).dp.toPx()

                        // Ray from listener to sound source
                        drawLine(
                            color = nodeCol.copy(alpha = 0.48f),
                            start = Offset(cx, cy),
                            end = Offset(nodeX, nodeY),
                            strokeWidth = 1.6.dp.toPx()
                        )
                        // Outer depth/elevation halo
                        drawCircle(
                            color = nodeCol.copy(alpha = 0.24f),
                            radius = nodeRadius + 8.dp.toPx(),
                            center = Offset(nodeX, nodeY)
                        )
                        drawCircle(
                            color = nodeCol,
                            radius = nodeRadius,
                            center = Offset(nodeX, nodeY)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = nodeRadius * 0.32f,
                            center = Offset(nodeX - nodeRadius * 0.24f, nodeY - nodeRadius * 0.24f)
                        )
                    }

                    Text("FRONT", fontFamily = v.bodyFont, fontSize = 7.sp, color = v.textSecondary, modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp))
                    Text("BACK", fontFamily = v.bodyFont, fontSize = 7.sp, color = v.textSecondary, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
                    Text("L", fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = v.textSecondary, modifier = Modifier.align(Alignment.CenterStart).padding(start = 6.dp))
                    Text("R", fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 8.sp, color = v.textSecondary, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp))
                }

                // Vertical Z Elevation Fader (AIR +100% .. LOW -100%)
                Column(
                    modifier = Modifier
                        .width(52.dp)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("AIR", fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 7.sp, color = SpatialAirColor)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(v.bgPanelDeep)
                            .border(1.dp, v.borderColor, RoundedCornerShape(8.dp))
                            .onSizeChanged { zBarSize = it }
                            .pointerInput(channelIndex) {
                                detectTapGestures(
                                    onTap = { pos ->
                                        val h = zBarSize.height.toFloat().coerceAtLeast(1f)
                                        applyAndPush(x, y, 1f - (pos.y / h) * 2f, true)
                                    },
                                    onDoubleTap = { applyAndPush(x, y, 0f, true) }
                                )
                            }
                            .pointerInput(channelIndex) {
                                detectDragGestures(
                                    onDragEnd = { onSpatialCommit(x, y, z) },
                                    onDragCancel = { onSpatialCommit(x, y, z) },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val h = zBarSize.height.toFloat().coerceAtLeast(1f)
                                        applyAndPush(x, y, 1f - (change.position.y / h) * 2f, false)
                                    }
                                )
                            }
                            .testTag("spatial_pan3d_z_slider")
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            @Suppress("UNUSED_VARIABLE")
                            val f = drawTick.intValue
                            val w = size.width
                            val h = size.height
                            val cx = w * 0.5f
                            val cy = h * 0.5f
                            drawLine(
                                color = v.textSecondary.copy(alpha = 0.25f),
                                start = Offset(6f, cy),
                                end = Offset(w - 6f, cy),
                                strokeWidth = 1.dp.toPx()
                            )
                            val zNorm = (z + 1f) * 0.5f
                            val zY = (h - 10.dp.toPx()) - zNorm * (h - 20.dp.toPx())
                            val zCol = spatialElevationColor(z, v.accentPrimary)
                            drawLine(
                                color = zCol,
                                start = Offset(cx, cy),
                                end = Offset(cx, zY),
                                strokeWidth = 5.dp.toPx()
                            )
                            drawCircle(
                                color = zCol,
                                radius = 9.dp.toPx(),
                                center = Offset(cx, zY)
                            )
                            drawCircle(
                                color = Color.White,
                                radius = 3.dp.toPx(),
                                center = Offset(cx, zY)
                            )
                        }
                    }
                    Text("LOW", fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 7.sp, color = SpatialLowColor)
                }
            }

            // Live Readout Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.bgPanelDeep)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("X: %+.0f%%".format(x * 100f), fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = v.textPrimary)
                Text("Y: %+.0f%%".format(y * 100f), fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = v.accentPrimary)
                Text("Z: %+.0f%%".format(z * 100f), fontFamily = v.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = spatialElevationColor(z, v.accentPrimary))
            }

            // Quick Spatial Corner Presets
            val presets = remember {
                listOf(
                    "CENTER" to Triple(0f, 0f, 0f),
                    "FRONT" to Triple(0f, 0.85f, 0.15f),
                    "BACK" to Triple(0f, -0.85f, -0.15f),
                    "WIDE L" to Triple(-0.78f, 0.25f, 0.20f),
                    "WIDE R" to Triple(0.78f, 0.25f, 0.20f),
                    "REAR L" to Triple(-0.65f, -0.70f, 0.0f),
                    "REAR R" to Triple(0.65f, -0.70f, 0.0f),
                    "AIR" to Triple(0f, 0.15f, 0.90f),
                    "LOW" to Triple(0f, 0.20f, -0.85f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                presets.forEach { (label, coords) ->
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(v.bgSurface)
                            .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                            .clickable { applyAndPush(coords.first, coords.second, coords.third, true) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = v.textPrimary
                        )
                    }
                }
            }

            // Done Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.accentPrimary)
                    .clickable { onDismiss() }
                    .testTag("spatial_pan3d_done"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "DONE",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = v.onAccentPrimary
                )
            }
        }
    }
}
