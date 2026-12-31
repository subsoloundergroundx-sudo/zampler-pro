package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.project.AutomationPoint
import com.example.project.TimelineAutomationClip
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.abs

/**
 * Dual-destination selector shown when creating an Auto Clip from Mixer or Sequencer:
 * - Global Timeline (patternIndex = null)
 * - Pattern-Exclusive (patternIndex = activePatternIndex)
 */
@Composable
fun AutoClipDestinationDialog(
    spec: AutomationTargetSpec,
    activePatternIndex: Int,
    onCreateGlobalTimeline: () -> Unit,
    onCreatePatternExclusive: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val patLabel = "PAT ${activePatternIndex + 1}"

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = v.bgPopup,
        modifier = Modifier.testTag("auto_clip_dest_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                    contentDescription = "Auto Clip Destination",
                    tint = v.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "NOVO AUTO CLIP",
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 13.sp,
                        color = v.textPrimary
                    )
                    Text(
                        text = spec.label,
                        fontFamily = v.bodyFont,
                        fontSize = 10.sp,
                        color = v.accentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Escolha onde vincular esta automação:",
                    fontFamily = v.bodyFont,
                    fontSize = 11.sp,
                    color = v.textSecondary
                )

                // Option 1: Global Timeline
                Surface(
                    color = v.bgPanelElevated,
                    shape = RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)),
                    border = BorderStroke(1.dp, v.accentPrimary.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 52.dp)
                        .clickable { onCreateGlobalTimeline() }
                        .testTag("auto_clip_dest_timeline")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "TIMELINE GLOBAL",
                            fontFamily = v.titleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = v.accentPrimary
                        )
                        Text(
                            text = "Coloca o Auto Clip no arranjo completo (Song Mode).",
                            fontFamily = v.bodyFont,
                            fontSize = 10.sp,
                            color = v.textSecondary
                        )
                    }
                }

                // Option 2: Pattern-Exclusive
                Surface(
                    color = v.bgPanelElevated,
                    shape = RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)),
                    border = BorderStroke(1.dp, v.accentSecondary.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 52.dp)
                        .clickable { onCreatePatternExclusive(activePatternIndex) }
                        .testTag("auto_clip_dest_pattern")
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Text(
                            text = "EXCLUSIVO DO $patLabel",
                            fontFamily = v.titleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = v.accentSecondary
                        )
                        Text(
                            text = "Vincula e exibe o editor wave/curva dentro de $patLabel.",
                            fontFamily = v.bodyFont,
                            fontSize = 10.sp,
                            color = v.textSecondary
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Text("CANCEL", fontFamily = v.bodyFont, color = v.textSecondary)
            }
        },
        confirmButton = {}
    )
}

/**
 * Compact Koala-style embedded waveform/curve automation editor.
 * 100% theme-aware: derives every surface, border, grid, fill, and accent purely from
 * LocalPadForgeVisuals.current with zero hardcoded palette hues.
 */
