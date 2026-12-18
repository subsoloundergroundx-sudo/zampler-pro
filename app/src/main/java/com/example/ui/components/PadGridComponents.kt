package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.MergeType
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ui.theme.KoalaBurgundyBg
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.PastelMint
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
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
    onPadBoundsChanged: ((Int, Rect) -> Unit)? = null
) {
    val visuals = LocalPadForgeVisuals.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val padBounds = remember { mutableStateMapOf<Int, Rect>() }
    var gridRootBounds by remember { mutableStateOf(Rect.Zero) }

    var draggingPadIndex by remember { mutableStateOf<Int?>(null) }
    var dragRootOffset by remember { mutableStateOf(Offset.Zero) }
    var hoveredPadIndex by remember { mutableStateOf<Int?>(null) }
    var hoveredBankIndex by remember { mutableStateOf<Int?>(null) }

    val activeKeyboardPad = remember(pads[selectedPadIndex]?.midiKeyboardMode, pads.values.toList()) {
        val sel = pads[selectedPadIndex]
        if (sel?.midiKeyboardMode == true) sel
        else pads.values.firstOrNull { it.midiKeyboardMode }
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
            val keyMap = remember(activeKeyboardPad.rootNote, activeKeyboardPad.scale, octaveShift) {
                PatternBankUtils.buildPadMidiKeyboardMap(
                    rootSemitone = PatternBankUtils.rootNameToSemitone(activeKeyboardPad.rootNote),
                    scale = activeKeyboardPad.scale,
                    baseOctaveShift = octaveShift
                )
            }

            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // MIDI Keyboard Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(visuals.padTileCornerDp))
                        .background(visuals.editorBg)
                        .border(1.dp, KoalaCyan, RoundedCornerShape(visuals.padTileCornerDp))
                        .padding(horizontal = 4.dp)
                        .testTag("pad_midi_kbd_bar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${padSymbolLabel(activeKeyboardPad.index)} ${activeKeyboardPad.name.take(6)}",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 9.sp,
                        color = KoalaCyan,
                        maxLines = 1
                    )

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
                                text = "TOM:${activeKeyboardPad.rootNote}",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = Color.White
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
                                fontSize = 9.sp,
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
                            tint = KoalaCoral,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 4x4 Playable MIDI Keyboard Scale Grid (rows bottom-to-top or top-to-bottom ascending)
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 4) {
                            val slotIdx = (3 - row) * 4 + col
                            val keyInfo = keyMap[slotIdx]
                            var keyPressed by remember(slotIdx) { mutableStateOf(false) }
                            val padIdx = activeKeyboardPad.index
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                    .background(
                                        when {
                                            keyPressed -> Color.White
                                            keyInfo.isRoot -> KoalaCyan.copy(alpha = 0.28f)
                                            else -> visuals.bgTileLoaded.copy(alpha = 0.72f)
                                        }
                                    )
                                    .border(
                                        width = if (keyPressed || keyInfo.isRoot) 2.dp else 1.dp,
                                        color = if (keyPressed) Color.White else if (keyInfo.isRoot) KoalaCyan else visuals.borderColor,
                                        shape = RoundedCornerShape(visuals.padTileCornerDp)
                                    )
                                    .pointerInput(padIdx, keyInfo.pitchOffset, isEnabled) {
                                        if (!isEnabled) return@pointerInput
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false)
                                            val vel = if (down.pressure > 0.02f) {
                                                down.pressure.coerceIn(0.1f, 1.0f)
                                            } else {
                                                NativeEngine.getFixedVelocity()
                                            }
                                            NativeEngine.triggerPad(padIdx, vel, keyInfo.pitchOffset.toFloat())
                                            keyPressed = true
                                            while (true) {
                                                val evt = awaitPointerEvent()
                                                val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!ch.pressed) {
                                                    NativeEngine.releasePad(padIdx)
                                                    keyPressed = false
                                                    break
                                                }
                                            }
                                        }
                                    }
                                    .testTag("pad_kbd_key_${keyInfo.gridSlot}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = keyInfo.noteName,
                                        fontFamily = HelveticaFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 12.sp,
                                        color = if (keyPressed) Color.Black else Color.White
                                    )
                                    Text(
                                        text = "${if (keyInfo.pitchOffset >= 0) "+" else ""}${keyInfo.pitchOffset}st",
                                        fontFamily = HelveticaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 8.sp,
                                        color = if (keyPressed) Color.Black.copy(alpha = 0.7f) else if (keyInfo.isRoot) KoalaCyan else Color.White.copy(alpha = 0.72f)
                                    )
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 4) {
                            val index = bankOffset + row * 4 + col
                            val pad = pads[index] ?: PadUiModel(index)
                            val color = PAD_COLORS[index % PAD_COLORS.size]
                            val isDropHover = (hoveredPadIndex == index && draggingPadIndex != null && draggingPadIndex != index) ||
                                (externalHighlightedPad == index)

                            PadCell(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .onGloballyPositioned { coords ->
                                        val rect = coords.boundsInRoot()
                                        padBounds[index] = rect
                                        onPadBoundsChanged?.invoke(index, rect)
                                    },
                                pad = pad,
                                color = color,
                                isSelected = index == selectedPadIndex,
                                isDropHovered = isDropHover,
                                isPatternTargetAvailable = isPatternDragActive,
                                isBeingDragged = draggingPadIndex == index,
                                isEnabled = isEnabled,
                                onSelectPad = onSelectPad,
                                onEmptyPadTap = onEmptyPadTap,
                                onLongPress = onLongPress,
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
                                    draggingPadIndex = null
                                    hoveredPadIndex = null
                                    hoveredBankIndex = null
                                    onBankHoverChanged?.invoke(null)
                                    if (dropPad != null && dropPad != srcIdx) {
                                        onPadDragDrop?.invoke(srcIdx, dropPad)
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Floating Koala-style drag preview card over the grid
            val dragIdx = draggingPadIndex
            if (dragIdx != null && gridRootBounds != Rect.Zero) {
                val draggedPad = pads[dragIdx]
                val localX = (dragRootOffset.x - gridRootBounds.left - with(density) { 36.dp.toPx() }).roundToInt()
                val localY = (dragRootOffset.y - gridRootBounds.top - with(density) { 36.dp.toPx() }).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(localX, localY) }
                        .size(72.dp)
                        .zIndex(50f)
                        .graphicsLayer { alpha = 0.90f }
                        .clip(RoundedCornerShape(visuals.padTileCornerDp))
                        .background(visuals.accentSecondary)
                        .border(2.dp, Color.White, RoundedCornerShape(visuals.padTileCornerDp))
                        .padding(6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PlayStationGlyph(bank = dragIdx / 16, tint = Color.White, glyphSize = 14.dp)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = (draggedPad?.name ?: padSymbolLabel(dragIdx)).take(8),
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 8.sp,
                            color = Color.White,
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
    isDropHovered: Boolean,
    isPatternTargetAvailable: Boolean = false,
    isBeingDragged: Boolean,
    isEnabled: Boolean = true,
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
    // Plain primitives for pointerInput so NO Compose State is read before triggering audio
    val padIndex = pad.index
    val isPadLoaded = pad.isLoaded

    var isPressed by remember { mutableStateOf(false) }

    var liveTileAltPhase by remember { mutableStateOf(false) }
    LaunchedEffect(visuals.isWp8, visuals.liveTilesEnabled, isPadLoaded) {
        if (visuals.isWp8 && visuals.liveTilesEnabled && isPadLoaded) {
            delay(((padIndex * 370) % 1900).toLong())
            while (isActive) {
                delay(2400L)
                liveTileAltPhase = !liveTileAltPhase
            }
        } else {
            liveTileAltPhase = false
        }
    }

    val scaleAnim by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.96f
            isDropHovered -> 1.04f
            else -> 1.0f
        },
        animationSpec = tween(durationMillis = 35),
        label = "pad_scale"
    )

    val bgColor = when {
        isPressed -> Color.White
        isDropHovered -> visuals.accentSecondary.copy(alpha = 0.85f)
        isPadLoaded && visuals.isWp8 && liveTileAltPhase -> visuals.accentSecondary
        isPadLoaded -> visuals.bgTileLoaded
        else -> visuals.bgTileEmpty
    }
    val borderColor = when {
        isPressed -> Color.White
        isDropHovered -> Color.White
        isPatternTargetAvailable -> KoalaCyan
        isSelected -> if (visuals.isWp8) Color.White else visuals.accentSecondary
        isPadLoaded -> visuals.bgTileLoaded.copy(alpha = 0.85f)
        else -> visuals.borderColor
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                scaleX = scaleAnim
                scaleY = scaleAnim
                alpha = when {
                    !isEnabled -> 0.45f
                    isBeingDragged -> 0.45f
                    else -> 1.0f
                }
            }
            .clip(RoundedCornerShape(visuals.padTileCornerDp))
            .background(bgColor)
            .border(
                width = if (isPressed || isSelected || isDropHovered || isPatternTargetAvailable) 2.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(visuals.padTileCornerDp)
            )
            .pointerInput(padIndex, isPadLoaded, isEnabled, onPadGearTap != null, onPadPianoTap != null) {
                if (!isEnabled) return@pointerInput
                val swipeThresholdPx = with(density) { 40.dp.toPx() }
                val dragMoveSlopPx = with(density) { 12.dp.toPx() }
                val cornerZonePx = with(density) { 26.dp.toPx() }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val inTopRightGear = onPadGearTap != null &&
                        down.position.x >= (size.width - cornerZonePx) &&
                        down.position.y <= cornerZonePx
                    val inBottomRightPiano = onPadPianoTap != null &&
                        down.position.x >= (size.width - cornerZonePx) &&
                        down.position.y >= (size.height - cornerZonePx)
                    if (inTopRightGear || inBottomRightPiano) {
                        return@awaitEachGesture
                    }
                    // Zero-latency DOWN audio trigger FIRST
                    val velocity = if (down.pressure > 0.02f) {
                        down.pressure.coerceIn(0.1f, 1.0f)
                    } else {
                        NativeEngine.getFixedVelocity()
                    }

                    if (isPadLoaded) {
                        NativeEngine.triggerPad(padIndex, velocity)
                        isPressed = true
                        onSelectPad(padIndex)
                    }

                    val downPos = down.position
                    val downTime = down.uptimeMillis
                    var dragStarted = false
                    var swipedBank = false
                    var maxMovePx = 0f

                    while (true) {
                        val evt = awaitPointerEvent()
                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) {
                            if (isPadLoaded) {
                                NativeEngine.releasePad(padIndex)
                                isPressed = false
                            }
                            if (dragStarted) {
                                ch.consume()
                                onEndDrag(padIndex)
                                // Held stationary without dragging into another pad -> context menu
                                if (maxMovePx < dragMoveSlopPx && ch.uptimeMillis - downTime >= 450L) {
                                    onLongPress(padIndex)
                                }
                            } else if (!swipedBank) {
                                val elapsed = ch.uptimeMillis - downTime
                                if (isPadLoaded) {
                                    if (elapsed >= 450L && maxMovePx < dragMoveSlopPx) {
                                        onLongPress(padIndex)
                                    }
                                } else {
                                    if (elapsed >= 450L) {
                                        onLongPress(padIndex)
                                    } else {
                                        onEmptyPadTap(padIndex)
                                    }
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
                            if (!dragStarted && !swipedBank && elapsed < 320L &&
                                abs(totalDx) > swipeThresholdPx && abs(totalDx) > abs(totalDy) * 1.35f
                            ) {
                                swipedBank = true
                                ch.consume()
                                if (isPadLoaded) {
                                    NativeEngine.releasePad(padIndex)
                                    isPressed = false
                                }
                                onHorizontalSwipe(if (totalDx < 0f) 1 else -1)
                            } else if (isPadLoaded && !swipedBank && !dragStarted && elapsed >= 270L) {
                                dragStarted = true
                                isPressed = false
                                onStartDrag(padIndex, ch.position)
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
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                val barCount = pad.waveform.size
                val stepX = size.width / barCount.toFloat()
                val centerY = size.height / 2f
                val waveCol = if (visuals.isWp8 || visuals.isBitwig) Color.Black.copy(alpha = 0.28f) else KoalaBurgundyBg

                for (i in 0 until barCount) {
                    val peak = pad.waveform[i]
                    val barHeight = peak * size.height * 0.65f
                    val x = i * stepX + (stepX * 0.15f)
                    val width = stepX * 0.7f

                    drawRect(
                        color = waveCol.copy(alpha = if (isPressed) 0.55f else 0.72f),
                        topLeft = Offset(x, centerY - barHeight / 2f),
                        size = Size(width, barHeight)
                    )
                }
            }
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
                val padTextTint = when {
                    isPadLoaded && visuals.isWp8 -> Color.White
                    isPadLoaded && visuals.isBitwig -> Color(0xFF141416)
                    isPadLoaded -> KoalaBurgundyBg
                    else -> visuals.textSecondary
                }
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
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isPadLoaded) padTextTint else Color.White.copy(alpha = 0.7f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (pad.mixerChannel >= 0) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                .background(if (visuals.isWp8) Color.Black.copy(alpha = 0.5f) else visuals.editorBg)
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "C${pad.mixerChannel + 1}",
                                fontFamily = HelveticaFontFamily,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (visuals.isWp8) Color.White else visuals.accentPrimary
                            )
                        }
                    }
                    if (pad.stretchEnabled) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(visuals.padTileCornerDp))
                                .background(if (visuals.isWp8) Color.Black.copy(alpha = 0.5f) else visuals.accentSecondary)
                                .padding(horizontal = 2.dp)
                        ) {
                            Text(
                                text = "STR",
                                fontFamily = HelveticaFontFamily,
                                fontSize = 6.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }

            if (pad.isLoaded) {
                Text(
                    text = pad.name.take(10),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    maxLines = 1,
                    color = when {
                        visuals.isWp8 -> Color.White
                        visuals.isBitwig -> Color(0xFF141416)
                        else -> KoalaBurgundyBg
                    }
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "LOAD",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 7.sp,
                        color = Color.White.copy(alpha = 0.45f)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val footerColor = when {
                    visuals.isWp8 -> Color.White.copy(alpha = 0.85f)
                    visuals.isBitwig -> Color(0xFF18181B)
                    else -> KoalaBurgundyBg
                }
                if (pad.isLoaded) {
                    Text(
                        text = if (pad.durationSec > 0f) "%.1fs".format(pad.durationSec) else "",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 7.sp,
                        color = footerColor.copy(alpha = 0.85f)
                    )
                    Text(
                        text = pad.mode.label.take(4),
                        fontFamily = HelveticaFontFamily,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = footerColor,
                        modifier = Modifier.padding(end = if (onPadPianoTap != null) 20.dp else 0.dp)
                    )
                } else {
                    Text(
                        text = "TAP",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 6.sp,
                        color = Color.White.copy(alpha = 0.4f)
                    )
                }
            }
        }

        // Corner Gear Icon (Top-End) -> Opens Pad Settings Glass Popup
        if (onPadGearTap != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .minimumInteractiveComponentSize()
                    .size(22.dp)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable { onPadGearTap(padIndex) }
                    .testTag("pad_gear_$padIndex"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Pad $padIndex Gear Menu",
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        // Corner Piano Icon (Bottom-End) -> Toggles Pad MIDI Keyboard Mode
        if (onPadPianoTap != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .minimumInteractiveComponentSize()
                    .size(22.dp)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (pad.midiKeyboardMode) KoalaCyan else Color.Black.copy(alpha = 0.42f))
                    .clickable { onPadPianoTap(padIndex) }
                    .testTag("pad_piano_$padIndex"),
                contentAlignment = Alignment.Center
            ) {
                MiniKeyboardGlyph(modifier = Modifier.size(width = 14.dp, height = 10.dp))
            }
        }
    }
}

