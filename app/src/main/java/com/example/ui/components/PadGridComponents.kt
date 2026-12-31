package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import com.example.ui.theme.xperiaSkeuomorphicBevel
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.NativeEngine
import com.example.PAD_COLORS
import com.example.PadUiModel
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

data class KoalaPadDropPrompt(
    val sourcePadIndex: Int,
    val targetPadIndex: Int
)

@Composable
fun PadGrid4x4(
    modifier: Modifier = Modifier,
    pads: Map<Int, PadUiModel>,
    bankOffset: Int = 0,
    selectedPadIndex: Int,
    isEnabled: Boolean = true,
    bankBounds: Map<Int, Rect> = emptyMap(),
    onBankHoverChanged: ((Int?) -> Unit)? = null,
    onSelectBank: ((Int) -> Unit)? = null,
    onSelectPad: (Int) -> Unit,
    onEmptyPadTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onPadDragDrop: ((srcPad: Int, dstPad: Int) -> Unit)? = null,
    onPadGearTap: ((Int) -> Unit)? = null,
    onPadPianoTap: ((Int) -> Unit)? = null,
    onUpdatePadMidiConfig: ((padIndex: Int, rootNote: String, scale: MusicalScale, midiKeyboardMode: Boolean) -> Unit)? = null,
    externalHighlightedPad: Int? = null,
    isPatternDragActive: Boolean = false,
    onPadBoundsChanged: ((Int, Rect) -> Unit)? = null,
    isEditMode: Boolean = false,
    padSlotOrder: List<Int> = DEFAULT_PAD_SLOT_ORDER,
    padSizes: Map<Int, Float> = emptyMap(),
    onPadEditReorder: ((srcPadIndex: Int, targetVisualSlotInBank: Int) -> Unit)? = null,
    onPadEditResize: ((padIndex: Int, newScale: Float) -> Unit)? = null,
    isCopyMode: Boolean = false,
    isDeleteMode: Boolean = false,
    deleteSelectedPads: Set<Int> = emptySet(),
    onToggleDeletePad: ((Int) -> Unit)? = null,
    onCopyPadDragDrop: ((srcPad: Int, dstPad: Int) -> Unit)? = null,
    onEmptyPadLongPress: ((Int) -> Unit)? = null,
    activePlaybackMask: Long = 0L
) {
    val visuals = LocalPadForgeVisuals.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val padBounds = remember { mutableStateMapOf<Int, Rect>() }
    var gridRootBounds by remember { mutableStateOf(Rect.Zero) }

    var draggingPadIndex by remember { mutableStateOf<Int?>(null) }
    var dragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredPadIndex by remember { mutableStateOf<Int?>(null) }
    var hoveredVisualSlot by remember { mutableStateOf<Int?>(null) }
    var hoveredBankIndex by remember { mutableStateOf<Int?>(null) }

    val activeKeyboardPad = remember(selectedPadIndex, pads[selectedPadIndex]?.midiKeyboardMode, pads.size) {
        val sel = pads[selectedPadIndex]
        if (sel?.midiKeyboardMode == true) sel
        else {
            var found: PadUiModel? = null
            for (i in 0 until 64) {
                val p = pads[i]
                if (p?.midiKeyboardMode == true) {
                    found = p
                    break
                }
            }
            found
        }
    }

    // Clear stale bounds outside active bank when switching bank
    LaunchedEffect(bankOffset) {
        val validKeys = (bankOffset until bankOffset + 16).toSet()
        padBounds.keys.toList().filter { it !in validKeys }.forEach { padBounds.remove(it) }
    }

    // Hovering over a bank tab during drag automatically switches bank after 320ms
    LaunchedEffect(hoveredBankIndex, draggingPadIndex) {
        val targetB = hoveredBankIndex
        if (draggingPadIndex != null && targetB != null && targetB != bankOffset / 16) {
            delay(320L)
            onSelectBank?.invoke(targetB)
        }
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { gridRootBounds = it.boundsInRoot() }
            .testTag("pad_grid_4x4")
    ) {
        if (activeKeyboardPad != null) {
            var octaveShift by remember(activeKeyboardPad.index) { mutableIntStateOf(-1) }
            var showRootMenu by remember { mutableStateOf(false) }
            var showScaleMenu by remember { mutableStateOf(false) }
            var isChordCheatMode by remember(activeKeyboardPad.index) { mutableStateOf(false) }
            var activeChordPackIdx by remember { mutableIntStateOf(0) }
            var activeGlissandoKey by remember { mutableIntStateOf(-1) }
            val kbdCellBounds = remember { mutableStateMapOf<Int, Rect>() }
            var kbdGridRootTopLeft by remember { mutableStateOf(Offset.Zero) }
            val keyMap = remember(activeKeyboardPad.rootNote, activeKeyboardPad.scale, octaveShift) {
                PatternBankUtils.buildPadMidiKeyboardMap(
                    rootSemitone = PatternBankUtils.rootNameToSemitone(activeKeyboardPad.rootNote),
                    scale = activeKeyboardPad.scale,
                    baseOctaveShift = octaveShift
                )
            }
            val activePack = CHORD_CHEAT_PACKS[activeChordPackIdx.coerceIn(0, CHORD_CHEAT_PACKS.lastIndex)]
            val rootSemitone = PatternBankUtils.rootNameToSemitone(activeKeyboardPad.rootNote)

            fun triggerChordVoices(padIdx: Int, basePitchOffset: Int, intervals: List<Int>, velocity: Float) {
                // Strictly only fire chords when the user explicitly toggled Chord Cheat ON in Piano Pad
                if (!isChordCheatMode) return
                intervals.forEach { iv ->
                    NativeEngine.triggerPad(padIdx, velocity, (basePitchOffset + iv).toFloat())
                }
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // MIDI Keyboard / Chord Cheat Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(visuals.padTileCornerDp))
                        .background(visuals.editorBg)
                        .border(1.dp, visuals.accentPrimary, RoundedCornerShape(visuals.padTileCornerDp))
                        .padding(horizontal = 4.dp)
                        .testTag("pad_midi_kbd_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = padSymbolLabel(activeKeyboardPad.index),
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = visuals.accentPrimary,
                        maxLines = 1
                    )

                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isChordCheatMode) visuals.accentSecondary else Color.Transparent)
                            .clickable { isChordCheatMode = !isChordCheatMode }
                            .padding(horizontal = 4.dp)
                            .testTag("pad_kbd_chord_mode_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isChordCheatMode) "CHORD ON" else "CHORDS",
                            fontFamily = visuals.bodyFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 8.sp,
                            color = if (isChordCheatMode) visuals.onAccentSecondary else visuals.accentSecondary
                        )
                    }

                    Box {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { showRootMenu = true }
                                .padding(horizontal = 4.dp)
                                .testTag("pad_kbd_root_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activeKeyboardPad.rootNote,
                                fontFamily = visuals.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = visuals.textPrimary
                            )
                        }
                        DropdownMenu(expanded = showRootMenu, onDismissRequest = { showRootMenu = false }) {
                            PatternBankUtils.ROOT_NOTE_NAMES.forEach { rn ->
                                DropdownMenuItem(
                                    text = { Text(rn, fontFamily = HelveticaFontFamily, fontSize = 11.sp) },
                                    onClick = {
                                        showRootMenu = false
                                        onUpdatePadMidiConfig?.invoke(
                                            activeKeyboardPad.index,
                                            rn,
                                            activeKeyboardPad.scale,
                                            true
                                        )
                                    }
                                )
                            }
                        }
                    }

                    if (isChordCheatMode) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { activeChordPackIdx = (activeChordPackIdx + 1) % CHORD_CHEAT_PACKS.size }
                                .padding(horizontal = 4.dp)
                                .testTag("pad_kbd_chord_pack_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = activePack.label,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = visuals.accentSecondary,
                                maxLines = 1
                            )
                        }
                    } else {
                        Box(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clickable { showScaleMenu = true }
                                    .padding(horizontal = 4.dp)
                                    .testTag("pad_kbd_scale_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = activeKeyboardPad.scale.label,
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 8.sp,
                                    color = visuals.accentSecondary,
                                    maxLines = 1
                                )
                            }
                            DropdownMenu(expanded = showScaleMenu, onDismissRequest = { showScaleMenu = false }) {
                                MusicalScale.entries.forEach { sc ->
                                    DropdownMenuItem(
                                        text = { Text(sc.label, fontFamily = HelveticaFontFamily, fontSize = 11.sp) },
                                        onClick = {
                                            showScaleMenu = false
                                            onUpdatePadMidiConfig?.invoke(
                                                activeKeyboardPad.index,
                                                activeKeyboardPad.rootNote,
                                                sc,
                                                true
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clickable { octaveShift = if (octaveShift >= 1) -2 else octaveShift + 1 }
                            .testTag("pad_kbd_oct_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "OCT${if (octaveShift >= 0) "+$octaveShift" else "$octaveShift"}",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = Color.White
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clickable {
                                if (onUpdatePadMidiConfig != null) {
                                    onUpdatePadMidiConfig(
                                        activeKeyboardPad.index,
                                        activeKeyboardPad.rootNote,
                                        activeKeyboardPad.scale,
                                        false
                                    )
                                } else {
                                    onPadPianoTap?.invoke(activeKeyboardPad.index)
                                }
                            }
                            .testTag("pad_kbd_exit_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Exit Piano Keyboard Mode",
                            tint = visuals.accentSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 4x4 Playable MIDI Keyboard Scale Grid (with glissando drag-to-play) OR Ready-Made Chord Cheat Grid
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .onGloballyPositioned { kbdGridRootTopLeft = it.boundsInRoot().topLeft }
                        .pointerInput(activeKeyboardPad.index, isChordCheatMode, activePack.id, rootSemitone, octaveShift, keyMap, isEnabled, isEditMode) {
                            if (!isEnabled || isEditMode) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val padIdx = activeKeyboardPad.index
                                fun slotAt(localPos: Offset): Int {
                                    val rootPt = kbdGridRootTopLeft + localPos
                                    return kbdCellBounds.entries.firstOrNull { it.value.contains(rootPt) }?.key ?: -1
                                }
                                fun fireSlot(slotIdx: Int, vel: Float) {
                                    if (slotIdx !in 0..15) return
                                    if (isChordCheatMode) {
                                        val chord = activePack.chords[slotIdx % activePack.chords.size]
                                        val octAdd = (slotIdx / 8) * 12
                                        triggerChordVoices(padIdx, rootSemitone + octaveShift * 12 + octAdd, chord.intervals, vel)
                                    } else {
                                        val keyInfo = keyMap[slotIdx]
                                        NativeEngine.triggerPad(padIdx, vel, keyInfo.pitchOffset.toFloat())
                                    }
                                }
                                val startVel = if (down.pressure > 0.02f) {
                                    down.pressure.coerceIn(0.15f, 1.0f)
                                } else {
                                    NativeEngine.getFixedVelocity()
                                }
                                val firstSlot = slotAt(down.position)
                                activeGlissandoKey = firstSlot
                                fireSlot(firstSlot, startVel)
                                while (true) {
                                    val evt = awaitPointerEvent()
                                    val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!ch.pressed) {
                                        NativeEngine.releasePad(padIdx)
                                        activeGlissandoKey = -1
                                        break
                                    }
                                    val nextSlot = slotAt(ch.position)
                                    if (nextSlot in 0..15 && nextSlot != activeGlissandoKey) {
                                        activeGlissandoKey = nextSlot
                                        val vel = if (ch.pressure > 0.02f) ch.pressure.coerceIn(0.15f, 1.0f) else NativeEngine.getFixedVelocity()
                                        fireSlot(nextSlot, vel)
                                    }
                                }
                            }
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (row in 0 until 4) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            for (col in 0 until 4) {
                                val slotIdx = (3 - row) * 4 + col
                                val keyPressed = activeGlissandoKey == slotIdx
                                if (isChordCheatMode) {
                                    val chord = activePack.chords[slotIdx % activePack.chords.size]
                                    val isUpperOctave = slotIdx >= 8
                                    val rootName = PatternBankUtils.ROOT_NOTE_NAMES[rootSemitone]
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .onGloballyPositioned { kbdCellBounds[slotIdx] = it.boundsInRoot() }
                                            .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                            .background(
                                                when {
                                                    keyPressed -> visuals.textPrimary
                                                    isUpperOctave -> visuals.accentSecondary.copy(alpha = 0.24f)
                                                    else -> visuals.accentPrimary.copy(alpha = 0.26f)
                                                }
                                            )
                                            .border(
                                                width = if (keyPressed) 2.dp else 1.dp,
                                                color = if (keyPressed) visuals.textPrimary else if (isUpperOctave) visuals.accentSecondary else visuals.accentPrimary,
                                                shape = RoundedCornerShape(visuals.padTileCornerDp)
                                            )
                                            .testTag("pad_kbd_chord_$slotIdx"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "$rootName${chord.name}",
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 11.sp,
                                                color = if (keyPressed) visuals.bgPrimary else visuals.textPrimary
                                            )
                                            Text(
                                                text = if (isUpperOctave) "${chord.genre} +OCT" else chord.genre,
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 7.sp,
                                                color = if (keyPressed) visuals.bgPrimary.copy(alpha = 0.72f) else visuals.textSecondary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                } else {
                                    val keyInfo = keyMap[slotIdx]
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .onGloballyPositioned { kbdCellBounds[slotIdx] = it.boundsInRoot() }
                                            .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                            .background(
                                                when {
                                                    keyPressed -> visuals.textPrimary
                                                    keyInfo.isRoot -> visuals.accentPrimary.copy(alpha = 0.28f)
                                                    else -> visuals.bgTileLoaded.copy(alpha = 0.72f)
                                                }
                                            )
                                            .border(
                                                width = if (keyPressed || keyInfo.isRoot) 2.dp else 1.dp,
                                                color = if (keyPressed) visuals.textPrimary else if (keyInfo.isRoot) visuals.accentPrimary else visuals.borderColor,
                                                shape = RoundedCornerShape(visuals.padTileCornerDp)
                                            )
                                            .testTag("pad_kbd_key_${keyInfo.gridSlot}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = keyInfo.noteName,
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Black,
                                                fontSize = 12.sp,
                                                color = if (keyPressed) visuals.bgPrimary else if (keyInfo.isRoot) visuals.textPrimary else visuals.onTileLoaded
                                            )
                                            Text(
                                                text = "${if (keyInfo.pitchOffset >= 0) "+" else ""}${keyInfo.pitchOffset}st",
                                                fontFamily = visuals.bodyFont,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 8.sp,
                                                color = if (keyPressed) visuals.bgPrimary.copy(alpha = 0.72f) else if (keyInfo.isRoot) visuals.accentPrimary else visuals.onTileLoaded.copy(alpha = 0.75f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (row in 0 until 4) {
                    val rowSlots = remember(bankOffset, padSlotOrder, row) {
                        (0 until 4).map { col ->
                            val visSlot = row * 4 + col
                            val padIdx = padSlotOrder.getOrElse(bankOffset + visSlot) { bankOffset + visSlot }
                            visSlot to padIdx
                        }
                    }
                    // Row weight reflects average pinched scale of its pads so neighbors reflow without overlap
                    val rowWeight = remember(rowSlots, padSizes) {
                        var sum = 0f
                        for ((_, idx) in rowSlots) {
                            sum += (padSizes[idx] ?: 1.0f).coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)
                        }
                        (sum / 4f).coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(rowWeight),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for ((visSlot, index) in rowSlots) {
                            val pad = pads[index] ?: PadUiModel(index)
                            val color = PAD_COLORS[index % PAD_COLORS.size]
                            val padSizeScale = (padSizes[index] ?: 1.0f).coerceIn(MIN_PAD_SIZE_SCALE, MAX_PAD_SIZE_SCALE)
                            val isDropHover = (hoveredPadIndex == index && draggingPadIndex != null && draggingPadIndex != index) ||
                                (isEditMode && hoveredVisualSlot == visSlot && draggingPadIndex != null && draggingPadIndex != index) ||
                                (externalHighlightedPad == index)

                            PadCell(
                                modifier = Modifier
                                    .weight(padSizeScale)
                                    .fillMaxHeight()
                                    .onGloballyPositioned { coords ->
                                        val rect = coords.boundsInRoot()
                                        padBounds[index] = rect
                                        onPadBoundsChanged?.invoke(index, rect)
                                    },
                                pad = pad,
                                color = color,
                                isSelected = index == selectedPadIndex,
                                isPlaybackActive = (activePlaybackMask and (1L shl index)) != 0L,
                                isDropHovered = isDropHover,
                                isPatternTargetAvailable = isPatternDragActive,
                                isBeingDragged = draggingPadIndex == index,
                                isEnabled = isEnabled,
                                isEditMode = isEditMode,
                                isCopyMode = isCopyMode,
                                isDeleteMode = isDeleteMode,
                                isSelectedForDelete = index in deleteSelectedPads,
                                onToggleDeletePad = onToggleDeletePad,
                                baseSizeScale = padSizeScale,
                                onEditResizeCommit = { pIdx, newScale ->
                                    onPadEditResize?.invoke(pIdx, clampGridSize(newScale))
                                },
                                onSelectPad = onSelectPad,
                                onEmptyPadTap = onEmptyPadTap,
                                onLongPress = { pIdx ->
                                    if (pads[pIdx]?.isLoaded != true && onEmptyPadLongPress != null) {
                                        onEmptyPadLongPress(pIdx)
                                    } else {
                                        onLongPress(pIdx)
                                    }
                                },
                                onPadGearTap = onPadGearTap,
                                onPadPianoTap = onPadPianoTap,
                                onHorizontalSwipe = { dir ->
                                    val curBank = bankOffset / 16
                                    val nextBank = (curBank + dir).coerceIn(0, 3)
                                    if (nextBank != curBank) {
                                        onSelectBank?.invoke(nextBank)
                                    }
                                },
                                onStartDrag = { srcIdx, localPos ->
                                    val cellRect = padBounds[srcIdx] ?: Rect.Zero
                                    draggingPadIndex = srcIdx
                                    dragRootOffset = Offset(cellRect.left + localPos.x, cellRect.top + localPos.y)
                                    hoveredPadIndex = null
                                    hoveredVisualSlot = visSlot
                                    hoveredBankIndex = null
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onMoveDrag = { srcIdx, localPos ->
                                    val cellRect = padBounds[srcIdx] ?: Rect.Zero
                                    val rootPt = Offset(cellRect.left + localPos.x, cellRect.top + localPos.y)
                                    dragRootOffset = rootPt
                                    val hitPad = padBounds.entries.firstOrNull { (k, rect) ->
                                        k != srcIdx && rect.contains(rootPt)
                                    }?.key
                                    hoveredPadIndex = hitPad
                                    hoveredVisualSlot = if (hitPad != null) {
                                        val bankSlice = (bankOffset until bankOffset + 16)
                                            .map { padSlotOrder.getOrElse(it) { it } }
                                        bankSlice.indexOf(hitPad).takeIf { it >= 0 }
                                    } else if (gridRootBounds != Rect.Zero) {
                                        // Nearest valid magnetic slot inside the 4x4 grid
                                        val relX = ((rootPt.x - gridRootBounds.left) / gridRootBounds.width.coerceAtLeast(1f)).coerceIn(0f, 0.999f)
                                        val relY = ((rootPt.y - gridRootBounds.top) / gridRootBounds.height.coerceAtLeast(1f)).coerceIn(0f, 0.999f)
                                        ((relY * 4f).toInt().coerceIn(0, 3) * 4) + (relX * 4f).toInt().coerceIn(0, 3)
                                    } else null
                                    val hitBank = bankBounds.entries.firstOrNull { (_, rect) ->
                                        rect.contains(rootPt)
                                    }?.key
                                    if (hoveredBankIndex != hitBank) {
                                        hoveredBankIndex = hitBank
                                        onBankHoverChanged?.invoke(hitBank)
                                    }
                                },
                                onEndDrag = { srcIdx ->
                                    val dropPad = hoveredPadIndex
                                    val dropSlot = hoveredVisualSlot
                                    draggingPadIndex = null
                                    hoveredPadIndex = null
                                    hoveredVisualSlot = null
                                    hoveredBankIndex = null
                                    onBankHoverChanged?.invoke(null)
                                    if (isEditMode) {
                                        if (dropSlot != null && onPadEditReorder != null) {
                                            onPadEditReorder(srcIdx, dropSlot)
                                        }
                                    } else if (dropPad != null && dropPad != srcIdx) {
                                        if (isCopyMode && onCopyPadDragDrop != null) {
                                            onCopyPadDragDrop(srcIdx, dropPad)
                                        } else {
                                            onPadDragDrop?.invoke(srcIdx, dropPad)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Floating Koala-style drag preview card over the grid (with pulsing elevation in EDIT mode)
            val dragIdx = draggingPadIndex
            if (dragIdx != null && gridRootBounds != Rect.Zero) {
                val draggedPad = pads[dragIdx]
                val pulseTransition = rememberInfiniteTransition(label = "pad_drag_pulse")
                val pulseScale by pulseTransition.animateFloat(
                    initialValue = if (isEditMode) 1.03f else 1.0f,
                    targetValue = if (isEditMode) 1.11f else 1.0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 420),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "pad_drag_pulse_scale"
                )
                val localX = (dragRootOffset.x - gridRootBounds.left - with(density) { 36.dp.toPx() }).roundToInt()
                val localY = (dragRootOffset.y - gridRootBounds.top - with(density) { 36.dp.toPx() }).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(localX, localY) }
                        .size(72.dp)
                        .zIndex(50f)
                        .graphicsLayer {
                            alpha = 0.94f
                            scaleX = pulseScale
                            scaleY = pulseScale
                            shadowElevation = if (isEditMode) 22f else 10f
                        }
                        .clip(RoundedCornerShape(visuals.padTileCornerDp))
                        .background(
                            when {
                                isEditMode -> visuals.accentPrimary
                                isCopyMode -> visuals.accentPrimary
                                else -> visuals.accentSecondary
                            }
                        )
                        .border(2.dp, Color.White, RoundedCornerShape(visuals.padTileCornerDp))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isCopyMode && !isEditMode) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = null,
                                tint = visuals.onAccentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            PlayStationGlyph(bank = dragIdx / 16, tint = Color.White, glyphSize = 14.dp)
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = when {
                                isEditMode -> "SNAP"
                                isCopyMode -> "COPIAR"
                                else -> (draggedPad?.name ?: padSymbolLabel(dragIdx)).take(8)
                            },
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = if (isCopyMode && !isEditMode) visuals.onAccentPrimary else Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PadCell(
    modifier: Modifier = Modifier,
    pad: PadUiModel,
    color: Color,
    isSelected: Boolean,
    isPlaybackActive: Boolean = false,
    isDropHovered: Boolean,
    isPatternTargetAvailable: Boolean = false,
    isBeingDragged: Boolean,
    isEnabled: Boolean = true,
    isEditMode: Boolean = false,
    isCopyMode: Boolean = false,
    isDeleteMode: Boolean = false,
    isSelectedForDelete: Boolean = false,
    onToggleDeletePad: ((Int) -> Unit)? = null,
    baseSizeScale: Float = 1.0f,
    onEditResizeCommit: ((Int, Float) -> Unit)? = null,
    onSelectPad: (Int) -> Unit,
    onEmptyPadTap: (Int) -> Unit,
    onLongPress: (Int) -> Unit,
    onPadGearTap: ((Int) -> Unit)? = null,
    onPadPianoTap: ((Int) -> Unit)? = null,
    onHorizontalSwipe: (Int) -> Unit,
    onStartDrag: (Int, Offset) -> Unit,
    onMoveDrag: (Int, Offset) -> Unit,
    onEndDrag: (Int) -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    // Plain primitives for pointerInput so NO Compose State is read before triggering audio
    val padIndex = pad.index
    val isPadLoaded = pad.isLoaded

    var isPressed by remember { mutableStateOf(false) }
    var pinchScalePreview by remember { mutableStateOf(1.0f) }

    var liveTileAltPhase by remember { mutableStateOf(false) }
    val allowLiveTiles = visuals.isWp8 && visuals.liveTilesEnabled && isPadLoaded &&
        com.example.core.PerformanceScheduler.allowAmbientEffects()
    LaunchedEffect(allowLiveTiles) {
        if (allowLiveTiles) {
            delay(((padIndex * 430) % 2400).toLong())
            while (isActive) {
                delay(3200L)
                liveTileAltPhase = !liveTileAltPhase
            }
        } else {
            liveTileAltPhase = false
        }
    }

    val editPulseScale = if (isEditMode && isSelected) {
        val t = rememberInfiniteTransition(label = "pad_edit_pulse_$padIndex")
        val p by t.animateFloat(
            initialValue = 0.985f,
            targetValue = 1.02f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pad_edit_pulse_s"
        )
        p
    } else 1.0f

    val liveFlash = isPlaybackActive && !isEditMode && !isPressed && !isSelectedForDelete
    val scaleAnim by animateFloatAsState(
        targetValue = when {
            isPressed && !isEditMode -> 0.96f
            liveFlash -> 1.035f
            isDropHovered -> 1.04f
            else -> 1.0f
        },
        animationSpec = tween(durationMillis = if (liveFlash) 28 else 45),
        label = "pad_scale"
    )

    val deleteRed = Color(0xFFD32F2F)
    val baseBgColor = when {
        isSelectedForDelete -> deleteRed.copy(alpha = 0.88f)
        isPressed && !isEditMode -> Color.White
        isDropHovered && isCopyMode -> visuals.accentPrimary.copy(alpha = 0.88f)
        isDropHovered -> visuals.accentSecondary.copy(alpha = 0.85f)
        isPadLoaded && visuals.isWp8 && liveTileAltPhase -> visuals.accentSecondary
        isPadLoaded -> visuals.bgTileLoaded
        else -> visuals.bgTileEmpty
    }
    val bgColor = if (liveFlash) {
        androidx.compose.ui.graphics.lerp(baseBgColor, Color.White, 0.34f)
    } else baseBgColor
    val borderColor = when {
        isSelectedForDelete -> Color(0xFFFF6B6B)
        isDeleteMode && isPadLoaded -> deleteRed.copy(alpha = 0.55f)
        isEditMode && isSelected -> visuals.accentPrimary
        isEditMode -> visuals.accentSecondary.copy(alpha = 0.85f)
        isCopyMode && isPadLoaded -> visuals.accentPrimary
        isPressed -> visuals.textPrimary
        liveFlash -> Color.White
        isDropHovered -> visuals.textPrimary
        isPatternTargetAvailable -> visuals.accentPrimary
        isSelected -> if (visuals.isWp8) visuals.textPrimary else visuals.accentSecondary
        isPadLoaded -> visuals.bgTileLoaded.copy(alpha = 0.85f)
        else -> visuals.borderColor
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scaleAnim * editPulseScale * pinchScalePreview
                scaleY = scaleAnim * editPulseScale * pinchScalePreview
                alpha = when {
                    !isEnabled -> 0.45f
                    isBeingDragged -> 0.42f
                    else -> 1.0f
                }
                shadowElevation = if (isEditMode && isSelected) 12f else 0f
            }
            .clip(RoundedCornerShape(visuals.padTileCornerDp))
            .background(bgColor)
            .xperiaSkeuomorphicBevel(
                enabled = visuals.isSkeuomorphic && !isPressed,
                cornerRadius = visuals.padTileCornerDp,
                glossAlpha = if (isPadLoaded) 0.26f else 0.14f
            )
            .border(
                width = if (isEditMode || isPressed || liveFlash || isSelected || isDropHovered || isPatternTargetAvailable) 2.5.dp else 1.dp,
                color = if (visuals.isSkeuomorphic && isPadLoaded && !isSelected && !isPressed && !liveFlash && !isEditMode) Color(0xFF8DA0B8) else borderColor,
                shape = RoundedCornerShape(visuals.padTileCornerDp)
            )
            .pointerInput(padIndex, isPadLoaded, isEnabled, isEditMode, isCopyMode, isDeleteMode, baseSizeScale, onPadGearTap != null, onPadPianoTap != null) {
                if (!isEnabled) return@pointerInput
                val swipeThresholdPx = with(density) { 40.dp.toPx() }
                val dragMoveSlopPx = with(density) { 10.dp.toPx() }
                val cornerZonePx = with(density) { 26.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inTopRightGear = onPadGearTap != null &&
                        down.position.x >= (size.width - cornerZonePx) &&
                        down.position.y <= cornerZonePx
                    val inBottomRightPiano = onPadPianoTap != null &&
                        down.position.x >= (size.width - cornerZonePx) &&
                        down.position.y >= (size.height - cornerZonePx)
                    if (!isEditMode && (inTopRightGear || inBottomRightPiano)) {
                        return@awaitEachGesture
                    }

                    if (isEditMode) {
                        // EDIT MODE: HARD TRIGGER LOCK — zero audio trigger while pinching, corner-resizing, or dragging!
                        onSelectPad(padIndex)
                        val downPos = down.position
                        val downTime = down.uptimeMillis
                        val inResizeCorner = down.position.x >= (size.width - cornerZonePx) &&
                            down.position.y >= (size.height - cornerZonePx)
                        var dragStarted = false
                        var didPinch = false
                        var didCornerResize = false
                        var currentScale = baseSizeScale
                        var maxMovePx = 0f

                        while (true) {
                            val evt = awaitPointerEvent()
                            val pressedCount = evt.changes.count { it.pressed }
                            if (pressedCount >= 2) {
                                // Pinch to resize pad inside clamped grid bounds
                                val zoomDelta = evt.calculateZoom()
                                if (abs(zoomDelta - 1f) > 0.004f) {
                                    didPinch = true
                                    didCornerResize = false
                                    currentScale = clampGridSize(currentScale * zoomDelta)
                                    pinchScalePreview = (currentScale / baseSizeScale.coerceAtLeast(0.5f)).coerceIn(0.65f, 1.5f)
                                    evt.changes.forEach { it.consume() }
                                }
                                continue
                            }
                            if (pressedCount == 0) {
                                if (didPinch || didCornerResize) {
                                    pinchScalePreview = 1.0f
                                    onEditResizeCommit?.invoke(padIndex, currentScale)
                                } else if (dragStarted) {
                                    onEndDrag(padIndex)
                                }
                                break
                            }
                            val ch = evt.changes.firstOrNull { it.pressed } ?: break
                            if (!didPinch) {
                                val totalDx = ch.position.x - downPos.x
                                val totalDy = ch.position.y - downPos.y
                                val dist = kotlin.math.hypot(totalDx.toDouble(), totalDy.toDouble()).toFloat()
                                if (dist > maxMovePx) maxMovePx = dist
                                if (inResizeCorner && maxMovePx > dragMoveSlopPx * 0.6f) {
                                    didCornerResize = true
                                    ch.consume()
                                    val deltaNorm = ((totalDx + totalDy) * 0.5f) / size.width.coerceAtLeast(1).toFloat()
                                    currentScale = clampGridSize(baseSizeScale + deltaNorm * 1.1f)
                                    pinchScalePreview = (currentScale / baseSizeScale.coerceAtLeast(0.5f)).coerceIn(0.65f, 1.5f)
                                } else if (!didCornerResize) {
                                    val elapsed = ch.uptimeMillis - downTime
                                    if (!dragStarted && (elapsed >= 190L || maxMovePx > dragMoveSlopPx)) {
                                        dragStarted = true
                                        onStartDrag(padIndex, ch.position)
                                    } else if (dragStarted) {
                                        val delta = ch.positionChange()
                                        if (delta != Offset.Zero) ch.consume()
                                        onMoveDrag(padIndex, ch.position)
                                    }
                                }
                            }
                        }
                        return@awaitEachGesture
                    }

                    if (isDeleteMode && !isEditMode) {
                        // MULTI-DELETE MODE: silent tap toggles pad red for batch deletion
                        var maxMovePx = 0f
                        while (true) {
                            val evt = awaitPointerEvent()
                            val active = evt.changes.filter { it.pressed }
                            if (active.isEmpty()) break
                            val ch = active.first()
                            val dx = ch.position.x - down.position.x
                            val dy = ch.position.y - down.position.y
                            val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat()
                            if (dist > maxMovePx) maxMovePx = dist
                        }
                        if (isPadLoaded && maxMovePx <= dragMoveSlopPx * 1.4f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleDeletePad?.invoke(padIndex)
                        }
                        return@awaitEachGesture
                    }

                    // PLAY MODE: Zero-latency DOWN audio trigger FIRST
                    val velocity = if (down.pressure > 0.02f) {
                        down.pressure.coerceIn(0.1f, 1.0f)
                    } else {
                        NativeEngine.getFixedVelocity()
                    }

                    if (isPadLoaded && !isCopyMode) {
                        NativeEngine.triggerPad(padIndex, velocity)
                        isPressed = true
                        onSelectPad(padIndex)
                    } else if (isPadLoaded) {
                        onSelectPad(padIndex)
                    }

                    val downPos = down.position
                    val downTime = down.uptimeMillis
                    var dragStarted = false
                    var swipedBank = false
                    var longPressed = false
                    var maxMovePx = 0f
                    val dragEngageMs = if (isCopyMode) 110L else 270L
                    val longPressMs = 380L

                    while (true) {
                        val evt = awaitPointerEvent()
                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            if (isPadLoaded && isPressed) {
                                NativeEngine.releasePad(padIndex)
                                isPressed = false
                            }
                            if (dragStarted) {
                                ch.consume()
                                onEndDrag(padIndex)
                            } else if (!swipedBank && !longPressed) {
                                if (!isPadLoaded && !isCopyMode) {
                                    onEmptyPadTap(padIndex)
                                }
                            }
                            break
                        } else {
                            val totalDx = ch.position.x - downPos.x
                            val totalDy = ch.position.y - downPos.y
                            val dist = kotlin.math.hypot(totalDx.toDouble(), totalDy.toDouble()).toFloat()
                            if (dist > maxMovePx) maxMovePx = dist

                            val elapsed = ch.uptimeMillis - downTime
                            // Fast horizontal swipe across grid changes bank (only before hold-drag engages)
                            if (!dragStarted && !swipedBank && !isCopyMode && !longPressed && elapsed < 320L &&
                                abs(totalDx) > swipeThresholdPx && abs(totalDx) > abs(totalDy) * 1.35f
                            ) {
                                swipedBank = true
                                ch.consume()
                                if (isPadLoaded && isPressed) {
                                    NativeEngine.releasePad(padIndex)
                                    isPressed = false
                                }
                                onHorizontalSwipe(if (totalDx < 0f) 1 else -1)
                            } else if (isPadLoaded && !swipedBank && !dragStarted && !longPressed && elapsed >= dragEngageMs && maxMovePx > dragMoveSlopPx) {
                                dragStarted = true
                                if (isPressed) {
                                    NativeEngine.releasePad(padIndex)
                                    isPressed = false
                                }
                                onStartDrag(padIndex, ch.position)
                            } else if (!dragStarted && !swipedBank && !longPressed && !isCopyMode && elapsed >= longPressMs && maxMovePx <= dragMoveSlopPx) {
                                // Stationary hold opens floating Copy & Multi-Delete action bar
                                longPressed = true
                                if (isPressed) {
                                    NativeEngine.releasePad(padIndex)
                                    isPressed = false
                                }
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onLongPress(padIndex)
                            } else if (dragStarted) {
                                val delta = ch.positionChange()
                                if (delta != Offset.Zero) ch.consume()
                                onMoveDrag(padIndex, ch.position)
                            }
                        }
                    }
                }
            }
            .testTag("pad_$padIndex"),
        contentAlignment = Alignment.Center
    ) {
        if (pad.isLoaded && pad.waveform.isNotEmpty()) {
            val waveCol = visuals.onTileLoaded.copy(alpha = 0.42f)
            val waveAlpha = if (isPressed) 0.50f else 0.78f
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 8.dp)
                    .drawWithCache {
                        val wf = pad.waveform
                        val centerY = size.height * 0.54f
                        val cols = size.width.toInt().coerceIn(24, wf.size)
                        val stepX = size.width / cols.toFloat()
                        val wfPath = Path()
                        for (c in 0 until cols) {
                            val startI = (c.toFloat() / cols * wf.size).toInt().coerceIn(0, wf.lastIndex)
                            val endI = (((c + 1).toFloat() / cols * wf.size).toInt()).coerceIn(startI + 1, wf.size)
                            var peak = 0f
                            for (k in startI until endI) {
                                if (wf[k] > peak) peak = wf[k]
                            }
                            val halfH = (peak.coerceIn(0.01f, 1f) * size.height * 0.36f)
                            val x = c * stepX + stepX * 0.5f
                            wfPath.moveTo(x, centerY - halfH)
                            wfPath.lineTo(x, centerY + halfH)
                        }
                        val waveStroke = Stroke(width = stepX.coerceIn(1f, 2.2f))
                        onDrawBehind {
                            drawLine(
                                color = waveCol.copy(alpha = 0.25f),
                                start = Offset(0f, centerY),
                                end = Offset(size.width, centerY),
                                strokeWidth = 1f
                            )
                            drawPath(
                                path = wfPath,
                                color = waveCol.copy(alpha = waveAlpha),
                                style = waveStroke
                            )
                        }
                    }
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val padTextTint = if (isPadLoaded) visuals.onTileLoaded else visuals.textSecondary
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    PlayStationGlyph(
                        bank = pad.index / 16,
                        tint = if (isPadLoaded) padTextTint else padBankColor(pad.index / 16),
                        glyphSize = 9.dp,
                        strokeWidthDp = 1.4.dp
                    )
                    Text(
                        text = "%02d".format((pad.index % 16) + 1),
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isPadLoaded) padTextTint else visuals.textSecondary
                    )
                    if (liveFlash) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (pad.mixerChannel >= 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                .background(visuals.editorBg.copy(alpha = 0.88f))
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "C${pad.mixerChannel + 1}",
                                fontFamily = visuals.bodyFont,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                color = visuals.accentPrimary
                            )
                        }
                    }
                    if (pad.stretchEnabled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                .background(visuals.accentSecondary)
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "STR",
                                fontFamily = visuals.bodyFont,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                color = visuals.onAccentSecondary
                            )
                        }
                    }
                }
            }

            if (pad.isLoaded) {
                Text(
                    text = pad.name.take(10),
                    fontFamily = visuals.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    maxLines = 1,
                    color = visuals.onTileLoaded
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = visuals.textSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "LOAD",
                        fontFamily = visuals.bodyFont,
                        fontSize = 7.sp,
                        color = visuals.textSecondary.copy(alpha = 0.65f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val footerColor = visuals.onTileLoaded
                if (pad.isLoaded) {
                    Text(
                        text = if (pad.durationSec > 0f) "%.1fs".format(pad.durationSec) else "",
                        fontFamily = visuals.bodyFont,
                        fontSize = 7.sp,
                        color = footerColor.copy(alpha = 0.85f)
                    )
                    Text(
                        text = pad.mode.label.take(4),
                        fontFamily = visuals.bodyFont,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = footerColor
                    )
                } else {
                    Text(
                        text = "TAP",
                        fontFamily = visuals.bodyFont,
                        fontSize = 6.sp,
                        color = visuals.textSecondary.copy(alpha = 0.55f)
                    )
                }
            }
        }

        if (isSelectedForDelete) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(3.dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Selected for deletion",
                    tint = Color(0xFFD32F2F),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        if (isEditMode) {
            Canvas(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(16.dp)
                    .padding(end = 3.dp, bottom = 3.dp)
            ) {
                val stroke = 2.2.dp.toPx()
                val gripColor = if (isSelected) visuals.accentPrimary else visuals.accentSecondary.copy(alpha = 0.85f)
                drawLine(gripColor, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = stroke)
                drawLine(gripColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = stroke)
            }
        }
    }
}

@Composable
fun KoalaPadDropDialog(
    prompt: KoalaPadDropPrompt,
    sourceName: String,
    targetName: String,
    onMix: () -> Unit,
    onAddToEnd: () -> Unit,
    onSwap: () -> Unit,
    onCopy: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    AnchoredMiniPopup(
        title = "${padSymbolLabel(prompt.sourcePadIndex)} -> ${padSymbolLabel(prompt.targetPadIndex)}",
        subtitle = "$sourceName -> $targetName",
        accentColor = visuals.accentPrimary,
        testTag = "koala_drop_popup",
        minWidthDp = 212,
        maxWidthDp = 252,
        onDismiss = onDismiss
    ) {
        KoalaDropOptionRow(
            icon = Icons.AutoMirrored.Filled.MergeType,
            label = "MIX (MISTURAR)",
            accent = visuals.statusPositive,
            testTag = "koala_drop_merge",
            onClick = onMix
        )
        KoalaDropOptionRow(
            icon = Icons.Default.Add,
            label = "ADD TO END (NO FINAL)",
            accent = visuals.statusWarning,
            testTag = "koala_drop_append",
            onClick = onAddToEnd
        )
        KoalaDropOptionRow(
            icon = Icons.Default.SwapHoriz,
            label = "SWAP (TROCAR)",
            accent = visuals.accentPrimary,
            testTag = "koala_drop_swap",
            onClick = onSwap
        )
        if (onCopy != null) {
            KoalaDropOptionRow(
                icon = Icons.Default.ContentCopy,
                label = "COPY (COPIAR)",
                accent = visuals.accentSecondary,
                testTag = "koala_drop_copy",
                onClick = onCopy
            )
        }
        KoalaDropOptionRow(
            icon = Icons.Default.Close,
            label = "CANCELAR",
            accent = visuals.textSecondary,
            testTag = "koala_drop_cancel",
            onClick = onDismiss
        )
    }
}

@Composable
fun KoalaPatternDropDialog(
    sourceIndex: Int,
    targetIndex: Int,
    sourceLabel: String,
    targetLabel: String,
    onMix: () -> Unit,
    onAddToEnd: () -> Unit,
    onSwap: () -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    AnchoredMiniPopup(
        title = "P${sourceIndex + 1} -> P${targetIndex + 1}",
        subtitle = "$sourceLabel -> $targetLabel",
        accentColor = visuals.accentSecondary,
        testTag = "koala_pattern_drop_popup",
        minWidthDp = 216,
        maxWidthDp = 258,
        onDismiss = onDismiss
    ) {
        KoalaDropOptionRow(
            icon = Icons.AutoMirrored.Filled.MergeType,
            label = "MIX (MISTURAR)",
            accent = visuals.statusPositive,
            testTag = "koala_pat_drop_mix",
            onClick = onMix
        )
        KoalaDropOptionRow(
            icon = Icons.Default.Add,
            label = "ADD TO END (NO FINAL)",
            accent = visuals.statusWarning,
            testTag = "koala_pat_drop_append",
            onClick = onAddToEnd
        )
        KoalaDropOptionRow(
            icon = Icons.Default.SwapHoriz,
            label = "SWAP (TROCAR)",
            accent = visuals.accentPrimary,
            testTag = "koala_pat_drop_swap",
            onClick = onSwap
        )
        KoalaDropOptionRow(
            icon = Icons.Default.Close,
            label = "CANCELAR",
            accent = visuals.textSecondary,
            testTag = "koala_pat_drop_cancel",
            onClick = onDismiss
        )
    }
}

@Composable
private fun KoalaDropOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
            .background(visuals.bgPopup)
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(3.dp)))
            .clickable { onClick() }
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            fontFamily = visuals.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = visuals.textPrimary
        )
    }
}
