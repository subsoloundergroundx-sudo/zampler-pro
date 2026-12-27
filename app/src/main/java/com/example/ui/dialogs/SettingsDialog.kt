package com.example.ui.dialogs

import androidx.compose.runtime.collectAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.SettingsTab
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.HelveticaFontFamily
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroBorder
import com.example.ui.theme.RetroDarkBg
import com.example.ui.theme.RetroPanelBg
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroTextDisabled
import com.example.ui.theme.RetroTextPrimary
import com.example.ui.theme.RetroTextSecondary

@Composable
fun SettingsDialog(
    activeTab: SettingsTab,
    onTabSelected: (SettingsTab) -> Unit,
    onDismiss: () -> Unit
) {
    var oneShotDefault by remember { mutableStateOf(true) }
    var holdToRecord by remember { mutableStateOf(false) }
    var countInBars by remember { mutableIntStateOf(1) }

    var pocketOperatorSync by remember { mutableStateOf(false) }
    var metronomeVol by remember { mutableFloatStateOf(0.5f) }
    var autoNormalize by remember { mutableStateOf(true) }
    var autoTrim by remember { mutableStateOf(true) }

    var midiVelocityEnabled by remember { mutableStateOf(true) }
    var midiChannel by remember { mutableIntStateOf(1) }
    var snapToScale by remember { mutableStateOf(false) }

    var exportBitDepth24 by remember { mutableStateOf(false) }
    var eqVisualizer by remember { mutableStateOf(true) }

    val scrollState = rememberScrollState()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RetroPanelBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, RetroBorder, RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val visuals = LocalPadForgeVisuals.current
                    Text(
                        text = "PADFORGE SETTINGS",
                        fontFamily = visuals.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = visuals.accentPrimary
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("settings_close_btn")) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Settings",
                            tint = visuals.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Tabs: GENERAL, AUDIO, MIDI, EXTRAS
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(RetroDarkBg)
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    SettingsTab.values().forEach { tab ->
                        val isSel = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (isSel) PastelPink else Color.Transparent)
                                .clickable { onTabSelected(tab) }
                                .padding(vertical = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.name,
                                fontFamily = HelveticaFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 9.sp,
                                color = if (isSel) Color.Black else RetroTextSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tab Content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp)
                        .verticalScroll(scrollState)
                ) {
                    when (activeTab) {
                        SettingsTab.GENERAL -> {
                            SettingToggleRow("Modo leve (reduz carga da UI)", com.example.core.PerformanceScheduler.liteMode.collectAsState().value) { com.example.core.PerformanceScheduler.setLiteMode(it) }
                            SettingToggleRow("One-Shot by Default", oneShotDefault) { oneShotDefault = it }
                            SettingToggleRow("Hold to Record", holdToRecord) { holdToRecord = it }
                            SettingItemContainer(title = "Count-in Bars") {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(0, 1, 2, 4).forEach { bars ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (countInBars == bars) PastelMint else RetroDarkBg)
                                                .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                                                .clickable { countInBars = bars }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = if (bars == 0) "OFF" else "${bars}B",
                                                fontFamily = HelveticaFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (countInBars == bars) Color.Black else RetroTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                            SettingItemContainer(title = "Media Directory Mapping") {
                                Text(
                                    text = "Android/media/com.aistudio.padsampler",
                                    fontFamily = HelveticaFontFamily,
                                    fontSize = 9.sp,
                                    color = RetroPlayGreen
                                )
                            }
                        }

                        SettingsTab.AUDIO -> {
                            SettingToggleRow("Pocket Operator Sync Out", pocketOperatorSync) { pocketOperatorSync = it }
                            SettingToggleRow("Auto-Trim Silence", autoTrim) { autoTrim = it }
                            SettingToggleRow("Auto-Normalize Samples", autoNormalize) { autoNormalize = it }

                            SettingItemContainer(title = "Metronome Volume: ${(metronomeVol * 100).toInt()}%") {
                                Slider(
                                    value = metronomeVol,
                                    onValueChange = { metronomeVol = it },
                                    colors = SliderDefaults.colors(thumbColor = PastelPink, activeTrackColor = PastelPink),
                                    modifier = Modifier.height(24.dp)
                                )
                            }
                            SettingItemContainer(title = "Audio Engine Pipeline") {
                                Text("Google Oboe (AAudio LowLatency / OpenSL ES Fallback)", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = PastelMint)
                            }
                        }

                        SettingsTab.MIDI -> {
                            SettingToggleRow("Enable MIDI Velocity", midiVelocityEnabled) { midiVelocityEnabled = it }
                            SettingToggleRow("Snap to Scale (Quantize)", snapToScale) { snapToScale = it }

                            SettingItemContainer(title = "MIDI Channel: Ch $midiChannel") {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    (1..8).forEach { ch ->
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (midiChannel == ch) PastelYellow else RetroDarkBg)
                                                .border(1.dp, RetroBorder, RoundedCornerShape(3.dp))
                                                .clickable { midiChannel = ch },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("$ch", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = if (midiChannel == ch) Color.Black else RetroTextPrimary)
                                        }
                                    }
                                }
                            }
                            SettingItemContainer(title = "Bluetooth MIDI Pairing") {
                                Text("Ready for BLE MIDI Controller Scan", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = PastelBlue)
                            }
                        }

                        SettingsTab.EXTRAS -> {
                            SettingToggleRow("Export Bit-Depth 24-Bit (WAV)", exportBitDepth24) { exportBitDepth24 = it }
                            SettingToggleRow("Real-Time EQ Visualizer", eqVisualizer) { eqVisualizer = it }

                            SettingItemContainer(title = "Engine & Build Diagnostics") {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Arch: arm64-v8a", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = RetroTextSecondary)
                                    Text("NDK: 26.1.10909125 • C++17", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = RetroTextSecondary)
                                    Text("Audio Callback: Wait-Free SPSC Ring Buffer", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = PastelMint)
                                    Text("Mastering DSP: Detail Preserving Clipper (DPC)", fontFamily = HelveticaFontFamily, fontSize = 9.sp, color = PastelPink)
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
private fun SettingToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontFamily = HelveticaFontFamily, fontSize = 11.sp, color = RetroTextPrimary)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PastelMint,
                checkedTrackColor = PastelMint.copy(alpha = 0.3f)
            )
        )
    }
}

@Composable
private fun SettingItemContainer(title: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(RetroDarkBg)
            .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
            .padding(8.dp)
    ) {
        Text(text = title, fontFamily = HelveticaFontFamily, fontWeight = FontWeight.Bold, fontSize = 10.sp, color = RetroTextSecondary)
        Spacer(modifier = Modifier.height(4.dp))
        content()
    }
}