@Composable
fun KoalaPadDropDialog(
    prompt: KoalaPadDropPrompt,
    sourceName: String,
    targetName: String,
    onSwap: () -> Unit,
    onMerge: () -> Unit,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val visuals = LocalPadForgeVisuals.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = visuals.bgPanel,
        shape = RoundedCornerShape(visuals.cornerRadiusDp.coerceAtLeast(8.dp)),
        title = {
            Text(
                text = "${padSymbolLabel(prompt.sourcePadIndex)} -> ${padSymbolLabel(prompt.targetPadIndex)}",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = visuals.accentPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "$sourceName -> $targetName",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 11.sp,
                    color = RetroTextSecondary
                )
                KoalaDropOptionRow(
                    icon = Icons.Default.SwapHoriz,
                    label = "TROCAR (SWAP)",
                    accent = KoalaCyan,
                    testTag = "koala_drop_swap",
                    onClick = onSwap
                )
                KoalaDropOptionRow(
                    icon = Icons.Default.MergeType,
                    label = "JUNTAR (MERGE)",
                    accent = PastelMint,
                    testTag = "koala_drop_merge",
                    onClick = onMerge
                )
                KoalaDropOptionRow(
                    icon = Icons.Default.ContentCopy,
                    label = "COPIAR (COPY)",
                    accent = KoalaCoral,
                    testTag = "koala_drop_copy",
                    onClick = onCopy
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCELAR", fontFamily = HelveticaFontFamily, color = RetroTextSecondary)
            }
        }
    )
}

@Composable
private fun KoalaDropOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(RetroPanelBg)
            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = accent, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = RetroTextPrimary
        )
    }
}
