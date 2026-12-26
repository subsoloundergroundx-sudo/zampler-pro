package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import com.example.ui.theme.LocalPadForgeVisuals
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.WaveformMipmapEngine
import com.example.project.TimelineAutomationClip
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.ui.theme.HelveticaFontFamily
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

fun effectiveSampleId(track: TimelineTrackConfig): String =
    track.sampleId.ifBlank { "track_${track.trackIndex}" }

/**
 * Smart Loop resize: extends clip length along the timeline while keeping original tempo and pitch intact.
 * Sets loopClip = true and leaves sourceBpm / pitchSemitones untouched.
 */
fun computeSmartLoopUpdate(track: TimelineTrackConfig, newLengthBeats: Float): TimelineTrackConfig {
    val safeLen = newLengthBeats.coerceAtLeast(0.25f)
    return track.copy(
        loopClip = true,
        lengthBeats = safeLen
    )
}

/**
 * Time Stretch resize: smoothly stretches clip duration to [newLengthBeats] by updating sourceBpm
 * while keeping trim bounds intact.
 */
fun computeSmartStretchUpdate(track: TimelineTrackConfig, newLengthBeats: Float): TimelineTrackConfig {
    val safeLen = newLengthBeats.coerceAtLeast(0.25f)
    val newSourceBpm = computeStretchedSourceBpm(track, safeLen)
    return track.copy(
        stretchEnabled = true,
        sourceBpm = newSourceBpm,
        lengthBeats = safeLen
    )
}

fun patternOverlapsRange(clip: TimelinePatternClip, rangeStart: Float, rangeEnd: Float): Boolean =
    clip.startBeat < rangeEnd && (clip.startBeat + clip.lengthBeats) > rangeStart

fun automationOverlapsRange(clip: TimelineAutomationClip, rangeStart: Float, rangeEnd: Float): Boolean =
    clip.startBeat < rangeEnd && (clip.startBeat + clip.lengthBeats) > rangeStart

fun audioOverlapsRange(track: TimelineTrackConfig, projectBpm: Float, rangeStart: Float, rangeEnd: Float): Boolean {
    if (!track.isLoaded) return false
    val end = track.startBeat + effectiveAudioClipBeats(track, projectBpm)
    return track.startBeat < rangeEnd && end > rangeStart
}

/**
 * Tiled, viewport-culled FL Studio waveform renderer backed by [WaveformMipmapEngine].
 * Zero allocations in draw loop; supports Smart Loop repeats without distortion and Time Stretch smoothly.
 */
