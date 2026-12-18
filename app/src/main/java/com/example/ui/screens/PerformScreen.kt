package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.model.PerformPreset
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

data class PerformFxDef(
    val id: Int,
    val name: String,
    val color: Color,
    val description: String
)

@Composable
fun PerformScreen(
    currentPreset: PerformPreset,
    onSelectPreset: (PerformPreset) -> Unit,
    fxCrush: Float,
    fxFilter: Float,
    fxDelay: Float,
    fxReverb: Float,
    fxStutter: Float,
    onSetFxParam: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current
    val latchedEffects = remember { mutableStateMapOf<Int, Boolean>() }

    // Vanilla Bank FX: Core performance manipulation
    val vanillaEffects = listOf(
        PerformFxDef(0, "CRUSH", PastelPink, "8-Bit Sample & Hold Quantizer"),
        PerformFxDef(1, "FILTER", PastelMint, "Resonant Low-Pass Sweep"),
        PerformFxDef(2, "TEMPO DELAY", PastelBlue, "Stereo Dub Tape Echo"),
        PerformFxDef(3, "REVERB", PastelYellow, "Diffused Space Simulator"),
        PerformFxDef(4, "STUTTER", RetroPlayGreen, "Granular Buffer Repeater"),
        PerformFxDef(5, "PITCH WARP", Color(0xFFFF9E79), "Live Pitch Glitch"),
        PerformFxDef(6, "GATE", Color(0xFFD2A8FF), "Rhythmic Amplitude Chopper"),
        PerformFxDef(7, "DIRTY COMP", RetroRecordRed, "Crushed Drive Limiter")
    )

    // Strawberry Bank FX: Experimental textures
    val strawberryEffects = listOf(
        PerformFxDef(0, "TALKBOX", PastelPink, "Formant Vowel Resonator"),
        PerformFxDef(1, "VIBROFLANGE", PastelMint, "Analog Stereo Modulator"),
        PerformFxDef(2, "COMB FILTER", PastelBlue, "Acoustic Resonator"),
        PerformFxDef(3, "REVERSE GRAIN", PastelYellow, "Reverse Time Texture"),
        PerformFxDef(4, "CUTTER", RetroPlayGreen, "1/16th Beat Slicer"),
        PerformFxDef(5, "RING MOD", Color(0xFFFF9E79), "Sideband Frequency Clanger"),
        PerformFxDef(6, "DUB SIREN", Color(0xFFD2A8FF), "Self-Oscillating Echo"),
        PerformFxDef(7, "TAPE STOP", RetroRecordRed, "Vinyl Deceleration")
    )

    val activeEffects = if (currentPreset == PerformPreset.VANILLA) vanillaEffects else strawberryEffects

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RetroDarkBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        // 1. Preset Selector: VANILLA vs STRAWBERRY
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
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (currentPreset == PerformPreset.VANILLA) PastelYellow.copy(alpha = 0.25f) else RetroDarkBg)
                        .border(1.dp, if (currentPreset == PerformPreset.VANILLA) PastelYellow else RetroBorder, RoundedCornerShape(4.dp))
                        .clickable { onSelectPreset(PerformPreset.VANILLA) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("preset_vanilla"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "VANILLA",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (currentPreset == PerformPreset.VANILLA) PastelYellow else RetroTextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (currentPreset == PerformPreset.STRAWBERRY) PastelPink.copy(alpha = 0.25f) else RetroDarkBg)
                        .border(1.dp, if (currentPreset == PerformPreset.STRAWBERRY) PastelPink else RetroBorder, RoundedCornerShape(4.dp))
                        .clickable { onSelectPreset(PerformPreset.STRAWBERRY) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("preset_strawberry"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "STRAWBERRY",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = if (currentPreset == PerformPreset.STRAWBERRY) PastelPink else RetroTextSecondary
                    )
                }
            }

            // Real-time Automation / Latch Mode Hint
            Text(
                text = "LATCH / HOLD TRIGGERS",
                fontFamily = HelveticaFontFamily,
                fontSize = 9.sp,
                color = RetroTextSecondary
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 2. Interactive XY Touchpad for Real-time Multi-FX Gesture Automation
        var touchX by remember { mutableFloatStateOf(0.5f) }
        var touchY by remember { mutableFloatStateOf(0.5f) }
        var isTouching by remember { mutableStateOf(false) }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(RetroPanelBg)
                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            isTouching = true
                            touchX = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            touchY = (offset.y / size.height.toFloat()).coerceIn(0f, 1f)
                            onSetFxParam(0, touchX) // Modulate Crush with X
                            onSetFxParam(1, 1f - touchY) // Modulate Filter with Y
                        },
                        onDragEnd = {
                            isTouching = false
                            if (latchedEffects[0] != true) onSetFxParam(0, 0f)
                            if (latchedEffects[1] != true) onSetFxParam(1, 0f)
                        },
                        onDragCancel = {
                            isTouching = false
                            if (latchedEffects[0] != true) onSetFxParam(0, 0f)
                            if (latchedEffects[1] != true) onSetFxParam(1, 0f)
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            touchX = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                            touchY = (change.position.y / size.height.toFloat()).coerceIn(0f, 1f)
                            onSetFxParam(0, touchX)
                            onSetFxParam(1, 1f - touchY)
                        }
                    )
                }
                .testTag("perform_xy_pad")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("XY AUTOMATION PAD", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PastelPink)
                    Text("X: CRUSH • Y: FILTER", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = RetroTextSecondary)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(RetroDarkBg)
                        .border(1.dp, RetroBorder),
                    contentAlignment = Alignment.Center
                ) {
                    // Touch point indicator
                    if (isTouching) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(PastelMint)
                                .border(2.dp, Color.White, RoundedCornerShape(8.dp))
                        )
                    } else {
                        Text(
                            text = "TOUCH & DRAG FOR LIVE AUTOMATION",
                            fontFamily = HelveticaFontFamily,
                            fontSize = 9.sp,
                            color = RetroTextDisabled
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 3. 8-Bit Perform FX Trigger Buttons with Latch/Hold
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            items(activeEffects.size) { idx ->
                val fx = activeEffects[idx]
                val isLatched = latchedEffects[fx.id] == true

                val currentVal = when (fx.id) {
                    0 -> fxCrush
                    1 -> fxFilter
                    2 -> fxDelay
                    3 -> fxReverb
                    4 -> fxStutter
                    else -> 0f
                }
                val isActive = isLatched || currentVal > 0.05f

                val btnBg = if (isActive) fx.color.copy(alpha = 0.25f) else RetroPanelBg
                val borderCol = if (isActive) fx.color else RetroBorder

                Box(
                    modifier = Modifier
                        .height(72.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(btnBg)
                        .border(1.dp, borderCol, RoundedCornerShape(6.dp))
                        .padding(6.dp)
                        .testTag("fx_card_${fx.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = fx.name,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = if (isActive) fx.color else RetroTextPrimary
                            )

                            // Latch Toggle Pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(if (isLatched) fx.color else RetroDarkBg)
                                    .border(1.dp, if (isLatched) fx.color else RetroBorder, RoundedCornerShape(3.dp))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        val next = !isLatched
                                        latchedEffects[fx.id] = next
                                        if (next) {
                                            onSetFxParam(fx.id, 0.85f)
                                        } else {
                                            onSetFxParam(fx.id, 0.0f)
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .testTag("latch_${fx.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isLatched) "LATCH ON" else "HOLD",
                                    fontFamily = HelveticaFontFamily,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLatched) Color.Black else RetroTextDisabled
                                )
                            }
                        }

                        // Amount Slider
                        Slider(
                            value = currentVal,
                            onValueChange = { onSetFxParam(fx.id, it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = fx.color,
                                activeTrackColor = fx.color,
                                inactiveTrackColor = RetroDarkBg
                            ),
                            modifier = Modifier
                                .height(20.dp)
                                .testTag("slider_${fx.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}
