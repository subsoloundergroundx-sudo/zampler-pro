package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import com.example.core.ViewportCameraController
import com.example.core.isBeatRangeVisible
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.example.NativeEngine
import com.example.audio.CapturedAutomationEvent
import com.example.audio.CapturedPadEvent
import com.example.project.AutomationTargetType
import com.example.project.MixerChannelConfig
import com.example.project.PatternSlotConfig
import com.example.project.TimelineAutomationClip
import com.example.project.TimelineLaneConfig
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.project.defaultTimelineLanes
import com.example.ui.theme.AppThemeStyle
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
    onStopAll: () -> Unit = { NativeEngine.stopAll() },
    onToggleLoop: () -> Unit = {},
    onSeekBeat: (Float) -> Unit = { NativeEngine.seekTimelineBeat(it) },
    onRequestAddAudio: () -> Unit,
    onRequestAddAudioAt: ((startBeat: Float, laneIndex: Int) -> Unit)? = null,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onSliceAudioTrack: ((TimelineTrackConfig, Float) -> Unit)? = null,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)? = null,
    onMakeAudioTrackUnique: ((TimelineTrackConfig) -> Unit)? = null,
    onUpdateLane: (TimelineLaneConfig) -> Unit = {},
    onAddPatternClip: (TimelinePatternClip) -> Unit = {},
    onUpdatePatternClip: (TimelinePatternClip) -> Unit = {},
    onRemovePatternClip: (String) -> Unit = {},
    onMakePatternClipUnique: ((TimelinePatternClip) -> Unit)? = null,
    onConsolidatePatternClip: ((TimelinePatternClip) -> Unit)? = null,
    onSlicePatternClip: ((TimelinePatternClip, Float) -> Unit)? = null,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit = {},
    onUpdateAutomationClip: (TimelineAutomationClip) -> Unit = {},
    onRemoveAutomationClip: (String) -> Unit = {},
    onSliceAutomationClip: ((TimelineAutomationClip, Float) -> Unit)? = null,
    onEditPatternInSequencer: (Int) -> Unit = {},
    onOpenPatternPianoRoll: (Int) -> Unit = { onEditPatternInSequencer(it) },
    onOpenRenderDialog: () -> Unit = {},
    requestedSelectedAutoClipId: String? = null,
    onConsumeRequestedAutoClipId: () -> Unit = {},
    isRecording: Boolean = false,
    liveRecStartBeat: Float = 0f,
    liveRecordedNotes: List<CapturedPadEvent> = emptyList(),
    liveRecordedAutomations: List<CapturedAutomationEvent> = emptyList(),
    onSnapModeChanged: ((TimelineSnap, Float) -> Unit)? = null,
    onAddLane: (() -> Unit)? = null,
    mixerChannels: List<MixerChannelConfig> = emptyList(),
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val safeLanes = remember(lanes) { if (lanes.size >= 8) lanes else defaultTimelineLanes() }

    var snapMode by remember { mutableStateOf(TimelineSnap.LINE) }
    var lastActiveSnap by remember { mutableStateOf(TimelineSnap.LINE) }
    var sliceToolActive by remember { mutableStateOf(false) }
    var showSnapMenu by remember { mutableStateOf(false) }
    var showAddPatMenu by remember { mutableStateOf(false) }
    var showAddAutoMenu by remember { mutableStateOf(false) }
    var pickerExpanded by remember { mutableStateOf(false) }
    var pickerTab by remember { mutableIntStateOf(0) } // 0=PATTERNS, 1=AUDIO, 2=AUTO
    var pickerDragPayload by remember { mutableStateOf<TimelinePickerDragPayload?>(null) }
    var pickerDragRootPos by remember { mutableStateOf(Offset.Zero) }
    var gridRootRect by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val smoothPlayheadBeat = rememberSmoothPlayheadBeat(
        isPlaying = isPlaying,
        fallbackBeat = playheadBeat,
        bpm = projectBpm
    )
    var pxPerBeatDp by remember { mutableFloatStateOf(36f) }
    LaunchedEffect(snapMode, pxPerBeatDp) {
        onSnapModeChanged?.invoke(snapMode, pxPerBeatDp)
    }
    var viewportWidthPx by remember { mutableIntStateOf(1080) }
    var laneHeightRawDp by remember { mutableFloatStateOf(68f) }
    var selectedItem by remember { mutableStateOf<SelectedTimelineItem?>(null) }
    var selectedLaneIndex by remember { mutableStateOf<Int?>(null) }
    var rangeStartBeat by remember { mutableStateOf<Float?>(null) }
    var rangeEndBeat by remember { mutableStateOf<Float?>(null) }
    var showRangePopup by remember { mutableStateOf(false) }
    var audioPopupTrackIndex by remember { mutableStateOf<Int?>(null) }
    var multiSelectMode by remember { mutableStateOf(false) }
    var multiSelectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var renamingLane by remember { mutableStateOf<TimelineLaneConfig?>(null) }
    var insertPrompt by remember { mutableStateOf<Pair<Float, Int>?>(null) }
    var contextTarget by remember { mutableStateOf<ClipContextTarget?>(null) }
    var renameTarget by remember { mutableStateOf<RenameTarget?>(null) }
    val dragHoldScope = rememberCoroutineScope()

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
    val cameraController = remember { ViewportCameraController(initialZoomX = 36f, initialZoomY = 68f) }
    var cameraLodTier by remember { mutableIntStateOf(ViewportCameraController.LOD_MID) }
    var cameraGestureActive by remember { mutableStateOf(false) }
    // GPU-only pinch preview states: zero measure/layout/recomposition during active 2-finger pinch
    var pinchPreviewScaleX by remember { mutableFloatStateOf(1f) }
    var pinchPreviewScaleY by remember { mutableFloatStateOf(1f) }
    var pinchPreviewPivotX by remember { mutableFloatStateOf(0.5f) }
    var pinchPreviewPivotY by remember { mutableFloatStateOf(0.5f) }

    val viewStartBeat by remember(beatWidthPx) {
        derivedStateOf { (hScrollState.value.toFloat() / beatWidthPx.coerceAtLeast(1f)).coerceAtLeast(0f) }
    }
    val viewEndBeat by remember(beatWidthPx, viewportWidthPx) {
        derivedStateOf { ((hScrollState.value.toFloat() + viewportWidthPx.toFloat()) / beatWidthPx.coerceAtLeast(1f)).coerceAtLeast(4f) }
    }

    LaunchedEffect(requestedSelectedAutoClipId, automationClips) {
        val targetId = requestedSelectedAutoClipId ?: return@LaunchedEffect
        val clip = automationClips.firstOrNull { it.clipId == targetId } ?: return@LaunchedEffect
        selectedItem = SelectedTimelineItem.AutomationClip(clip.clipId)
        val targetX = (clip.startBeat * beatWidthPx).toInt().coerceAtLeast(0)
        val targetY = (clip.laneIndex * laneHeightPx).toInt().coerceAtLeast(0)
        hScrollState.animateScrollTo(targetX)
        vScrollState.animateScrollTo(targetY)
        onConsumeRequestedAutoClipId()
    }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(v.bgPrimary.copy(alpha = if (v.isGlass) 0.72f else 1f))
            .testTag("timeline_view")
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 6.dp, vertical = 4.dp),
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
                    contentDescription = if (isPlaying) "Pause Song" else "Play Song",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Koala-style Stop All (kills voices, Synfonex & FX tails without muting)
            TimelineStopAllButton(onStopAll = onStopAll)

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

            // Timeline Gear / Quick Insert & Actions Menu (>= 48.dp touch target)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                    .registerPopupAnchor("timeline_gear_menu_btn")
                    .clickable {
                        PopupAnchorRegistry.activateKey("timeline_gear_menu_btn")
                        val beat = snapBeat(playheadBeat, snapMode, pxPerBeatDp)
                        insertPrompt = beat to 0
                    }
                    .testTag("timeline_gear_menu_btn"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Timeline Insert & Options Menu",
                    tint = v.accentPrimary,
                    modifier = Modifier.size(18.dp)
                )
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

            // Cut / Slice directly at Playhead pointer (FL Studio style)
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgSurface)
                    .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        val splitBeat = playheadBeat.coerceAtLeast(0f)
                        tracks.filter { it.isLoaded }.forEach { tr ->
                            val endBeat = tr.startBeat + effectiveAudioClipBeats(tr, projectBpm)
                            if (splitBeat > tr.startBeat + 0.15f && splitBeat < endBeat - 0.15f) {
                                onSliceAudioTrack?.invoke(tr, splitBeat)
                            }
                        }
                        patternClips.toList().forEach { pc ->
                            if (splitBeat > pc.startBeat + 0.25f && splitBeat < pc.startBeat + pc.lengthBeats - 0.25f) {
                                slicePatternDefault(pc, splitBeat)
                            }
                        }
                        automationClips.toList().forEach { ac ->
                            if (splitBeat > ac.startBeat + 0.25f && splitBeat < ac.startBeat + ac.lengthBeats - 0.25f) {
                                sliceAutomationDefault(ac, splitBeat)
                            }
                        }
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("timeline_cut_playhead_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCut,
                    contentDescription = "Cut at Playhead",
                    tint = v.accentRecord,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "CUT@P",
                    fontFamily = HelveticaFontFamily,
                    color = v.accentRecord,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Magnetic Grid Snap Selector + Dedicated Toggleable Free Mode Button
            val isFreeMode = snapMode == TimelineSnap.NONE
            Box {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isFreeMode) v.bgSurface else v.accentPrimary.copy(alpha = 0.16f))
                        .border(1.dp, if (isFreeMode) v.borderColor else v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { showSnapMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("timeline_snap_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (isFreeMode) "SNAP:OFF" else "MAG:${snapMode.label}",
                        fontFamily = HelveticaFontFamily,
                        color = if (isFreeMode) v.textSecondary else v.accentPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                DropdownMenu(expanded = showSnapMenu, onDismissRequest = { showSnapMenu = false }) {
                    TimelineSnap.values().forEach { s ->
                        DropdownMenuItem(
                            text = { Text(if (s == TimelineSnap.NONE) "FREE (No Snap)" else "Snap: ${s.label}", fontFamily = HelveticaFontFamily, fontSize = 12.sp) },
                            onClick = {
                                if (s != TimelineSnap.NONE) lastActiveSnap = s
                                snapMode = s
                                showSnapMenu = false
                            }
                        )
                    }
                }
            }

            // Dedicated Free Mode Toggle
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (isFreeMode) Color(0xFFF5A623) else v.bgSurface)
                    .border(1.dp, if (isFreeMode) Color.White else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        snapMode = if (isFreeMode) lastActiveSnap else TimelineSnap.NONE
                    }
                    .padding(horizontal = 7.dp)
                    .testTag("timeline_free_mode_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "FREE",
                    fontFamily = HelveticaFontFamily,
                    color = if (isFreeMode) Color.Black else v.textPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // Quick Red-Selected Track Clear Button
            selectedLaneIndex?.let { selLane ->
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(Color(0xFFD92B3A))
                        .border(1.dp, Color.White, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            tracks.filter { it.isLoaded && it.laneIndex == selLane }.forEach { onRemoveTrack(it.trackIndex) }
                            patternClips.filter { it.laneIndex == selLane }.forEach { onRemovePatternClip(it.clipId) }
                            automationClips.filter { it.laneIndex == selLane }.forEach { onRemoveAutomationClip(it.clipId) }
                            selectedLaneIndex = null
                            selectedItem = null
                        }
                        .padding(horizontal = 7.dp)
                        .testTag("timeline_clear_selected_track_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "CLR T${selLane + 1}",
                        fontFamily = HelveticaFontFamily,
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black
                    )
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
                    .clickable { pxPerBeatDp = (pxPerBeatDp + 14f).coerceAtMost(220f) }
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
            // Zoom Y +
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

            // FL Studio Mobile Multi-Select Mode (Select All / Duplicate / Delete)
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (multiSelectMode) v.accentSecondary else v.bgSurface)
                    .border(1.dp, if (multiSelectMode) Color.White else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) multiSelectedIds = emptySet()
                    }
                    .padding(horizontal = 7.dp)
                    .testTag("timeline_multi_select_btn"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Filled.SelectAll, contentDescription = "Select Clips", tint = if (multiSelectMode) Color.Black else v.accentSecondary, modifier = Modifier.size(14.dp))
                Text("SEL", fontFamily = HelveticaFontFamily, color = if (multiSelectMode) Color.Black else v.textPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }

            if (multiSelectMode) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            val allIds = buildSet {
                                patternClips.forEach { add("p:${it.clipId}") }
                                automationClips.forEach { add("a:${it.clipId}") }
                                tracks.filter { it.isLoaded }.forEach { add("t:${it.trackIndex}") }
                            }
                            multiSelectedIds = allIds
                        }
                        .padding(horizontal = 6.dp)
                        .testTag("timeline_sel_all_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("ALL", fontFamily = HelveticaFontFamily, color = v.accentPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            patternClips.filter { "p:${it.clipId}" in multiSelectedIds }.forEach { pc ->
                                onAddPatternClip(pc.copy(clipId = UUID.randomUUID().toString(), startBeat = pc.startBeat + pc.lengthBeats))
                            }
                            automationClips.filter { "a:${it.clipId}" in multiSelectedIds }.forEach { ac ->
                                onAddAutomationClip(ac.copy(clipId = UUID.randomUUID().toString(), startBeat = ac.startBeat + ac.lengthBeats))
                            }
                            tracks.filter { it.isLoaded && "t:${it.trackIndex}" in multiSelectedIds }.forEach { tr ->
                                onCloneAudioTrack?.invoke(tr)
                            }
                        }
                        .padding(horizontal = 6.dp)
                        .testTag("timeline_sel_dup_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("DUP", fontFamily = HelveticaFontFamily, color = v.accentSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 44.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.accentRecord.copy(alpha = 0.25f))
                        .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            patternClips.filter { "p:${it.clipId}" in multiSelectedIds }.forEach { onRemovePatternClip(it.clipId) }
                            automationClips.filter { "a:${it.clipId}" in multiSelectedIds }.forEach { onRemoveAutomationClip(it.clipId) }
                            tracks.filter { it.isLoaded && "t:${it.trackIndex}" in multiSelectedIds }.forEach { onRemoveTrack(it.trackIndex) }
                            multiSelectedIds = emptySet()
                            selectedItem = null
                        }
                        .padding(horizontal = 6.dp)
                        .testTag("timeline_sel_del_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("DEL", fontFamily = HelveticaFontFamily, color = v.accentRecord, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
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
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { showAddAutoMenu = true }
                        .padding(horizontal = 8.dp)
                        .testTag("timeline_add_auto_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "Add Automation Clip", tint = v.accentSecondary, modifier = Modifier.size(15.dp))
                    Text("AUTO", fontFamily = v.bodyFont, color = v.accentSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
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

            if (isRecording) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.accentRecord.copy(alpha = 0.22f))
                        .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("timeline_live_rec_badge"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "● REC  ${liveRecordedNotes.size} MIDI  •  ${liveRecordedAutomations.size} AUTO",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        color = v.accentRecord,
                        maxLines = 1
                    )
                }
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
            TimelineTrackHeadersColumn(
                projectBpm = projectBpm,
                safeLanes = safeLanes,
                laneHeightDp = laneHeightDp,
                selectedLaneIndex = selectedLaneIndex,
                vScrollState = vScrollState,
                onToggleSelectLane = { laneIdx ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    selectedLaneIndex = if (selectedLaneIndex == laneIdx) null else laneIdx
                },
                onRenameLane = { renamingLane = it },
                onUpdateLane = onUpdateLane,
                onAddLane = onAddLane
            )

            // Right Timeline Grid + Bar Ruler + Draggable/Loopable/Stretchable Clips
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { viewportWidthPx = it.width.coerceAtLeast(1) }
                    .horizontalScroll(hScrollState)
            ) {
                // Bar/Beat Ruler: tap seeks playhead; drag creates highlighted FL Studio time-range selection!
                Box(
                    modifier = Modifier
                        .width(gridWidthDp)
                        .height(30.dp)
                        .background(v.bgSurface)
                        .testTag("timeline_ruler")
                        .pointerInput(beatWidthPx, snapMode, pxPerBeatDp, totalBeats) {
                            val slopPx = viewConfiguration.touchSlop
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val anchorBeat = snapBeat((down.position.x / beatWidthPx).coerceIn(0f, totalBeats.toFloat()), snapMode, pxPerBeatDp)
                                var draggingRange = false
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val dx = kotlin.math.abs(change.position.x - down.position.x)
                                    if (!change.pressed) {
                                        if (draggingRange) {
                                            val rs = rangeStartBeat ?: anchorBeat
                                            val re = rangeEndBeat ?: anchorBeat
                                            if (re - rs >= 0.25f) {
                                                showRangePopup = true
                                            } else {
                                                rangeStartBeat = null
                                                rangeEndBeat = null
                                                showRangePopup = false
                                                onSeekBeat(anchorBeat)
                                            }
                                        } else {
                                            rangeStartBeat = null
                                            rangeEndBeat = null
                                            showRangePopup = false
                                            onSeekBeat(anchorBeat)
                                        }
                                        break
                                    }
                                    if (dx > slopPx) {
                                        draggingRange = true
                                        val curBeat = snapBeat((change.position.x / beatWidthPx).coerceIn(0f, totalBeats.toFloat()), snapMode, pxPerBeatDp)
                                        rangeStartBeat = minOf(anchorBeat, curBeat)
                                        rangeEndBeat = maxOf(anchorBeat, curBeat)
                                        change.consume()
                                    }
                                }
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val rs = rangeStartBeat
                        val re = rangeEndBeat
                        if (rs != null && re != null && re > rs) {
                            drawRect(
                                color = Color(0x554FC3F7),
                                topLeft = Offset(rs * beatWidthPx, 0f),
                                size = Size((re - rs) * beatWidthPx, size.height)
                            )
                        }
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
                    }
                    // GPU-only 60 FPS interpolated ruler playhead cursor (0 ruler redraws per tick)
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(2.dp)
                            .graphicsLayer {
                                translationX = smoothPlayheadBeat.floatValue * beatWidthPx
                            }
                            .background(v.accentRecord)
                    )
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
                        .onGloballyPositioned { gridRootRect = it.boundsInRoot() }
                        .verticalScroll(vScrollState)
                ) {
                    val totalGridHeightDp = laneHeightDp * safeLanes.size
                    Box(
                        modifier = Modifier
                            .width(gridWidthDp)
                            .height(totalGridHeightDp)
                            .graphicsLayer {
                                if (pinchPreviewScaleX != 1f || pinchPreviewScaleY != 1f) {
                                    scaleX = pinchPreviewScaleX
                                    scaleY = pinchPreviewScaleY
                                    transformOrigin = TransformOrigin(pinchPreviewPivotX, pinchPreviewPivotY)
                                }
                            }
                            .timelinePinchZoom(
                                totalBeats = totalBeats,
                                laneCount = safeLanes.size,
                                viewportWidthPx = viewportWidthPx,
                                densityVal = density.density.coerceAtLeast(1f),
                                hScrollState = hScrollState,
                                vScrollState = vScrollState,
                                cameraController = cameraController,
                                getZoomX = { pxPerBeatDp },
                                getZoomY = { laneHeightRawDp },
                                onPreview = { sx, sy, px, py, lod ->
                                    pinchPreviewScaleX = sx
                                    pinchPreviewScaleY = sy
                                    pinchPreviewPivotX = px
                                    pinchPreviewPivotY = py
                                    cameraLodTier = lod
                                },
                                onGestureActive = { active ->
                                    cameraGestureActive = active
                                    com.example.core.PerformanceScheduler.setHeavyGestureActive(active)
                                },
                                onCommit = { zx, zy, lod ->
                                    pinchPreviewScaleX = 1f
                                    pinchPreviewScaleY = 1f
                                    pxPerBeatDp = zx
                                    laneHeightRawDp = zy
                                    cameraLodTier = lod
                                }
                            )
                            .pointerInput(beatWidthPx, laneHeightPx, snapMode, pxPerBeatDp) {
                                detectTapGestures(
                                    onTap = { offset ->
                                        val beat = snapBeat(offset.x / beatWidthPx, snapMode, pxPerBeatDp)
                                        onSeekBeat(beat)
                                    },
                                    onDoubleTap = { offset ->
                                        val laneIdx = (offset.y / laneHeightPx).toInt().coerceIn(0, safeLanes.lastIndex)
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedLaneIndex = if (selectedLaneIndex == laneIdx) null else laneIdx
                                    },
                                    onLongPress = { offset ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val beat = snapBeat(offset.x / beatWidthPx, snapMode, pxPerBeatDp)
                                        val laneIdx = (offset.y / laneHeightPx).toInt().coerceIn(0, safeLanes.lastIndex)
                                        insertPrompt = beat to laneIdx
                                    }
                                )
                            }
                    ) {
                        // Background Bar/Beat/Lane Grid Lines + Red Selected Track Highlight + Range Highlight
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            for (row in 0..safeLanes.size) {
                                val y = row * laneHeightPx
                                if (row < safeLanes.size) {
                                    if (selectedLaneIndex == row) {
                                        drawRect(
                                            color = Color(0x40D92B3A),
                                            topLeft = Offset(0f, y),
                                            size = Size(size.width, laneHeightPx)
                                        )
                                    } else if (row % 2 == 1) {
                                        drawRect(
                                            color = Color.White.copy(alpha = 0.025f),
                                            topLeft = Offset(0f, y),
                                            size = Size(size.width, laneHeightPx)
                                        )
                                    }
                                }
                                drawLine(
                                    if (selectedLaneIndex == row || selectedLaneIndex == row - 1) Color(0xFFFF4D5A) else v.borderColor,
                                    Offset(0f, y),
                                    Offset(size.width, y),
                                    strokeWidth = if (selectedLaneIndex == row || selectedLaneIndex == row - 1) 1.6f else 1f
                                )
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
                            val rs = rangeStartBeat
                            val re = rangeEndBeat
                            if (rs != null && re != null && re > rs) {
                                val rangeColor = if (v.style == AppThemeStyle.LOGIC_PRO) Color(0xFFF4D03F) else Color(0xFF4FC3F7)
                                drawRect(
                                    color = rangeColor.copy(alpha = 0.22f),
                                    topLeft = Offset(rs * beatWidthPx, 0f),
                                    size = Size((re - rs) * beatWidthPx, size.height)
                                )
                                drawLine(rangeColor, Offset(rs * beatWidthPx, 0f), Offset(rs * beatWidthPx, size.height), strokeWidth = 2f)
                                drawLine(rangeColor, Offset(re * beatWidthPx, 0f), Offset(re * beatWidthPx, size.height), strokeWidth = 2f)
                            }
                            val activeDrag = pickerDragPayload
                            if (activeDrag != null && gridRootRect.contains(pickerDragRootPos)) {
                                val localX = (pickerDragRootPos.x - gridRootRect.left) + hScrollState.value.toFloat()
                                val localY = (pickerDragRootPos.y - gridRootRect.top) + vScrollState.value.toFloat()
                                val dropBeat = snapBeat((localX / beatWidthPx.coerceAtLeast(1f)).coerceAtLeast(0f), snapMode, pxPerBeatDp)
                                val dropLane = (localY / laneHeightPx.coerceAtLeast(1f)).toInt().coerceIn(0, safeLanes.lastIndex)
                                drawRect(
                                    color = v.accentPrimary.copy(alpha = 0.28f),
                                    topLeft = Offset(dropBeat * beatWidthPx, dropLane * laneHeightPx),
                                    size = Size(4f * beatWidthPx, laneHeightPx)
                                )
                                drawRect(
                                    color = v.accentPrimary,
                                    topLeft = Offset(dropBeat * beatWidthPx, dropLane * laneHeightPx),
                                    size = Size(4f * beatWidthPx, laneHeightPx),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }

                        // Render Visible Audio Sample Clips (viewport-culled for 60-120fps scrolling & pinch)
                        tracks.filter { track ->
                            track.isLoaded && (
                                selectedItem == SelectedTimelineItem.AudioClip(track.trackIndex) ||
                                    isBeatRangeVisible(
                                        track.startBeat,
                                        effectiveAudioClipBeats(track, projectBpm),
                                        viewStartBeat,
                                        viewEndBeat
                                    )
                                )
                        }.forEach { track ->
                            key(track.trackIndex) {
                                val laneIdx = track.laneIndex.coerceIn(0, safeLanes.lastIndex)
                                val laneColor = if (v.style == AppThemeStyle.LOGIC_PRO) Color(0xFF3B93E0) else laneAccentColor(safeLanes[laneIdx].colorIndex)
                                val clipBeats = effectiveAudioClipBeats(track, projectBpm)
                                val isSelected = selectedItem == SelectedTimelineItem.AudioClip(track.trackIndex)
                                val isMultiSelected = "t:${track.trackIndex}" in multiSelectedIds
                                var dragOffsetX by remember { mutableFloatStateOf(0f) }
                                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                                var resizeDeltaX by remember { mutableFloatStateOf(0f) }
                                var isDragging by remember { mutableStateOf(false) }

                                val currentTrack by rememberUpdatedState(track)
                                val currentClipBeats by rememberUpdatedState(clipBeats)
                                val currentSnap by rememberUpdatedState(snapMode)
                                val currentBeatPx by rememberUpdatedState(beatWidthPx)
                                val currentLanePx by rememberUpdatedState(laneHeightPx)
                                val currentPxPerBeatDp by rememberUpdatedState(pxPerBeatDp)
                                val currentSliceTool by rememberUpdatedState(sliceToolActive)
                                val currentMultiSelect by rememberUpdatedState(multiSelectMode)

                                val displayBeats = (clipBeats + resizeDeltaX / beatWidthPx).coerceAtLeast(0.25f)
                                val baseLeftDp = (track.startBeat * pxPerBeatDp).dp
                                val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
                                val baseTopDp = laneHeightDp * laneIdx + 2.dp
                                val handleWidthDp = if (widthDp < 64.dp) 12.dp else 16.dp

                                Box(
                                    modifier = Modifier
                                        .zIndex(if (isDragging) 10f else if (isSelected) 2f else 1f)
                                        .offset(x = baseLeftDp, y = baseTopDp)
                                        .graphicsLayer {
                                            translationX = dragOffsetX
                                            translationY = dragOffsetY
                                        }
                                        .width(widthDp)
                                        .height(laneHeightDp - 4.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (track.mute) Color.DarkGray else laneColor.copy(alpha = 0.28f))
                                        .border(
                                            if (isSelected || isMultiSelected) 2.dp else 1.dp,
                                            when {
                                                isMultiSelected -> v.accentSecondary
                                                isSelected -> Color.White
                                                sliceToolActive -> v.accentRecord
                                                else -> laneColor
                                            },
                                            RoundedCornerShape(v.cornerRadiusDp)
                                        )
                                        .pointerInput(track.trackIndex) {
                                            // GPU-translated drag (zero offset feedback loop!) + real 650ms stationary hold timer
                                            val slopPx = viewConfiguration.touchSlop
                                            val gearW = 28.dp.toPx()
                                            val headerH = 22.dp.toPx()
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val startPos = down.position
                                                // Never hijack taps/drags on the top-right corner gear or right-edge resize handle
                                                val inGearZone = startPos.x >= size.width - gearW && startPos.y <= headerH
                                                val handleW = if (size.width < 64.dp.toPx()) 12.dp.toPx() else 16.dp.toPx()
                                                val inResizeZone = startPos.x >= size.width - handleW && startPos.y > headerH
                                                if (inGearZone || inResizeZone || down.isConsumed) return@awaitEachGesture

                                                var dragging = false
                                                var heldPopup = false
                                                var accumX = 0f
                                                var accumY = 0f
                                                var maxMove = 0f

                                                val holdJob = dragHoldScope.launch {
                                                    delay(650L)
                                                    if (!dragging && !heldPopup && maxMove <= slopPx && !currentSliceTool && !currentMultiSelect) {
                                                        heldPopup = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        selectedItem = SelectedTimelineItem.AudioClip(currentTrack.trackIndex)
                                                        audioPopupTrackIndex = currentTrack.trackIndex
                                                    }
                                                }

                                                try {
                                                    while (true) {
                                                        val evt = awaitPointerEvent()
                                                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (ch.isConsumed) {
                                                            holdJob.cancel()
                                                            break
                                                        }
                                                        val step = ch.positionChange()
                                                        accumX += step.x
                                                        accumY += step.y
                                                        val dist = kotlin.math.hypot(accumX.toDouble(), accumY.toDouble()).toFloat()
                                                        if (dist > maxMove) maxMove = dist

                                                        if (maxMove > slopPx) {
                                                            holdJob.cancel()
                                                        }

                                                        if (!ch.pressed) {
                                                            holdJob.cancel()
                                                            if (dragging) {
                                                                val t = currentTrack
                                                                val bPx = currentBeatPx.coerceAtLeast(1f)
                                                                val lPx = currentLanePx.coerceAtLeast(1f)
                                                                val newStart = snapBeat(t.startBeat + dragOffsetX / bPx, currentSnap, currentPxPerBeatDp)
                                                                val newLane = (t.laneIndex + (dragOffsetY / lPx).roundToInt()).coerceIn(0, 7)
                                                                dragOffsetX = 0f
                                                                dragOffsetY = 0f
                                                                isDragging = false
                                                                NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_START_BEAT, newStart)
                                                                onUpdateTrack(t.copy(startBeat = newStart, laneIndex = newLane))
                                                            } else if (!heldPopup) {
                                                                val t = currentTrack
                                                                if (currentSliceTool) {
                                                                    val rawSplit = t.startBeat + (startPos.x / currentBeatPx.coerceAtLeast(1f))
                                                                    val splitBeat = if (currentSnap == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, currentSnap, currentPxPerBeatDp)
                                                                    onSliceAudioTrack?.invoke(t, splitBeat)
                                                                } else if (currentMultiSelect) {
                                                                    val key = "t:${t.trackIndex}"
                                                                    multiSelectedIds = if (key in multiSelectedIds) multiSelectedIds - key else multiSelectedIds + key
                                                                } else {
                                                                    selectedItem = SelectedTimelineItem.AudioClip(t.trackIndex)
                                                                }
                                                            }
                                                            break
                                                        }

                                                        if (!dragging && !heldPopup && maxMove > slopPx && !currentSliceTool) {
                                                            dragging = true
                                                            isDragging = true
                                                            selectedItem = SelectedTimelineItem.AudioClip(currentTrack.trackIndex)
                                                        }
                                                        if (dragging) {
                                                            ch.consume()
                                                            dragOffsetX = accumX
                                                            dragOffsetY = accumY
                                                        }
                                                    }
                                                } finally {
                                                    holdJob.cancel()
                                                    if (isDragging) {
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        isDragging = false
                                                    }
                                                }
                                            }
                                        }
                                        .testTag("timeline_audio_clip_${track.trackIndex}")
                                ) {
                                    // Header bar at zIndex(3f) — corner gear is NEVER blocked by resize handle!
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(20.dp)
                                            .zIndex(3f)
                                            .background(laneColor)
                                            .padding(start = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val routeTag = when {
                                            track.bypassMasterFx -> " • DIRETO"
                                            track.unrouted -> " • SEM CANAL"
                                            else -> ""
                                        }
                                        Text(
                                            text = "${track.name} • ${"%.0f".format(track.sourceBpm)}$routeTag",
                                            fontFamily = HelveticaFontFamily,
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(26.dp)
                                                .fillMaxHeight()
                                                .registerPopupAnchor("timeline_audio_gear_${track.trackIndex}")
                                                .clickable {
                                                    PopupAnchorRegistry.activateKey("timeline_audio_gear_${track.trackIndex}")
                                                    selectedItem = SelectedTimelineItem.AudioClip(track.trackIndex)
                                                    audioPopupTrackIndex = track.trackIndex
                                                }
                                                .testTag("timeline_audio_gear_${track.trackIndex}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Settings, contentDescription = "Sample Editor", tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }

                                    // Viewport-culled Tiled LOD Mipmap Waveform (zero-alloc, crisp at max zoom, Smart Loop seams!)
                                    TiledWaveformView(
                                        track = track,
                                        projectBpm = projectBpm,
                                        displayBeats = displayBeats,
                                        clipStartBeat = track.startBeat,
                                        beatWidthPx = beatWidthPx,
                                        scrollXPx = hScrollState.value,
                                        viewportWidthPx = viewportWidthPx,
                                        accentColor = Color.White,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = 20.dp, bottom = 2.dp, start = 1.dp, end = handleWidthDp)
                                    )

                                    // Unified Right-Edge Controls: Smart Loop Handle (TOP) + Time Stretch Handle (BOTTOM)
                                    val bodyHeightDp = (laneHeightDp - 24.dp).coerceAtLeast(24.dp)
                                    val halfHandleDp = (bodyHeightDp * 0.48f).coerceAtLeast(12.dp)

                                    // Smart Loop Handle (Top-Right Edge below header — repeats pattern keeping original BPM & pitch!)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 20.dp)
                                            .zIndex(2f)
                                            .width(handleWidthDp)
                                            .height(halfHandleDp)
                                            .background(Color(0xFF4FC3F7).copy(alpha = if (track.loopClip) 0.48f else 0.24f))
                                            .border(0.5.dp, Color(0xFF4FC3F7).copy(alpha = 0.8f))
                                            .pointerInput(track.trackIndex) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        selectedItem = SelectedTimelineItem.AudioClip(currentTrack.trackIndex)
                                                    },
                                                    onDragEnd = {
                                                        val t = currentTrack
                                                        val bPx = currentBeatPx.coerceAtLeast(1f)
                                                        val rawLen = currentClipBeats + resizeDeltaX / bPx
                                                        val snappedLen = max(0.25f, snapBeat(rawLen, currentSnap, currentPxPerBeatDp))
                                                        resizeDeltaX = 0f
                                                        val looped = computeSmartLoopUpdate(t, snappedLen)
                                                        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_LOOP, 1f)
                                                        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, looped.lengthBeats)
                                                        onUpdateTrack(looped)
                                                    },
                                                    onDragCancel = { resizeDeltaX = 0f }
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    resizeDeltaX += dragAmount.x
                                                }
                                            }
                                            .testTag("timeline_audio_loop_${track.trackIndex}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("⟲", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }

                                    // Time Stretch Handle (Bottom-Right Edge — resizes duration & updates sourceBpm smoothly!)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .zIndex(2f)
                                            .width(handleWidthDp)
                                            .height(halfHandleDp)
                                            .background(Color(0xFFF5A623).copy(alpha = 0.30f))
                                            .border(0.5.dp, Color(0xFFF5A623).copy(alpha = 0.85f))
                                            .pointerInput(track.trackIndex) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        selectedItem = SelectedTimelineItem.AudioClip(currentTrack.trackIndex)
                                                    },
                                                    onDragEnd = {
                                                        val t = currentTrack
                                                        val bPx = currentBeatPx.coerceAtLeast(1f)
                                                        val rawLen = currentClipBeats + resizeDeltaX / bPx
                                                        val snappedLen = max(0.25f, snapBeat(rawLen, currentSnap, currentPxPerBeatDp))
                                                        resizeDeltaX = 0f
                                                        val stretched = computeSmartStretchUpdate(t, snappedLen)
                                                        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_STRETCH, 1f)
                                                        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_SOURCE_BPM, stretched.sourceBpm)
                                                        NativeEngine.setTimelineTrackParam(t.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, stretched.lengthBeats)
                                                        onUpdateTrack(stretched)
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
                                        Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }

                        // Render Visible Pattern Clips (viewport-culled)
                        patternClips.filter { clip ->
                            selectedItem == SelectedTimelineItem.PatternClip(clip.clipId) ||
                                isBeatRangeVisible(clip.startBeat, clip.lengthBeats, viewStartBeat, viewEndBeat)
                        }.forEach { clip ->
                            key(clip.clipId) {
                                val laneIdx = clip.laneIndex.coerceIn(0, safeLanes.lastIndex)
                                val laneColor = if (v.style == AppThemeStyle.LOGIC_PRO) Color(0xFF2EC46E) else laneAccentColor((safeLanes[laneIdx].colorIndex + 3) % 8)
                                val isSelected = selectedItem == SelectedTimelineItem.PatternClip(clip.clipId)
                                val isMultiSelected = "p:${clip.clipId}" in multiSelectedIds
                                var dragOffsetX by remember { mutableFloatStateOf(0f) }
                                var dragOffsetY by remember { mutableFloatStateOf(0f) }
                                var resizeDeltaX by remember { mutableFloatStateOf(0f) }
                                var isDragging by remember { mutableStateOf(false) }

                                val currentClip by rememberUpdatedState(clip)
                                val currentSnap by rememberUpdatedState(snapMode)
                                val currentBeatPx by rememberUpdatedState(beatWidthPx)
                                val currentLanePx by rememberUpdatedState(laneHeightPx)
                                val currentPxPerBeatDp by rememberUpdatedState(pxPerBeatDp)
                                val currentSliceTool by rememberUpdatedState(sliceToolActive)
                                val currentMultiSelect by rememberUpdatedState(multiSelectMode)

                                val displayBeats = (clip.lengthBeats + resizeDeltaX / beatWidthPx).coerceAtLeast(0.5f)
                                val baseLeftDp = (clip.startBeat * pxPerBeatDp).dp
                                val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
                                val baseTopDp = laneHeightDp * laneIdx + 2.dp
                                val handleWidthDp = if (widthDp < 64.dp) 12.dp else 16.dp
                                val slot = patternBank.getOrNull(clip.patternIndex)
                                val currentSlot by rememberUpdatedState(slot)

                                Box(
                                    modifier = Modifier
                                        .zIndex(if (isDragging) 10f else if (isSelected) 2f else 1f)
                                        .offset(x = baseLeftDp, y = baseTopDp)
                                        .graphicsLayer {
                                            translationX = dragOffsetX
                                            translationY = dragOffsetY
                                        }
                                        .width(widthDp)
                                        .height(laneHeightDp - 4.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (clip.mute) Color.DarkGray else laneColor.copy(alpha = 0.25f))
                                        .border(
                                            if (isSelected || isMultiSelected) 2.dp else 1.dp,
                                            if (isMultiSelected) v.accentSecondary else if (isSelected) Color.White else if (sliceToolActive) v.accentRecord else laneColor,
                                            RoundedCornerShape(v.cornerRadiusDp)
                                        )
                                        .pointerInput(clip.clipId) {
                                            detectTapGestures(
                                                onTap = { tapOffset ->
                                                    val c = currentClip
                                                    if (currentSliceTool) {
                                                        val rawSplit = c.startBeat + (tapOffset.x / currentBeatPx.coerceAtLeast(1f))
                                                        val splitBeat = if (currentSnap == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, currentSnap, currentPxPerBeatDp)
                                                        slicePatternDefault(c, splitBeat)
                                                    } else if (currentMultiSelect) {
                                                        val key = "p:${c.clipId}"
                                                        multiSelectedIds = if (key in multiSelectedIds) multiSelectedIds - key else multiSelectedIds + key
                                                    } else {
                                                        selectedItem = SelectedTimelineItem.PatternClip(c.clipId)
                                                    }
                                                },
                                                onDoubleTap = {
                                                    val c = currentClip
                                                    val hasNotes = currentSlot?.notes?.isNotEmpty() == true
                                                    if (hasNotes) {
                                                        onOpenPatternPianoRoll(c.patternIndex)
                                                    } else {
                                                        onEditPatternInSequencer(c.patternIndex)
                                                    }
                                                },
                                                onLongPress = {
                                                    val c = currentClip
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    selectedItem = SelectedTimelineItem.PatternClip(c.clipId)
                                                    contextTarget = ClipContextTarget.Pattern(c)
                                                }
                                            )
                                        }
                                        .pointerInput(clip.clipId) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    if (!currentSliceTool) {
                                                        isDragging = true
                                                        selectedItem = SelectedTimelineItem.PatternClip(currentClip.clipId)
                                                    }
                                                },
                                                onDragEnd = {
                                                    if (isDragging) {
                                                        val c = currentClip
                                                        val bPx = currentBeatPx.coerceAtLeast(1f)
                                                        val lPx = currentLanePx.coerceAtLeast(1f)
                                                        val newStart = snapBeat(c.startBeat + dragOffsetX / bPx, currentSnap, currentPxPerBeatDp)
                                                        val newLane = (c.laneIndex + (dragOffsetY / lPx).roundToInt()).coerceIn(0, 7)
                                                        dragOffsetX = 0f
                                                        dragOffsetY = 0f
                                                        isDragging = false
                                                        onUpdatePatternClip(c.copy(startBeat = newStart, laneIndex = newLane))
                                                    }
                                                },
                                                onDragCancel = {
                                                    dragOffsetX = 0f
                                                    dragOffsetY = 0f
                                                    isDragging = false
                                                }
                                            ) { change, dragAmount ->
                                                if (!currentSliceTool) {
                                                    change.consume()
                                                    dragOffsetX += dragAmount.x
                                                    dragOffsetY += dragAmount.y
                                                }
                                            }
                                        }
                                        .testTag("timeline_pattern_clip_${clip.clipId}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(20.dp)
                                            .zIndex(3f)
                                            .background(laneColor)
                                            .padding(start = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = clip.customName.ifBlank { "PAT P${clip.patternIndex + 1}" },
                                            fontFamily = HelveticaFontFamily,
                                            color = Color.White,
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(26.dp)
                                                .fillMaxHeight()
                                                .registerPopupAnchor("timeline_pat_gear_${clip.clipId}")
                                                .clickable {
                                                    PopupAnchorRegistry.activateKey("timeline_pat_gear_${clip.clipId}")
                                                    selectedItem = SelectedTimelineItem.PatternClip(clip.clipId)
                                                    contextTarget = ClipContextTarget.Pattern(clip)
                                                }
                                                .testTag("timeline_pat_gear_${clip.clipId}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Filled.Settings, contentDescription = "Consolidate or Unique", tint = Color.White, modifier = Modifier.size(12.dp))
                                        }
                                    }

                                    // Miniature Piano Roll Preview inside Pattern Clip
                                    Canvas(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(top = 21.dp, bottom = 2.dp, start = 3.dp, end = handleWidthDp)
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

                                    // Right-edge resize handle strictly BELOW header
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .zIndex(2f)
                                            .width(handleWidthDp)
                                            .height((laneHeightDp - 24.dp).coerceAtLeast(18.dp))
                                            .background(Color.White.copy(alpha = 0.16f))
                                            .pointerInput(clip.clipId) {
                                                detectDragGestures(
                                                    onDragStart = { selectedItem = SelectedTimelineItem.PatternClip(currentClip.clipId) },
                                                    onDragEnd = {
                                                        val c = currentClip
                                                        val bPx = currentBeatPx.coerceAtLeast(1f)
                                                        val rawLen = c.lengthBeats + resizeDeltaX / bPx
                                                        val snappedLen = max(0.5f, snapBeat(rawLen, currentSnap, currentPxPerBeatDp))
                                                        resizeDeltaX = 0f
                                                        onUpdatePatternClip(c.copy(lengthBeats = snappedLen))
                                                    },
                                                    onDragCancel = { resizeDeltaX = 0f }
                                                ) { change, dragAmount ->
                                                    change.consume()
                                                    resizeDeltaX += dragAmount.x
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        // Render Visible Automation Clips (viewport-culled)
                        automationClips.filter { clip ->
                            selectedItem == SelectedTimelineItem.AutomationClip(clip.clipId) ||
                                isBeatRangeVisible(clip.startBeat, clip.lengthBeats, viewStartBeat, viewEndBeat)
                        }.forEach { clip ->
                            key(clip.clipId) {
                                TimelineAutomationClipItem(
                                    clip = clip,
                                    laneCount = safeLanes.size,
                                    isSelected = selectedItem == SelectedTimelineItem.AutomationClip(clip.clipId),
                                    isMultiSelected = "a:${clip.clipId}" in multiSelectedIds,
                                    snapMode = snapMode,
                                    pxPerBeatDp = pxPerBeatDp,
                                    beatWidthPx = beatWidthPx,
                                    laneHeightDp = laneHeightDp,
                                    laneHeightPx = laneHeightPx,
                                    sliceToolActive = sliceToolActive,
                                    multiSelectMode = multiSelectMode,
                                    cameraLodTier = cameraLodTier,
                                    playheadBeat = playheadBeat,
                                    isPlaying = isPlaying,
                                    onTapSelect = { c, tapX ->
                                        if (sliceToolActive) {
                                            val rawSplit = c.startBeat + (tapX / beatWidthPx.coerceAtLeast(1f))
                                            val splitBeat = if (snapMode == TimelineSnap.NONE) rawSplit else snapBeat(rawSplit, snapMode, pxPerBeatDp)
                                            sliceAutomationDefault(c, splitBeat)
                                        } else if (multiSelectMode) {
                                            val keyId = "a:${c.clipId}"
                                            multiSelectedIds = if (keyId in multiSelectedIds) multiSelectedIds - keyId else multiSelectedIds + keyId
                                        } else {
                                            selectedItem = SelectedTimelineItem.AutomationClip(c.clipId)
                                        }
                                    },
                                    onSelect = { selectedItem = SelectedTimelineItem.AutomationClip(it.clipId) },
                                    onOpenContext = { c ->
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        selectedItem = SelectedTimelineItem.AutomationClip(c.clipId)
                                        contextTarget = ClipContextTarget.Automation(c)
                                    },
                                    onUpdateClip = onUpdateAutomationClip
                                )
                            }
                        }

                        // Live Performance Recording Overlay (real-time MIDI notes & knob/fader automation curves)
                        if (isRecording) {
                            TimelineLiveRecordingOverlay(
                                beatWidthPx = beatWidthPx,
                                laneHeightDp = laneHeightDp,
                                numLanes = safeLanes.size.coerceAtLeast(1),
                                playheadBeat = playheadBeat,
                                liveRecStartBeat = liveRecStartBeat,
                                liveRecordedNotes = liveRecordedNotes,
                                liveRecordedAutomations = liveRecordedAutomations
                            )
                        }

                        // Live 60 FPS Interpolated Playhead Vertical Line (GPU-only translationX)
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(2.dp)
                                .graphicsLayer {
                                    translationX = smoothPlayheadBeat.floatValue * beatWidthPx
                                }
                                .background(v.accentRecord)
                        )
                    }
                }
            }
        }

        TimelineInlineSelectedEditor(
            selectedItem = selectedItem,
            patternClips = patternClips,
            automationClips = automationClips,
            patternBank = patternBank,
            onUpdatePatternClip = onUpdatePatternClip,
            onRemovePatternClip = onRemovePatternClip,
            onEditPatternInSequencer = onEditPatternInSequencer,
            onMakePatternClipUnique = onMakePatternClipUnique,
            onRenamePatternClip = { renameTarget = RenameTarget.Pattern(it) },
            onUpdateAutomationClip = onUpdateAutomationClip,
            onRemoveAutomationClip = onRemoveAutomationClip,
            onClearSelection = { selectedItem = null }
        )

        TimelinePickerDragHost(
            pickerExpanded = pickerExpanded,
            pickerTab = pickerTab,
            onSetExpanded = { pickerExpanded = it },
            onSetTab = { pickerTab = it },
            playheadBeat = playheadBeat,
            snapMode = snapMode,
            pxPerBeatDp = pxPerBeatDp,
            selectedLaneIndex = selectedLaneIndex,
            safeLanes = safeLanes,
            patternBank = patternBank,
            tracks = tracks,
            mixerChannels = mixerChannels,
            gridRootRect = gridRootRect,
            hScrollValue = hScrollState.value,
            vScrollValue = vScrollState.value,
            beatWidthPx = beatWidthPx,
            laneHeightPx = laneHeightPx,
            pickerDragPayload = pickerDragPayload,
            pickerDragRootPos = pickerDragRootPos,
            onSetDragPayload = { pickerDragPayload = it },
            onSetDragRootPos = { pickerDragRootPos = it },
            onAddPatternClip = onAddPatternClip,
            onRequestAddAudio = onRequestAddAudio,
            onRequestAddAudioAt = onRequestAddAudioAt,
            onCloneAudioTrack = onCloneAudioTrack,
            onUpdateTrack = onUpdateTrack,
            onAddAutomationClip = onAddAutomationClip,
            onHaptic = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        )
    }

    TimelineRangePopupHost(
        showRangePopup = showRangePopup,
        rangeStartBeat = rangeStartBeat,
        rangeEndBeat = rangeEndBeat,
        tracks = tracks,
        patternClips = patternClips,
        automationClips = automationClips,
        projectBpm = projectBpm,
        onClearSelection = {
            rangeStartBeat = null
            rangeEndBeat = null
            showRangePopup = false
        },
        onClearSelectedItem = { selectedItem = null },
        onAddPatternClip = onAddPatternClip,
        onUpdatePatternClip = onUpdatePatternClip,
        onRemovePatternClip = onRemovePatternClip,
        onSlicePatternDefault = ::slicePatternDefault,
        onAddAutomationClip = onAddAutomationClip,
        onUpdateAutomationClip = onUpdateAutomationClip,
        onRemoveAutomationClip = onRemoveAutomationClip,
        onSliceAutomationDefault = ::sliceAutomationDefault,
        onUpdateTrack = onUpdateTrack,
        onRemoveTrack = onRemoveTrack,
        onCloneAudioTrack = onCloneAudioTrack,
        onConsolidatePatternClip = onConsolidatePatternClip,
        modifier = Modifier
            .align(Alignment.TopCenter)
            .padding(top = 60.dp)
            .zIndex(40f)
    )

    // Floating Draggable & Resizable FL Studio Sampler Editor Overlay (Timeline stays visible underneath!)
    val activeAudioPopup = audioPopupTrackIndex?.let { idx -> tracks.firstOrNull { it.trackIndex == idx && it.isLoaded } }
    if (activeAudioPopup != null) {
        FlStudioSamplerEditorDialog(
            track = activeAudioPopup,
            projectBpm = projectBpm,
            onUpdateTrack = onUpdateTrack,
            onRemoveTrack = { idx ->
                audioPopupTrackIndex = null
                selectedItem = null
                onRemoveTrack(idx)
            },
            onRequestReplaceAudio = {
                audioPopupTrackIndex = null
                onRequestAddAudio()
            },
            onMakeUnique = onMakeAudioTrackUnique?.let { fn -> { fn(activeAudioPopup) } },
            onDismiss = { audioPopupTrackIndex = null }
        )
    }
    } // End root Timeline overlay Box

    TimelineOverlayDialogs(
        insertPrompt = insertPrompt,
        onDismissInsertPrompt = { insertPrompt = null },
        contextTarget = contextTarget,
        onDismissContextTarget = { contextTarget = null },
        renameTarget = renameTarget,
        onSetRenameTarget = { renameTarget = it },
        renamingLane = renamingLane,
        onDismissRenamingLane = { renamingLane = null },
        patternBank = patternBank,
        activePatternIndex = activePatternIndex,
        projectBpm = projectBpm,
        selectedItem = selectedItem,
        onSetSelectedItem = { selectedItem = it },
        onSetAudioPopupTrackIndex = { audioPopupTrackIndex = it },
        onAddPatternClip = onAddPatternClip,
        onUpdatePatternClip = onUpdatePatternClip,
        onRemovePatternClip = onRemovePatternClip,
        onMakePatternClipUnique = onMakePatternClipUnique,
        onConsolidatePatternClip = onConsolidatePatternClip,
        onEditPatternInSequencer = onEditPatternInSequencer,
        onOpenPatternPianoRoll = onOpenPatternPianoRoll,
        onRequestAddAudio = onRequestAddAudio,
        onRequestAddAudioAt = onRequestAddAudioAt,
        onUpdateTrack = onUpdateTrack,
        onRemoveTrack = onRemoveTrack,
        onCloneAudioTrack = onCloneAudioTrack,
        onMakeAudioTrackUnique = onMakeAudioTrackUnique,
        onSliceAudioTrack = onSliceAudioTrack,
        onAddAutomationClip = onAddAutomationClip,
        onUpdateAutomationClip = onUpdateAutomationClip,
        onRemoveAutomationClip = onRemoveAutomationClip,
        onUpdateLane = onUpdateLane,
        onAddQuickAutomation = { beat, laneIdx ->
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
        },
        onSlicePatternDefault = ::slicePatternDefault,
        onSliceAutomationDefault = ::sliceAutomationDefault
    )
}

