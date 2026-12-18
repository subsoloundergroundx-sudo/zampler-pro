package com.example.ui.components

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Redo
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Undo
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
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.KoalaPanelWine
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val PianoRollSurfaceDark = Color(0xFF1E1C1E)
private val PianoRollGridBg = Color(0xFF2B282A)
private val PianoRollTrackEven = Color(0xFF2F2B2D)
private val PianoRollTrackOdd = Color(0xFF292628)
private val PianoRollNoteFill = Color(0xFFAD2E58)
private val PianoRollNoteBright = Color(0xFFD63B6C)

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
    onClose: () -> Unit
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
    var showVelocityLane by remember { mutableStateOf(false) }
    var showExtraContextActions by remember { mutableStateOf(false) }
    var zoomX by remember { mutableFloatStateOf(1.0f) }
    var zoomY by remember { mutableFloatStateOf(1.0f) }
    var gridViewportPx by remember { mutableStateOf(IntSize.Zero) }

    // Dual Mode: false = 16-Pad Pattern Sequencer (A1..A16); true = Melodic Piano Roll with Scales
    var isMelodicMode by remember { mutableStateOf(false) }
    var selectedScale by remember { mutableStateOf(MusicalScale.PENTATONIC_MINOR) }
    var rootSemitone by remember { mutableIntStateOf(0) } // 0 = C
    var showScaleMenu by remember { mutableStateOf(false) }
    var showRootMenu by remember { mutableStateOf(false) }
    var showPadSelectMenu by remember { mutableStateOf(false) }

    // Selected note key(s): NoteKey(padIndex, tick, pitchOffset) + Clipboard + Arpeggiator
    var selectedNoteKeys by remember { mutableStateOf<Set<NoteKey>>(emptySet()) }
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

    val notes = patternSlot.notes
    val lengthSteps = patternSlot.lengthSteps.coerceIn(8, PatternBankUtils.MAX_STEPS)
    val scaleRows = remember(selectedScale, rootSemitone) {
        PatternBankUtils.buildScaleRows(selectedScale, rootSemitone)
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
        color = PianoRollSurfaceDark,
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
            // 1. KOALA PIANO ROLL TOP BAR: [▶] [●] [1 BAR ▼] [🎹] [SEL ALL] [✕]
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
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Play + Rec paired pill
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF151416))
                            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .background(if (isPlaying) KoalaCyan else Color.Transparent)
                                .clickable { onTogglePlay() }
                                .testTag("pr_btn_play"),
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
                                .background(Color.White.copy(alpha = 0.2f))
                        )
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .background(if (isRecording) KoalaCoral.copy(alpha = 0.28f) else Color.Transparent)
                                .clickable { onToggleRecord() }
                                .testTag("pr_btn_record"),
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

                    // Length selector dropdown: [ 1 BAR ▼ ]
                    Box {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 78.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF151416))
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
                                    color = KoalaCyan,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Pattern Length",
                                    tint = KoalaCyan,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showLengthMenu,
                            onDismissRequest = { showLengthMenu = false },
                            modifier = Modifier.background(KoalaPanelWine)
                        ) {
                            listOf(
                                8 to "1/2 BAR",
                                16 to "1 BAR",
                                32 to "2 BARS",
                                64 to "4 BARS",
                                128 to "8 BARS"
                            ).forEach { (len, label) ->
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

                    // Toggle between 16-Pad Sequencer and Melodic Piano Roll with Scales
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isMelodicMode) KoalaCyan.copy(alpha = 0.22f) else Color(0xFF151416))
                            .border(
                                1.dp,
                                if (isMelodicMode) KoalaCyan else Color.White.copy(alpha = 0.35f),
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

                    // [2] SEL ALL: selects all notes in pattern
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 60.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF151416))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(6.dp))
                            .clickable {
                                selectedNoteKeys = notes.map { it.noteKey() }.toSet()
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
                            color = KoalaCyan,
                            maxLines = 1
                        )
                    }

                    // ARP trigger button in top bar
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (showArpPanel) KoalaCyan.copy(alpha = 0.22f) else Color(0xFF151416))
                            .border(1.dp, if (showArpPanel) KoalaCyan else PastelYellow.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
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
                            color = PastelYellow,
                            maxLines = 1
                        )
                    }

                    // Paste Clipboard button (when clipboard is populated)
                    if (clipboardNotes.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(KoalaCyan.copy(alpha = 0.2f))
                                .border(1.dp, KoalaCyan, RoundedCornerShape(6.dp))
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
                                Icon(Icons.Default.ContentPaste, contentDescription = "Paste", tint = KoalaCyan, modifier = Modifier.size(14.dp))
                                Text("PASTE", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = KoalaCyan)
                            }
                        }
                    }

                    // X / Y Zoom quick buttons
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF151416))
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
                            .background(Color(0xFF151416))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .clickable { zoomY = if (zoomY >= 1.6f) 0.9f else (zoomY + 0.25f) }
                            .padding(horizontal = 6.dp)
                            .testTag("pr_btn_zoom_y"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("ZY ${"%.1f".format(zoomY)}", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.White)
                    }
                }

                // Close [X] button (>= 48dp)
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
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
                        .background(KoalaPanelWine)
                        .border(1.dp, KoalaCyan.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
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
                                    .background(RetroDarkBg)
                                    .border(1.dp, KoalaCyan, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = padTagText,
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = KoalaCyan,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showPadSelectMenu,
                            onDismissRequest = { showPadSelectMenu = false },
                            modifier = Modifier.background(KoalaPanelWine)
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
                                            .background(if (isSel) accent.copy(alpha = 0.25f) else RetroDarkBg)
                                            .border(1.dp, if (isSel) accent else RetroBorder, RoundedCornerShape(4.dp))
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
                                            color = if (pIdx == activeEditPad) KoalaCyan else RetroTextPrimary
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
                                    .background(RetroDarkBg)
                                    .border(1.dp, PastelYellow.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "ESC: ${selectedScale.label}",
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = PastelYellow,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showScaleMenu,
                            onDismissRequest = { showScaleMenu = false },
                            modifier = Modifier.background(KoalaPanelWine)
                        ) {
                            MusicalScale.values().forEach { scale ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = scale.label,
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (scale == selectedScale) KoalaCyan else RetroTextPrimary
                                        )
                                    },
                                    onClick = {
                                        selectedScale = scale
                                        showScaleMenu = false
                                    }
                                )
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
                                    .background(RetroDarkBg)
                                    .border(1.dp, KoalaCoral, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "TOM: ${PatternBankUtils.ROOT_NOTE_NAMES[rootSemitone]}",
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = KoalaCoral,
                                    maxLines = 1
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showRootMenu,
                            onDismissRequest = { showRootMenu = false },
                            modifier = Modifier.background(KoalaPanelWine)
                        ) {
                            PatternBankUtils.ROOT_NOTE_NAMES.forEachIndexed { idx, name ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = name,
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp,
                                            color = if (idx == rootSemitone) KoalaCyan else RetroTextPrimary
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
                    .background(Color(0xFF161416))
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

                    if (isPlaying) {
                        val phX = (playheadStepFloat / lengthSteps.toFloat()).coerceIn(0f, 1f) * size.width
                        drawLine(
                            color = KoalaCyan,
                            start = Offset(phX, 0f),
                            end = Offset(phX, size.height),
                            strokeWidth = 2.dp.toPx()
                        )
                    }
                }
            }

            // [1] & [2] GROUP ACTION BAR (shown when selectedNoteKeys.size > 1)
            if (selectedNoteKeys.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF151416))
                        .border(1.dp, KoalaCyan, RoundedCornerShape(6.dp))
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
                        color = PastelYellow,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    GroupBarButton(label = "VOL-", tag = "pr_grp_vol_down", accent = KoalaCyan) {
                        onCommitNotes(PatternBankUtils.applyGroupVelocity(notes, selectedNoteKeys, 0.8f))
                    }
                    GroupBarButton(label = "VOL+", tag = "pr_grp_vol_up", accent = KoalaCyan) {
                        onCommitNotes(PatternBankUtils.applyGroupVelocity(notes, selectedNoteKeys, 1.25f))
                    }
                    GroupBarButton(label = "<<", tag = "pr_grp_shift_left", accent = PastelPink) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupNudgeTicks(notes, selectedNoteKeys, snapGrid, -1, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = ">>", tag = "pr_grp_shift_right", accent = PastelPink) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupNudgeTicks(notes, selectedNoteKeys, snapGrid, +1, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = "ENCAIXAR", tag = "pr_grp_snap_fit", accent = PastelYellow) {
                        val (updated, newKeys) = PatternBankUtils.applyGroupSnapFit(notes, selectedNoteKeys, snapGrid, lengthSteps)
                        onCommitNotes(updated)
                        selectedNoteKeys = newKeys
                    }
                    GroupBarButton(label = "X", tag = "pr_grp_clear_sel", accent = KoalaCoral) {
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
                            .background(Color(0xFF0A0A0B))
                    ) {
                        Box(
                            modifier = Modifier
                                .width(leftLabelWidthDp)
                                .fillMaxHeight()
                                .background(Color(0xFF191719))
                                .border(0.5.dp, Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = snapGrid.label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = KoalaCyan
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
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stepPx = size.width / lengthSteps.toFloat()
                                    if (isPlaying) {
                                        val progW = (playheadStepFloat / lengthSteps.toFloat()).coerceIn(0f, 1f) * size.width
                                        drawRect(
                                            color = KoalaCyan.copy(alpha = 0.45f),
                                            topLeft = Offset.Zero,
                                            size = Size(progW, size.height)
                                        )
                                    }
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
                                            color = Color.White.copy(alpha = if (isBeat) 0.7f else 0.25f),
                                            start = Offset(x, size.height - tickH),
                                            end = Offset(x, size.height),
                                            strokeWidth = if (isBar) 1.5.dp.toPx() else 1.dp.toPx()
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
                                .background(Color(0xFF191719))
                        ) {
                            if (isMelodicMode) {
                                scaleRows.forEach { row ->
                                    Box(
                                        modifier = Modifier
                                            .width(leftLabelWidthDp)
                                            .height(trackHeightDp)
                                            .background(
                                                when {
                                                    row.isRoot -> KoalaCyan.copy(alpha = 0.25f)
                                                    row.isBlackKey -> Color(0xFF121012)
                                                    else -> Color(0xFFEBE6E9)
                                                }
                                            )
                                            .border(0.5.dp, Color.Black.copy(alpha = 0.45f))
                                            .clickable {
                                                if (pads[activeEditPad]?.isLoaded == true) {
                                                    NativeEngine.triggerPad(
                                                        activeEditPad,
                                                        NativeEngine.getFixedVelocity(),
                                                        row.pitchOffset.toFloat()
                                                    )
                                                }
                                            }
                                            .testTag("pr_piano_key_${row.pitchOffset}"),
                                        contentAlignment = Alignment.CenterEnd
                                    ) {
                                        Text(
                                            text = row.noteName,
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = if (row.isRoot) FontWeight.Bold else FontWeight.Medium,
                                            fontSize = 10.sp,
                                            color = when {
                                                row.isRoot -> KoalaCyan
                                                row.isBlackKey -> Color.White
                                                else -> Color(0xFF1B191B)
                                            },
                                            modifier = Modifier.padding(end = 6.dp)
                                        )
                                    }
                                }
                            } else {
                                for (padIdx in 0 until PatternBankUtils.NUM_PADS) {
                                    val padModel = pads[padIdx] ?: PadUiModel(padIdx)
                                    val isActiveTrack = padIdx == activeEditPad
                                    val hasNotes = notes.any { it.padIndex == padIdx }
                                    val bankColor = padBankColor(padIdx / 16)
                                    Box(
                                        modifier = Modifier
                                            .width(leftLabelWidthDp)
                                            .height(trackHeightDp)
                                            .background(
                                                when {
                                                    isActiveTrack -> Color.White.copy(alpha = 0.12f)
                                                    padIdx % 2 == 0 -> PianoRollTrackEven
                                                    else -> PianoRollTrackOdd
                                                }
                                            )
                                            .border(0.5.dp, Color.White.copy(alpha = 0.10f))
                                            .clickable {
                                                activeEditPad = padIdx
                                                if (padModel.isLoaded) {
                                                    NativeEngine.triggerPad(padIdx, NativeEngine.getFixedVelocity(), 0f)
                                                }
                                            }
                                            .testTag("pr_track_label_$padIdx"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = padSymbolLabel(padIdx),
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = if (padModel.isLoaded || isActiveTrack) FontWeight.Bold else FontWeight.Normal,
                                            fontSize = 10.sp,
                                            color = when {
                                                padModel.isLoaded -> bankColor
                                                hasNotes -> PastelPink
                                                else -> Color.White.copy(alpha = 0.45f)
                                            }
                                        )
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

                            Canvas(
                                modifier = Modifier
                                    .width(totalGridWidthDp)
                                    .height(gridHeightDp)
                                    .testTag("pr_grid_canvas")
                                    .pointerInput(stepWidthPx, trackHeightPx) {
                                        val touchSlop = viewConfiguration.touchSlop
                                        val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val startPos = down.position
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

                                            val hitRow = (startPos.y / trackHeightPx).toInt()
                                                .coerceIn(
                                                    0,
                                                    (if (curMelodic) curRows.size - 1 else PatternBankUtils.NUM_PADS - 1).coerceAtLeast(0)
                                                )
                                            if (!curMelodic) {
                                                activeEditPad = hitRow
                                            }

                                            val hitNote = curVisible.firstOrNull { n ->
                                                val noteRow = if (curMelodic) {
                                                    curRows.indexOfFirst { it.pitchOffset == n.pitchOffset }
                                                } else {
                                                    n.padIndex
                                                }
                                                if (noteRow != hitRow) return@firstOrNull false
                                                val noteLeft = (n.tick * 0.5f + n.shift) * stepWidthPx
                                                val noteW = (n.durationTicks * 0.5f * stepWidthPx).coerceAtLeast(stepWidthPx * 0.65f)
                                                startPos.x >= (noteLeft - stepWidthPx * 0.25f) &&
                                                    startPos.x <= (noteLeft + noteW + stepWidthPx * 0.25f)
                                            }

                                            if (hitNote != null) {
                                                // Tapped on an existing note: either Drag-Move it or Tap it
                                                val hitKey = hitNote.noteKey()
                                                val movingSet = if (hitKey in curSelected && curSelected.size > 1) {
                                                    curSelected
                                                } else {
                                                    setOf(hitKey)
                                                }
                                                var isDraggingNote = false
                                                var lastPos = startPos

                                                while (true) {
                                                    val evt = awaitPointerEvent()
                                                    val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!ch.pressed) {
                                                        lastPos = ch.position
                                                        break
                                                    }
                                                    lastPos = ch.position
                                                    val dist = (ch.position - startPos).getDistance()
                                                    if (!isDraggingNote && dist > touchSlop) {
                                                        isDraggingNote = true
                                                        dragMovingKeys = movingSet
                                                    }
                                                    if (isDraggingNote) {
                                                        ch.consume()
                                                        dragPreviewDeltaSteps = (ch.position.x - startPos.x) / stepWidthPx
                                                        dragPreviewDeltaRows = ((ch.position.y - startPos.y) / trackHeightPx).roundToInt()
                                                    }
                                                }

                                                if (isDraggingNote) {
                                                    val finalDeltaSteps = (lastPos.x - startPos.x) / stepWidthPx
                                                    val finalDeltaRows = ((lastPos.y - startPos.y) / trackHeightPx).roundToInt()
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
                                                        if (hitKey in curSelected && curSelected.size == 1) {
                                                            onCommitNotes(curNotes.filterNot { it.noteKey() == hitKey })
                                                            selectedNoteKeys = curSelected - hitKey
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
                                                        selectedNoteKeys = if (hitKey in curSelected) curSelected - hitKey else curSelected + hitKey
                                                    }
                                                }
                                            } else {
                                                // Pressed empty space: either Hold+Drag Marquee [1] or Quick Tap Place/Clear
                                                var isMarquee = false
                                                var cancelledByScroll = false
                                                var lastPos = startPos

                                                while (true) {
                                                    val evt = awaitPointerEvent()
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

                                                if (isMarquee) {
                                                    val mStart = marqueeStart ?: startPos
                                                    val mEnd = marqueeEnd ?: lastPos
                                                    selectedNoteKeys = PatternBankUtils.findNotesIntersectingRect(
                                                        notes = curNotes,
                                                        isMelodicMode = curMelodic,
                                                        activeEditPad = curPad,
                                                        scaleRows = curRows,
                                                        startX = mStart.x,
                                                        startY = mStart.y,
                                                        endX = mEnd.x,
                                                        endY = mEnd.y,
                                                        stepWidthPx = stepWidthPx,
                                                        trackHeightPx = trackHeightPx
                                                    )
                                                    marqueeStart = null
                                                    marqueeEnd = null
                                                } else if (!cancelledByScroll) {
                                                    val totalDist = (lastPos - startPos).getDistance()
                                                    if (totalDist <= touchSlop * 1.5f) {
                                                        if (curPencil) {
                                                            val rawStep = (startPos.x / stepWidthPx).coerceIn(0f, curLen.toFloat() - 0.1f)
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
                                                                pitchOffset = targetPitch
                                                            )
                                                            val merged = PatternBankUtils.mergeDeduplicated(curNotes, listOf(newNote))
                                                            onCommitNotes(merged)
                                                            selectedNoteKeys = setOf(newNote.noteKey())
                                                            if (curPads[targetPad]?.isLoaded == true) {
                                                                NativeEngine.triggerPad(targetPad, newNote.velocity, targetPitch.toFloat())
                                                            }
                                                        } else {
                                                            selectedNoteKeys = emptySet()
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                            ) {
                                // 1. Row backgrounds & horizontal dividers
                                for (r in 0 until rowCount) {
                                    val y = r * trackHeightPx
                                    val rowColor = if (isMelodicMode) {
                                        val sRow = scaleRows.getOrNull(r)
                                        when {
                                            sRow?.isRoot == true -> KoalaCyan.copy(alpha = 0.10f)
                                            sRow?.isBlackKey == true -> PianoRollTrackOdd
                                            else -> PianoRollTrackEven
                                        }
                                    } else {
                                        if (r == activeEditPad) Color.White.copy(alpha = 0.06f)
                                        else if (r % 2 == 0) PianoRollTrackEven else PianoRollTrackOdd
                                    }
                                    drawRect(
                                        color = rowColor,
                                        topLeft = Offset(0f, y),
                                        size = Size(size.width, trackHeightPx)
                                    )
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.08f),
                                        start = Offset(0f, y + trackHeightPx),
                                        end = Offset(size.width, y + trackHeightPx),
                                        strokeWidth = 0.75.dp.toPx()
                                    )
                                }

                                // 2. Vertical bar / beat / snap grid lines
                                val effInc = snapGrid.effectiveStepIncrement(zoomX).coerceAtLeast(0.25f)
                                val stepDivisor = when {
                                    effInc <= 0.3f -> 4
                                    effInc <= 0.6f -> 2
                                    else -> 1
                                }
                                val totalLines = lengthSteps * stepDivisor
                                for (i in 0..totalLines) {
                                    val stepPos = i.toFloat() / stepDivisor.toFloat()
                                    val x = stepPos * stepWidthPx
                                    val isBar = (i % (16 * stepDivisor) == 0)
                                    val isBeat = (i % (4 * stepDivisor) == 0)
                                    val isStep = (i % stepDivisor == 0)
                                    drawLine(
                                        color = Color.White.copy(
                                            alpha = when {
                                                isBar -> 0.28f
                                                isBeat -> 0.16f
                                                snapGrid.isFree -> 0.03f
                                                isStep -> 0.08f
                                                else -> 0.04f
                                            }
                                        ),
                                        start = Offset(x, 0f),
                                        end = Offset(x, size.height),
                                        strokeWidth = if (isBar) 1.5.dp.toPx() else 0.75.dp.toPx()
                                    )
                                }

                                // 3. Draw Note Rectangles (with FL shift + live drag preview!)
                                visibleNotes.forEach { n ->
                                    val key = n.noteKey()
                                    val isSelected = key in selectedNoteKeys
                                    val isDraggingThis = key in dragMovingKeys

                                    val baseRow = if (isMelodicMode) {
                                        scaleRows.indexOfFirst { it.pitchOffset == n.pitchOffset }
                                            .takeIf { it >= 0 } ?: return@forEach
                                    } else {
                                        n.padIndex
                                    }

                                    val displayStep = (n.tick * 0.5f + n.shift) + if (isDraggingThis) dragPreviewDeltaSteps else 0f
                                    val displayRow = if (isDraggingThis) {
                                        (baseRow + dragPreviewDeltaRows).coerceIn(0, (rowCount - 1).coerceAtLeast(0))
                                    } else baseRow

                                    val baseStepX = (n.tick * 0.5f) * stepWidthPx
                                    val shiftedX = (displayStep * stepWidthPx).coerceAtLeast(0f)
                                    val noteW = (n.durationTicks * 0.5f * stepWidthPx).coerceAtLeast(stepWidthPx * 0.45f)
                                    val noteY = displayRow * trackHeightPx + 2.dp.toPx()
                                    val noteH = trackHeightPx - 4.dp.toPx()

                                    if (!isDraggingThis && abs(n.shift) >= 0.02f) {
                                        drawLine(
                                            color = PastelYellow.copy(alpha = 0.55f),
                                            start = Offset(baseStepX, noteY),
                                            end = Offset(baseStepX, noteY + noteH),
                                            strokeWidth = 1.5.dp.toPx()
                                        )
                                    }

                                    val brightness = PatternBankUtils.velocityToBrightness(n.velocity)
                                    val rawNoteColor = when {
                                        isDraggingThis -> KoalaCyan
                                        isSelected -> PianoRollNoteBright
                                        else -> PianoRollNoteFill
                                    }
                                    val velShadedColor = if (isDraggingThis) rawNoteColor else rawNoteColor.copy(
                                        red = (rawNoteColor.red * brightness).coerceIn(0f, 1f),
                                        green = (rawNoteColor.green * brightness).coerceIn(0f, 1f),
                                        blue = (rawNoteColor.blue * brightness).coerceIn(0f, 1f)
                                    )

                                    drawRoundRect(
                                        color = velShadedColor,
                                        topLeft = Offset(shiftedX, noteY),
                                        size = Size(noteW, noteH),
                                        cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                                    )

                                    drawRect(
                                        color = Color.White.copy(alpha = 0.28f * brightness),
                                        topLeft = Offset(shiftedX, noteY),
                                        size = Size(noteW, 2.5.dp.toPx())
                                    )

                                    if (isSelected || isDraggingThis) {
                                        drawRoundRect(
                                            color = Color.White.copy(alpha = 0.92f),
                                            topLeft = Offset(shiftedX - 2.dp.toPx(), noteY - 2.dp.toPx()),
                                            size = Size(noteW + 4.dp.toPx(), noteH + 4.dp.toPx()),
                                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                            style = Stroke(width = 1.5.dp.toPx())
                                        )
                                    }
                                }

                                // 4. Playhead vertical cursor
                                if (isPlaying) {
                                    val phX = playheadStepFloat * stepWidthPx
                                    drawLine(
                                        color = KoalaCyan,
                                        start = Offset(phX, 0f),
                                        end = Offset(phX, size.height),
                                        strokeWidth = 2.dp.toPx()
                                    )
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
                                        color = KoalaCyan.copy(alpha = 0.18f),
                                        topLeft = Offset(minX, minY),
                                        size = Size(rectW, rectH)
                                    )
                                    drawRect(
                                        color = KoalaCyan,
                                        topLeft = Offset(minX, minY),
                                        size = Size(rectW, rectH),
                                        style = Stroke(width = 1.5.dp.toPx())
                                    )
                                }
                            }
                        }
                    }
                }

                // 3c. KOALA FLOATING WHITE CONTEXT BUBBLE: [< | LEGATO | REVERSE | 200% | 50% | REPEAT]
                if (primarySelectedNote != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp, start = 12.dp, end = 12.dp)
                            .testTag("pr_note_context_bubble")
                    ) {
                        KoalaNoteContextBubble(
                            showExtra = showExtraContextActions,
                            onToggleExtra = { showExtraContextActions = !showExtraContextActions },
                            onLegato = {
                                onCommitNotes(PatternBankUtils.applyLegato(notes, selectedNoteKeys, lengthSteps))
                            },
                            onReverse = {
                                onCommitNotes(PatternBankUtils.applyReverse(notes, selectedNoteKeys, lengthSteps))
                            },
                            on200 = {
                                onCommitNotes(PatternBankUtils.applyScale200(notes, selectedNoteKeys, lengthSteps))
                            },
                            on50 = {
                                onCommitNotes(PatternBankUtils.applyScale50(notes, selectedNoteKeys, lengthSteps))
                            },
                            onRepeat = {
                                val (updated, newSel) = PatternBankUtils.applyRepeat(notes, selectedNoteKeys, lengthSteps)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            },
                            onDelete = {
                                onCommitNotes(notes.filterNot { it.noteKey() in selectedNoteKeys })
                                selectedNoteKeys = emptySet()
                            },
                            onShiftPlus70 = {
                                val updated = PatternBankUtils.applyBatchShift(notes, batchTargets, 0.70f)
                                onCommitNotes(updated)
                            }
                        )
                    }
                }

                // 3d. DYNAMICALLY ANCHORED DARK GLASS SELECTION MENU (Auto-flip at screen bounds)
                if (selectedNotes.isNotEmpty() && !showArpPanel && gridViewportPx.width > 0 && gridViewportPx.height > 0) {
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
                    val menuWidthPx = with(density) { 296.dp.toPx().coerceAtMost(gridViewportPx.width.toFloat() - 16f) }
                    val menuHeightPx = with(density) { 52.dp.toPx() }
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
                        accentColor = KoalaCyan,
                        modifier = Modifier
                            .offset { IntOffset(anchor.xPx.roundToInt(), anchor.yPx.roundToInt()) }
                            .width(with(density) { menuWidthPx.toDp() })
                            .testTag("pr_floating_sel_menu")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FloatingGlassBtn("COPY", "pr_sel_copy", KoalaCyan) {
                                clipboardNotes = selectedNotes
                            }
                            FloatingGlassBtn("CUT", "pr_sel_cut", PastelYellow) {
                                clipboardNotes = selectedNotes
                                onCommitNotes(notes.filterNot { it.noteKey() in selectedNoteKeys })
                                selectedNoteKeys = emptySet()
                            }
                            FloatingGlassBtn("DUPLICATE", "pr_sel_dup", PastelPink) {
                                val (updated, newSel) = PatternBankUtils.applyRepeat(notes, selectedNoteKeys, lengthSteps)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            }
                            FloatingGlassBtn("ARP", "pr_sel_arp", Color(0xFFFFB300)) {
                                arpConfig = arpConfig.copy(scope = ArpScope.SELECTED)
                                showArpPanel = true
                            }
                            FloatingGlassBtn("QUANTIZE", "pr_sel_quantize", KoalaCyan) {
                                val (updated, newSel) = PatternBankUtils.quantizeNotes(notes, selectedNoteKeys, snapGrid, lengthSteps, zoomX)
                                onCommitNotes(updated)
                                selectedNoteKeys = newSel
                            }
                            FloatingGlassBtn("DELETE", "pr_sel_delete", KoalaCoral) {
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
                    accentColor = PastelYellow,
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
                                color = PastelYellow
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                ArpScope.entries.forEach { sc ->
                                    val sel = arpConfig.scope == sc
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (sel) KoalaCyan.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f))
                                            .border(1.dp, if (sel) KoalaCyan else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                            .clickable { arpConfig = arpConfig.copy(scope = sc) }
                                            .padding(horizontal = 8.dp)
                                            .testTag("pr_arp_scope_${sc.name.lowercase()}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(sc.label, fontFamily = HelveticaFontFamily, fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (sel) KoalaCyan else Color.White)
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
                                        .background(if (sel) PastelYellow else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) PastelYellow else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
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
                                        .background(if (sel) KoalaCyan else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) KoalaCyan else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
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
                                        .background(if (sel) PastelPink else Color.White.copy(alpha = 0.06f))
                                        .border(1.dp, if (sel) PastelPink else Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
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
                                    colors = SliderDefaults.colors(thumbColor = KoalaCyan, activeTrackColor = KoalaCyan)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("SWING ${(arpConfig.swing * 100).roundToInt()}%", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = Color.White)
                                Slider(
                                    value = arpConfig.swing,
                                    onValueChange = { arpConfig = arpConfig.copy(swing = it) },
                                    valueRange = 0.0f..1.0f,
                                    colors = SliderDefaults.colors(thumbColor = PastelYellow, activeTrackColor = PastelYellow)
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
                                    .background(if (isArpPreviewPlaying) KoalaCoral else Color.White.copy(alpha = 0.10f))
                                    .border(1.dp, if (isArpPreviewPlaying) KoalaCoral else KoalaCyan, RoundedCornerShape(6.dp))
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
                                    .background(PastelYellow)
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

            // 4. [3] COLLECTIVE / SINGLE FL STUDIO SHIFT + VELOCITY + LEN INSPECTOR STRIP
            if (primarySelectedNote != null || showVelocityLane) {
                Surface(
                    color = KoalaPanelWine,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, PastelYellow.copy(alpha = 0.45f)),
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
                                color = PastelYellow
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
                                                .background(if (abs(targetNote.shift - 0.70f) < 0.03f) PastelYellow else RetroDarkBg)
                                                .border(1.dp, PastelYellow, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "+70%",
                                                fontFamily = HelveticaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = if (abs(targetNote.shift - 0.70f) < 0.03f) Color.Black else PastelYellow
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
                                                .background(RetroDarkBg)
                                                .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "0%",
                                                fontFamily = HelveticaFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 9.sp,
                                                color = RetroTextPrimary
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
                                    accentColor = PastelYellow,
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
                                    accentColor = KoalaCyan,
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
                                        color = RetroTextSecondary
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
                                                    .background(RetroDarkBg)
                                                    .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("-", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = RetroTextPrimary)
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
                                                    .background(RetroDarkBg)
                                                    .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                            ) {
                                                Text("+", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, color = RetroTextPrimary)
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
                        .background(Color(0xFF151416))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .background(if (isPencilMode) KoalaCyan else Color.Transparent)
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
                            .background(if (showVelocityLane) KoalaCyan else Color.Transparent)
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
                            .background(Color(0xFF151416))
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
                                color = KoalaCyan,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Snap Grid",
                                tint = KoalaCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = showSnapMenu,
                        onDismissRequest = { showSnapMenu = false },
                        modifier = Modifier.background(KoalaPanelWine)
                    ) {
                        SnapGrid.values().forEach { grid ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = grid.label,
                                        fontFamily = HelveticaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = if (grid == snapGrid) KoalaCyan else RetroTextPrimary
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
                        .background(Color(0xFF151416))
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
                                imageVector = Icons.Default.Undo,
                                contentDescription = "Undo",
                                tint = if (canUndo) Color.White else RetroTextDisabled,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "UNDO",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (canUndo) Color.White else RetroTextDisabled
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
                                color = if (canRedo) Color.White else RetroTextDisabled
                            )
                            Icon(
                                imageVector = Icons.Default.Redo,
                                contentDescription = "Redo",
                                tint = if (canRedo) Color.White else RetroTextDisabled,
                                modifier = Modifier.size(14.dp)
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
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun FloatingGlassBtn(
    label: String,
    tag: String,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.14f))
            .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp)
            .testTag(tag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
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
                .clip(RoundedCornerShape(4.dp))
                .background(accent.copy(alpha = 0.16f))
                .border(1.dp, accent, RoundedCornerShape(4.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Text(
                text = label,
                fontFamily = HelveticaFontFamily,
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(modifier = Modifier.size(width = 16.dp, height = 8.dp)) {
            val path = Path().apply {
                moveTo(size.width / 2f, 0f)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            drawPath(path, Color.White)
        }

        Surface(
            color = Color.White,
            shape = RoundedCornerShape(6.dp),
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
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = KoalaCoral,
            maxLines = 1
        )
    }
}

@Composable
private fun BubbleDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(26.dp)
            .background(Color(0xFFE0D8DC))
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
