package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.DeleteOutline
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
import com.example.project.AutomationTargetType
import com.example.project.MixerSlotConfig
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.KoalaMixerBorder
import com.example.ui.theme.KoalaPopupBg
import com.example.ui.theme.KoalaPopupHeaderBg
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroGlassSurface
import com.example.ui.theme.RetroLedGreen
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
    onDismiss: () -> Unit
) {
    val plugin = MixerPluginId.fromId(slot.pluginType)
    if (plugin == MixerPluginId.NONE) return

    var isExpanded by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            val isNarrow = maxWidth < 360.dp
            val isLargeScreen = maxWidth >= 600.dp

            val targetWidth = when {
                isExpanded && isLargeScreen -> (maxWidth * 0.88f).coerceAtMost(720.dp)
                isExpanded -> (maxWidth - 4.dp).coerceAtMost(560.dp)
                isLargeScreen -> 460.dp
                else -> (maxWidth - 12.dp).coerceIn(288.dp, 420.dp)
            }
            val maxPopupHeight = (maxHeight - 16.dp).coerceAtLeast(240.dp)

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = KoalaPopupBg,
                shadowElevation = 18.dp,
                modifier = Modifier
                    .width(targetWidth)
                    .sizeIn(maxHeight = maxPopupHeight)
                    .border(1.5.dp, KoalaMixerBorder, RoundedCornerShape(10.dp))
                    .testTag("mixer_plugin_popup")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Koala Window Title Bar: [LED Power] [PLUGIN TITLE] [SWAP] [EXPAND] [X]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(KoalaPopupHeaderBg)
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
                                        if (slot.bypassed) RetroTextDisabled
                                        else if (plugin == MixerPluginId.SIDECHAIN) KoalaCoral
                                        else RetroLedGreen
                                    )
                                    .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        ) {
                            Text(
                                text = plugin.shortName,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = if (slot.bypassed) RetroTextDisabled else Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) {
                                    "MAIN (MASTER) • SLOT ${slotIndex + 1}"
                                } else {
                                    "CH ${channelIndex + 1} • SLOT ${slotIndex + 1}"
                                },
                                fontFamily = HelveticaFontFamily,
                                fontSize = 8.sp,
                                color = plugin.accentColor,
                                maxLines = 1
                            )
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
                                tint = KoalaCyan,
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
                                tint = if (isExpanded) KoalaCoral else RetroTextSecondary,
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
                                tint = RetroTextPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Horizontal hairline divider
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(KoalaMixerBorder.copy(alpha = 0.5f))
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
                        if (plugin == MixerPluginId.SIDECHAIN) {
                            SidechainPopupBody(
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
                        } else {
                            GenericPluginPopupBody(
                                channelIndex = channelIndex,
                                slotIndex = slotIndex,
                                plugin = plugin,
                                slot = slot,
                                isNarrow = isNarrow,
                                onParamDrag = onParamDrag,
                                onParamCommit = onParamCommit
                            )
                        }

                        // Footer Actions Bar: [RESET] [REMOVE]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 72.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RetroGlassSurface)
                                    .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                                    .clickable { onResetParams() }
                                    .padding(horizontal = 12.dp)
                                    .testTag("popup_reset_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "RESET",
                                    fontFamily = HelveticaFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = RetroTextPrimary
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 84.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RetroRecordRed.copy(alpha = 0.16f))
                                    .border(1.dp, RetroRecordRed.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                                    .clickable { onRemovePlugin() }
                                    .padding(horizontal = 12.dp)
                                    .testTag("popup_remove_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remove Plugin",
                                        tint = RetroRecordRed,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "REMOVE",
                                        fontFamily = HelveticaFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        color = RetroRecordRed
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
private fun SidechainPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    pads: Map<Int, PadUiModel>,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    val plugin = MixerPluginId.SIDECHAIN
    val pSens = slot.params.getOrElse(0) { plugin.params[0].defaultNorm }
    val pDepth = slot.params.getOrElse(1) { plugin.params[1].defaultNorm }
    val pAtt = slot.params.getOrElse(2) { plugin.params[2].defaultNorm }
    val pRel = slot.params.getOrElse(3) { plugin.params[3].defaultNorm }
    val pMode = slot.params.getOrElse(4) { plugin.params[4].defaultNorm }
    val pSource = slot.params.getOrElse(5) { plugin.params[5].defaultNorm }

    var localMode by remember(channelIndex, slotIndex, pMode) { mutableFloatStateOf(pMode) }
    var localSourceCode by remember(channelIndex, slotIndex, pSource) {
        mutableIntStateOf(sidechainSourceCodeFromNorm(pSource))
    }
    var showSourceMenu by remember { mutableStateOf(false) }

    // Poll 5 meter channels [broad, low, lmid, hmid, high] at 30fps for live visualizer
    val grMeters = remember { FloatArray(5) }
    var meterTick by remember { mutableIntStateOf(0) }

    LaunchedEffect(channelIndex, slotIndex, isEngineRunning, slot.bypassed) {
        while (isActive) {
            if (isEngineRunning && !slot.bypassed && NativeEngine.isAvailable) {
                val polled = NativeEngine.getMixerSlotMeters(channelIndex, slotIndex)
                for (i in 0 until 5) {
                    grMeters[i] = polled.getOrElse(i) { 0f }
                }
            } else {
                for (i in 0 until 5) {
                    grMeters[i] = grMeters[i] * 0.78f
                }
            }
            meterTick++
            delay(33L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("popup_sidechain_body"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Mode Tabs: [DUCK] [MASK] [DUAL]
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val modes = listOf(
                Triple("DUCK", 0.0f, "popup_sc_mode_duck"),
                Triple("MASK", 0.5f, "popup_sc_mode_mask"),
                Triple("DUAL", 1.0f, "popup_sc_mode_dual")
            )
            modes.forEach { (label, normVal, tag) ->
                val isSelected = sidechainModeLabel(localMode) == label
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) KoalaCyan else RetroDarkBg)
                        .border(
                            1.dp,
                            if (isSelected) KoalaCyan else KoalaMixerBorder,
                            RoundedCornerShape(6.dp)
                        )
                        .clickable {
                            localMode = normVal
                            onParamDrag(4, normVal)
                            onParamCommit(4, normVal)
                        }
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (isSelected) Color.Black else RetroTextPrimary
                    )
                }
            }
        }

        var keyBankFilter by remember(localSourceCode) {
            mutableIntStateOf(if (localSourceCode in 11..74) ((localSourceCode - 11) / 16).coerceIn(0, 3) else 0)
        }

        // Key Input Source Selector ("Chilorex-style external sidechain key")
        Box(modifier = Modifier.fillMaxWidth()) {
            val padHint = if (localSourceCode in 11..74) {
                val p = pads[localSourceCode - 11]
                if (p != null && p.isLoaded) " • ${p.name}" else ""
            } else ""

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .sizeIn(minHeight = 48.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RetroDarkBg)
                    .border(
                        1.dp,
                        if (localSourceCode > 0) KoalaCoral else RetroBorder,
                        RoundedCornerShape(6.dp)
                    )
                    .clickable { showSourceMenu = true }
                    .padding(horizontal = 10.dp)
                    .testTag("popup_sc_source_btn"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "KEY IN: ${sidechainSourceLabel(localSourceCode)}$padHint",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (localSourceCode > 0) KoalaCyan else RetroTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Select Sidechain Key Source",
                    tint = KoalaCyan,
                    modifier = Modifier.size(20.dp)
                )
            }

            DropdownMenu(
                expanded = showSourceMenu,
                onDismissRequest = { showSourceMenu = false },
                containerColor = RetroPanelBg
            ) {
                // PlayStation Bank Quick Filter Row inside Source Menu (□ × ○ △)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (bank in 0 until 4) {
                        val isSel = keyBankFilter == bank
                        val accent = padBankColor(bank)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSel) accent.copy(alpha = 0.25f) else RetroDarkBg)
                                .border(1.dp, if (isSel) accent else RetroBorder, RoundedCornerShape(4.dp))
                                .clickable { keyBankFilter = bank },
                            contentAlignment = Alignment.Center
                        ) {
                            PlayStationGlyph(bank = bank, tint = accent, glyphSize = 13.dp)
                        }
                    }
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "OFF (NO SIDECHAIN KEY)",
                            fontFamily = HelveticaFontFamily,
                            fontSize = 11.sp,
                            color = RetroTextSecondary
                        )
                    },
                    onClick = {
                        showSourceMenu = false
                        localSourceCode = 0
                        val norm = sidechainSourceNormFromCode(0)
                        onParamDrag(5, norm)
                        onParamCommit(5, norm)
                    }
                )
                // Direct Pad Triggers for active PlayStation Bank (16 pads)
                val bankOffset = keyBankFilter * 16
                for (localIdx in 0 until 16) {
                    val pIdx = bankOffset + localIdx
                    val code = 11 + pIdx
                    val pModel = pads[pIdx]
                    val pTitle = if (pModel != null && pModel.isLoaded) pModel.name else "EMPTY"
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "${padSymbolLabel(pIdx)} • $pTitle",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = if (localSourceCode == code) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp,
                                color = if (localSourceCode == code) KoalaCyan else RetroTextPrimary
                            )
                        },
                        onClick = {
                            showSourceMenu = false
                            localSourceCode = code
                            val norm = sidechainSourceNormFromCode(code)
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                    )
                }
                // Mixer Channels (CH 1..10, skip self)
                for (c in 0 until NativeEngine.NUM_MIXER_CHANNELS) {
                    if (c == channelIndex) continue
                    val code = 1 + c
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "CHANNEL ${c + 1} BUS",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = if (localSourceCode == code) FontWeight.Bold else FontWeight.Normal,
                                fontSize = 11.sp,
                                color = if (localSourceCode == code) KoalaCoral else RetroTextPrimary
                            )
                        },
                        onClick = {
                            showSourceMenu = false
                            localSourceCode = code
                            val norm = sidechainSourceNormFromCode(code)
                            onParamDrag(5, norm)
                            onParamCommit(5, norm)
                        }
                    )
                }
            }
        }

        // Live 4-Band Spectral Frequency Masking & Gain Reduction Scope (Trackspacer/Chilorex look)
        val scopeHeight = if (isExpanded) 136.dp else 94.dp
        val broadGr = grMeters[0].coerceIn(0f, 1f)
        val bLow = grMeters[1].coerceIn(0f, 1f)
        val bLMid = grMeters[2].coerceIn(0f, 1f)
        val bHMid = grMeters[3].coerceIn(0f, 1f)
        val bHigh = grMeters[4].coerceIn(0f, 1f)
        @Suppress("UNUSED_VARIABLE")
        val tick = meterTick

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(scopeHeight)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0A0C12))
                .border(1.dp, KoalaMixerBorder.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
                .testTag("popup_sc_visualizer")
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val bands = floatArrayOf(bLow, bLMid, bHMid, bHigh)
                val colW = w / 4f

                // Horizontal gridlines (-6dB, -12dB, -18dB)
                for (g in 1..3) {
                    val gy = h * (g / 4f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Vertical band dividers
                for (b in 1 until 4) {
                    val bx = b * colW
                    drawLine(
                        color = Color.White.copy(alpha = 0.12f),
                        start = Offset(bx, 0f),
                        end = Offset(bx, h),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // Top-down Spectral Gain Reduction Curtains (Carving space!)
                val barColorTop = if (sidechainModeLabel(localMode) == "DUCK") KoalaCoral else KoalaCyan
                for (b in 0 until 4) {
                    val carveH = (bands[b] * h * 0.88f).coerceAtLeast(if (slot.bypassed) 0f else 2.dp.toPx())
                    val leftX = b * colW + 4.dp.toPx()
                    val bw = (colW - 8.dp.toPx()).coerceAtLeast(4f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                barColorTop.copy(alpha = 0.78f),
                                barColorTop.copy(alpha = 0.18f)
                            ),
                            startY = 0f,
                            endY = carveH
                        ),
                        topLeft = Offset(leftX, 0f),
                        size = Size(bw, carveH)
                    )
                    // Bright active cap line
                    drawLine(
                        color = if (slot.bypassed) RetroTextDisabled else barColorTop,
                        start = Offset(leftX, carveH),
                        end = Offset(leftX + bw, carveH),
                        strokeWidth = 2.dp.toPx()
                    )
                }

                // Continuous spectral ducking curve overlay
                val curvePath = Path()
                val pts = listOf(
                    Offset(0f, bands[0] * h * 0.85f),
                    Offset(colW * 0.5f, bands[0] * h * 0.85f),
                    Offset(colW * 1.5f, bands[1] * h * 0.85f),
                    Offset(colW * 2.5f, bands[2] * h * 0.85f),
                    Offset(colW * 3.5f, bands[3] * h * 0.85f),
                    Offset(w, bands[3] * h * 0.85f)
                )
                curvePath.moveTo(pts.first().x, pts.first().y)
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val cx = (prev.x + cur.x) * 0.5f
                    curvePath.cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
                }
                drawPath(
                    path = curvePath,
                    color = KoalaCoral.copy(alpha = if (slot.bypassed) 0.25f else 0.9f),
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Band Labels + Live dB Gain Reduction Readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("SUB <180", "LOW-M", "HI-M", "AIR >3.6k").forEach { bandName ->
                    Text(
                        text = bandName,
                        fontFamily = HelveticaFontFamily,
                        fontSize = 7.sp,
                        color = Color.White.copy(alpha = 0.55f)
                    )
                }
            }

            val grDb = -(broadGr * 24f)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "GR %.1fdB".format(grDb),
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = if (broadGr > 0.05f) KoalaCoral else RetroTextSecondary
                )
            }
        }

        // 4 Knobs: SENS, DEPTH, ATT, REL
        val knobSpecs = listOf(0 to pSens, 1 to pDepth, 2 to pAtt, 3 to pRel)
        if (isNarrow) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (rowIdx in 0..1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        for (colIdx in 0..1) {
                            val (pIdx, curVal) = knobSpecs[rowIdx * 2 + colIdx]
                            val spec = plugin.params[pIdx]
                            val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
                            ParamKnob(
                                paramId = -1,
                                label = spec.name,
                                valueRange = 0f..1f,
                                initial = curVal,
                                defaultValue = spec.defaultNorm,
                                displayFormatter = spec.formatter,
                                accentColor = if (pIdx == 1) KoalaCoral else KoalaCyan,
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
                                    colorHex = if (pIdx == 1) 0xFFE95678L else 0xFF26C6DAL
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
                knobSpecs.forEach { (pIdx, curVal) ->
                    val spec = plugin.params[pIdx]
                    val chTag = if (channelIndex == NativeEngine.MASTER_BUS_CHANNEL) "MAIN" else "CH${channelIndex + 1}"
                    ParamKnob(
                        paramId = -1,
                        label = spec.name,
                        valueRange = 0f..1f,
                        initial = curVal,
                        defaultValue = spec.defaultNorm,
                        displayFormatter = spec.formatter,
                        accentColor = if (pIdx == 1) KoalaCoral else KoalaCyan,
                        sizeDp = if (isExpanded) 52.dp else 46.dp,
                        automationSpec = AutomationTargetSpec(
                            label = "$chTag ${plugin.shortName} ${spec.name}",
                            targetType = AutomationTargetType.MIXER_SLOT_PARAM,
                            targetId = channelIndex,
                            targetSubId = slotIndex,
                            targetParamId = pIdx,
                            minValue = 0f,
                            maxValue = 1f,
                            currentValue = curVal,
                            colorHex = if (pIdx == 1) 0xFFE95678L else 0xFF26C6DAL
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
private fun GenericPluginPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    plugin: MixerPluginId,
    slot: MixerSlotConfig,
    isNarrow: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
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
                fontFamily = HelveticaFontFamily,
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
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 8.sp,
                    color = plugin.accentColor
                )
            }
        }

        if (isNarrow && plugin.params.size > 2) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                plugin.params.chunked(2).forEachIndexed { rowIdx, pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        pair.forEachIndexed { colIdx, spec ->
                            val pIdx = rowIdx * 2 + colIdx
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
                plugin.params.forEachIndexed { pIdx, spec ->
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