@Composable
private fun TimelineOverlayDialogs(
    insertPrompt: Pair<Float, Int>?,
    onDismissInsertPrompt: () -> Unit,
    contextTarget: ClipContextTarget?,
    onDismissContextTarget: () -> Unit,
    renameTarget: RenameTarget?,
    onSetRenameTarget: (RenameTarget?) -> Unit,
    renamingLane: TimelineLaneConfig?,
    onDismissRenamingLane: () -> Unit,
    patternBank: List<PatternSlotConfig>,
    activePatternIndex: Int,
    projectBpm: Float,
    selectedItem: SelectedTimelineItem?,
    onSetSelectedItem: (SelectedTimelineItem?) -> Unit,
    onSetAudioPopupTrackIndex: (Int?) -> Unit,
    onAddPatternClip: (TimelinePatternClip) -> Unit,
    onUpdatePatternClip: (TimelinePatternClip) -> Unit,
    onRemovePatternClip: (String) -> Unit,
    onMakePatternClipUnique: ((TimelinePatternClip) -> Unit)?,
    onConsolidatePatternClip: ((TimelinePatternClip) -> Unit)?,
    onEditPatternInSequencer: (Int) -> Unit,
    onOpenPatternPianoRoll: (Int) -> Unit,
    onRequestAddAudio: () -> Unit,
    onRequestAddAudioAt: ((startBeat: Float, laneIndex: Int) -> Unit)?,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)?,
    onMakeAudioTrackUnique: ((TimelineTrackConfig) -> Unit)?,
    onSliceAudioTrack: ((TimelineTrackConfig, Float) -> Unit)?,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit,
    onUpdateAutomationClip: (TimelineAutomationClip) -> Unit,
    onRemoveAutomationClip: (String) -> Unit,
    onUpdateLane: (TimelineLaneConfig) -> Unit,
    onAddQuickAutomation: (beat: Float, laneIdx: Int) -> Unit,
    onSlicePatternDefault: (TimelinePatternClip, Float) -> Unit,
    onSliceAutomationDefault: (TimelineAutomationClip, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current

    // Long-press on empty lane / timeline gear -> compact anchored floating pop-up
    insertPrompt?.let { (beat, laneIdx) ->
        AnchoredMiniPopup(
            title = "T${laneIdx + 1} • ${"%.1f".format(beat)}B",
            accentColor = v.editorAccent,
            testTag = "timeline_insert_popup",
            minWidthDp = 192,
            maxWidthDp = 236,
            onDismiss = onDismissInsertPrompt
        ) {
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
                        onSetSelectedItem(SelectedTimelineItem.PatternClip(newClip.clipId))
                        onDismissInsertPrompt()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.MusicNote, contentDescription = null, tint = v.accentSecondary, modifier = Modifier.size(16.dp))
                Text("PATTERN (P${activePatternIndex + 1})", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentPrimary.copy(alpha = 0.22f))
                    .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        onDismissInsertPrompt()
                        onRequestAddAudioAt?.invoke(beat, laneIdx) ?: onRequestAddAudio()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = v.accentPrimary, modifier = Modifier.size(16.dp))
                Text("SAMPLE / AUDIO", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.editorAccent.copy(alpha = 0.20f))
                    .border(1.dp, v.editorAccent, RoundedCornerShape(v.cornerRadiusDp))
                    .clickable {
                        onAddQuickAutomation(beat, laneIdx)
                        onDismissInsertPrompt()
                    }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.ShowChart, contentDescription = "Add Automation Clip", tint = v.editorAccent, modifier = Modifier.size(16.dp))
                Text("AUTO CLIP", fontFamily = v.bodyFont, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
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
            onDismiss = onDismissContextTarget,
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
                        testTag = "tl_ctx_clone",
                        onClick = {
                            onDismissContextTarget()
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
                    )
                    if (onConsolidatePatternClip != null) {
                        DarkGlassActionRow(
                            label = "CONSOLIDAR (AUDIO)",
                            icon = Icons.Filled.Download,
                            tint = Color(0xFF7BE07A),
                            testTag = "tl_ctx_consolidate"
                        ) {
                            onDismissContextTarget()
                            onConsolidatePatternClip(clip)
                        }
                    }
                    DarkGlassActionRow(
                        label = "RENAME / NICK",
                        icon = Icons.Filled.Edit,
                        tint = v.accentPrimary,
                        testTag = "tl_ctx_rename"
                    ) {
                        onDismissContextTarget()
                        onSetRenameTarget(RenameTarget.Pattern(clip))
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = Color(0xFFFFB300),
                        testTag = "tl_ctx_cut"
                    ) {
                        onDismissContextTarget()
                        onSlicePatternDefault(clip, clip.startBeat + clip.lengthBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = if (hasNotes) "EDIT (PIANO ROLL)" else "EDIT (SEQUENCER)",
                        icon = Icons.Filled.MusicNote,
                        tint = v.accentSecondary,
                        testTag = "tl_ctx_edit"
                    ) {
                        onDismissContextTarget()
                        if (hasNotes) onOpenPatternPianoRoll(clip.patternIndex)
                        else onEditPatternInSequencer(clip.patternIndex)
                    }
                    DarkGlassActionRow(
                        label = if (clip.mute) "UNMUTE" else "MUTE",
                        icon = Icons.AutoMirrored.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        onDismissContextTarget()
                        onUpdatePatternClip(clip.copy(mute = !clip.mute))
                    }
                    DarkGlassActionRow(
                        label = "DELETE",
                        icon = Icons.Filled.Delete,
                        tint = v.accentRecord,
                        testTag = "tl_ctx_delete"
                    ) {
                        onDismissContextTarget()
                        if (selectedItem == SelectedTimelineItem.PatternClip(clip.clipId)) onSetSelectedItem(null)
                        onRemovePatternClip(clip.clipId)
                    }
                }
                is ClipContextTarget.Audio -> {
                    val track = target.track
                    val clipBeats = effectiveAudioClipBeats(track, projectBpm)
                    DarkGlassActionRow(
                        label = "MAKE UNIQUE",
                        icon = Icons.Filled.ContentCopy,
                        tint = v.accentSecondary,
                        testTag = "tl_ctx_make_unique"
                    ) {
                        onDismissContextTarget()
                        onMakeAudioTrackUnique?.invoke(track) ?: onCloneAudioTrack?.invoke(track)
                    }
                    DarkGlassActionRow(
                        label = "CLONE CLIP",
                        icon = Icons.Filled.ContentCopy,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_clone"
                    ) {
                        onDismissContextTarget()
                        onCloneAudioTrack?.invoke(track)
                    }
                    DarkGlassActionRow(
                        label = "RENAME / NICK",
                        icon = Icons.Filled.Edit,
                        tint = v.accentPrimary,
                        testTag = "tl_ctx_rename"
                    ) {
                        onDismissContextTarget()
                        onSetRenameTarget(RenameTarget.Audio(track))
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_cut"
                    ) {
                        onDismissContextTarget()
                        onSliceAudioTrack?.invoke(track, track.startBeat + clipBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = "EDIT AUDIO",
                        icon = Icons.Filled.Edit,
                        tint = v.accentSecondary,
                        testTag = "tl_ctx_edit"
                    ) {
                        onDismissContextTarget()
                        onSetSelectedItem(SelectedTimelineItem.AudioClip(track.trackIndex))
                        onSetAudioPopupTrackIndex(track.trackIndex)
                    }
                    DarkGlassActionRow(
                        label = if (track.mute) "UNMUTE" else "MUTE",
                        icon = Icons.AutoMirrored.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        onDismissContextTarget()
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
                        onDismissContextTarget()
                        if (selectedItem == SelectedTimelineItem.AudioClip(track.trackIndex)) onSetSelectedItem(null)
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
                        onDismissContextTarget()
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
                        onDismissContextTarget()
                        onSetRenameTarget(RenameTarget.Automation(clip))
                    }
                    DarkGlassActionRow(
                        label = "CUT / SLICE",
                        icon = Icons.Filled.ContentCut,
                        tint = v.editorAccent,
                        testTag = "tl_ctx_cut"
                    ) {
                        onDismissContextTarget()
                        onSliceAutomationDefault(clip, clip.startBeat + clip.lengthBeats * 0.5f)
                    }
                    DarkGlassActionRow(
                        label = "EDIT CURVE",
                        icon = Icons.AutoMirrored.Filled.ShowChart,
                        tint = Color(clip.colorHex),
                        testTag = "tl_ctx_edit"
                    ) {
                        onDismissContextTarget()
                        onSetSelectedItem(SelectedTimelineItem.AutomationClip(clip.clipId))
                    }
                    DarkGlassActionRow(
                        label = if (clip.mute) "UNMUTE" else "MUTE",
                        icon = Icons.AutoMirrored.Filled.VolumeOff,
                        tint = v.textSecondary,
                        testTag = "tl_ctx_mute"
                    ) {
                        onDismissContextTarget()
                        onUpdateAutomationClip(clip.copy(mute = !clip.mute))
                    }
                    DarkGlassActionRow(
                        label = "DELETE",
                        icon = Icons.Filled.Delete,
                        tint = v.accentRecord,
                        testTag = "tl_ctx_delete"
                    ) {
                        onDismissContextTarget()
                        if (selectedItem == SelectedTimelineItem.AutomationClip(clip.clipId)) onSetSelectedItem(null)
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
                onSetRenameTarget(null)
            },
            onDismiss = { onSetRenameTarget(null) }
        )
    }

    renamingLane?.let { lane ->
        LaneRenameDialog(
            lane = lane,
            onConfirm = { newName ->
                onUpdateLane(lane.copy(name = newName))
                onDismissRenamingLane()
            },
            onDismiss = onDismissRenamingLane
        )
    }
}

