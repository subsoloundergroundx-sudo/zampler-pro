package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.NativeEngine
import com.example.audio.WaveformMipmapEngine
import com.example.project.TimelineTrackConfig
import androidx.compose.ui.graphics.luminance
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin


private val FlStretchModes = listOf("Resample", "Auto", "e3 Generic", "e3 Mono", "Stretch")

/**
 * Compact, draggable, resizable FL Studio style floating Sampler Editor anchored over the Timeline.
 * Keeps the Timeline playhead, tracks, and neighboring clips visible underneath.
 */
@Composable
fun FlStudioSamplerEditorDialog(
    track: TimelineTrackConfig,
    projectBpm: Float,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onRequestReplaceAudio: () -> Unit,
    onMakeUnique: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    initialOffsetYDp: Float = 8f
) {
    val v = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val effBeats = effectiveAudioClipBeats(track, projectBpm)
    var showModeMenu by remember { mutableStateOf(false) }

    // Floating window drag & resize state
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember(initialOffsetYDp) { mutableFloatStateOf(with(density) { initialOffsetYDp.dp.toPx() }) }
    var widthDp by remember { mutableFloatStateOf(360f) }
    var maxBodyHeightDp by remember { mutableFloatStateOf(340f) }

    val sampleId = remember(track.sampleId, track.trackIndex) { effectiveSampleId(track) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .width(widthDp.dp.coerceIn(280f.dp, 540f.dp))
                .heightIn(max = (maxBodyHeightDp + 52f).dp)
                .clip(RoundedCornerShape(8.dp))
                .background(v.bgPopup)
                .border(1.5.dp, v.accentPrimary.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                .testTag("timeline_mini_audio_editor")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Draggable Title & Quick Controls Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor)
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                offsetX += dragAmount.x
                                offsetY = (offsetY + dragAmount.y).coerceAtLeast(-20f)
                            }
                        }
                        .padding(start = 4.dp, end = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.DragIndicator,
                        contentDescription = "Drag floating editor",
                        tint = v.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )

                    // Clear Mute / Active pill (>= 48dp touch height)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable {
                                val nextMute = !track.mute
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_MUTE, if (nextMute) 1f else 0f)
                                onUpdateTrack(track.copy(mute = nextMute))
                            }
                            .testTag("fl_sampler_on_led"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (!track.mute) v.statusPositive.copy(alpha = 0.22f) else v.accentRecord.copy(alpha = 0.22f))
                                .border(1.dp, if (!track.mute) v.statusPositive else v.accentRecord, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (!track.mute) "ON" else "Mute",
                                fontFamily = v.bodyFont,
                                color = if (!track.mute) v.statusPositive else v.accentRecord,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Text(
                        text = track.name.take(16),
                        fontFamily = v.bodyFont,
                        color = v.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    // Make Unique shortcut button directly in editor header
                    if (onMakeUnique != null) {
                        Row(
                            modifier = Modifier
                                .sizeIn(minHeight = 40.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(v.accentPrimary.copy(alpha = 0.16f))
                                .border(1.dp, v.accentPrimary.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                                .clickable { onMakeUnique() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("fl_sampler_make_unique_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Make Unique", tint = v.accentPrimary, modifier = Modifier.size(12.dp))
                            Text("Unique", fontFamily = v.bodyFont, color = v.accentPrimary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onDismiss() }
                            .testTag("fl_sampler_close_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = v.textPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                // Scrollable editor body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxBodyHeightDp.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // 2. Master Knobs & Clear Routing / Pitch Range Badges
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPanel)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FlMiniKnob(
                            label = "PAN",
                            norm = ((track.pan + 1f) * 0.5f).coerceIn(0f, 1f),
                            accent = v.textSecondary,
                            onNormChange = { n ->
                                val p = (n * 2f - 1f).coerceIn(-1f, 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PAN, p)
                                onUpdateTrack(track.copy(pan = p))
                            }
                        )
                        FlMiniKnob(
                            label = "VOL",
                            norm = (track.gain / 1.5f).coerceIn(0f, 1f),
                            accent = v.accentPrimary,
                            onNormChange = { n ->
                                val g = (n * 1.5f).coerceIn(0f, 1.5f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_GAIN, g)
                                onUpdateTrack(track.copy(gain = g))
                            }
                        )
                        FlMiniKnob(
                            label = "PIT",
                            norm = ((track.pitchSemitones + 12f) / 24f).coerceIn(0f, 1f),
                            accent = v.statusWarning,
                            onNormChange = { n ->
                                val st = ((n * 24f) - 12f).roundToInt().toFloat()
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PITCH, st)
                                onUpdateTrack(track.copy(pitchSemitones = st))
                            }
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.End) {
                            // Clear Pitch Range Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(v.bgPanelElevated)
                                    .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                                    .clickable {
                                        val nextRange = when (track.pitchRangeSemitones) { 2 -> 12; 12 -> 24; else -> 2 }
                                        onUpdateTrack(track.copy(pitchRangeSemitones = nextRange))
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("fl_sampler_range_badge"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Range ±${track.pitchRangeSemitones}st",
                                    fontFamily = v.bodyFont,
                                    color = v.textPrimary,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            // Real Mixer Channel / Bus Routing Selector (synced to C++ TIMELINE_PARAM_MIXER_CH)
                            var showMixerRouteMenu by remember { mutableStateOf(false) }
                            Box {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(v.bgPanelElevated)
                                        .border(
                                            1.dp,
                                            if (track.mixerTrack > 0) v.accentSecondary else v.accentPrimary.copy(alpha = 0.7f),
                                            RoundedCornerShape(4.dp)
                                        )
                                        .clickable { showMixerRouteMenu = true }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("fl_sampler_bus_badge"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (track.mixerTrack == 0) "MASTER" else "CH ${track.mixerTrack} (BUS)",
                                        fontFamily = v.bodyFont,
                                        color = if (track.mixerTrack > 0) v.accentSecondary else v.accentPrimary,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1
                                    )
                                }
                                DropdownMenu(
                                    expanded = showMixerRouteMenu,
                                    onDismissRequest = { showMixerRouteMenu = false },
                                    containerColor = v.bgPopup
                                ) {
                                    (0..NativeEngine.NUM_MIXER_CHANNELS).forEach { idx ->
                                        val isSelected = track.mixerTrack == idx
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = if (idx == 0) "MASTER (Direto)" else "CH $idx (Mixer Bus $idx)",
                                                    fontFamily = v.bodyFont,
                                                    fontSize = 11.sp,
                                                    fontWeight = if (isSelected) FontWeight.Black else FontWeight.Medium,
                                                    color = if (isSelected) v.accentPrimary else v.textPrimary
                                                )
                                            },
                                            onClick = {
                                                showMixerRouteMenu = false
                                                NativeEngine.setTimelineTrackParam(
                                                    track.trackIndex,
                                                    NativeEngine.TIMELINE_PARAM_MIXER_CH,
                                                    (idx - 1).toFloat()
                                                )
                                                onUpdateTrack(track.copy(mixerTrack = idx))
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3. File Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPanel)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("File", fontFamily = v.bodyFont, color = v.textSecondary, fontSize = 9.sp)
                        Text(
                            text = track.fileName.ifBlank { track.name },
                            fontFamily = v.bodyFont,
                            color = v.textPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(v.bgSurface)
                                .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                                .clickable {
                                    onDismiss()
                                    onRequestReplaceAudio()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "Open Browser", tint = v.accentPrimary, modifier = Modifier.size(15.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(v.accentRecord.copy(alpha = 0.22f))
                                .border(1.dp, v.accentRecord, RoundedCornerShape(4.dp))
                                .clickable { onRemoveTrack(track.trackIndex) }
                                .testTag("tl_editor_delete_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Clip", tint = v.accentRecord, modifier = Modifier.size(15.dp))
                        }
                    }

                    // 4. Time Stretching Panel
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPanel)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Time stretching", fontFamily = v.bodyFont, color = v.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FlMiniKnob(
                                label = "PITCH",
                                norm = ((track.pitchSemitones + 12f) / 24f).coerceIn(0f, 1f),
                                accent = v.accentPrimary,
                                onNormChange = { n ->
                                    val st = ((n * 24f) - 12f).roundToInt().toFloat()
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PITCH, st)
                                    onUpdateTrack(track.copy(pitchSemitones = st))
                                }
                            )
                            FlMiniKnob(
                                label = "MUL",
                                norm = ((track.stretchMul - 0.25f) / 3.75f).coerceIn(0f, 1f),
                                accent = v.statusWarning,
                                onNormChange = { n ->
                                    val mul = (0.25f + n * 3.75f).coerceIn(0.25f, 4f)
                                    val baseBeats = computeClipNaturalBeats(track.copy(lengthBeats = 0f), projectBpm)
                                    val scaledBeats = (baseBeats * mul).coerceIn(0.25f, 64f)
                                    val newSrcBpm = computeStretchedSourceBpm(track, scaledBeats)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, newSrcBpm)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, scaledBeats)
                                    onUpdateTrack(track.copy(stretchMul = mul, stretchEnabled = true, sourceBpm = newSrcBpm, lengthBeats = scaledBeats))
                                }
                            )
                            FlMiniKnob(
                                label = "TIME",
                                norm = (effBeats / 16f).coerceIn(0f, 1f),
                                accent = v.statusPositive,
                                onNormChange = { n ->
                                    val beats = (0.5f + n * 15.5f).coerceIn(0.5f, 32f)
                                    val newSrcBpm = computeStretchedSourceBpm(track, beats)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, newSrcBpm)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, beats)
                                    onUpdateTrack(track.copy(stretchEnabled = true, sourceBpm = newSrcBpm, lengthBeats = beats))
                                }
                            )
                            Box {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 78.dp, minHeight = 34.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(v.bgSurface)
                                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                                        .clickable { showModeMenu = true }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(track.stretchMode, fontFamily = v.bodyFont, color = v.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                DropdownMenu(expanded = showModeMenu, onDismissRequest = { showModeMenu = false }) {
                                    FlStretchModes.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m, fontFamily = v.bodyFont, fontSize = 11.sp) },
                                            onClick = {
                                                showModeMenu = false
                                                onUpdateTrack(track.copy(stretchMode = m))
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val detected = track.detectedBpm.takeIf { it > 10f } ?: projectBpm
                            FlChip("AUTO %.0f BPM".format(detected), track.stretchEnabled, v.statusPositive, "tl_editor_auto_bpm_btn") {
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, detected)
                                onUpdateTrack(track.copy(sourceBpm = detected, stretchEnabled = true, lengthBeats = 0f))
                            }
                            FlChip(if (track.loopClip) "LOOP" else "1SHOT", track.loopClip, v.accentPrimary, "tl_editor_loop_btn") {
                                val next = !track.loopClip
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LOOP, if (next) 1f else 0f)
                                onUpdateTrack(track.copy(loopClip = next))
                            }
                            FlChip(if (track.stretchEnabled) "SYNC" else "RAW", track.stretchEnabled, v.accentPrimary, "tl_editor_sync_btn") {
                                val next = !track.stretchEnabled
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, if (next) 1f else 0f)
                                onUpdateTrack(track.copy(stretchEnabled = next))
                            }
                            listOf("2G" to 2f, "3G" to 3f, "1B" to 4f, "2B" to 8f, "4B" to 16f).forEach { (lbl, beats) ->
                                FlChip(lbl, track.stretchEnabled && abs(effBeats - beats) < 0.08f, v.statusWarning, "tl_editor_stretch_${lbl.lowercase()}") {
                                    val srcBpm = computeStretchedSourceBpm(track, beats)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, srcBpm)
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, beats)
                                    onUpdateTrack(track.copy(stretchEnabled = true, sourceBpm = srcBpm, lengthBeats = beats))
                                }
                            }
                        }
                    }

                    // 5. Precomputed Effects Panel (selectively invalidates ONLY this sampleId's tiles!)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPanel)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("Precomputed effects", fontFamily = v.bodyFont, color = v.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlRadioRow("Remove DC offset", track.removeDcOffset) {
                                    WaveformMipmapEngine.invalidateSample(sampleId)
                                    onUpdateTrack(track.copy(removeDcOffset = !track.removeDcOffset))
                                }
                                FlRadioRow("Normalize", track.normalize) {
                                    WaveformMipmapEngine.invalidateSample(sampleId)
                                    onUpdateTrack(track.copy(normalize = !track.normalize))
                                }
                                FlRadioRow("Reverse", track.reverse) {
                                    WaveformMipmapEngine.invalidateSample(sampleId)
                                    onUpdateTrack(track.copy(reverse = !track.reverse))
                                }
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                FlRadioRow("Reverse polarity", track.reversePolarity) {
                                    WaveformMipmapEngine.invalidateSample(sampleId)
                                    onUpdateTrack(track.copy(reversePolarity = !track.reversePolarity))
                                }
                                FlRadioRow("Fade stereo", track.fadeStereo) {
                                    WaveformMipmapEngine.invalidateSample(sampleId)
                                    onUpdateTrack(track.copy(fadeStereo = !track.fadeStereo))
                                }
                                FlRadioRow("Swap stereo", track.swapStereo) {
                                    onUpdateTrack(track.copy(swapStereo = !track.swapStereo))
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlMiniKnob("START", track.trimStartNorm, v.accentPrimary) { next ->
                                val c = next.coerceIn(0f, (track.trimEndNorm - 0.05f).coerceAtLeast(0f))
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_START, c)
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(trimStartNorm = c))
                            }
                            FlMiniKnob("LENGTH", track.trimEndNorm, v.statusWarning) { next ->
                                val c = next.coerceIn((track.trimStartNorm + 0.05f).coerceAtMost(1f), 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_END, c)
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(trimEndNorm = c))
                            }
                            FlMiniKnob("IN", track.inFadeNorm, v.textSecondary) {
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(inFadeNorm = it))
                            }
                            FlMiniKnob("OUT", track.outFadeNorm, v.textSecondary) {
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(outFadeNorm = it))
                            }
                            FlMiniKnob("XFADE", track.crossfadeNorm, v.textSecondary) { onUpdateTrack(track.copy(crossfadeNorm = it)) }
                            FlMiniKnob("TRIM", track.trimEdgeNorm, v.textSecondary) { onUpdateTrack(track.copy(trimEdgeNorm = it)) }
                        }
                    }

                    // 6. Crisp Mipmap-Backed Waveform Preview inside floating editor
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.bgPanelDeep)
                            .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                    ) {
                        TiledWaveformView(
                            track = track.copy(trimStartNorm = 0f, trimEndNorm = 1f, loopClip = false),
                            projectBpm = projectBpm,
                            displayBeats = effBeats,
                            clipStartBeat = 0f,
                            beatWidthPx = 80f,
                            scrollXPx = 0,
                            viewportWidthPx = 2048,
                            accentColor = v.textPrimary,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Active trim markers overlaid cleanly
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val startX = track.trimStartNorm * size.width
                            val endX = track.trimEndNorm * size.width
                            if (startX > 1f) drawRect(v.scrimOverlay, Offset.Zero, Size(startX, size.height))
                            if (endX < size.width - 1f) drawRect(v.scrimOverlay, Offset(endX, 0f), Size(size.width - endX, size.height))
                            drawLine(v.statusWarning, Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2.5f)
                            drawLine(v.statusWarning, Offset(endX, 0f), Offset(endX, size.height), strokeWidth = 2.5f)
                        }
                        Text(
                            text = "Sampler",
                            fontFamily = v.bodyFont,
                            color = v.textSecondary.copy(alpha = 0.35f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Light,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        )
                    }
                }
            }

            // Bottom-Right Resize Corner Grip
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(26.dp)
                    .graphicsLayer { alpha = 0.85f }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val d = density.density.coerceAtLeast(1f)
                            widthDp = (widthDp + dragAmount.x / d).coerceIn(280f, 540f)
                            maxBodyHeightDp = (maxBodyHeightDp + dragAmount.y / d).coerceIn(200f, 520f)
                        }
                    }
                    .testTag("fl_sampler_resize_grip"),
                contentAlignment = Alignment.BottomEnd
            ) {
                Text("◢", color = v.accentPrimary, fontSize = 11.sp, modifier = Modifier.padding(2.dp))
            }
        }
    }
}

