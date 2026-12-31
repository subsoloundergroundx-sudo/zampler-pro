package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.PadUiModel
import com.example.core.PerformanceScheduler
import com.example.project.AutomationTargetType
import com.example.project.MixerChannelConfig
import com.example.project.MixerSlotConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.log10

// Mixer colors now derived dynamically from LocalPadForgeVisuals.current

enum class MixerStripSize(val label: String, val stripWidthDp: Int, val mainWidthDp: Int, val gapDp: Int) {
    SMALL("SM", stripWidthDp = 36, mainWidthDp = 44, gapDp = 2),
    MEDIUM("MD", stripWidthDp = 74, mainWidthDp = 96, gapDp = 4),
    BIG("LG", stripWidthDp = 108, mainWidthDp = 128, gapDp = 5)
}

@Composable
fun MixerView(
    channels: List<MixerChannelConfig>,
    pads: Map<Int, PadUiModel>,
    isEngineRunning: Boolean,
    cpuLoad: Float = 0f,
    masterVolume: Float = 0.95f,
    masterMuted: Boolean = false,
    onMasterVolumeDrag: (Float) -> Unit = { NativeEngine.setMasterGain(it) },
    onMasterVolumeCommit: (Float) -> Unit = { NativeEngine.setMasterGain(it) },
    onToggleMasterMute: () -> Unit = {},
    onUpdateChannel: (Int, (MixerChannelConfig) -> MixerChannelConfig) -> Unit,
    onAssignPadToChannel: (padIndex: Int, channelIndex: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val visuals = LocalPadForgeVisuals.current
    val autoRecorder = LocalAutomationRecorder.current
    // Active modal states:
    // - routingChannelIndex: opens pad-assignment & pan dialog when CH header is tapped
    // - pluginPickerSlot: opens plugin list when empty slot is tapped or SWAP pressed (supports ch 0..9 + 10 MAIN)
    // - openPopupSlot: opens floating Koala-style plugin window when loaded slot is tapped
    var routingChannelIndex by remember { mutableStateOf<Int?>(null) }
    var spatialPanChannelIndex by remember { mutableStateOf<Int?>(null) }
    var pluginPickerSlot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var openPopupSlot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var copiedPluginChain by remember { mutableStateOf<List<MixerSlotConfig>?>(null) }
    var copiedSlot by remember { mutableStateOf<MixerSlotConfig?>(null) }
    var customStripWidthDp by remember { mutableFloatStateOf(108f) }
    val stripSize = when {
        customStripWidthDp < 54f -> MixerStripSize.SMALL
        customStripWidthDp < 90f -> MixerStripSize.MEDIUM
        else -> MixerStripSize.BIG
    }

    // Cross-channel slot drag-in / drag-out & trash delete state
    val slotBounds = remember { mutableStateMapOf<Pair<Int, Int>, Rect>() }
    var mixerRootTopLeft by remember { mutableStateOf(Offset.Zero) }
    var trashBounds by remember { mutableStateOf<Rect?>(null) }
    var draggingSlotKey by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var draggingSlotConfig by remember { mutableStateOf<MixerSlotConfig?>(null) }
    var dragPointerRoot by remember { mutableStateOf(Offset.Zero) }
    var dropTarget by remember { mutableStateOf<SlotDropResult>(SlotDropResult.None) }
    val haptic = LocalHapticFeedback.current

    val onSlotDragStart: (Int, Int, MixerSlotConfig, Offset) -> Unit = { chIdx, sIdx, slotCfg, localPos ->
        val origin = slotBounds[chIdx to sIdx]?.topLeft ?: Offset.Zero
        draggingSlotKey = chIdx to sIdx
        draggingSlotConfig = slotCfg
        dragPointerRoot = origin + localPos
        dropTarget = SlotDropResult.None
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val onSlotDragMove: (Offset) -> Unit = { delta ->
        val nextPos = dragPointerRoot + delta
        dragPointerRoot = nextPos
        val srcKey = draggingSlotKey
        if (srcKey != null) {
            val nextTarget = resolveSlotDropTarget(slotBounds, trashBounds, nextPos, srcKey)
            if (nextTarget != dropTarget && nextTarget is SlotDropResult.DeleteToTrash) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            dropTarget = nextTarget
        }
    }

    val onSlotDragEnd: () -> Unit = {
        val srcKey = draggingSlotKey
        val target = dropTarget
        if (srcKey != null) {
            val (srcCh, srcSlot) = srcKey
            when (target) {
                is SlotDropResult.DeleteToTrash -> {
                    NativeEngine.setMixerSlotPlugin(srcCh, srcSlot, 0)
                    onUpdateChannel(srcCh) { curCh ->
                        val updatedSlots = curCh.slots.toMutableList()
                        while (updatedSlots.size <= srcSlot) {
                            updatedSlots.add(MixerSlotConfig(updatedSlots.size))
                        }
                        updatedSlots[srcSlot] = MixerSlotConfig(slotIndex = srcSlot)
                        curCh.copy(slots = updatedSlots)
                    }
                    if (openPopupSlot == srcKey) openPopupSlot = null
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                is SlotDropResult.MoveToSlot -> {
                    val dstCh = target.channelIndex
                    val dstSlot = target.slotIndex
                    val srcChannelCfg = channels.find { it.channelIndex == srcCh }
                        ?: channels.getOrNull(srcCh)
                        ?: if (srcCh == NativeEngine.MASTER_BUS_CHANNEL) defaultMasterChannel() else MixerChannelConfig(srcCh)
                    if (srcCh == dstCh) {
                        val reordered = reorderMixerSlots(srcChannelCfg.slots, srcSlot, dstSlot)
                        syncChannelChainToNative(srcCh, reordered)
                        onUpdateChannel(srcCh) { it.copy(slots = reordered) }
                    } else {
                        val dstChannelCfg = channels.find { it.channelIndex == dstCh }
                            ?: channels.getOrNull(dstCh)
                            ?: if (dstCh == NativeEngine.MASTER_BUS_CHANNEL) defaultMasterChannel() else MixerChannelConfig(dstCh)
                        val (newSrcSlots, newDstSlots) = swapSlotsAcrossChannels(
                            srcChannelCfg.slots, srcSlot,
                            dstChannelCfg.slots, dstSlot
                        )
                        syncChannelChainToNative(srcCh, newSrcSlots)
                        syncChannelChainToNative(dstCh, newDstSlots)
                        onUpdateChannel(srcCh) { it.copy(slots = newSrcSlots) }
                        onUpdateChannel(dstCh) { it.copy(slots = newDstSlots) }
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                SlotDropResult.None -> Unit
            }
        }
        draggingSlotKey = null
        draggingSlotConfig = null
        dropTarget = SlotDropResult.None
        trashBounds = null
    }

    val onSlotDragCancel: () -> Unit = {
        draggingSlotKey = null
        draggingSlotConfig = null
        dropTarget = SlotDropResult.None
        trashBounds = null
    }

    val channelPeaksL = remember { FloatArray(NativeEngine.NUM_MIXER_CHANNELS) }
    val channelPeaksR = remember { FloatArray(NativeEngine.NUM_MIXER_CHANNELS) }
    val channelHoldsL = remember { FloatArray(NativeEngine.NUM_MIXER_CHANNELS) }
    val channelHoldsR = remember { FloatArray(NativeEngine.NUM_MIXER_CHANNELS) }
    var masterPeakL by remember { mutableFloatStateOf(0f) }
    var masterPeakR by remember { mutableFloatStateOf(0f) }
    var masterHoldL by remember { mutableFloatStateOf(0f) }
    var masterHoldR by remember { mutableFloatStateOf(0f) }
    var masterLufs by remember { mutableFloatStateOf(-70.0f) }
    var masterCorrelation by remember { mutableFloatStateOf(1.0f) }
    var meterTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(isEngineRunning) {
        val tmpL = FloatArray(NativeEngine.NUM_MIXER_CHANNELS)
        val tmpR = FloatArray(NativeEngine.NUM_MIXER_CHANNELS)
        while (isActive) {
            val heavyNow = PerformanceScheduler.isHeavyGestureActive()
            if (isEngineRunning && NativeEngine.isAvailable && !heavyNow) {
                var mL = 0f
                var mR = 0f
                var lufs = -70f
                var corr = 1f
                kotlinx.coroutines.withContext(com.example.core.AppDispatchers.Telemetry) {
                    for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                        tmpL[ch] = NativeEngine.getMixerChannelPeakL(ch)
                        tmpR[ch] = NativeEngine.getMixerChannelPeakR(ch)
                    }
                    mL = NativeEngine.getMasterPeakL()
                    mR = NativeEngine.getMasterPeakR()
                    lufs = NativeEngine.getMasterLufs().coerceIn(-70f, 3f)
                    corr = NativeEngine.getMasterCorrelation().coerceIn(-1f, 1f)
                }
                var changed = false
                for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    val pL = tmpL[ch]
                    val pR = tmpR[ch]
                    val hL = maxOf(pL, channelHoldsL[ch] * 0.94f)
                    val hR = maxOf(pR, channelHoldsR[ch] * 0.94f)
                    if (kotlin.math.abs(pL - channelPeaksL[ch]) > 0.008f || kotlin.math.abs(pR - channelPeaksR[ch]) > 0.008f ||
                        kotlin.math.abs(hL - channelHoldsL[ch]) > 0.008f || kotlin.math.abs(hR - channelHoldsR[ch]) > 0.008f) {
                        changed = true
                    }
                    channelPeaksL[ch] = pL
                    channelPeaksR[ch] = pR
                    channelHoldsL[ch] = hL
                    channelHoldsR[ch] = hR
                }
                val nextHoldL = maxOf(mL, masterHoldL * 0.94f)
                val nextHoldR = maxOf(mR, masterHoldR * 0.94f)
                if (kotlin.math.abs(mL - masterPeakL) > 0.008f || kotlin.math.abs(mR - masterPeakR) > 0.008f ||
                    kotlin.math.abs(nextHoldL - masterHoldL) > 0.008f || kotlin.math.abs(nextHoldR - masterHoldR) > 0.008f ||
                    kotlin.math.abs(lufs - masterLufs) > 0.2f || kotlin.math.abs(corr - masterCorrelation) > 0.02f) {
                    changed = true
                }
                masterPeakL = mL
                masterPeakR = mR
                masterHoldL = nextHoldL
                masterHoldR = nextHoldR
                masterLufs = lufs
                masterCorrelation = corr
                if (changed) meterTick++
            } else if (!isEngineRunning) {
                var any = false
                for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    if (channelPeaksL[ch] > 0.002f || channelPeaksR[ch] > 0.002f ||
                        channelHoldsL[ch] > 0.002f || channelHoldsR[ch] > 0.002f) any = true
                    channelPeaksL[ch] *= 0.78f
                    channelPeaksR[ch] *= 0.78f
                    channelHoldsL[ch] *= 0.85f
                    channelHoldsR[ch] *= 0.85f
                }
                if (masterPeakL > 0.002f || masterPeakR > 0.002f || masterHoldL > 0.002f || masterHoldR > 0.002f) any = true
                masterPeakL *= 0.78f
                masterPeakR *= 0.78f
                masterHoldL *= 0.85f
                masterHoldR *= 0.85f
                masterLufs = (masterLufs - 2.5f).coerceAtLeast(-70.0f)
                masterCorrelation = (masterCorrelation + (1.0f - masterCorrelation) * 0.25f)
                if (any) meterTick++
            }
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning))
        }
    }

    val v = LocalPadForgeVisuals.current
    val mixerBg = v.bgPrimary
    val mixerBorder = v.borderColor
    val mixerSlotEmpty = v.bgSurface
    val mixerAccent = v.accentPrimary
    val mixerTextPrimary = v.textPrimary
    val mixerTextSecondary = v.textSecondary

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { mixerRootTopLeft = it.boundsInRoot().topLeft }
            .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .background(mixerBg)
            .border(1.dp, mixerBorder.copy(alpha = 0.75f), RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .testTag("mixer_view")
    ) {
        val isCompactWidth = maxWidth < 360.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            // Koala Top Readout Row: CPU: XX% + FL Studio Size Mode Selector (SM / MD / LG)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CPU: ${cpuLoad.toInt().coerceIn(0, 99)}%",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = mixerTextPrimary,
                    modifier = Modifier.testTag("mixer_cpu_label")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isCompactWidth) "SM" else "WIDTH",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 8.sp,
                        color = mixerTextSecondary
                    )
                    Slider(
                        value = customStripWidthDp,
                        onValueChange = { customStripWidthDp = it.coerceIn(36f, 124f) },
                        valueRange = 36f..124f,
                        colors = SliderDefaults.colors(
                            thumbColor = mixerAccent,
                            activeTrackColor = mixerAccent,
                            inactiveTrackColor = mixerSlotEmpty
                        ),
                        modifier = Modifier
                            .width(if (isCompactWidth) 110.dp else 148.dp)
                            .height(48.dp)
                            .testTag("mixer_width_slider")
                    )
                    Text(
                        text = "${customStripWidthDp.toInt()}dp",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = mixerAccent
                    )
                }
            }

            // Horizontal Scrollable 10 Channel Strips + Rightmost MAIN Mastering Bus Strip
            @Suppress("UNUSED_VARIABLE")
            val mTick = meterTick
            val masterBus = channels.find { it.channelIndex == NativeEngine.MASTER_BUS_CHANNEL }
                ?: channels.getOrNull(NativeEngine.MASTER_BUS_CHANNEL)
                ?: defaultMasterChannel()

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(stripSize.gapDp.dp)
            ) {
                for (chIdx in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    val ch = channels.getOrNull(chIdx) ?: MixerChannelConfig(chIdx)
                    val routedPads = (0 until NativeEngine.NUM_PADS).filter { (pads[it]?.mixerChannel ?: -1) == chIdx }

                    KoalaChannelStrip(
                        channel = ch,
                        stripSize = stripSize,
                        stripWidthDp = customStripWidthDp.toInt(),
                        routedPads = routedPads,
                        peakL = channelPeaksL[chIdx],
                        peakR = channelPeaksR[chIdx],
                        holdL = channelHoldsL[chIdx],
                        holdR = channelHoldsR[chIdx],
                        onOpenRouting = { routingChannelIndex = chIdx },
                        onSlotClick = { slotIdx ->
                            val slot = ch.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                            if (slot.pluginType == 0) {
                                pluginPickerSlot = chIdx to slotIdx
                            } else {
                                openPopupSlot = chIdx to slotIdx
                            }
                        },
                        onVolumeDrag = { v -> NativeEngine.setMixerChannelVolume(chIdx, v) },
                        onVolumeCommit = { v ->
                            NativeEngine.setMixerChannelVolume(chIdx, v)
                            onUpdateChannel(chIdx) { it.copy(volume = v) }
                        },
                        onToggleMute = {
                            val next = !ch.mute
                            NativeEngine.setMixerChannelMute(chIdx, next)
                            onUpdateChannel(chIdx) { it.copy(mute = next) }
                        },
                        onToggleSolo = {
                            val next = !ch.solo
                            NativeEngine.setMixerChannelSolo(chIdx, next)
                            onUpdateChannel(chIdx) { it.copy(solo = next) }
                        },
                        onToggleAllFxBypass = {
                            val nextBypassed = !allLoadedSlotsBypassed(ch.slots)
                            val updatedSlots = setAllSlotsBypass(ch.slots, nextBypassed)
                            updatedSlots.forEachIndexed { sIdx, sCfg ->
                                if (MixerPluginId.fromId(sCfg.pluginType) != MixerPluginId.NONE) {
                                    NativeEngine.setMixerSlotBypass(chIdx, sIdx, nextBypassed)
                                }
                            }
                            onUpdateChannel(chIdx) { it.copy(slots = updatedSlots) }
                        },
                        onSpatialPanDrag = { px, py, pz ->
                            NativeEngine.setMixerChannelSpatialPan(chIdx, px, py, pz)
                        },
                        onSpatialPanCommit = { px, py, pz ->
                            NativeEngine.setMixerChannelSpatialPan(chIdx, px, py, pz)
                            onUpdateChannel(chIdx) { it.copy(pan = px, panY = py, panZ = pz) }
                        },
                        onOpenSpatialPanPopup = { spatialPanChannelIndex = chIdx },
                        draggingSlotKey = draggingSlotKey,
                        dropTarget = dropTarget,
                        onRegisterSlotBounds = { sIdx, rect -> slotBounds[chIdx to sIdx] = rect },
                        onSlotDragStart = onSlotDragStart,
                        onSlotDragMove = onSlotDragMove,
                        onSlotDragEnd = onSlotDragEnd,
                        onSlotDragCancel = onSlotDragCancel
                    )
                }

                // Rightmost MAIN Master Bus Strip: brighter surface, 10 mastering plugin slots, LUFS & Stereo Phase meters
                KoalaMainStrip(
                    masterChannel = masterBus,
                    stripSize = stripSize,
                    mainWidthDp = (customStripWidthDp.toInt() + 18).coerceIn(44, 142),
                    masterVolume = masterVolume,
                    masterMuted = masterMuted,
                    peakL = masterPeakL,
                    peakR = masterPeakR,
                    holdL = masterHoldL,
                    holdR = masterHoldR,
                    lufs = masterLufs,
                    correlation = masterCorrelation,
                    onMasterVolumeDrag = onMasterVolumeDrag,
                    onMasterVolumeCommit = onMasterVolumeCommit,
                    onToggleMasterMute = onToggleMasterMute,
                    onToggleAllFxBypass = {
                        val mainIdx = NativeEngine.MASTER_BUS_CHANNEL
                        val nextBypassed = !allLoadedSlotsBypassed(masterBus.slots)
                        val updatedSlots = setAllSlotsBypass(masterBus.slots, nextBypassed)
                        updatedSlots.forEachIndexed { sIdx, sCfg ->
                            if (MixerPluginId.fromId(sCfg.pluginType) != MixerPluginId.NONE) {
                                NativeEngine.setMixerSlotBypass(mainIdx, sIdx, nextBypassed)
                            }
                        }
                        onUpdateChannel(mainIdx) { it.copy(slots = updatedSlots) }
                    },
                    onSlotClick = { slotIdx ->
                        val slot = masterBus.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                        if (slot.pluginType == 0) {
                            pluginPickerSlot = NativeEngine.MASTER_BUS_CHANNEL to slotIdx
                        } else {
                            openPopupSlot = NativeEngine.MASTER_BUS_CHANNEL to slotIdx
                        }
                    },
                    draggingSlotKey = draggingSlotKey,
                    dropTarget = dropTarget,
                    onRegisterSlotBounds = { sIdx, rect -> slotBounds[NativeEngine.MASTER_BUS_CHANNEL to sIdx] = rect },
                    onSlotDragStart = onSlotDragStart,
                    onSlotDragMove = onSlotDragMove,
                    onSlotDragEnd = onSlotDragEnd,
                    onSlotDragCancel = onSlotDragCancel
                )
            }
        }

        // Floating Trash Can Drop Zone ("lixeirinha") shown while dragging any plugin slot
        if (draggingSlotKey != null) {
            val isOverTrash = dropTarget is SlotDropResult.DeleteToTrash
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
                    .onGloballyPositioned { trashBounds = it.boundsInRoot() }
                    .graphicsLayer {
                        val s = if (isOverTrash) 1.12f else 1.0f
                        scaleX = s
                        scaleY = s
                    }
                    .sizeIn(minWidth = 176.dp, minHeight = 52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(
                        if (isOverTrash) visuals.accentRecord else visuals.bgPopup
                    )
                    .border(
                        width = if (isOverTrash) 2.dp else 1.5.dp,
                        color = if (isOverTrash) visuals.textPrimary else visuals.accentRecord,
                        shape = RoundedCornerShape(26.dp)
                    )
                    .padding(horizontal = 18.dp, vertical = 10.dp)
                    .testTag("mixer_slot_trash_zone"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Trash Drop Zone",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (isOverTrash) "SOLTAR P/ APAGAR" else "ARRASTE P/ APAGAR",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = Color.White
                    )
                }
            }

            // Floating dragged-plugin badge tracking finger via graphicsLayer (zero relayout)
            val draggedPlugin = MixerPluginId.fromId(draggingSlotConfig?.pluginType ?: 0)
            val badgeLabel = when (val t = dropTarget) {
                is SlotDropResult.DeleteToTrash -> "APAGAR ${draggedPlugin.shortName}"
                is SlotDropResult.MoveToSlot -> {
                    val dstName = if (t.channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${t.channelIndex + 1}"
                    "${draggedPlugin.shortName} -> $dstName S${t.slotIndex + 1}"
                }
                SlotDropResult.None -> draggedPlugin.shortName
            }
            val badgeAccent = when (dropTarget) {
                is SlotDropResult.DeleteToTrash -> visuals.accentRecord
                is SlotDropResult.MoveToSlot -> visuals.accentPrimary
                SlotDropResult.None -> draggedPlugin.accentColor
            }
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = (dragPointerRoot.x - mixerRootTopLeft.x) - 56.dp.toPx()
                        translationY = (dragPointerRoot.y - mixerRootTopLeft.y) - 54.dp.toPx()
                    }
                    .clip(RoundedCornerShape(8.dp))
                    .background(visuals.bgPopup)
                    .border(2.dp, badgeAccent, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
                    .testTag("mixer_drag_ghost")
            ) {
                Text(
                    text = badgeLabel,
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 10.sp,
                    color = Color.White
                )
            }
        }
    }

    // 1. Floating Pop-Up Window Host when tapping any loaded plugin slot (CH 1..10 or MAIN)
    openPopupSlot?.let { (chIdx, slotIdx) ->
        val ch = channels.find { it.channelIndex == chIdx }
            ?: channels.getOrNull(chIdx)
            ?: if (chIdx == NativeEngine.MASTER_BUS_CHANNEL) defaultMasterChannel() else MixerChannelConfig(chIdx)
        val slot = ch.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
        if (slot.pluginType == 0) {
            openPopupSlot = null
        } else {
            MixerPluginPopup(
                channelIndex = chIdx,
                slotIndex = slotIdx,
                slot = slot,
                pads = pads,
                isEngineRunning = isEngineRunning,
                onToggleBypass = {
                    val nextByp = !slot.bypassed
                    NativeEngine.setMixerSlotBypass(chIdx, slotIdx, nextByp)
                    onUpdateChannel(chIdx) { curCh ->
                        val updated = curCh.slots.toMutableList()
                        if (slotIdx < updated.size) {
                            updated[slotIdx] = updated[slotIdx].copy(bypassed = nextByp)
                        }
                        curCh.copy(slots = updated)
                    }
                },
                onParamDrag = { pIdx, v ->
                    NativeEngine.setMixerSlotParam(chIdx, slotIdx, pIdx, v)
                    if (autoRecorder != null) {
                        val plugin = MixerPluginId.fromId(slot.pluginType)
                        val paramLabel = plugin.params.getOrNull(pIdx)?.name ?: "P${pIdx + 1}"
                        val chLabel = if (chIdx == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${chIdx + 1}"
                        autoRecorder(
                            AutomationTargetSpec(
                                label = "$chLabel ${plugin.shortName} $paramLabel",
                                targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                targetId = chIdx,
                                targetSubId = slotIdx,
                                targetParamId = pIdx,
                                minValue = 0f,
                                maxValue = 1f,
                                currentValue = v,
                                colorHex = 0xFF26C6DAL
                            )
                        )
                    }
                },
                onParamCommit = { pIdx, v ->
                    NativeEngine.setMixerSlotParam(chIdx, slotIdx, pIdx, v)
                    onUpdateChannel(chIdx) { curCh ->
                        val updatedSlots = curCh.slots.toMutableList()
                        while (updatedSlots.size <= slotIdx) {
                            updatedSlots.add(MixerSlotConfig(updatedSlots.size))
                        }
                        val curSlot = updatedSlots[slotIdx]
                        val newParams = curSlot.params.toMutableList()
                        val needSize = maxOf(6, pIdx + 1)
                        while (newParams.size < needSize) newParams.add(0.5f)
                        newParams[pIdx] = v
                        updatedSlots[slotIdx] = curSlot.copy(params = newParams)
                        curCh.copy(slots = updatedSlots)
                    }
                },
                onResetParams = {
                    val plugin = MixerPluginId.fromId(slot.pluginType)
                    val defaults = plugin.params.map { it.defaultNorm }.toMutableList()
                    while (defaults.size < 6) defaults.add(0.5f)
                    defaults.forEachIndexed { idx, v ->
                        NativeEngine.setMixerSlotParam(chIdx, slotIdx, idx, v)
                    }
                    onUpdateChannel(chIdx) { curCh ->
                        val updatedSlots = curCh.slots.toMutableList()
                        if (slotIdx < updatedSlots.size) {
                            updatedSlots[slotIdx] = updatedSlots[slotIdx].copy(params = defaults)
                        }
                        curCh.copy(slots = updatedSlots)
                    }
                },
                onOpenSwapPicker = {
                    pluginPickerSlot = chIdx to slotIdx
                },
                onRemovePlugin = {
                    NativeEngine.setMixerSlotPlugin(chIdx, slotIdx, 0)
                    onUpdateChannel(chIdx) { curCh ->
                        val updatedSlots = curCh.slots.toMutableList()
                        while (updatedSlots.size <= slotIdx) {
                            updatedSlots.add(MixerSlotConfig(updatedSlots.size))
                        }
                        updatedSlots[slotIdx] = MixerSlotConfig(slotIndex = slotIdx)
                        curCh.copy(slots = updatedSlots)
                    }
                    openPopupSlot = null
                },
                onDismiss = { openPopupSlot = null },
                onMoveSlot = { delta ->
                    val targetSlot = (slotIdx + delta).coerceIn(0, NativeEngine.NUM_MIXER_SLOTS - 1)
                    if (targetSlot != slotIdx) {
                        val reordered = reorderMixerSlots(ch.slots, slotIdx, targetSlot)
                        syncChannelChainToNative(chIdx, reordered)
                        onUpdateChannel(chIdx) { curCh -> curCh.copy(slots = reordered) }
                        openPopupSlot = chIdx to targetSlot
                    }
                },
                hasCopiedSlot = copiedSlot != null,
                onCopySlot = {
                    copiedSlot = cloneMixerSlot(slot, slotIdx)
                },
                onPasteSlot = {
                    copiedSlot?.let { src ->
                        val pasted = cloneMixerSlot(src, slotIdx)
                        onUpdateChannel(chIdx) { curCh ->
                            val updatedSlots = MutableList(NativeEngine.NUM_MIXER_SLOTS) { i ->
                                curCh.slots.getOrElse(i) { MixerSlotConfig(slotIndex = i) }
                            }
                            updatedSlots[slotIdx] = pasted
                            syncChannelChainToNative(chIdx, updatedSlots)
                            curCh.copy(slots = updatedSlots)
                        }
                    }
                }
            )
        }
    }

    // 2. Plugin Picker Dialog (Sidechain Duck & Mask + 10 other plugins + Paste copied slot)
    pluginPickerSlot?.let { (chIdx, slotIdx) ->
        val currentPluginId = channels.getOrNull(chIdx)?.slots?.getOrNull(slotIdx)?.pluginType ?: 0
        MixerPluginPickerDialog(
            channelIndex = chIdx,
            slotIndex = slotIdx,
            currentPluginId = currentPluginId,
            copiedSlot = copiedSlot,
            onPasteCopiedSlot = {
                copiedSlot?.let { src ->
                    val pasted = cloneMixerSlot(src, slotIdx)
                    onUpdateChannel(chIdx) { curCh ->
                        val updatedSlots = MutableList(NativeEngine.NUM_MIXER_SLOTS) { i ->
                            curCh.slots.getOrElse(i) { MixerSlotConfig(slotIndex = i) }
                        }
                        updatedSlots[slotIdx] = pasted
                        syncChannelChainToNative(chIdx, updatedSlots)
                        curCh.copy(slots = updatedSlots)
                    }
                    pluginPickerSlot = null
                    if (pasted.pluginType != 0) openPopupSlot = chIdx to slotIdx
                }
            },
            onSelectPlugin = { plugin ->
                NativeEngine.setMixerSlotPlugin(chIdx, slotIdx, plugin.id)
                onUpdateChannel(chIdx) { ch ->
                    val updatedSlots = ch.slots.toMutableList()
                    while (updatedSlots.size <= slotIdx) {
                        updatedSlots.add(MixerSlotConfig(updatedSlots.size))
                    }
                    val defaultParams = if (plugin == MixerPluginId.NONE) {
                        listOf(0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
                    } else {
                        plugin.params.map { it.defaultNorm }.toMutableList().apply {
                            while (size < 6) add(0.5f)
                        }
                    }
                    defaultParams.forEachIndexed { idx, pv ->
                        NativeEngine.setMixerSlotParam(chIdx, slotIdx, idx, pv)
                    }
                    updatedSlots[slotIdx] = MixerSlotConfig(
                        slotIndex = slotIdx,
                        pluginType = plugin.id,
                        bypassed = false,
                        params = defaultParams
                    )
                    ch.copy(slots = updatedSlots)
                }
                pluginPickerSlot = null
                // Koala workflow: selecting a plugin opens its floating window right away
                if (plugin != MixerPluginId.NONE) {
                    openPopupSlot = chIdx to slotIdx
                } else {
                    openPopupSlot = null
                }
            },
            onDismiss = { pluginPickerSlot = null }
        )
    }

    // 3. Channel Header Routing, Pan & FX Chain Copy/Paste Pop-Up Dialog
    routingChannelIndex?.let { chIdx ->
        val ch = channels.getOrNull(chIdx) ?: MixerChannelConfig(chIdx)
        ChannelRoutingDialog(
            channel = ch,
            pads = pads,
            hasCopiedChain = copiedPluginChain != null,
            onCopyChain = {
                copiedPluginChain = cloneMixerPluginChain(ch.slots)
            },
            onPasteChain = {
                copiedPluginChain?.let { src ->
                    val cloned = cloneMixerPluginChain(src)
                    syncChannelChainToNative(chIdx, cloned)
                    onUpdateChannel(chIdx) { it.copy(slots = cloned) }
                }
            },
            onAssignPadToChannel = onAssignPadToChannel,
            onPanChange = { v -> NativeEngine.setMixerChannelSpatialPan(chIdx, v, ch.panY, ch.panZ) },
            onPanCommit = { v ->
                NativeEngine.setMixerChannelSpatialPan(chIdx, v, ch.panY, ch.panZ)
                onUpdateChannel(chIdx) { it.copy(pan = v) }
            },
            onDismiss = { routingChannelIndex = null }
        )
    }

    // Floating 3D XYZ Spatial Stage Popup for any of the 10 mixer channels
    spatialPanChannelIndex?.let { chIdx ->
        val chCfg = channels.getOrNull(chIdx) ?: MixerChannelConfig(chIdx)
        SpatialPan3dPopup(
            channelIndex = chIdx,
            initialX = chCfg.pan,
            initialY = chCfg.panY,
            initialZ = chCfg.panZ,
            onSpatialDrag = { px, py, pz ->
                NativeEngine.setMixerChannelSpatialPan(chIdx, px, py, pz)
            },
            onSpatialCommit = { px, py, pz ->
                NativeEngine.setMixerChannelSpatialPan(chIdx, px, py, pz)
                onUpdateChannel(chIdx) { it.copy(pan = px, panY = py, panZ = pz) }
            },
            onDismiss = { spatialPanChannelIndex = null }
        )
    }
}

private fun syncChannelChainToNative(channelIndex: Int, slots: List<MixerSlotConfig>) {
    if (!NativeEngine.isAvailable) return
    for (i in 0 until NativeEngine.NUM_MIXER_SLOTS) {
        val s = slots.getOrNull(i) ?: MixerSlotConfig(slotIndex = i)
        NativeEngine.setMixerSlotPlugin(channelIndex, i, s.pluginType)
        NativeEngine.setMixerSlotBypass(channelIndex, i, s.bypassed)
        if (s.pluginType != 0) {
            s.params.forEachIndexed { pIdx, pv ->
                NativeEngine.setMixerSlotParam(channelIndex, i, pIdx, pv)
            }
        }
    }
}

@Composable
private fun KoalaChannelStrip(
    channel: MixerChannelConfig,
    stripSize: MixerStripSize,
    stripWidthDp: Int = stripSize.stripWidthDp,
    routedPads: List<Int>,
    peakL: Float,
    peakR: Float,
    holdL: Float,
    holdR: Float,
    onOpenRouting: () -> Unit,
    onSlotClick: (slotIdx: Int) -> Unit,
    onVolumeDrag: (Float) -> Unit,
    onVolumeCommit: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onToggleAllFxBypass: () -> Unit = {},
    onSpatialPanDrag: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onSpatialPanCommit: (Float, Float, Float) -> Unit = { _, _, _ -> },
    onOpenSpatialPanPopup: () -> Unit = {},
    draggingSlotKey: Pair<Int, Int>? = null,
    dropTarget: SlotDropResult = SlotDropResult.None,
    onRegisterSlotBounds: (Int, Rect) -> Unit = { _, _ -> },
    onSlotDragStart: (Int, Int, MixerSlotConfig, Offset) -> Unit = { _, _, _, _ -> },
    onSlotDragMove: (Offset) -> Unit = {},
    onSlotDragEnd: () -> Unit = {},
    onSlotDragCancel: () -> Unit = {}
) {
    val v = LocalPadForgeVisuals.current
    val stripBg = v.bgPanel
    val slotEmptyBg = v.bgSurface
    val borderCol = v.borderColor
    val accentCol = v.accentPrimary
    val secondaryCol = v.accentSecondary
    val textPrimaryCol = v.textPrimary
    val textSecondaryCol = v.textSecondary
    val chCorner = v.cornerRadiusDp.coerceAtLeast(3.dp)

    val chIdx = channel.channelIndex
    val isSmall = stripSize == MixerStripSize.SMALL
    val isMedium = stripSize == MixerStripSize.MEDIUM
    val activeSlotCount = channel.slots.count { MixerPluginId.fromId(it.pluginType) != MixerPluginId.NONE }
    val allFxBypassed = allLoadedSlotsBypassed(channel.slots)
    val hasAnyFx = activeSlotCount > 0

    if (isSmall) {
        // FL Studio Thin Compact Strip (36dp wide): all 10 channels fit simultaneously on phone width
        val peakMax = maxOf(peakL, peakR).coerceIn(0f, 1.15f)
        Column(
            modifier = Modifier
                .width(stripWidthDp.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(chCorner))
                .background(stripBg)
                .border(1.dp, if (channel.solo) accentCol else borderCol, RoundedCornerShape(chCorner))
                .padding(2.dp)
                .testTag("mixer_channel_$chIdx"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Compact Channel Number Header (tap to route)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(if (routedPads.isNotEmpty()) accentCol.copy(alpha = 0.25f) else slotEmptyBg)
                    .border(1.dp, if (routedPads.isNotEmpty()) accentCol else borderCol.copy(alpha = 0.7f), RoundedCornerShape(chCorner))
                    .clickable { onOpenRouting() }
                    .testTag("mixer_ch_header_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${chIdx + 1}",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = textPrimaryCol,
                        maxLines = 1
                    )
                    if (activeSlotCount > 0) {
                        Text(
                            text = if (allFxBypassed) "BYP" else "${activeSlotCount}FX",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.sp,
                            color = if (allFxBypassed) textSecondaryCol else accentCol,
                            maxLines = 1
                        )
                    }
                }
            }

            // Scrollable stacked FX plugin slots list (zero squishing/clipping in SMALL mode)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .clip(RoundedCornerShape(chCorner))
                    .background(slotEmptyBg.copy(alpha = 0.45f))
                    .border(1.dp, borderCol.copy(alpha = 0.4f), RoundedCornerShape(chCorner))
                    .verticalScroll(rememberScrollState())
                    .padding(1.dp)
                    .testTag("mixer_small_fx_list_$chIdx"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (s in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                    val slot = channel.slots.getOrNull(s) ?: MixerSlotConfig(s)
                    val plugin = MixerPluginId.fromId(slot.pluginType)
                    val loaded = plugin != MixerPluginId.NONE
                    val isDraggingThis = draggingSlotKey == (chIdx to s)
                    val isDropHere = dropTarget is SlotDropResult.MoveToSlot &&
                        dropTarget.channelIndex == chIdx && dropTarget.slotIndex == s
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .onGloballyPositioned { onRegisterSlotBounds(s, it.boundsInRoot()) }
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    isDropHere -> accentCol.copy(alpha = 0.65f)
                                    isDraggingThis -> accentCol.copy(alpha = 0.18f)
                                    loaded && slot.bypassed -> accentCol.copy(alpha = 0.30f)
                                    loaded -> accentCol
                                    else -> slotEmptyBg
                                }
                            )
                            .then(
                                if (isDropHere) Modifier.border(1.5.dp, textPrimaryCol, RoundedCornerShape(2.dp))
                                else Modifier
                            )
                            .clickable { onSlotClick(s) }
                            .then(
                                if (loaded) Modifier.pointerInput(chIdx, s, slot.pluginType) {
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = { startOffset -> onSlotDragStart(chIdx, s, slot, startOffset) },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            onSlotDragMove(dragAmount)
                                        },
                                        onDragEnd = { onSlotDragEnd() },
                                        onDragCancel = { onSlotDragCancel() }
                                    )
                                } else Modifier
                            )
                            .padding(horizontal = 2.dp)
                            .testTag("mixer_slot_${chIdx}_$s"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (loaded) plugin.shortName.take(4) else "S${s + 1}",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.5.sp,
                            color = when {
                                !loaded -> textSecondaryCol.copy(alpha = 0.6f)
                                slot.bypassed -> v.onAccentPrimary.copy(alpha = 0.6f)
                                else -> v.onAccentPrimary
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }

            // Slim Fader + Thin Peak Meter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(3.dp))
                    .background(v.bgPanelDeep)
                    .border(1.dp, borderCol.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                    .padding(1.dp),
                horizontalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                KoalaCoralVerticalFader(
                    keyId = "ch_fader_sm_$chIdx",
                    initial = channel.volume,
                    defaultValue = 1.0f,
                    onDragValue = onVolumeDrag,
                    onCommitValue = onVolumeCommit,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("mixer_fader_$chIdx")
                )
                Canvas(
                    modifier = Modifier
                        .width(4.dp)
                        .fillMaxHeight()
                ) {
                    drawRect(color = v.bgPrimary, size = size)
                    val frac = (peakMax / 1.15f).coerceIn(0f, 1f)
                    val fillH = size.height * frac
                    val color = when {
                        peakMax > 0.96f -> secondaryCol
                        peakMax > 0.72f -> v.accentRecord
                        else -> accentCol
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(0f, size.height - fillH),
                        size = Size(size.width, fillH)
                    )
                }
            }

            // Compact Global FX Bypass Toggle (SMALL strip)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(
                        when {
                            !hasAnyFx -> slotEmptyBg.copy(alpha = 0.55f)
                            allFxBypassed -> slotEmptyBg
                            else -> accentCol.copy(alpha = 0.85f)
                        }
                    )
                    .border(
                        1.dp,
                        if (hasAnyFx && !allFxBypassed) accentCol else borderCol,
                        RoundedCornerShape(chCorner)
                    )
                    .clickable(enabled = hasAnyFx) { onToggleAllFxBypass() }
                    .testTag("mixer_ch_fx_bypass_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (allFxBypassed) "OFF" else "FX",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = when {
                        !hasAnyFx -> textSecondaryCol.copy(alpha = 0.45f)
                        allFxBypassed -> textSecondaryCol
                        else -> Color.Black
                    }
                )
            }

            // Compact Mute Toggle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(if (channel.mute) secondaryCol else slotEmptyBg)
                    .border(1.dp, if (channel.mute) secondaryCol else borderCol, RoundedCornerShape(chCorner))
                    .clickable { onToggleMute() }
                    .testTag("mixer_mute_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (channel.mute) Color.White else secondaryCol
                )
            }

            // Compact Solo Toggle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(if (channel.solo) accentCol else slotEmptyBg)
                    .border(1.dp, if (channel.solo) accentCol else borderCol, RoundedCornerShape(chCorner))
                    .clickable { onToggleSolo() }
                    .testTag("mixer_solo_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (channel.solo) Color.Black else accentCol
                )
            }

            // Bottom 3D XYZ Spatial Pan indicator (SMALL strip — tap to open stage popup)
            MiniSpatialPan3dPad(
                channelIndex = chIdx,
                panX = channel.pan,
                panY = channel.panY,
                panZ = channel.panZ,
                isSmall = true,
                isMedium = false,
                onSpatialDrag = onSpatialPanDrag,
                onSpatialCommit = onSpatialPanCommit,
                onOpenPopup = onOpenSpatialPanPopup
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .width(stripWidthDp.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(chCorner))
            .background(stripBg)
            .border(1.dp, borderCol, RoundedCornerShape(chCorner))
            .padding(3.dp)
            .testTag("mixer_channel_$chIdx"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Channel Header ("CH 1" .. "CH 10") - tap to route pads & pan
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(chCorner))
                .background(slotEmptyBg)
                .border(1.dp, borderCol.copy(alpha = 0.7f), RoundedCornerShape(chCorner))
                .clickable { onOpenRouting() }
                .padding(horizontal = 4.dp)
                .testTag("mixer_ch_header_$chIdx"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "CH ${chIdx + 1}",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = textPrimaryCol,
                    maxLines = 1
                )
                Text(
                    text = if (routedPads.isEmpty()) "ROUTE PADS"
                    else routedPads.take(3).joinToString(",") { padSymbolLabel(it) } +
                        if (routedPads.size > 3) "+" else "",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = if (routedPads.isNotEmpty()) accentCol else textSecondaryCol,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Scrollable 10 Vertical Insert Plugin Slots (S1..S10, each >= 48dp touch height)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.46f)
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, borderCol.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                .verticalScroll(rememberScrollState())
        ) {
            for (slotIdx in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                val slot = channel.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                val plugin = MixerPluginId.fromId(slot.pluginType)
                val isLoaded = plugin != MixerPluginId.NONE

                val isDraggingThis = draggingSlotKey == (chIdx to slotIdx)
                val isDropHere = dropTarget is SlotDropResult.MoveToSlot &&
                    dropTarget.channelIndex == chIdx && dropTarget.slotIndex == slotIdx
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .onGloballyPositioned { onRegisterSlotBounds(slotIdx, it.boundsInRoot()) }
                        .background(
                            when {
                                isDropHere -> accentCol.copy(alpha = 0.65f)
                                isDraggingThis -> accentCol.copy(alpha = 0.18f)
                                !isLoaded -> slotEmptyBg
                                slot.bypassed -> accentCol.copy(alpha = 0.25f)
                                else -> accentCol
                            }
                        )
                        .then(
                            if (isDropHere) Modifier.border(2.dp, textPrimaryCol)
                            else Modifier
                        )
                        .clickable { onSlotClick(slotIdx) }
                        .then(
                            if (isLoaded) Modifier.pointerInput(chIdx, slotIdx, slot.pluginType) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset -> onSlotDragStart(chIdx, slotIdx, slot, startOffset) },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onSlotDragMove(dragAmount)
                                    },
                                    onDragEnd = { onSlotDragEnd() },
                                    onDragCancel = { onSlotDragCancel() }
                                )
                            } else Modifier
                        )
                        .padding(horizontal = 4.dp)
                        .testTag("mixer_slot_${chIdx}_$slotIdx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoaded) plugin.shortName else "--",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isLoaded) 10.sp else 11.sp,
                        color = when {
                            !isLoaded -> textSecondaryCol.copy(alpha = 0.65f)
                            slot.bypassed -> v.onAccentPrimary.copy(alpha = 0.55f)
                            else -> v.onAccentPrimary
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (slotIdx < NativeEngine.NUM_MIXER_SLOTS - 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(borderCol.copy(alpha = 0.5f))
                    )
                }
            }
        }

        // Fader + Dual Stereo VU Meter with dB scale
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.54f)
                .clip(RoundedCornerShape(4.dp))
                .background(v.bgPanelDeep)
                .border(1.dp, borderCol.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KoalaCoralVerticalFader(
                keyId = "ch_fader_$chIdx",
                initial = channel.volume,
                defaultValue = 1.0f,
                automationSpecBuilder = { curVal ->
                    AutomationTargetSpec(
                        label = "CH ${chIdx + 1} VOL",
                        targetType = AutomationTargetType.MIXER_CH_VOL,
                        targetId = chIdx,
                        minValue = 0f,
                        maxValue = 1.25f,
                        currentValue = curVal,
                        colorHex = 0xFFE95678L
                    )
                },
                onDragValue = onVolumeDrag,
                onCommitValue = onVolumeCommit,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("mixer_fader_$chIdx")
            )

            KoalaStereoVuMeter(
                peakL = peakL,
                peakR = peakR,
                holdL = holdL,
                holdR = holdR,
                modifier = Modifier
                    .width(if (isMedium) 24.dp else 46.dp)
                    .fillMaxHeight()
            )
        }

        // Per-channel Global FX Bypass Button (MEDIUM / BIG strips)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(chCorner))
                .background(
                    when {
                        !hasAnyFx -> slotEmptyBg.copy(alpha = 0.55f)
                        allFxBypassed -> slotEmptyBg
                        else -> accentCol
                    }
                )
                .border(
                    1.dp,
                    if (hasAnyFx && !allFxBypassed) accentCol else borderCol,
                    RoundedCornerShape(chCorner)
                )
                .clickable(enabled = hasAnyFx) { onToggleAllFxBypass() }
                .testTag("mixer_ch_fx_bypass_$chIdx"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    !hasAnyFx -> "NO FX"
                    allFxBypassed -> "FX BYP"
                    else -> "FX ON"
                },
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = if (isMedium) 8.sp else 9.sp,
                color = when {
                    !hasAnyFx -> textSecondaryCol.copy(alpha = 0.5f)
                    allFxBypassed -> textSecondaryCol
                    else -> Color.Black
                },
                maxLines = 1
            )
        }

        // Bottom M | S Buttons (50dp x 48dp touch targets)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = if (isMedium) 30.dp else 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(if (channel.mute) secondaryCol else slotEmptyBg)
                    .border(
                        1.dp,
                        if (channel.mute) secondaryCol else borderCol,
                        RoundedCornerShape(chCorner)
                    )
                    .clickable { onToggleMute() }
                    .testTag("mixer_mute_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isMedium) 11.sp else 13.sp,
                    color = if (channel.mute) Color.White else secondaryCol
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = if (isMedium) 30.dp else 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(chCorner))
                    .background(if (channel.solo) accentCol else slotEmptyBg)
                    .border(
                        1.dp,
                        if (channel.solo) accentCol else borderCol,
                        RoundedCornerShape(chCorner)
                    )
                    .clickable { onToggleSolo() }
                    .testTag("mixer_solo_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isMedium) 11.sp else 13.sp,
                    color = if (channel.solo) Color.Black else accentCol
                )
            }
        }

        // Bottom 3D XYZ Spatial Pan radar (all 10 channels — drag XY, tap for full XYZ popup, double-tap reset)
        MiniSpatialPan3dPad(
            channelIndex = chIdx,
            panX = channel.pan,
            panY = channel.panY,
            panZ = channel.panZ,
            isSmall = false,
            isMedium = isMedium,
            onSpatialDrag = onSpatialPanDrag,
            onSpatialCommit = onSpatialPanCommit,
            onOpenPopup = onOpenSpatialPanPopup
        )
    }
}

