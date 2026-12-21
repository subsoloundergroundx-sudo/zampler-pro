package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.NavigationTab
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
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
fun TopNavigationBar(
    currentTab: NavigationTab,
    onTabSelected: (NavigationTab) -> Unit,
    bpm: Float,
    onBpmChange: (Float) -> Unit,
    onTapTempo: () -> Unit,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    isRecording: Boolean,
    onToggleRecord: () -> Unit,
    quantize: Boolean,
    onToggleQuantize: () -> Unit,
    masterPeakL: Float,
    masterPeakR: Float,
    onOpenMixer: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RetroPanelBg,
        modifier = modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = RetroBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            // Row 1: Logo, Main Tabs, Mixer Button & Settings Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand Header with 8-bit styling
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(PastelPink.copy(alpha = 0.2f))
                            .border(1.dp, PastelPink, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "PADFORGE",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = PastelPink
                        )
                    }
                }

                // Main Navigation Tabs
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(RetroDarkBg)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TabButton(
                        label = "SAMPLE",
                        selected = currentTab == NavigationTab.SAMPLE,
                        testTag = "tab_sample",
                        onClick = { onTabSelected(NavigationTab.SAMPLE) }
                    )
                    TabButton(
                        label = "SEQUENCE",
                        selected = currentTab == NavigationTab.SEQUENCE,
                        testTag = "tab_sequence",
                        onClick = { onTabSelected(NavigationTab.SEQUENCE) }
                    )
                    TabButton(
                        label = "PERFORM",
                        selected = currentTab == NavigationTab.PERFORM,
                        testTag = "tab_perform",
                        onClick = { onTabSelected(NavigationTab.PERFORM) }
                    )
                }

                // Header Utility Icons (Mixer & Settings)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onOpenMixer,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_mixer_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = "Mixer",
                            tint = PastelMint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = RetroTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Row 2: Transport Controls (Play/Stop, Record, BPM, Quantize, Master VU)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(RetroGlassSurface)
                    .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Play / Stop Button
                val playColor by animateColorAsState(
                    targetValue = if (isPlaying) RetroPlayGreen else RetroTextSecondary,
                    label = "play_color"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isPlaying) RetroPlayGreen.copy(alpha = 0.25f) else Color.Transparent)
                        .border(1.dp, playColor, RoundedCornerShape(4.dp))
                        .clickable { onTogglePlay() }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("transport_play"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Stop" else "Play",
                            tint = playColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPlaying) "STOP" else "PLAY",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = playColor
                        )
                    }
                }

                // Record Button
                val recordColor by animateColorAsState(
                    targetValue = if (isRecording) RetroRecordRed else RetroTextDisabled,
                    label = "rec_color"
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isRecording) RetroRecordRed.copy(alpha = 0.3f) else Color.Transparent)
                        .border(1.dp, recordColor, RoundedCornerShape(4.dp))
                        .clickable { onToggleRecord() }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("transport_record"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Record",
                            tint = recordColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "REC",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = recordColor
                        )
                    }
                }

                // BPM Section: [-], Value, [+], [TAP]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(RetroDarkBg)
                            .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                            .clickable { onBpmChange(bpm - 1f) }
                            .testTag("bpm_minus"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("-", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RetroTextPrimary)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(RetroDarkBg)
                            .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                            .testTag("bpm_display"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${bpm.toInt()} BPM",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PastelPink
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(RetroDarkBg)
                            .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                            .clickable { onBpmChange(bpm + 1f) }
                            .testTag("bpm_plus"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = RetroTextPrimary)
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(PastelMint.copy(alpha = 0.15f))
                            .border(1.dp, PastelMint, RoundedCornerShape(3.dp))
                            .clickable { onTapTempo() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("bpm_tap"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("TAP", fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = PastelMint)
                    }
                }

                // Quantize Toggle
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (quantize) PastelPink.copy(alpha = 0.2f) else RetroDarkBg)
                        .border(1.dp, if (quantize) PastelPink else RetroBorder, RoundedCornerShape(3.dp))
                        .clickable { onToggleQuantize() }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                        .testTag("quantize_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Q",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (quantize) PastelPink else RetroTextDisabled
                    )
                }

                // Master Peak VU Meter (Mini L/R LED Bars)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniVuBar(peak = masterPeakL)
                    MiniVuBar(peak = masterPeakR)
                }
            }
        }
    }
}

@Composable
private fun TabButton(
    label: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val bg = if (selected) PastelPink else Color.Transparent
    val textCol = if (selected) Color.Black else RetroTextSecondary

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = HelveticaFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = textCol
        )
    }
}

@Composable
fun MiniVuBar(peak: Float) {
    val clamped = peak.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .width(5.dp)
            .height(22.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(RetroDarkBg)
            .border(0.5.dp, RetroBorder),
        contentAlignment = Alignment.BottomCenter
    ) {
        val barColor = when {
            clamped > 0.85f -> RetroRecordRed
            clamped > 0.65f -> Color(0xFFFFD54F)
            else -> RetroPlayGreen
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((22 * clamped).dp)
                .background(barColor)
        )
    }
}