@Composable
private fun FlMiniKnob(
    label: String,
    norm: Float,
    accent: Color,
    onNormChange: (Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val currentNorm by rememberUpdatedState(norm)
    val currentOnChange by rememberUpdatedState(onNormChange)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.pointerInput(Unit) {
            var cur = currentNorm
            detectVerticalDragGestures(
                onDragStart = { cur = currentNorm }
            ) { change, dragAmount ->
                change.consume()
                cur = (cur - dragAmount / 110f).coerceIn(0f, 1f)
                currentOnChange(cur)
            }
        }
    ) {
        Canvas(modifier = Modifier.size(30.dp)) {
            val r = size.minDimension * 0.44f
            val c = Offset(size.width / 2f, size.height / 2f)
            drawCircle(color = v.bgSurface, radius = r, center = c)
            drawArc(
                color = v.borderColor,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                color = accent,
                startAngle = 135f,
                sweepAngle = 270f * norm.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )
            val ang = (135f + 270f * norm.coerceIn(0f, 1f)) * (PI / 180.0)
            drawLine(
                color = v.textPrimary,
                start = c,
                end = Offset(c.x + (cos(ang) * r * 0.72f).toFloat(), c.y + (sin(ang) * r * 0.72f).toFloat()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Text(label, fontFamily = v.bodyFont, color = v.textSecondary, fontSize = 7.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FlRadioRow(label: String, checked: Boolean, onClick: () -> Unit) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(if (checked) v.statusWarning else v.bgSurface)
                .border(1.5.dp, if (checked) v.textPrimary else v.borderColor, CircleShape)
        )
        Text(label, fontFamily = v.bodyFont, color = if (checked) v.textPrimary else v.textSecondary, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun FlChip(label: String, active: Boolean, activeColor: Color, testTag: String, onClick: () -> Unit) {
    val v = LocalPadForgeVisuals.current
    val onActive = if (activeColor.luminance() > 0.55f) Color(0xFF101216) else Color.White
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 40.dp, minHeight = 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else v.bgSurface)
            .border(1.dp, if (active) v.textPrimary else v.borderColor, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = v.bodyFont,
            color = if (active) onActive else v.textPrimary,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
