package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.project.AutomationPoint
import com.example.project.AutomationTargetType
import com.example.project.MixerChannelConfig
import com.example.project.PatternSlotConfig
import com.example.project.TimelineAutomationClip
import com.example.project.TimelinePatternClip
import com.example.project.TimelineTrackConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.xperiaSkeuomorphicBevel
import java.util.UUID

/**
 * Ready-to-drop automation clip preset bound to a real Mixer plugin slot, Mixer channel strip,
 * or Master FX target. Dropped clips start as a clean flat 4-beat curve users can shape freely.
 */
data class TimelinePickerAutoPreset(
    val id: String,
    val label: String,
    val subLabel: String,
    val targetType: AutomationTargetType,
    val targetId: Int,
    val targetSubId: Int,
    val targetParamId: Int,
    val minValue: Float = 0f,
    val maxValue: Float = 1f,
    val defaultNorm: Float = 0.5f,
    val colorHex: Long = 0xFFFFB300L
) {
    fun toAutomationClip(startBeat: Float, laneIndex: Int, lengthBeats: Float = 4f): TimelineAutomationClip {
        val safeNorm = defaultNorm.coerceIn(0f, 1f)
        val safeLen = lengthBeats.coerceAtLeast(1f)
        return TimelineAutomationClip(
            clipId = UUID.randomUUID().toString(),
            name = label,
            laneIndex = laneIndex,
            startBeat = startBeat.coerceAtLeast(0f),
            lengthBeats = safeLen,
            targetType = targetType,
            targetId = targetId,
            targetSubId = targetSubId,
            targetParamId = targetParamId,
            minValue = minValue,
            maxValue = maxValue,
            points = listOf(
                AutomationPoint(0f, safeNorm),
                AutomationPoint(safeLen, safeNorm)
            ),
            colorHex = colorHex
        )
    }
}

sealed interface TimelinePickerDragPayload {
    val label: String
    data class Pattern(val slot: PatternSlotConfig) : TimelinePickerDragPayload {
        override val label: String = "PAT ${slot.index + 1}"
    }
    data class AudioClone(val track: TimelineTrackConfig) : TimelinePickerDragPayload {
        override val label: String = track.name.take(12)
    }
    data class AutoPreset(val preset: TimelinePickerAutoPreset) : TimelinePickerDragPayload {
        override val label: String = preset.label
    }
}

/**
 * Dynamically scans the actual Mixer channels and loaded insert plugin slots to build
 * ready-to-drop automation presets tied to real active DSP plugins (EQ, Filter, Reverb,
 * Delay, Compressor, Exciter, Transient, SuperComp, etc.) plus core Master FX & channel strips.
 */