@Composable
fun TiledWaveformView(
    track: TimelineTrackConfig,
    projectBpm: Float,
    displayBeats: Float,
    clipStartBeat: Float,
    beatWidthPx: Float,
    scrollXPx: Int,
    viewportWidthPx: Int,
    accentColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val sampleId = remember(track.sampleId, track.trackIndex) { effectiveSampleId(track) }
    val mipmap = remember(sampleId, track.waveformPeaks, track.durationSec) {
        WaveformMipmapEngine.getOrCreateFromLegacy(sampleId, track.waveformPeaks, track.durationSec)
    }
    val loopDash = remember { PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f) }

    // Natural unlooped duration in beats (used when Smart Loop repeats the clip without stretching)
    val naturalOneCycleBeats = remember(
        track.durationSec,
        track.sourceBpm,
        track.stretchEnabled,
        track.trimStartNorm,
        track.trimEndNorm,
        projectBpm
    ) {
        computeClipNaturalBeats(track.copy(lengthBeats = 0f), projectBpm).coerceAtLeast(0.25f)
    }

    Canvas(modifier = modifier) {
        val totalW = size.width
        val h = size.height
        if (totalW <= 1f || h <= 1f || mipmap == null) return@Canvas

        val midY = h * 0.5f
        drawLine(Color.White.copy(alpha = 0.18f), Offset(0f, midY), Offset(totalW, midY), strokeWidth = 1f)

        // Determine visible horizontal region inside this clip with 1-tile offscreen prefetch
        val clipLeftInGridPx = clipStartBeat * beatWidthPx
        val tileSizePx = WaveformMipmapEngine.TILE_WIDTH_PX.toFloat()
        val visStartInClip = (scrollXPx - clipLeftInGridPx - tileSizePx).coerceAtLeast(0f)
        val visEndInClip = (scrollXPx + viewportWidthPx - clipLeftInGridPx + tileSizePx).coerceAtMost(totalW)
        if (visEndInClip <= visStartInClip) return@Canvas

        val isLooping = track.loopClip && displayBeats > naturalOneCycleBeats + 0.05f
        val cycleBeats = if (isLooping) naturalOneCycleBeats else displayBeats.coerceAtLeast(0.25f)
        val cycleWidthPx = (totalW * (cycleBeats / displayBeats.coerceAtLeast(0.25f))).coerceAtLeast(16f)
        val numCycles = if (isLooping) ceil(totalW / cycleWidthPx).toInt().coerceIn(1, 32) else 1

        val activeSpanNorm = (track.trimEndNorm - track.trimStartNorm).coerceIn(0.05f, 1f)
        val activeFrames = (mipmap.totalFrames.toFloat() * activeSpanNorm).coerceAtLeast(64f)
        val framesPerPixel = activeFrames / cycleWidthPx.coerceAtLeast(1f)
        val lodLevel = mipmap.selectLevel(framesPerPixel)

        val tileCount = max(1, ceil(cycleWidthPx / tileSizePx).toInt())
        val actualTileW = cycleWidthPx / tileCount.toFloat()
        val fillColor = accentColor.copy(alpha = 0.28f)
        val strokeColor = accentColor.copy(alpha = 0.94f)
        val strokeW = (if (beatWidthPx > 72f) 1.5f else 1.15f)
        val strokeStyle = Stroke(width = strokeW)

        for (cycle in 0 until numCycles) {
            val cycleOffsetX = cycle * cycleWidthPx
            if (cycleOffsetX > visEndInClip) break
            if (cycleOffsetX + cycleWidthPx < visStartInClip) continue

            // Visible tile indices inside this loop cycle (strict viewport culling!)
            val firstTile = floor((visStartInClip - cycleOffsetX) / actualTileW).toInt().coerceIn(0, tileCount - 1)
            val lastTile = ceil((visEndInClip - cycleOffsetX) / actualTileW).toInt().coerceIn(firstTile, tileCount - 1)

            for (tIdx in firstTile..lastTile) {
                val tx = cycleOffsetX + tIdx * actualTileW
                val maxDrawW = (totalW - tx).coerceAtLeast(0f)
                if (maxDrawW <= 0.5f) continue
                val tile = WaveformMipmapEngine.getOrBuildTile(
                    sampleId = sampleId,
                    mipmap = mipmap,
                    level = lodLevel,
                    tileIndex = tIdx,
                    tileCount = tileCount,
                    tileWidthPx = actualTileW,
                    tileHeightPx = h,
                    track = track
                )
                withTransform({
                    translate(left = tx, top = 0f)
                    if (maxDrawW < actualTileW) {
                        clipRect(left = 0f, top = 0f, right = maxDrawW, bottom = h)
                    }
                }) {
                    drawPath(tile.fillPath, color = fillColor)
                    drawPath(tile.strokePath, color = strokeColor, style = strokeStyle)
                }
            }

            // Crisp dashed vertical seam divider showing each Smart Loop repetition boundary
            if (cycle > 0 && cycleOffsetX in 1f..(totalW - 1f)) {
                drawLine(
                    color = Color(0xFF4FC3F7).copy(alpha = 0.85f),
                    start = Offset(cycleOffsetX, 0f),
                    end = Offset(cycleOffsetX, h),
                    strokeWidth = 1.6f,
                    pathEffect = loopDash
                )
            }
        }
    }
}

/**
 * Compact dark floating contextual action pop-up displayed immediately after dragging a ruler time-range selection.
 */
@Composable
fun TimelineRangeActionPopup(
    rangeStart: Float,
    rangeEnd: Float,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onMergeConsolidate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xF01C2024))
            .border(1.5.dp, Color(0xFF4FC3F7), RoundedCornerShape(8.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("timeline_range_popup"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val v = LocalPadForgeVisuals.current
        Text(
            text = "${"%.1f".format(rangeStart)}–${"%.1f".format(rangeEnd)}B",
            fontFamily = v.bodyFont,
            color = v.accentSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        RangePopupChip("DUP", Icons.Filled.ContentCopy, v.accentPrimary, "range_dup_btn", onDuplicate)
        RangePopupChip("DEL", Icons.Filled.Delete, v.accentRecord, "range_del_btn", onDelete)
        RangePopupChip("CLR", Icons.Filled.ClearAll, v.editorAccent, "range_clear_btn", onClear)
        RangePopupChip("MERGE", Icons.AutoMirrored.Filled.MergeType, v.accentSecondary, "range_merge_btn", onMergeConsolidate)
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .clickable { onDismiss() }
                .testTag("range_dismiss_btn"),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close Range Menu", tint = v.textSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun RangePopupChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.85f), RoundedCornerShape(v.cornerRadiusDp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(14.dp))
        Text(
            text = label,
            fontFamily = v.bodyFont,
            color = v.textPrimary,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