@Composable
fun EmbeddedAutoClipEditor(
    clip: TimelineAutomationClip,
    bpm: Float,
    playheadBeat: Float = -1f,
    activePatternIndex: Int = 0,
    onUpdateClip: (TimelineAutomationClip) -> Unit,
    onDeleteClip: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    var drawMode by remember(clip.clipId) { mutableStateOf(true) } // true=DRAW, false=PTS
    var snapIdx by remember(clip.clipId) { mutableIntStateOf(2) } // 0=FREE, 1=1/4, 2=1/2, 3=1B
    val snapOptions = remember { listOf(0f to "FREE", 0.25f to "1/4", 0.5f to "1/2", 1.0f to "1B") }
    val snapStep = snapOptions[snapIdx].first

    var points by remember(clip.clipId, clip.points) {
        mutableStateOf(clip.points.sortedBy { it.beatOffset })
    }
    var draggingIdx by remember { mutableIntStateOf(-1) }
    var lastTapBeat by remember { mutableFloatStateOf(-1f) }
    var showLfoPanel by remember { mutableStateOf(false) }

    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    val accent = if (clip.patternIndex != null) v.accentSecondary else v.accentPrimary
    val lenBeats = clip.lengthBeats.coerceAtLeast(0.5f)
    val durationSec = (lenBeats * 60f) / bpm.coerceAtLeast(40f)

    fun commitPoints(next: List<AutomationPoint>) {
        val sorted = next.sortedBy { it.beatOffset }
        points = sorted
        onUpdateClip(clip.copy(points = sorted))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .background(v.bgPanelDeep)
            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .padding(6.dp)
            .testTag("embedded_auto_clip_editor"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Header Row: Name + Dest Badge + BPM/Len + Mode/Snap/Delete
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = clip.name,
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = v.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${bpm.toInt()} BPM • %.1fB • %.1fs".format(lenBeats, durationSec),
                    fontFamily = v.bodyFont,
                    fontSize = 8.sp,
                    color = v.textSecondary,
                    maxLines = 1
                )
            }

            // Scope badge (tap to toggle Timeline <-> Active Pattern)
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .background(accent.copy(alpha = 0.16f))
                    .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .clickable {
                        val toggled = if (clip.patternIndex == null) activePatternIndex else null
                        onUpdateClip(clip.copy(patternIndex = toggled))
                    }
                    .padding(horizontal = 6.dp)
                    .testTag("auto_clip_scope_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (clip.patternIndex != null) "PAT ${clip.patternIndex + 1}" else "SONG",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = accent,
                    maxLines = 1
                )
            }

            // DRAW / PTS mode toggle
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .background(v.bgPanelElevated)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .clickable { drawMode = !drawMode }
                    .padding(horizontal = 6.dp)
                    .testTag("auto_clip_mode_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (drawMode) "DRAW" else "PTS",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = v.textPrimary,
                    maxLines = 1
                )
            }

            // Snap cycle pill
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .background(v.bgPanelElevated)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .clickable { snapIdx = (snapIdx + 1) % snapOptions.size }
                    .padding(horizontal = 6.dp)
                    .testTag("auto_clip_snap_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = snapOptions[snapIdx].second,
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = accent,
                    maxLines = 1
                )
            }

            // LFO Generator toggle pill
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .background(if (showLfoPanel) accent else v.bgPanelElevated)
                    .border(1.dp, if (showLfoPanel) accent else v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                    .clickable { showLfoPanel = !showLfoPanel }
                    .padding(horizontal = 6.dp)
                    .testTag("auto_clip_lfo_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LFO",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = if (showLfoPanel) androidx.compose.ui.graphics.Color.Black else accent,
                    maxLines = 1
                )
            }

            if (onDeleteClip != null) {
                IconButton(
                    onClick = onDeleteClip,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("auto_clip_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete Auto Clip",
                        tint = v.accentRecord,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        // Interactive Beat-Synced Wave/Curve Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                .background(v.editorWaveformBg)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(3.dp)))
                .pointerInput(clip.clipId, drawMode, snapStep, lenBeats) {
                    detectTapGestures(
                        onTap = { pos ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val beat = snapAutoClipBeat((pos.x / w) * lenBeats, snapStep, lenBeats)
                            val norm = (1f - pos.y / h).coerceIn(0f, 1f)
                            val nearIdx = points.indexOfFirst {
                                abs((it.beatOffset / lenBeats) * w - pos.x) < 22f &&
                                    abs((1f - it.valueNorm) * h - pos.y) < 22f
                            }
                            if (nearIdx >= 0 && points.size > 2 && abs(lastTapBeat - beat) < 0.05f) {
                                commitPoints(points.filterIndexed { i, _ -> i != nearIdx })
                                lastTapBeat = -1f
                            } else if (nearIdx < 0) {
                                val filtered = points.filterNot { abs(it.beatOffset - beat) < 0.04f }
                                commitPoints(filtered + AutomationPoint(beat, norm))
                                lastTapBeat = beat
                            } else {
                                lastTapBeat = beat
                            }
                        }
                    )
                }
                .pointerInput(clip.clipId, drawMode, snapStep, lenBeats) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            if (!drawMode) {
                                draggingIdx = points.indices.minByOrNull { idx ->
                                    val px = (points[idx].beatOffset / lenBeats) * w
                                    val py = (1f - points[idx].valueNorm) * h
                                    kotlin.math.hypot(px - start.x, py - start.y)
                                } ?: -1
                            } else {
                                draggingIdx = -1
                            }
                        },
                        onDragEnd = {
                            draggingIdx = -1
                            onUpdateClip(clip.copy(points = points.sortedBy { it.beatOffset }))
                        },
                        onDragCancel = { draggingIdx = -1 },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val rawBeat = (change.position.x / w) * lenBeats
                            val beat = snapAutoClipBeat(rawBeat, snapStep, lenBeats)
                            val norm = (1f - change.position.y / h).coerceIn(0f, 1f)
                            if (drawMode) {
                                // Smooth freehand curve stamp replacing points inside local beat bucket
                                val bucketHalf = if (snapStep > 0f) snapStep * 0.48f else (lenBeats / 32f)
                                val next = points.filterNot { abs(it.beatOffset - beat) <= bucketHalf } +
                                    AutomationPoint(beat, norm)
                                points = next.sortedBy { it.beatOffset }
                            } else if (draggingIdx in points.indices) {
                                val next = points.toMutableList()
                                next[draggingIdx] = AutomationPoint(beat, norm)
                                points = next.sortedBy { it.beatOffset }
                            }
                        }
                    )
                }
                .testTag("embedded_auto_clip_canvas")
        ) {
            val cachedFillColors = remember(accent) {
                listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.04f))
            }
            var editorWidthPx by remember { mutableFloatStateOf(0f) }

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { editorWidthPx = it.width.toFloat() }
            ) {
                val w = size.width
                val h = size.height

                // Horizontal grid lines (25%, 50%, 75%)
                val thinStroke = 1.dp.toPx()
                val barStroke = 1.5.dp.toPx()
                for (r in 1..3) {
                    val gy = h * (r / 4f)
                    drawLine(
                        color = if (r == 2) v.gridLineStrong else v.gridLineSubtle,
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = thinStroke
                    )
                }

                // Vertical beat/bar markers synced to Pattern/Project length
                val totalBeats = lenBeats.toInt().coerceAtLeast(1)
                for (b in 0..totalBeats) {
                    val bx = (b / lenBeats).coerceIn(0f, 1f) * w
                    val isBar = b % 4 == 0
                    drawLine(
                        color = if (isBar) v.gridLineStrong else v.gridLineSubtle,
                        start = Offset(bx, 0f),
                        end = Offset(bx, h),
                        strokeWidth = if (isBar) barStroke else thinStroke
                    )
                }

                // Curve + shaded wave area (reused Path instances -> zero GC pressure)
                if (points.isNotEmpty()) {
                    val sorted = points
                    linePath.reset()
                    fillPath.reset()

                    val firstX = (sorted.first().beatOffset / lenBeats).coerceIn(0f, 1f) * w
                    val firstY = (1f - sorted.first().valueNorm.coerceIn(0f, 1f)) * h
                    linePath.moveTo(0f, firstY)
                    fillPath.moveTo(0f, h)
                    fillPath.lineTo(0f, firstY)
                    if (firstX > 0f) {
                        linePath.lineTo(firstX, firstY)
                        fillPath.lineTo(firstX, firstY)
                    }
                    for (i in 1 until sorted.size) {
                        val px = (sorted[i].beatOffset / lenBeats).coerceIn(0f, 1f) * w
                        val py = (1f - sorted[i].valueNorm.coerceIn(0f, 1f)) * h
                        linePath.lineTo(px, py)
                        fillPath.lineTo(px, py)
                    }
                    val lastY = (1f - sorted.last().valueNorm.coerceIn(0f, 1f)) * h
                    linePath.lineTo(w, lastY)
                    fillPath.lineTo(w, lastY)
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = cachedFillColors,
                            startY = 0f,
                            endY = h
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = accent,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )

                    // Control points (compact in DRAW mode, bold handles in PTS mode)
                    val ptR = (if (drawMode) 2.8.dp else 4.5.dp).toPx()
                    val outerR = ptR + thinStroke
                    for (i in sorted.indices) {
                        val px = (sorted[i].beatOffset / lenBeats).coerceIn(0f, 1f) * w
                        val py = (1f - sorted[i].valueNorm.coerceIn(0f, 1f)) * h
                        drawCircle(color = v.bgPrimary, radius = outerR, center = Offset(px, py))
                        drawCircle(color = accent, radius = ptR, center = Offset(px, py))
                    }
                }
            }

            // Isolated GPU-only playhead cursor (0 curve/grid Canvas redraws per tick!)
            if (playheadBeat >= 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxHeight()
                        .width(1.5.dp)
                        .graphicsLayer {
                            val normPh = ((playheadBeat % lenBeats) + lenBeats) % lenBeats / lenBeats
                            translationX = normPh * editorWidthPx
                        }
                        .background(v.textPrimary.copy(alpha = 0.85f))
                )
            }

            // Beat markers along bottom edge
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val maxLabelBeat = lenBeats.toInt().coerceAtLeast(1)
                val step = if (maxLabelBeat > 8) 4 else if (maxLabelBeat > 4) 2 else 1
                var b = 1
                while (b <= maxLabelBeat) {
                    Text(
                        text = "$b",
                        fontFamily = v.bodyFont,
                        fontSize = 7.sp,
                        color = v.textSecondary.copy(alpha = 0.8f)
                    )
                    b += step
                }
            }
        }

        if (showLfoPanel) {
            AutomationLfoControlPanel(
                clipLengthBeats = lenBeats,
                bpm = bpm,
                onApplyPoints = { generated -> commitPoints(generated) }
            )
        }
    }
}