fun buildReadyPluginAutomationPresets(
    mixerChannels: List<MixerChannelConfig>
): List<TimelinePickerAutoPreset> {
    val out = mutableListOf<TimelinePickerAutoPreset>()

    // 1. Active Mixer Insert Plugin parameters (real loaded plugins only)
    mixerChannels.sortedBy { it.channelIndex }.forEach { ch ->
        val isMaster = ch.channelIndex >= NativeEngine.NUM_MIXER_CHANNELS
        val chName = if (isMaster) "MST" else "CH${ch.channelIndex + 1}"
        ch.slots.sortedBy { it.slotIndex }.forEach { slot ->
            val plugin = MixerPluginId.fromId(slot.pluginType)
            if (plugin == MixerPluginId.NONE) return@forEach
            val colorLong = 0xFF000000L or (
                ((plugin.accentColor.red * 255f).toLong().coerceIn(0L, 255L) shl 16) or
                    ((plugin.accentColor.green * 255f).toLong().coerceIn(0L, 255L) shl 8) or
                    (plugin.accentColor.blue * 255f).toLong().coerceIn(0L, 255L)
                )
            plugin.params.take(2).forEachIndexed { pIdx, spec ->
                val currentVal = slot.params.getOrNull(pIdx)?.coerceIn(0f, 1f) ?: spec.defaultNorm
                out += TimelinePickerAutoPreset(
                    id = "vst_${ch.channelIndex}_${slot.slotIndex}_$pIdx",
                    label = "$chName ${plugin.shortName} ${spec.name}",
                    subLabel = "SLOT ${slot.slotIndex + 1}",
                    targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                    targetId = ch.channelIndex,
                    targetSubId = slot.slotIndex,
                    targetParamId = pIdx,
                    minValue = 0f,
                    maxValue = 1f,
                    defaultNorm = currentVal,
                    colorHex = colorLong
                )
            }
        }
    }

    // 2. Channel Volume / Pan starter presets (for channels present in mixer)
    mixerChannels.sortedBy { it.channelIndex }.take(4).forEach { ch ->
        val chName = if (ch.channelIndex >= NativeEngine.NUM_MIXER_CHANNELS) "MST" else "CH${ch.channelIndex + 1}"
        out += TimelinePickerAutoPreset(
            id = "ch_vol_${ch.channelIndex}",
            label = "$chName VOL",
            subLabel = "MIXER",
            targetType = AutomationTargetType.MIXER_CH_VOL,
            targetId = ch.channelIndex,
            targetSubId = 0,
            targetParamId = 0,
            minValue = 0f,
            maxValue = 1.5f,
            defaultNorm = (ch.volume / 1.5f).coerceIn(0f, 1f),
            colorHex = 0xFF39A7FFL
        )
    }

    // 3. Global Master FX starter presets (always ready even on an empty mixer)
    out += listOf(
        TimelinePickerAutoPreset(
            id = "glob_master_vol",
            label = "MASTER VOL",
            subLabel = "MASTER",
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = 0,
            targetSubId = 0,
            targetParamId = NativeEngine.PARAM_MASTER_GAIN,
            minValue = 0f,
            maxValue = 1.5f,
            defaultNorm = 0.65f,
            colorHex = 0xFFFFB300L
        ),
        TimelinePickerAutoPreset(
            id = "glob_filter_cut",
            label = "FILTER CUT",
            subLabel = "FX",
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = 0,
            targetSubId = 0,
            targetParamId = NativeEngine.PARAM_FILTER_CUTOFF,
            minValue = 0f,
            maxValue = 1f,
            defaultNorm = 0.85f,
            colorHex = 0xFF24D6E8L
        ),
        TimelinePickerAutoPreset(
            id = "glob_reverb_mix",
            label = "REVERB MIX",
            subLabel = "FX",
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = 0,
            targetSubId = 0,
            targetParamId = NativeEngine.PARAM_REVERB_WET,
            minValue = 0f,
            maxValue = 1f,
            defaultNorm = 0.25f,
            colorHex = 0xFF56E06EL
        ),
        TimelinePickerAutoPreset(
            id = "glob_delay_mix",
            label = "DELAY MIX",
            subLabel = "FX",
            targetType = AutomationTargetType.GLOBAL_PARAM,
            targetId = 0,
            targetSubId = 0,
            targetParamId = NativeEngine.PARAM_DELAY_WET,
            minValue = 0f,
            maxValue = 1f,
            defaultNorm = 0.20f,
            colorHex = 0xFFFF6B6BL
        )
    )

    return out
}

