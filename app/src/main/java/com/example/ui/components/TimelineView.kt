package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.project.PatternSlotConfig
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.project.defaultTimelineLanes
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

private sealed class SelectedTimelineItem {
    data class AudioClip(val trackIndex: Int) : SelectedTimelineItem()
    data class PatternClip(val clipId: String) : SelectedTimelineItem()
    data class AutomationClip(val clipId: String) : SelectedTimelineItem()
}

private sealed class ClipContextTarget {
    data class Audio(val track: TimelineTrackConfig) : ClipContextTarget()
    data class Pattern(val clip: TimelinePatternClip) : ClipContextTarget()
    data class Automation(val clip: TimelineAutomationClip) : ClipContextTarget()
}

private sealed class RenameTarget {
    data class Audio(val track: TimelineTrackConfig) : RenameTarget()
    data class Pattern(val clip: TimelinePatternClip) : RenameTarget()
    data class Automation(val clip: TimelineAutomationClip) : RenameTarget()
}

@Composable
fun TimelineView(
    tracks: List<TimelineTrackConfig>,
    lanes: List<TimelineLaneConfig> = defaultTimelineLanes(),
    patternClips: List<TimelinePatternClip> = emptyList(),
    automationClips: List<TimelineAutomationClip> = emptyList(),
    patternBank: List<PatternSlotConfig> = emptyList(),
    activePatternIndex: Int = 0,
    projectBpm: Float,
    isPlaying: Boolean,
    playheadBeat: Float,
    loopEnabled: Boolean = false,
    onTogglePlay: () -> Unit,
    onToggleLoop: () -> Unit = {},
    onSeekBeat: (Float) -> Unit = { NativeEngine.seekTimelineBeat(it) },
    onRequestAddAudio: () -> Unit,
    onRequestAddAudioAt: ((startBeat: Float, laneIndex: Int) -> Unit)? = null,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onSliceAudioTrack: ((TimelineTrackConfig, Float) -> Unit)? = null,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)? = null,
    onUpdateLane: (TimelineLaneConfig) -> Unit = {},
    onAddPatternClip: (TimelinePatternClip) -> Unit = {},
    onUpdatePatternClip: (TimelinePatternClip) -> Unit = {},
    onRemovePatternClip: (String) -> Unit = {},
    onMakePatternClipUnique: ((TimelinePatternClip) -> Unit)? = null,
    onSlicePatternClip: ((TimelinePatternClip, Float) -> Unit)? = null,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit = {},
    onUpdateAutomationClip: (TimelineAutomationClip) -> Unit = {},
    onRemoveAutomationClip: (String) -> Unit = {},
    onSliceAutomationClip: ((TimelineAutomationClip, Float) -> Unit)? = null,
    onEditPatternInSequencer: (Int) -> Unit = {},
    onOpenPatternPianoRoll: (Int) -> Unit = { onEditPatternInSequencer(it) },
    onOpenRenderDialog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val safeLanes = remember(lanes) { if (lanes.size >= 8) lanes else defaultTimelineLanes() }

    var snapMode by remember { mutableStateOf(TimelineSnap.LINE) }
    var sliceToolActive by remember { mutableStateOf(false) }
    var showSnapMenu by remember { mutableStateOf(false) }
    var showAddPatMenu by remember { mutableStateOf(false) }
    var showAddAutoMenu by remember { mutableStateOf(false) }
    var pxPerBeatDp by remember { mutableFloatStateOf(36f) }
    var laneHeightRawDp by remember { mutableFloatStateOf(68f) }
    var selectedItem by remember { mutableStateOf<SelectedTimelineItem?>(null) }
    var renamingLane by remember { mutableStateOf<TimelineLaneConfig?>(null) }
    var insertPrompt by remember { mutableStateOf<Pair<Float, Int>?>(null) }
    var contextTarget by remember { mutableStateOf<ClipContextTarget?>(null) }
    var renameTarget by remember { mutableStateOf<RenameTarget?>(null) }

    val laneHeightDp: Dp = laneHeightRawDp.dp
    val laneHeightPx = with(density) { laneHeightDp.toPx() }
    val beatWidthDp = pxPerBeatDp.dp
    val beatWidthPx = with(density) { beatWidthDp.toPx() }

    val maxClipEndBeat = remember(tracks, patternClips, automationClips, projectBpm) {
        val maxAudio = tracks.filter { it.isLoaded }.maxOfOrNull {
            it.startBeat + effectiveAudioClipBeats(it, projectBpm)
        } ?: 0f
        val maxPat = patternClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
        val maxAuto = automationClips.maxOfOrNull { it.startBeat + it.lengthBeats } ?: 0f
        max(32f, ceil((max(max(maxAudio, maxPat), maxAuto) + 8f) / 4f) * 4f)
    }
    val totalBeats = maxClipEndBeat.toInt().coerceIn(32, 256)
    val gridWidthDp = (totalBeats * pxPerBeatDp).dp

    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()

    fun addQuickAutomationClip(
        label: String,
        targetType: AutomationTargetType,
        targetParamId: Int,
        minVal: Float,
        maxVal: Float,
        defaultNorm: Float,
        colorHex: Long,
        startBeat: Float,
        laneIndex: Int
    ) {
        val newAuto = TimelineAutomationClip(
            clipId = UUID.randomUUID().toString(),
            name = label,
            laneIndex = laneIndex.coerceIn(0, 7),
            startBeat = startBeat.coerceAtLeast(0f),
            lengthBeats = 4.0f,
            targetType = targetType,
            targetParamId = targetParamId,
            minValue = minVal,
            maxValue = maxVal,
            colorHex = colorHex,
            points = createDefaultAutomationPoints(defaultNorm, 4.0f)
        )
        onAddAutomationClip(newAuto)
        selectedItem = SelectedTimelineItem.AutomationClip(newAuto.clipId)
    }

    fun slicePatternDefault(clip: TimelinePatternClip, splitBeat: Float) {
        val localSplit = (splitBeat - clip.startBeat)
        if (localSplit <= 0.25f || localSplit >= clip.lengthBeats - 0.25f) return
        if (onSlicePatternClip != null) {
            onSlicePatternClip(clip, splitBeat)
        } else {
            val leftLen = localSplit
            val rightLen = (clip.lengthBeats - localSplit).coerceAtLeast(0.25f)
            onUpdatePatternClip(clip.copy(lengthBeats = leftLen))
            val rightClip = clip.copy(
                clipId = UUID.randomUUID().toString(),
                startBeat = clip.startBeat + leftLen,
                lengthBeats = rightLen
            )
            onAddPatternClip(rightClip)
            selectedItem = SelectedTimelineItem.PatternClip(rightClip.clipId)
        }
    }

    fun sliceAutomationDefault(clip: TimelineAutomationClip, splitBeat: Float) {
        val localSplit = (splitBeat - clip.startBeat)
        if (localSplit <= 0.25f || localSplit >= clip.lengthBeats - 0.25f) return
        if (onSliceAutomationClip != null) {
            onSliceAutomationClip(clip, splitBeat)
        } else {
            val splitVal = evaluateAutomationNorm(clip.points, localSplit)
            val leftPts = (clip.points.filter { it.beatOffset < localSplit } +
                com.example.project.AutomationPoint(localSplit, splitVal))
                .sortedBy { it.beatOffset }
            val rightLen = (clip.lengthBeats - localSplit).coerceAtLeast(0.25f)
            val rightPts = (listOf(com.example.project.AutomationPoint(0f, splitVal)) +
                clip.points.filter { it.beatOffset > localSplit }
                    .map { it.copy(beatOffset = (it.beatOffset - localSplit).coerceIn(0f, rightLen)) })
                .sortedBy { it.beatOffset }
            onUpdateAutomationClip(clip.copy(lengthBeats = localSplit, points = leftPts))
            val rightClip = clip.copy(
                clipId = UUID.randomUUID().toString(),
                startBeat = clip.startBeat + localSplit,
                lengthBeats = rightLen,
                points = rightPts
            )
            onAddAutomationClip(rightClip)
            selectedItem = SelectedTimelineItem.AutomationClip(rightClip.clipId)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(v.bgPrimary.copy(alpha = if (v.isGlass) 0.72f else 1f))
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag("timeline_view"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // 1. FL Studio Playlist Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Play / Stop
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (isPlaying) v.accentRecord else v.accentPrimary)
                    .clickable { onTogglePlay() }
                    .testTag("timeline_play_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                    contentDescription = if (isPlaying) "Stop Song" else "Play Song",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Loop toggle
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (loopEnabled) v.accentSecondary else v.bgSurface)
                    .border(1.dp, if (loopEnabled) v.accentSecondary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onToggleLoop() }
                    .testTag("timeline_loop_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Repeat, contentDescription = "Loop Song", tint = Color.White, modifier = Modifier.size(18.dp))
            }

            // FL Razor / Scissors Slice Tool Toggle
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (sliceToolActive) v.accentRecord else v.bgSurface)
                    .border(1.dp, if (sliceToolActive) Color.White else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { sliceToolActive = !sliceToolActive }
                    .padding(horizontal = 8.dp)
                    .testTag("timeline_slice_tool_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCut,
                    contentDescription = "Slice Tool",
                    tint = if (sliceToolActive) Color.White else v.accentPrimary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (sliceToolActive) "CUT ON" else "SLICE",
                    fontFamily = HelveticaFontFamily,
                    color = if (sliceToolActive) Color.White else v.textPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Snap Selector
            Box {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { showSnapMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("timeline_snap_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "MAG:${snapMode.label}",
                        fontFamily = HelveticaFontFamily,
                        color = v.accentPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                DropdownMenu(expanded = showSnapMenu, onDismissRequest = { showSnapMenu = false }) {
                    TimelineSnap.values().forEach { s ->
                        DropdownMenuItem(
                            text = { Text("Snap: ${s.label}", fontFamily = HelveticaFontFamily, fontSize = 12.sp) },
                            onClick = {
                                snapMode = s
                                showSnapMenu = false
                            }
                        )
                    }
                }
            }

            // Zoom X - / +
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { pxPerBeatDp = (pxPerBeatDp - 8f).coerceAtLeast(18f) }
                    .testTag("timeline_zoom_out_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text("X-", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { pxPerBeatDp = (pxPerBeatDp + 8f).coerceAtMost(96f) }
                    .testTag("timeline_zoom_in_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text("X+", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            // Zoom Y - / +
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { laneHeightRawDp = (laneHeightRawDp - 10f).coerceAtLeast(48f) }
                    .testTag("timeline_zoom_y_out_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text("Y-", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { laneHeightRawDp = (laneHeightRawDp + 10f).coerceAtMost(112f) }
                    .testTag("timeline_zoom_y_in_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text("Y+", fontFamily = HelveticaFontFamily, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            // + AUDIO
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentPrimary)
                    .clickable { onRequestAddAudio() }
                    .padding(horizontal = 8.dp)
                    .testTag("timeline_add_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add Audio Track", tint = Color.White, modifier = Modifier.size(16.dp))
                Text("AUDIO", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }

            // + PAT
            Box {
                Row(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.accentSecondary)
                        .clickable { showAddPatMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("timeline_add_pat_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Filled.MusicNote, contentDescription = "Add Pattern Clip", tint = Color.White, modifier = Modifier.size(15.dp))
                    Text("PAT", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = showAddPatMenu, onDismissRequest = { showAddPatMenu = false }) {
                    val slots = if (patternBank.isNotEmpty()) patternBank else listOf(PatternSlotConfig(activePatternIndex))
                    val populated = slots.filter { it.notes.isNotEmpty() || it.index == activePatternIndex }
                    populated.take(12).forEach { slot ->
                        val beats = (slot.lengthSteps / 4f).coerceAtLeast(1f)
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Pattern P${slot.index + 1} (${slot.notes.size} notes • ${beats.toInt()}B)",
                                    fontFamily = HelveticaFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            onClick = {
                                showAddPatMenu = false
                                val nextStart = snapBeat(playheadBeat, snapMode)
                                val newClip = TimelinePatternClip(
                                    clipId = UUID.randomUUID().toString(),
                                    laneIndex = 0,
                                    patternIndex = slot.index,
                                    startBeat = nextStart,
                                    lengthBeats = beats
                                )
                                onAddPatternClip(newClip)
                                selectedItem = SelectedTimelineItem.PatternClip(newClip.clipId)
                            }
                        )
                    }
                }
            }

            // + AUTO CLIP
            Box {
                Row(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { showAddAutoMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("timeline_add_auto_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Filled.ShowChart, contentDescription = "Add Automation Clip", tint = Color(0xFFFFB300), modifier = Modifier.size(15.dp))
                    Text("AUTO", fontFamily = HelveticaFontFamily, color = Color(0xFFFFB300), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                DropdownMenu(expanded = showAddAutoMenu, onDismissRequest = { showAddAutoMenu = false }) {
                    val startB = snapBeat(playheadBeat, snapMode)
                    listOf(
                        Triple("MASTER VOLUME", NativeEngine.PARAM_MASTER_GAIN, 0f to 1.5f),
                        Triple("FILTER CUTOFF", NativeEngine.PARAM_FILTER_CUTOFF, 0f to 1f),
                        Triple("CRUSH MIX", NativeEngine.PARAM_CRUSH_WET, 0f to 1f),
                        Triple("REVERB MIX", NativeEngine.PARAM_REVERB_WET, 0f to 1f),
                        Triple("DELAY MIX", NativeEngine.PARAM_DELAY_WET, 0f to 1f)
                    ).forEach { (title, paramId, range) ->
                        DropdownMenuItem(
                            text = { Text("Auto: $title", fontFamily = HelveticaFontFamily, fontSize = 12.sp) },
                            onClick = {
                                showAddAutoMenu = false
                                addQuickAutomationClip(
                                    label = title,
                                    targetType = AutomationTargetType.GLOBAL_PARAM,
                                    targetParamId = paramId,
                                    minVal = range.first,
                                    maxVal = range.second,
                                    defaultNorm = 0.65f,
                                    colorHex = 0xFFFFB300L,
                                    startBeat = startB,
                                    laneIndex = 4
                                )
                            }
                        )
                    }
                }
            }

            // RENDER / EXPORT
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable { onOpenRenderDialog() }
                    .padding(horizontal = 8.dp)
                    .testTag("timeline_render_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Filled.Download, contentDescription = "Render Song", tint = v.accentPrimary, modifier = Modifier.size(15.dp))
                Text("RENDER", fontFamily = HelveticaFontFamily, color = v.accentPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 2. FL Studio Playlist Area: Left Track Column + Synchronized Scrollable Ruler & Clip Lanes
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
        ) {
            // Left Track Headers Column
            Column(
                modifier = Modifier
                    .width(114.dp)
                    .fillMaxHeight()
                    .background(v.bgPanel)
                    .border(1.dp, v.borderColor)
            ) {
                // Ruler corner badge
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "%.0f BPM".format(projectBpm),
                        fontFamily = HelveticaFontFamily,
                        color = v.accentPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(vScrollState)
                ) {
                    safeLanes.forEach { lane ->
                        val laneColor = laneAccentColor(lane.colorIndex)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(laneHeightDp)
                                .background(if (lane.mute) v.bgPrimary else v.bgSurface)
                                .border(0.5.dp, v.borderColor)
                                .clickable { renamingLane = lane },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .fillMaxHeight()
                                    .background(laneColor)
                            )
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 3.dp, vertical = 2.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = lane.name,
                                    fontFamily = HelveticaFontFamily,
                                    color = if (lane.mute) v.textSecondary else v.textPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 3.dp)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable { onUpdateLane(lane.copy(mute = !lane.mute)) }
                                            .testTag("timeline_lane_mute_${lane.laneIndex}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp, 22.dp)
                                                .background(if (lane.mute) v.accentRecord else v.bgPrimary)
                                                .border(1.dp, v.borderColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("M", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable { onUpdateLane(lane.copy(solo = !lane.solo)) }
                                            .testTag("timeline_lane_solo_${lane.laneIndex}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp, 22.dp)
                                                .background(if (lane.solo) Color(0xFFF0A30A) else v.bgPrimary)
                                                .border(1.dp, v.borderColor),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("S", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right Timeline Grid + Bar Ruler + Draggable/Stretchable Clips
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .horizontalScroll(hScrollState)
            ) {
                // Bar/Beat Ruler (Tap to seek playhead)
                Box(
                    modifier = Modifier
                        .width(gridWidthDp)
                        .height(28.dp)
                        .background(v.bgSurface)
                        .pointerInput(beatWidthPx, snapMode) {
                            detectTapGestures { offset ->
                                val beat = snapBeat(offset.x / beatWidthPx, snapMode)
                                onSeekBeat(beat)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        for (b in 0..totalBeats) {
                            val x = b * beatWidthPx
                            val isBar = b % 4 == 0
                            drawLine(
                                color = if (isBar) v.textPrimary.copy(alpha = 0.7f) else v.borderColor,
                                start = Offset(x, if (isBar) 0f else size.height * 0.55f),
                                end = Offset(x, size.height),
                                strokeWidth = if (isBar) 2f else 1f
                            )
                        }
                        val phX = playheadBeat * beatWidthPx
                        drawLine(v.accentRecord, Offset(phX, 0f), Offset(phX, size.height), strokeWidth = 3f)
                    }
                    Row(modifier = Modifier.fillMaxSize()) {
                        for (bar in 0 until (totalBeats / 4)) {
                            Box(
                                modifier = Modifier
                                    .width(beatWidthDp * 4)
                                    .fillMaxHeight()
                                    .padding(start = 4.dp, top = 2.dp)
                            ) {
                                Text(
                                    text = "${bar + 1}",
                                    fontFamily = HelveticaFontFamily,
                                    color = v.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // 8 Track Lanes Grid + Clips Overlay
                Box(
                    modifier = Modifier
                        .width(gridWidthDp)
                        .weight(1f)
                        .verticalScroll(vScrollState)
                ) {
                    val totalGridHeightDp = laneHeightDp * safeLanes.size
                    Box(
                        modifier = Modifier
                            .width(gridWidthDp)
                            .height(totalGridHeightDp)
                            .pointerInput(beatWidthPx, laneHeightPx, snapMode) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        val beat = snapBeat(offset.x / beatWidthPx, snapMode)
                                        onSeekBeat(beat)
                                    },
                                    onLongPress = { offset ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val beat = snapBeat(offset.x / beatWidthPx, snapMode)
                                        val laneIdx = (offset.y / laneHeightPx).toInt().coerceIn(0, safeLanes.lastIndex)
                                        insertPrompt = beat to laneIdx
                                    }
                                )
                            }
                    ) {
                        // Background Bar/Beat/Lane Grid Lines
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            for (row in 0..safeLanes.size) {
                                val y = row * laneHeightPx
                                if (row < safeLanes.size && row % 2 == 1) {
                                    drawRect(
                                        color = Color.White.copy(alpha = 0.025f),
                                        topLeft = Offset(0f, y),
                                        size = Size(size.width, laneHeightPx)
                                    )
                                }
                                drawLine(v.borderColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                            }
                            for (b in 0..totalBeats) {
                                val x = b * beatWidthPx
                                val isBar = b % 4 == 0
                                drawLine(
                                    color = if (isBar) v.textSecondary.copy(alpha = 0.38f) else v.borderColor.copy(alpha = 0.5f),
                                    start = Offset(x, 0f),
                                    end = Offset(x, size.height),
                                    strokeWidth = if (isBar) 1.5f else 0.8f
                                )
                            }
                        }

                        // Render Audio Sample Clips
                        tracks.filter { it.isLoaded }.forEach { track ->
                            val laneIdx = track.laneIndex.coerceIn(0, safeLanes.lastIndex)
                            val laneColor = laneAccentColor(safeLanes[laneIdx].colorIndex)
                            val clipBeats = effectiveAudioClipBeats(track, projectBpm)
                            val isSelected = selectedItem == SelectedTimelineItem.AudioClip(track.trackIndex)
                            var dragOffsetX by remember(track.trackIndex) { mutableFloatStateOf(0f) }
                            var dragOffsetY by remember(track.trackIndex) { mutableFloatStateOf(0f) }
                            var resizeDeltaX by remember(track.trackIndex) { mutableFloatStateOf(0f) }

                            val displayStart = (track.startBeat + dragOffsetX / beatWidthPx).coerceAtLeast(0f)
                            val displayBeats = (clipBeats + resizeDeltaX / beatWidthPx).coerceAtLeast(0.25f)
                            val displayLane = (laneIdx + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, safeLanes.lastIndex)

                            val leftDp = (displayStart * pxPerBeatDp).dp
                            val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
                            val topDp = laneHeightDp * displayLane + 2.dp

                            Box(
                                modifier = Modifier
                                    .offset(x = leftDp, y = topDp)
                                    .width(widthDp)
                                    .height(laneHeightDp - 4.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (track.mute) Color.DarkGray else laneColor.copy(alpha = 0.28f))
                                    .border(
                                        if (isSelected) 2.dp else 1.dp,
                                        if (isSelected) Color.White else if (sliceToolActive) v.accentRecord else laneColor,
                                        RoundedCornerShape(v.cornerRadiusDp)
                                    )
                                    .pointerInput(track.trackIndex, sliceToolActive, snapMode, beatWidthPx, pxPerBeatDp, track) {
                                        detectTapGestures(
                                            onTap = { tapOffset ->
                                                if (sliceToolActive) {
                                                    val rawSplit = track.startBeat + (tapOffset.x / beatWidthPx)
                                                    val splitBeat = if (snapMode == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, snapMode, pxPerBeatDp)
                                                    onSliceAudioTrack?.invoke(track, splitBeat)
                                                } else {
                                                    selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                                }
                                            },
                                            onDoubleTap = {
                                                selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                            },
                                            onLongPress = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                                contextTarget = ClipContextTarget.Audio(track)
                                            }
                                        )
                                    }
                                    .pointerInput(track.trackIndex, snapMode, beatWidthPx, laneHeightPx, pxPerBeatDp, track) {
                                        detectDragGestures(
                                            onDragStart = {
                                                selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                            },
                                            onDragEnd = {
                                                val newStart = snapBeat(track.startBeat + dragOffsetX / beatWidthPx, snapMode, pxPerBeatDp)
                                                val newLane = (track.laneIndex + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, 7)
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_START_BEAT, newStart)
                                                onUpdateTrack(track.copy(startBeat = newStart, laneIndex = newLane))
                                            },
                                            onDragCancel = {
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                            }
                                        ) { change, dragAmount ->
                                            change.consume()
                                            dragOffsetX += dragAmount.x
                                            dragOffsetY += dragAmount.y
                                        }
                                    }
                                    .testTag("timeline_audio_clip_${track.trackIndex}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .background(laneColor)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = "${track.name} • ${"%.0f".format(track.sourceBpm)}",
                                        fontFamily = HelveticaFontFamily,
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Real Waveform inside clip body
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 16.dp, bottom = 2.dp, start = 2.dp, end = 12.dp)
                                ) {
                                    val peaks = track.waveformPeaks
                                    if (peaks.isNotEmpty()) {
                                        val pStart = (track.trimStartNorm * peaks.size).toInt().coerceIn(0, peaks.lastIndex)
                                        val pEnd = (track.trimEndNorm * peaks.size).toInt().coerceIn(pStart + 1, peaks.size)
                                        val slice = peaks.subList(pStart, pEnd)
                                        val barW = (size.width / slice.size.toFloat()).coerceAtLeast(1.5f)
                                        val midY = size.height / 2f
                                        for (i in slice.indices) {
                                            val x = i * (size.width / slice.size.toFloat())
                                            val h = slice[i].coerceIn(0.06f, 1f) * size.height * 0.85f
                                            drawRect(
                                                color = Color.White.copy(alpha = 0.85f),
                                                topLeft = Offset(x, midY - h / 2f),
                                                size = Size(barW * 0.72f, h)
                                            )
                                        }
                                    }
                                }

                                // FL Studio Right-Edge Stretch / Resize Corner Handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(20.dp)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .pointerInput(track.trackIndex, snapMode, beatWidthPx, track) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                                },
                                                onDragEnd = {
                                                    val rawLen = clipBeats + resizeDeltaX / beatWidthPx
                                                    val snappedLen = max(0.25f, snapBeat(rawLen, snapMode))
                                                    resizeDeltaX = 0f
                                                    NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, snappedLen)
                                                    onUpdateTrack(track.copy(lengthBeats = snappedLen))
                                                },
                                                onDragCancel = { resizeDeltaX = 0f }
                                            ) { change, dragAmount ->
                                                change.consume()
                                                resizeDeltaX += dragAmount.x
                                            }
                                        }
                                        .testTag("timeline_audio_resize_${track.trackIndex}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Render Pattern Clips
                        patternClips.forEach { clip ->
                            val laneIdx = clip.laneIndex.coerceIn(0, safeLanes.lastIndex)
                            val laneColor = laneAccentColor((safeLanes[laneIdx].colorIndex + 3) % 8)
                            val isSelected = selectedItem == SelectedTimelineItem.PatternClip(clip.clipId)
                            var dragOffsetX by remember(clip.clipId) { mutableFloatStateOf(0f) }
                            var dragOffsetY by remember(clip.clipId) { mutableFloatStateOf(0f) }
                            var resizeDeltaX by remember(clip.clipId) { mutableFloatStateOf(0f) }

                            val displayStart = (clip.startBeat + dragOffsetX / beatWidthPx).coerceAtLeast(0f)
                            val displayBeats = (clip.lengthBeats + resizeDeltaX / beatWidthPx).coerceAtLeast(0.5f)
                            val displayLane = (laneIdx + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, safeLanes.lastIndex)

                            val leftDp = (displayStart * pxPerBeatDp).dp
                            val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
                            val topDp = laneHeightDp * displayLane + 2.dp
                            val slot = patternBank.getOrNull(clip.patternIndex)

                            Box(
                                modifier = Modifier
                                    .offset(x = leftDp, y = topDp)
                                    .width(widthDp)
                                    .height(laneHeightDp - 4.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (clip.mute) Color.DarkGray else laneColor.copy(alpha = 0.25f))
                                    .border(
                                        if (isSelected) 2.dp else 1.dp,
                                        if (isSelected) Color.White else if (sliceToolActive) v.accentRecord else laneColor,
                                        RoundedCornerShape(v.cornerRadiusDp)
                                    )
                                    .pointerInput(clip.clipId, sliceToolActive, snapMode, beatWidthPx, pxPerBeatDp, clip, slot) {
                                        detectTapGestures(
                                            onTap = { tapOffset ->
                                                if (sliceToolActive) {
                                                    val rawSplit = clip.startBeat + (tapOffset.x / beatWidthPx)
                                                    val splitBeat = if (snapMode == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, snapMode, pxPerBeatDp)
                                                    slicePatternDefault(clip, splitBeat)
                                                } else {
                                                    selectedItem = SelectedTimelineItem.PatternClip(clip.clipId)
                                                }
                                            },
                                            onDoubleTap = {
                                                val hasNotes = slot?.notes?.isNotEmpty() == true
                                                if (hasNotes) {
                                                    onOpenPatternPianoRoll(clip.patternIndex)
                                                } else {
                                                    onEditPatternInSequencer(clip.patternIndex)
                                                }
                                            },
                                            onLongPress = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedItem = SelectedTimelineItem.PatternClip(clip.clipId)
                                                contextTarget = ClipContextTarget.Pattern(clip)
                                            }
                                        )
                                    }
                                    .pointerInput(clip.clipId, snapMode, beatWidthPx, laneHeightPx, pxPerBeatDp, clip) {
                                        detectDragGestures(
                                            onDragStart = { selectedItem = SelectedTimelineItem.PatternClip(clip.clipId) },
                                            onDragEnd = {
                                                val newStart = snapBeat(clip.startBeat + dragOffsetX / beatWidthPx, snapMode, pxPerBeatDp)
                                                val newLane = (clip.laneIndex + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, 7)
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                onUpdatePatternClip(clip.copy(startBeat = newStart, laneIndex = newLane))
                                            },
                                            onDragCancel = {
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                            }
                                        ) { change, dragAmount ->
                                            change.consume()
                                            dragOffsetX += dragAmount.x
                                            dragOffsetY += dragAmount.y
                                        }
                                    }
                                    .testTag("timeline_pattern_clip_${clip.clipId}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .background(laneColor)
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = clip.customName.ifBlank { "PAT P${clip.patternIndex + 1}" },
                                        fontFamily = HelveticaFontFamily,
                                        color = Color.White,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Miniature Piano Roll Preview inside Pattern Clip
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 17.dp, bottom = 2.dp, start = 3.dp, end = 14.dp)
                                ) {
                                    val notes = slot?.notes.orEmpty()
                                    val patBeats = ((slot?.lengthSteps ?: 16) / 4f).coerceAtLeast(1f)
                                    val totalTicks = (slot?.lengthSteps ?: 16) * 2
                                    val padMin = notes.minOfOrNull { it.padIndex } ?: 0
                                    val padSpan = ((notes.maxOfOrNull { it.padIndex } ?: 0) - padMin + 1).coerceAtLeast(1)
                                    val repWidth = size.width * (patBeats / displayBeats).coerceAtMost(1f)
                                    val reps = ceil(displayBeats / patBeats).toInt().coerceIn(1, 16)
                                    for (r in 0 until reps) {
                                        val offX = r * repWidth
                                        if (offX >= size.width) break
                                        notes.forEach { n ->
                                            val nx = offX + (n.tick.toFloat() / totalTicks.toFloat()) * repWidth
                                            if (nx < size.width) {
                                                val ny = ((n.padIndex - padMin).toFloat() / padSpan.toFloat()) * (size.height - 4f)
                                                val nw = ((n.durationTicks.toFloat() / totalTicks.toFloat()) * repWidth).coerceAtLeast(3f)
                                                drawRect(
                                                    color = Color.White.copy(alpha = 0.9f),
                                                    topLeft = Offset(nx, ny),
                                                    size = Size(nw.coerceAtMost(size.width - nx), 3.5f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Right-edge resize corner handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(20.dp)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .pointerInput(clip.clipId, snapMode, beatWidthPx, clip) {
                                            detectDragGestures(
                                                onDragStart = { selectedItem = SelectedTimelineItem.PatternClip(clip.clipId) },
                                                onDragEnd = {
                                                    val rawLen = clip.lengthBeats + resizeDeltaX / beatWidthPx
                                                    val snappedLen = max(0.5f, snapBeat(rawLen, snapMode))
                                                    resizeDeltaX = 0f
                                                    onUpdatePatternClip(clip.copy(lengthBeats = snappedLen))
                                                },
                                                onDragCancel = { resizeDeltaX = 0f }
                                            ) { change, dragAmount ->
                                                change.consume()
                                                resizeDeltaX += dragAmount.x
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Render Automation Clips
                        automationClips.forEach { clip ->
                            val laneIdx = clip.laneIndex.coerceIn(0, safeLanes.lastIndex)
                            val clipColor = Color(clip.colorHex)
                            val isSelected = selectedItem == SelectedTimelineItem.AutomationClip(clip.clipId)
                            var dragOffsetX by remember(clip.clipId) { mutableFloatStateOf(0f) }
                            var dragOffsetY by remember(clip.clipId) { mutableFloatStateOf(0f) }
                            var resizeDeltaX by remember(clip.clipId) { mutableFloatStateOf(0f) }

                            val displayStart = (clip.startBeat + dragOffsetX / beatWidthPx).coerceAtLeast(0f)
                            val displayBeats = (clip.lengthBeats + resizeDeltaX / beatWidthPx).coerceAtLeast(0.5f)
                            val displayLane = (laneIdx + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, safeLanes.lastIndex)

                            val leftDp = (displayStart * pxPerBeatDp).dp
                            val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
                            val topDp = laneHeightDp * displayLane + 2.dp

                            Box(
                                modifier = Modifier
                                    .offset(x = leftDp, y = topDp)
                                    .width(widthDp)
                                    .height(laneHeightDp - 4.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (clip.mute) Color.DarkGray else clipColor.copy(alpha = 0.22f))
                                    .border(
                                        if (isSelected) 2.dp else 1.dp,
                                        if (isSelected) Color.White else if (sliceToolActive) v.accentRecord else clipColor,
                                        RoundedCornerShape(v.cornerRadiusDp)
                                    )
                                    .pointerInput(clip.clipId, sliceToolActive, snapMode, beatWidthPx, pxPerBeatDp, clip) {
                                        detectTapGestures(
                                            onTap = { tapOffset ->
                                                if (sliceToolActive) {
                                                    val rawSplit = clip.startBeat + (tapOffset.x / beatWidthPx)
                                                    val splitBeat = if (snapMode == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, snapMode, pxPerBeatDp)
                                                    sliceAutomationDefault(clip, splitBeat)
                                                } else {
                                                    selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId)
                                                }
                                            },
                                            onDoubleTap = {
                                                selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId)
                                            },
                                            onLongPress = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId)
                                                contextTarget = ClipContextTarget.Automation(clip)
                                            }
                                        )
                                    }
                                    .pointerInput(clip.clipId, snapMode, beatWidthPx, laneHeightPx, pxPerBeatDp, clip) {
                                        detectDragGestures(
                                            onDragStart = { selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId) },
                                            onDragEnd = {
                                                val newStart = snapBeat(clip.startBeat + dragOffsetX / beatWidthPx, snapMode, pxPerBeatDp)
                                                val newLane = (clip.laneIndex + (dragOffsetY / laneHeightPx).roundToInt()).coerceIn(0, 7)
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                                onUpdateAutomationClip(clip.copy(startBeat = newStart, laneIndex = newLane))
                                            },
                                            onDragCancel = {
                                                dragOffsetX = 0f
                                                dragOffsetY = 0f
                                            }
                                        ) { change, dragAmount ->
                                            change.consume()
                                            dragOffsetX += dragAmount.x
                                            dragOffsetY += dragAmount.y
                                        }
                                    }
                                    .testTag("timeline_auto_clip_${clip.clipId}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(16.dp)
                                        .background(clipColor.copy(alpha = 0.92f))
                                        .padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    Text(
                                        text = if (clip.mute) "MUTE • ${clip.name}" else "AUTO: ${clip.name}",
                                        fontFamily = HelveticaFontFamily,
                                        color = Color.Black,
                                        fontSize = 8.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                // Envelope Curve Preview
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 17.dp, bottom = 3.dp, start = 3.dp, end = 16.dp)
                                ) {
                                    val pts = clip.points.sortedBy { it.beatOffset }
                                    if (pts.isNotEmpty()) {
                                        val lenB = clip.lengthBeats.coerceAtLeast(0.25f)
                                        val w = size.width
                                        val h = size.height
                                        val stroke = Path()
                                        val fill = Path()
                                        val x0 = (pts.first().beatOffset / lenB).coerceIn(0f, 1f) * w
                                        val y0 = (1f - pts.first().valueNorm) * h
                                        stroke.moveTo(0f, y0)
                                        stroke.lineTo(x0, y0)
                                        fill.moveTo(0f, h)
                                        fill.lineTo(0f, y0)
                                        fill.lineTo(x0, y0)
                                        pts.drop(1).forEach { pt ->
                                            val px = (pt.beatOffset / lenB).coerceIn(0f, 1f) * w
                                            val py = (1f - pt.valueNorm) * h
                                            stroke.lineTo(px, py)
                                            fill.lineTo(px, py)
                                        }
                                        val lastY = (1f - pts.last().valueNorm) * h
                                        stroke.lineTo(w, lastY)
                                        fill.lineTo(w, lastY)
                                        fill.lineTo(w, h)
                                        fill.close()
                                        drawPath(fill, color = clipColor.copy(alpha = 0.28f))
                                        drawPath(stroke, color = Color.White, style = Stroke(width = 1.8.dp.toPx()))
                                    }
                                }

                                // Right-edge resize corner handle
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(20.dp)
                                        .fillMaxHeight()
                                        .background(Color.White.copy(alpha = 0.18f))
                                        .pointerInput(clip.clipId, snapMode, beatWidthPx, clip) {
                                            detectDragGestures(
                                                onDragStart = { selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId) },
                                                onDragEnd = {
                                                    val rawLen = clip.lengthBeats + resizeDeltaX / beatWidthPx
                                                    val snappedLen = max(0.5f, snapBeat(rawLen, snapMode))
                                                    val scale = (snappedLen / clip.lengthBeats.coerceAtLeast(0.25f))
                                                    val rescaledPts = clip.points.map {
                                                        it.copy(beatOffset = (it.beatOffset * scale).coerceIn(0f, snappedLen))
                                                    }
                                                    resizeDeltaX = 0f
                                                    onUpdateAutomationClip(clip.copy(lengthBeats = snappedLen, points = rescaledPts))
                                                },
                                                onDragCancel = { resizeDeltaX = 0f }
                                            ) { change, dragAmount ->
                                                change.consume()
                                                resizeDeltaX += dragAmount.x
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Live Playhead Vertical Line
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val phX = playheadBeat * beatWidthPx
                            drawLine(v.accentRecord, Offset(phX, 0f), Offset(phX, size.height), strokeWidth = 2.5f)
                        }
                    }
                }
            }
        }

        // 3. Inline Mini Sample / Pattern / Automation Clip Editor (when a clip is selected)
        when (val sel = selectedItem) {
            is SelectedTimelineItem.AudioClip -> {
                val track = tracks.firstOrNull { it.trackIndex == sel.trackIndex && it.isLoaded }
                if (track != null) {
                    TimelineMiniAudioEditor(
                        track = track,
                        projectBpm = projectBpm,
                        onUpdateTrack = onUpdateTrack,
                        onRemoveTrack = { idx ->
                            selectedItem = null
                            onRemoveTrack(idx)
                        },
                        onCloseEditor = { selectedItem = null }
                    )
                }
            }
            is SelectedTimelineItem.PatternClip -> {
                val clip = patternClips.firstOrNull { it.clipId == sel.clipId }
                if (clip != null) {
                    TimelineMiniPatternEditor(
                        clip = clip,
                        patternBank = patternBank,
                        onUpdateClip = onUpdatePatternClip,
                        onDeleteClip = { id ->
                            selectedItem = null
                            onRemovePatternClip(id)
                        },
                        onEditPatternInSequencer = onEditPatternInSequencer,
                        onMakeUnique = if (onMakePatternClipUnique != null) {
                            { onMakePatternClipUnique(clip) }
                        } else null,
                        onRenameClip = { renameTarget = RenameTarget.Pattern(clip) },
                        onCloseEditor = { selectedItem = null }
                    )
                }
            }
            is SelectedTimelineItem.AutomationClip -> {
                val clip = automationClips.firstOrNull { it.clipId == sel.clipId }
                if (clip != null) {
                    TimelineAutomationEditor(
                        clip = clip,
                        onUpdateClip = onUpdateAutomationClip,
                        onDeleteClip = { id ->
                            selectedItem = null
                            onRemoveAutomationClip(id)
                        },
                        onCloseEditor = { selectedItem = null }
                    )
                }
            }
            null -> Unit
        }
    }

    // Long-press on empty lane -> Insert Pattern / Audio / Automation
    insertPrompt?.let { (beat, laneIdx) ->
        AlertDialog(
            onDismissRequest = { insertPrompt = null },
            containerColor = v.editorBg,
            title = {
                Text(
                    "TRACK ${laneIdx + 1} • BEAT ${"%.1f".format(beat)}",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = v.editorAccent
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val slot = patternBank.getOrNull(activePatternIndex)
                    val patBeats = ((slot?.lengthSteps ?: 16) / 4f).coerceAtLeast(1f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.accentSecondary.copy(alpha = 0.22f))
                            .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable {
                                val newClip = TimelinePatternClip(
                                    clipId = UUID.randomUUID().toString(),
                                    laneIndex = laneIdx,
                                    patternIndex = activePatternIndex,
                                    startBeat = beat,
                                    lengthBeats = patBeats
                                )
                                onAddPatternClip(newClip)
                                selectedItem = SelectedTimelineItem.PatternClip(newClip.clipId)
                                insertPrompt = null
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.MusicNote, contentDescription = null, tint = v.accentSecondary, modifier = Modifier.size(18.dp))
                        Text("INSERIR PATTERN (P${activePatternIndex + 1})", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.accentPrimary.copy(alpha = 0.22f))
                            .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable {
                                insertPrompt = null
                                onRequestAddAudioAt?.invoke(beat, laneIdx) ?: onRequestAddAudio()
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = v.accentPrimary, modifier = Modifier.size(18.dp))
                        Text("INSERIR SAMPLE / AUDIO", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(Color(0xFFFFB300).copy(alpha = 0.20f))
                            .border(1.dp, Color(0xFFFFB300), RoundedCornerShape(v.cornerRadiusDp))
                            .clickable {
                                addQuickAutomationClip(
                                    label = "MASTER VOLUME",
                                    targetType = AutomationTargetType.GLOBAL_PARAM,
                                    targetParamId = NativeEngine.PARAM_MASTER_GAIN,
                                    minVal = 0f,
                                    maxVal = 1.5f,
                                    defaultNorm = 0.65f,
                                    colorHex = 0xFFFFB300L,
                                    startBeat = beat,
                                    laneIndex = laneIdx
                                )
                                insertPrompt = null
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.ShowChart, contentDescription = null, tint = Color(0xFFFFB300), modifier = Modifier.size(18.dp))
                        Text("INSERIR AUTO CLIPE", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { insertPrompt = null }) {
                    Text("FECHAR", fontFamily = HelveticaFontFamily, color = v.textSecondary)
                }
            }
        )
    }

    // Long-press on existing Clip -> Dark Glassmorphic Clip Context Pop-up
    contextTarget?.let { target ->
        val popupTitle = when (target) {
            is ClipContextTarget.Audio -> "AUDIO: ${target.track.name}"
            is ClipContextTarget.Pattern -> target.clip.customName.ifBlank { "PATTERN P${target.clip.patternIndex + 1}" }
            is ClipContextTarget.Automation -> "AUTO: ${target.clip.name}"
        }
        DarkGlassPopupDialog(
            title = popupTitle,
            onDismiss = { contextTarget = null },
            testTag = "tl_clip_glass_popup"
        ) {
            when (target) {
                is ClipContextTarget.Pattern -> {
                    val clip = target.clip
                    val hasNotes = patternBank.getOrNull(clip.patternIndex)?.notes?.isNotEmpty() == true
                    DarkGlassActionRow(
                        label = "CLONE (MAKE UNIQUE)",
                        icon = Icons.Filled.ContentCopy,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_clone"
                    ) {
                        contextTarget = null
                        if (onMakePatternClipUnique != null) {
                            onMakePatternClipUnique(clip)
                        } else {
                            onAddPatternClip(
                                clip.copy(
                                    clipId = UUID.randomUUID().toString(),
                                    startBeat = clip.startBeat + clip.lengthBeats
                                )
                            )
                        }
                    }
                    DarkGlassActionRow(
                        label = "RENAME / NICK",
                        icon = Icons.Filled.Edit,
                        tint = v.accentPrimary,
                        testTag = "tl_ctx_rename"
                    ) {
                        contextTarget = null
                        renameTarget = RenameTarget.Pattern(clip)
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = Color(0xFFFFB300),
                        testTag = "tl_ctx_cut"
                    ) {
                        contextTarget = null
                        slicePatternDefault(clip, clip.startBeat + clip.lengthBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = if (hasNotes) "EDIT (PIANO ROLL)" else "EDIT (SEQUENCER)",
                        icon = Icons.Filled.MusicNote,
                        tint = v.accentSecondary,
                        testTag = "tl_ctx_edit"
                    ) {
                        contextTarget = null
                        if (hasNotes) onOpenPatternPianoRoll(clip.patternIndex)
                        else onEditPatternInSequencer(clip.patternIndex)
                    }
                    DarkGlassActionRow(
                        label = if (clip.mute) "UNMUTE" else "MUTE",
                        icon = Icons.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        contextTarget = null
                        onUpdatePatternClip(clip.copy(mute = !clip.mute))
                    }
                    DarkGlassActionRow(
                        label = "DELETE",
                        icon = Icons.Filled.Delete,
                        tint = v.accentRecord,
                        testTag = "tl_ctx_delete"
                    ) {
                        contextTarget = null
                        if (selectedItem == SelectedTimelineItem.PatternClip(clip.clipId)) selectedItem = null
                        onRemovePatternClip(clip.clipId)
                    }
                }
                is ClipContextTarget.Audio -> {
                    val track = target.track
                    val clipBeats = effectiveAudioClipBeats(track, projectBpm)
                    DarkGlassActionRow(
                        label = "CLONE (MAKE UNIQUE)",
                        icon = Icons.Filled.ContentCopy,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_clone"
                    ) {
                        contextTarget = null
                        onCloneAudioTrack?.invoke(track)
                    }
                    DarkGlassActionRow(
                        label = "RENAME / NICK",
                        icon = Icons.Filled.Edit,
                        tint = v.accentPrimary,
                        testTag = "tl_ctx_rename"
                    ) {
                        contextTarget = null
                        renameTarget = RenameTarget.Audio(track)
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = Color(0xFFFFB300),
                        testTag = "tl_ctx_cut"
                    ) {
                        contextTarget = null
                        onSliceAudioTrack?.invoke(track, track.startBeat + clipBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = "EDIT AUDIO",
                        icon = Icons.Filled.Edit,
                        tint = v.accentSecondary,
                        testTag = "tl_ctx_edit"
                    ) {
                        contextTarget = null
                        selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                    }
                    DarkGlassActionRow(
                        label = if (track.mute) "UNMUTE" else "MUTE",
                        icon = Icons.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        contextTarget = null
                        val nextMute = !track.mute
                        NativeEngine.setTimelineTrackParam(track.trackIndex, NativeEngine.TIMELINE_PARAM_MUTE, if (nextMute) 1f else 0f)
                        onUpdateTrack(track.copy(mute = nextMute))
                    }
                    DarkGlassActionRow(
                        label = "DELETE",
                        icon = Icons.Filled.Delete,
                        tint = v.accentRecord,
                        testTag = "tl_ctx_delete"
                    ) {
                        contextTarget = null
                        if (selectedItem == SelectedTimelineItem.AudioClip(track.trackIndex)) selectedItem = null
                        onRemoveTrack(track.trackIndex)
                    }
                }
                is ClipContextTarget.Automation -> {
                    val clip = target.clip
                    DarkGlassActionRow(
                        label = "CLONE",
                        icon = Icons.Filled.ContentCopy,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_clone"
                    ) {
                        contextTarget = null
                        onAddAutomationClip(
                            clip.copy(
                                clipId = UUID.randomUUID().toString(),
                                startBeat = clip.startBeat + clip.lengthBeats
                            )
                        )
                    }
                    DarkGlassActionRow(
                        label = "RENAME / NICK",
                        icon = Icons.Filled.Edit,
                        tint = v.accentPrimary,
                        testTag = "tl_ctx_rename"
                    ) {
                        contextTarget = null
                        renameTarget = RenameTarget.Automation(clip)
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = Color(0xFFFFB300),
                        testTag = "tl_ctx_cut"
                    ) {
                        contextTarget = null
                        sliceAutomationDefault(clip, clip.startBeat + clip.lengthBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = "EDIT CURVE",
                        icon = Icons.Filled.ShowChart,
                        tint = Color(clip.colorHex),
                        testTag = "tl_ctx_edit"
                    ) {
                        contextTarget = null
                        selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId)
                    }
                    DarkGlassActionRow(
                        label = if (clip.mute) "UNMUTE" else "MUTE",
                        icon = Icons.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        contextTarget = null
                        onUpdateAutomationClip(clip.copy(mute = !clip.mute))
                    }
                    DarkGlassActionRow(
                        label = "DELETE",
                        icon = Icons.Filled.Delete,
                        tint = v.accentRecord,
                        testTag = "tl_ctx_delete"
                    ) {
                        contextTarget = null
                        if (selectedItem == SelectedTimelineItem.AutomationClip(clip.clipId)) selectedItem = null
                        onRemoveAutomationClip(clip.clipId)
                    }
                }
            }
        }
    }

    renameTarget?.let { rt ->
        val (title, initial) = when (rt) {
            is RenameTarget.Audio -> "Renomear Audio Clip" to rt.track.name
            is RenameTarget.Pattern -> "Renomear Pattern Clip (Nick)" to rt.clip.customName.ifBlank { "PAT P${rt.clip.patternIndex + 1}" }
            is RenameTarget.Automation -> "Renomear Auto Clip" to rt.clip.name
        }
        ClipRenameDialog(
            title = title,
            initialName = initial,
            onConfirm = { newName ->
                when (rt) {
                    is RenameTarget.Audio -> onUpdateTrack(rt.track.copy(name = newName.ifBlank { rt.track.name }))
                    is RenameTarget.Pattern -> onUpdatePatternClip(rt.clip.copy(customName = newName))
                    is RenameTarget.Automation -> onUpdateAutomationClip(rt.clip.copy(name = newName.ifBlank { rt.clip.name }))
                }
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    renamingLane?.let { lane ->
        LaneRenameDialog(
            lane = lane,
            onConfirm = { newName ->
                onUpdateLane(lane.copy(name = newName))
                renamingLane = null
            },
            onDismiss = { renamingLane = null }
        )
    }
}
