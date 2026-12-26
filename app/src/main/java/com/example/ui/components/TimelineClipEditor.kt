package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationPoint
import com.example.project.AutomationTargetType
import com.example.project.PatternSlotConfig
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class TimelineSnap(val code: String, val label: String, val beats: Float) {
    LINE("LINE", "LINE", 0.5f),
    CELL("CELL", "CELL", 0.5f),
    NONE("NONE", "NONE", 0.0f),
    STEP_1_6("1/6_STEP", "1/6 STEP", 0.25f / 6f),
    STEP_1_4("1/4_STEP", "1/4 STEP", 0.0625f),
    STEP_1_3("1/3_STEP", "1/3 STEP", 0.25f / 3f),
    STEP_1_2("1/2_STEP", "1/2 STEP", 0.125f),
    STEP("STEP", "STEP", 0.25f),
    BEAT_1_6("1/6_BEAT", "1/6 BEAT", 1f / 6f),
    BEAT_1_4("1/4_BEAT", "1/4 BEAT", 0.25f),
    BEAT_1_3("1/3_BEAT", "1/3 BEAT", 1f / 3f),
    BEAT_1_2("1/2_BEAT", "1/2 BEAT", 0.5f),
    BEAT("BEAT", "BEAT", 1.0f),
    BAR("BAR", "BAR", 4.0f);

    companion object {
        val SNAP_MODES: List<TimelineSnap> = entries.toList()
        val FREE: TimelineSnap get() = NONE
    }
}

fun laneAccentColor(colorIndex: Int): Color = when (colorIndex % 8) {
    0 -> Color(0xFF1BA1E2)
    1 -> Color(0xFF00ABA9)
    2 -> Color(0xFF60A917)
    3 -> Color(0xFFF0A30A)
    4 -> Color(0xFFD80073)
    5 -> Color(0xFFAA00FF)
    6 -> Color(0xFFFA6800)
    else -> Color(0xFFE51400)
}

fun effectiveTimelineSnapBeats(snap: TimelineSnap, pxPerBeatDp: Float = 36f): Float = when (snap) {
    TimelineSnap.NONE -> 0.0f
    TimelineSnap.LINE -> when {
        pxPerBeatDp < 24f -> 1.0f
        pxPerBeatDp < 44f -> 0.5f
        else -> 0.25f
    }
    TimelineSnap.CELL -> if (pxPerBeatDp < 26f) 1.0f else 0.5f
    else -> snap.beats
}

fun quantizeTimelineBeat(rawBeat: Float, snap: TimelineSnap, pxPerBeatDp: Float = 36f): Float {
    val clamped = rawBeat.coerceAtLeast(0f)
    val unit = effectiveTimelineSnapBeats(snap, pxPerBeatDp)
    if (snap == TimelineSnap.NONE || unit <= 0f) return clamped
    return (clamped / unit).roundToInt() * unit
}

fun snapBeat(rawBeat: Float, snap: TimelineSnap, pxPerBeatDp: Float = 36f): Float =
    quantizeTimelineBeat(rawBeat, snap, pxPerBeatDp)

fun computeClipNaturalBeats(track: TimelineTrackConfig, projectBpm: Float): Float {
    val safeBpm = projectBpm.coerceIn(40f, 240f)
    val srcBpm = if (track.sourceBpm > 10f) track.sourceBpm else safeBpm
    val span = (track.trimEndNorm - track.trimStartNorm).coerceIn(0.05f, 1f)
    val baseDurSec = track.durationSec.coerceAtLeast(0.25f) * span
    return if (track.stretchEnabled) {
        (baseDurSec * (srcBpm / 60f)).coerceAtLeast(0.25f)
    } else {
        (baseDurSec * (safeBpm / 60f)).coerceAtLeast(0.25f)
    }
}

fun effectiveAudioClipBeats(track: TimelineTrackConfig, projectBpm: Float): Float {
    return if (track.lengthBeats > 0.1f) track.lengthBeats else computeClipNaturalBeats(track, projectBpm)
}

