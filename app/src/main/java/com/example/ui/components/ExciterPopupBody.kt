package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.project.MixerSlotConfig
import kotlin.math.log10

/**
 * Dedicated Exciter popup: 3 bands, each with mid/side drive and mix.
 * Param layout must match ExciterPoolItem in dsp_modules.h:
 *   band b (0..2): base = b*4 -> +0 MID_DRIVE, +1 MID_MIX, +2 SIDE_DRIVE, +3 SIDE_MIX
 * The spectrum well is a log-frequency band map. Live FFT data is not wired yet,
 * so it shows a waiting message instead of a fake curve.
 */
private val EXC_CHASSIS = Color(0xFF1A1E24)
private val EXC_WELL = Color(0xFF0C0F14)
private val EXC_LCD = Color(0xFFD6E4F0)
private val EXC_MUTED = Color(0xFF708094)
private val EXC_BAND_COLORS = listOf(Color(0xFFFF9E2C), Color(0xFF8CFF3B), Color(0xFF29C7FF))
private val EXC_BAND_NAMES = listOf("LOW", "MID", "HIGH")
private val EXC_BAND_EDGES_HZ = listOf(20f, 200f, 2000f, 20000f)

@Composable
fun ExciterPopupBody(
    channelIndex: Int,
    slotIndex: Int,
    slot: MixerSlotConfig,
    isEngineRunning: Boolean,
    isNarrow: Boolean,
    isExpanded: Boolean,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EXC_CHASSIS)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "EXCITER 3-BAND M/S",
            color = EXC_LCD,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        SpectrumBandWell(isEngineRunning = isEngineRunning)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (b in 0..2) {
                BandColumn(
                    name = EXC_BAND_NAMES[b],
                    color = EXC_BAND_COLORS[b],
                    base = b * 4,
                    slot = slot,
                    onParamDrag = onParamDrag,
                    onParamCommit = onParamCommit,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SpectrumBandWell(isEngineRunning: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
            .background(EXC_WELL, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val lo = log10(EXC_BAND_EDGES_HZ.first())
            val hi = log10(EXC_BAND_EDGES_HZ.last())
            fun xOf(hz: Float): Float = ((log10(hz) - lo) / (hi - lo)) * w
            for (b in 0..2) {
                val x0 = xOf(EXC_BAND_EDGES_HZ[b])
                val x1 = xOf(EXC_BAND_EDGES_HZ[b + 1])
                drawRect(
                    color = EXC_BAND_COLORS[b].copy(alpha = 0.12f),
                    topLeft = Offset(x0, 0f),
                    size = Size(x1 - x0, h)
                )
                drawLine(
                    color = EXC_BAND_COLORS[b].copy(alpha = 0.7f),
                    start = Offset(x0, 0f),
                    end = Offset(x0, h),
                    strokeWidth = 1.5f
                )
            }
        }
        Text(
            text = if (isEngineRunning) "Espectro: aguardando dados do motor"
                   else "Ligue o áudio para ver as bandas",
            color = EXC_MUTED,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun BandColumn(
    name: String,
    color: Color,
    base: Int,
    slot: MixerSlotConfig,
    onParamDrag: (Int, Float) -> Unit,
    onParamCommit: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(text = name, color = color, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val labels = listOf("M DRV", "M MIX", "S DRV", "S MIX")
            for (i in 0..3) {
                val idx = base + i
                ExciterBar(
                    label = labels[i],
                    color = color,
                    value = slot.params.getOrElse(idx) { 0f },
                    onDrag = { onParamDrag(idx, it) },
                    onCommit = { onParamCommit(idx, it) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun ExciterBar(
    label: String,
    color: Color,
    value: Float,
    onDrag: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var local by remember { mutableFloatStateOf(value) }
    var dragging by remember { mutableStateOf(false) }
    LaunchedEffect(value) {
        if (!dragging) local = value
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .background(EXC_WELL, RoundedCornerShape(5.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragging = true },
                        onDragEnd = {
                            dragging = false
                            onCommit(local)
                        },
                        onDragCancel = {
                            dragging = false
                            onCommit(local)
                        }
                    ) { change, drag ->
                        change.consume()
                        val next = (local - drag.y / size.height).coerceIn(0f, 1f)
                        local = next
                        onDrag(next)
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val fillH = size.height * local
                drawRect(
                    color = color.copy(alpha = 0.85f),
                    topLeft = Offset(0f, size.height - fillH),
                    size = Size(size.width, fillH)
                )
            }
        }
        Text(text = label, color = EXC_MUTED, fontSize = 9.sp)
        Text(text = "${(local * 100f).toInt()}%", color = EXC_LCD, fontSize = 9.sp)
    }
}