@Composable
internal fun TimelineBottomPickerPanelEx(
    pickerExpanded: Boolean,
    pickerTab: Int,
    onToggleExpanded: () -> Unit,
    onSelectTab: (Int) -> Unit,
    placeBeat: Float,
    targetLane: Int,
    patternBank: List<PatternSlotConfig>,
    tracks: List<TimelineTrackConfig>,
    mixerChannels: List<MixerChannelConfig>,
    onAddPatternClip: (TimelinePatternClip) -> Unit,
    onRequestAddAudio: () -> Unit,
    onRequestAddAudioAt: ((Float, Int) -> Unit)?,
    onCloneAudioTrack: ((TimelineTrackConfig) -> Unit)?,
    onAddAutomationClip: (TimelineAutomationClip) -> Unit,
    onDragStart: (TimelinePickerDragPayload, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val autoPresets = remember(mixerChannels) { buildReadyPluginAutomationPresets(mixerChannels) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.bgPanel)
            .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.14f)
            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
            .testTag("timeline_picker_panel")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                    .pointerInput(Unit) { detectTapGestures(onTap = { onToggleExpanded() }) }
                    .padding(horizontal = 4.dp)
                    .testTag("timeline_picker_toggle"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (pickerExpanded) "▼ PICKER" else "▲ PICKER",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Black,
                    color = v.accentPrimary
                )
            }
            listOf("PATTERNS", "AUDIO", "AUTO").forEachIndexed { idx, lbl ->
                val active = pickerExpanded && pickerTab == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (active) v.accentPrimary.copy(alpha = 0.22f) else Color.Transparent)
                        .xperiaSkeuomorphicBevel(v.isSkeuomorphic && active, v.cornerRadiusDp, glossAlpha = 0.22f)
                        .border(1.dp, if (active) v.accentPrimary else v.borderColor.copy(alpha = 0.5f), RoundedCornerShape(v.cornerRadiusDp))
                        .pointerInput(idx) { detectTapGestures(onTap = { onSelectTab(idx) }) }
                        .testTag("timeline_picker_tab_$idx"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lbl,
                        fontFamily = HelveticaFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) v.accentPrimary else v.textSecondary
                    )
                }
            }
        }

        if (pickerExpanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (pickerTab) {
                    0 -> {
                        val activePats = patternBank.filter { it.notes.isNotEmpty() }.ifEmpty { patternBank.take(4) }
                        activePats.forEach { slot ->
                            PickerDraggableChip(
                                title = "P${slot.index + 1} (${slot.notes.size})",
                                subtitle = "SEGURE E ARRASTE",
                                accent = v.accentPrimary,
                                payload = TimelinePickerDragPayload.Pattern(slot),
                                testTag = "picker_add_pat_${slot.index}",
                                onTap = {
                                    onAddPatternClip(
                                        TimelinePatternClip(
                                            clipId = UUID.randomUUID().toString(),
                                            patternIndex = slot.index,
                                            customName = "PAT ${slot.index + 1}",
                                            laneIndex = targetLane,
                                            startBeat = placeBeat,
                                            lengthBeats = (slot.lengthSteps / 4f).coerceAtLeast(1f)
                                        )
                                    )
                                },
                                onDragStart = onDragStart,
                                onDragMove = onDragMove,
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragCancel
                            )
                        }
                    }
                    1 -> {
                        Box(
                            modifier = Modifier
                                .sizeIn(minWidth = 98.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.accentSecondary.copy(alpha = 0.22f))
                                .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.18f)
                                .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                                .pointerInput(placeBeat, targetLane) {
                                    detectTapGestures(onTap = {
                                        if (onRequestAddAudioAt != null) onRequestAddAudioAt(placeBeat, targetLane)
                                        else onRequestAddAudio()
                                    })
                                }
                                .padding(horizontal = 8.dp)
                                .testTag("picker_add_audio_file"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "+ IMPORT AUDIO",
                                fontFamily = HelveticaFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = v.accentSecondary
                            )
                        }
                        tracks.filter { it.isLoaded }.forEach { tr ->
                            PickerDraggableChip(
                                title = tr.name.take(10),
                                subtitle = if (tr.mixerTrack == 0) "MASTER" else "CH ${tr.mixerTrack}",
                                accent = v.accentSecondary,
                                payload = TimelinePickerDragPayload.AudioClone(tr),
                                testTag = "picker_audio_${tr.trackIndex}",
                                onTap = { onCloneAudioTrack?.invoke(tr) },
                                onDragStart = onDragStart,
                                onDragMove = onDragMove,
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragCancel
                            )
                        }
                    }
                    else -> {
                        autoPresets.forEach { preset ->
                            PickerDraggableChip(
                                title = preset.label,
                                subtitle = preset.subLabel,
                                accent = Color(preset.colorHex),
                                payload = TimelinePickerDragPayload.AutoPreset(preset),
                                testTag = "picker_auto_${preset.id}",
                                onTap = { onAddAutomationClip(preset.toAutomationClip(placeBeat, targetLane)) },
                                onDragStart = onDragStart,
                                onDragMove = onDragMove,
                                onDragEnd = onDragEnd,
                                onDragCancel = onDragCancel
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerDraggableChip(
    title: String,
    subtitle: String,
    accent: Color,
    payload: TimelinePickerDragPayload,
    testTag: String,
    onTap: () -> Unit,
    onDragStart: (TimelinePickerDragPayload, Offset) -> Unit,
    onDragMove: (Offset) -> Unit,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    var chipRootPos by remember { mutableStateOf(Offset.Zero) }
    val latestOnTap by rememberUpdatedState(onTap)
    val latestPayload by rememberUpdatedState(payload)
    val latestStart by rememberUpdatedState(onDragStart)
    val latestMove by rememberUpdatedState(onDragMove)
    val latestEnd by rememberUpdatedState(onDragEnd)
    val latestCancel by rememberUpdatedState(onDragCancel)

    Box(
        modifier = Modifier
            .sizeIn(minWidth = 88.dp, minHeight = 48.dp)
            .onGloballyPositioned { chipRootPos = it.positionInRoot() }
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(accent.copy(alpha = 0.16f))
            .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.18f)
            .border(1.dp, accent, RoundedCornerShape(v.cornerRadiusDp))
            .pointerInput(payload) {
                detectTapGestures(onTap = { latestOnTap() })
            }
            .pointerInput(payload) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        latestStart(latestPayload, chipRootPos + localOffset)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        latestMove(chipRootPos + change.position)
                    },
                    onDragEnd = { latestEnd() },
                    onDragCancel = { latestCancel() }
                )
            }
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                fontFamily = HelveticaFontFamily,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Black,
                color = v.textPrimary,
                maxLines = 1
            )
            Text(
                text = subtitle,
                fontFamily = HelveticaFontFamily,
                fontSize = 6.5.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
        }
    }
}
