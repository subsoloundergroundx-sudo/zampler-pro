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
import com.example.ui.theme.HelveticaFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val FlWindowBg = Color(0xF52A3136)
private val FlPanelBg = Color(0xFF21272B)
private val FlHeaderBg = Color(0xFF1C2125)
private val FlBorder = Color(0xFF47525B)
private val FlAccentGreen = Color(0xFF7BE07A)
private val FlAccentCyan = Color(0xFF4FC3F7)
private val FlAccentAmber = Color(0xFFF5A623)
private val FlBadgeBg = Color(0xFF3A2830)
private val FlText = Color(0xFFE6EAEE)
private val FlTextMuted = Color(0xFF9BA6AF)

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
                .background(FlWindowBg)
                .border(1.5.dp, FlAccentCyan.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                .testTag("timeline_mini_audio_editor")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // 1. Draggable Title & Quick Controls Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(FlHeaderBg)
                        .border(1.dp, FlBorder)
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
                        tint = FlTextMuted,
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
                                .background(if (!track.mute) FlAccentGreen.copy(alpha = 0.22f) else Color(0xFF4A2328))
                                .border(1.dp, if (!track.mute) FlAccentGreen else Color(0xFFFF6B6B), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (!track.mute) "ON" else "Mute",
                                fontFamily = HelveticaFontFamily,
                                color = if (!track.mute) FlAccentGreen else Color(0xFFFF9B9B),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Text(
                        text = track.name.take(16),
                        fontFamily = HelveticaFontFamily,
                        color = FlText,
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
                                .background(FlAccentCyan.copy(alpha = 0.16f))
                                .border(1.dp, FlAccentCyan.copy(alpha = 0.8f), RoundedCornerShape(4.dp))
                                .clickable { onMakeUnique() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("fl_sampler_make_unique_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Make Unique", tint = FlAccentCyan, modifier = Modifier.size(12.dp))
                            Text("Unique", fontFamily = HelveticaFontFamily, color = FlAccentCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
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
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = FlText, modifier = Modifier.size(18.dp))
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
                            .background(FlPanelBg)
                            .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        FlMiniKnob(
                            label = "PAN",
                            norm = ((track.pan + 1f) * 0.5f).coerceIn(0f, 1f),
                            accent = FlTextMuted,
                            onNormChange = { n ->
                                val p = (n * 2f - 1f).coerceIn(-1f, 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PAN, p)
                                onUpdateTrack(track.copy(pan = p))
                            }
                        )
                        FlMiniKnob(
                            label = "VOL",
                            norm = (track.gain / 1.5f).coerceIn(0f, 1f),
                            accent = FlAccentCyan,
                            onNormChange = { n ->
                                val g = (n * 1.5f).coerceIn(0f, 1.5f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_GAIN, g)
                                onUpdateTrack(track.copy(gain = g))
                            }
                        )
                        FlMiniKnob(
                            label = "PIT",
                            norm = ((track.pitchSemitones + 12f) / 24f).coerceIn(0f, 1f),
                            accent = FlAccentAmber,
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
                                    .background(FlBadgeBg)
                                    .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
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
                                    fontFamily = HelveticaFontFamily,
                                    color = FlText,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            // Clear Mixer Routing Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(FlBadgeBg)
                                    .border(1.dp, FlAccentCyan.copy(alpha = 0.5f), RoundedCornerShape(4.dp))
                                    .clickable {
                                        val nextTrk = (track.mixerTrack + 1) % 11
                                        onUpdateTrack(track.copy(mixerTrack = nextTrk))
                                    }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                                    .testTag("fl_sampler_bus_badge"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (track.mixerTrack == 0) "Master" else "Bus ${track.mixerTrack}",
                                    fontFamily = HelveticaFontFamily,
                                    color = FlAccentCyan,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // 3. File Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(FlPanelBg)
                            .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("File", fontFamily = HelveticaFontFamily, color = FlTextMuted, fontSize = 9.sp)
                        Text(
                            text = track.fileName.ifBlank { track.name },
                            fontFamily = HelveticaFontFamily,
                            color = FlText,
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
                                .background(FlHeaderBg)
                                .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                                .clickable {
                                    onDismiss()
                                    onRequestReplaceAudio()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.FolderOpen, contentDescription = "Open Browser", tint = FlAccentCyan, modifier = Modifier.size(15.dp))
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xFF4A2328))
                                .border(1.dp, Color(0xFFB33A3A), RoundedCornerShape(4.dp))
                                .clickable { onRemoveTrack(track.trackIndex) }
                                .testTag("tl_editor_delete_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Clip", tint = Color(0xFFFF7A7A), modifier = Modifier.size(15.dp))
                        }
                    }

                    // 4. Time Stretching Panel
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(FlPanelBg)
                            .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Time stretching", fontFamily = HelveticaFontFamily, color = FlTextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FlMiniKnob(
                                label = "PITCH",
                                norm = ((track.pitchSemitones + 12f) / 24f).coerceIn(0f, 1f),
                                accent = FlAccentCyan,
                                onNormChange = { n ->
                                    val st = ((n * 24f) - 12f).roundToInt().toFloat()
                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_PITCH, st)
                                    onUpdateTrack(track.copy(pitchSemitones = st))
                                }
                            )
                            FlMiniKnob(
                                label = "MUL",
                                norm = ((track.stretchMul - 0.25f) / 3.75f).coerceIn(0f, 1f),
                                accent = FlAccentAmber,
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
                                accent = FlAccentGreen,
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
                                        .background(FlHeaderBg)
                                        .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                                        .clickable { showModeMenu = true }
                                        .padding(horizontal = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(track.stretchMode, fontFamily = HelveticaFontFamily, color = FlText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                                DropdownMenu(expanded = showModeMenu, onDismissRequest = { showModeMenu = false }) {
                                    FlStretchModes.forEach { m ->
                                        DropdownMenuItem(
                                            text = { Text(m, fontFamily = HelveticaFontFamily, fontSize = 11.sp) },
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
                            FlChip("AUTO %.0f BPM".format(detected), track.stretchEnabled, FlAccentGreen, "tl_editor_auto_bpm_btn") {
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, detected)
                                onUpdateTrack(track.copy(sourceBpm = detected, stretchEnabled = true, lengthBeats = 0f))
                            }
                            FlChip(if (track.loopClip) "LOOP" else "1SHOT", track.loopClip, FlAccentCyan, "tl_editor_loop_btn") {
                                val next = !track.loopClip
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LOOP, if (next) 1f else 0f)
                                onUpdateTrack(track.copy(loopClip = next))
                            }
                            FlChip(if (track.stretchEnabled) "SYNC" else "RAW", track.stretchEnabled, FlAccentCyan, "tl_editor_sync_btn") {
                                val next = !track.stretchEnabled
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, if (next) 1f else 0f)
                                onUpdateTrack(track.copy(stretchEnabled = next))
                            }
                            listOf("2G" to 2f, "3G" to 3f, "1B" to 4f, "2B" to 8f, "4B" to 16f).forEach { (lbl, beats) ->
                                FlChip(lbl, track.stretchEnabled && abs(effBeats - beats) < 0.08f, FlAccentAmber, "tl_editor_stretch_${lbl.lowercase()}") {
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
                            .background(FlPanelBg)
                            .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text("Precomputed effects", fontFamily = HelveticaFontFamily, color = FlTextMuted, fontSize = 9.sp, fontWeight = FontWeight.Bold)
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
                            FlMiniKnob("START", track.trimStartNorm, FlAccentCyan) { next ->
                                val c = next.coerceIn(0f, (track.trimEndNorm - 0.05f).coerceAtLeast(0f))
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_START, c)
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(trimStartNorm = c))
                            }
                            FlMiniKnob("LENGTH", track.trimEndNorm, FlAccentAmber) { next ->
                                val c = next.coerceIn((track.trimStartNorm + 0.05f).coerceAtMost(1f), 1f)
                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_TRIM_END, c)
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(trimEndNorm = c))
                            }
                            FlMiniKnob("IN", track.inFadeNorm, FlTextMuted) {
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(inFadeNorm = it))
                            }
                            FlMiniKnob("OUT", track.outFadeNorm, FlTextMuted) {
                                WaveformMipmapEngine.invalidateSample(sampleId)
                                onUpdateTrack(track.copy(outFadeNorm = it))
                            }
                            FlMiniKnob("XFADE", track.crossfadeNorm, FlTextMuted) { onUpdateTrack(track.copy(crossfadeNorm = it)) }
                            FlMiniKnob("TRIM", track.trimEdgeNorm, FlTextMuted) { onUpdateTrack(track.copy(trimEdgeNorm = it)) }
                        }
                    }

                    // 6. Crisp Mipmap-Backed Waveform Preview inside floating editor
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(78.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF161A1D))
                            .border(1.dp, FlBorder, RoundedCornerShape(4.dp))
                    ) {
                        TiledWaveformView(
                            track = track.copy(trimStartNorm = 0f, trimEndNorm = 1f, loopClip = false),
                            projectBpm = projectBpm,
                            displayBeats = effBeats,
                            clipStartBeat = 0f,
                            beatWidthPx = 80f,
                            scrollXPx = 0,
                            viewportWidthPx = 2048,
                            accentColor = Color(0xFFEAF0F5),
                            modifier = Modifier.fillMaxSize()
                        )
                        // Active trim markers overlaid cleanly
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val startX = track.trimStartNorm * size.width
                            val endX = track.trimEndNorm * size.width
                            if (startX > 1f) drawRect(Color.Black.copy(alpha = 0.52f), Offset.Zero, Size(startX, size.height))
                            if (endX < size.width - 1f) drawRect(Color.Black.copy(alpha = 0.52f), Offset(endX, 0f), Size(size.width - endX, size.height))
                            drawLine(FlAccentAmber, Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2.5f)
                            drawLine(FlAccentAmber, Offset(endX, 0f), Offset(endX, size.height), strokeWidth = 2.5f)
                        }
                        Text(
                            text = "Sampler",
                            fontFamily = HelveticaFontFamily,
                            color = Color.White.copy(alpha = 0.25f),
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
                Text("◢", color = FlAccentCyan, fontSize = 11.sp, modifier = Modifier.padding(2.dp))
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
            drawCircle(color = Color(0xFF191D20), radius = r, center = c)
            drawArc(
                color = Color(0xFF3A4349),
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
                color = Color.White,
                start = c,
                end = Offset(c.x + (cos(ang) * r * 0.72f).toFloat(), c.y + (sin(ang) * r * 0.72f).toFloat()),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        Text(label, fontFamily = HelveticaFontFamily, color = FlTextMuted, fontSize = 7.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun FlRadioRow(label: String, checked: Boolean, onClick: () -> Unit) {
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
                .background(if (checked) FlAccentAmber else Color(0xFF1B1F23))
                .border(1.5.dp, if (checked) Color.White else FlBorder, CircleShape)
        )
        Text(label, fontFamily = HelveticaFontFamily, color = if (checked) FlText else FlTextMuted, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun FlChip(label: String, active: Boolean, activeColor: Color, testTag: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 40.dp, minHeight = 32.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor else FlHeaderBg)
            .border(1.dp, if (active) Color.White else FlBorder, RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 7.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            color = if (active) Color.Black else FlText,
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
