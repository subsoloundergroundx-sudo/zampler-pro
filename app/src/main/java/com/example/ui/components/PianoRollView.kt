package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.example.NativeEngine
import com.example.PadUiModel
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.LocalPadForgeVisuals
import androidx.compose.ui.draw.clipToBounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.core.PerformanceScheduler
import com.example.core.ViewportCameraController
import kotlin.math.abs
import kotlin.math.roundToInt

private val PianoRollSurfaceDark = Color(0xFF1E1C1E)
private val PianoRollGridBg = Color(0xFF2B282A)
private val PianoRollTrackEven = Color(0xFF2F2B2D)
private val PianoRollTrackOdd = Color(0xFF292628)
private val PianoRollNoteFill = Color(0xFFAD2E58)
private val PianoRollNoteBright = Color(0xFFD63B6C)

data class GhostNoteDrawSpec(
    val row: Int,
    val startStep: Float,
    val durationSteps: Float,
    val isPrimaryRef: Boolean
)

/**
 * Resolves persistent FL Studio-style ghost notes for the Piano Roll / Sequencer canvas.
 * - Always keeps notes from other non-empty patterns (especially [lockedRefPatternIndex])
 *   locked in the background even as new notes are added or edited in [currentPatternIndex].
 * - In melodic mode, also includes notes from other pads in the same pattern so chord/melody
 *   guides stay visible like FL Studio ghost channels.
 */
fun resolveGhostNoteSpecs(
    patternBank: List<PatternSlotConfig>,
    currentPatternIndex: Int,
    lockedRefPatternIndex: Int?,
    isMelodicMode: Boolean,
    activeEditPad: Int,
    pitchToRowMap: Map<Int, Int>,
    rowCount: Int
): List<GhostNoteDrawSpec> {
    if (patternBank.isEmpty() || rowCount <= 0) return emptyList()
    val out = ArrayList<GhostNoteDrawSpec>(32)
    patternBank.forEachIndexed { slotIdx, slot ->
        if (slot.notes.isEmpty()) return@forEachIndexed
        val isSamePattern = slotIdx == currentPatternIndex
        val isPrimary = !isSamePattern && (lockedRefPatternIndex == slotIdx)
        slot.notes.forEach { gn ->
            if (isSamePattern) {
                if (!isMelodicMode || gn.padIndex == activeEditPad) return@forEach
            }
            val row = if (isMelodicMode) {
                pitchToRowMap[gn.pitchOffset] ?: return@forEach
            } else {
                gn.padIndex
            }
            if (row in 0 until rowCount) {
                out.add(
                    GhostNoteDrawSpec(
                        row = row,
                        startStep = (gn.tick * 0.5f + gn.shift).coerceAtLeast(0f),
                        durationSteps = (gn.durationTicks * 0.5f).coerceAtLeast(0.4f),
                        isPrimaryRef = isPrimary || isSamePattern
                    )
                )
            }
        }
    }
    return out
}

