package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NativeEngine
import com.example.PadUiModel
import com.example.core.PerformanceScheduler
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow

/**
 * Adaptive Koala-style Floating Plugin Window Host.
 * Future plugins (including custom DSP / AI-generated modules) plug cleanly into this window host,
 * scaling smoothly from compact phones (320dp) up to tablets & landscape screens.
 */
@Composable
fun MixerPluginPopup(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    pads: Map<Int, PadUiModel>,
    isEngineRunning: Boolean,
    onToggleBypass: () -> Unit,
    onParamDrag: (paramIdx: Int, value: Float) -> Unit,
    onParamCommit: (paramIdx: Int, value: Float) -> Unit,
    onResetParams: () -> Unit,
    onOpenSwapPicker: () -> Unit,
    onRemovePlugin: () -> Unit,
    onDismiss: () -> Unit,
    onMoveSlot: ((Int) -> Unit)? = null,
    hasCopiedSlot: Boolean = false,
    onCopySlot: (() -> Unit)? = null,
    onPasteSlot: (() -> Unit)? = null
) {
    val plugin = MixerPluginId.fromId(slot.pluginType)
    if (plugin == MixerPluginId.NONE) return

    val v = LocalPadForgeVisuals.current
    var isExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.example.media.RegisterOverlayWindow()
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isNarrow = maxWidth < 360.dp
            val isLargeScreen = maxWidth >= 600.dp

            val targetWidth = when {
                isExpanded && isLargeScreen -> (maxWidth * 0.88f).coerceAtMost(760.dp)
                isExpanded -> (maxWidth - 4.dp).coerceAtMost(580.dp)
                plugin == MixerPluginId.PRO_EQ_4V && isLargeScreen -> 540.dp
                plugin == MixerPluginId.PRO_EQ_4V -> (maxWidth - 8.dp).coerceIn(308.dp, 460.dp)
                (plugin == MixerPluginId.OTT ||
                        plugin == MixerPluginId.EXCITER_X ||
                        plugin == MixerPluginId.SUPER_COMP ||
                        plugin == MixerPluginId.TRANSIENT_SHAPE ||
                        plugin == MixerPluginId.SIDECHAIN ||
                        plugin == MixerPluginId.VULF_COMP ||
                        plugin == MixerPluginId.GHZ_TAPE ||
                        plugin == MixerPluginId.GHZ_TUPE ||
                        plugin == MixerPluginId.PUNCHER ||
                        plugin == MixerPluginId.TRANSIENT_STEREO ||
                        plugin == MixerPluginId.KARBURATOR) && isLargeScreen -> 500.dp
                (plugin == MixerPluginId.OTT ||
                        plugin == MixerPluginId.EXCITER_X ||
                        plugin == MixerPluginId.SUPER_COMP ||
                        plugin == MixerPluginId.TRANSIENT_SHAPE ||
                        plugin == MixerPluginId.SIDECHAIN ||
                        plugin == MixerPluginId.VULF_COMP ||
                        plugin == MixerPluginId.GHZ_TAPE ||
                        plugin == MixerPluginId.GHZ_TUPE ||
                        plugin == MixerPluginId.PUNCHER ||
                        plugin == MixerPluginId.TRANSIENT_STEREO ||
                        plugin == MixerPluginId.KARBURATOR) -> (maxWidth - 8.dp).coerceIn(308.dp, 444.dp)
                isLargeScreen -> 460.dp
                else -> (maxWidth - 12.dp).coerceIn(288.dp, 420.dp)
            }
            val maxPopupHeight = (maxHeight - 16.dp).coerceAtLeast(240.dp)

            val recActiveNow by com.example.core.PerformanceScheduler.recordingActive.collectAsState()
            val reduceShadows = com.example.ui.graphics.LocalGraphicsSettings.current.reduceShadowsAndGlows || recActiveNow
            Surface(
                shape = RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(8.dp)),
                color = v.bgPopup,
                shadowElevation = if (reduceShadows) 0.dp else 4.dp,
                modifier = Modifier
                    .width(targetWidth)
                    .sizeIn(maxHeight = maxPopupHeight)
                    .border(1.5.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(8.dp)))
                    .testTag("mixer_plugin_popup")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Window Title Bar: [LED Power] [PLUGIN TITLE] [SWAP] [EXPAND] [X]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(v.bgPanelDeep)
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Bypass / Power LED button (>= 48dp touch target)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onToggleBypass() }
                                .testTag("popup_bypass_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            slot.bypassed -> v.textSecondary.copy(alpha = 0.4f)
                                            plugin == MixerPluginId.SIDECHAIN -> v.accentSecondary
                                            plugin == MixerPluginId.FREE_CLIP ||
                                                plugin == MixerPluginId.PRO_EQ_4V ||
                                                plugin == MixerPluginId.OTT ||
                                                plugin == MixerPluginId.EXCITER_X ||
                                                plugin == MixerPluginId.SUPER_COMP ||
                                                plugin == MixerPluginId.TRANSIENT_SHAPE ||
                                                plugin == MixerPluginId.VULF_COMP ||
                                                plugin == MixerPluginId.GHZ_TAPE ||
                                                plugin == MixerPluginId.GHZ_TUPE ||
                                                plugin == MixerPluginId.PUNCHER ||
                                                plugin == MixerPluginId.TRANSIENT_STEREO ||
                                                plugin == MixerPluginId.KARBURATOR -> plugin.accentColor
                                            else -> v.statusPositive
                                        }
                                    )
                                    .border(1.5.dp, v.textPrimary.copy(alpha = 0.7f), CircleShape)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = plugin.shortName,
                                fontFamily = v.titleFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (slot.bypassed) v.textSecondary.copy(alpha = 0.45f) else v.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) {
                                    "MAIN (MASTER) • SLOT ${slotIndex + 1}"
                                } else {
                                    "CH ${channelIndex + 1} • SLOT ${slotIndex + 1}"
                                },
                                fontFamily = v.bodyFont,
                                fontSize = 8.sp,
                                color = plugin.accentColor,
                                maxLines = 1
                            )
                        }

                        if (onMoveSlot != null) {
                            IconButton(
                                onClick = { onMoveSlot(-1) },
                                enabled = slotIndex > 0,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("popup_move_up_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = "Move Slot Up",
                                    tint = if (slotIndex > 0) v.textPrimary else v.textSecondary.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onMoveSlot(1) },
                                enabled = slotIndex < NativeEngine.NUM_MIXER_SLOTS - 1,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("popup_move_down_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Move Slot Down",
                                    tint = if (slotIndex < NativeEngine.NUM_MIXER_SLOTS - 1) v.textPrimary else v.textSecondary.copy(alpha = 0.35f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Swap plugin button (48dp)
                        IconButton(
                            onClick = onOpenSwapPicker,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("popup_swap_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Swap Plugin",
                                tint = v.accentPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Expand / Compact window size toggle (48dp)
                        IconButton(
                            onClick = { isExpanded = !isExpanded },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("popup_expand_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = if (isExpanded) "Compact Window" else "Expand Window",
                                tint = if (isExpanded) v.accentSecondary else v.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Close X button (48dp)
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("popup_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Window",
                                tint = v.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Horizontal hairline divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(v.borderColor.copy(alpha = 0.6f))
                    )

                    // Scrollable Content Area (adapts to compact height screens without clipping)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when (plugin) {
                            MixerPluginId.SIDECHAIN -> SidechainProPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                pads = pads,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.FREE_CLIP -> FreeClipPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.PRO_EQ_4V -> ProEq4vPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.OTT -> OttPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.VULF_COMP -> VulfCompPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.GHZ_TAPE -> GhzTapePopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.GHZ_TUPE -> GhzTupePopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.PUNCHER -> PuncherPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.TRANSIENT_STEREO -> TransientStereoPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.KARBURATOR -> KarburatorPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.EXCITER_X -> ExciterXPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.SUPER_COMP -> SuperCompPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            MixerPluginId.TRANSIENT_SHAPE -> TransientShapePopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                isExpanded = isExpanded,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                            else -> GenericPluginPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                plugin = plugin,
                                slot = slot,
                                isEngineRunning = isEngineRunning,
                                isNarrow = isNarrow,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                        }

                        // Footer Actions Bar: [RESET] [COPY] [PASTE] [REMOVE]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 58.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(v.bgPanelElevated)
                                    .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                                    .clickable { onResetParams() }
                                    .padding(horizontal = 8.dp)
                                    .testTag("popup_reset_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "RESET",
                                    fontFamily = v.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = v.textPrimary
                                )
                            }

                            if (onCopySlot != null) {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(v.bgPanelElevated)
                                        .border(1.dp, v.accentPrimary.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                        .clickable { onCopySlot() }
                                        .padding(horizontal = 8.dp)
                                        .testTag("popup_copy_slot_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copy Plugin",
                                            tint = v.accentPrimary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "COPY",
                                            fontFamily = v.bodyFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = v.accentPrimary
                                        )
                                    }
                                }
                            }

                            if (onPasteSlot != null) {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 54.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (hasCopiedSlot) v.accentPrimary.copy(alpha = 0.2f) else v.bgPanelElevated)
                                        .border(
                                            1.dp,
                                            if (hasCopiedSlot) v.accentPrimary else v.borderColor,
                                            RoundedCornerShape(6.dp)
                                        )
                                        .clickable(enabled = hasCopiedSlot) { onPasteSlot() }
                                        .padding(horizontal = 8.dp)
                                        .testTag("popup_paste_slot_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ContentPaste,
                                            contentDescription = "Paste Plugin",
                                            tint = if (hasCopiedSlot) v.textPrimary else v.textSecondary.copy(alpha = 0.4f),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text(
                                            text = "PASTE",
                                            fontFamily = v.bodyFont,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            color = if (hasCopiedSlot) v.textPrimary else v.textSecondary.copy(alpha = 0.4f)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 84.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(v.accentRecord.copy(alpha = 0.16f))
                                    .border(1.dp, v.accentRecord.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                    .clickable { onRemovePlugin() }
                                    .padding(horizontal = 12.dp)
                                    .testTag("popup_remove_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove Plugin",
                                        tint = v.accentRecord,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "REMOVE",
                                        fontFamily = v.bodyFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = v.accentRecord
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
private fun FreeClipPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val plugin = MixerPluginId.FREE_CLIP
    val accent = plugin.accentColor
    val pGain = slot.params.getOrElse(0) { plugin.params[0].defaultNorm }
    val pCeil = slot.params.getOrElse(1) { plugin.params[1].defaultNorm }
    val pCurve = slot.params.getOrElse(2) { plugin.params[2].defaultNorm }
    val pDpc = slot.params.getOrElse(3) { plugin.params[3].defaultNorm }
    val pErosion = slot.params.getOrElse(4) { plugin.params[4].defaultNorm }
    val pMix = slot.params.getOrElse(5) { plugin.params[5].defaultNorm }

    var localCurveIdx by remember(channelIndex, slotIndex, pCurve) {
        mutableIntStateOf(freeClipTypeIndex(pCurve))
    }

    val historySize = 48
    val preHistory = remember { FloatArray(historySize) }
    val postHistory = remember { FloatArray(historySize) }
    val grHistory = remember { FloatArray(historySize) }
    var writeHead by remember { mutableIntStateOf(0) }
    var meterTick by remember { mutableIntStateOf(0) }
    var peakIn by remember { mutableFloatStateOf(0f) }
    var peakOut by remember { mutableFloatStateOf(0f) }
    var peakGr by remember { mutableFloatStateOf(0f) }
    var peakDpc by remember { mutableFloatStateOf(0f) }
    var peakErosion by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            var inM = 0f
            var outM = 0f
            var grM = 0f
            var dpcM = 0f
            var eroM = 0f
            if (isEngineRunning && !slot.bypassed && NativeEngine.isAvailable) {
                val polled = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
                inM = polled.getOrElse(0) { 0f }.coerceIn(0f, 1.5f)
                outM = polled.getOrElse(1) { 0f }.coerceIn(0f, 1.5f)
                grM = polled.getOrElse(2) { 0f }.coerceIn(0f, 1f)
                dpcM = polled.getOrElse(3) { 0f }.coerceIn(0f, 1f)
                eroM = polled.getOrElse(4) { 0f }.coerceIn(0f, 1f)
            } else {
                inM = peakIn * 0.78f
                outM = peakOut * 0.78f
                grM = peakGr * 0.75f
                dpcM = peakDpc * 0.75f
                eroM = peakErosion * 0.75f
            }
            peakIn = inM
            peakOut = outM
            peakGr = grM
            peakDpc = dpcM
            peakErosion = eroM
            preHistory[writeHead] = inM
            postHistory[writeHead] = outM
            grHistory[writeHead] = grM
            writeHead = (writeHead + 1) % historySize
            meterTick++
            delay(PerformanceScheduler.telemetryIntervalMs(isPlaying = isEngineRunning && !slot.bypassed))
        }
    }

    val ceilDb = -18f + pCeil * 18f
    val ceilLin = 10f.pow(ceilDb * 0.05f).coerceIn(0.05f, 1f)
    val inGainDb = -12f + pGain * 36f
    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_free_clip_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 6-Mode Distortion / Clip Curve Selector (2 rows of 3 for guaranteed >= 48dp touch targets)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for (rowIdx in 0..1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (colIdx in 0..2) {
                        val idx = rowIdx * 3 + colIdx
                        val label = FREE_CLIP_CURVE_LABELS[idx]
                        val selected = localCurveIdx == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (selected) accent else v.bgPrimary)
                                .border(
                                    1.dp,
                                    if (selected) accent else v.borderColor,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable {
                                    localCurveIdx = idx
                                    val norm = idx / 5f
                                    onParamDrag(2, norm)
                                    onParamCommit(2, norm)
                                }
                                .testTag("popup_fc_curve_${label.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = v.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (selected) Color.Black else v.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Dual Live Visualizer: I/O Transfer Curve + Rolling Input-vs-Clipped Scope
        val vizHeight = if (isExpanded) 144.dp else 108.dp
        @Suppress("UNUSED_VARIABLE")
        val tick = meterTick
        val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) }

        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FreeClipTransferCurveCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(vizHeight),
                    clipType = localCurveIdx,
                    ceilLin = ceilLin,
                    liveInPeak = peakIn,
                    accent = accent,
                    bypassed = slot.bypassed,
                    dashEffect = dashEffect
                )
                FreeClipScopeCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(vizHeight),
                    preHistory = preHistory,
                    postHistory = postHistory,
                    grHistory = grHistory,
                    writeHead = writeHead,
                    ceilLin = ceilLin,
                    peakGr = peakGr,
                    accent = accent,
                    bypassed = slot.bypassed,
                    dashEffect = dashEffect
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FreeClipTransferCurveCard(
                    modifier = Modifier
                        .weight(0.44f)
                        .height(vizHeight),
                    clipType = localCurveIdx,
                    ceilLin = ceilLin,
                    liveInPeak = peakIn,
                    accent = accent,
                    bypassed = slot.bypassed,
                    dashEffect = dashEffect
                )
                FreeClipScopeCard(
                    modifier = Modifier
                        .weight(0.56f)
                        .height(vizHeight),
                    preHistory = preHistory,
                    postHistory = postHistory,
                    grHistory = grHistory,
                    writeHead = writeHead,
                    ceilLin = ceilLin,
                    peakGr = peakGr,
                    accent = accent,
                    bypassed = slot.bypassed,
                    dashEffect = dashEffect
                )
            }
        }

        // Live Activity Meters: GR, DPC (HF Transient), EROSION (Grit)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0A0C12))
                .border(1.dp, v.borderColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val grDb = if (peakGr > 0.004f && !slot.bypassed) {
                (20f * log10((1f - peakGr.coerceAtMost(0.95f)).coerceAtLeast(0.05f)))
            } else 0f
            FreeClipMeterBar(
                modifier = Modifier.weight(1f),
                label = "GR",
                valueText = "%.1fdB".format(grDb),
                fraction = if (slot.bypassed) 0f else peakGr.coerceIn(0f, 1f),
                color = v.accentSecondary
            )
            FreeClipMeterBar(
                modifier = Modifier.weight(1f),
                label = "DPC",
                valueText = "%.0f%%".format(peakDpc * 100f),
                fraction = if (slot.bypassed) 0f else peakDpc.coerceIn(0f, 1f),
                color = v.accentPrimary
            )
            FreeClipMeterBar(
                modifier = Modifier.weight(1f),
                label = "EROSION",
                valueText = "%.0f%%".format(peakErosion * 100f),
                fraction = if (slot.bypassed) 0f else peakErosion.coerceIn(0f, 1f),
                color = accent
            )
        }

        // Gain & Ceiling Quick Status Line
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "DRIVE %+.1fdB • CEIL %.1fdB".format(inGainDb, ceilDb),
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = v.textSecondary
            )
            Text(
                text = FREE_CLIP_CURVE_LABELS[localCurveIdx],
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 8.sp,
                color = accent
            )
        }

        // 5 Controls: GAIN(0), CEIL(1), DPC(3), EROSION(4), MIX(5)
        val knobSpecs = listOf(
            Triple(0, pGain, accent),
            Triple(1, pCeil, v.accentSecondary),
            Triple(3, pDpc, v.accentPrimary),
            Triple(4, pErosion, Color(0xFFFFC145)),
            Triple(5, pMix, v.textPrimary)
        )
        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    knobSpecs.take(3).forEach { (pIdx, curVal, knobColor) ->
                        val spec = plugin.params[pIdx]
                        ParamKnob(
                            paramId = -1,
                            label = spec.name,
                            valueRange = 0f..1f,
                            initial = curVal,
                            defaultValue = spec.defaultNorm,
                            displayFormatter = spec.formatter,
                            accentColor = knobColor,
                            sizeDp = 42.dp,
                            automationSpec = AutomationTargetSpec(
                                label = "$chTag ${plugin.shortName} ${spec.name}",
                                targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                targetId = channelIndex,
                                targetSubId = slotIndex,
                                targetParamId = pIdx,
                                minValue = 0f,
                                maxValue = 1f,
                                currentValue = curVal,
                                colorHex = 0xFFFF7A3DL
                            ),
                            onCustomChange = { v -> onParamDrag(pIdx, v) },
                            onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    knobSpecs.drop(3).forEach { (pIdx, curVal, knobColor) ->
                        val spec = plugin.params[pIdx]
                        ParamKnob(
                            paramId = -1,
                            label = spec.name,
                            valueRange = 0f..1f,
                            initial = curVal,
                            defaultValue = spec.defaultNorm,
                            displayFormatter = spec.formatter,
                            accentColor = knobColor,
                            sizeDp = 42.dp,
                            automationSpec = AutomationTargetSpec(
                                label = "$chTag ${plugin.shortName} ${spec.name}",
                                targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                targetId = channelIndex,
                                targetSubId = slotIndex,
                                targetParamId = pIdx,
                                minValue = 0f,
                                maxValue = 1f,
                                currentValue = curVal,
                                colorHex = 0xFFFF7A3DL
                            ),
                            onCustomChange = { v -> onParamDrag(pIdx, v) },
                            onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                knobSpecs.forEach { (pIdx, curVal, knobColor) ->
                    val spec = plugin.params[pIdx]
                    ParamKnob(
                        paramId = -1,
                        label = spec.name,
                        valueRange = 0f..1f,
                        initial = curVal,
                        defaultValue = spec.defaultNorm,
                        displayFormatter = spec.formatter,
                        accentColor = knobColor,
                        sizeDp = if (isExpanded) 50.dp else 44.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag ${plugin.shortName} ${spec.name}",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = pIdx,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = curVal,
                            colorHex = 0xFFFF7A3DL
                        ),
                        onCustomChange = { v -> onParamDrag(pIdx, v) },
                        onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FreeClipTransferCurveCard(
    modifier: Modifier,
    clipType: Int,
    ceilLin: Float,
    liveInPeak: Float,
    accent: Color,
    bypassed: Boolean,
    dashEffect: PathEffect
) {
    val v = LocalPadForgeVisuals.current
    val strokePath = remember { Path() }
    val fillPath = remember { Path() }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0A0C12))
            .border(1.dp, v.borderColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .testTag("popup_fc_transfer_curve")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val pad = 8.dp.toPx()
            val w = (size.width - pad * 2f).coerceAtLeast(1f)
            val h = (size.height - pad * 2f).coerceAtLeast(1f)
            val left = pad
            val bottom = size.height - pad

            // Subtle grid
            for (g in 1..3) {
                val frac = g / 4f
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(left, bottom - h * frac),
                    end = Offset(left + w, bottom - h * frac),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.06f),
                    start = Offset(left + w * frac, pad),
                    end = Offset(left + w * frac, bottom),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // Unity diagonal reference (input = output up to 1.5x view range)
            val maxAxis = 1.5f
            val unityTopY = bottom - h * (1.0f / maxAxis)
            val unityEndX = left + w * (1.0f / maxAxis)
            drawLine(
                color = Color.White.copy(alpha = 0.18f),
                start = Offset(left, bottom),
                end = Offset(unityEndX, unityTopY),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )

            // Ceiling dashed line
            val ceilNormY = (ceilLin / maxAxis).coerceIn(0f, 1f)
            val ceilY = bottom - h * ceilNormY
            drawLine(
                color = v.accentSecondary.copy(alpha = 0.65f),
                start = Offset(left, ceilY),
                end = Offset(left + w, ceilY),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = dashEffect
            )

            // Positive-half transfer curve (mirrors C++ shapeFn(x * invCeil) * ceilLin)
            strokePath.reset()
            fillPath.reset()
            val steps = 48
            val invCeil = 1f / ceilLin.coerceAtLeast(0.05f)
            for (i in 0..steps) {
                val frac = i / steps.toFloat()
                val xIn = frac * maxAxis
                val yOut = (freeClipShapeSample(xIn * invCeil, clipType) * ceilLin).coerceIn(0f, maxAxis)
                val px = left + frac * w
                val py = bottom - (yOut / maxAxis) * h
                if (i == 0) {
                    strokePath.moveTo(px, py)
                    fillPath.moveTo(px, bottom)
                    fillPath.lineTo(px, py)
                } else {
                    strokePath.lineTo(px, py)
                    fillPath.lineTo(px, py)
                }
            }
            fillPath.lineTo(left + w, bottom)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        (if (bypassed) v.textSecondary.copy(alpha = 0.55f) else accent).copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    startY = pad,
                    endY = bottom
                )
            )
            drawPath(
                path = strokePath,
                color = if (bypassed) v.textSecondary.copy(alpha = 0.55f) else accent,
                style = Stroke(width = 2.dp.toPx())
            )

            // Bouncing live peak dot along transfer curve
            if (!bypassed && liveInPeak > 0.01f) {
                val dotIn = liveInPeak.coerceIn(0f, maxAxis)
                val dotOut = abs(freeClipShapeSample(dotIn * invCeil, clipType) * ceilLin).coerceIn(0f, maxAxis)
                val dx = left + (dotIn / maxAxis) * w
                val dy = bottom - (dotOut / maxAxis) * h
                drawCircle(
                    color = accent.copy(alpha = 0.32f),
                    radius = 7.dp.toPx(),
                    center = Offset(dx, dy)
                )
                drawCircle(
                    color = if (dotIn > ceilLin * 0.96f) v.accentSecondary else Color.White,
                    radius = 3.2.dp.toPx(),
                    center = Offset(dx, dy)
                )
            }
        }
        Text(
            text = "I/O CURVE",
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 7.sp,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 4.dp)
        )
    }
}

@Composable
private fun FreeClipScopeCard(
    modifier: Modifier,
    preHistory: FloatArray,
    postHistory: FloatArray,
    grHistory: FloatArray,
    writeHead: Int,
    ceilLin: Float,
    peakGr: Float,
    accent: Color,
    bypassed: Boolean,
    dashEffect: PathEffect
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0A0C12))
            .border(1.dp, v.borderColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .testTag("popup_fc_scope")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val midY = h * 0.5f
            val halfH = h * 0.44f
            val n = preHistory.size
            val maxAxis = 1.35f

            // Center line
            drawLine(
                color = Color.White.copy(alpha = 0.1f),
                start = Offset(0f, midY),
                end = Offset(w, midY),
                strokeWidth = 1.dp.toPx()
            )

            // Symmetric +/- ceiling guides
            val ceilOffset = (ceilLin / maxAxis).coerceIn(0f, 1f) * halfH
            drawLine(
                color = v.accentSecondary.copy(alpha = 0.5f),
                start = Offset(0f, midY - ceilOffset),
                end = Offset(w, midY - ceilOffset),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )
            drawLine(
                color = v.accentSecondary.copy(alpha = 0.5f),
                start = Offset(0f, midY + ceilOffset),
                end = Offset(w, midY + ceilOffset),
                strokeWidth = 1.dp.toPx(),
                pathEffect = dashEffect
            )

            val stepX = if (n > 1) w / (n - 1).toFloat() else w
            for (i in 0 until n) {
                val idx = (writeHead + i) % n
                val pre = preHistory[idx].coerceIn(0f, maxAxis)
                val post = postHistory[idx].coerceIn(0f, maxAxis)
                val gr = grHistory[idx].coerceIn(0f, 1f)
                val x = i * stepX
                val preH = (pre / maxAxis) * halfH
                val postH = (post / maxAxis) * halfH

                // Silver pre-clip ghost bar
                if (preH > 1f) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.28f),
                        start = Offset(x, midY - preH),
                        end = Offset(x, midY + preH),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Bright red shaved peak highlight above post-clip envelope
                if (!bypassed && gr > 0.02f && preH > postH) {
                    drawLine(
                        color = v.accentRecord.copy(alpha = 0.92f),
                        start = Offset(x, midY - preH),
                        end = Offset(x, midY - postH),
                        strokeWidth = 2.4.dp.toPx()
                    )
                    drawLine(
                        color = v.accentRecord.copy(alpha = 0.92f),
                        start = Offset(x, midY + postH),
                        end = Offset(x, midY + preH),
                        strokeWidth = 2.4.dp.toPx()
                    )
                }

                // Warm orange post-clip wave
                if (postH > 1f) {
                    drawLine(
                        color = if (bypassed) v.textSecondary.copy(alpha = 0.55f) else accent,
                        start = Offset(x, midY - postH),
                        end = Offset(x, midY + postH),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }
        Text(
            text = "CLIP SCOPE",
            fontFamily = v.bodyFont,
            fontWeight = FontWeight.Bold,
            fontSize = 7.sp,
            color = Color.White.copy(alpha = 0.5f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 6.dp, top = 4.dp)
        )
        val grDb = if (peakGr > 0.004f && !bypassed) {
            (20f * log10((1f - peakGr.coerceAtMost(0.95f)).coerceAtLeast(0.05f)))
        } else 0f
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = "GR %.1fdB".format(grDb),
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 7.sp,
                color = if (peakGr > 0.04f && !bypassed) v.accentSecondary else v.textSecondary
            )
        }
    }
}

