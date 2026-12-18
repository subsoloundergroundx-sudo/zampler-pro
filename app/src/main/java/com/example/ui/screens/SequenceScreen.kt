package com.example.ui.screens

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PadBank
import com.example.model.PadState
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
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary

@Composable
fun SequenceScreen(
    pads: List<PadState>,
    selectedBank: PadBank,
    onSelectBank: (PadBank) -> Unit,
    seqGrid: Array<BooleanArray>,
    currentStep: Int,
    isPlaying: Boolean,
    onToggleStep: (Int, Int) -> Unit,
    onClearSequence: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bankPads = pads.filter { it.bankIndex == selectedBank.index }
    val view = LocalView.current
    val hScrollState = rememberScrollState()
    val vScrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RetroDarkBg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        // 1. Sequencer Header Toolbar (Bank select & Triggers: ARP, CLEAR, 4-BARS)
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
            // Bank Selector Pills
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                PadBank.values().forEach { bank ->
                    val isSel = selectedBank == bank
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isSel) bank.baseColor.copy(alpha = 0.25f) else RetroDarkBg)
                            .border(1.dp, if (isSel) bank.baseColor else RetroBorder, RoundedCornerShape(4.dp))
                            .clickable { onSelectBank(bank) }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("seq_bank_${bank.label}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${bank.symbol} ${bank.label}",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (isSel) bank.baseColor else RetroTextSecondary
                        )
                    }
                }
            }

            // Modifier Triggers: ARP, CLEAR, 4-BARS
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                // ARP Pattern Generator Trigger
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(PastelMint.copy(alpha = 0.2f))
                        .border(1.dp, PastelMint, RoundedCornerShape(4.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                            // Populate 16-step retro pattern across bank pads
                            val baseId = selectedBank.index * 16
                            for (s in 0 until 16) {
                                val padOffset = (s % 4)
                                onToggleStep(s, baseId + padOffset)
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("seq_arp_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("ARP", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = PastelMint)
                }

                // 4-BARS Trigger
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(PastelBlue.copy(alpha = 0.2f))
                        .border(1.dp, PastelBlue, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("seq_4bars_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("4-BARS", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = PastelBlue)
                }

                // CLEAR Pattern Trigger
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.Red.copy(alpha = 0.2f))
                        .border(1.dp, Color.Red, RoundedCornerShape(4.dp))
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                            onClearSequence()
                        }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("seq_clear_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("CLEAR", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.Red)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // 2. Step Sequencer Matrix (Scrollable 16 steps horizontally and 16 pad tracks vertically)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(RetroPanelBg)
                .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                .padding(6.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(vScrollState)
            ) {
                // Step Indicator Row (1..16)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScrollState)
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Header corner spacer
                    Box(modifier = Modifier.width(72.dp)) {
                        Text("STEP", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = RetroTextSecondary)
                    }

                    // 16 Step Headers with live running cursor
                    for (step in 0 until 16) {
                        val isPlayheadHere = isPlaying && currentStep == step
                        val isQuarter = (step % 4 == 0)

                        Box(
                            modifier = Modifier
                                .width(34.dp)
                                .height(22.dp)
                                .padding(horizontal = 2.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(
                                    when {
                                        isPlayheadHere -> RetroPlayGreen
                                        isQuarter -> RetroGlassSurface
                                        else -> RetroDarkBg
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (isPlayheadHere) Color.White else RetroBorder,
                                    RoundedCornerShape(3.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${step + 1}",
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (isPlayheadHere) Color.Black else if (isQuarter) PastelPink else RetroTextDisabled
                            )
                        }
                    }
                }

                // 16 Pad Tracks
                bankPads.forEach { pad ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(hScrollState)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Pad Track Label
                        Box(
                            modifier = Modifier
                                .width(72.dp)
                                .height(30.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(RetroDarkBg)
                                .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                                .padding(horizontal = 4.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = pad.name,
                                fontFamily = HelveticaFontFamily,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = selectedBank.baseColor,
                                maxLines = 1
                            )
                        }

                        // 16 Step Checkbox Buttons for this Pad
                        for (step in 0 until 16) {
                            val isActive = seqGrid.getOrNull(step)?.getOrNull(pad.id) == true
                            val isPlayheadHere = isPlaying && currentStep == step
                            val isQuarter = (step % 4 == 0)

                            val btnBg = when {
                                isActive && isPlayheadHere -> Color.White
                                isActive -> selectedBank.baseColor
                                isPlayheadHere -> RetroPlayGreen.copy(alpha = 0.25f)
                                isQuarter -> RetroGlassSurface
                                else -> RetroDarkBg
                            }

                            val borderCol = when {
                                isActive -> selectedBank.baseColor
                                isPlayheadHere -> RetroPlayGreen
                                else -> RetroBorder
                            }

                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(30.dp)
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(btnBg)
                                    .border(1.dp, borderCol, RoundedCornerShape(4.dp))
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        onToggleStep(step, pad.id)
                                    }
                                    .testTag("step_${step}_pad_${pad.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isActive) {
                                    Text(
                                        text = selectedBank.symbol,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = if (isPlayheadHere) Color.Black else Color.Black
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