@Composable
fun PianoRollDialog(
    patternSlot: PatternSlotConfig,
    pads: Map<Int, PadUiModel>,
    isPlaying: Boolean,
    isRecording: Boolean,
    playheadStepFloat: Float,
    canUndo: Boolean,
    canRedo: Boolean,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onChangeLength: (Int) -> Unit,
    onCommitNotes: (List<SequenceNote>) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClose: () -> Unit,
    patternBank: List<PatternSlotConfig> = emptyList(),
    onSelectPattern: ((Int) -> Unit)? = null,
    onDuplicatePattern: ((srcIdx: Int, dstIdx: Int) -> Unit)? = null,
    onStopAll: () -> Unit = { NativeEngine.stopAll() }
) {
    BackHandler { onClose() }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val horizontalScroll = rememberScrollState()
    val verticalScroll = rememberScrollState()

    var snapGrid by remember { mutableStateOf(SnapGrid.LINE) }
    var showSnapMenu by remember { mutableStateOf(false) }
    var showLengthMenu by remember { mutableStateOf(false) }
    var isPencilMode by remember { mutableStateOf(true) }
    var isSlideMode by remember { mutableStateOf(false) }
    var showVelocityLane by remember { mutableStateOf(false) }
    var showSelectionMenu by remember { mutableStateOf(false) }
    var trackShiftPopupPad by remember { mutableStateOf<Int?>(null) }
    var trackShiftPopupPitch by remember { mutableStateOf<Int?>(null) }
    var draggingPatChipIdx by remember { mutableStateOf<Int?>(null) }
    var hoveredPatChipIdx by remember { mutableStateOf<Int?>(null) }
    var patDragAccumX by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    var showExtraContextActions by remember { mutableStateOf(false) }
    val visuals = LocalPadForgeVisuals.current
    val isLogicTheme = visuals.style == AppThemeStyle.LOGIC_PRO
    val prSurfaceBg = if (visuals.style == AppThemeStyle.RETRO_KOALA) PianoRollSurfaceDark else visuals.bgPrimary
    val prTrackEven = if (visuals.style == AppThemeStyle.RETRO_KOALA) PianoRollTrackEven else visuals.bgPanel
    val prTrackOdd = if (visuals.style == AppThemeStyle.RETRO_KOALA) PianoRollTrackOdd else visuals.bgPrimary
    val prNoteBase = when (visuals.style) {
        AppThemeStyle.LOGIC_PRO -> Color(0xFF2EC46E)
        AppThemeStyle.RETRO_KOALA -> PianoRollNoteFill
        else -> visuals.accentPrimary
    }
    val prNoteSelected = when (visuals.style) {
        AppThemeStyle.LOGIC_PRO -> Color(0xFF56E38D)
        AppThemeStyle.RETRO_KOALA -> PianoRollNoteBright
        else -> visuals.accentSecondary
    }
    val prAccent = if (visuals.style == AppThemeStyle.RETRO_KOALA) visuals.accentPrimary else visuals.accentPrimary
    val prGhostFill = if (isLogicTheme) Color(0xFF9FB4CC) else visuals.textSecondary.copy(alpha = 0.72f)

    var showGhostNotes by remember { mutableStateOf(true) }
    var ghostRefPatternIndex by remember {
        mutableStateOf<Int?>(
            patternBank.indexOfFirst { it.index != patternSlot.index && it.notes.isNotEmpty() }.takeIf { it >= 0 }
        )
    }
    // Selected note key(s): NoteKey(padIndex, tick, pitchOffset) + Clipboard + Arpeggiator
    var selectedNoteKeys by remember { mutableStateOf<Set<NoteKey>>(emptySet()) }
    var lastObservedPatternIndex by remember { mutableIntStateOf(patternSlot.index) }
    LaunchedEffect(patternSlot.index) {
        if (patternSlot.index != lastObservedPatternIndex) {
            val prevIdx = lastObservedPatternIndex
            val prevHasNotes = patternBank.getOrNull(prevIdx)?.notes?.isNotEmpty() == true
            if (prevHasNotes) {
                ghostRefPatternIndex = prevIdx
            } else if (ghostRefPatternIndex == patternSlot.index) {
                ghostRefPatternIndex = patternBank.indexOfFirst { it.index != patternSlot.index && it.notes.isNotEmpty() }.takeIf { it >= 0 }
            }
            // Reset selection & floating menu when opening/switching a pattern
            selectedNoteKeys = emptySet()
            showSelectionMenu = false
            lastObservedPatternIndex = patternSlot.index
        }
    }
    var zoomX by remember { mutableFloatStateOf(1.0f) }
    var zoomY by remember { mutableFloatStateOf(1.0f) }
    // Timeline-style GPU-only pinch preview: ZERO relayout/recompose during active 2-finger pinch!
    val cameraController = remember {
        ViewportCameraController(
            initialZoomX = 1.0f,
            initialZoomY = 1.0f,
            minZoomX = 0.45f,
            maxZoomX = 3.0f,
            minZoomY = 0.65f,
            maxZoomY = 2.0f
        )
    }
    var pinchPreviewScaleX by remember { mutableFloatStateOf(1f) }
    var pinchPreviewScaleY by remember { mutableFloatStateOf(1f) }
    var pinchPreviewPivotX by remember { mutableFloatStateOf(0.5f) }
    var pinchPreviewPivotY by remember { mutableFloatStateOf(0.5f) }
    var gridViewportPx by remember { mutableStateOf(IntSize.Zero) }

    // Dual Mode: false = 16-Pad Pattern Sequencer (A1..A16); true = Melodic Piano Roll with Scales
    var isMelodicMode by remember { mutableStateOf(false) }
    var selectedScale by remember { mutableStateOf(MusicalScale.PENTATONIC_MINOR) }
    var rootSemitone by remember { mutableIntStateOf(0) } // 0 = C
    var showScaleMenu by remember { mutableStateOf(false) }
    var showRootMenu by remember { mutableStateOf(false) }
    var showPadSelectMenu by remember { mutableStateOf(false) }

    var activeEditPad by remember { mutableIntStateOf(0) }
    var clipboardNotes by remember { mutableStateOf<List<SequenceNote>>(emptyList()) }
    var showArpPanel by remember { mutableStateOf(false) }
    var arpConfig by remember { mutableStateOf(ArpConfig()) }
    var isArpPreviewPlaying by remember { mutableStateOf(false) }

    // [1] Marquee Selection Rectangle state
    var marqueeStart by remember { mutableStateOf<Offset?>(null) }
    var marqueeEnd by remember { mutableStateOf<Offset?>(null) }

    // Live Drag-Move Preview state
    var dragMovingKeys by remember { mutableStateOf<Set<NoteKey>>(emptySet()) }
    var dragPreviewDeltaSteps by remember { mutableFloatStateOf(0f) }
    var dragPreviewDeltaRows by remember { mutableIntStateOf(0) }

    // Live Right-Edge Note Resize (Stretch) state
    var resizeTargetKey by remember { mutableStateOf<NoteKey?>(null) }
    var resizePreviewDeltaTicks by remember { mutableIntStateOf(0) }

    val notes = patternSlot.notes
    val lengthSteps = patternSlot.lengthSteps.coerceIn(4, PatternBankUtils.MAX_STEPS)
    val smoothPlayheadStepState = rememberSmoothPlayheadStep(
        isPlaying = isPlaying,
        fallbackStep = playheadStepFloat,
        lengthSteps = lengthSteps
    )
    val scaleRows = remember(selectedScale, rootSemitone) {
        PatternBankUtils.buildScaleRows(selectedScale, rootSemitone)
    }
    val pitchToRowMap = remember(scaleRows) {
        val map = HashMap<Int, Int>(scaleRows.size * 2)
        scaleRows.forEachIndexed { idx, row -> map[row.pitchOffset] = idx }
        map
    }
    val rowCountForGhost = if (isMelodicMode) scaleRows.size.coerceAtLeast(1) else PatternBankUtils.NUM_PADS
    val ghostSpecs = remember(
        showGhostNotes,
        patternBank,
        patternSlot.index,
        ghostRefPatternIndex,
        isMelodicMode,
        activeEditPad,
        pitchToRowMap,
        rowCountForGhost
    ) {
        if (!showGhostNotes) emptyList()
        else resolveGhostNoteSpecs(
            patternBank = patternBank,
            currentPatternIndex = patternSlot.index,
            lockedRefPatternIndex = ghostRefPatternIndex,
            isMelodicMode = isMelodicMode,
            activeEditPad = activeEditPad,
            pitchToRowMap = pitchToRowMap,
            rowCount = rowCountForGhost
        )
    }

    val visibleNotes = remember(notes, isMelodicMode, activeEditPad) {
        if (isMelodicMode) notes.filter { it.padIndex == activeEditPad } else notes
    }
    val selectedNotes = remember(notes, selectedNoteKeys) {
        notes.filter { it.noteKey() in selectedNoteKeys }
    }
    val primarySelectedNote = selectedNotes.firstOrNull()
    val batchTargets = remember(selectedNoteKeys, primarySelectedNote) {
        PatternBankUtils.resolveBatchTargets(selectedNoteKeys, primarySelectedNote?.noteKey())
    }

    // Live Arpeggiator Preview loop
    LaunchedEffect(isArpPreviewPlaying, showArpPanel, arpConfig, notes, selectedNoteKeys, lengthSteps) {
        if (!isArpPreviewPlaying || !showArpPanel) return@LaunchedEffect
        val targets = if (arpConfig.scope == ArpScope.SELECTED && selectedNoteKeys.isNotEmpty()) {
            notes.filter { it.noteKey() in selectedNoteKeys }
        } else notes
        val previewNotes = PatternBankUtils.generateArpSequence(targets, arpConfig, lengthSteps)
        if (previewNotes.isEmpty()) {
            isArpPreviewPlaying = false
            return@LaunchedEffect
        }
        val bpm = NativeEngine.getBpm().coerceIn(40f, 240f)
        val tickMs = ((60000f / bpm) / 8f).toLong().coerceIn(25L, 400L)
        while (isActive && isArpPreviewPlaying && showArpPanel) {
            var lastTick = 0
            for (n in previewNotes) {
                if (!isActive || !isArpPreviewPlaying) break
                val deltaTicks = (n.tick - lastTick).coerceAtLeast(0)
                if (deltaTicks > 0) delay(deltaTicks * tickMs)
                lastTick = n.tick
                if (pads[n.padIndex]?.isLoaded == true) {
                    NativeEngine.triggerPad(n.padIndex, n.velocity, n.pitchOffset.toFloat())
                }
            }
            delay(tickMs * 2L)
        }
    }

    // Updated states for pointerInput without cancelling ongoing gestures
    val currentNotes by rememberUpdatedState(notes)
    val currentVisibleNotes by rememberUpdatedState(visibleNotes)
    val currentSelectedKeys by rememberUpdatedState(selectedNoteKeys)
    val currentSnapGrid by rememberUpdatedState(snapGrid)
    val currentPencilMode by rememberUpdatedState(isPencilMode)
    val currentIsMelodic by rememberUpdatedState(isMelodicMode)
    val currentActivePad by rememberUpdatedState(activeEditPad)
    val currentScaleRows by rememberUpdatedState(scaleRows)
    val currentLengthSteps by rememberUpdatedState(lengthSteps)
    val currentPads by rememberUpdatedState(pads)
    val currentZoomX by rememberUpdatedState(zoomX)

    // Grid metrics (48dp baseline tracks ensure >= 48dp touch targets)
    val stepWidthDp = (34f * zoomX).dp
    val trackHeightDp = (48f * zoomY).dp
    val leftLabelWidthDp = if (isMelodicMode) 56.dp else 52.dp
    val totalGridWidthDp = stepWidthDp * lengthSteps
    val rowCount = if (isMelodicMode) scaleRows.size.coerceAtLeast(1) else PatternBankUtils.NUM_PADS

    Surface(
        color = prSurfaceBg,
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("piano_roll_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // 0. MIDI Pattern Switcher Bar (Tap to switch, Long-press + drag to duplicate onto another slot)
            if (patternBank.isNotEmpty() && onSelectPattern != null) {
                val patChipCount = patternBank.size.coerceAtMost(16)
                val chipStepPx = with(density) { 56.dp.toPx() }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("pr_pattern_bar"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    patternBank.take(patChipCount).forEachIndexed { slotIdx, slot ->
                        val isCurrent = slotIdx == patternSlot.index
                        val isGhostRef = showGhostNotes && ghostRefPatternIndex == slotIdx && !isCurrent
                        val hasNotes = slot.notes.isNotEmpty()
                        val isDraggingThis = draggingPatChipIdx == slotIdx
                        val isDropHover = draggingPatChipIdx != null && hoveredPatChipIdx == slotIdx && !isDraggingThis
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 52.dp, minHeight = 36.dp)
                                .graphicsLayer {
                                    alpha = if (isDraggingThis) 0.55f else 1f
                                    scaleX = if (isDropHover) 1.08f else 1f
                                    scaleY = if (isDropHover) 1.08f else 1f
                                }
                                .clip(RoundedCornerShape(if (isLogicTheme) 3.dp else 5.dp))
                                .background(
                                    when {
                                        isDropHover -> visuals.statusWarning
                                        isCurrent -> prAccent
                                        isGhostRef -> prGhostFill.copy(alpha = 0.24f)
                                        hasNotes -> if (isLogicTheme) Color(0xFF333942) else visuals.bgSurface
                                        else -> if (isLogicTheme) Color(0xFF2B2E33) else visuals.bgPanelDeep
                                    }
                                )
                                .border(
                                    if (isDropHover || isCurrent) 1.5.dp else 1.dp,
                                    when {
                                        isDropHover -> Color.White
                                        isCurrent -> Color.White
                                        isGhostRef -> Color.White.copy(alpha = 0.65f)
                                        hasNotes -> prAccent.copy(alpha = 0.55f)
                                        else -> Color.White.copy(alpha = 0.16f)
                                    },
                                    RoundedCornerShape(if (isLogicTheme) 3.dp else 5.dp)
                                )
                                .pointerInput(slotIdx, patChipCount, onDuplicatePattern) {
                                    val slopPx = viewConfiguration.touchSlop
                                    val lpMs = viewConfiguration.longPressTimeoutMillis
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        var dragging = false
                                        var accumX = 0f
                                        var lastX = down.position.x
                                        while (true) {
                                            val evt = awaitPointerEvent()
                                            val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!ch.pressed) {
                                                if (dragging) {
                                                    val dst = hoveredPatChipIdx
                                                    if (dst != null && dst != slotIdx) {
                                                        onDuplicatePattern?.invoke(slotIdx, dst)
                                                    }
                                                    draggingPatChipIdx = null
                                                    hoveredPatChipIdx = null
                                                    patDragAccumX = 0f
                                                } else if (abs(ch.position.x - down.position.x) < slopPx * 1.5f) {
                                                    onSelectPattern(slotIdx)
                                                }
                                                break
                                            }
                                            val elapsed = ch.uptimeMillis - down.uptimeMillis
                                            accumX += (ch.position.x - lastX)
                                            lastX = ch.position.x
                                            if (!dragging && onDuplicatePattern != null && elapsed >= lpMs) {
                                                dragging = true
                                                draggingPatChipIdx = slotIdx
                                                hoveredPatChipIdx = slotIdx
                                                patDragAccumX = 0f
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            if (dragging) {
                                                ch.consume()
                                                patDragAccumX = accumX
                                                val deltaSlots = (accumX / chipStepPx).roundToInt()
                                                hoveredPatChipIdx = (slotIdx + deltaSlots).coerceIn(0, patChipCount - 1)
                                            }
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("pr_pat_chip_$slotIdx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "PAT ${slotIdx + 1}",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (isCurrent || isDropHover) Color.Black else if (hasNotes || isGhostRef) Color.White else visuals.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 1. KOALA PIANO ROLL TOP BAR: [▶] [●] [1 BAR ▼] [🎹] [GHOST] [SEL ALL] | [✕]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clipToBounds()
                        .horizontalScroll(rememberScrollState())
                        .padding(end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Play + Rec paired pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.bgPanelDeep)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .background(if (isPlaying) visuals.accentPrimary else Color.Transparent)
                                .clickable { onTogglePlay() }
                                .testTag("pr_btn_play"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause Pattern" else "Play Pattern",
                                tint = if (isPlaying) Color.Black else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(48.dp)
                                .background(Color.White.copy(alpha = 0.2f))
                        )
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .background(Color.Transparent)
                                .clickable { onStopAll() }
                                .testTag("pr_btn_stop_all"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Stop,
                                contentDescription = "Stop All Audio",
                                tint = visuals.accentRecord,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(48.dp)
                                .background(Color.White.copy(alpha = 0.2f))
                        )
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .background(if (isRecording) visuals.accentSecondary.copy(alpha = 0.28f) else Color.Transparent)
                                .clickable { onToggleRecord() }
                                .testTag("pr_btn_record"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(if (isRecording) visuals.accentRecord else visuals.accentSecondary)
                            )
                        }
                    }

                    // Length selector dropdown: [ 1 BAR ▼ ]
                    Box {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 78.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(visuals.bgPanelDeep)
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                                .clickable { showLengthMenu = true }
                                .padding(horizontal = 8.dp)
                                .testTag("pr_btn_length"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = PatternBankUtils.barLabelForLength(lengthSteps),
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = visuals.accentPrimary,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Pattern Length",
                                    tint = visuals.accentPrimary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showLengthMenu,
                            onDismissRequest = { showLengthMenu = false },
                            modifier = Modifier.background(visuals.bgPopup)
                        ) {
                            PatternBankUtils.PATTERN_LENGTH_OPTIONS.forEach { (len, label) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = label,
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            color = if (len == lengthSteps) visuals.accentPrimary else visuals.textPrimary
                                        )
                                    },
                                    onClick = {
                                        showLengthMenu = false
                                        onChangeLength(len)
                                    }
                                )
                            }
                        }
                    }

                    // Toggle between 16-Pad Sequencer and Melodic Piano Roll with Scales
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isMelodicMode) visuals.accentPrimary.copy(alpha = 0.22f) else visuals.bgPanelDeep)
                            .border(
                                1.dp,
                                if (isMelodicMode) visuals.accentPrimary else Color.White.copy(alpha = 0.35f),
                                RoundedCornerShape(6.dp)
                            )
                            .clickable {
                                isMelodicMode = !isMelodicMode
                                marqueeStart = null
                                marqueeEnd = null
                            }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_keyboard_mode"),
                        contentAlignment = Alignment.Center
                    ) {
                        MiniKeyboardGlyph(modifier = Modifier.size(width = 40.dp, height = 22.dp))
                    }

                    // Ghost Notes toggle (shows notes from other MIDI patterns faintly behind active pattern)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showGhostNotes) Color.White.copy(alpha = 0.16f) else visuals.bgPanelDeep)
                            .border(
                                1.dp,
                                if (showGhostNotes) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.28f),
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { showGhostNotes = !showGhostNotes }
                            .padding(horizontal = 8.dp)
                            .testTag("pr_btn_ghost_notes"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (showGhostNotes && ghostRefPatternIndex != null) "GHOST P${ghostRefPatternIndex!! + 1}" else "GHOST",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = if (showGhostNotes) Color.White else visuals.textSecondary,
                            maxLines = 1
                        )
                    }

                    // [2] SEL ALL: selects all notes in pattern
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 60.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.bgPanelDeep)
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                            .clickable {
                                val allKeys = notes.map { it.noteKey() }.toSet()
                                selectedNoteKeys = allKeys
                                showSelectionMenu = allKeys.size > 1
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("pr_btn_sel_all"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SEL ALL",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = visuals.accentPrimary,
                            maxLines = 1
                        )
                    }

                    // Explicit floating menu toggle (never auto-pops on single tap!)
                    if (selectedNoteKeys.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (showSelectionMenu) visuals.accentPrimary else visuals.bgPanelDeep)
                                .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                                .clickable { showSelectionMenu = !showSelectionMenu }
                                .padding(horizontal = 8.dp)
                                .testTag("pr_btn_sel_menu"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "EDIT",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (showSelectionMenu) Color.Black else visuals.accentPrimary,
                                maxLines = 1
                            )
                        }
                    }

                    // ARP trigger button in top bar
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showArpPanel) visuals.accentPrimary.copy(alpha = 0.22f) else visuals.bgPanelDeep)
                            .border(1.dp, if (showArpPanel) visuals.accentPrimary else visuals.statusWarning.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                            .clickable {
                                if (selectedNoteKeys.isNotEmpty() && arpConfig.scope != ArpScope.SELECTED) {
                                    arpConfig = arpConfig.copy(scope = ArpScope.SELECTED)
                                }
                                showArpPanel = !showArpPanel
                            }
                            .padding(horizontal = 8.dp)
                            .testTag("pr_btn_arp"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "ARP",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = visuals.statusWarning,
                            maxLines = 1
                        )
                    }

                    // Paste Clipboard button (when clipboard is populated)
                    if (clipboardNotes.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(visuals.accentPrimary.copy(alpha = 0.2f))
                                .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                                .clickable {
                                    val minTick = clipboardNotes.minOfOrNull { it.tick } ?: 0
                                    val maxEnd = (notes.maxOfOrNull { it.tick + it.durationTicks } ?: 0)
                                    val pasted = clipboardNotes.map { n ->
                                        val nextTick = (maxEnd + (n.tick - minTick)).coerceIn(0, lengthSteps * 2 - 1)
                                        n.copy(tick = nextTick)
                                    }
                                    onCommitNotes(PatternBankUtils.mergeDeduplicated(notes, pasted))
                                    selectedNoteKeys = pasted.map { it.noteKey() }.toSet()
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("pr_btn_paste"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = visuals.accentPrimary, modifier = Modifier.size(14.dp))
                                Text("PASTE", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = visuals.accentPrimary)
                            }
                        }
                    }

                    // X / Y Zoom quick buttons
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.bgPanelDeep)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .clickable { zoomX = if (zoomX >= 2.0f) 0.75f else (zoomX + 0.35f) }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_zoom_x"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ZX ${"%.1f".format(zoomX)}", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.White)
                    }
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.bgPanelDeep)
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .clickable { zoomY = if (zoomY >= 1.6f) 0.9f else (zoomY + 0.25f) }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_zoom_y"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ZY ${"%.1f".format(zoomY)}", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.White)
                    }
                }

                // Crisp vertical divider so scrolling buttons never visually collide with [X]
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(28.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
                // Close [X] button (>= 48dp)
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(if (isLogicTheme) 3.dp else 6.dp))
                        .background(if (isLogicTheme) Color(0xFF33363C) else Color.Transparent)
                        .clickable { onClose() }
                        .testTag("pr_btn_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Piano Roll",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // 1b. MELODIC MODE SCALE & PAD BAR (when [🎹] active)
            if (isMelodicMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(visuals.bgPopup)
                        .border(1.dp, visuals.accentPrimary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp)
                        .testTag("pr_melodic_bar"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Pad Selector across all 4 PlayStation banks (□01..△16)
                    var melodicBankFilter by remember(activeEditPad) {
                        mutableIntStateOf((activeEditPad / 16).coerceIn(0, 3))
                    }
                    Box {
                        val activePadObj = pads[activeEditPad]
                        val padTagText = "PAD: ${padSymbolLabel(activeEditPad)}" +
                            if (activePadObj?.isLoaded == true) " (${activePadObj.name.take(6)})" else ""
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 76.dp, minHeight = 48.dp)
                                .clickable { showPadSelectMenu = true }
                                .padding(horizontal = 4.dp)
                                .testTag("pr_btn_melodic_pad"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(visuals.bgPrimary)
                                    .border(1.dp, visuals.accentPrimary, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = padTagText,
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = visuals.accentPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showPadSelectMenu,
                            onDismissRequest = { showPadSelectMenu = false },
                            modifier = Modifier.background(visuals.bgPopup)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                for (bank in 0 until 4) {
                                    val isSel = melodicBankFilter == bank
                                    val accent = padBankColor(bank)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(if (isSel) accent.copy(alpha = 0.25f) else visuals.bgPrimary)
                                            .border(1.dp, if (isSel) accent else visuals.borderColor, RoundedCornerShape(4.dp))
                                            .clickable { melodicBankFilter = bank },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        PlayStationGlyph(bank = bank, tint = accent, glyphSize = 13.dp)
                                    }
                                }
                            }
                            val bankOffset = melodicBankFilter * 16
                            for (localIdx in 0 until 16) {
                                val pIdx = bankOffset + localIdx
                                val pModel = pads[pIdx]
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "${padSymbolLabel(pIdx)} ${if (pModel?.isLoaded == true) pModel.name else "EMPTY"}",
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (pIdx == activeEditPad) visuals.accentPrimary else visuals.textPrimary
                                        )
                                    },
                                    onClick = {
                                        activeEditPad = pIdx
                                        showPadSelectMenu = false
                                        if (pModel?.isLoaded == true) {
                                            NativeEngine.triggerPad(pIdx, NativeEngine.getFixedVelocity(), 0f)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Scale Selector (Pentatonic, Major, Minor, Dorian, Blues, Chromatic)
                    Box(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minWidth = 80.dp, minHeight = 48.dp)
                                .clickable { showScaleMenu = true }
                                .testTag("pr_btn_scale"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(visuals.bgPrimary)
                                    .border(1.dp, visuals.statusWarning.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "ESC: ${selectedScale.label}",
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = visuals.statusWarning,
                                    maxLines = 1
                                )
                            }
                        }
                        if (showScaleMenu) {
                            AnchoredMiniPopup(
                                title = "WORLD SCALES (${MusicalScale.entries.size})",
                                subtitle = "Tap scale to lock Piano Roll rows",
                                accentColor = visuals.statusWarning,
                                testTag = "pr_scale_grid_popup",
                                minWidthDp = 268,
                                maxWidthDp = 328,
                                onDismiss = { showScaleMenu = false }
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(260.dp)
                                        .verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    MusicalScale.entries.chunked(3).forEach { rowScales ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            rowScales.forEach { scale ->
                                                val sel = scale == selectedScale
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(if (sel) visuals.accentPrimary else visuals.bgPrimary)
                                                        .border(1.dp, if (sel) Color.White else visuals.borderColor, RoundedCornerShape(5.dp))
                                                        .clickable {
                                                            selectedScale = scale
                                                            showScaleMenu = false
                                                        }
                                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                                        .testTag("pr_scale_opt_${scale.name.lowercase()}"),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                        Text(
                                                            text = scale.label,
                                                            fontFamily = HelveticaFontFamily,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 8.5.sp,
                                                            color = if (sel) Color.Black else visuals.textPrimary,
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = scale.region,
                                                            fontFamily = HelveticaFontFamily,
                                                            fontSize = 6.5.sp,
                                                            color = if (sel) Color.Black.copy(alpha = 0.7f) else visuals.statusWarning.copy(alpha = 0.75f),
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }
                                            repeat(3 - rowScales.size) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Root Note Selector (C..B)
                    Box {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                .clickable { showRootMenu = true }
                                .testTag("pr_btn_root"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(visuals.bgPrimary)
                                    .border(1.dp, visuals.accentSecondary, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "TOM: ${PatternBankUtils.ROOT_NOTE_NAMES[rootSemitone]}",
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = visuals.accentSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showRootMenu,
                            onDismissRequest = { showRootMenu = false },
                            modifier = Modifier.background(visuals.bgPopup)
                        ) {
                            PatternBankUtils.ROOT_NOTE_NAMES.forEachIndexed { idx, name ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = name,
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (idx == rootSemitone) visuals.accentPrimary else visuals.textPrimary
                                        )
                                    },
                                    onClick = {
                                        rootSemitone = idx
                                        showRootMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // 2. MINI OVERVIEW SCRUB BAR
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(visuals.bgPanelDeep)
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                    .testTag("pr_overview_scrub")
            ) {
                val barW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val gridTotalPx = with(density) { totalGridWidthDp.toPx() }
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(gridTotalPx, barW) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val ratio = (down.position.x / barW).coerceIn(0f, 1f)
                                val targetPx = (ratio * horizontalScroll.maxValue).roundToInt()
                                coroutineScope.launch {
                                    horizontalScroll.animateScrollTo(targetPx)
                                }
                            }
                        }
                ) {
                    val maxTicks = (lengthSteps * 2).toFloat()
                    visibleNotes.forEach { n ->
                        val nx = (n.tick / maxTicks) * size.width
                        val nw = ((n.durationTicks / maxTicks) * size.width).coerceAtLeast(3.dp.toPx())
                        val ny = if (isMelodicMode) {
                            val norm = ((24 - n.pitchOffset).coerceIn(0, 36)) / 36f
                            norm * size.height
                        } else {
                            (n.padIndex / PatternBankUtils.NUM_PADS.toFloat()) * size.height
                        }
                        val nh = (size.height / 24f).coerceAtLeast(2.dp.toPx())
                        drawRect(
                            color = PianoRollNoteBright,
                            topLeft = Offset(nx, ny),
                            size = Size(nw, nh)
                        )
                    }

                    val viewFraction = if (horizontalScroll.maxValue > 0 && gridTotalPx > 0f) {
                        ((gridTotalPx - horizontalScroll.maxValue) / gridTotalPx).coerceIn(0.18f, 1f)
                    } else 1f
                    val startFraction = if (horizontalScroll.maxValue > 0) {
                        (horizontalScroll.value.toFloat() / horizontalScroll.maxValue.toFloat()) * (1f - viewFraction)
                    } else 0f
                    drawRect(
                        color = Color.White.copy(alpha = 0.16f),
                        topLeft = Offset(startFraction * size.width, 0f),
                        size = Size(viewFraction * size.width, size.height)
                    )
                }
                // GPU-only mini-map playhead cursor (0 mini-map note redraws per tick!)
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(2.dp)
                            .graphicsLayer {
                                translationX = (smoothPlayheadStepState.floatValue / lengthSteps.toFloat()).coerceIn(0f, 1f) * barW
                            }
                            .background(visuals.accentPrimary)
                    )
                }
            }

            // [1] & [2] GROUP ACTION BAR (shown when selectedNoteKeys.size > 1)
            if (selectedNoteKeys.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(visuals.bgPanelDeep)
                        .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp)
                        .testTag("pr_group_action_bar"),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedNoteKeys.size} SEL",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = visuals.statusWarning,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    GroupBarButton(label = "VOL-", tag = "pr_grp_vol_down", accent = visuals.accentPrimary) {
                        onCommitNotes(PatternBankUtils.applyGroupVelocity(notes, selectedNoteKeys, 0.8f))
                    }
                    GroupBarButton(label = "VOL+", tag = "pr_grp_vol_up", accent = visuals.accentPrimary) {
                        onCommitNotes(PatternBankUtils.applyGroupVelocity(notes, selectedNoteKeys, 1.25f))
                    }
                    GroupBarButton(label = "<<", tag = "pr_grp_shift_left", accent = visuals.accentSecondary) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupNudgeTicks(notes, selectedNoteKeys, snapGrid, -1, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = ">>", tag = "pr_grp_shift_right", accent = visuals.accentSecondary) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupNudgeTicks(notes, selectedNoteKeys, snapGrid, +1, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = "ENCAIXAR", tag = "pr_grp_snap_fit", accent = visuals.statusWarning) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupSnapFit(notes, selectedNoteKeys, snapGrid, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = "X", tag = "pr_grp_clear_sel", accent = visuals.accentSecondary) {
                        selectedNoteKeys = emptySet()
                    }
                }
            }

            // 3. TIMELINE RULER + TRACKS GRID + CONTEXT BUBBLE + ANCHORED FLOATING SELECTION MENU
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                    .background(PianoRollGridBg)
                    .onSizeChanged { gridViewportPx = it }
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // 3a. Top Ruler Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(visuals.bgPrimary)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(leftLabelWidthDp)
                                .fillMaxHeight()
                                .background(visuals.bgPanel)
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = snapGrid.label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = visuals.accentPrimary
                            )
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .horizontalScroll(horizontalScroll)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(totalGridWidthDp)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        if (pinchPreviewScaleX != 1f) {
                                            scaleX = pinchPreviewScaleX
                                            transformOrigin = TransformOrigin(pinchPreviewPivotX, 0.5f)
                                        }
                                    }
                            ) {
                                // GPU-only ruler playback fill (zero ruler tick redraws per frame!)
                                if (isPlaying) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .graphicsLayer {
                                                scaleX = (smoothPlayheadStepState.floatValue / lengthSteps.toFloat()).coerceIn(0f, 1f)
                                                transformOrigin = TransformOrigin(0f, 0.5f)
                                            }
                                            .background(visuals.accentPrimary.copy(alpha = 0.45f))
                                    )
                                }
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stepPx = size.width / lengthSteps.toFloat()
                                    val barStroke = 1.5.dp.toPx()
                                    val tickStroke = 1.dp.toPx()
                                    val tickColorMajor = Color.White.copy(alpha = 0.7f)
                                    val tickColorMinor = Color.White.copy(alpha = 0.25f)
                                    for (s in 0 until lengthSteps) {
                                        val x = s * stepPx
                                        val isBar = (s % 16 == 0)
                                        val isBeat = (s % 4 == 0)
                                        val tickH = when {
                                            isBar -> size.height * 0.5f
                                            isBeat -> size.height * 0.35f
                                            else -> size.height * 0.18f
                                        }
                                        drawLine(
                                            color = if (isBeat) tickColorMajor else tickColorMinor,
                                            start = Offset(x, size.height - tickH),
                                            end = Offset(x, size.height),
                                            strokeWidth = if (isBar) barStroke else tickStroke
                                        )
                                    }
                                }

                                Row(modifier = Modifier.fillMaxSize()) {
                                    val numTwoBeats = lengthSteps / 2
                                    for (idx in 0 until numTwoBeats) {
                                        val s = idx * 2
                                        val bar = (s / 16) + 1
                                        val beat = ((s % 16) / 4) + 1
                                        val sub = ((s % 4) + 1)
                                        Box(
                                            modifier = Modifier
                                                .width(stepWidthDp * 2)
                                                .fillMaxHeight()
                                                .padding(start = 3.dp, top = 2.dp),
                                            contentAlignment = Alignment.TopStart
                                        ) {
                                            Text(
                                                text = "$bar.$beat.$sub",
                                                fontFamily = HelveticaFontFamily,
                                                fontSize = 9.sp,
                                                color = if (s % 4 == 0) Color.White else Color.White.copy(alpha = 0.55f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 3b. Vertically scrolled Tracks (Left Track/Piano column + Horizontally scrolled Note Canvas)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(verticalScroll)
                    ) {
                        // Left Sticky Labels: Piano Keys in Melodic Mode, or A1..A16 in Drum Sequencer Mode
                        Column(
                            modifier = Modifier
                                .width(leftLabelWidthDp)
                                .background(visuals.bgPanel)
                                .graphicsLayer {
                                    if (pinchPreviewScaleY != 1f) {
                                        scaleY = pinchPreviewScaleY
                                        transformOrigin = TransformOrigin(0.5f, pinchPreviewPivotY)
                                    }
                                }
                        ) {
                            if (isMelodicMode) {
                                scaleRows.forEach { row ->
                                        val keyShiftPct = PatternBankUtils.trackShiftPercent(notes, activeEditPad, row.pitchOffset)
                                        Box(
                                            modifier = Modifier
                                                .width(leftLabelWidthDp)
                                                .height(trackHeightDp)
                                                .background(
                                                    when {
                                                        row.isRoot -> visuals.accentPrimary.copy(alpha = 0.25f)
                                                        row.isBlackKey -> Color(0xFF121012)
                                                        else -> Color(0xFFEBE6E9)
                                                    }
                                                )
                                                .border(0.5.dp, Color.Black.copy(alpha = 0.45f))
                                                .pointerInput(activeEditPad, row.pitchOffset) {
                                                    detectTapGestures(
                                                        onTap = {
                                                            if (pads[activeEditPad]?.isLoaded == true) {
                                                                NativeEngine.triggerPad(
                                                                    activeEditPad,
                                                                    NativeEngine.getFixedVelocity(),
                                                                    row.pitchOffset.toFloat()
                                                                )
                                                            }
                                                        },
                                                        onDoubleTap = {
                                                            trackShiftPopupPad = activeEditPad
                                                            trackShiftPopupPitch = row.pitchOffset
                                                        }
                                                    )
                                                }
                                                .testTag("pr_piano_key_${row.pitchOffset}"),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.End,
                                                modifier = Modifier.padding(end = 5.dp)
                                            ) {
                                                Text(
                                                    text = row.noteName,
                                                    fontFamily = HelveticaFontFamily,
                                                    fontWeight = if (row.isRoot) FontWeight.Bold else FontWeight.Medium,
                                                    fontSize = 10.sp,
                                                    color = when {
                                                        row.isRoot -> visuals.accentPrimary
                                                        row.isBlackKey -> Color.White
                                                        else -> visuals.bgPanelDeep
                                                    }
                                                )
                                                if (keyShiftPct != 0) {
                                                    Text(
                                                        text = if (keyShiftPct > 0) "+$keyShiftPct%" else "$keyShiftPct%",
                                                        fontFamily = HelveticaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 6.5.sp,
                                                        color = visuals.statusWarning
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    for (padIdx in 0 until PatternBankUtils.NUM_PADS) {
                                        val padModel = pads[padIdx] ?: PadUiModel(padIdx)
                                        val isActiveTrack = padIdx == activeEditPad
                                        val hasNotes = notes.any { it.padIndex == padIdx }
                                        val bank = padIdx / 16
                                        val localNum = (padIdx % 16) + 1
                                        val bankColor = padBankColor(bank)
                                        val trkShiftPct = PatternBankUtils.trackShiftPercent(notes, padIdx)
                                        Box(
                                            modifier = Modifier
                                                .width(leftLabelWidthDp)
                                                .height(trackHeightDp)
                                                .background(
                                                    when {
                                                        isActiveTrack -> Color.White.copy(alpha = 0.14f)
                                                        padIdx % 2 == 0 -> PianoRollTrackEven
                                                        else -> PianoRollTrackOdd
                                                    }
                                                )
                                                .border(0.5.dp, Color.White.copy(alpha = 0.10f))
                                                .pointerInput(padIdx) {
                                                    detectTapGestures(
                                                        onTap = {
                                                            activeEditPad = padIdx
                                                            if (padModel.isLoaded) {
                                                                NativeEngine.triggerPad(padIdx, NativeEngine.getFixedVelocity(), 0f)
                                                            }
                                                        },
                                                        onDoubleTap = {
                                                            activeEditPad = padIdx
                                                            trackShiftPopupPad = padIdx
                                                            trackShiftPopupPitch = null
                                                        }
                                                    )
                                                }
                                                .testTag("pr_track_label_$padIdx"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    PlayStationGlyph(
                                                        bank = bank,
                                                        tint = when {
                                                            padModel.isLoaded -> bankColor
                                                            hasNotes -> visuals.accentSecondary
                                                            else -> Color.White.copy(alpha = 0.45f)
                                                        },
                                                        glyphSize = 8.dp,
                                                        strokeWidthDp = 1.4.dp
                                                    )
                                                    Text(
                                                        text = "%02d".format(localNum),
                                                        fontFamily = HelveticaFontFamily,
                                                        fontWeight = if (padModel.isLoaded || isActiveTrack) FontWeight.Bold else FontWeight.Normal,
                                                        fontSize = 10.sp,
                                                        color = when {
                                                            padModel.isLoaded -> bankColor
                                                            hasNotes -> visuals.accentSecondary
                                                            else -> Color.White.copy(alpha = 0.55f)
                                                        }
                                                    )
                                                }
                                                if (trkShiftPct != 0) {
                                                    Text(
                                                        text = if (trkShiftPct > 0) "+$trkShiftPct%" else "$trkShiftPct%",
                                                        fontFamily = HelveticaFontFamily,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 6.5.sp,
                                                        color = visuals.statusWarning
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                        // Horizontally Scrolled Interactive Note Canvas
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(horizontalScroll)
                        ) {
                            val gridHeightDp = trackHeightDp * rowCount
                            val stepWidthPx = with(density) { stepWidthDp.toPx() }
                            val trackHeightPx = with(density) { trackHeightDp.toPx() }
                            val totalGridWidthPx = with(density) { totalGridWidthDp.toPx() }.coerceAtLeast(1f)
                            val totalGridHeightPx = with(density) { gridHeightDp.toPx() }.coerceAtLeast(1f)
                            val latestStepWidthPx by rememberUpdatedState(stepWidthPx)
                            val latestTrackHeightPx by rememberUpdatedState(trackHeightPx)
                            val latestTotalGridWidthPx by rememberUpdatedState(totalGridWidthPx)
                            val latestTotalGridHeightPx by rememberUpdatedState(totalGridHeightPx)

                            Box(
                                modifier = Modifier
                                    .width(totalGridWidthDp)
                                    .height(gridHeightDp)
                                    .graphicsLayer {
                                        if (pinchPreviewScaleX != 1f || pinchPreviewScaleY != 1f) {
                                            scaleX = pinchPreviewScaleX
                                            scaleY = pinchPreviewScaleY
                                            transformOrigin = TransformOrigin(pinchPreviewPivotX, pinchPreviewPivotY)
                                        }
                                    }
                            ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("pr_grid_canvas")
                                    .pointerInput(Unit) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val startPos = down.position
                                            val swPx = latestStepWidthPx
                                            val thPx = latestTrackHeightPx
                                            val curNotes = currentNotes
                                            val curVisible = currentVisibleNotes
                                            val curSelected = currentSelectedKeys
                                            val curSnap = currentSnapGrid
                                            val curPencil = currentPencilMode
                                            val curMelodic = currentIsMelodic
                                            val curPad = currentActivePad
                                            val curRows = currentScaleRows
                                            val curLen = currentLengthSteps
                                            val curPads = currentPads

                                            val hitRow = (startPos.y / thPx).toInt()
                                                .coerceIn(
                                                    0,
                                                    (if (curMelodic) curRows.size - 1 else PatternBankUtils.NUM_PADS - 1).coerceAtLeast(0)
                                                )
                                            if (!curMelodic) {
                                                activeEditPad = hitRow
                                            }

                                            val hitNote = PatternBankUtils.hitTestNoteExact(
                                                visibleNotes = curVisible,
                                                posX = startPos.x,
                                                posY = startPos.y,
                                                isMelodicMode = curMelodic,
                                                scaleRows = curRows,
                                                stepWidthPx = swPx,
                                                trackHeightPx = thPx
                                            )

                                            if (hitNote != null) {
                                                // Tapped on an existing note: Pinch-Zoom, Right-Edge Resize, Drag-Move, Long-Press Menu, or Tap
                                                val hitKey = hitNote.noteKey()
                                                val hitNoteLeft = (hitNote.tick * 0.5f + hitNote.shift) * swPx
                                                val hitNoteW = (hitNote.durationTicks * 0.5f * swPx).coerceAtLeast(swPx * 0.45f)
                                                val resizeZonePx = minOf(18.dp.toPx(), hitNoteW * 0.44f)
                                                val startsInResizeEdge = startPos.x >= (hitNoteLeft + hitNoteW - resizeZonePx) &&
                                                    startPos.x <= (hitNoteLeft + hitNoteW + swPx * 0.35f)

                                                val movingSet = if (hitKey in curSelected && curSelected.size > 1) {
                                                    curSelected
                                                } else {
                                                    setOf(hitKey)
                                                }
                                                var isDraggingNote = false
                                                var isResizingNote = false
                                                var isPinching = false
                                                var pinchStartZx = 1f
                                                var pinchStartZy = 1f
                                                var pinchTargetZx = 1f
                                                var pinchTargetZy = 1f
                                                var pinchAnchorX = 0f
                                                var pinchAnchorY = 0f
                                                var pinchLocalX = 0f
                                                var pinchLocalY = 0f
                                                var lastPinchNanos = System.nanoTime()
                                                var lastPos = startPos

                                                while (true) {
                                                    val evt = awaitPointerEvent()
                                                    if (evt.changes.count { it.pressed } >= 2) {
                                                        val rawZoom = evt.calculateZoom()
                                                        if (rawZoom.isFinite() && abs(rawZoom - 1f) > 0.004f) {
                                                            val centroid = evt.calculateCentroid(useCurrent = true)
                                                            if (!isPinching) {
                                                                isPinching = true
                                                                isDraggingNote = false
                                                                isResizingNote = false
                                                                dragMovingKeys = emptySet()
                                                                dragPreviewDeltaSteps = 0f
                                                                dragPreviewDeltaRows = 0
                                                                resizeTargetKey = null
                                                                resizePreviewDeltaTicks = 0
                                                                PerformanceScheduler.setHeavyGestureActive(true)
                                                                pinchStartZx = zoomX
                                                                pinchStartZy = zoomY
                                                                pinchTargetZx = pinchStartZx
                                                                pinchTargetZy = pinchStartZy
                                                                val gW = latestTotalGridWidthPx
                                                                val gH = latestTotalGridHeightPx
                                                                val cX = if (centroid != Offset.Unspecified) centroid.x else gW * 0.5f
                                                                val cY = if (centroid != Offset.Unspecified) centroid.y else gH * 0.5f
                                                                pinchAnchorX = cX
                                                                pinchAnchorY = cY
                                                                pinchLocalX = cX - horizontalScroll.value
                                                                pinchLocalY = cY - verticalScroll.value
                                                                pinchPreviewPivotX = (cX / gW).coerceIn(0f, 1f)
                                                                pinchPreviewPivotY = (cY / gH).coerceIn(0f, 1f)
                                                                lastPinchNanos = System.nanoTime()
                                                                cameraController.syncFromExternal(pinchStartZx, pinchStartZy, horizontalScroll.value.toFloat(), verticalScroll.value.toFloat())
                                                            }
                                                            val nowNanos = System.nanoTime()
                                                            val dt = ((nowNanos - lastPinchNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                                                            lastPinchNanos = nowNanos
                                                            val clampedRatio = rawZoom.coerceIn(0.84f, 1.20f)
                                                            cameraController.accumulator.onPinchMove(
                                                                scaleDelta = clampedRatio,
                                                                focalX = pinchLocalX,
                                                                focalY = pinchLocalY,
                                                                viewportW = latestTotalGridWidthPx,
                                                                viewportH = latestTotalGridHeightPx
                                                            )
                                                            val snap = cameraController.publishFrame(
                                                                dtSec = dt,
                                                                viewportW = latestTotalGridWidthPx,
                                                                maxPanX = horizontalScroll.maxValue.toFloat(),
                                                                maxPanY = verticalScroll.maxValue.toFloat(),
                                                                density = 1f
                                                            )
                                                            pinchTargetZx = snap.zoomX
                                                            pinchTargetZy = snap.zoomY
                                                            pinchPreviewScaleX = (pinchTargetZx / pinchStartZx.coerceAtLeast(0.1f)).coerceIn(0.3f, 3.5f)
                                                            pinchPreviewScaleY = (pinchTargetZy / pinchStartZy.coerceAtLeast(0.1f)).coerceIn(0.45f, 2.5f)
                                                        }
                                                        evt.changes.forEach { if (it.pressed) it.consume() }
                                                        continue
                                                    }
                                                    if (isPinching) {
                                                        if (evt.changes.none { it.pressed }) {
                                                            // Single commit on release (exact Timeline pattern!)
                                                            val scaleXRatio = pinchTargetZx / pinchStartZx.coerceAtLeast(0.1f)
                                                            val scaleYRatio = pinchTargetZy / pinchStartZy.coerceAtLeast(0.1f)
                                                            val nextScrollX = (pinchAnchorX * scaleXRatio - pinchLocalX).coerceIn(0f, (latestTotalGridWidthPx * scaleXRatio).coerceAtLeast(0f))
                                                            val nextScrollY = (pinchAnchorY * scaleYRatio - pinchLocalY).coerceIn(0f, (latestTotalGridHeightPx * scaleYRatio).coerceAtLeast(0f))
                                                            pinchPreviewScaleX = 1f
                                                            pinchPreviewScaleY = 1f
                                                            zoomX = pinchTargetZx
                                                            zoomY = pinchTargetZy
                                                            val dx = nextScrollX - horizontalScroll.value.toFloat()
                                                            val dy = nextScrollY - verticalScroll.value.toFloat()
                                                            if (abs(dx) > 0.5f) horizontalScroll.dispatchRawDelta(dx)
                                                            if (abs(dy) > 0.5f) verticalScroll.dispatchRawDelta(dy)
                                                            cameraController.clearGestureActive()
                                                            PerformanceScheduler.setHeavyGestureActive(false)
                                                            break
                                                        }
                                                        evt.changes.forEach { it.consume() }
                                                        continue
                                                    }
                                                    val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!ch.pressed) {
                                                        lastPos = ch.position
                                                        break
                                                    }
                                                    lastPos = ch.position
                                                    val elapsed = ch.uptimeMillis - down.uptimeMillis
                                                    val dist = (ch.position - startPos).getDistance()
                                                    if (!isDraggingNote && !isResizingNote && dist > touchSlop) {
                                                        if (startsInResizeEdge) {
                                                            isResizingNote = true
                                                            resizeTargetKey = hitKey
                                                        } else {
                                                            isDraggingNote = true
                                                            dragMovingKeys = movingSet
                                                        }
                                                    } else if (!isDraggingNote && !isResizingNote && elapsed >= longPressTimeoutMs && dist <= touchSlop) {
                                                        selectedNoteKeys = movingSet
                                                        showSelectionMenu = true
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    }
                                                    if (isResizingNote) {
                                                        ch.consume()
                                                        val deltaSteps = (ch.position.x - startPos.x) / swPx
                                                        val nextDur = computeResizedNoteDurationTicks(
                                                            startTick = hitNote.tick,
                                                            initialDurationTicks = hitNote.durationTicks,
                                                            rawDeltaSteps = deltaSteps,
                                                            snapGrid = curSnap,
                                                            lengthSteps = curLen,
                                                            zoomX = currentZoomX
                                                        )
                                                        resizePreviewDeltaTicks = nextDur - hitNote.durationTicks
                                                    } else if (isDraggingNote) {
                                                        ch.consume()
                                                        dragPreviewDeltaSteps = (ch.position.x - startPos.x) / swPx
                                                        dragPreviewDeltaRows = ((ch.position.y - startPos.y) / thPx).roundToInt()
                                                    }
                                                }

                                                if (isPinching) {
                                                    // Done zooming
                                                } else if (isResizingNote) {
                                                    val finalDeltaSteps = (lastPos.x - startPos.x) / swPx
                                                    val finalDur = computeResizedNoteDurationTicks(
                                                        startTick = hitNote.tick,
                                                        initialDurationTicks = hitNote.durationTicks,
                                                        rawDeltaSteps = finalDeltaSteps,
                                                        snapGrid = curSnap,
                                                        lengthSteps = curLen,
                                                        zoomX = currentZoomX
                                                    )
                                                    val updatedNotes = curNotes.map { n ->
                                                        if (n.noteKey() == hitKey) n.copy(durationTicks = finalDur) else n
                                                    }
                                                    onCommitNotes(updatedNotes)
                                                    selectedNoteKeys = setOf(hitKey)
                                                    resizeTargetKey = null
                                                    resizePreviewDeltaTicks = 0
                                                } else if (isDraggingNote) {
                                                    val finalDeltaSteps = (lastPos.x - startPos.x) / swPx
                                                    val finalDeltaRows = ((lastPos.y - startPos.y) / thPx).roundToInt()
                                                    val (movedNotes, newKeys) = PatternBankUtils.applyMoveNotes(
                                                        allNotes = curNotes,
                                                        movingKeys = movingSet,
                                                        deltaSteps = finalDeltaSteps,
                                                        deltaRows = finalDeltaRows,
                                                        snapGrid = curSnap,
                                                        lengthSteps = curLen,
                                                        isMelodicMode = curMelodic,
                                                        scaleRows = curRows,
                                                        zoomX = currentZoomX
                                                    )
                                                    onCommitNotes(movedNotes)
                                                    selectedNoteKeys = newKeys
                                                    dragMovingKeys = emptySet()
                                                    dragPreviewDeltaSteps = 0f
                                                    dragPreviewDeltaRows = 0
                                                    val previewMoved = movedNotes.firstOrNull { it.noteKey() in newKeys }
                                                    if (previewMoved != null && curPads[previewMoved.padIndex]?.isLoaded == true) {
                                                        NativeEngine.triggerPad(
                                                            previewMoved.padIndex,
                                                            previewMoved.velocity,
                                                            previewMoved.pitchOffset.toFloat()
                                                        )
                                                    }
                                                } else {
                                                    // Note Tap (no drag)
                                                    if (curPencil) {
                                                        if (hitKey in curSelected && curSelected.size == 1 && !showSelectionMenu) {
                                                            onCommitNotes(curNotes.filterNot { it.noteKey() == hitKey })
                                                            selectedNoteKeys = curSelected - hitKey
                                                            showSelectionMenu = false
                                                        } else {
                                                            selectedNoteKeys = setOf(hitKey)
                                                            if (curPads[hitNote.padIndex]?.isLoaded == true) {
                                                                NativeEngine.triggerPad(
                                                                    hitNote.padIndex,
                                                                    hitNote.velocity,
                                                                    hitNote.pitchOffset.toFloat()
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        val nextSel = if (hitKey in curSelected) curSelected - hitKey else curSelected + hitKey
                                                        selectedNoteKeys = nextSel
                                                        if (nextSel.size > 1) showSelectionMenu = true
                                                        else if (nextSel.isEmpty()) showSelectionMenu = false
                                                    }
                                                }
                                            } else {
                                                // Pressed empty space: Two-finger Pinch-Zoom, Hold+Drag Marquee, or Quick Tap Place/Clear
                                                var isMarquee = false
                                                var isPinching = false
                                                var pinchStartZx = 1f
                                                var pinchStartZy = 1f
                                                var pinchTargetZx = 1f
                                                var pinchTargetZy = 1f
                                                var pinchAnchorX = 0f
                                                var pinchAnchorY = 0f
                                                var pinchLocalX = 0f
                                                var pinchLocalY = 0f
                                                var lastPinchNanos = System.nanoTime()
                                                var cancelledByScroll = false
                                                var lastPos = startPos

                                                while (true) {
                                                    val evt = awaitPointerEvent()
                                                    if (evt.changes.count { it.pressed } >= 2) {
                                                        val rawZoom = evt.calculateZoom()
                                                        if (rawZoom.isFinite() && abs(rawZoom - 1f) > 0.004f) {
                                                            val centroid = evt.calculateCentroid(useCurrent = true)
                                                            if (!isPinching) {
                                                                isPinching = true
                                                                isMarquee = false
                                                                marqueeStart = null
                                                                marqueeEnd = null
                                                                PerformanceScheduler.setHeavyGestureActive(true)
                                                                pinchStartZx = zoomX
                                                                pinchStartZy = zoomY
                                                                pinchTargetZx = pinchStartZx
                                                                pinchTargetZy = pinchStartZy
                                                                val gW = latestTotalGridWidthPx
                                                                val gH = latestTotalGridHeightPx
                                                                val cX = if (centroid != Offset.Unspecified) centroid.x else gW * 0.5f
                                                                val cY = if (centroid != Offset.Unspecified) centroid.y else gH * 0.5f
                                                                pinchAnchorX = cX
                                                                pinchAnchorY = cY
                                                                pinchLocalX = cX - horizontalScroll.value
                                                                pinchLocalY = cY - verticalScroll.value
                                                                pinchPreviewPivotX = (cX / gW).coerceIn(0f, 1f)
                                                                pinchPreviewPivotY = (cY / gH).coerceIn(0f, 1f)
                                                                lastPinchNanos = System.nanoTime()
                                                                cameraController.syncFromExternal(pinchStartZx, pinchStartZy, horizontalScroll.value.toFloat(), verticalScroll.value.toFloat())
                                                            }
                                                            val nowNanos = System.nanoTime()
                                                            val dt = ((nowNanos - lastPinchNanos) / 1_000_000_000f).coerceIn(0.004f, 0.05f)
                                                            lastPinchNanos = nowNanos
                                                            val clampedRatio = rawZoom.coerceIn(0.84f, 1.20f)
                                                            cameraController.accumulator.onPinchMove(
                                                                scaleDelta = clampedRatio,
                                                                focalX = pinchLocalX,
                                                                focalY = pinchLocalY,
                                                                viewportW = latestTotalGridWidthPx,
                                                                viewportH = latestTotalGridHeightPx
                                                            )
                                                            val snap = cameraController.publishFrame(
                                                                dtSec = dt,
                                                                viewportW = latestTotalGridWidthPx,
                                                                maxPanX = horizontalScroll.maxValue.toFloat(),
                                                                maxPanY = verticalScroll.maxValue.toFloat(),
                                                                density = 1f
                                                            )
                                                            pinchTargetZx = snap.zoomX
                                                            pinchTargetZy = snap.zoomY
                                                            pinchPreviewScaleX = (pinchTargetZx / pinchStartZx.coerceAtLeast(0.1f)).coerceIn(0.3f, 3.5f)
                                                            pinchPreviewScaleY = (pinchTargetZy / pinchStartZy.coerceAtLeast(0.1f)).coerceIn(0.45f, 2.5f)
                                                        }
                                                        evt.changes.forEach { if (it.pressed) it.consume() }
                                                        continue
                                                    }
                                                    if (isPinching) {
                                                        if (evt.changes.none { it.pressed }) {
                                                            // Single commit on release (exact Timeline pattern!)
                                                            val scaleXRatio = pinchTargetZx / pinchStartZx.coerceAtLeast(0.1f)
                                                            val scaleYRatio = pinchTargetZy / pinchStartZy.coerceAtLeast(0.1f)
                                                            val nextScrollX = (pinchAnchorX * scaleXRatio - pinchLocalX).coerceIn(0f, (latestTotalGridWidthPx * scaleXRatio).coerceAtLeast(0f))
                                                            val nextScrollY = (pinchAnchorY * scaleYRatio - pinchLocalY).coerceIn(0f, (latestTotalGridHeightPx * scaleYRatio).coerceAtLeast(0f))
                                                            pinchPreviewScaleX = 1f
                                                            pinchPreviewScaleY = 1f
                                                            zoomX = pinchTargetZx
                                                            zoomY = pinchTargetZy
                                                            val dx = nextScrollX - horizontalScroll.value.toFloat()
                                                            val dy = nextScrollY - verticalScroll.value.toFloat()
                                                            if (abs(dx) > 0.5f) horizontalScroll.dispatchRawDelta(dx)
                                                            if (abs(dy) > 0.5f) verticalScroll.dispatchRawDelta(dy)
                                                            cameraController.clearGestureActive()
                                                            PerformanceScheduler.setHeavyGestureActive(false)
                                                            break
                                                        }
                                                        evt.changes.forEach { it.consume() }
                                                        continue
                                                    }
                                                    val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!ch.pressed) {
                                                        lastPos = ch.position
                                                        break
                                                    }
                                                    lastPos = ch.position
                                                    val elapsed = ch.uptimeMillis - down.uptimeMillis
                                                    val dist = (ch.position - startPos).getDistance()

                                                    if (!isMarquee) {
                                                        val shouldStartMarquee = (!curPencil && dist > touchSlop) ||
                                                            (curPencil && elapsed >= longPressTimeoutMs && dist > touchSlop * 0.5f)
                                                        if (shouldStartMarquee) {
                                                            isMarquee = true
                                                            marqueeStart = startPos
                                                            marqueeEnd = ch.position
                                                            ch.consume()
                                                        } else if (curPencil && dist > touchSlop * 2.5f && elapsed < longPressTimeoutMs) {
                                                            // Quick swipe before long-press -> let scroll handle it cleanly
                                                            cancelledByScroll = true
                                                            break
                                                        }
                                                    } else {
                                                        ch.consume()
                                                        marqueeEnd = ch.position
                                                    }
                                                }

                                                if (isPinching) {
                                                    // Done zooming
                                                } else if (isMarquee) {
                                                    val mStart = marqueeStart ?: startPos
                                                    val mEnd = marqueeEnd ?: lastPos
                                                    val rectSel = PatternBankUtils.findNotesIntersectingRect(
                                                        notes = curNotes,
                                                        isMelodicMode = curMelodic,
                                                        activeEditPad = curPad,
                                                        scaleRows = curRows,
                                                        startX = mStart.x,
                                                        startY = mStart.y,
                                                        endX = mEnd.x,
                                                        endY = mEnd.y,
                                                        stepWidthPx = swPx,
                                                        trackHeightPx = thPx
                                                    )
                                                    selectedNoteKeys = rectSel
                                                    showSelectionMenu = rectSel.size > 1
                                                    marqueeStart = null
                                                    marqueeEnd = null
                                                } else if (!cancelledByScroll) {
                                                    val totalDist = (lastPos - startPos).getDistance()
                                                    if (totalDist <= touchSlop * 1.5f) {
                                                        if (curPencil) {
                                                            val rawStep = (startPos.x / swPx).coerceIn(0f, curLen.toFloat() - 0.1f)
                                                            val targetStep = PatternBankUtils.quantizeStep(
                                                                posSteps = rawStep,
                                                                mode = curSnap,
                                                                zoomX = currentZoomX
                                                            ).coerceIn(0f, curLen.toFloat() - 0.25f)
                                                            val (tick, shiftVal) = PatternBankUtils.floatStepToTickAndShift(targetStep, curLen)
                                                            val durTicks = (curSnap.effectiveStepIncrement(currentZoomX) * 2f).roundToInt().coerceIn(1, 32)
                                                            val targetPad = if (curMelodic) curPad else hitRow
                                                            val targetPitch = if (curMelodic && curRows.isNotEmpty()) {
                                                                curRows[hitRow].pitchOffset
                                                            } else 0
                                                            val newNote = SequenceNote(
                                                                padIndex = targetPad,
                                                                tick = tick,
                                                                velocity = 0.95f,
                                                                shift = shiftVal,
                                                                durationTicks = durTicks,
                                                                pitchOffset = targetPitch,
                                                                isSlide = isSlideMode
                                                            )
                                                            val merged = PatternBankUtils.mergeDeduplicated(curNotes, listOf(newNote))
                                                            onCommitNotes(merged)
                                                            selectedNoteKeys = setOf(newNote.noteKey())
                                                            showSelectionMenu = false
                                                            if (curPads[targetPad]?.isLoaded == true) {
                                                                NativeEngine.triggerPad(targetPad, newNote.velocity, targetPitch.toFloat())
                                                            }
                                                        } else {
                                                            selectedNoteKeys = emptySet()
                                                            showSelectionMenu = false
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                            ) {
                                // Viewport culling bounds (Timeline-style: skip offscreen rows, grid lines, ghost notes, and notes!)
                                val vpW = gridViewportPx.width.toFloat()
                                val vpH = gridViewportPx.height.toFloat()
                                val visMinX = if (vpW > 0f) (horizontalScroll.value.toFloat() - stepWidthPx * 2f).coerceAtLeast(0f) else 0f
                                val visMaxX = if (vpW > 0f) (horizontalScroll.value.toFloat() + vpW + stepWidthPx * 2f) else size.width
                                val visMinY = if (vpH > 0f) (verticalScroll.value.toFloat() - trackHeightPx).coerceAtLeast(0f) else 0f
                                val visMaxY = if (vpH > 0f) (verticalScroll.value.toFloat() + vpH + trackHeightPx) else size.height
                                val lineStrokePx = 0.75.dp.toPx()
                                val barStrokePx = 1.5.dp.toPx()
                                val rowDividerColor = Color.White.copy(alpha = 0.08f)
                                val handleInsetPx = 1.dp.toPx()
                                val ghostPadY = 3.dp.toPx()
                                val ghostCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                val ghostStroke = Stroke(width = 0.9.dp.toPx())
                                val notePadY = 2.dp.toPx()
                                val noteCorner = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                val selCorner = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                val selStroke = Stroke(width = 1.5.dp.toPx())
                                val topBevelH = 2.5.dp.toPx()
                                val minGhostH = (trackHeightPx - ghostPadY * 2f).coerceAtLeast(4f)
                                val noteH = (trackHeightPx - notePadY * 2f).coerceAtLeast(4f)

                                // 1. Row backgrounds & horizontal dividers (viewport-culled!)
                                val firstRow = (visMinY / trackHeightPx).toInt().coerceIn(0, (rowCount - 1).coerceAtLeast(0))
                                val lastRow = (visMaxY / trackHeightPx).toInt().coerceIn(0, (rowCount - 1).coerceAtLeast(0))
                                for (r in firstRow..lastRow) {
                                    val y = r * trackHeightPx
                                    val rowColor = if (isMelodicMode) {
                                        val sRow = scaleRows.getOrNull(r)
                                        when {
                                            sRow?.isRoot == true -> visuals.accentPrimary.copy(alpha = 0.10f)
                                            sRow?.isBlackKey == true -> PianoRollTrackOdd
                                            else -> prTrackEven
                                        }
                                    } else {
                                        if (r == activeEditPad) Color.White.copy(alpha = 0.06f)
                                        else if (r % 2 == 0) prTrackEven else prTrackOdd
                                    }
                                    drawRect(
                                        color = rowColor,
                                        topLeft = Offset(visMinX, y),
                                        size = Size((visMaxX - visMinX).coerceAtLeast(0f), trackHeightPx)
                                    )
                                    drawLine(
                                        color = rowDividerColor,
                                        start = Offset(visMinX, y + trackHeightPx),
                                        end = Offset(visMaxX, y + trackHeightPx),
                                        strokeWidth = lineStrokePx
                                    )
                                }

                                // 2. Vertical bar / beat / snap grid lines (viewport-culled!)
                                val effInc = snapGrid.effectiveStepIncrement(zoomX).coerceAtLeast(0.25f)
                                val stepDivisor = when {
                                    effInc <= 0.3f -> 4
                                    effInc <= 0.6f -> 2
                                    else -> 1
                                }
                                val totalLines = lengthSteps * stepDivisor
                                val firstLine = ((visMinX / stepWidthPx) * stepDivisor).toInt().coerceIn(0, totalLines)
                                val lastLine = (((visMaxX / stepWidthPx) * stepDivisor).toInt() + 1).coerceIn(0, totalLines)
                                val barLineCol = Color.White.copy(alpha = 0.28f)
                                val beatLineCol = Color.White.copy(alpha = 0.16f)
                                val freeLineCol = Color.White.copy(alpha = 0.03f)
                                val stepLineCol = Color.White.copy(alpha = 0.08f)
                                val subLineCol = Color.White.copy(alpha = 0.04f)
                                for (i in firstLine..lastLine) {
                                    val stepPos = i.toFloat() / stepDivisor.toFloat()
                                    val x = stepPos * stepWidthPx
                                    val isBar = (i % (16 * stepDivisor) == 0)
                                    val isBeat = (i % (4 * stepDivisor) == 0)
                                    val isStep = (i % stepDivisor == 0)
                                    drawLine(
                                        color = when {
                                            isBar -> barLineCol
                                            isBeat -> beatLineCol
                                            snapGrid.isFree -> freeLineCol
                                            isStep -> stepLineCol
                                            else -> subLineCol
                                        },
                                        start = Offset(x, visMinY),
                                        end = Offset(x, visMaxY.coerceAtMost(size.height)),
                                        strokeWidth = if (isBar) barStrokePx else lineStrokePx
                                    )
                                }

                                // 2.5 Persistent FL Studio Ghost Notes (precomputed O(1) list + viewport culled!)
                                val ghostFillPrimary = prGhostFill.copy(alpha = 0.26f)
                                val ghostFillSec = prGhostFill.copy(alpha = 0.15f)
                                val ghostStrokePrimary = Color(0xFFE0E8F0).copy(alpha = 0.50f)
                                val ghostStrokeSec = Color(0xFFE0E8F0).copy(alpha = 0.28f)
                                for (gi in ghostSpecs.indices) {
                                    val g = ghostSpecs[gi]
                                    val gx = g.startStep * stepWidthPx
                                    val gw = (g.durationSteps * stepWidthPx).coerceAtLeast(stepWidthPx * 0.4f)
                                    if (gx + gw < visMinX || gx > visMaxX) continue
                                    val gy = g.row * trackHeightPx + ghostPadY
                                    if (gy + minGhostH < visMinY || gy > visMaxY) continue
                                    drawRoundRect(
                                        color = if (g.isPrimaryRef) ghostFillPrimary else ghostFillSec,
                                        topLeft = Offset(gx, gy),
                                        size = Size(gw, minGhostH),
                                        cornerRadius = ghostCorner
                                    )
                                    drawRoundRect(
                                        color = if (g.isPrimaryRef) ghostStrokePrimary else ghostStrokeSec,
                                        topLeft = Offset(gx, gy),
                                        size = Size(gw, minGhostH),
                                        cornerRadius = ghostCorner,
                                        style = ghostStroke
                                    )
                                }

                                // 3. Draw Note Rectangles (O(1) pitch lookup + viewport culled + live drag/resize preview!)
                                val shiftWarnCol = visuals.statusWarning.copy(alpha = 0.55f)
                                val handleIdleCol = Color.White.copy(alpha = 0.52f)
                                val selOutlineCol = Color.White.copy(alpha = 0.92f)
                                val handleMaxW = 3.5.dp.toPx()
                                for (ni in visibleNotes.indices) {
                                    val n = visibleNotes[ni]
                                    val key = n.noteKey()
                                    val isSelected = key in selectedNoteKeys
                                    val isDraggingThis = key in dragMovingKeys
                                    val isResizingThis = key == resizeTargetKey

                                    val baseRow = if (isMelodicMode) {
                                        pitchToRowMap[n.pitchOffset] ?: continue
                                    } else {
                                        n.padIndex
                                    }

                                    val displayStep = (n.tick * 0.5f + n.shift) + if (isDraggingThis) dragPreviewDeltaSteps else 0f
                                    val displayRow = if (isDraggingThis) {
                                        (baseRow + dragPreviewDeltaRows).coerceIn(0, (rowCount - 1).coerceAtLeast(0))
                                    } else baseRow

                                    val displayDurationTicks = if (isResizingThis) {
                                        (n.durationTicks + resizePreviewDeltaTicks).coerceAtLeast(1)
                                    } else n.durationTicks

                                    val shiftedX = (displayStep * stepWidthPx).coerceAtLeast(0f)
                                    val noteW = (displayDurationTicks * 0.5f * stepWidthPx).coerceAtLeast(stepWidthPx * 0.45f)
                                    val noteY = displayRow * trackHeightPx + notePadY
                                    if (!isDraggingThis && !isResizingThis) {
                                        if (shiftedX + noteW < visMinX || shiftedX > visMaxX || noteY + noteH < visMinY || noteY > visMaxY) {
                                            continue
                                        }
                                    }

                                    val baseStepX = (n.tick * 0.5f) * stepWidthPx
                                    if (!isDraggingThis && abs(n.shift) >= 0.02f) {
                                        drawLine(
                                            color = shiftWarnCol,
                                            start = Offset(baseStepX, noteY),
                                            end = Offset(baseStepX, noteY + noteH),
                                            strokeWidth = barStrokePx
                                        )
                                    }

                                    val brightness = PatternBankUtils.velocityToBrightness(n.velocity)
                                    val rawNoteColor = when {
                                        isDraggingThis || isResizingThis -> prAccent
                                        isSelected -> prNoteSelected
                                        else -> prNoteBase
                                    }
                                    val velShadedColor = if (isDraggingThis || isResizingThis) rawNoteColor else rawNoteColor.copy(
                                        red = (rawNoteColor.red * brightness).coerceIn(0f, 1f),
                                        green = (rawNoteColor.green * brightness).coerceIn(0f, 1f),
                                        blue = (rawNoteColor.blue * brightness).coerceIn(0f, 1f)
                                    )

                                    drawRoundRect(
                                        color = velShadedColor,
                                        topLeft = Offset(shiftedX, noteY),
                                        size = Size(noteW, noteH),
                                        cornerRadius = noteCorner
                                    )

                                    drawRect(
                                        color = Color.White.copy(alpha = 0.28f * brightness),
                                        topLeft = Offset(shiftedX, noteY),
                                        size = Size(noteW, topBevelH)
                                    )

                                    // Right-edge resize tail handle (FL Studio / Koala style)
                                    val handleW = handleMaxW.coerceAtMost(noteW * 0.35f)
                                    drawRect(
                                        color = if (isSelected || isResizingThis) Color.White else handleIdleCol,
                                        topLeft = Offset(shiftedX + noteW - handleW - handleInsetPx, noteY + ghostPadY),
                                        size = Size(handleW, (noteH - ghostPadY * 2f).coerceAtLeast(4f))
                                    )

                                    // FL Studio-style Slide Note Triangle Badge
                                    if (n.isSlide) {
                                        val triW = (noteH * 0.52f).coerceAtMost(noteW * 0.45f).coerceAtLeast(5f)
                                        val triH = (noteH * 0.52f).coerceAtLeast(5f)
                                        val tx = shiftedX + noteW - handleW - handleInsetPx - triW - 2f
                                        val ty = noteY + noteH - triH - 2f
                                        if (tx > shiftedX + 2f) {
                                            val slidePath = Path().apply {
                                                moveTo(tx, ty + triH)
                                                lineTo(tx + triW, ty + triH)
                                                lineTo(tx + triW, ty)
                                                close()
                                            }
                                            drawPath(slidePath, color = Color.White)
                                        }
                                    }

                                    if (isSelected || isDraggingThis || isResizingThis) {
                                        drawRoundRect(
                                            color = selOutlineCol,
                                            topLeft = Offset(shiftedX - notePadY, noteY - notePadY),
                                            size = Size(noteW + notePadY * 2f, noteH + notePadY * 2f),
                                            cornerRadius = selCorner,
                                            style = selStroke
                                        )
                                    }
                                }

                                // 5. [1] Marquee Selection Rectangle overlay
                                val mStart = marqueeStart
                                val mEnd = marqueeEnd
                                if (mStart != null && mEnd != null) {
                                    val minX = minOf(mStart.x, mEnd.x)
                                    val minY = minOf(mStart.y, mEnd.y)
                                    val rectW = abs(mEnd.x - mStart.x).coerceAtLeast(2f)
                                    val rectH = abs(mEnd.y - mStart.y).coerceAtLeast(2f)
                                    drawRect(
                                        color = visuals.accentPrimary.copy(alpha = 0.18f),
                                        topLeft = Offset(minX, minY),
                                        size = Size(rectW, rectH)
                                    )
                                    drawRect(
                                        color = visuals.accentPrimary,
                                        topLeft = Offset(minX, minY),
                                        size = Size(rectW, rectH),
                                        style = selStroke
                                    )
                                }
                            }
                            // 4. Isolated GPU-only 60/120 FPS PLL-interpolated playhead cursor (0 grid/note redraws & zero restart jitter!)
                            if (isPlaying) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .width(2.dp)
                                        .graphicsLayer {
                                            translationX = smoothPlayheadStepState.floatValue * stepWidthPx
                                        }
                                        .background(if (isLogicTheme) Color.White else prAccent)
                                )
                            }
                            }
                        }
                    }
                }

                // 3c. SINGLE MINIMALIST MATTE SELECTION BAR (shown only on active multi-selection, long-press, or explicit EDIT trigger)
                if (showSelectionMenu && selectedNotes.isNotEmpty() && !showArpPanel && gridViewportPx.width > 0 && gridViewportPx.height > 0) {
                    val stepPx = with(density) { stepWidthDp.toPx() }
                    val trackPx = with(density) { trackHeightDp.toPx() }
                    val labelPx = with(density) { leftLabelWidthDp.toPx() }
                    val rulerPx = with(density) { 28.dp.toPx() }

                    var minX = Float.MAX_VALUE
                    var maxX = Float.MIN_VALUE
                    var minY = Float.MAX_VALUE
                    var maxY = Float.MIN_VALUE
                    selectedNotes.forEach { n ->
                        val rowIdx = if (isMelodicMode) {
                            scaleRows.indexOfFirst { it.pitchOffset == n.pitchOffset }.coerceAtLeast(0)
                        } else {
                            n.padIndex
                        }
                        val x0 = labelPx + (n.tick * 0.5f + n.shift) * stepPx - horizontalScroll.value.toFloat()
                        val x1 = x0 + (n.durationTicks * 0.5f * stepPx).coerceAtLeast(stepPx * 0.5f)
                        val y0 = rulerPx + rowIdx * trackPx - verticalScroll.value.toFloat()
                        val y1 = y0 + trackPx
                        if (x0 < minX) minX = x0
                        if (x1 > maxX) maxX = x1
                        if (y0 < minY) minY = y0
                        if (y1 > maxY) maxY = y1
                    }
                    val menuWidthPx = with(density) { 340.dp.toPx().coerceAtMost(gridViewportPx.width.toFloat() - 16f) }
                    val menuHeightPx = with(density) { 56.dp.toPx() }
                    val anchor = PatternBankUtils.computeAnchorWithAutoFlip(
                        selectionMinX = minX,
                        selectionMinY = minY,
                        selectionMaxX = maxX,
                        selectionMaxY = maxY,
                        viewportWidth = gridViewportPx.width.toFloat(),
                        viewportHeight = gridViewportPx.height.toFloat(),
                        menuWidth = menuWidthPx,
                        menuHeight = menuHeightPx,
                        marginPx = with(density) { 8.dp.toPx() }
                    )

                    GlassPopupSurface(
                        modifier = Modifier
                            .offset { IntOffset(anchor.xPx.roundToInt(), anchor.yPx.roundToInt()) }
                            .width(with(density) { menuWidthPx.toDp() })
                            .testTag("pr_floating_sel_menu")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FloatingGlassBtn("COPY", "pr_sel_copy", visuals.textPrimary) {
                                clipboardNotes = selectedNotes
                            }
                            FloatingGlassBtn("CUT", "pr_sel_cut", visuals.textPrimary) {
                                clipboardNotes = selectedNotes
                                onCommitNotes(notes.filterNot { it.noteKey() in selectedNoteKeys })
                                selectedNoteKeys = emptySet()
                            }
                            FloatingGlassBtn("DUP", "pr_sel_dup", visuals.textPrimary) {
                                val (updated, newSel) = PatternBankUtils.applyRepeat(notes, selectedNoteKeys, lengthSteps)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            }
                            FloatingGlassBtn("ARP", "pr_sel_arp", visuals.statusWarning) {
                                arpConfig = arpConfig.copy(scope = ArpScope.SELECTED)
                                showArpPanel = true
                            }
                            FloatingGlassBtn("QUANT", "pr_sel_quantize", visuals.accentPrimary) {
                                val (updated, newSel) = PatternBankUtils.quantizeNotes(notes, selectedNoteKeys, snapGrid, lengthSteps, zoomX)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            }
                            FloatingGlassBtn("LEGATO", "pr_ctx_legato", visuals.textPrimary) {
                                onCommitNotes(PatternBankUtils.applyLegato(notes, selectedNoteKeys, lengthSteps))
                            }
                            FloatingGlassBtn("REV", "pr_ctx_reverse", visuals.textPrimary) {
                                onCommitNotes(PatternBankUtils.applyReverse(notes, selectedNoteKeys, lengthSteps))
                            }
                            FloatingGlassBtn("200%", "pr_ctx_200", visuals.textPrimary) {
                                onCommitNotes(PatternBankUtils.applyScale200(notes, selectedNoteKeys, lengthSteps))
                            }
                            FloatingGlassBtn("50%", "pr_ctx_50", visuals.textPrimary) {
                                onCommitNotes(PatternBankUtils.applyScale50(notes, selectedNoteKeys, lengthSteps))
                            }
                            FloatingGlassBtn("REPEAT", "pr_ctx_repeat", visuals.textPrimary) {
                                val (updated, newSel) = PatternBankUtils.applyRepeat(notes, selectedNoteKeys, lengthSteps)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            }
                            FloatingGlassBtn("+70%", "pr_ctx_shift70", visuals.statusWarning) {
                                onCommitNotes(PatternBankUtils.applyBatchShift(notes, batchTargets, 0.70f))
                            }
                            FloatingGlassBtn("DEL", "pr_sel_delete", visuals.accentSecondary) {
                                onCommitNotes(notes.filterNot { it.noteKey() in selectedNoteKeys })
                                selectedNoteKeys = emptySet()
                            }
                        }
                    }
                }
            }

            // 3e. ARPEGGIATOR DARK GLASS PANEL (Live Preview + Undo/Redo commit)
            if (showArpPanel) {
                GlassPopupSurface(
                    accentColor = visuals.statusWarning,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pr_arp_panel")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "ARPEGGIATOR (ARP)",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 12.sp,
                                color = visuals.statusWarning
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ArpScope.entries.forEach { sc ->
                                    val sel = arpConfig.scope == sc
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sel) visuals.accentPrimary.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, if (sel) visuals.accentPrimary else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .clickable { arpConfig = arpConfig.copy(scope = sc) }
                                            .padding(horizontal = 8.dp)
                                            .testTag("pr_arp_scope_${sc.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(sc.label, fontFamily = HelveticaFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) visuals.accentPrimary else Color.White)
                                    }
                                }
                            }
                        }

                        // Direction row
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ArpDirection.entries.forEach { dir ->
                                val sel = arpConfig.direction == dir
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (sel) visuals.statusWarning else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) visuals.statusWarning else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .clickable { arpConfig = arpConfig.copy(direction = dir) }
                                        .padding(horizontal = 8.dp)
                                        .testTag("pr_arp_dir_${dir.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(dir.label, fontFamily = HelveticaFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.Black else Color.White)
                                }
                            }
                        }

                        // Time Div & Octaves row
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArpTimeDiv.entries.forEach { td ->
                                val sel = arpConfig.timeDiv == td
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (sel) visuals.accentPrimary else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) visuals.accentPrimary else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .clickable { arpConfig = arpConfig.copy(timeDiv = td) }
                                        .padding(horizontal = 8.dp)
                                        .testTag("pr_arp_div_${td.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(td.label, fontFamily = HelveticaFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.Black else Color.White)
                                }
                            }
                            (1..4).forEach { oct ->
                                val sel = arpConfig.octaveRange == oct
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (sel) visuals.accentSecondary else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) visuals.accentSecondary else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                        .clickable { arpConfig = arpConfig.copy(octaveRange = oct) }
                                        .padding(horizontal = 8.dp)
                                        .testTag("pr_arp_oct_$oct"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${oct}OCT", fontFamily = HelveticaFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) Color.Black else Color.White)
                                }
                            }
                        }

                        // Gate & Swing Sliders
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("GATE ${(arpConfig.gate * 100).roundToInt()}%", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = Color.White)
                                Slider(
                                    value = arpConfig.gate,
                                    onValueChange = { arpConfig = arpConfig.copy(gate = it) },
                                    valueRange = 0.1f..1.0f,
                                    colors = SliderDefaults.colors(thumbColor = visuals.accentPrimary, activeTrackColor = visuals.accentPrimary)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SWING ${(arpConfig.swing * 100).roundToInt()}%", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = Color.White)
                                Slider(
                                    value = arpConfig.swing,
                                    onValueChange = { arpConfig = arpConfig.copy(swing = it) },
                                    valueRange = 0.0f..1.0f,
                                    colors = SliderDefaults.colors(thumbColor = visuals.statusWarning, activeTrackColor = visuals.statusWarning)
                                )
                            }
                        }

                        // Actions: LIVE PREVIEW / COMMIT ARP (Undoable) / CANCEL
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isArpPreviewPlaying) visuals.accentSecondary else Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, if (isArpPreviewPlaying) visuals.accentSecondary else visuals.accentPrimary, RoundedCornerShape(6.dp))
                                    .clickable { isArpPreviewPlaying = !isArpPreviewPlaying }
                                    .testTag("pr_arp_preview_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(if (isArpPreviewPlaying) "STOP PREVIEW" else "LIVE PREVIEW", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color.White)
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .sizeIn(minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(visuals.statusWarning)
                                    .clickable {
                                        isArpPreviewPlaying = false
                                        val (updated, newSel) = PatternBankUtils.applyArp(notes, selectedNoteKeys, arpConfig, lengthSteps)
                                        onCommitNotes(updated)
                                        selectedNoteKeys = newSel
                                        showArpPanel = false
                                    }
                                    .testTag("pr_arp_commit_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("APPLY ARP", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Black, fontSize = 10.sp, color = Color.Black)
                            }
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable {
                                        isArpPreviewPlaying = false
                                        showArpPanel = false
                                    }
                                    .padding(horizontal = 8.dp)
                                    .testTag("pr_arp_cancel_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("CLOSE", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = Color.White)
                            }
                        }
                    }
                }
            }

            // 4. [3] COLLECTIVE / SINGLE FL STUDIO SHIFT + VELOCITY + LEN INSPECTOR STRIP (only when VEL lane toggled)
            if (showVelocityLane) {
                Surface(
                    color = visuals.bgPopup,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, visuals.statusWarning.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pr_shift_velocity_strip")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val targetNote = primarySelectedNote
                            ?: visibleNotes.lastOrNull()
                            ?: notes.firstOrNull()
                        val effectiveTargets = if (batchTargets.isNotEmpty()) {
                            batchTargets
                        } else {
                            targetNote?.let { setOf(it.noteKey()) } ?: emptySet()
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val padName = targetNote?.let { pads[it.padIndex]?.name ?: "PAD ${it.padIndex + 1}" } ?: "NO NOTE SELECTED"
                            val shiftPct = targetNote?.let { (it.shift * 100f).roundToInt() } ?: 0
                            val shiftStr = if (shiftPct > 0) "+${shiftPct}%" else "${shiftPct}%"
                            val scopePrefix = if (effectiveTargets.size > 1) {
                                "${effectiveTargets.size} NOTAS"
                            } else if (targetNote != null) {
                                "${padSymbolLabel(targetNote.padIndex)} $padName"
                            } else {
                                ""
                            }

                            Text(
                                text = if (targetNote != null) {
                                    "$scopePrefix • SHIFT $shiftStr • VEL ${(targetNote.velocity * 100).roundToInt()}%"
                                } else "TAP A NOTE TO ADJUST FL SHIFT & VELOCITY",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = visuals.statusWarning
                            )

                            if (targetNote != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    // [3] +70% HI-HAT DELAY QUICK PRESET (batch if > 1 selected)
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                            .clickable {
                                                val updated = PatternBankUtils.applyBatchShift(notes, effectiveTargets, 0.70f)
                                                onCommitNotes(updated)
                                            }
                                            .testTag("pr_shift_70_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(if (abs(targetNote.shift - 0.70f) < 0.03f) visuals.statusWarning else visuals.bgPrimary)
                                                .border(1.dp, visuals.statusWarning, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "+70%",
                                                fontFamily = HelveticaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = if (abs(targetNote.shift - 0.70f) < 0.03f) Color.Black else visuals.statusWarning
                                            )
                                        }
                                    }

                                    // [3] 0% RESET QUICK BUTTON (batch if > 1 selected)
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clickable {
                                                val updated = PatternBankUtils.applyBatchShift(notes, effectiveTargets, 0.0f)
                                                onCommitNotes(updated)
                                            }
                                            .testTag("pr_shift_0_btn"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(visuals.bgPrimary)
                                                .border(1.dp, visuals.borderColor, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "0%",
                                                fontFamily = HelveticaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = visuals.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (targetNote != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // FL Studio Micro-Timing SHIFT Knob (-50% early to +75% late)
                                ParamKnob(
                                    paramId = -1,
                                    label = "FL SHIFT",
                                    valueRange = -0.50f..0.75f,
                                    initial = targetNote.shift,
                                    defaultValue = 0.0f,
                                    displayFormatter = { v ->
                                        val pct = (v * 100f).roundToInt()
                                        if (pct > 0) "+${pct}%" else "${pct}%"
                                    },
                                    accentColor = visuals.statusWarning,
                                    sizeDp = 46.dp,
                                    modifier = Modifier.testTag("pr_shift_knob"),
                                    onCustomChange = { sh ->
                                        notes.forEach { n ->
                                            if (n.noteKey() in effectiveTargets && n.pitchOffset == 0) {
                                                NativeEngine.setStepShift(n.padIndex, n.tick, sh)
                                            }
                                        }
                                    },
                                    onValueChangeFinished = { sh ->
                                        val updated = PatternBankUtils.applyBatchShift(notes, effectiveTargets, sh)
                                        onCommitNotes(updated)
                                    }
                                )

                                // Velocity Knob (0.10..1.00)
                                ParamKnob(
                                    paramId = -1,
                                    label = "VEL",
                                    valueRange = 0.10f..1.0f,
                                    initial = targetNote.velocity,
                                    defaultValue = 0.95f,
                                    displayFormatter = { v -> "${(v * 100f).roundToInt()}%" },
                                    accentColor = visuals.accentPrimary,
                                    sizeDp = 46.dp,
                                    modifier = Modifier.testTag("pr_vel_knob"),
                                    onCustomChange = { vel ->
                                        notes.forEach { n ->
                                            if (n.noteKey() in effectiveTargets && n.pitchOffset == 0) {
                                                NativeEngine.setStepExtended(
                                                    n.padIndex,
                                                    n.tick,
                                                    true,
                                                    vel,
                                                    n.shift,
                                                    n.durationTicks
                                                )
                                            }
                                        }
                                    },
                                    onValueChangeFinished = { vel ->
                                        val updated = PatternBankUtils.applyBatchVelocity(notes, effectiveTargets, vel)
                                        onCommitNotes(updated)
                                    }
                                )

                                // Gate Duration Stepper
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "LEN (${targetNote.durationTicks}/32)",
                                        fontFamily = HelveticaFontFamily,
                                        fontSize = 7.sp,
                                        color = visuals.textSecondary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                .clickable {
                                                    val updated = PatternBankUtils.applyBatchDurationDelta(notes, effectiveTargets, -1, lengthSteps)
                                                    onCommitNotes(updated)
                                                }
                                                .testTag("pr_len_dec"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(visuals.bgPrimary)
                                                    .border(1.dp, visuals.borderColor, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("-", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = visuals.textPrimary)
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                                .clickable {
                                                    val updated = PatternBankUtils.applyBatchDurationDelta(notes, effectiveTargets, +1, lengthSteps)
                                                    onCommitNotes(updated)
                                                }
                                                .testTag("pr_len_inc"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(visuals.bgPrimary)
                                                    .border(1.dp, visuals.borderColor, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("+", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = visuals.textPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. KOALA BOTTOM BAR: [✏️] [VEL] [🎲] | [SNAP: 1/16 ▲] | [UNDO] [REDO]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(visuals.bgPanelDeep)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(if (isPencilMode) visuals.accentPrimary else Color.Transparent)
                            .clickable { isPencilMode = !isPencilMode }
                            .testTag("pr_tool_pencil"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Pencil Tool",
                            tint = if (isPencilMode) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(48.dp).background(Color.White.copy(alpha = 0.2f)))
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(if (isSlideMode) visuals.accentSecondary else Color.Transparent)
                            .clickable {
                                if (selectedNoteKeys.isNotEmpty()) {
                                    val updated = notes.map { n ->
                                        if (n.noteKey() in selectedNoteKeys) n.copy(isSlide = !n.isSlide) else n
                                    }
                                    onCommitNotes(updated)
                                } else {
                                    isSlideMode = !isSlideMode
                                }
                            }
                            .testTag("pr_tool_slide"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "SLD",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isSlideMode) Color.Black else Color.White
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(48.dp).background(Color.White.copy(alpha = 0.2f)))
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(if (showVelocityLane) visuals.accentPrimary else Color.Transparent)
                            .clickable { showVelocityLane = !showVelocityLane }
                            .testTag("pr_tool_vel"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "VEL",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (showVelocityLane) Color.Black else Color.White
                        )
                    }
                    Box(modifier = Modifier.width(1.dp).height(48.dp).background(Color.White.copy(alpha = 0.2f)))
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable {
                                onCommitNotes(PatternBankUtils.applyHumanize(notes))
                            }
                            .testTag("pr_tool_humanize"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Casino,
                            contentDescription = "Humanize Dice",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // [ SNAP: 1/16 / NONE ▲ ]
                Box(modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.bgPanelDeep)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            .clickable { showSnapMenu = true }
                            .padding(horizontal = 8.dp)
                            .testTag("pr_btn_snap"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "SNAP: ${snapGrid.label}",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = visuals.accentPrimary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Snap Grid",
                                tint = visuals.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSnapMenu,
                        onDismissRequest = { showSnapMenu = false },
                        modifier = Modifier.background(visuals.bgPopup)
                    ) {
                        SnapGrid.values().forEach { grid ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = grid.label,
                                        fontFamily = HelveticaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (grid == snapGrid) visuals.accentPrimary else visuals.textPrimary
                                    )
                                },
                                modifier = Modifier.testTag("pr_snap_opt_${grid.name}"),
                                onClick = {
                                    snapGrid = grid
                                    showSnapMenu = false
                                }
                            )
                        }
                    }
                }

                // [ UNDO | REDO ]
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(visuals.bgPanelDeep)
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
                            .clickable(enabled = canUndo) { onUndo() }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_undo"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Undo",
                                tint = if (canUndo) Color.White else visuals.textSecondary.copy(alpha = 0.55f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "UNDO",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (canUndo) Color.White else visuals.textSecondary.copy(alpha = 0.55f)
                            )
                        }
                    }
                    Box(modifier = Modifier.width(1.dp).height(48.dp).background(Color.White.copy(alpha = 0.2f)))
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 52.dp, minHeight = 48.dp)
                            .clickable(enabled = canRedo) { onRedo() }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_redo"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "REDO",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (canRedo) Color.White else visuals.textSecondary.copy(alpha = 0.55f)
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Redo",
                                tint = if (canRedo) Color.White else visuals.textSecondary.copy(alpha = 0.55f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Per-Track / Per-Pad compact Shift Mini Pop-up (-100%..+100%)
    trackShiftPopupPad?.let { shiftPadIdx ->
        val pitchFilter = trackShiftPopupPitch
        val curPct = PatternBankUtils.trackShiftPercent(notes, shiftPadIdx, pitchFilter)
        var sliderVal by remember(shiftPadIdx, pitchFilter, curPct) { mutableFloatStateOf(curPct / 100f) }
        val targetCount = notes.count { it.padIndex == shiftPadIdx && (pitchFilter == null || it.pitchOffset == pitchFilter) }
        val titleText = if (pitchFilter != null) {
            "SHIFT ${padSymbolLabel(shiftPadIdx)} P${if (pitchFilter >= 0) "+$pitchFilter" else "$pitchFilter"}"
        } else {
            "SHIFT %02d • %s".format(shiftPadIdx + 1, pads[shiftPadIdx]?.name ?: "PAD")
        }
        AnchoredMiniPopup(
            title = titleText,
            accentColor = visuals.statusWarning,
            testTag = "pr_track_shift_popup",
            minWidthDp = 240,
            maxWidthDp = 290,
            onDismiss = {
                trackShiftPopupPad = null
                trackShiftPopupPitch = null
            }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pctDisplay = (sliderVal * 100f).roundToInt()
                    Text(
                        text = if (pctDisplay > 0) "+${pctDisplay}%" else "${pctDisplay}%",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                        color = visuals.statusWarning
                    )
                    Text(
                        text = "$targetCount notas",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 9.sp,
                        color = visuals.textSecondary
                    )
                }
                Slider(
                    value = sliderVal,
                    onValueChange = { sliderVal = it },
                    onValueChangeFinished = {
                        val updated = PatternBankUtils.applyTrackShift(
                            allNotes = notes,
                            padIndex = shiftPadIdx,
                            shiftNorm = sliderVal,
                            lengthSteps = lengthSteps,
                            pitchOffsetFilter = pitchFilter
                        )
                        onCommitNotes(updated)
                    },
                    valueRange = -1.0f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = visuals.statusWarning,
                        activeTrackColor = visuals.statusWarning,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.testTag("pr_track_shift_slider")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(-0.50f, -0.25f, 0.0f, 0.25f, 0.50f, 0.70f, 1.0f).forEach { preset ->
                        val pPct = (preset * 100f).roundToInt()
                        val label = if (pPct > 0) "+${pPct}%" else "${pPct}%"
                        val isActive = abs(sliderVal - preset) < 0.03f
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isActive) visuals.statusWarning else visuals.bgPrimary)
                                .border(1.dp, if (isActive) visuals.statusWarning else visuals.borderColor, RoundedCornerShape(6.dp))
                                .clickable {
                                    sliderVal = preset
                                    val updated = PatternBankUtils.applyTrackShift(
                                        allNotes = notes,
                                        padIndex = shiftPadIdx,
                                        shiftNorm = preset,
                                        lengthSteps = lengthSteps,
                                        pitchOffsetFilter = pitchFilter
                                    )
                                    onCommitNotes(updated)
                                }
                                .padding(horizontal = 6.dp)
                                .testTag("pr_track_shift_preset_$pPct"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (isActive) Color.Black else Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingGlassBtn(
    label: String,
    tag: String,
    accent: Color,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
            .background(visuals.bgPanelElevated)
            .border(1.dp, visuals.borderColor, RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
            .clickable { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.SemiBold,
            fontSize = 9.sp,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun GroupBarButton(
    label: String,
    tag: String,
    accent: Color,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable { onClick() }
            .padding(horizontal = 2.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent, RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontFamily = visuals.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun KoalaNoteContextBubble(
    showExtra: Boolean,
    onToggleExtra: () -> Unit,
    onLegato: () -> Unit,
    onReverse: () -> Unit,
    on200: () -> Unit,
    on50: () -> Unit,
    onRepeat: () -> Unit,
    onDelete: () -> Unit,
    onShiftPlus70: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
            val path = Path().apply {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, visuals.bgPopup)
        }

        Surface(
            color = visuals.bgPopup,
            shape = RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)),
            border = androidx.compose.foundation.BorderStroke(1.dp, visuals.borderColor),
            shadowElevation = 8.dp
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically
            ) {
                BubbleActionItem(
                    label = if (showExtra) ">" else "<",
                    tag = "pr_ctx_more",
                    onClick = onToggleExtra
                )
                if (showExtra) {
                    BubbleDivider()
                    BubbleActionItem(label = "+70%", tag = "pr_ctx_shift70", onClick = onShiftPlus70)
                    BubbleDivider()
                    BubbleActionItem(label = "DEL", tag = "pr_ctx_delete", onClick = onDelete)
                }
                BubbleDivider()
                BubbleActionItem(label = "LEGATO", tag = "pr_ctx_legato", onClick = onLegato)
                BubbleDivider()
                BubbleActionItem(label = "REVERSE", tag = "pr_ctx_reverse", onClick = onReverse)
                BubbleDivider()
                BubbleActionItem(label = "200%", tag = "pr_ctx_200", onClick = on200)
                BubbleDivider()
                BubbleActionItem(label = "50%", tag = "pr_ctx_50", onClick = on50)
                BubbleDivider()
                BubbleActionItem(label = "REPEAT", tag = "pr_ctx_repeat", onClick = onRepeat)
            }
        }
    }
}

@Composable
private fun BubbleActionItem(
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = visuals.accentSecondary,
            maxLines = 1
        )
    }
}

@Composable
private fun BubbleDivider() {
    val visuals = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(visuals.borderColor)
    )
}

@Composable
fun MiniKeyboardGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val numWhite = 6
        val keyW = size.width / numWhite.toFloat()
        for (i in 0 until numWhite) {
            drawRect(
                color = Color.White,
                topLeft = Offset(i * keyW + 0.5.dp.toPx(), 0f),
                size = Size(keyW - 1.dp.toPx(), size.height)
            )
        }
        val blackPositions = listOf(0, 1, 3, 4)
        blackPositions.forEach { pos ->
            val bx = (pos + 0.68f) * keyW
            drawRect(
                color = Color(0xFF1A1418),
                topLeft = Offset(bx, 0f),
                size = Size(keyW * 0.64f, size.height * 0.62f)
            )
        }
    }
}

internal fun computeResizedNoteDurationTicks(
    startTick: Int,
    initialDurationTicks: Int,
    rawDeltaSteps: Float,
    snapGrid: SnapGrid,
    lengthSteps: Int,
    zoomX: Float = 1f
): Int {
    val maxDuration = (lengthSteps * 2 - startTick).coerceAtLeast(1)
    val rawDeltaTicks = rawDeltaSteps * 2f
    val snapTicks = snapGrid.effectiveStepIncrement(zoomX) * 2f
    val targetTicks = if (snapGrid.isFree || snapTicks <= 0.01f) {
        (initialDurationTicks + rawDeltaTicks).roundToInt()
    } else {
        val snappedDelta = (rawDeltaTicks / snapTicks).roundToInt() * snapTicks
        (initialDurationTicks + snappedDelta).roundToInt()
    }
    return targetTicks.coerceIn(1, maxDuration)
}

/**
 * Computes the updated scroll offset after zooming from [oldZoom] to [newZoom]
 * so that the content coordinate [centroidContentPx] (the midpoint between the
 * user's two fingers) stays anchored at the exact same screen pixel.
 */
internal fun computeFocalZoomScroll(
    oldScrollPx: Int,
    centroidContentPx: Float,
    oldZoom: Float,
    newZoom: Float,
    maxScrollPx: Int
): Int {
    if (oldZoom <= 0.0001f || newZoom <= 0.0001f || !centroidContentPx.isFinite()) {
        return oldScrollPx.coerceIn(0, maxScrollPx.coerceAtLeast(0))
    }
    val screenPos = centroidContentPx - oldScrollPx
    val ratio = newZoom / oldZoom
    val scaledCentroid = centroidContentPx * ratio
    val targetScroll = (scaledCentroid - screenPos).roundToInt()
    return targetScroll.coerceIn(0, maxScrollPx.coerceAtLeast(0))
}