@Composable
private fun KoalaMainStrip(
    masterChannel: MixerChannelConfig,
    stripSize: MixerStripSize,
    mainWidthDp: Int = stripSize.mainWidthDp,
    masterVolume: Float,
    masterMuted: Boolean,
    peakL: Float,
    peakR: Float,
    holdL: Float,
    holdR: Float,
    lufs: Float,
    correlation: Float,
    onMasterVolumeDrag: (Float) -> Unit,
    onMasterVolumeCommit: (Float) -> Unit,
    onToggleMasterMute: () -> Unit,
    onToggleAllFxBypass: () -> Unit = {},
    onSlotClick: (slotIdx: Int) -> Unit,
    draggingSlotKey: Pair<Int, Int>? = null,
    dropTarget: SlotDropResult = SlotDropResult.None,
    onRegisterSlotBounds: (Int, Rect) -> Unit = { _, _ -> },
    onSlotDragStart: (Int, Int, MixerSlotConfig, Offset) -> Unit = { _, _, _, _ -> },
    onSlotDragMove: (Offset) -> Unit = {},
    onSlotDragEnd: () -> Unit = {},
    onSlotDragCancel: () -> Unit = {}
) {
    val v = LocalPadForgeVisuals.current
    val masterCorner = v.cornerRadiusDp.coerceAtLeast(3.dp)
    val mainStripBg = v.bgPanel.copy(alpha = 0.96f)
    val mainSlotEmpty = v.bgSurface
    val mainAccent = v.accentSecondary
    val mainBorder = v.borderColor
    val hasAnyMasterFx = hasLoadedSlots(masterChannel.slots)
    val allMasterFxBypassed = allLoadedSlotsBypassed(masterChannel.slots)
    val isPhaseError = correlation < -0.05f

    Column(
        modifier = Modifier
            .width(mainWidthDp.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(masterCorner))
            .background(mainStripBg)
            .border(1.5.dp, mainAccent.copy(alpha = 0.85f), RoundedCornerShape(masterCorner))
            .padding(3.dp)
            .testTag("mixer_main_strip"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // MAIN Bright Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(masterCorner))
                .background(mainSlotEmpty)
                .border(1.dp, mainAccent.copy(alpha = 0.7f), RoundedCornerShape(masterCorner)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "MAIN",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = mainAccent,
                    maxLines = 1
                )
                Text(
                    text = "MASTER BUS",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = v.textPrimary.copy(alpha = 0.82f)
                )
            }
        }

        // Master Global FX Bypass Toggle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(masterCorner))
                .background(
                    when {
                        !hasAnyMasterFx -> mainSlotEmpty.copy(alpha = 0.55f)
                        allMasterFxBypassed -> mainSlotEmpty
                        else -> mainAccent
                    }
                )
                .border(1.dp, if (hasAnyMasterFx && !allMasterFxBypassed) mainAccent else mainBorder, RoundedCornerShape(masterCorner))
                .clickable(enabled = hasAnyMasterFx) { onToggleAllFxBypass() }
                .testTag("mixer_main_fx_bypass"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = when {
                    !hasAnyMasterFx -> "NO FX"
                    allMasterFxBypassed -> "FX BYP"
                    else -> "FX ON"
                },
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = when {
                    !hasAnyMasterFx -> v.textSecondary.copy(alpha = 0.5f)
                    allMasterFxBypassed -> v.textSecondary
                    else -> Color.Black
                },
                maxLines = 1
            )
        }

        // Scrollable 10 Mastering Plugin Insert Slots (same catalog & popups as CH 1..10)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .clip(RoundedCornerShape(masterCorner))
                .border(1.dp, mainAccent.copy(alpha = 0.45f), RoundedCornerShape(masterCorner))
                .verticalScroll(rememberScrollState())
        ) {
            for (slotIdx in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                val slot = masterChannel.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                val plugin = MixerPluginId.fromId(slot.pluginType)
                val isLoaded = plugin != MixerPluginId.NONE

                val mainCh = NativeEngine.MASTER_BUS_CHANNEL
                val isDraggingThis = draggingSlotKey == (mainCh to slotIdx)
                val isDropHere = dropTarget is SlotDropResult.MoveToSlot &&
                    dropTarget.channelIndex == mainCh && dropTarget.slotIndex == slotIdx
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .onGloballyPositioned { onRegisterSlotBounds(slotIdx, it.boundsInRoot()) }
                        .background(
                            when {
                                isDropHere -> v.statusPositive.copy(alpha = 0.7f)
                                isDraggingThis -> v.statusPositive.copy(alpha = 0.2f)
                                !isLoaded -> mainSlotEmpty
                                slot.bypassed -> v.statusPositive.copy(alpha = 0.28f)
                                else -> v.statusPositive
                            }
                        )
                        .then(
                            if (isDropHere) Modifier.border(2.dp, Color.White)
                            else Modifier
                        )
                        .clickable { onSlotClick(slotIdx) }
                        .then(
                            if (isLoaded) Modifier.pointerInput(mainCh, slotIdx, slot.pluginType) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { startOffset -> onSlotDragStart(mainCh, slotIdx, slot, startOffset) },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onSlotDragMove(dragAmount)
                                    },
                                    onDragEnd = { onSlotDragEnd() },
                                    onDragCancel = { onSlotDragCancel() }
                                )
                            } else Modifier
                        )
                        .padding(horizontal = 4.dp)
                        .testTag("mixer_slot_${NativeEngine.MASTER_BUS_CHANNEL}_$slotIdx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoaded) plugin.shortName else "--",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isLoaded) 10.sp else 11.sp,
                        color = when {
                            !isLoaded -> Color.White.copy(alpha = 0.55f)
                            slot.bypassed -> Color.White.copy(alpha = 0.65f)
                            else -> Color.Black
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (slotIdx < NativeEngine.NUM_MIXER_SLOTS - 1) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(mainBorder.copy(alpha = 0.5f))
                    )
                }
            }
        }

        // LUFS Loudness & Stereo Phase Correlation Meter Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(v.bgPanelDeep)
                .border(
                    1.dp,
                    if (isPhaseError) v.accentRecord else v.accentPrimary.copy(alpha = 0.45f),
                    RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 5.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mixer_main_lufs"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LUFS",
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = v.textSecondary
                )
                Text(
                    text = if (lufs <= -69.5f) "-INF" else "%.1f".format(lufs),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = when {
                        lufs > -6.0f -> v.accentSecondary
                        lufs > -14.0f -> v.accentPrimary
                        else -> v.textPrimary
                    }
                )
            }

            // Stereo Phase Correlation bar (-1.0 .. +1.0) + Phase Error indicator
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mixer_main_phase"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isPhaseError) "PHASE ERR" else "STEREO",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        color = if (isPhaseError) v.accentRecord else v.accentPrimary
                    )
                    Text(
                        text = "%+.2f".format(correlation),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        color = if (isPhaseError) v.accentRecord else v.textSecondary
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(2.dp))
                ) {
                    val w = size.width
                    val h = size.height
                    drawRect(color = v.bgPrimary, size = Size(w, h))
                    val centerX = w * 0.5f
                    // Center zero-line marker
                    drawLine(
                        color = v.textSecondary.copy(alpha = 0.5f),
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    val norm = ((correlation.coerceIn(-1f, 1f) + 1f) * 0.5f)
                    val xPos = norm * w
                    val barStart = minOf(centerX, xPos)
                    val barWidth = kotlin.math.abs(xPos - centerX).coerceAtLeast(2.dp.toPx())
                    val corrColor = when {
                        correlation < -0.05f -> v.accentRecord
                        correlation < 0.25f -> v.accentSecondary
                        else -> v.accentPrimary
                    }
                    drawRect(
                        color = corrColor,
                        topLeft = Offset(barStart, 1.dp.toPx()),
                        size = Size(barWidth, (h - 2.dp.toPx()).coerceAtLeast(2f))
                    )
                }
            }
        }

        // Master Fader + Distinct Mint Stereo VU Meter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.58f)
                .clip(RoundedCornerShape(4.dp))
                .background(mainSlotEmpty.copy(alpha = 0.65f))
                .border(1.dp, v.statusPositive.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                .padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KoalaCoralVerticalFader(
                keyId = "main_master_fader",
                initial = masterVolume,
                defaultValue = 1.0f,
                automationSpecBuilder = { curVal ->
                    AutomationTargetSpec(
                        label = "MAIN VOL",
                        targetType = AutomationTargetType.GLOBAL_PARAM,
                        targetParamId = NativeEngine.PARAM_MASTER_GAIN,
                        minValue = 0f,
                        maxValue = 1.5f,
                        currentValue = curVal,
                        colorHex = 0xFF69F0AEL
                    )
                },
                onDragValue = onMasterVolumeDrag,
                onCommitValue = onMasterVolumeCommit,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("mixer_main_fader")
            )

            KoalaStereoVuMeter(
                peakL = peakL,
                peakR = peakR,
                holdL = holdL,
                holdR = holdR,
                barColor = v.statusPositive,
                modifier = Modifier
                    .width(46.dp)
                    .fillMaxHeight()
            )
        }

        // Bottom Full-Width M (Mute) Button
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (masterMuted) v.accentRecord else mainSlotEmpty)
                .border(
                    1.dp,
                    if (masterMuted) v.accentRecord else mainAccent.copy(alpha = 0.7f),
                    RoundedCornerShape(4.dp)
                )
                .clickable { onToggleMasterMute() }
                .testTag("mixer_main_mute"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "M",
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (masterMuted) Color.White else v.accentRecord
            )
        }
    }
}