@Composable
private fun TimelineStopAllButton(onStopAll: () -> Unit) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.bgSurface)
            .border(1.dp, v.accentRecord.copy(alpha = 0.75f), RoundedCornerShape(v.cornerRadiusDp))
            .clickable { onStopAll() }
            .testTag("timeline_stop_all_btn"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Stop,
            contentDescription = "Stop All Audio",
            tint = v.accentRecord,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun Modifier.timelinePinchZoom(
    totalBeats: Int,
    laneCount: Int,
    viewportWidthPx: Int,
    densityVal: Float,
    hScrollState: androidx.compose.foundation.ScrollState,
    vScrollState: androidx.compose.foundation.ScrollState,
    cameraController: ViewportCameraController,
    getZoomX: () -> Float,
    getZoomY: () -> Float,
    onPreview: (scaleX: Float, scaleY: Float, pivotX: Float, pivotY: Float, lod: Int) -> Unit,
    onGestureActive: (Boolean) -> Unit,
    onCommit: (zoomX: Float, zoomY: Float, lod: Int) -> Unit
): Modifier = pointerInput(totalBeats, viewportWidthPx, laneCount) {
    awaitEachGesture {
        var didPinch = false
        val startZoomX = getZoomX()
        val startZoomY = getZoomY()
        val startScrollX = hScrollState.value.toFloat()
        val startScrollY = vScrollState.value.toFloat()
        var targetZoomX = startZoomX
        var targetZoomY = startZoomY
        var anchorBeat = 0f
        var anchorLocalX = 0f
        var pivotX = 0.5f
        var pivotY = 0.5f
        var lastTsNanos = System.nanoTime()
        cameraController.syncFromExternal(
            zoomX = startZoomX,
            zoomY = startZoomY,
            panX = startScrollX,
            panY = startScrollY
        )
        while (true) {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
                val rawZoom = event.calculateZoom()
                val panDelta = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                if (kotlin.math.abs(rawZoom - 1f) > 0.004f || kotlin.math.abs(panDelta.x) > 0.5f) {
                    if (!didPinch) {
                        didPinch = true
                        onGestureActive(true)
                        val gridW = (totalBeats * startZoomX * densityVal).coerceAtLeast(1f)
                        val gridH = (laneCount * startZoomY * densityVal).coerceAtLeast(1f)
                        anchorBeat = (centroid.x / (startZoomX * densityVal).coerceAtLeast(1f)).coerceAtLeast(0f)
                        anchorLocalX = (centroid.x - startScrollX).coerceAtLeast(0f)
                        pivotX = (centroid.x / gridW).coerceIn(0f, 1f)
                        pivotY = (centroid.y / gridH).coerceIn(0f, 1f)
                    }
                    val nowNanos = System.nanoTime()
                    val dt = ((nowNanos - lastTsNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                    lastTsNanos = nowNanos
                    val vw = viewportWidthPx.toFloat().coerceAtLeast(1f)
                    val maxPanX = (totalBeats * targetZoomX * densityVal - vw).coerceAtLeast(0f)
                    val maxPanY = (laneCount * targetZoomY * densityVal - 100f).coerceAtLeast(0f)
                    cameraController.accumulator.onPinchMove(
                        scaleDelta = rawZoom.coerceIn(0.84f, 1.20f),
                        focalX = centroid.x - startScrollX,
                        focalY = centroid.y - startScrollY,
                        viewportW = vw,
                        viewportH = (size.height.toFloat()).coerceAtLeast(1f)
                    )
                    cameraController.accumulator.onPanMove(panDelta.x, 0f)
                    val snap = cameraController.publishFrame(dt, vw, maxPanX, maxPanY, densityVal)
                    targetZoomX = snap.zoomX
                    targetZoomY = snap.zoomY
                    onPreview(
                        (targetZoomX / startZoomX.coerceAtLeast(1f)).coerceIn(0.25f, 4f),
                        (targetZoomY / startZoomY.coerceAtLeast(1f)).coerceIn(0.55f, 2.2f),
                        pivotX,
                        pivotY,
                        snap.lodTier
                    )
                    event.changes.forEach { it.consume() }
                }
            }
            if (pressedCount == 0) {
                if (didPinch) {
                    val nextScrollX = (anchorBeat * targetZoomX * densityVal - anchorLocalX)
                        .coerceIn(0f, (totalBeats * targetZoomX * densityVal).coerceAtLeast(0f))
                    val deltaPan = nextScrollX - hScrollState.value.toFloat()
                    if (kotlin.math.abs(deltaPan) > 0.5f) {
                        hScrollState.dispatchRawDelta(deltaPan)
                    }
                    cameraController.clearGestureActive()
                    onCommit(targetZoomX, targetZoomY, cameraController.current().lodTier)
                    onGestureActive(false)
                }
                break
            }
        }
    }
}

@Composable
private fun TimelineAutomationClipItem(
    clip: TimelineAutomationClip,
    laneCount: Int,
    isSelected: Boolean,
    isMultiSelected: Boolean,
    snapMode: TimelineSnap,
    pxPerBeatDp: Float,
    beatWidthPx: Float,
    laneHeightDp: Dp,
    laneHeightPx: Float,
    sliceToolActive: Boolean,
    multiSelectMode: Boolean,
    cameraLodTier: Int,
    playheadBeat: Float = 0f,
    isPlaying: Boolean = false,
    onTapSelect: (TimelineAutomationClip, Float) -> Unit,
    onSelect: (TimelineAutomationClip) -> Unit,
    onOpenContext: (TimelineAutomationClip) -> Unit,
    onUpdateClip: (TimelineAutomationClip) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val laneIdx = clip.laneIndex.coerceIn(0, (laneCount - 1).coerceAtLeast(0))
    val clipColor = Color(clip.colorHex)
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var resizeDeltaX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val currentClip by rememberUpdatedState(clip)
    val currentSnap by rememberUpdatedState(snapMode)
    val currentBeatPx by rememberUpdatedState(beatWidthPx)
    val currentLanePx by rememberUpdatedState(laneHeightPx)
    val currentPxPerBeatDp by rememberUpdatedState(pxPerBeatDp)
    val currentSliceTool by rememberUpdatedState(sliceToolActive)

    val displayBeats = (clip.lengthBeats + resizeDeltaX / beatWidthPx.coerceAtLeast(1f)).coerceAtLeast(0.5f)
    val baseLeftDp = (clip.startBeat * pxPerBeatDp).dp
    val widthDp = max(48f, displayBeats * pxPerBeatDp).dp
    val baseTopDp = laneHeightDp * laneIdx + 2.dp
    val handleWidthDp = if (widthDp < 64.dp) 12.dp else 16.dp
    val localPlayBeat = playheadBeat - clip.startBeat
    val isPlayheadInside = isPlaying && !clip.mute && localPlayBeat >= 0f && localPlayBeat <= clip.lengthBeats
    val liveNorm = if (isPlayheadInside && clip.points.isNotEmpty()) {
        evaluateAutomationNorm(clip.points, localPlayBeat).coerceIn(0f, 1f)
    } else null

    Box(
        modifier = Modifier
            .zIndex(if (isDragging) 10f else if (isSelected) 2f else 1f)
            .offset(x = baseLeftDp, y = baseTopDp)
            .graphicsLayer {
                translationX = dragOffsetX
                translationY = dragOffsetY
            }
            .width(widthDp)
            .height(laneHeightDp - 4.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (clip.mute) Color.DarkGray else clipColor.copy(alpha = 0.22f))
            .border(
                if (isSelected || isMultiSelected || isPlayheadInside) 2.dp else 1.dp,
                if (isMultiSelected) v.accentSecondary else if (isSelected || isPlayheadInside) Color.White else if (sliceToolActive) v.accentRecord else clipColor,
                RoundedCornerShape(v.cornerRadiusDp)
            )
            .pointerInput(clip.clipId) {
                detectTapGestures(
                    onTap = { tapOffset -> onTapSelect(currentClip, tapOffset.x) },
                    onDoubleTap = { onSelect(currentClip) },
                    onLongPress = { onOpenContext(currentClip) }
                )
            }
            .pointerInput(clip.clipId) {
                detectDragGestures(
                    onDragStart = {
                        if (!currentSliceTool) {
                            isDragging = true
                            onSelect(currentClip)
                        }
                    },
                    onDragEnd = {
                        if (isDragging) {
                            val c = currentClip
                            val bPx = currentBeatPx.coerceAtLeast(1f)
                            val lPx = currentLanePx.coerceAtLeast(1f)
                            val newStart = snapBeat(c.startBeat + dragOffsetX / bPx, currentSnap, currentPxPerBeatDp)
                            val newLane = (c.laneIndex + (dragOffsetY / lPx).roundToInt()).coerceIn(0, 7)
                            dragOffsetX = 0f
                            dragOffsetY = 0f
                            isDragging = false
                            onUpdateClip(c.copy(startBeat = newStart, laneIndex = newLane))
                        }
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                        isDragging = false
                    }
                ) { change, dragAmount ->
                    if (!currentSliceTool) {
                        change.consume()
                        dragOffsetX += dragAmount.x
                        dragOffsetY += dragAmount.y
                    }
                }
            }
            .testTag("timeline_auto_clip_${clip.clipId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
                .zIndex(3f)
                .background(clipColor.copy(alpha = 0.92f))
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (clip.mute) "MUTE • ${clip.name}" else "AUTO: ${clip.name}",
                fontFamily = HelveticaFontFamily,
                color = Color.Black,
                fontSize = 8.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (liveNorm != null) {
                Text(
                    text = "${(liveNorm * 100f).toInt()}%",
                    fontFamily = HelveticaFontFamily,
                    color = Color.Black,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(end = 2.dp)
                )
            }
            Box(
                modifier = Modifier
                    .width(26.dp)
                    .fillMaxHeight()
                    .registerPopupAnchor("timeline_auto_gear_${clip.clipId}")
                    .clickable {
                        PopupAnchorRegistry.activateKey("timeline_auto_gear_${clip.clipId}")
                        onOpenContext(clip)
                    }
                    .testTag("timeline_auto_gear_${clip.clipId}"),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Automation Clip Options", tint = Color.Black, modifier = Modifier.size(12.dp))
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 21.dp, bottom = 3.dp, start = 3.dp, end = handleWidthDp)
        ) {
            val pts = if (cameraLodTier == ViewportCameraController.LOD_MACRO && !isSelected) {
                emptyList()
            } else {
                clip.points.sortedBy { it.beatOffset }
            }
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
                drawPath(fill, color = clipColor.copy(alpha = if (isPlayheadInside) 0.42f else 0.28f))
                drawPath(stroke, color = Color.White, style = Stroke(width = if (isPlayheadInside) 2.2.dp.toPx() else 1.8.dp.toPx()))
                if (isPlayheadInside && liveNorm != null) {
                    val phX = (localPlayBeat / lenB).coerceIn(0f, 1f) * w
                    val phY = (1f - liveNorm) * h
                    drawRect(
                        color = clipColor.copy(alpha = 0.24f),
                        topLeft = Offset(0f, 0f),
                        size = androidx.compose.ui.geometry.Size(phX, h)
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.90f),
                        start = Offset(phX, 0f),
                        end = Offset(phX, h),
                        strokeWidth = 1.6.dp.toPx()
                    )
                    drawCircle(
                        color = clipColor.copy(alpha = 0.55f),
                        radius = 7.dp.toPx(),
                        center = Offset(phX, phY)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5.dp.toPx(),
                        center = Offset(phX, phY)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .zIndex(2f)
                .width(handleWidthDp)
                .height((laneHeightDp - 24.dp).coerceAtLeast(18.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .pointerInput(clip.clipId) {
                    detectDragGestures(
                        onDragStart = { onSelect(currentClip) },
                        onDragEnd = {
                            val c = currentClip
                            val bPx = currentBeatPx.coerceAtLeast(1f)
                            val rawLen = c.lengthBeats + resizeDeltaX / bPx
                            val snappedLen = max(0.5f, snapBeat(rawLen, currentSnap, currentPxPerBeatDp))
                            val scale = (snappedLen / c.lengthBeats.coerceAtLeast(0.25f))
                            val rescaledPts = c.points.map {
                                it.copy(beatOffset = (it.beatOffset * scale).coerceIn(0f, snappedLen))
                            }
                            resizeDeltaX = 0f
                            onUpdateClip(c.copy(lengthBeats = snappedLen, points = rescaledPts))
                        },
                        onDragCancel = { resizeDeltaX = 0f }
                    ) { change, dragAmount ->
                        change.consume()
                        resizeDeltaX += dragAmount.x
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Text("↔", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TimelineLiveRecordingOverlay(
    beatWidthPx: Float,
    laneHeightDp: Dp,
    numLanes: Int,
    playheadBeat: Float,
    liveRecStartBeat: Float,
    liveRecordedNotes: List<CapturedPadEvent>,
    liveRecordedAutomations: List<CapturedAutomationEvent>
) {
    val v = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val recAccent = v.accentRecord
    val midiColor = v.accentPrimary
    val autoColor = v.accentSecondary
    val laneH = with(density) { laneHeightDp.toPx() }
    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(5f)
    ) {
        val startX = liveRecStartBeat.coerceAtLeast(0f) * beatWidthPx
        val curX = (max(playheadBeat, liveRecStartBeat + 0.25f) * beatWidthPx).coerceAtLeast(startX + 12f)
        val spanW = (curX - startX).coerceAtLeast(12f)

        drawRect(
            color = recAccent.copy(alpha = 0.16f),
            topLeft = Offset(startX, 2f),
            size = Size(spanW, (laneH - 4f).coerceAtLeast(16f))
        )
        drawRect(
            color = recAccent,
            topLeft = Offset(startX, 2f),
            size = Size(spanW, 3f)
        )

        if (liveRecordedNotes.isNotEmpty()) {
            val usableH = (laneH - 14f).coerceAtLeast(12f)
            liveRecordedNotes.forEach { ev ->
                val nx = ev.beatPos * beatWidthPx
                val pitchRow = (ev.padIndex + (ev.pitchOffset * 0.25f).toInt()).coerceIn(0, 15)
                val ny = 8f + (1f - pitchRow / 15f) * usableH
                val nw = (0.22f * beatWidthPx).coerceAtLeast(6f)
                val barCol = if (ev.isMidiEvent) midiColor else v.textPrimary
                drawRect(
                    color = barCol.copy(alpha = (0.55f + ev.velocity * 0.45f).coerceIn(0.55f, 1f)),
                    topLeft = Offset(nx, ny),
                    size = Size(nw, 5f)
                )
            }
        }

        if (liveRecordedAutomations.isNotEmpty()) {
            val autoLaneTop = (numLanes - 1) * laneH + 2f
            val autoLaneH = (laneH - 4f).coerceAtLeast(18f)
            drawRect(
                color = autoColor.copy(alpha = 0.14f),
                topLeft = Offset(startX, autoLaneTop),
                size = Size(spanW, autoLaneH)
            )
            val grouped = liveRecordedAutomations.groupBy {
                it.spec.targetType.ordinal * 10000 + it.spec.targetId * 100 + it.spec.targetParamId
            }
            grouped.values.forEach { evs ->
                val sorted = evs.sortedBy { it.beatPos }
                if (sorted.size >= 2) {
                    val path = Path()
                    val first = sorted.first()
                    path.moveTo(
                        first.beatPos * beatWidthPx,
                        autoLaneTop + 4f + (1f - first.valueNorm) * (autoLaneH - 8f)
                    )
                    for (i in 1 until sorted.size) {
                        val e = sorted[i]
                        path.lineTo(
                            e.beatPos * beatWidthPx,
                            autoLaneTop + 4f + (1f - e.valueNorm) * (autoLaneH - 8f)
                        )
                    }
                    drawPath(
                        path = path,
                        color = autoColor,
                        style = Stroke(width = 2.2.dp.toPx())
                    )
                } else if (sorted.size == 1) {
                    val e = sorted.first()
                    drawCircle(
                        color = autoColor,
                        radius = 4f,
                        center = Offset(
                            e.beatPos * beatWidthPx,
                            autoLaneTop + 4f + (1f - e.valueNorm) * (autoLaneH - 8f)
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineRangePopupHost(
    showRangePopup: Boolean,
    rangeStartBeat: Float?,
    rangeEndBeat: Float?,
    tracks: List<TimelineTrackConfig>,
    patternClips: List<TimelinePatternClip>,
    automationClips: List<TimelineAutomationClip>,
    projectBpm: Float,
    onClearSelection: () -> Unit,
    onClearSelectedItem: () -> Unit,
    onAddPatternClip: (TimelinePatternClip) -> Unit,
    onUpdatePatternClip: (TimelinePatternClip) -> Unit,
    onRemovePatternClip: (String) -> Unit,
    onSlicePatternDefault: (TimelinePatternClip, Float) -> Unit,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit,
    onUpdateAutomationClip: (TimelineAutomationClip) -> Unit,
    onRemoveAutomationClip: (String) -> Unit,
    onSliceAutomationDefault: (TimelineAutomationClip, Float) -> Unit,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onRemoveTrack: (Int) -> Unit,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)?,
    onConsolidatePatternClip: ((TimelinePatternClip) -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (!showRangePopup || rangeStartBeat == null || rangeEndBeat == null || rangeEndBeat - rangeStartBeat < 0.25f) return
    val rsPop = rangeStartBeat
    val rePop = rangeEndBeat
    TimelineRangeActionPopup(
        rangeStart = rsPop,
        rangeEnd = rePop,
        onDuplicate = {
            val rangeLen = rePop - rsPop
            patternClips.filter { patternOverlapsRange(it, rsPop, rePop) }.forEach { pc ->
                onAddPatternClip(pc.copy(clipId = UUID.randomUUID().toString(), startBeat = pc.startBeat + rangeLen))
            }
            automationClips.filter { automationOverlapsRange(it, rsPop, rePop) }.forEach { ac ->
                onAddAutomationClip(ac.copy(clipId = UUID.randomUUID().toString(), startBeat = ac.startBeat + rangeLen))
            }
            tracks.filter { audioOverlapsRange(it, projectBpm, rsPop, rePop) }.forEach { tr ->
                onCloneAudioTrack?.invoke(tr)
            }
            onClearSelection()
        },
        onDelete = {
            patternClips.filter { patternOverlapsRange(it, rsPop, rePop) }.forEach { onRemovePatternClip(it.clipId) }
            automationClips.filter { automationOverlapsRange(it, rsPop, rePop) }.forEach { onRemoveAutomationClip(it.clipId) }
            tracks.filter { audioOverlapsRange(it, projectBpm, rsPop, rePop) }.forEach { onRemoveTrack(it.trackIndex) }
            onClearSelectedItem()
            onClearSelection()
        },
        onClear = {
            patternClips.filter { patternOverlapsRange(it, rsPop, rePop) }.forEach { pc ->
                val end = pc.startBeat + pc.lengthBeats
                when {
                    pc.startBeat >= rsPop && end <= rePop -> onRemovePatternClip(pc.clipId)
                    pc.startBeat < rsPop && end > rePop -> onSlicePatternDefault(pc, rsPop)
                    pc.startBeat < rsPop -> onUpdatePatternClip(pc.copy(lengthBeats = (rsPop - pc.startBeat).coerceAtLeast(0.25f)))
                    else -> onUpdatePatternClip(pc.copy(startBeat = rePop, lengthBeats = (end - rePop).coerceAtLeast(0.25f)))
                }
            }
            automationClips.filter { automationOverlapsRange(it, rsPop, rePop) }.forEach { ac ->
                val end = ac.startBeat + ac.lengthBeats
                when {
                    ac.startBeat >= rsPop && end <= rePop -> onRemoveAutomationClip(ac.clipId)
                    ac.startBeat < rsPop && end > rePop -> onSliceAutomationDefault(ac, rsPop)
                    ac.startBeat < rsPop -> onUpdateAutomationClip(ac.copy(lengthBeats = (rsPop - ac.startBeat).coerceAtLeast(0.25f)))
                    else -> onUpdateAutomationClip(ac.copy(startBeat = rePop, lengthBeats = (end - rePop).coerceAtLeast(0.25f)))
                }
            }
            tracks.filter { audioOverlapsRange(it, projectBpm, rsPop, rePop) }.forEach { tr ->
                val end = tr.startBeat + effectiveAudioClipBeats(tr, projectBpm)
                if (tr.startBeat >= rsPop && end <= rePop) {
                    onRemoveTrack(tr.trackIndex)
                } else if (tr.startBeat < rsPop) {
                    val len = (rsPop - tr.startBeat).coerceAtLeast(0.25f)
                    NativeEngine.setTimelineTrackParam(tr.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, len)
                    onUpdateTrack(tr.copy(lengthBeats = len))
                } else {
                    val len = (end - rePop).coerceAtLeast(0.25f)
                    NativeEngine.setTimelineTrackParam(tr.trackIndex, NativeEngine.TIMELINE_PARAM_START_BEAT, rePop)
                    NativeEngine.setTimelineTrackParam(tr.trackIndex, NativeEngine.TIMELINE_PARAM_LENGTH_BEATS, len)
                    onUpdateTrack(tr.copy(startBeat = rePop, lengthBeats = len))
                }
            }
            onClearSelection()
        },
        onMergeConsolidate = {
            val patInRange = patternClips.firstOrNull { patternOverlapsRange(it, rsPop, rePop) }
            if (patInRange != null && onConsolidatePatternClip != null) {
                onConsolidatePatternClip(patInRange)
            }
            onClearSelection()
        },
        onDismiss = onClearSelection,
        modifier = modifier
    )
}

@Composable
private fun TimelineTrackHeadersColumn(
    projectBpm: Float,
    safeLanes: List<TimelineLaneConfig>,
    laneHeightDp: androidx.compose.ui.unit.Dp,
    selectedLaneIndex: Int?,
    vScrollState: androidx.compose.foundation.ScrollState,
    onToggleSelectLane: (Int) -> Unit,
    onRenameLane: (TimelineLaneConfig) -> Unit,
    onUpdateLane: (TimelineLaneConfig) -> Unit,
    onAddLane: (() -> Unit)?
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = Modifier
            .width(114.dp)
            .fillMaxHeight()
            .background(v.bgPanel)
            .border(1.dp, v.borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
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
                val isTrackSelected = selectedLaneIndex == lane.laneIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(laneHeightDp)
                        .background(
                            when {
                                isTrackSelected -> Color(0x66D92B3A)
                                lane.mute -> v.bgPrimary
                                else -> v.bgSurface
                            }
                        )
                        .border(
                            if (isTrackSelected) 1.5.dp else 0.5.dp,
                            if (isTrackSelected) Color(0xFFFF4D5A) else v.borderColor
                        )
                        .pointerInput(lane.laneIndex) {
                            detectTapGestures(onDoubleTap = { onToggleSelectLane(lane.laneIndex) })
                        }
                        .testTag("timeline_lane_header_${lane.laneIndex}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight()
                            .background(if (isTrackSelected) Color(0xFFFF4D5A) else laneColor)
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
                            color = when {
                                isTrackSelected -> Color(0xFFFFB3B9)
                                lane.mute -> v.textSecondary
                                else -> v.textPrimary
                            },
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .padding(horizontal = 3.dp)
                                .pointerInput(lane) {
                                    detectTapGestures(onDoubleTap = { onRenameLane(lane) })
                                }
                                .testTag("timeline_lane_name_${lane.laneIndex}")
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
            if (onAddLane != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentPrimary.copy(alpha = 0.7f), RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onAddLane() }
                        .testTag("timeline_add_lane_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "+ TRACK ${safeLanes.size + 1}",
                        fontFamily = HelveticaFontFamily,
                        color = v.accentPrimary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineInlineSelectedEditor(
    selectedItem: SelectedTimelineItem?,
    patternClips: List<TimelinePatternClip>,
    automationClips: List<TimelineAutomationClip>,
    patternBank: List<PatternSlotConfig>,
    onUpdatePatternClip: (TimelinePatternClip) -> Unit,
    onRemovePatternClip: (String) -> Unit,
    onEditPatternInSequencer: (Int) -> Unit,
    onMakePatternClipUnique: ((TimelinePatternClip) -> Unit)?,
    onRenamePatternClip: (TimelinePatternClip) -> Unit,
    onUpdateAutomationClip: (TimelineAutomationClip) -> Unit,
    onRemoveAutomationClip: (String) -> Unit,
    onClearSelection: () -> Unit
) {
    when (val sel = selectedItem) {
        is SelectedTimelineItem.AudioClip -> Unit
        is SelectedTimelineItem.PatternClip -> {
            val clip = patternClips.firstOrNull { it.clipId == sel.clipId }
            if (clip != null) {
                TimelineMiniPatternEditor(
                    clip = clip,
                    patternBank = patternBank,
                    onUpdateClip = onUpdatePatternClip,
                    onDeleteClip = { id ->
                        onClearSelection()
                        onRemovePatternClip(id)
                    },
                    onEditPatternInSequencer = onEditPatternInSequencer,
                    onMakeUnique = onMakePatternClipUnique?.let { fn -> { fn(clip) } },
                    onRenameClip = { onRenamePatternClip(clip) },
                    onCloseEditor = onClearSelection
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
                        onClearSelection()
                        onRemoveAutomationClip(id)
                    },
                    onCloseEditor = onClearSelection
                )
            }
        }
        null -> Unit
    }
}

@Composable
private fun TimelinePickerDragHost(
    pickerExpanded: Boolean,
    pickerTab: Int,
    onSetExpanded: (Boolean) -> Unit,
    onSetTab: (Int) -> Unit,
    playheadBeat: Float,
    snapMode: TimelineSnap,
    pxPerBeatDp: Float,
    selectedLaneIndex: Int?,
    safeLanes: List<TimelineLaneConfig>,
    patternBank: List<PatternSlotConfig>,
    tracks: List<TimelineTrackConfig>,
    mixerChannels: List<MixerChannelConfig>,
    gridRootRect: androidx.compose.ui.geometry.Rect,
    hScrollValue: Int,
    vScrollValue: Int,
    beatWidthPx: Float,
    laneHeightPx: Float,
    pickerDragPayload: TimelinePickerDragPayload?,
    pickerDragRootPos: Offset,
    onSetDragPayload: (TimelinePickerDragPayload?) -> Unit,
    onSetDragRootPos: (Offset) -> Unit,
    onAddPatternClip: (TimelinePatternClip) -> Unit,
    onRequestAddAudio: () -> Unit,
    onRequestAddAudioAt: ((Float, Int) -> Unit)?,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)?,
    onUpdateTrack: (TimelineTrackConfig) -> Unit,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit,
    onHaptic: () -> Unit
) {
    TimelineBottomPickerPanelEx(
        pickerExpanded = pickerExpanded,
        pickerTab = pickerTab,
        onToggleExpanded = { onSetExpanded(!pickerExpanded) },
        onSelectTab = { idx ->
            if (pickerExpanded && pickerTab == idx) {
                onSetExpanded(false)
            } else {
                onSetTab(idx)
                onSetExpanded(true)
            }
        },
        placeBeat = snapBeat(playheadBeat, snapMode, pxPerBeatDp),
        targetLane = (selectedLaneIndex ?: 0).coerceIn(0, safeLanes.lastIndex),
        patternBank = patternBank,
        tracks = tracks,
        mixerChannels = mixerChannels,
        onAddPatternClip = onAddPatternClip,
        onRequestAddAudio = onRequestAddAudio,
        onRequestAddAudioAt = onRequestAddAudioAt,
        onCloneAudioTrack = onCloneAudioTrack,
        onAddAutomationClip = onAddAutomationClip,
        onDragStart = { payload, rootPos ->
            onHaptic()
            onSetDragPayload(payload)
            onSetDragRootPos(rootPos)
        },
        onDragMove = onSetDragRootPos,
        onDragEnd = {
            val payload = pickerDragPayload
            val pos = pickerDragRootPos
            onSetDragPayload(null)
            if (payload != null && gridRootRect.contains(pos)) {
                val localX = (pos.x - gridRootRect.left) + hScrollValue.toFloat()
                val localY = (pos.y - gridRootRect.top) + vScrollValue.toFloat()
                val dropBeat = snapBeat((localX / beatWidthPx.coerceAtLeast(1f)).coerceAtLeast(0f), snapMode, pxPerBeatDp)
                val dropLane = (localY / laneHeightPx.coerceAtLeast(1f)).toInt().coerceIn(0, safeLanes.lastIndex)
                when (payload) {
                    is TimelinePickerDragPayload.Pattern -> onAddPatternClip(
                        TimelinePatternClip(
                            clipId = UUID.randomUUID().toString(),
                            patternIndex = payload.slot.index,
                            customName = "PAT ${payload.slot.index + 1}",
                            laneIndex = dropLane,
                            startBeat = dropBeat,
                            lengthBeats = (payload.slot.lengthSteps / 4f).coerceAtLeast(1f)
                        )
                    )
                    is TimelinePickerDragPayload.AudioClone -> {
                        onUpdateTrack(payload.track.copy(startBeat = dropBeat, laneIndex = dropLane))
                    }
                    is TimelinePickerDragPayload.AutoPreset -> onAddAutomationClip(
                        payload.preset.toAutomationClip(startBeat = dropBeat, laneIndex = dropLane)
                    )
                }
            }
        },
        onDragCancel = { onSetDragPayload(null) }
    )
}