@Composable
private fun FreeClipMeterBar(
    modifier: Modifier,
    label: String,
    valueText: String,
    fraction: Float,
    color: Color
) {
    val v = LocalPadForgeVisuals.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 7.sp,
                color = Color.White.copy(alpha = 0.65f)
            )
            Text(
                text = valueText,
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 7.sp,
                color = if (fraction > 0.03f) color else v.textSecondary
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.08f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun GenericPluginPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    plugin: MixerPluginId,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val visibleParams = remember(plugin) {
        plugin.params.mapIndexedNotNull { idx, spec ->
            when {
                plugin == MixerPluginId.SATURATOR && idx == 4 -> null
                (plugin == MixerPluginId.DELAY || plugin == MixerPluginId.REVERB) && (idx == 4 || idx == 5) -> null
                else -> idx to spec
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_generic_body"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = plugin.title.uppercase(),
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = plugin.accentColor
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(plugin.accentColor.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = plugin.category,
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = plugin.accentColor
                )
            }
        }

        // Independent Stereo / Mid / Side processing routing
        PluginMsRoutingBar(
            slot = slot,
            accentColor = plugin.accentColor,
            onSelectMode = { norm -> onParamCommit(MIXER_SLOT_MS_PARAM_INDEX, norm) }
        )

        // Dedicated real-time visualizers
        when (plugin) {
            MixerPluginId.REVERB -> ReverbVisualizerCard(
                channelIndex = channelIndex,
                slotIndex = slotIndex,
                slot = slot,
                isEngineRunning = isEngineRunning
            )
            MixerPluginId.LIMITER -> LimiterVisualizerCard(
                channelIndex = channelIndex,
                slotIndex = slotIndex,
                slot = slot,
                isEngineRunning = isEngineRunning
            )
            MixerPluginId.CHORUS -> ChorusVisualizerCard(
                channelIndex = channelIndex,
                slotIndex = slotIndex,
                slot = slot,
                isEngineRunning = isEngineRunning
            )
            MixerPluginId.AUTOPAN -> AutoPanVisualizerCard(
                channelIndex = channelIndex,
                slotIndex = slotIndex,
                slot = slot,
                isEngineRunning = isEngineRunning
            )
            MixerPluginId.SATURATOR -> SaturatorVisualizerCard(
                channelIndex = channelIndex,
                slotIndex = slotIndex,
                slot = slot,
                isEngineRunning = isEngineRunning,
                onSelectMode = { modeNorm -> onParamCommit(4, modeNorm) }
            )
            else -> Unit
        }

        // Project BPM Sync Bar for DELAY (time) and REVERB (pre-delay / tail scaling)
        if (plugin == MixerPluginId.DELAY || plugin == MixerPluginId.REVERB) {
            val isSync = slot.params.getOrElse(4) { 0f } >= 0.5f
            val divNorm = slot.params.getOrElse(5) { if (plugin == MixerPluginId.DELAY) 7f / 13f else 10f / 13f }
            val divIdx = bpmSyncDivIndex(divNorm)
            val projectBpm = remember(isSync, divIdx) { NativeEngine.getBpm() }
            val syncMs = bpmSyncDivMs(divIdx, projectBpm)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(v.bgPanelDeep)
                    .border(1.dp, if (isSync) plugin.accentColor.copy(alpha = 0.65f) else v.borderColor, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSync) plugin.accentColor.copy(alpha = 0.24f) else v.bgPanelElevated)
                                .border(1.dp, if (isSync) plugin.accentColor else v.borderColor, RoundedCornerShape(6.dp))
                                .clickable {
                                    val next = if (isSync) 0f else 1f
                                    onParamDrag(4, next)
                                    onParamCommit(4, next)
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("popup_bpm_sync_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isSync) "BPM SYNC" else "FREE MS",
                                fontFamily = v.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (isSync) plugin.accentColor else v.textSecondary
                            )
                        }
                        Text(
                            text = if (plugin == MixerPluginId.REVERB) "PRE-DELAY / TAIL" else "DELAY TIME",
                            fontFamily = v.bodyFont,
                            fontSize = 8.sp,
                            color = v.textSecondary
                        )
                    }
                    Text(
                        text = if (isSync) "${BPM_SYNC_DIV_LABELS[divIdx]}  %.0fms @ %.0f".format(syncMs, projectBpm)
                        else "%.0f BPM".format(projectBpm),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (isSync) plugin.accentColor else v.textSecondary
                    )
                }

                if (isSync) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        BPM_SYNC_DIV_LABELS.forEachIndexed { idx, lbl ->
                            val selected = idx == divIdx
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) plugin.accentColor.copy(alpha = 0.28f) else v.bgPanelElevated)
                                    .border(1.dp, if (selected) plugin.accentColor else v.borderColor, RoundedCornerShape(6.dp))
                                    .clickable {
                                        val norm = idx / 13f
                                        onParamDrag(5, norm)
                                        onParamCommit(5, norm)
                                    }
                                    .padding(horizontal = 10.dp)
                                    .testTag("popup_bpm_div_${lbl.replace("/", "_")}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = lbl,
                                    fontFamily = v.bodyFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 9.sp,
                                    color = if (selected) plugin.accentColor else v.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isNarrow && visibleParams.size > 2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleParams.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        pair.forEach { (pIdx, spec) ->
                            val curVal = slot.params.getOrElse(pIdx) { spec.defaultNorm }
                            val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
                            ParamKnob(
                                paramId = -1,
                                label = spec.name,
                                valueRange = 0f..1f,
                                initial = curVal,
                                defaultValue = spec.defaultNorm,
                                displayFormatter = spec.formatter,
                                accentColor = plugin.accentColor,
                                sizeDp = 42.dp,
                                automationSpec = AutomationTargetSpec(
                                    label = "$chTag ${plugin.shortName} ${spec.name}",
                                    targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                                    targetId = channelIndex,
                                    targetSubId = slotIndex,
                                    targetParamId = pIdx,
                                    minValue = 0f,
                                    maxValue = 1f,
                                    currentValue = curVal,
                                    colorHex = 0xFF26C6DAL
                                ),
                                onCustomChange = { v -> onParamDrag(pIdx, v) },
                                onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                visibleParams.forEach { (pIdx, spec) ->
                    val curVal = slot.params.getOrElse(pIdx) { spec.defaultNorm }
                    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
                    ParamKnob(
                        paramId = -1,
                        label = spec.name,
                        valueRange = 0f..1f,
                        initial = curVal,
                        defaultValue = spec.defaultNorm,
                        displayFormatter = spec.formatter,
                        accentColor = plugin.accentColor,
                        sizeDp = 48.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag ${plugin.shortName} ${spec.name}",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = pIdx,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = curVal,
                            colorHex = 0xFF26C6DAL
                        ),
                        onCustomChange = { v -> onParamDrag(pIdx, v) },
                        onValueChangeFinished = { v -> onParamCommit(pIdx, v) }
                    )
                }
            }
        }
    }
}