@Composable
private fun KoalaCoralVerticalFader(
    keyId: String,
    initial: Float,
    defaultValue: Float,
    automationSpecBuilder: ((Float) -> AutomationTargetSpec)? = null,
    onDragValue: (Float) -> Unit,
    onCommitValue: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val autoCreator = LocalAutomationCreator.current
    val autoRecorder = LocalAutomationRecorder.current
    val liveAuto = LocalLiveAutomationValues.current
    val haptic = LocalHapticFeedback.current
    var showMenu by remember { mutableStateOf(false) }
    var localValue by remember(keyId, initial) { mutableFloatStateOf(initial.coerceIn(0f, 1.25f)) }
    val autoKey = remember(keyId, automationSpecBuilder) { automationSpecBuilder?.invoke(initial)?.key() }
    val displayValue = autoKey?.let { liveAuto[it] }?.coerceIn(0f, 1.25f) ?: localValue
    val dragHolder = remember(keyId) { floatArrayOf(localValue) }
    SideEffect { dragHolder[0] = localValue }

    val dbLabel = remember(displayValue) {
        when {
            displayValue <= 0.002f -> "-∞ dB"
            else -> {
                val db = 20f * log10(displayValue)
                if (abs(db) < 0.05f) "0.0 dB" else "%.1f dB".format(db)
            }
        }
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(v.bgPanelDeep)
            .pointerInput(keyId, automationSpecBuilder, autoCreator) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    var curVal = dragHolder[0]
                    var totalDist = 0f
                    var menuTriggered = false
                    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis.toLong().coerceAtLeast(360L)
                    while (true) {
                        val evt = withTimeoutOrNull(if (menuTriggered || totalDist > 10f) 10000L else longPressTimeoutMs) {
                            awaitPointerEvent()
                        }
                        if (evt == null) {
                            if (totalDist <= 10f && automationSpecBuilder != null && autoCreator != null) {
                                menuTriggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showMenu = true
                                break
                            }
                            continue
                        }
                        val ch = evt.changes.firstOrNull { it.id == down.id } ?: break
                        if (ch.pressed) {
                            val delta = ch.positionChange()
                            totalDist += abs(delta.x) + abs(delta.y)
                            if (delta.y != 0f) {
                                ch.consume()
                                val deltaVal = (-delta.y / h) * 1.25f
                                val next = (curVal + deltaVal).coerceIn(0f, 1.25f)
                                if (next != curVal) {
                                    curVal = next
                                    dragHolder[0] = next
                                    localValue = next
                                    onDragValue(next)
                                    if (automationSpecBuilder != null && autoRecorder != null) {
                                        autoRecorder(automationSpecBuilder(next).copy(currentValue = next))
                                    }
                                }
                            }
                        } else {
                            onCommitValue(curVal)
                            if (automationSpecBuilder != null && autoRecorder != null) {
                                autoRecorder(automationSpecBuilder(curVal).copy(currentValue = curVal))
                            }
                            break
                        }
                    }
                }
            }
            .pointerInput(keyId, defaultValue) {
                detectTapGestures(
                    onDoubleTap = {
                        dragHolder[0] = defaultValue
                        localValue = defaultValue
                        onDragValue(defaultValue)
                        onCommitValue(defaultValue)
                        if (automationSpecBuilder != null && autoRecorder != null) {
                            autoRecorder(automationSpecBuilder(defaultValue).copy(currentValue = defaultValue))
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        // Coral Solid Fill Bar from bottom up
        Canvas(modifier = Modifier.fillMaxSize()) {
            val norm = (displayValue / 1.25f).coerceIn(0f, 1f)
            val fillH = size.height * norm
            if (fillH > 1f) {
                drawRect(
                    color = v.accentSecondary,
                    topLeft = Offset(0f, size.height - fillH),
                    size = Size(size.width, fillH)
                )
            }
            // Top fader edge highlight line
            val edgeY = (size.height - fillH).coerceIn(1f, size.height - 1f)
            drawLine(
                color = v.textPrimary.copy(alpha = 0.7f),
                start = Offset(0f, edgeY),
                end = Offset(size.width, edgeY),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        // Rotated -90° high-contrast dB readout inside the fader bar
        Text(
            text = dbLabel,
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = if ((displayValue / 1.25f) > 0.45f) v.onAccentSecondary else v.textPrimary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints.copy(minWidth = 0, maxWidth = Int.MAX_VALUE))
                    layout(placeable.height, placeable.width) {
                        placeable.place(
                            x = (placeable.height - placeable.width) / 2,
                            y = (placeable.width - placeable.height) / 2
                        )
                    }
                }
                .graphicsLayer { rotationZ = -90f }
        )

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            if (automationSpecBuilder != null && autoCreator != null) {
                DropdownMenuItem(
                    text = { Text("CRIAR AUTO CLIPE", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                    onClick = {
                        showMenu = false
                        autoCreator(automationSpecBuilder(localValue))
                    }
                )
            }
            DropdownMenuItem(
                text = { Text("RESETAR PADRAO", fontFamily = HelveticaFontFamily, fontSize = 12.sp) },
                onClick = {
                    showMenu = false
                    dragHolder[0] = defaultValue
                    localValue = defaultValue
                    onDragValue(defaultValue)
                    onCommitValue(defaultValue)
                }
            )
        }
    }
}

@Composable
private fun KoalaStereoVuMeter(
    peakL: Float,
    peakR: Float,
    holdL: Float,
    holdR: Float,
    barColor: Color = LocalPadForgeVisuals.current.accentPrimary,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = modifier.padding(vertical = 2.dp, horizontal = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Dual L/R Bars + Peak-Hold Ticks
        Canvas(
            modifier = Modifier
                .width(18.dp)
                .fillMaxHeight()
        ) {
            val w = size.width
            val h = size.height
            val barW = ((w - 2.dp.toPx()) / 2f).coerceAtLeast(3f)

            fun drawBar(x: Float, level: Float, hold: Float) {
                val norm = level.coerceIn(0f, 1f)
                val barH = h * norm
                drawRect(
                    color = v.bgPanelDeep,
                    topLeft = Offset(x, 0f),
                    size = Size(barW, h)
                )
                if (barH > 1f) {
                    drawRect(
                        color = if (norm > 0.96f) v.accentRecord else barColor,
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH)
                    )
                }
                val holdNorm = hold.coerceIn(0f, 1f)
                if (holdNorm > 0.02f) {
                    val hy = h - h * holdNorm
                    drawLine(
                        color = barColor,
                        start = Offset(x, hy),
                        end = Offset(x + barW, hy),
                        strokeWidth = 1.5.dp.toPx()
                    )
                }
            }

            drawBar(0f, peakL, holdL)
            drawBar(barW + 2.dp.toPx(), peakR, holdR)
        }

        // Koala dB Scale Ticks ("0", "12", "24", "36", "54")
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 2.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            listOf("0", "12", "24", "36", "54").forEach { tick ->
                Text(
                    text = tick,
                    fontFamily = HelveticaFontFamily,
                    fontSize = 8.sp,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ChannelRoutingDialog(
    channel: MixerChannelConfig,
    pads: Map<Int, PadUiModel>,
    hasCopiedChain: Boolean,
    onCopyChain: () -> Unit,
    onPasteChain: () -> Unit,
    onAssignPadToChannel: (padIndex: Int, channelIndex: Int) -> Unit,
    onPanChange: (Float) -> Unit,
    onPanCommit: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val chIdx = channel.channelIndex
    var selectedBank by remember { mutableIntStateOf(0) }

    AnchoredMiniPopup(
        title = "CH ${chIdx + 1} • ROUTING",
        subtitle = "Pads □ × ○ △ -> CH ${chIdx + 1}",
        accentColor = v.accentPrimary,
        testTag = "channel_routing_popup",
        minWidthDp = 224,
        maxWidthDp = 264,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
                // Copy / Paste FX Chain Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(v.bgPrimary)
                            .border(1.dp, v.accentPrimary, RoundedCornerShape(6.dp))
                            .clickable { onCopyChain() }
                            .testTag("mixer_copy_fx_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "COPY FX",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = v.accentPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (hasCopiedChain) v.accentPrimary.copy(alpha = 0.22f) else v.bgPrimary)
                            .border(1.dp, if (hasCopiedChain) v.accentPrimary else v.borderColor, RoundedCornerShape(6.dp))
                            .clickable(enabled = hasCopiedChain) { onPasteChain() }
                            .testTag("mixer_paste_fx_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PASTE FX",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (hasCopiedChain) Color.White else v.textSecondary
                        )
                    }
                }
                // Channel Stereo Pan Knob
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CHANNEL PAN",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = v.textPrimary
                    )
                    ParamKnob(
                        paramId = -1,
                        label = "PAN",
                        valueRange = -1.0f..1.0f,
                        initial = channel.pan,
                        defaultValue = 0.0f,
                        displayFormatter = { v ->
                            when {
                                v < -0.05f -> "L${(-v * 100).toInt()}"
                                v > 0.05f -> "R${(v * 100).toInt()}"
                                else -> "C"
                            }
                        },
                        accentColor = v.accentPrimary,
                        sizeDp = 42.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "CH ${chIdx + 1} PAN",
                            targetType = AutomationTargetType.MIXER_CH_PAN,
                            targetId = chIdx,
                            minValue = -1.0f,
                            maxValue = 1.0f,
                            currentValue = channel.pan,
                            colorHex = 0xFF26C6DAL
                        ),
                        onCustomChange = onPanChange,
                        onValueChangeFinished = onPanCommit
                    )
                }

                // 4 PlayStation Bank Switcher Row (□ × ○ △)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (bank in 0 until 4) {
                        val isSel = selectedBank == bank
                        val accent = padBankColor(bank)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) accent.copy(alpha = 0.25f) else v.bgPrimary)
                                .border(1.dp, if (isSel) accent else v.borderColor, RoundedCornerShape(6.dp))
                                .clickable { selectedBank = bank }
                                .testTag("mixer_route_bank_$bank"),
                            contentAlignment = Alignment.Center
                        ) {
                            PlayStationGlyph(bank = bank, tint = accent, glyphSize = 14.dp)
                        }
                    }
                }

                // 4x4 Grid of Pads for selected PlayStation Bank
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val bankOffset = selectedBank * 16
                    for (r in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (c in 0 until 4) {
                                val pIdx = bankOffset + r * 4 + c
                                val pad = pads[pIdx]
                                val curCh = pad?.mixerChannel ?: -1
                                val assignedHere = curCh == chIdx
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                assignedHere -> v.accentPrimary
                                                curCh >= 0 -> v.accentSecondary.copy(alpha = 0.25f)
                                                else -> v.bgPrimary
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                assignedHere -> v.accentPrimary
                                                curCh >= 0 -> v.accentSecondary
                                                else -> v.borderColor
                                            },
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable {
                                            val nextBus = if (assignedHere) -1 else chIdx
                                            onAssignPadToChannel(pIdx, nextBus)
                                        }
                                        .testTag("mixer_route_pad_$pIdx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = padSymbolLabel(pIdx),
                                            fontFamily = HelveticaFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = if (assignedHere) Color.Black else v.textPrimary
                                        )
                                        Text(
                                            text = if (assignedHere) "CH${chIdx + 1}" else if (curCh >= 0) "CH${curCh + 1}" else "MAIN",
                                            fontFamily = HelveticaFontFamily,
                                            fontSize = 7.sp,
                                            color = if (assignedHere) Color.Black else if (curCh >= 0) v.accentSecondary else v.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

@Composable
private fun MixerPluginPickerDialog(
    channelIndex: Int,
    slotIndex: Int,
    currentPluginId: Int,
    copiedSlot: MixerSlotConfig? = null,
    onPasteCopiedSlot: () -> Unit = {},
    onSelectPlugin: (MixerPluginId) -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    AnchoredMiniPopup(
        title = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) {
            "MAIN • SLOT ${slotIndex + 1}"
        } else {
            "CH ${channelIndex + 1} • SLOT ${slotIndex + 1}"
        },
        accentColor = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) v.statusPositive else v.accentPrimary,
        testTag = "plugin_picker_popup",
        minWidthDp = 216,
        maxWidthDp = 256,
        onDismiss = onDismiss
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .testTag("plugin_picker_list"),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
                if (copiedSlot != null && copiedSlot.pluginType != 0) {
                    val copiedPlugin = MixerPluginId.fromId(copiedSlot.pluginType)
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(v.accentPrimary.copy(alpha = 0.22f))
                                .border(1.dp, v.accentPrimary, RoundedCornerShape(6.dp))
                                .clickable { onPasteCopiedSlot() }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("plugin_picker_paste_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentPaste,
                                contentDescription = "Paste Plugin",
                                tint = v.accentPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "PASTE: ${copiedPlugin.shortName}",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Black,
                                fontSize = 10.sp,
                                color = Color.White
                            )
                        }
                    }
                }
                if (currentPluginId != 0) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(v.accentRecord.copy(alpha = 0.2f))
                                .border(1.dp, v.accentRecord, RoundedCornerShape(6.dp))
                                .clickable { onSelectPlugin(MixerPluginId.NONE) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("plugin_pick_none"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "REMOVE PLUGIN (EMPTY SLOT)",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = v.accentRecord
                            )
                        }
                    }
                }

                items(MixerPluginId.selectablePlugins) { plugin ->
                    val isCurrent = plugin.id == currentPluginId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .sizeIn(minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isCurrent) plugin.accentColor.copy(alpha = 0.25f) else v.bgPrimary)
                            .border(
                                1.dp,
                                if (isCurrent) plugin.accentColor else v.borderColor,
                                RoundedCornerShape(6.dp)
                            )
                            .clickable { onSelectPlugin(plugin) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("plugin_pick_${plugin.id}"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = plugin.title.uppercase(),
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = plugin.accentColor
                            )
                            Text(
                                text = when (plugin) {
                                    MixerPluginId.SIDECHAIN -> "DUCK • FREQ MASKING (CHILOREX STYLE)"
                                    MixerPluginId.FREE_CLIP -> "6 CURVES • DPC TRANSIENT • EROSION"
                                    MixerPluginId.PRO_EQ_4V -> "4-BAND M/S • LIVE FFT • RES SUPPRESS"
                                    MixerPluginId.OTT -> "3-BAND UP/DOWN • XFER STYLE"
                                    MixerPluginId.PUNCHER -> "DUAL-ENV TRANSIENTS • HARMONIC BIAS"
                                    MixerPluginId.TRANSIENT_STEREO -> "TRANSIENT-AWARE M/S WIDTH ENHANCER"
                                    MixerPluginId.KARBURATOR -> "FUZZ / TUBE / TAPE / SP404 • MONO-GUARD"
                                    else -> plugin.params.joinToString(" • ") { it.name }
                                },
                                fontFamily = HelveticaFontFamily,
                                fontSize = 8.sp,
                                color = v.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val isNew = plugin == MixerPluginId.SIDECHAIN ||
                            plugin == MixerPluginId.FREE_CLIP ||
                            plugin == MixerPluginId.PRO_EQ_4V ||
                            plugin == MixerPluginId.OTT ||
                            plugin == MixerPluginId.PUNCHER ||
                            plugin == MixerPluginId.TRANSIENT_STEREO ||
                            plugin == MixerPluginId.KARBURATOR
                        val badgeColor = if (plugin == MixerPluginId.SIDECHAIN) v.accentSecondary else plugin.accentColor
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(badgeColor.copy(alpha = if (isNew) 0.2f else 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = if (isNew) "NEW" else plugin.category,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 8.sp,
                                color = badgeColor
                            )
                        }
                    }
                }
            }
        }
    }
