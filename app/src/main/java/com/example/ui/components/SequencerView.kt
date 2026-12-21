package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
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
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.KoalaBurgundyBg
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.KoalaPanelWine
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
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
    onPatternDragEnd: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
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

    val activeSlot = patternBank.getOrElse(activePatternIndex) { PatternSlotConfig(activePatternIndex) }
    val lengthSteps = activeSlot.lengthSteps.coerceIn(4, PatternBankUtils.MAX_STEPS)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sequencer_view"),
        verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 4.dp else 6.dp)
    ) {
        // 1. KOALA TRANSPORT ROW: [▶ | ●]  [110 BPM | 🔔]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Play + Record capsule
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(KoalaPanelWine)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(if (isPlaying) KoalaCyan else Color.Transparent)
                        .clickable { onTogglePlay() }
                        .testTag("seq_btn_play"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Stop" else "Play",
                        tint = if (isPlaying) Color.Black else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(if (isRecording) KoalaCoral.copy(alpha = 0.25f) else Color.Transparent)
                        .clickable { onToggleRecord() }
                        .testTag("seq_btn_record"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(if (isRecording) RetroRecordRed else KoalaCoral)
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            // BPM + Metronome capsule
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(KoalaPanelWine)
                    .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
            ) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 104.dp, minHeight = 48.dp)
                        .clickable { showTempoDialog = true }
                        .padding(horizontal = 12.dp)
                        .testTag("seq_btn_bpm"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${bpm.toInt()} BPM",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = KoalaCyan,
                        maxLines = 1
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(48.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .background(if (metronomeEnabled) KoalaCyan else Color.Transparent)
                        .clickable { onToggleMetronome() }
                        .testTag("seq_btn_metronome"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Metronome",
                        tint = if (metronomeEnabled) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Master Performance Recorder Button (Record Bus + Pads + MIDI + Auto + Export)
            Row(
                modifier = Modifier
                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isMasterRecording) RetroRecordRed else KoalaPanelWine)
                    .border(
                        1.dp,
                        if (isMasterRecording) Color.White else KoalaCoral.copy(alpha = 0.7f),
                        RoundedCornerShape(6.dp)
                    )
                    .clickable {
                        if (isMasterRecording) {
                            onStopMasterRecAndExport?.invoke(masterExportFormat)
                        } else {
                            showMasterRecDialog = true
                        }
                    }
                    .padding(horizontal = 8.dp)
                    .testTag("seq_btn_master_rec"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (isMasterRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                    contentDescription = if (isMasterRecording) "Stop Master Recording" else "Master Performance Record",
                    tint = if (isMasterRecording) Color.White else RetroRecordRed,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (isMasterRecording) "EXPORT" else "M-REC",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }

        // 2. "CASINHA" PATTERN BLOCKS BANK (2 x 6 live miniature pattern blocks with < > arrows)
        Surface(
            color = Color(0xFF1F1621),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("seq_pattern_bank")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 0.dp, vertical = 4.dp),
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
                        tint = Color.White.copy(alpha = if (bankPage == 0) 0.45f else 0.9f),
                        modifier = Modifier.size(26.dp)
                    )
                }

                // 2 rows x 6 columns = 12 visible Pattern Blocks (>= 48dp wide x 48dp tall each)
                BoxWithConstraints(
                    modifier = Modifier.weight(1f)
                ) {
                    val fits6Cols = maxWidth >= 298.dp
                    val baseIndex = pageOffsets[bankPage]
                    val gridContent = @Composable {
                        Column(
                            modifier = if (fits6Cols) Modifier.fillMaxWidth() else Modifier.width(310.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            for (r in 0 until 2) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    for (c in 0 until 6) {
                                        val slotIdx = baseIndex + (r * 6 + c)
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
                                            playheadStepFloat = playheadStepFloat,
                                            isCompactHeight = isCompactHeight,
                                            isDropTargetAvailable = isPatternDragActive && !isDragSrc,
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
                                                if (slotIdx == activePatternIndex) {
                                                    onOpenPianoRoll()
                                                } else {
                                                    onSelectPattern(slotIdx)
                                                }
                                            },
                                            onLongPress = { contextPatternIndex = slotIdx },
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
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        // 3. KOALA SEQUENCE TOOLBAR ABOVE PADS: [🎹] [UNDO] [CLEAR] [1 BAR ▼]
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // [ 🎹 Open Piano Roll ] (>= 48dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(KoalaPanelWine)
                    .border(1.dp, Color.White.copy(alpha = 0.32f), RoundedCornerShape(6.dp))
                    .clickable { onOpenPianoRoll() }
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("seq_btn_piano_roll"),
                contentAlignment = Alignment.Center
            ) {
                MiniKeyboardGlyph(modifier = Modifier.size(width = 48.dp, height = 24.dp))
            }

            // [ UNDO ] (>= 48dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(KoalaPanelWine)
                    .border(
                        1.dp,
                        if (canUndo) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(6.dp)
                    )
                    .clickable(enabled = canUndo) { onUndo() }
                    .testTag("seq_btn_undo"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "UNDO",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (canUndo) RetroTextPrimary else RetroTextDisabled,
                    maxLines = 1
                )
            }

            // [ CLEAR ] (Koala white card with coral text, >= 48dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White)
                    .clickable { onClearActivePattern() }
                    .testTag("seq_btn_clear"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "CLEAR",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = KoalaCoral,
                    maxLines = 1
                )
            }

            // [ 1 BAR ▼ ] (Koala white card with coral text & dropdown, >= 48dp)
            Box(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White)
                        .clickable { showLengthMenu = true }
                        .padding(horizontal = 6.dp)
                        .testTag("seq_btn_length"),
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
                            color = KoalaCoral,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Pattern Bars",
                            tint = KoalaCoral,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                DropdownMenu(
                    expanded = showLengthMenu,
                    onDismissRequest = { showLengthMenu = false },
                    modifier = Modifier.background(KoalaPanelWine)
                ) {
                    PatternBankUtils.PATTERN_LENGTH_OPTIONS.forEach { (len, label) ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = label,
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = if (len == lengthSteps) KoalaCyan else RetroTextPrimary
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

    // Pattern Block ("Casinha") Long-Press Context Dialog
    contextPatternIndex?.let { slotIdx ->
        val slot = patternBank.getOrElse(slotIdx) { PatternSlotConfig(slotIdx) }
        AlertDialog(
            onDismissRequest = { contextPatternIndex = null },
            containerColor = KoalaPanelWine,
            title = {
                Text(
                    text = "PATTERN ${slotIdx + 1} (${PatternBankUtils.barLabelForLength(slot.lengthSteps)})",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = KoalaCyan
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BlockMenuAction("OPEN PIANO ROLL", accent = KoalaCyan) {
                        onSelectPattern(slotIdx)
                        contextPatternIndex = null
                        onOpenPianoRoll()
                    }
                    if (slot.lengthSteps < PatternBankUtils.MAX_STEPS) {
                        BlockMenuAction("DOUBLE (×2 DENTRO)", accent = PastelYellow) {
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
                            onUpdatePatternSlot(
                                slotIdx,
                                src.copy(index = slotIdx),
                                true
                            )
                            onSelectPattern(slotIdx)
                            contextPatternIndex = null
                        }
                    }
                    BlockMenuAction("DUPLICATE -> NEXT EMPTY", accent = PastelMint) {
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
                    BlockMenuAction("MERGE PATTERNS (JUNTAR)", accent = PastelPink) {
                        mergeSelectedIndices = listOf(slotIdx)
                        contextPatternIndex = null
                        showMergeDialog = true
                    }
                    if (onRenderPattern != null) {
                        BlockMenuAction(
                            label = "EXPORT RAW (SEM EFEITOS)",
                            accent = PastelYellow,
                            testTag = "seq_ctx_render_raw"
                        ) {
                            contextPatternIndex = null
                            onRenderPattern(slotIdx, ConsolidationMode.RAW, RenderDestination.ExternalExport)
                        }
                        BlockMenuAction(
                            label = "EXPORT WITH FX (INSERTS / SENDS)",
                            accent = PastelMint,
                            testTag = "seq_ctx_render_fx"
                        ) {
                            contextPatternIndex = null
                            onRenderPattern(slotIdx, ConsolidationMode.WITH_FX, RenderDestination.ExternalExport)
                        }
                    }
                    if (onRequestConsolidateToPad != null) {
                        BlockMenuAction(
                            label = "CONSOLIDAR NO PAD SELECIONADO",
                            accent = KoalaCyan,
                            testTag = "seq_ctx_consolidate_pad"
                        ) {
                            contextPatternIndex = null
                            onRequestConsolidateToPad(slotIdx)
                        }
                    }
                    BlockMenuAction("LOAD BOOM-BAP PRESET") {
                        NativeEngine.loadPresetPattern(0)
                        val notes = PatternBankUtils.captureEngineNotes()
                        onUpdatePatternSlot(slotIdx, PatternSlotConfig(slotIdx, 16, notes), true)
                        onSelectPattern(slotIdx)
                        contextPatternIndex = null
                    }
                    BlockMenuAction("CLEAR PATTERN ${slotIdx + 1}", accent = KoalaCoral) {
                        onUpdatePatternSlot(slotIdx, PatternSlotConfig(slotIdx, slot.lengthSteps, emptyList()), true)
                        contextPatternIndex = null
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { contextPatternIndex = null },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text("CLOSE", fontFamily = HelveticaFontFamily, color = RetroTextSecondary)
                }
            }
        )
    }

    // Multi-Pattern Sequential Merge Dialog ("Juntar patterns em um só")
    if (showMergeDialog) {
        val totalMergeSteps = mergeSelectedIndices.sumOf { idx ->
            patternBank.getOrNull(idx)?.lengthSteps?.coerceIn(8, PatternBankUtils.MAX_STEPS) ?: 16
        }.coerceIn(0, PatternBankUtils.MAX_STEPS)

        AlertDialog(
            onDismissRequest = { showMergeDialog = false },
            containerColor = KoalaPanelWine,
            title = {
                Column {
                    Text(
                        text = "JUNTAR PATTERNS (${mergeSelectedIndices.size} SEL)",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = KoalaCyan
                    )
                    Text(
                        text = if (mergeSelectedIndices.isEmpty()) "Selecione os blocos na ordem desejada"
                        else "Total: ${PatternBankUtils.barLabelForLength(totalMergeSteps)} (máx 16 BARS)",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 9.sp,
                        color = RetroTextSecondary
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
                                                isSel -> KoalaCyan
                                                hasNotes -> Color(0xFF0E475C)
                                                else -> RetroDarkBg
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (isSel) Color.White else RetroBorder,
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
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = if (isSel) Color.Black else RetroTextPrimary
                                        )
                                        Text(
                                            text = if (hasNotes) "${slot.notes.size}n" else "${slot.lengthSteps}s",
                                            fontFamily = HelveticaFontFamily,
                                            fontSize = 7.sp,
                                            color = if (isSel) Color.Black else RetroTextSecondary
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
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (mergeSelectedIndices.isNotEmpty()) KoalaCyan else RetroTextDisabled
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showMergeDialog = false },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Text("CANCEL", fontFamily = HelveticaFontFamily, color = RetroTextSecondary)
                }
            }
        )
    }

    // JSON Pattern Export / Import Dialog
    if (showJsonDialog) {
        AlertDialog(
            onDismissRequest = { showJsonDialog = false },
            containerColor = KoalaPanelWine,
            title = {
                Text(
                    text = "PATTERN JSON (SAVE & SHARE)",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = PastelBlue
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Includes note ticks, velocity, FL micro-shift, and duration:",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 9.sp,
                        color = RetroTextSecondary
                    )
                    TextField(
                        value = jsonText,
                        onValueChange = { jsonText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = RetroDarkBg,
                            unfocusedContainerColor = RetroDarkBg,
                            focusedTextColor = RetroTextPrimary,
                            unfocusedTextColor = RetroTextPrimary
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
                        Text("COPY", fontFamily = HelveticaFontFamily, color = PastelMint)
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
                        Text("IMPORT", fontFamily = HelveticaFontFamily, color = PastelBlue)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showJsonDialog = false }) {
                    Text("CLOSE", fontFamily = HelveticaFontFamily, color = RetroTextDisabled)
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

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KoalaPanelWine,
        modifier = Modifier.testTag("master_rec_config_dialog"),
        title = {
            Column {
                Text(
                    text = "MASTER PERFORMANCE REC",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 13.sp,
                    color = KoalaCyan
                )
                Text(
                    text = "Captura Master Bus, Pads, MIDI e Automações",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 10.sp,
                    color = RetroTextSecondary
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

                Text(
                    text = "FORMATO DE EXPORTAÇÃO",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = RetroTextSecondary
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
                                .background(if (sel) KoalaCyan else RetroDarkBg)
                                .border(1.dp, if (sel) Color.White else RetroBorder, RoundedCornerShape(6.dp))
                                .clickable { fmt = f }
                                .testTag("master_rec_fmt_${f.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = f.label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (sel) Color.Black else RetroTextPrimary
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
                    .background(RetroRecordRed)
                    .clickable { onStartRecording(cfg, fmt) }
                    .padding(horizontal = 14.dp)
                    .testTag("master_rec_start_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "INICIAR REC",
                    fontFamily = HelveticaFontFamily,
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
                Text("CANCEL", fontFamily = HelveticaFontFamily, color = RetroTextSecondary)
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
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .sizeIn(minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(RetroDarkBg)
            .border(1.dp, if (checked) KoalaCyan else RetroBorder, RoundedCornerShape(6.dp))
            .clickable { onToggle(!checked) }
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = RetroTextPrimary,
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
    playheadStepFloat: Float,
    isCompactHeight: Boolean,
    isDropTargetAvailable: Boolean = false,
    isDropHovered: Boolean = false,
    isBeingDragged: Boolean = false,
    modifier: Modifier = Modifier,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onStartDrag: (Offset) -> Unit = {},
    onMoveDrag: (Offset) -> Unit = {},
    onEndDrag: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val visuals = LocalPadForgeVisuals.current
    val isLogicTheme = visuals.style == AppThemeStyle.LOGIC_PRO
    val bgColor = when {
        isDropHovered -> PastelPink.copy(alpha = 0.85f)
        isActive -> if (isLogicTheme) Color(0xFF2EC46E) else KoalaCyan
        hasNotes -> if (isLogicTheme) Color(0xFF1F4B36) else Color(0xFF0E475C)
        else -> if (isLogicTheme) Color(0xFF33363C) else Color(0xFF535054)
    }
    val borderColor = when {
        isDropHovered -> Color.White
        isDropTargetAvailable -> PastelYellow
        isActive -> Color.White
        hasNotes -> KoalaCyan.copy(alpha = 0.65f)
        else -> Color.White.copy(alpha = 0.28f)
    }
    val noteDotColor = if (isActive || isDropHovered) KoalaBurgundyBg else KoalaCyan
    val visualHeight = if (isCompactHeight) 34.dp else 40.dp

    Box(
        modifier = modifier
            .height(48.dp)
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
                                onTap()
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
                .clip(RoundedCornerShape(5.dp))
                .background(bgColor)
                .border(
                    if (isActive || isDropHovered || isDropTargetAvailable) 2.dp else 1.dp,
                    borderColor,
                    RoundedCornerShape(5.dp)
                )
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 3.dp, vertical = 3.dp)
            ) {
                val lenSteps = slot.lengthSteps.coerceIn(8, PatternBankUtils.MAX_STEPS)
                val lenStepsF = lenSteps.toFloat()
                val maxTicks = lenStepsF * 2f
                val rowH = (size.height / 16f).coerceAtLeast(1.8.dp.toPx())
                val minW = 3.dp.toPx()
                val phStrokeW = 1.8.dp.toPx()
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

                if (isPlaying) {
                    val phX = (playheadStepFloat / lenStepsF).coerceIn(0f, 1f) * size.width
                    drawLine(
                        color = if (isLogicTheme) Color.White else KoalaBurgundyBg,
                        start = Offset(phX, 0f),
                        end = Offset(phX, size.height),
                        strokeWidth = phStrokeW
                    )
                }
            }
        }
    }
}

@Composable
private fun BlockMenuAction(
    label: String,
    accent: Color = RetroTextPrimary,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val baseMod = Modifier
        .fillMaxWidth()
        .sizeIn(minHeight = 48.dp)
        .clip(RoundedCornerShape(6.dp))
        .background(RetroDarkBg)
        .border(1.dp, accent.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
        .clickable { onClick() }
        .padding(horizontal = 12.dp)
    Box(
        modifier = if (testTag != null) baseMod.testTag(testTag) else baseMod,
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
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
    var bpm by remember { mutableFloatStateOf(initialBpm) }
    var swing by remember { mutableFloatStateOf(NativeEngine.getSwing()) }
    val tapTimes = remember { mutableStateListOf<Long>() }
    var lastTapTime by remember { mutableLongStateOf(0L) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = KoalaPanelWine,
        title = {
            Text(
                text = "TEMPO, SWING & PRESETS",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = KoalaCyan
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
                            .background(PastelBlue.copy(alpha = 0.2f))
                            .border(1.dp, PastelBlue, RoundedCornerShape(6.dp))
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
                        Text("TAP TEMPO", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PastelBlue)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(RetroDarkBg)
                                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                                .clickable {
                                    bpm = (bpm - 1f).coerceAtLeast(40f)
                                    NativeEngine.setBpm(bpm)
                                    onBpmChanged(bpm)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("-1", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = RetroTextPrimary)
                        }
                        Text(
                            text = "${bpm.toInt()}",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = PastelPink,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(RetroDarkBg)
                                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                                .clickable {
                                    bpm = (bpm + 1f).coerceAtMost(300f)
                                    NativeEngine.setBpm(bpm)
                                    onBpmChanged(bpm)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("+1", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = RetroTextPrimary)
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
                    accentColor = PastelPink,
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
                    accentColor = PastelYellow,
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
                    fontFamily = HelveticaFontFamily,
                    fontSize = 9.sp,
                    color = RetroTextSecondary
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
                                .background(RetroDarkBg)
                                .border(1.dp, PastelMint.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                                .clickable { onLoadPreset(id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = PastelMint)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(RetroDarkBg)
                        .border(1.dp, PastelBlue.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                        .clickable { onOpenJsonSync() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("JSON PATTERN EXPORT / IMPORT", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PastelBlue)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("DONE", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = KoalaCyan)
            }
        }
    )
}