fun computeStretchedSourceBpm(track: TimelineTrackConfig, targetBeats: Float): Float {
    val span = (track.trimEndNorm - track.trimStartNorm).coerceIn(0.05f, 1f)
    val baseDurSec = track.durationSec.coerceAtLeast(0.25f) * span
    return (targetBeats.coerceAtLeast(0.25f) * 60f / baseDurSec).coerceIn(30f, 360f)
}

@Composable
fun TimelineMiniAudioEditor(
    track: TimelineTrackConfig,
    projectBpm: Float,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onCloseEditor: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val autoCreator = LocalAutomationCreator.current
    val effBeats = effectiveAudioClipBeats(track, projectBpm)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.editorBg)
            .border(1.5.dp, v.editorAccent, RoundedCornerShape(v.cornerRadiusDp))
            .padding(8.dp)
            .testTag("timeline_mini_audio_editor"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "CLIP: ${track.name.uppercase()}",
                fontFamily = HelveticaFontFamily,
                color = v.editorAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (track.loopClip) v.editorSecondaryAccent else v.editorTabInactive)
                    .border(1.dp, v.editorSecondaryAccent, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        val nextLoop = !track.loopClip
                        NativeEngine.setTimelineTrackParam(
                            track.trackIndex,
                            NativeEngine.TIMELINE_PARAM_LOOP,
                            if (nextLoop) 1f else 0f
                        )
                        onUpdateTrack(track.copy(loopClip = nextLoop))
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("tl_editor_loop_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (track.loopClip) "LOOP" else "STRETCH",
                    fontFamily = HelveticaFontFamily,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (track.stretchEnabled) v.editorAccent else v.editorTabInactive)
                    .border(1.dp, v.editorAccent, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        val next = !track.stretchEnabled
                        NativeEngine.setTimelineTrackParam(
                            track.trackIndex,
                            NativeEngine.TIMELINE_PARAM_STRETCH,
                            if (next) 1f else 0f
                        )
                        onUpdateTrack(track.copy(stretchEnabled = next))
                    }
                    .padding(horizontal = 6.dp)
                    .testTag("tl_editor_sync_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (track.stretchEnabled) "SYNC" else "RAW",
                    fontFamily = HelveticaFontFamily,
                    color = if (track.stretchEnabled) v.editorControlText else Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentRecord.copy(alpha = 0.25f))
                    .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onRemoveTrack(track.trackIndex) }
                    .testTag("tl_editor_delete_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Audio Clip", tint = v.accentRecord, modifier = Modifier.size(18.dp))
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onCloseEditor() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close Mini Editor", tint = v.textPrimary, modifier = Modifier.size(18.dp))
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.editorWaveformBg)
                .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
        ) {
            val peaks = track.waveformPeaks
            if (peaks.isNotEmpty()) {
                val stepW = size.width / peaks.size.toFloat()
                val midY = size.height / 2f
                val startX = track.trimStartNorm * size.width
                val endX = track.trimEndNorm * size.width
                drawRect(
                    color = v.editorAccent.copy(alpha = 0.14f),
                    topLeft = Offset(startX, 0f),
                    size = Size((endX - startX).coerceAtLeast(2f), size.height)
                )
                for (i in peaks.indices) {
                    val x = i * stepW
                    val inRange = x in startX..endX
                    val h = (peaks[i].coerceIn(0.05f, 1f) * size.height * 0.8f)
                    drawRect(
                        color = if (inRange) v.editorAccent else v.textSecondary.copy(alpha = 0.3f),
                        topLeft = Offset(x, midY - h / 2f),
                        size = Size((stepW * 0.72f).coerceAtLeast(1.5f), h)
                    )
                }
                drawLine(v.editorSecondaryAccent, Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2.5f)
                drawLine(v.editorSecondaryAccent, Offset(endX, 0f), Offset(endX, size.height), strokeWidth = 2.5f)
            }
        }

        // FL Studio Native Sample Stretch to Grid / Bar + Auto BPM Sync
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val detected = track.detectedBpm.takeIf { it > 10f } ?: projectBpm
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 68.dp, minHeight = 40.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.editorAccent)
                    .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                        NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, detected)
                        onUpdateTrack(track.copy(sourceBpm = detected, stretchEnabled = true, lengthBeats = 0f))
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("tl_editor_auto_bpm_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "AUTO %.0f BPM".format(detected),
                    fontFamily = HelveticaFontFamily,
                    color = v.editorControlText,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }

            val stretchPresets = listOf(
                Triple("2G", 2f, "tl_editor_stretch_2g"),
                Triple("3G", 3f, "tl_editor_stretch_3g"),
                Triple("1B", 4f, "tl_editor_stretch_1b"),
                Triple("2B", 8f, "tl_editor_stretch_2b"),
                Triple("4B", 16f, "tl_editor_stretch_4b")
            )
            stretchPresets.forEach { (label, beats, tag) ->
                val isMatch = track.stretchEnabled && abs(effBeats - beats) < 0.08f
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isMatch) v.editorSecondaryAccent else v.editorTabInactive)
                        .border(1.dp, if (isMatch) Color.White else v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            val newSrcBpm = computeStretchedSourceBpm(track, beats)
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, newSrcBpm)
                            onUpdateTrack(track.copy(stretchEnabled = true, sourceBpm = newSrcBpm, lengthBeats = beats))
                        }
                        .padding(horizontal = 8.dp)
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "IN ${(track.trimStartNorm * 100).toInt()}% • OUT ${(track.trimEndNorm * 100).toInt()}%",
                    fontFamily = HelveticaFontFamily,
                    color = v.textSecondary,
                    fontSize = 9.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Slider(
                        value = track.trimStartNorm,
                        onValueChange = { next ->
                            val clamped = next.coerceIn(0f, (track.trimEndNorm - 0.05f).coerceAtLeast(0f))
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_START, clamped)
                            onUpdateTrack(track.copy(trimStartNorm = clamped))
                        },
                        colors = SliderDefaults.colors(thumbColor = v.editorAccent, activeTrackColor = v.editorAccent),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Slider(
                        value = track.trimEndNorm,
                        onValueChange = { next ->
                            val clamped = next.coerceIn((track.trimStartNorm + 0.05f).coerceAtMost(1f), 1f)
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_END, clamped)
                            onUpdateTrack(track.copy(trimEndNorm = clamped))
                        },
                        colors = SliderDefaults.colors(thumbColor = v.editorSecondaryAccent, activeTrackColor = v.editorSecondaryAccent),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "PITCH ${"%+.0f".format(track.pitchSemitones)}st • %.1fB".format(effBeats),
                        fontFamily = HelveticaFontFamily,
                        color = v.textSecondary,
                        fontSize = 9.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (autoCreator != null) {
                        Text(
                            text = "+AUTO VOL",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = v.editorAccent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(v.editorAccent.copy(alpha = 0.16f))
                                .clickable {
                                    autoCreator(
                                        AutomationTargetSpec(
                                            label = "${track.name.take(8)} VOL",
                                            targetType = AutomationTargetType.TIMELINE_TRACK_GAIN,
                                            targetId = track.trackIndex,
                                            minValue = 0f,
                                            maxValue = 1.5f,
                                            currentValue = track.gain
                                        )
                                    )
                                }
                                .padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Slider(
                        value = track.pitchSemitones,
                        valueRange = -12f..12f,
                        onValueChange = { st ->
                            val rounded = st.roundToInt().toFloat()
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PITCH, rounded)
                            onUpdateTrack(track.copy(pitchSemitones = rounded))
                        },
                        colors = SliderDefaults.colors(thumbColor = v.editorAccent, activeTrackColor = v.editorAccent),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                    Slider(
                        value = track.gain,
                        valueRange = 0f..1.5f,
                        onValueChange = { g ->
                            NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_GAIN, g)
                            onUpdateTrack(track.copy(gain = g))
                        },
                        colors = SliderDefaults.colors(thumbColor = v.editorSecondaryAccent, activeTrackColor = v.editorSecondaryAccent),
                        modifier = Modifier.weight(1f).height(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TimelineMiniPatternEditor(
    clip: TimelinePatternClip,
    patternBank: List<PatternSlotConfig>,
    onUpdateClip: (TimelinePatternClip) -> Unit,
    onMakeUnique: (() -> Unit)? = null,
    onRenameClip: (() -> Unit)? = null,
    onDeleteClip: (String) -> Unit,
    onEditPatternInSequencer: (Int) -> Unit,
    onCloseEditor: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val title = clip.customName.ifBlank { "PAT P${clip.patternIndex + 1}" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.editorBg)
            .border(1.5.dp, v.editorSecondaryAccent, RoundedCornerShape(v.cornerRadiusDp))
            .padding(8.dp)
            .testTag("timeline_mini_pattern_editor"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "$title • ${"%.1f".format(clip.lengthBeats)} B",
                fontFamily = HelveticaFontFamily,
                color = v.editorSecondaryAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onMakeUnique != null) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.editorTabInactive)
                        .border(1.dp, v.editorAccent, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onMakeUnique() }
                        .padding(horizontal = 8.dp)
                        .testTag("tl_pattern_make_unique_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("UNIQUE", fontFamily = HelveticaFontFamily, color = v.editorAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            if (onRenameClip != null) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onRenameClip() }
                        .testTag("tl_pattern_rename_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = "Rename Pattern Clip", tint = v.textPrimary, modifier = Modifier.size(16.dp))
                }
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.editorAccent)
                    .clickable { onEditPatternInSequencer(clip.patternIndex) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("EDIT PAT", fontFamily = HelveticaFontFamily, color = v.editorControlText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentRecord.copy(alpha = 0.25f))
                    .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onDeleteClip(clip.clipId) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Pattern Clip", tint = v.accentRecord, modifier = Modifier.size(18.dp))
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onCloseEditor() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close Mini Editor", tint = v.textPrimary, modifier = Modifier.size(18.dp))
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        val prevIdx = (clip.patternIndex - 1).coerceAtLeast(0)
                        onUpdateClip(clip.copy(patternIndex = prevIdx))
                    },
                contentAlignment = Alignment.Center
            ) {
                Text("<", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontWeight = FontWeight.Bold)
            }
            val slotNotes = patternBank.getOrNull(clip.patternIndex)?.notes?.size ?: 0
            Text(
                text = "P${clip.patternIndex + 1} ($slotNotes notes)",
                fontFamily = HelveticaFontFamily,
                color = v.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        val nextIdx = (clip.patternIndex + 1).coerceAtMost((patternBank.size - 1).coerceAtLeast(0))
                        onUpdateClip(clip.copy(patternIndex = nextIdx))
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(">", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (clip.mute) v.accentRecord else v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onUpdateClip(clip.copy(mute = !clip.mute)) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (clip.mute) "MUTED" else "ACTIVE", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun TimelineAutomationEditor(
    clip: TimelineAutomationClip,
    onUpdateClip: (TimelineAutomationClip) -> Unit,
    onDeleteClip: (String) -> Unit,
    onCloseEditor: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    var freeDrawMode by remember(clip.clipId) { mutableStateOf(false) }
    var autoSnap by remember(clip.clipId) { mutableStateOf(TimelineSnap.STEP) }
    var workingPoints by remember(clip.clipId, clip.points) {
        mutableStateOf(clip.points.sortedBy { it.beatOffset })
    }
    val clipColor = Color(clip.colorHex)

    fun commitPoints(raw: List<AutomationPoint>) {
        val cleaned = raw
            .sortedBy { it.beatOffset }
            .fold(mutableListOf<AutomationPoint>()) { acc, pt ->
                val clamped = AutomationPoint(
                    beatOffset = pt.beatOffset.coerceIn(0f, clip.lengthBeats),
                    valueNorm = pt.valueNorm.coerceIn(0f, 1f)
                )
                if (acc.isNotEmpty() && abs(acc.last().beatOffset - clamped.beatOffset) < 0.03f) {
                    acc[acc.lastIndex] = clamped
                } else {
                    acc.add(clamped)
                }
                acc
            }
            .take(48)
        workingPoints = cleaned
        onUpdateClip(clip.copy(points = cleaned))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.editorBg)
            .border(1.5.dp, clipColor, RoundedCornerShape(v.cornerRadiusDp))
            .padding(8.dp)
            .testTag("timeline_automation_editor"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "AUTO: ${clip.name.uppercase()}",
                    fontFamily = HelveticaFontFamily,
                    color = clipColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${clip.targetType.shortLabel} • ${workingPoints.size} pts • ${"%.1f".format(clip.lengthBeats)}B",
                    fontFamily = HelveticaFontFamily,
                    color = v.textSecondary,
                    fontSize = 8.sp
                )
            }

            // GRID vs FREE Mode Toggle
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (!freeDrawMode) v.editorAccent else v.bgSurface)
                    .border(1.dp, v.editorAccent, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { freeDrawMode = false }
                    .padding(horizontal = 8.dp)
                    .testTag("auto_editor_grid_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "GRID",
                    fontFamily = HelveticaFontFamily,
                    color = if (!freeDrawMode) v.editorControlText else v.textPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (freeDrawMode) v.editorSecondaryAccent else v.bgSurface)
                    .border(1.dp, v.editorSecondaryAccent, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { freeDrawMode = true }
                    .padding(horizontal = 8.dp)
                    .testTag("auto_editor_free_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "FREE",
                    fontFamily = HelveticaFontFamily,
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentRecord.copy(alpha = 0.25f))
                    .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onDeleteClip(clip.clipId) }
                    .testTag("auto_editor_delete_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete Automation Clip", tint = v.accentRecord, modifier = Modifier.size(18.dp))
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onCloseEditor() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Close, contentDescription = "Close Automation Editor", tint = v.textPrimary, modifier = Modifier.size(18.dp))
            }
        }

        // Interactive Curve Drawing / Node Editing Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.editorWaveformBg)
                .border(1.dp, clipColor.copy(alpha = 0.65f), RoundedCornerShape(v.cornerRadiusDp))
                .pointerInput(clip.clipId, freeDrawMode, autoSnap, clip.lengthBeats) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val w = size.width.toFloat().coerceAtLeast(1f)
                        val h = size.height.toFloat().coerceAtLeast(1f)
                        val lenB = clip.lengthBeats.coerceAtLeast(0.25f)

                        fun toBeat(px: Float): Float {
                            val raw = ((px / w).coerceIn(0f, 1f)) * lenB
                            return if (freeDrawMode || autoSnap == TimelineSnap.NONE) raw
                            else snapBeat(raw, autoSnap).coerceIn(0f, lenB)
                        }

                        fun toVal(py: Float): Float = (1f - (py / h)).coerceIn(0f, 1f)

                        if (freeDrawMode) {
                            // Freehand curve drawing: accumulate brushed points smoothly
                            val strokeSamples = mutableListOf<AutomationPoint>()
                            strokeSamples.add(AutomationPoint(toBeat(down.position.x), toVal(down.position.y)))
                            while (true) {
                                val evt = awaitPointerEvent()
                                val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                if (ch.pressed) {
                                    ch.consume()
                                    val b = toBeat(ch.position.x)
                                    val valN = toVal(ch.position.y)
                                    strokeSamples.add(AutomationPoint(b, valN))
                                    val minB = strokeSamples.minOf { it.beatOffset }
                                    val maxB = strokeSamples.maxOf { it.beatOffset }
                                    val keptOutside = workingPoints.filter { it.beatOffset < minB - 0.05f || it.beatOffset > maxB + 0.05f }
                                    val combined = (keptOutside + strokeSamples).sortedBy { it.beatOffset }
                                    workingPoints = combined
                                } else {
                                    // Downsample to <= 44 smooth points on release
                                    val sorted = workingPoints.sortedBy { it.beatOffset }
                                    val thinned = if (sorted.size > 44) {
                                        val step = sorted.size / 44f
                                        (0 until 44).map { idx -> sorted[(idx * step).toInt().coerceIn(0, sorted.lastIndex)] }
                                    } else sorted
                                    commitPoints(thinned)
                                    break
                                }
                            }
                        } else {
                            // Grid Mode: grab existing node nearby or insert/drag new node
                            val pts = workingPoints.toMutableList()
                            val hitThresholdPx = 28f
                            var editIdx = -1
                            var bestDist = Float.MAX_VALUE
                            pts.forEachIndexed { idx, pt ->
                                val px = (pt.beatOffset / lenB) * w
                                val py = (1f - pt.valueNorm) * h
                                val d = kotlin.math.hypot((down.position.x - px).toDouble(), (down.position.y - py).toDouble()).toFloat()
                                if (d < hitThresholdPx && d < bestDist) {
                                    bestDist = d
                                    editIdx = idx
                                }
                            }
                            if (editIdx < 0) {
                                val newPt = AutomationPoint(toBeat(down.position.x), toVal(down.position.y))
                                pts.add(newPt)
                                pts.sortBy { it.beatOffset }
                                editIdx = pts.indexOf(newPt)
                                workingPoints = pts
                            }
                            while (true) {
                                val evt = awaitPointerEvent()
                                val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                if (ch.pressed) {
                                    ch.consume()
                                    if (editIdx in pts.indices) {
                                        pts[editIdx] = AutomationPoint(toBeat(ch.position.x), toVal(ch.position.y))
                                        workingPoints = pts.sortedBy { it.beatOffset }
                                    }
                                } else {
                                    commitPoints(workingPoints)
                                    break
                                }
                            }
                        }
                    }
                }
                .testTag("auto_editor_canvas")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val lenB = clip.lengthBeats.coerceAtLeast(0.25f)

                // Horizontal grid lines (25%, 50%, 75%)
                for (q in 1..3) {
                    val y = h * (q / 4f)
                    drawLine(
                        color = Color.White.copy(alpha = if (q == 2) 0.22f else 0.10f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1f
                    )
                }
                // Vertical beat/sub-beat grid lines
                val stepBeats = if (!freeDrawMode && autoSnap.beats > 0f) autoSnap.beats else 1.0f
                var b = stepBeats
                while (b < lenB) {
                    val gx = (b / lenB) * w
                    val isBar = (abs(b % 4f) < 0.01f)
                    drawLine(
                        color = Color.White.copy(alpha = if (isBar) 0.28f else 0.10f),
                        start = Offset(gx, 0f),
                        end = Offset(gx, h),
                        strokeWidth = if (isBar) 1.5f else 1f
                    )
                    b += stepBeats
                }

                val sorted = workingPoints.sortedBy { it.beatOffset }
                if (sorted.isNotEmpty()) {
                    val strokePath = Path()
                    val fillPath = Path()
                    val firstX = (sorted.first().beatOffset / lenB) * w
                    val firstY = (1f - sorted.first().valueNorm) * h
                    strokePath.moveTo(0f, firstY)
                    strokePath.lineTo(firstX, firstY)
                    fillPath.moveTo(0f, h)
                    fillPath.lineTo(0f, firstY)
                    fillPath.lineTo(firstX, firstY)

                    sorted.drop(1).forEach { pt ->
                        val px = (pt.beatOffset / lenB) * w
                        val py = (1f - pt.valueNorm) * h
                        strokePath.lineTo(px, py)
                        fillPath.lineTo(px, py)
                    }
                    val lastY = (1f - sorted.last().valueNorm) * h
                    strokePath.lineTo(w, lastY)
                    fillPath.lineTo(w, lastY)
                    fillPath.lineTo(w, h)
                    fillPath.close()

                    drawPath(fillPath, color = clipColor.copy(alpha = 0.22f))
                    drawPath(strokePath, color = clipColor, style = Stroke(width = 2.5.dp.toPx()))

                    if (!freeDrawMode || sorted.size <= 16) {
                        sorted.forEach { pt ->
                            val px = (pt.beatOffset / lenB) * w
                            val py = (1f - pt.valueNorm) * h
                            drawCircle(color = Color.White, radius = 5.dp.toPx(), center = Offset(px, py))
                            drawCircle(color = clipColor, radius = 3.dp.toPx(), center = Offset(px, py))
                        }
                    }
                }
            }
        }

        // Preset Shapes + Snap Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                "UP" to listOf(AutomationPoint(0f, 0f), AutomationPoint(clip.lengthBeats, 1f)),
                "DOWN" to listOf(AutomationPoint(0f, 1f), AutomationPoint(clip.lengthBeats, 0f)),
                "LFO" to (0..16).map { i ->
                    val t = i / 16f
                    AutomationPoint(t * clip.lengthBeats, (0.5f + 0.45f * sin(t * 2.0 * PI)).toFloat())
                },
                "FLAT" to listOf(AutomationPoint(0f, 0.5f), AutomationPoint(clip.lengthBeats, 0.5f))
            ).forEach { (title, pts) ->
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { commitPoints(pts) }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(title, fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (!freeDrawMode) {
                listOf(TimelineSnap.STEP, TimelineSnap.BEAT_1_2, TimelineSnap.BEAT).forEach { s ->
                    val sel = autoSnap == s
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (sel) clipColor else v.bgSurface)
                            .border(1.dp, if (sel) clipColor else v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable { autoSnap = s }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            s.label,
                            fontFamily = HelveticaFontFamily,
                            color = if (sel) Color.Black else v.textSecondary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (clip.mute) v.accentRecord else v.bgSurface)
                    .border(1.dp, v.editorBorder, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onUpdateClip(clip.copy(mute = !clip.mute)) }
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(if (clip.mute) "MUTE" else "ON", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun LaneRenameDialog(
    lane: TimelineLaneConfig,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    var name by remember { mutableStateOf(lane.name) }
    AnchoredMiniPopup(
        title = "RENAME T${lane.laneIndex + 1}",
        accentColor = visuals.accentPrimary,
        testTag = "lane_rename_popup",
        minWidthDp = 210,
        maxWidthDp = 248,
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(18) },
            singleLine = true,
            label = { Text("Track Name", fontFamily = visuals.bodyFont, fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = visuals.bodyFont, fontSize = 10.sp, color = visuals.textSecondary)
            }
            TextButton(onClick = { onConfirm(name.ifBlank { "Track ${lane.laneIndex + 1}" }) }) {
                Text("SAVE", fontFamily = visuals.bodyFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = visuals.accentPrimary)
            }
        }
    }
}

@Composable
fun ClipRenameDialog(
    title: String,
    initialName: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    var name by remember { mutableStateOf(initialName) }
    AnchoredMiniPopup(
        title = title,
        accentColor = visuals.accentPrimary,
        testTag = "clip_rename_popup",
        minWidthDp = 210,
        maxWidthDp = 248,
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(20) },
            singleLine = true,
            label = { Text("Clip Name / Nick", fontFamily = visuals.bodyFont, fontSize = 10.sp) },
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = visuals.bodyFont, fontSize = 10.sp, color = visuals.textSecondary)
            }
            TextButton(onClick = { onConfirm(name.trim()) }) {
                Text("SAVE", fontFamily = visuals.bodyFont, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = visuals.accentPrimary)
            }
        }
    }
}
