package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PadBank
import com.example.model.PadState
import com.example.ui.components.WaveformViewer
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroGlassSurface
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroRecordRed
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary

@Composable
fun SampleScreen(
    pads: List<PadState>,
    selectedBank: PadBank,
    onSelectBank: (PadBank) -> Unit,
    selectedPadId: Int,
    onSelectPad: (Int) -> Unit,
    onTriggerPad: (Int, Float) -> Unit,
    onSetPadCrop: (Int, Float, Float) -> Unit,
    onToggleLoop: (Int) -> Unit,
    onToggleOneShot: (Int) -> Unit,
    onToggleReverse: (Int) -> Unit,
    onSetPitch: (Int, Float) -> Unit,
    onSetVolume: (Int, Float) -> Unit,
    onSetPan: (Int, Float) -> Unit,
    onSetBus: (Int, Int) -> Unit,
    onRecordMic: (Int) -> Unit,
    isRecording: Boolean,
    modifier: Modifier = Modifier
) {
    val selectedPad = pads.getOrNull(selectedPadId) ?: pads.first()
    val bankPads = pads.filter { it.bankIndex == selectedBank.index }
    val view = LocalView.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RetroDarkBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        // 1. Pad Metadata & Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(RetroPanelBg)
                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Bank Symbol Badge
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(selectedBank.baseColor.copy(alpha = 0.25f))
                        .border(1.dp, selectedBank.baseColor, RoundedCornerShape(4.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = selectedBank.symbol,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = selectedBank.baseColor
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column {
                    Text(
                        text = selectedPad.name,
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = RetroTextPrimary
                    )
                    Text(
                        text = "PAD #${selectedPad.id + 1} • BUS ${listOf("A", "B", "C", "D").getOrElse(selectedPad.busId) { "A" }}",
                        fontFamily = HelveticaFontFamily,
                        fontSize = 9.sp,
                        color = RetroTextSecondary
                    )
                }
            }

            // Quick Modifiers: 1-SHOT, LOOP, REV, MIC
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallToggleBadge(
                    label = "1-SHOT",
                    active = selectedPad.isOneShot,
                    activeColor = PastelPink,
                    testTag = "toggle_oneshot",
                    onClick = { onToggleOneShot(selectedPad.id) }
                )
                SmallToggleBadge(
                    label = "LOOP",
                    active = selectedPad.isLoop,
                    activeColor = PastelMint,
                    testTag = "toggle_loop",
                    onClick = { onToggleLoop(selectedPad.id) }
                )
                SmallToggleBadge(
                    label = "REV",
                    active = selectedPad.isReverse,
                    activeColor = PastelBlue,
                    testTag = "toggle_reverse",
                    onClick = { onToggleReverse(selectedPad.id) }
                )
                // Record Mic Sample Button
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (isRecording) RetroRecordRed.copy(alpha = 0.3f) else RetroDarkBg)
                        .border(1.dp, if (isRecording) RetroRecordRed else RetroBorder, RoundedCornerShape(3.dp))
                        .clickable { onRecordMic(selectedPad.id) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("record_sample_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Sample Mic",
                            tint = if (isRecording) RetroRecordRed else RetroTextSecondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (isRecording) "STOP" else "SAMPL",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (isRecording) RetroRecordRed else RetroTextSecondary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 2. Waveform Viewer with interactive crop handles
        WaveformViewer(
            waveformPoints = selectedPad.waveformPoints,
            cropStart = selectedPad.cropStart,
            cropEnd = selectedPad.cropEnd,
            onCropChange = { start, end -> onSetPadCrop(selectedPad.id, start, end) },
            activeColor = selectedBank.baseColor
        )

        Spacer(modifier = Modifier.height(4.dp))

        // 3. Mini Parameter Sliders Strip (Pitch, Volume, Bus Assignment)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(RetroGlassSurface)
                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Pitch slider (-12 to +12)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text(
                    text = "PITCH ${if (selectedPad.pitchSemi >= 0) "+" else ""}${selectedPad.pitchSemi.toInt()}",
                    fontFamily = HelveticaFontFamily,
                    fontSize = 9.sp,
                    color = RetroTextSecondary,
                    modifier = Modifier.width(58.dp)
                )
                Slider(
                    value = selectedPad.pitchSemi,
                    onValueChange = { onSetPitch(selectedPad.id, it) },
                    valueRange = -12f..12f,
                    steps = 23,
                    colors = SliderDefaults.colors(
                        thumbColor = PastelPink,
                        activeTrackColor = PastelPink,
                        inactiveTrackColor = RetroDarkBg
                    ),
                    modifier = Modifier
                        .height(28.dp)
                        .testTag("pitch_slider")
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Bus selector pills (A, B, C, D)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text("BUS:", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = RetroTextSecondary)
                listOf(
                    Triple(0, "□", PastelPink),
                    Triple(1, "○", PastelMint),
                    Triple(2, "✕", PastelBlue),
                    Triple(3, "Δ", PastelYellow)
                ).forEach { (busIdx, symbol, color) ->
                    val isAssigned = selectedPad.busId == busIdx
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (isAssigned) color.copy(alpha = 0.3f) else RetroDarkBg)
                            .border(1.dp, if (isAssigned) color else RetroBorder, RoundedCornerShape(3.dp))
                            .clickable { onSetBus(selectedPad.id, busIdx) }
                            .testTag("bus_assign_$busIdx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(symbol, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = if (isAssigned) color else RetroTextDisabled)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 4. Bank Selector Bar (Square [□], Circle [○], Cross [✕], Triangle [Δ])
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PadBank.values().forEach { bank ->
                val isSelected = selectedBank == bank
                val animColor by animateColorAsState(
                    targetValue = if (isSelected) bank.baseColor else RetroTextSecondary,
                    label = "bank_color"
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (isSelected) bank.baseColor.copy(alpha = 0.25f) else RetroPanelBg)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) bank.baseColor else RetroBorder,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .clickable { onSelectBank(bank) }
                        .testTag("bank_button_${bank.label}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = bank.symbol,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = animColor
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "BANK ${bank.label}",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = animColor
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 5. 16-Pad Matrix (4x4 Grid)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("pad_matrix")
        ) {
            items(bankPads, key = { it.id }) { pad ->
                val isSelected = pad.id == selectedPadId
                val isTriggered = pad.isPlaying

                val padColor = selectedBank.baseColor
                val surfaceBg = when {
                    isTriggered -> padColor.copy(alpha = 0.75f)
                    isSelected -> padColor.copy(alpha = 0.25f)
                    else -> RetroPanelBg
                }

                val borderColor = when {
                    isTriggered -> Color.White
                    isSelected -> padColor
                    else -> RetroBorder
                }

                Box(
                    modifier = Modifier
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(surfaceBg)
                        .border(
                            width = if (isSelected || isTriggered) 2.dp else 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .pointerInput(pad.id) {
                            detectTapGestures(
                                onPress = { offset ->
                                    // Touch position Y computes velocity (top = 1.0, bottom = 0.5)
                                    val height = size.height.toFloat()
                                    val velocity = (1.0f - (offset.y / height) * 0.5f).coerceIn(0.4f, 1.0f)
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onTriggerPad(pad.id, velocity)
                                }
                            )
                        }
                        .testTag("pad_${pad.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(4.dp)
                    ) {
                        // PlayStation Icon Badge
                        Text(
                            text = selectedBank.symbol,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = if (isTriggered) Color.White else padColor
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        // Pad Name / Slot
                        Text(
                            text = pad.name,
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (isTriggered) Color.White else RetroTextPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = "#${pad.localIndex + 1}",
                            fontFamily = HelveticaFontFamily,
                            fontSize = 8.sp,
                            color = if (isTriggered) Color.White else RetroTextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallToggleBadge(
    label: String,
    active: Boolean,
    activeColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (active) activeColor.copy(alpha = 0.2f) else RetroDarkBg)
            .border(1.dp, if (active) activeColor else RetroBorder, RoundedCornerShape(3.dp))
            .clickable { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = if (active) activeColor else RetroTextDisabled
        )
    }
}
