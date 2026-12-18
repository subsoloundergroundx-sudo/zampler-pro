package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.model.BusState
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
fun MixerPanel(
    buses: List<BusState>,
    busPeaks: FloatArray,
    onSetBusVolume: (Int, Float) -> Unit,
    onSetBusPan: (Int, Float) -> Unit,
    onToggleMute: (Int) -> Unit,
    onToggleSolo: (Int) -> Unit,
    onOpenDpc: (Int) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = RetroPanelBg,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, RetroBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "MULTI-BUS MASTERING MIXER",
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = PastelPink
                )
                IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Mixer",
                        tint = RetroTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // 4 Channel Strips side by side
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                buses.forEachIndexed { idx, bus ->
                    val peak = busPeaks.getOrElse(idx) { 0f }
                    BusChannelStrip(
                        bus = bus,
                        peak = peak,
                        onVolumeChange = { onSetBusVolume(bus.id, it) },
                        onPanChange = { onSetBusPan(bus.id, it) },
                        onToggleMute = { onToggleMute(bus.id) },
                        onToggleSolo = { onToggleSolo(bus.id) },
                        onOpenDpc = { onOpenDpc(bus.id) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun BusChannelStrip(
    bus: BusState,
    peak: Float,
    onVolumeChange: (Float) -> Unit,
    onPanChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onOpenDpc: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(RetroGlassSurface)
            .border(1.dp, RetroBorder, RoundedCornerShape(6.dp))
            .padding(6.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Bus Symbol & Name Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = bus.symbol,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = bus.color
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text(
                    text = bus.name,
                    fontFamily = HelveticaFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = bus.color
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Peak Meter & Fader in a Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Vertical Peak LED Meter
                VerticalVuMeter(peak = peak, modifier = Modifier.width(8.dp).fillMaxHeight())

                Spacer(modifier = Modifier.width(4.dp))

                // Vertical Gain Trim Fader (simulated via inverted Slider)
                Slider(
                    value = bus.volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0f..1.2f,
                    colors = SliderDefaults.colors(
                        thumbColor = bus.color,
                        activeTrackColor = bus.color,
                        inactiveTrackColor = RetroDarkBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("fader_bus_${bus.id}")
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Mute & Solo Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // MUTE (M)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (bus.isMuted) RetroRecordRed else RetroDarkBg)
                        .border(1.dp, if (bus.isMuted) RetroRecordRed else RetroBorder, RoundedCornerShape(3.dp))
                        .clickable { onToggleMute() }
                        .testTag("mute_bus_${bus.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "M",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (bus.isMuted) Color.White else RetroTextSecondary
                    )
                }

                // SOLO (S)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (bus.isSoloed) PastelYellow else RetroDarkBg)
                        .border(1.dp, if (bus.isSoloed) PastelYellow else RetroBorder, RoundedCornerShape(3.dp))
                        .clickable { onToggleSolo() }
                        .testTag("solo_bus_${bus.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "S",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (bus.isSoloed) Color.Black else RetroTextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // DPC / DSP Slot Trigger Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (bus.dpcEnabled) PastelMint.copy(alpha = 0.3f) else RetroDarkBg)
                    .border(1.dp, if (bus.dpcEnabled) PastelMint else RetroBorder, RoundedCornerShape(3.dp))
                    .clickable { onOpenDpc() }
                    .testTag("dpc_button_${bus.id}"),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = "DSP DPC",
                        tint = if (bus.dpcEnabled) PastelMint else RetroTextSecondary,
                        modifier = Modifier.size(10.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "DPC",
                        fontFamily = HelveticaFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (bus.dpcEnabled) PastelMint else RetroTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun VerticalVuMeter(peak: Float, modifier: Modifier = Modifier) {
    val clamped = peak.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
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
                .fillMaxHeight(clamped)
                .background(barColor)
        )
    }
}

// Interactive DPC & DSP Pop-up Window
@Composable
fun DpcDialog(
    bus: BusState,
    onSetDpc: (Float, Float, Float, Boolean) -> Unit,
    onSetFilter: (Int, Float, Float) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = RetroPanelBg,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, PastelMint, RoundedCornerShape(8.dp))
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${bus.symbol} ${bus.name} • DPC CLIPPER",
                            fontFamily = HelveticaFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = PastelMint
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = RetroTextSecondary)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Real-time Waveshaper Curve Visualizer
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(90.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(RetroDarkBg)
                        .border(1.dp, RetroBorder, RoundedCornerShape(4.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
                        val w = size.width
                        val h = size.height
                        val midY = h / 2f
                        val midX = w / 2f

                        // Axis
                        drawLine(RetroBorder, Offset(0f, midY), Offset(w, midY))
                        drawLine(RetroBorder, Offset(midX, 0f), Offset(midX, h))

                        // Transfer function curve: y = tanh(x * drive)
                        val curvePath = Path()
                        val points = 50
                        for (i in 0..points) {
                            val normX = (i.toFloat() / points) * 2f - 1f // -1 to +1
                            val drive = 1.0f + (bus.dpcInputGainDb + 6f).coerceAtLeast(0f) * 0.3f
                            val saturated = kotlin.math.tanh(normX * drive)
                            val px = (normX + 1f) * 0.5f * w
                            val py = midY - saturated * (midY - 4f)
                            if (i == 0) curvePath.moveTo(px, py) else curvePath.lineTo(px, py)
                        }
                        drawPath(curvePath, color = PastelMint, style = Stroke(width = 2.dp.toPx()))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // DPC Enable / HQ Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("ACTIVE DSP", fontFamily = HelveticaFontFamily, fontSize = 11.sp, color = RetroTextPrimary)
                    Switch(
                        checked = bus.dpcEnabled,
                        onCheckedChange = {
                            onSetDpc(bus.dpcInputGainDb, bus.dpcThresholdDb, bus.dpcOutputGainDb, it)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PastelMint,
                            checkedTrackColor = PastelMint.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.testTag("dpc_toggle_switch")
                    )
                }

                // Input Gain Slider (dB)
                Text("INPUT GAIN: ${bus.dpcInputGainDb.toInt()} dB", fontFamily = HelveticaFontFamily, fontSize = 10.sp, color = RetroTextSecondary)
                Slider(
                    value = bus.dpcInputGainDb,
                    onValueChange = { onSetDpc(it, bus.dpcThresholdDb, bus.dpcOutputGainDb, bus.dpcEnabled) },
                    valueRange = -12f..12f,
                    colors = SliderDefaults.colors(thumbColor = PastelPink, activeTrackColor = PastelPink),
                    modifier = Modifier.height(28.dp).testTag("dpc_input_gain")
                )

                // Threshold Slider (dB)
                Text("THRESHOLD: ${bus.dpcThresholdDb.toInt()} dB", fontFamily = HelveticaFontFamily, fontSize = 10.sp, color = RetroTextSecondary)
                Slider(
                    value = bus.dpcThresholdDb,
                    onValueChange = { onSetDpc(bus.dpcInputGainDb, it, bus.dpcOutputGainDb, bus.dpcEnabled) },
                    valueRange = -18f..0f,
                    colors = SliderDefaults.colors(thumbColor = PastelYellow, activeTrackColor = PastelYellow),
                    modifier = Modifier.height(28.dp).testTag("dpc_threshold")
                )

                // Output Ceiling Slider (dB)
                Text("OUTPUT GAIN: ${bus.dpcOutputGainDb.toInt()} dB", fontFamily = HelveticaFontFamily, fontSize = 10.sp, color = RetroTextSecondary)
                Slider(
                    value = bus.dpcOutputGainDb,
                    onValueChange = { onSetDpc(bus.dpcInputGainDb, bus.dpcThresholdDb, it, bus.dpcEnabled) },
                    valueRange = -12f..6f,
                    colors = SliderDefaults.colors(thumbColor = PastelBlue, activeTrackColor = PastelBlue),
                    modifier = Modifier.height(28.dp).testTag("dpc_output_gain")
                )
            }
        }
    }
}
