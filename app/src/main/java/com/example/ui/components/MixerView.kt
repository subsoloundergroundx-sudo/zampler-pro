package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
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
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.KoalaMixerBg
import com.example.ui.theme.KoalaMixerBorder
import com.example.ui.theme.KoalaMixerSlotEmpty
import com.example.ui.theme.KoalaMixerStripBg
import com.example.ui.theme.PastelMint
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.log10

private val MainMasterStripBg = Color(0xFF332670)
private val MainMasterSlotEmpty = Color(0xFF3C2E82)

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
    // Active modal states:
    // - routingChannelIndex: opens pad-assignment & pan dialog when CH header is tapped
    // - pluginPickerSlot: opens plugin list when empty slot is tapped or SWAP pressed (supports ch 0..9 + 10 MAIN)
    // - openPopupSlot: opens floating Koala-style plugin window when loaded slot is tapped
    var routingChannelIndex by remember { mutableStateOf<Int?>(null) }
    var pluginPickerSlot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var openPopupSlot by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var copiedPluginChain by remember { mutableStateOf<List<MixerSlotConfig>?>(null) }
    var stripSize by remember { mutableStateOf(MixerStripSize.BIG) }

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
        while (isActive) {
            if (isEngineRunning && NativeEngine.isAvailable) {
                for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    val pL = NativeEngine.getMixerChannelPeakL(ch)
                    val pR = NativeEngine.getMixerChannelPeakR(ch)
                    channelPeaksL[ch] = pL
                    channelPeaksR[ch] = pR
                    channelHoldsL[ch] = maxOf(pL, channelHoldsL[ch] * 0.94f)
                    channelHoldsR[ch] = maxOf(pR, channelHoldsR[ch] * 0.94f)
                }
                val mL = NativeEngine.getMasterPeakL()
                val mR = NativeEngine.getMasterPeakR()
                masterPeakL = mL
                masterPeakR = mR
                masterHoldL = maxOf(mL, masterHoldL * 0.94f)
                masterHoldR = maxOf(mR, masterHoldR * 0.94f)
                masterLufs = NativeEngine.getMasterLufs().coerceIn(-70f, 3f)
                masterCorrelation = NativeEngine.getMasterCorrelation().coerceIn(-1f, 1f)
                meterTick++
            } else {
                var any = false
                for (ch in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    if (channelPeaksL[ch] > 0.001f || channelPeaksR[ch] > 0.001f) any = true
                    channelPeaksL[ch] *= 0.78f
                    channelPeaksR[ch] *= 0.78f
                    channelHoldsL[ch] *= 0.85f
                    channelHoldsR[ch] *= 0.85f
                }
                if (masterPeakL > 0.001f || masterPeakR > 0.001f) any = true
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(8.dp))
            .background(KoalaMixerBg)
            .border(1.dp, KoalaMixerBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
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
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = RetroTextPrimary,
                    modifier = Modifier.testTag("mixer_cpu_label")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isCompactWidth) {
                        Text(
                            text = "10 CH",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = KoalaCyan,
                            modifier = Modifier.padding(end = 3.dp)
                        )
                    }
                    MixerStripSize.entries.forEach { mode ->
                        val active = stripSize == mode
                        val tag = when (mode) {
                            MixerStripSize.SMALL -> "mixer_size_small"
                            MixerStripSize.MEDIUM -> "mixer_size_medium"
                            MixerStripSize.BIG -> "mixer_size_big"
                        }
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clickable { stripSize = mode }
                                .padding(vertical = 8.dp, horizontal = 2.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (active) KoalaCyan else KoalaMixerSlotEmpty)
                                    .border(1.dp, if (active) Color.White else KoalaMixerBorder, RoundedCornerShape(4.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (active) Color.Black else RetroTextSecondary
                                )
                            }
                        }
                    }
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
                        }
                    )
                }

                // Rightmost MAIN Master Bus Strip: brighter surface, 10 mastering plugin slots, LUFS & Stereo Phase meters
                KoalaMainStrip(
                    masterChannel = masterBus,
                    stripSize = stripSize,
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
                    onSlotClick = { slotIdx ->
                        val slot = masterBus.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                        if (slot.pluginType == 0) {
                            pluginPickerSlot = NativeEngine.MASTER_BUS_CHANNEL to slotIdx
                        } else {
                            openPopupSlot = NativeEngine.MASTER_BUS_CHANNEL to slotIdx
                        }
                    }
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
                }
            )
        }
    }

    // 2. Plugin Picker Dialog (Sidechain Duck & Mask + 10 other plugins)
    pluginPickerSlot?.let { (chIdx, slotIdx) ->
        val currentPluginId = channels.getOrNull(chIdx)?.slots?.getOrNull(slotIdx)?.pluginType ?: 0
        MixerPluginPickerDialog(
            channelIndex = chIdx,
            slotIndex = slotIdx,
            currentPluginId = currentPluginId,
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
            onPanChange = { v -> NativeEngine.setMixerChannelPan(chIdx, v) },
            onPanCommit = { v ->
                NativeEngine.setMixerChannelPan(chIdx, v)
                onUpdateChannel(chIdx) { it.copy(pan = v) }
            },
            onDismiss = { routingChannelIndex = null }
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
    onToggleSolo: () -> Unit
) {
    val chIdx = channel.channelIndex
    val isSmall = stripSize == MixerStripSize.SMALL
    val isMedium = stripSize == MixerStripSize.MEDIUM
    val activeSlotCount = channel.slots.count { MixerPluginId.fromId(it.pluginType) != MixerPluginId.NONE }

    if (isSmall) {
        // FL Studio Thin Compact Strip (36dp wide): all 10 channels fit simultaneously on phone width
        val peakMax = maxOf(peakL, peakR).coerceIn(0f, 1.15f)
        Column(
            modifier = Modifier
                .width(stripSize.stripWidthDp.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(4.dp))
                .background(KoalaMixerStripBg)
                .border(1.dp, if (channel.solo) KoalaCyan else KoalaMixerBorder, RoundedCornerShape(4.dp))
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
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (routedPads.isNotEmpty()) KoalaCyan.copy(alpha = 0.25f) else KoalaMixerSlotEmpty)
                    .border(1.dp, if (routedPads.isNotEmpty()) KoalaCyan else KoalaMixerBorder.copy(alpha = 0.7f), RoundedCornerShape(3.dp))
                    .clickable { onOpenRouting() }
                    .testTag("mixer_ch_header_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${chIdx + 1}",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp,
                        color = Color.White,
                        maxLines = 1
                    )
                    if (activeSlotCount > 0) {
                        Text(
                            text = "${activeSlotCount}FX",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.sp,
                            color = KoalaCyan,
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
                    .clip(RoundedCornerShape(3.dp))
                    .background(KoalaMixerSlotEmpty.copy(alpha = 0.45f))
                    .border(1.dp, KoalaMixerBorder.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(1.dp)
                    .testTag("mixer_small_fx_list_$chIdx"),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                for (s in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                    val slot = channel.slots.getOrNull(s) ?: MixerSlotConfig(s)
                    val plugin = MixerPluginId.fromId(slot.pluginType)
                    val loaded = plugin != MixerPluginId.NONE
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(
                                when {
                                    loaded && slot.bypassed -> KoalaCyan.copy(alpha = 0.30f)
                                    loaded -> KoalaCyan
                                    else -> KoalaMixerSlotEmpty
                                }
                            )
                            .clickable { onSlotClick(s) }
                            .padding(horizontal = 2.dp)
                            .testTag("mixer_slot_${chIdx}_$s"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (loaded) plugin.shortName.take(4) else "S${s + 1}",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 6.5.sp,
                            color = when {
                                !loaded -> RetroTextSecondary.copy(alpha = 0.6f)
                                slot.bypassed -> Color.White.copy(alpha = 0.6f)
                                else -> Color.Black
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
                    .background(KoalaMixerSlotEmpty.copy(alpha = 0.65f))
                    .border(1.dp, KoalaMixerBorder.copy(alpha = 0.4f), RoundedCornerShape(3.dp))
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
                    drawRect(color = Color(0xFF0A0D16), size = size)
                    val frac = (peakMax / 1.15f).coerceIn(0f, 1f)
                    val fillH = size.height * frac
                    val color = when {
                        peakMax > 0.96f -> KoalaCoral
                        peakMax > 0.72f -> Color(0xFFF2C94C)
                        else -> KoalaCyan
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(0f, size.height - fillH),
                        size = Size(size.width, fillH)
                    )
                }
            }

            // Compact Mute Toggle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (channel.mute) KoalaCoral else KoalaMixerSlotEmpty)
                    .border(1.dp, if (channel.mute) KoalaCoral else KoalaMixerBorder, RoundedCornerShape(3.dp))
                    .clickable { onToggleMute() }
                    .testTag("mixer_mute_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (channel.mute) Color.White else KoalaCoral
                )
            }

            // Compact Solo Toggle
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (channel.solo) KoalaCyan else KoalaMixerSlotEmpty)
                    .border(1.dp, if (channel.solo) KoalaCyan else KoalaMixerBorder, RoundedCornerShape(3.dp))
                    .clickable { onToggleSolo() }
                    .testTag("mixer_solo_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = if (channel.solo) Color.Black else KoalaCyan
                )
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .width(stripSize.stripWidthDp.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(KoalaMixerStripBg)
            .border(1.dp, KoalaMixerBorder, RoundedCornerShape(6.dp))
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
                .clip(RoundedCornerShape(4.dp))
                .background(KoalaMixerSlotEmpty)
                .border(1.dp, KoalaMixerBorder.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                .clickable { onOpenRouting() }
                .padding(horizontal = 4.dp)
                .testTag("mixer_ch_header_$chIdx"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "CH ${chIdx + 1}",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Color.White,
                    maxLines = 1
                )
                Text(
                    text = if (routedPads.isEmpty()) "ROUTE PADS"
                    else routedPads.take(3).joinToString(",") { padSymbolLabel(it) } +
                        if (routedPads.size > 3) "+" else "",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = if (routedPads.isNotEmpty()) KoalaCyan else RetroTextSecondary,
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
                .border(1.dp, KoalaMixerBorder.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                .verticalScroll(rememberScrollState())
        ) {
            for (slotIdx in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                val slot = channel.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                val plugin = MixerPluginId.fromId(slot.pluginType)
                val isLoaded = plugin != MixerPluginId.NONE

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            when {
                                !isLoaded -> KoalaMixerSlotEmpty
                                slot.bypassed -> KoalaCyan.copy(alpha = 0.25f)
                                else -> KoalaCyan
                            }
                        )
                        .clickable { onSlotClick(slotIdx) }
                        .padding(horizontal = 4.dp)
                        .testTag("mixer_slot_${chIdx}_$slotIdx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isLoaded) plugin.shortName else "--",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isLoaded) 10.sp else 11.sp,
                        color = when {
                            !isLoaded -> RetroTextSecondary.copy(alpha = 0.65f)
                            slot.bypassed -> Color.White.copy(alpha = 0.55f)
                            else -> Color.White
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
                            .background(KoalaMixerBorder.copy(alpha = 0.5f))
                    )
                }
            }
        }

        // Fader + Dual Cyan Stereo VU Meter with dB scale
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.54f)
                .clip(RoundedCornerShape(4.dp))
                .background(KoalaMixerSlotEmpty.copy(alpha = 0.65f))
                .border(1.dp, KoalaMixerBorder.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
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
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (channel.mute) KoalaCoral else KoalaMixerSlotEmpty)
                    .border(
                        1.dp,
                        if (channel.mute) KoalaCoral else KoalaMixerBorder,
                        RoundedCornerShape(4.dp)
                    )
                    .clickable { onToggleMute() }
                    .testTag("mixer_mute_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "M",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isMedium) 11.sp else 13.sp,
                    color = if (channel.mute) Color.White else KoalaCoral
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .sizeIn(minWidth = if (isMedium) 30.dp else 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (channel.solo) KoalaCyan else KoalaMixerSlotEmpty)
                    .border(
                        1.dp,
                        if (channel.solo) KoalaCyan else KoalaMixerBorder,
                        RoundedCornerShape(4.dp)
                    )
                    .clickable { onToggleSolo() }
                    .testTag("mixer_solo_$chIdx"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "S",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (isMedium) 11.sp else 13.sp,
                    color = if (channel.solo) Color.Black else KoalaCyan
                )
            }
        }
    }
}

@Composable
private fun KoalaMainStrip(
    masterChannel: MixerChannelConfig,
    stripSize: MixerStripSize,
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
    onSlotClick: (slotIdx: Int) -> Unit
) {
    val isPhaseError = correlation < -0.05f

    Column(
        modifier = Modifier
            .width(stripSize.mainWidthDp.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(6.dp))
            .background(MainMasterStripBg)
            .border(1.5.dp, PastelMint.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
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
                .clip(RoundedCornerShape(4.dp))
                .background(MainMasterSlotEmpty)
                .border(1.dp, PastelMint.copy(alpha = 0.7f), RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "MAIN",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = PastelMint,
                    maxLines = 1
                )
                Text(
                    text = "MASTER BUS",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 7.sp,
                    color = Color.White.copy(alpha = 0.82f)
                )
            }
        }

        // Scrollable 10 Mastering Plugin Insert Slots (same catalog & popups as CH 1..10)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.42f)
                .clip(RoundedCornerShape(4.dp))
                .border(1.dp, PastelMint.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                .verticalScroll(rememberScrollState())
        ) {
            for (slotIdx in 0 until NativeEngine.NUM_MIXER_SLOTS) {
                val slot = masterChannel.slots.getOrNull(slotIdx) ?: MixerSlotConfig(slotIdx)
                val plugin = MixerPluginId.fromId(slot.pluginType)
                val isLoaded = plugin != MixerPluginId.NONE

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(
                            when {
                                !isLoaded -> MainMasterSlotEmpty
                                slot.bypassed -> PastelMint.copy(alpha = 0.28f)
                                else -> PastelMint
                            }
                        )
                        .clickable { onSlotClick(slotIdx) }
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
                            .background(KoalaMixerBorder.copy(alpha = 0.5f))
                    )
                }
            }
        }

        // LUFS Loudness & Stereo Phase Correlation Meter Block
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF18113E))
                .border(
                    1.dp,
                    if (isPhaseError) RetroRecordRed else PastelMint.copy(alpha = 0.45f),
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
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = RetroTextSecondary
                )
                Text(
                    text = if (lufs <= -69.5f) "-INF" else "%.1f".format(lufs),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = when {
                        lufs > -6.0f -> KoalaCoral
                        lufs > -14.0f -> PastelMint
                        else -> Color.White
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
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        color = if (isPhaseError) RetroRecordRed else PastelMint
                    )
                    Text(
                        text = "%+.2f".format(correlation),
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 7.sp,
                        color = if (isPhaseError) RetroRecordRed else RetroTextSecondary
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
                    drawRect(color = Color(0xFF0B0E18), size = Size(w, h))
                    val centerX = w * 0.5f
                    // Center zero-line marker
                    drawLine(
                        color = Color.White.copy(alpha = 0.45f),
                        start = Offset(centerX, 0f),
                        end = Offset(centerX, h),
                        strokeWidth = 1.dp.toPx()
                    )
                    val norm = ((correlation.coerceIn(-1f, 1f) + 1f) * 0.5f)
                    val xPos = norm * w
                    val barStart = minOf(centerX, xPos)
                    val barWidth = kotlin.math.abs(xPos - centerX).coerceAtLeast(2.dp.toPx())
                    val corrColor = when {
                        correlation < -0.05f -> RetroRecordRed
                        correlation < 0.25f -> Color(0xFFFFE066)
                        else -> PastelMint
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
                .background(MainMasterSlotEmpty.copy(alpha = 0.65f))
                .border(1.dp, PastelMint.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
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
                barColor = PastelMint,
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
                .background(if (masterMuted) KoalaCoral else MainMasterSlotEmpty)
                .border(
                    1.dp,
                    if (masterMuted) KoalaCoral else PastelMint.copy(alpha = 0.7f),
                    RoundedCornerShape(4.dp)
                )
                .clickable { onToggleMasterMute() }
                .testTag("mixer_main_mute"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "M",
                fontFamily = HelveticaFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = if (masterMuted) Color.White else KoalaCoral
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
    val autoCreator = LocalAutomationCreator.current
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
            .background(Color(0xFF150F33))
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
                                }
                            }
                        } else {
                            onCommitValue(curVal)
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
                    color = KoalaCoral,
                    topLeft = Offset(0f, size.height - fillH),
                    size = Size(size.width, fillH)
                )
            }
            // Top fader edge highlight line
            val edgeY = (size.height - fillH).coerceIn(1f, size.height - 1f)
            drawLine(
                color = Color.White.copy(alpha = 0.7f),
                start = Offset(0f, edgeY),
                end = Offset(size.width, edgeY),
                strokeWidth = 1.5.dp.toPx()
            )
        }

        // Rotated -90° white dB readout inside the fader bar (like Koala Sampler)
        Text(
            text = dbLabel,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = Color.White,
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
    barColor: Color = KoalaCyan,
    modifier: Modifier = Modifier
) {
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
                    color = Color(0xFF150F33),
                    topLeft = Offset(x, 0f),
                    size = Size(barW, h)
                )
                if (barH > 1f) {
                    drawRect(
                        color = if (norm > 0.96f) KoalaCoral else barColor,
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
    val chIdx = channel.channelIndex
    var selectedBank by remember { mutableIntStateOf(0) }

    AnchoredMiniPopup(
        title = "CH ${chIdx + 1} • ROUTING",
        subtitle = "Pads □ × ○ △ -> CH ${chIdx + 1}",
        accentColor = KoalaCyan,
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
                            .background(RetroDarkBg)
                            .border(1.dp, KoalaCyan, RoundedCornerShape(6.dp))
                            .clickable { onCopyChain() }
                            .testTag("mixer_copy_fx_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "COPY FX",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = KoalaCyan
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (hasCopiedChain) KoalaCyan.copy(alpha = 0.22f) else RetroDarkBg)
                            .border(1.dp, if (hasCopiedChain) KoalaCyan else RetroBorder, RoundedCornerShape(6.dp))
                            .clickable(enabled = hasCopiedChain) { onPasteChain() }
                            .testTag("mixer_paste_fx_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "PASTE FX",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (hasCopiedChain) Color.White else RetroTextSecondary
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
                        color = RetroTextPrimary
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
                        accentColor = KoalaCyan,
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
                                .background(if (isSel) accent.copy(alpha = 0.25f) else RetroDarkBg)
                                .border(1.dp, if (isSel) accent else RetroBorder, RoundedCornerShape(6.dp))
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
                                                assignedHere -> KoalaCyan
                                                curCh >= 0 -> KoalaCoral.copy(alpha = 0.25f)
                                                else -> RetroDarkBg
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            when {
                                                assignedHere -> KoalaCyan
                                                curCh >= 0 -> KoalaCoral
                                                else -> RetroBorder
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
                                            color = if (assignedHere) Color.Black else RetroTextPrimary
                                        )
                                        Text(
                                            text = if (assignedHere) "CH${chIdx + 1}" else if (curCh >= 0) "CH${curCh + 1}" else "MAIN",
                                            fontFamily = HelveticaFontFamily,
                                            fontSize = 7.sp,
                                            color = if (assignedHere) Color.Black else if (curCh >= 0) KoalaCoral else RetroTextSecondary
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
    onSelectPlugin: (MixerPluginId) -> Unit,
    onDismiss: () -> Unit
) {
    AnchoredMiniPopup(
        title = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) {
            "MAIN • SLOT ${slotIndex + 1}"
        } else {
            "CH ${channelIndex + 1} • SLOT ${slotIndex + 1}"
        },
        accentColor = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) PastelMint else KoalaCyan,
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
                if (currentPluginId != 0) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .sizeIn(minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(RetroRecordRed.copy(alpha = 0.2f))
                                .border(1.dp, RetroRecordRed, RoundedCornerShape(6.dp))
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
                                color = RetroRecordRed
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
                            .background(if (isCurrent) plugin.accentColor.copy(alpha = 0.25f) else RetroDarkBg)
                            .border(
                                1.dp,
                                if (isCurrent) plugin.accentColor else RetroBorder,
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
                                    else -> plugin.params.joinToString(" • ") { it.name }
                                },
                                fontFamily = HelveticaFontFamily,
                                fontSize = 8.sp,
                                color = RetroTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val isNew = plugin == MixerPluginId.SIDECHAIN ||
                            plugin == MixerPluginId.FREE_CLIP ||
                            plugin == MixerPluginId.PRO_EQ_4V ||
                            plugin == MixerPluginId.OTT
                        val badgeColor = if (plugin == MixerPluginId.SIDECHAIN) KoalaCoral else plugin.accentColor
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
