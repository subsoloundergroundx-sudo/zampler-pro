package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.audio.ConsolidationMode
import com.example.audio.MasterExportFormat
import com.example.audio.MasterRecorderConfig
import com.example.audio.RenderDestination
import com.example.project.PatternSlotConfig
import com.example.project.SequenceNote
import com.example.project.TimelineAutomationClip
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.round

@Composable
fun SequencerView(
    patternBank: List<PatternSlotConfig>,
    activePatternIndex: Int,
    bpm: Float,
    isPlaying: Boolean,
    isRecording: Boolean,
    metronomeEnabled: Boolean,
    playheadStepFloat: Float,
    canUndo: Boolean,
    isCompactHeight: Boolean = false,
    onSelectPattern: (Int) -> Unit,
    onUpdatePatternSlot: (Int, PatternSlotConfig, Boolean) -> Unit,
    onOpenPianoRoll: () -> Unit,
    onUndo: () -> Unit,
    onClearActivePattern: () -> Unit,
    onChangeLength: (Int) -> Unit,
    onTogglePlay: () -> Unit,
    onToggleRecord: () -> Unit,
    onToggleMetronome: () -> Unit,
    onBpmChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    isMasterRecording: Boolean = false,
    masterRecorderConfig: MasterRecorderConfig = MasterRecorderConfig(),
    masterExportFormat: MasterExportFormat = MasterExportFormat.WAV_16,
    onUpdateMasterRecorderConfig: ((MasterRecorderConfig) -> Unit)? = null,
    onSelectMasterExportFormat: ((MasterExportFormat) -> Unit)? = null,
    onStartMasterRec: ((MasterRecorderConfig) -> Unit)? = null,
    onStopMasterRecAndExport: ((MasterExportFormat) -> Unit)? = null,
    onRenderPattern: ((slotIdx: Int, mode: ConsolidationMode, dest: RenderDestination) -> Unit)? = null,
    onRequestConsolidateToPad: ((slotIdx: Int) -> Unit)? = null,
    isPatternDragActive: Boolean = false,
    draggingPatternIndex: Int? = null,
    highlightedPatternIndex: Int? = null,
    onPatternSlotBoundsChanged: ((Int, Rect) -> Unit)? = null,
    onPatternDragStart: ((Int, Offset) -> Unit)? = null,
    onPatternDragMove: ((Int, Offset) -> Unit)? = null,
    onPatternDragEnd: ((Int) -> Unit)? = null,
    patternAutoClips: List<TimelineAutomationClip> = emptyList(),
    playheadBeat: Float = -1f,
    patternInputMode: Int = 0, // 0 = PAD (Piano Pad), 1 = ROLL (Piano Roll)
    onSetPatternInputMode: ((Int) -> Unit)? = null,
    onUpdateAutoClip: ((TimelineAutomationClip) -> Unit)? = null,
    onDeleteAutoClip: ((String) -> Unit)? = null,
    isEditMode: Boolean = false,
    blockOrder: List<Int> = DEFAULT_SEQ_BLOCK_ORDER,
    onReorderBlock: ((srcBlockIndex: Int, targetVisualPos: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val visuals = LocalPadForgeVisuals.current
    val clipboardManager = LocalClipboardManager.current
    val localSlotBounds = remember { mutableStateMapOf<Int, Rect>() }

    // 3 pages covering 24 pattern slots in 6x2 ("Casinha"): [0..11], [8..19], [12..23]
    val pageOffsets = remember { listOf(0, 8, 12) }
    var bankPage by remember { mutableIntStateOf(0) }
    var showLengthMenu by remember { mutableStateOf(false) }
    var showTempoDialog by remember { mutableStateOf(false) }
    var showMasterRecDialog by remember { mutableStateOf(false) }
    var showJsonDialog by remember { mutableStateOf(false) }
    var jsonText by remember { mutableStateOf("") }
    var contextPatternIndex by remember { mutableStateOf<Int?>(null) }
    var copiedSlot by remember { mutableStateOf<PatternSlotConfig?>(null) }
    var showMergeDialog by remember { mutableStateOf(false) }
    var mergeSelectedIndices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var selectedAutoClipId by remember(activePatternIndex) { mutableStateOf<String?>(null) }
    // Timeline-style GPU-only pinch-zoom for Sequencer Pattern Bank (zero relayout while pinching!)
    var bankHeightScale by remember { mutableFloatStateOf(1.0f) }
    var bankPinchPreviewY by remember { mutableFloatStateOf(1.0f) }

    val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
    val lengthSteps = activeSlot.lengthSteps.coerceIn(4, PatternBankUtils.MAX_STEPS)
    val smoothPlayheadStepState = rememberSmoothPlayheadStep(
        isPlaying = isPlaying,
        fallbackStep = playheadStepFloat,
        lengthSteps = lengthSteps,
        bpm = bpm
    )
    val activePatternAutos = remember(patternAutoClips, activePatternIndex) {
        patternAutoClips.filter { it.patternIndex == activePatternIndex }
    }
    val selectedAutoClip = activePatternAutos.firstOrNull { it.clipId == selectedAutoClipId }
        ?: activePatternAutos.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sequencer_view"),
        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)
    ) {
        // 1. ENLARGED "CASINHA" PATTERN BLOCKS BANK (central transport bar moved to TopBar floating popup)
        Surface(
            color = visuals.bgPanelDeep,
            shape = RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(6.dp)),
            border = BorderStroke(1.dp, visuals.borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    if (bankPinchPreviewY != 1f) {
                        scaleY = bankPinchPreviewY
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                }
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var isPinching = false
                        var startScale = bankHeightScale
                        var targetScale = bankHeightScale
                        while (true) {
                            val evt = awaitPointerEvent(PointerEventPass.Initial)
                            val pressedCount = evt.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                val rawZoom = evt.calculateZoom()
                                if (rawZoom.isFinite() && kotlin.math.abs(rawZoom - 1f) > 0.004f) {
                                    if (!isPinching) {
                                        isPinching = true
                                        startScale = bankHeightScale
                                        targetScale = startScale
                                        com.example.core.PerformanceScheduler.setHeavyGestureActive(true)
                                    }
                                    targetScale = (targetScale * rawZoom.coerceIn(0.84f, 1.20f)).coerceIn(0.82f, 1.48f)
                                    bankPinchPreviewY = (targetScale / startScale.coerceAtLeast(0.5f)).coerceIn(0.65f, 1.7f)
                                    evt.changes.forEach { if (it.pressed) it.consume() }
                                }
                            } else if (pressedCount == 0) {
                                if (isPinching) {
                                    bankPinchPreviewY = 1f
                                    bankHeightScale = targetScale
                                    com.example.core.PerformanceScheduler.setHeavyGestureActive(false)
                                }
                                break
                            }
                        }
                    }
                }
                .testTag("seq_pattern_bank")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 0.dp, vertical = if (isCompactHeight) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Previous page arrow (<) (>= 48dp)
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            bankPage = (bankPage - 1 + pageOffsets.size) % pageOffsets.size
                        }
                        .testTag("seq_bank_prev"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronLeft,
                        contentDescription = "Previous Pattern Page",
                        tint = visuals.textPrimary.copy(alpha = if (bankPage == 0) 0.4f else 0.9f),
                        modifier = Modifier.size(26.dp)
                    )
                }

                // 2 rows x 6 columns = 12 visible Pattern Blocks (enlarged for touch precision)
                BoxWithConstraints(
                    modifier = Modifier.weight(1f)
                ) {
                    val fits6Cols = maxWidth >= 298.dp
                    val baseIndex = pageOffsets[bankPage]
                    val gridContent = @Composable {
                        Column(
                            modifier = if (fits6Cols) Modifier.fillMaxWidth() else Modifier.width(310.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            for (r in 0 until 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    for (c in 0 until 6) {
                                        val visualPos = (baseIndex + (r * 6 + c)).coerceIn(0, 23)
                                        val slotIdx = blockOrder.getOrElse(visualPos) { visualPos }.coerceIn(0, 23)
                                        val slot = patternBank.getOrElse(slotIdx) { PatternSlotConfig(slotIdx) }
                                        val isActive = (slotIdx == activePatternIndex)
                                        val hasNotes = slot.notes.isNotEmpty()
                                        val isDragSrc = (draggingPatternIndex == slotIdx)
                                        val isDropHovered = isPatternDragActive && (highlightedPatternIndex == slotIdx) && !isDragSrc

                                        PatternBlockTile(
                                            slot = slot,
                                            isActive = isActive,
                                            hasNotes = hasNotes,
                                            isPlaying = isPlaying && isActive,
                                            playheadStepState = smoothPlayheadStepState,
                                            isCompactHeight = isCompactHeight,
                                            heightScale = bankHeightScale,
                                            isDropTargetAvailable = (isPatternDragActive || isEditMode) && !isDragSrc,
                                            isDropHovered = isDropHovered,
                                            isBeingDragged = isDragSrc,
                                            modifier = (if (fits6Cols) {
                                                Modifier
                                                    .weight(1f)
                                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            } else {
                                                Modifier
                                                    .width(50.dp)
                                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            }).onGloballyPositioned { coords ->
                                                val rect = coords.boundsInRoot()
                                                localSlotBounds[slotIdx] = rect
                                                onPatternSlotBoundsChanged?.invoke(slotIdx, rect)
                                            },
                                            onTap = {
                                                if (!isEditMode && slotIdx != activePatternIndex) {
                                                    onSelectPattern(slotIdx)
                                                }
                                            },
                                            onDoubleTap = {
                                                if (!isEditMode) {
                                                    if (slotIdx != activePatternIndex) {
                                                        onSelectPattern(slotIdx)
                                                    }
                                                    onSetPatternInputMode?.invoke(1)
                                                    onOpenPianoRoll()
                                                }
                                            },
                                            onLongPress = {
                                                if (!isEditMode) contextPatternIndex = slotIdx
                                            },
                                            onStartDrag = { localPos ->
                                                val rBounds = localSlotBounds[slotIdx] ?: Rect.Zero
                                                val rootPt = Offset(rBounds.left + localPos.x, rBounds.top + localPos.y)
                                                onPatternDragStart?.invoke(slotIdx, rootPt)
                                            },
                                            onMoveDrag = { localPos ->
                                                val rBounds = localSlotBounds[slotIdx] ?: Rect.Zero
                                                val rootPt = Offset(rBounds.left + localPos.x, rBounds.top + localPos.y)
                                                onPatternDragMove?.invoke(slotIdx, rootPt)
                                            },
                                            onEndDrag = {
                                                if (isEditMode && highlightedPatternIndex != null && onReorderBlock != null) {
                                                    val targetPos = blockOrder.indexOf(highlightedPatternIndex).takeIf { it >= 0 } ?: visualPos
                                                    onReorderBlock(slotIdx, targetPos)
                                                }
                                                onPatternDragEnd?.invoke(slotIdx)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (fits6Cols) {
                        gridContent()
                    } else {
                        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
                            gridContent()
                        }
                    }
                }

                // Next page arrow (>) (>= 48dp)
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            bankPage = (bankPage + 1) % pageOffsets.size
                        }
                        .testTag("seq_bank_next"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = "Next Pattern Page",
                        tint = visuals.textPrimary.copy(alpha = 0.9f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // 2. SEQUENCE TOOLBAR ABOVE PADS: [PAD | ROLL] [UNDO] [CLEAR] [1 BAR ▼]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Two-option switcher: Piano Pad (PAD) | Piano Roll (ROLL)
            Row(
                modifier = Modifier
                    .weight(1.45f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .background(visuals.bgPanelDeep)
                    .border(1.dp, visuals.borderColor, RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
            ) {
                val padSelected = patternInputMode == 0
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(if (padSelected) visuals.accentPrimary else Color.Transparent)
                        .clickable { onSetPatternInputMode?.invoke(0) }
                        .testTag("seq_btn_piano_pad"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PAD",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (padSelected) visuals.onAccentPrimary else visuals.textPrimary,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(visuals.borderColor)
                )
                val rollSelected = patternInputMode == 1
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(if (rollSelected) visuals.accentPrimary else Color.Transparent)
                        .clickable {
                            onSetPatternInputMode?.invoke(1)
                            onOpenPianoRoll()
                        }
                        .testTag("seq_btn_piano_roll"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ROLL",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = if (rollSelected) visuals.onAccentPrimary else visuals.textPrimary,
                        maxLines = 1
                    )
                }
            }

            // [ UNDO ] (>= 48dp)
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .background(visuals.bgPanel)
                    .border(
                        1.dp,
                        if (canUndo) visuals.borderColor else visuals.borderColor.copy(alpha = 0.45f),
                        RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp))
                    )
                    .clickable(enabled = canUndo) { onUndo() }
                    .testTag("seq_btn_undo"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "UNDO",
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (canUndo) visuals.textPrimary else visuals.textSecondary.copy(alpha = 0.45f),
                    maxLines = 1
                )
            }

            // [ CLEAR ] (theme-aware secondary action, >= 48dp)
            Box(
                modifier = Modifier
                    .weight(0.9f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .background(visuals.bgPanelElevated)
                    .border(1.dp, visuals.accentSecondary.copy(alpha = 0.7f), RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                    .clickable { onClearActivePattern() }
                    .testTag("seq_btn_clear"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CLEAR",
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = visuals.accentSecondary,
                    maxLines = 1
                )
            }

            // [ 1 BAR ▼ ] (theme-aware dropdown, >= 48dp)
            Box(modifier = Modifier.weight(0.95f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                        .background(visuals.bgPanelElevated)
                        .border(1.dp, visuals.accentPrimary.copy(alpha = 0.65f), RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                        .clickable { showLengthMenu = true }
                        .padding(horizontal = 4.dp)
                        .testTag("seq_btn_length"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = PatternBankUtils.barLabelForLength(lengthSteps),
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = visuals.accentPrimary,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Pattern Bars",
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
                                    fontFamily = visuals.bodyFont,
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
        }

        // 3. EMBEDDED PATTERN-EXCLUSIVE AUTO CLIP EDITOR (shown when active pattern owns auto clips)
        if (activePatternAutos.isNotEmpty() && selectedAutoClip != null && onUpdateAutoClip != null) {
            if (activePatternAutos.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    activePatternAutos.forEach { clip ->
                        val sel = clip.clipId == selectedAutoClip.clipId
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (sel) visuals.accentSecondary else visuals.bgPanel)
                                .border(1.dp, if (sel) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(4.dp))
                                .clickable { selectedAutoClipId = clip.clipId }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = clip.name.take(12),
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (sel) visuals.onAccentSecondary else visuals.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            EmbeddedAutoClipEditor(
                clip = selectedAutoClip,
                bpm = bpm,
                playheadBeat = if (isPlaying) playheadBeat else -1f,
                activePatternIndex = activePatternIndex,
                onUpdateClip = onUpdateAutoClip,
                onDeleteClip = if (onDeleteAutoClip != null) {
                    { onDeleteAutoClip(selectedAutoClip.clipId) }
                } else null
            )
        }
    }

    // BPM / Swing / Presets Dialog (tapped from BPM pill)
    if (showTempoDialog) {
        TempoAndGrooveDialog(
            initialBpm = bpm,
            onBpmChanged = onBpmChanged,
            onLoadPreset = { presetId ->
                if (NativeEngine.isAvailable) {
                    NativeEngine.loadPresetPattern(presetId)
                    val notes = PatternBankUtils.captureEngineNotes()
                    onUpdatePatternSlot(
                        activePatternIndex,
                        activeSlot.copy(lengthSteps = 16, notes = notes),
                        true
                    )
                }
                showTempoDialog = false
                Toast.makeText(context, "Pattern preset loaded", Toast.LENGTH_SHORT).show()
            },
            onOpenJsonSync = {
                showTempoDialog = false
                jsonText = NativeEngine.exportPatternJson()
                showJsonDialog = true
            },
            onDismiss = { showTempoDialog = false }
        )
    }

    // Pattern Block ("Casinha") Long-Press Minimized Floating Pop-Up
    contextPatternIndex?.let { slotIdx ->
        val slot = patternBank.getOrElse(slotIdx) { PatternSlotConfig(slotIdx) }
        AnchoredMiniPopup(
            title = "PAT ${slotIdx + 1}",
            subtitle = PatternBankUtils.barLabelForLength(slot.lengthSteps),
            accentColor = visuals.accentPrimary,
            testTag = "seq_pattern_mini_popup",
            minWidthDp = 196,
            maxWidthDp = 240,
            onDismiss = { contextPatternIndex = null }
        ) {
            Column(
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                BlockMenuAction("OPEN PIANO ROLL", accent = visuals.accentPrimary) {
                    onSelectPattern(slotIdx)
                    contextPatternIndex = null
                    onOpenPianoRoll()
                }
                if (slot.lengthSteps < PatternBankUtils.MAX_STEPS) {
                    BlockMenuAction("DOUBLE (×2 DENTRO)", accent = visuals.statusWarning) {
                        val doubled = PatternBankUtils.doublePatternSlot(slot)
                        onUpdatePatternSlot(slotIdx, doubled, true)
                        onSelectPattern(slotIdx)
                        contextPatternIndex = null
                        Toast.makeText(
                            context,
                            "Pattern ${slotIdx + 1} -> ${PatternBankUtils.barLabelForLength(doubled.lengthSteps)}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                BlockMenuAction("COPY PATTERN") {
                    copiedSlot = slot
                    contextPatternIndex = null
                    Toast.makeText(context, "Copied Pattern ${slotIdx + 1}", Toast.LENGTH_SHORT).show()
                }
                if (copiedSlot != null) {
                    BlockMenuAction("PASTE HERE") {
                        val src = copiedSlot!!
                        onUpdatePatternSlot(slotIdx, src.copy(index = slotIdx), true)
                        onSelectPattern(slotIdx)
                        contextPatternIndex = null
                    }
                }
                BlockMenuAction("DUPLICATE -> EMPTY", accent = visuals.statusPositive) {
                    val nextEmpty = PatternBankUtils.findNextEmptySlotIndex(patternBank, slotIdx)
                    if (nextEmpty != null) {
                        onUpdatePatternSlot(nextEmpty, slot.copy(index = nextEmpty), true)
                        onSelectPattern(nextEmpty)
                        Toast.makeText(context, "Duplicated to Pattern ${nextEmpty + 1}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No empty pattern slots available", Toast.LENGTH_SHORT).show()
                    }
                    contextPatternIndex = null
                }
                BlockMenuAction("MERGE PATTERNS", accent = visuals.accentSecondary) {
                    mergeSelectedIndices = listOf(slotIdx)
                    contextPatternIndex = null
                    showMergeDialog = true
                }
                if (onRenderPattern != null) {
                    BlockMenuAction(
                        label = "EXPORT RAW",
                        accent = visuals.statusWarning,
                        testTag = "seq_ctx_render_raw"
                    ) {
                        contextPatternIndex = null
                        onRenderPattern(slotIdx, ConsolidationMode.RAW, RenderDestination.ExternalExport)
                    }
                    BlockMenuAction(
                        label = "EXPORT WITH FX",
                        accent = visuals.statusPositive,
                        testTag = "seq_ctx_render_fx"
                    ) {
                        contextPatternIndex = null
                        onRenderPattern(slotIdx, ConsolidationMode.WITH_FX, RenderDestination.ExternalExport)
                    }
                }
                if (onRequestConsolidateToPad != null) {
                    BlockMenuAction(
                        label = "CONSOLIDAR NO PAD",
                        accent = visuals.accentPrimary,
                        testTag = "seq_ctx_consolidate_pad"
                    ) {
                        contextPatternIndex = null
                        onRequestConsolidateToPad(slotIdx)
                    }
                }
                BlockMenuAction("BOOM-BAP PRESET") {
                    NativeEngine.loadPresetPattern(0)
                    val notes = PatternBankUtils.captureEngineNotes()
                    onUpdatePatternSlot(slotIdx, PatternSlotConfig(slotIdx, 16, notes), true)
                    onSelectPattern(slotIdx)
                    contextPatternIndex = null
                }
                BlockMenuAction("CLEAR PAT ${slotIdx + 1}", accent = visuals.accentRecord) {
                    onUpdatePatternSlot(slotIdx, PatternSlotConfig(slotIdx, slot.lengthSteps, emptyList()), true)
                    contextPatternIndex = null
                }
            }
        }
    }

    // Multi-Pattern Sequential Merge Dialog ("Juntar patterns em um só")
    if (showMergeDialog) {
        val totalMergeSteps = mergeSelectedIndices.sumOf { idx ->
            patternBank.getOrNull(idx)?.lengthSteps?.coerceIn(8, PatternBankUtils.MAX_STEPS) ?: 16
        }.coerceIn(0, PatternBankUtils.MAX_STEPS)

        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            containerColor = visuals.bgPopup,
            title = {
                Column {
                    Text(
                        text = "JUNTAR PATTERNS (${mergeSelectedIndices.size} SEL)",
                        fontFamily = visuals.titleFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = visuals.accentPrimary
                    )
                    Text(
                        text = if (mergeSelectedIndices.isEmpty()) "Selecione os blocos na ordem desejada"
                        else "Total: ${PatternBankUtils.barLabelForLength(totalMergeSteps)} (máx 16 BARS)",
                        fontFamily = visuals.bodyFont,
                        fontSize = 9.sp,
                        color = visuals.textSecondary
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (r in 0 until 6) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 4) {
                                val idx = r * 4 + c
                                val slot = patternBank.getOrElse(idx) { PatternSlotConfig(idx) }
                                val orderNum = mergeSelectedIndices.indexOf(idx)
                                val isSel = orderNum >= 0
                                val hasNotes = slot.notes.isNotEmpty()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                isSel -> visuals.accentPrimary
                                                hasNotes -> visuals.accentPrimary.copy(alpha = 0.24f)
                                                else -> visuals.bgPanelDeep
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (isSel) visuals.textPrimary else visuals.borderColor,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            mergeSelectedIndices = if (isSel) {
                                                mergeSelectedIndices - idx
                                            } else {
                                                mergeSelectedIndices + idx
                                            }
                                        }
                                        .testTag("seq_merge_pick_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = if (isSel) "#${orderNum + 1} P${idx + 1}" else "P${idx + 1}",
                                            fontFamily = visuals.bodyFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = if (isSel) visuals.onAccentPrimary else visuals.textPrimary
                                        )
                                        Text(
                                            text = if (hasNotes) "${slot.notes.size}n" else "${slot.lengthSteps}s",
                                            fontFamily = visuals.bodyFont,
                                            fontSize = 7.sp,
                                            color = if (isSel) visuals.onAccentPrimary else visuals.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = mergeSelectedIndices.isNotEmpty(),
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                    onClick = {
                        val targetIdx = mergeSelectedIndices.first()
                        val mergedSlot = PatternBankUtils.mergePatternSlots(
                            bank = patternBank,
                            selectedIndices = mergeSelectedIndices,
                            targetIndex = targetIdx
                        )
                        onUpdatePatternSlot(targetIdx, mergedSlot, true)
                        onSelectPattern(targetIdx)
                        showMergeDialog = false
                        Toast.makeText(
                            context,
                            "Merged ${mergeSelectedIndices.size} patterns -> P${targetIdx + 1}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) {
                    Text(
                        text = "JUNTAR",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Bold,
                        color = if (mergeSelectedIndices.isNotEmpty()) visuals.accentPrimary else visuals.textSecondary.copy(alpha = 0.45f)
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMergeDialog = false },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text("CANCEL", fontFamily = visuals.bodyFont, color = visuals.textSecondary)
                }
            }
        )
    }

    // JSON Pattern Export / Import Dialog
    if (showJsonDialog) {
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            containerColor = visuals.bgPopup,
            title = {
                Text(
                    text = "PATTERN JSON (SAVE & SHARE)",
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = visuals.accentPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Includes note ticks, velocity, FL micro-shift, and duration:",
                        fontFamily = visuals.bodyFont,
                        fontSize = 9.sp,
                        color = visuals.textSecondary
                    )
                    TextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = visuals.bgPanelDeep,
                            unfocusedContainerColor = visuals.bgPanelDeep,
                            focusedTextColor = visuals.textPrimary,
                            unfocusedTextColor = visuals.textPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        clipboardManager.setText(AnnotatedString(jsonText))
                        Toast.makeText(context, "Copied JSON!", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("COPY", fontFamily = visuals.bodyFont, color = visuals.accentPrimary)
                    }
                    TextButton(onClick = {
                        val success = NativeEngine.importPatternJson(jsonText)
                        if (success) {
                            val notes = PatternBankUtils.captureEngineNotes()
                            val len = NativeEngine.getPatternLength().coerceIn(8, PatternBankUtils.MAX_STEPS)
                            onUpdatePatternSlot(activePatternIndex, PatternSlotConfig(activePatternIndex, len, notes), true)
                            showJsonDialog = false
                            Toast.makeText(context, "Pattern imported!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Invalid JSON format", Toast.LENGTH_SHORT).show()
                        }
                    }) {
                        Text("IMPORT", fontFamily = visuals.bodyFont, color = visuals.accentSecondary)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showJsonDialog = false }) {
                    Text("CLOSE", fontFamily = visuals.bodyFont, color = visuals.textSecondary)
                }
            }
        )
    }
    // Master Performance Recorder Configuration Dialog
    if (showMasterRecDialog) {
        MasterRecorderConfigDialog(
            initialConfig = masterRecorderConfig,
            initialFormat = masterExportFormat,
            onDismiss = { showMasterRecDialog = false },
            onStartRecording = { cfg, fmt ->
                showMasterRecDialog = false
                onUpdateMasterRecorderConfig?.invoke(cfg)
                onSelectMasterExportFormat?.invoke(fmt)
                onStartMasterRec?.invoke(cfg)
            }
        )
    }
}

@Composable
private fun MasterRecorderConfigDialog(
    initialConfig: MasterRecorderConfig,
    initialFormat: MasterExportFormat,
    onDismiss: () -> Unit,
    onStartRecording: (MasterRecorderConfig, MasterExportFormat) -> Unit
) {
    var cfg by remember { mutableStateOf(initialConfig) }
    var fmt by remember { mutableStateOf(initialFormat) }
    val visuals = LocalPadForgeVisuals.current

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = visuals.bgPopup,
        modifier = Modifier.testTag("master_rec_config_dialog"),
        title = {
            Column {
                Text(
                    text = "MASTER PERFORMANCE REC",
                    fontFamily = visuals.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = visuals.accentPrimary
                )
                Text(
                    text = "Captura Master Bus, Pads, MIDI e Automações",
                    fontFamily = visuals.bodyFont,
                    fontSize = 10.sp,
                    color = visuals.textSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MasterRecToggleRow(
                    label = "GRAVAR MASTER BUS (ÁUDIO)",
                    checked = cfg.recordMasterBus,
                    testTag = "master_rec_cfg_bus",
                    onToggle = { cfg = cfg.copy(recordMasterBus = it) }
                )
                MasterRecToggleRow(
                    label = "CAPTURAR PAD TRIGGERS",
                    checked = cfg.recordPadTriggers,
                    testTag = "master_rec_cfg_pads",
                    onToggle = { cfg = cfg.copy(recordPadTriggers = it) }
                )
                MasterRecToggleRow(
                    label = "CAPTURAR EVENTOS MIDI",
                    checked = cfg.recordMidiEvents,
                    testTag = "master_rec_cfg_midi",
                    onToggle = { cfg = cfg.copy(recordMidiEvents = it) }
                )
                MasterRecToggleRow(
                    label = "GRAVAR AUTOMAÇÕES (KNOBS)",
                    checked = cfg.recordAutomationLanes,
                    testTag = "master_rec_cfg_auto",
                    onToggle = { cfg = cfg.copy(recordAutomationLanes = it) }
                )
                MasterRecToggleRow(
                    label = "AUTO-QUANTIZAR EVENTOS",
                    checked = cfg.autoQuantizeEvents,
                    testTag = "master_rec_cfg_quantize",
                    onToggle = { cfg = cfg.copy(autoQuantizeEvents = it) }
                )
                MasterRecToggleRow(
                    label = "COUNT-IN 3s (FL STYLE)",
                    checked = cfg.countIn3s,
                    testTag = "master_rec_cfg_countin3s",
                    onToggle = { cfg = cfg.copy(countIn3s = it) }
                )

                Text(
                    text = "FORMATO DE EXPORTAÇÃO",
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = visuals.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        MasterExportFormat.WAV_16,
                        MasterExportFormat.WAV_24,
                        MasterExportFormat.WAV_32F,
                        MasterExportFormat.MP3_320
                    ).forEach { f ->
                        val sel = fmt == f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) visuals.accentPrimary else visuals.bgPanelDeep)
                                .border(1.dp, if (sel) visuals.textPrimary else visuals.borderColor, RoundedCornerShape(6.dp))
                                .clickable { fmt = f }
                                .testTag("master_rec_fmt_${f.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = f.label,
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (sel) visuals.onAccentPrimary else visuals.textPrimary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 120.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(visuals.accentRecord)
                    .clickable { onStartRecording(cfg, fmt) }
                    .padding(horizontal = 14.dp)
                    .testTag("master_rec_start_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "INICIAR REC",
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp,
                    color = Color.White
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            ) {
                Text("CANCEL", fontFamily = visuals.bodyFont, color = visuals.textSecondary)
            }
        }
    )
}

@Composable
private fun MasterRecToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onToggle: (Boolean) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(visuals.bgPanelDeep)
            .border(1.dp, if (checked) visuals.accentPrimary else visuals.borderColor, RoundedCornerShape(6.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = visuals.textPrimary,
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@Composable
private fun PatternBlockTile(
    slot: PatternSlotConfig,
    isActive: Boolean,
    hasNotes: Boolean,
    isPlaying: Boolean,
    playheadStepState: androidx.compose.runtime.FloatState,
    isCompactHeight: Boolean,
    heightScale: Float = 1.0f,
    isDropTargetAvailable: Boolean = false,
    isDropHovered: Boolean = false,
    isBeingDragged: Boolean = false,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit = {},
    onLongPress: () -> Unit,
    onStartDrag: (Offset) -> Unit = {},
    onMoveDrag: (Offset) -> Unit = {},
    onEndDrag: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var lastTapUpMs by remember(slot.index) { mutableLongStateOf(0L) }

    val visuals = LocalPadForgeVisuals.current
    val bgColor = when {
        isDropHovered -> visuals.accentSecondary.copy(alpha = 0.85f)
        isActive -> visuals.accentPrimary
        hasNotes -> visuals.accentPrimary.copy(alpha = 0.24f)
        else -> visuals.bgPanelElevated
    }
    val borderColor = when {
        isDropHovered -> visuals.textPrimary
        isDropTargetAvailable -> visuals.accentSecondary
        isActive -> visuals.textPrimary
        hasNotes -> visuals.accentPrimary.copy(alpha = 0.65f)
        else -> visuals.borderColor
    }
    val noteDotColor = if (isActive || isDropHovered) visuals.onAccentPrimary else visuals.accentPrimary
    val safeScale = heightScale.coerceIn(0.82f, 1.48f)
    val visualHeight = (if (isCompactHeight) 42f else 48f).dp * safeScale
    val containerHeight = ((if (isCompactHeight) 50f else 54f).dp * safeScale).coerceAtLeast(48.dp)

    Box(
        modifier = modifier
            .height(containerHeight)
            .graphicsLayer { alpha = if (isBeingDragged) 0.45f else 1.0f }
            .pointerInput(slot.index) {
                val dragSlopPx = with(density) { 12.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downPos = down.position
                    var dragStarted = false
                    var longPressTriggered = false
                    val longPressJob: Job = scope.launch {
                        delay(440L)
                        if (!dragStarted) {
                            longPressTriggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongPress()
                        }
                    }

                    while (true) {
                        val evt = awaitPointerEvent()
                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            longPressJob.cancel()
                            if (dragStarted) {
                                onEndDrag()
                            } else if (!longPressTriggered) {
                                val nowMs = System.currentTimeMillis()
                                val deltaMs = nowMs - lastTapUpMs
                                if (deltaMs in 1L..320L) {
                                    lastTapUpMs = 0L
                                    onDoubleTap()
                                } else {
                                    lastTapUpMs = nowMs
                                    onTap()
                                }
                            }
                            break
                        }
                        val dist = hypot(ch.position.x - downPos.x, ch.position.y - downPos.y)
                        if (!longPressTriggered) {
                            if (!dragStarted && dist > dragSlopPx) {
                                longPressJob.cancel()
                                dragStarted = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartDrag(ch.position)
                            }
                            if (dragStarted) {
                                ch.consume()
                                onMoveDrag(ch.position)
                            }
                        }
                    }
                }
            }
            .testTag("seq_pattern_block_${slot.index}"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(visualHeight)
                .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp)))
                .background(bgColor)
                .border(
                    if (isActive || isDropHovered || isDropTargetAvailable) 2.dp else 1.dp,
                    borderColor,
                    RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(4.dp))
                )
        ) {
            var tileInnerWidthPx by remember { mutableFloatStateOf(0f) }
            val lenSteps = slot.lengthSteps.coerceIn(8, PatternBankUtils.MAX_STEPS)
            val lenStepsF = lenSteps.toFloat()

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 3.dp, vertical = 3.dp)
                    .onSizeChanged { tileInnerWidthPx = it.width.toFloat() }
            ) {
                val maxTicks = lenStepsF * 2f
                val rowH = (size.height / 16f).coerceAtLeast(1.8.dp.toPx())
                val minW = 3.dp.toPx()
                val usableH = size.height - rowH
                val slotNotes = slot.notes
                for (i in slotNotes.indices) {
                    val n = slotNotes[i]
                    val nx = ((n.tick * 0.5f + n.shift) / lenStepsF).coerceIn(0f, 0.96f) * size.width
                    val nw = ((n.durationTicks / maxTicks) * size.width).coerceAtLeast(minW)
                    val ny = ((n.padIndex % 16) / 16f) * usableH
                    drawRect(
                        color = noteDotColor,
                        topLeft = Offset(nx, ny),
                        size = Size(nw, rowH)
                    )
                }
            }

            // Isolated GPU-only playhead bar (0 note mini-map Canvas redraws per tick!)
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .padding(horizontal = 3.dp, vertical = 3.dp)
                        .width(1.8.dp)
                        .graphicsLayer {
                            translationX = (playheadStepState.floatValue / lenStepsF).coerceIn(0f, 1f) * tileInnerWidthPx
                        }
                        .background(if (isActive) visuals.onAccentPrimary else visuals.accentPrimary)
                )
            }
        }
    }
}

@Composable
private fun BlockMenuAction(
    label: String,
    accent: Color = LocalPadForgeVisuals.current.textPrimary,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val baseMod = Modifier
        .fillMaxWidth()
        .sizeIn(minHeight = 48.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(visuals.bgPanelDeep)
        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
        .clickable { onClick() }
        .padding(horizontal = 12.dp)
    Box(
        modifier = if (testTag != null) baseMod.testTag(testTag) else baseMod,
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = accent
        )
    }
}

@Composable
private fun TempoAndGrooveDialog(
    initialBpm: Float,
    onBpmChanged: (Float) -> Unit,
    onLoadPreset: (Int) -> Unit,
    onOpenJsonSync: () -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    var bpm by remember { mutableFloatStateOf(initialBpm) }
    var swing by remember { mutableFloatStateOf(NativeEngine.getSwing()) }
    val tapTimes = remember { mutableStateListOf<Long>() }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = visuals.bgPopup,
        title = {
            Text(
                text = "TEMPO, SWING & PRESETS",
                fontFamily = visuals.titleFont,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = visuals.accentPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // TAP TEMPO (>= 48dp)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 72.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(visuals.accentPrimary.copy(alpha = 0.18f))
                            .border(1.dp, visuals.accentPrimary, RoundedCornerShape(6.dp))
                            .clickable {
                                val now = System.currentTimeMillis()
                                if (now - lastTapTime > 2000L) tapTimes.clear()
                                lastTapTime = now
                                tapTimes.add(now)
                                if (tapTimes.size > 4) tapTimes.removeAt(0)
                                if (tapTimes.size >= 2) {
                                    val avg = (1 until tapTimes.size).map { tapTimes[it] - tapTimes[it - 1] }.average()
                                    if (avg > 0) {
                                        val nextBpm = round((60000.0 / avg).toFloat().coerceIn(40f, 260f))
                                        bpm = nextBpm
                                        NativeEngine.setBpm(nextBpm)
                                        onBpmChanged(nextBpm)
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp)
                            .testTag("seq_btn_tap_tempo"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("TAP TEMPO", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = visuals.accentPrimary)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(visuals.bgPanelDeep)
                                .border(1.dp, visuals.borderColor, RoundedCornerShape(6.dp))
                                .clickable {
                                    bpm = (bpm - 1f).coerceAtLeast(40f)
                                    NativeEngine.setBpm(bpm)
                                    onBpmChanged(bpm)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("-1", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, color = visuals.textPrimary)
                        }
                        Text(
                            text = "${bpm.toInt()}",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = visuals.accentSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(visuals.bgPanelDeep)
                                .border(1.dp, visuals.borderColor, RoundedCornerShape(6.dp))
                                .clickable {
                                    bpm = (bpm + 1f).coerceAtMost(300f)
                                    NativeEngine.setBpm(bpm)
                                    onBpmChanged(bpm)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+1", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, color = visuals.textPrimary)
                        }
                    }
                }

                ParamSlider(
                    paramId = -1,
                    label = "TEMPO (BPM)",
                    valueRange = 40f..240f,
                    initial = bpm,
                    defaultValue = 120f,
                    displayFormatter = { "%.0f BPM".format(it) },
                    accentColor = visuals.accentPrimary,
                    onCustomChange = {
                        bpm = it
                        NativeEngine.setBpm(it)
                    },
                    onValueChangeFinished = {
                        bpm = it
                        NativeEngine.setBpm(it)
                        onBpmChanged(it)
                    }
                )

                ParamSlider(
                    paramId = -1,
                    label = "SWING GROOVE",
                    valueRange = 0f..0.75f,
                    initial = swing,
                    defaultValue = 0f,
                    displayFormatter = { "%.0f%%".format(it * 100f) },
                    accentColor = visuals.accentSecondary,
                    onCustomChange = {
                        swing = it
                        NativeEngine.setSwing(it)
                    },
                    onValueChangeFinished = {
                        swing = it
                        NativeEngine.setSwing(it)
                    }
                )

                Text(
                    text = "PATTERN PRESETS",
                    fontFamily = visuals.bodyFont,
                    fontSize = 9.sp,
                    color = visuals.textSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "BOOM-BAP", 1 to "HOUSE", 2 to "TRAP").forEach { (id, label) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(visuals.bgPanelDeep)
                                .border(1.dp, visuals.accentPrimary.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable { onLoadPreset(id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = visuals.accentPrimary)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(visuals.bgPanelDeep)
                        .border(1.dp, visuals.accentSecondary.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onOpenJsonSync() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("JSON PATTERN EXPORT / IMPORT", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = visuals.accentSecondary)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", fontFamily = visuals.bodyFont, fontWeight = FontWeight.Bold, color = visuals.accentPrimary)
            }
        }
    )
}
