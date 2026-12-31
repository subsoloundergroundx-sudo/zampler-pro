package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.HelveticaFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lightweight deterministic 64-bin magnitude spectrum computed directly from a pad's waveform peaks.
 * Runs off the audio thread and is cached by Compose remember(waveform) so CPU cost is near zero.
 */
fun computeLightweightFftSpectrum(waveform: FloatArray, numBins: Int = 64): FloatArray {
    val out = FloatArray(numBins)
    if (waveform.isEmpty()) return out
    val n = minOf(waveform.size, 128)
    val src = FloatArray(n) { i ->
        val idx = (i.toFloat() / n.toFloat() * waveform.size).toInt().coerceIn(0, waveform.lastIndex)
        // Hann window for smooth sidelobes without ringing
        val w = 0.5f * (1f - cos(2f * PI.toFloat() * i / (n - 1).coerceAtLeast(1)))
        // Pseudo-centered envelope signal derived from real peak contour
        val diff = if (idx > 0) waveform[idx] - waveform[idx - 1] else waveform[idx]
        (waveform[idx] * 0.6f + diff * 0.8f) * w
    }
    var maxMag = 0.0001f
    for (k in 0 until numBins) {
        // Log-ish bin spacing so low/mid/high look rich like FabFilter Pro-Q
        val binNorm = k.toFloat() / (numBins - 1).coerceAtLeast(1)
        val freq = 1f + binNorm * binNorm * (n / 2f - 1f)
        var re = 0f
        var im = 0f
        for (i in 0 until n) {
            val ang = 2f * PI.toFloat() * freq * i / n
            re += src[i] * cos(ang)
            im -= src[i] * sin(ang)
        }
        val mag = sqrt(re * re + im * im) * (1f + binNorm * 0.55f)
        out[k] = mag
        if (mag > maxMag) maxMag = mag
    }
    // Mild smoothing + normalization (0..1)
    val smoothed = FloatArray(numBins)
    for (k in 0 until numBins) {
        val prev = out[(k - 1).coerceAtLeast(0)]
        val cur = out[k]
        val next = out[(k + 1).coerceAtMost(numBins - 1)]
        smoothed[k] = ((prev * 0.25f + cur * 0.5f + next * 0.25f) / maxMag).coerceIn(0.04f, 1f)
    }
    return smoothed
}

/**
 * Frame-rate-independent Pro-Q style spectrum ballistics (fast attack, silky release).
 * Mutates [current] in place to avoid allocations on the 60/120fps draw loop.
 */
fun applySpectrumBallistics(
    current: FloatArray,
    target: FloatArray,
    targetOffset: Int,
    dtSec: Float
) {
    val count = current.size
    if (target.size < targetOffset + count) return
    val clampedDt = dtSec.coerceIn(0.002f, 0.1f)
    val attack = 1f - kotlin.math.exp(-clampedDt * 82f)   // ~12ms ultra-snappy real-time rise
    val release = 1f - kotlin.math.exp(-clampedDt * 8.6f) // ~115ms silky decay
    for (i in 0 until count) {
        val t = target[targetOffset + i].coerceIn(0f, 1f)
        val c = current[i]
        val next = c + (t - c) * if (t > c) attack else release
        current[i] = if (next < 0.0015f) 0f else next
    }
}

@Composable
fun ProQMiniBandPopup(
    bandLabel: String,
    freqHz: Float,
    gainDb: Float,
    dynamicEnabled: Boolean,
    thresholdDb: Float,
    rangeDb: Float,
    maskEnabled: Boolean,
    maskSensitivity: Float,
    accentColor: Color,
    liveDynGainDb: Float = 0f,
    liveMaskCutDb: Float = 0f,
    onToggleDynamic: (Boolean) -> Unit,
    onChangeThreshold: (Float) -> Unit,
    onChangeRange: (Float) -> Unit,
    onToggleMask: (Boolean) -> Unit,
    onChangeMaskSens: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AnchoredMiniPopup(
        title = "EQ • $bandLabel • %.0f Hz".format(freqHz),
        subtitle = "GAIN %+.1f dB".format(gainDb),
        accentColor = accentColor,
        testTag = "eq_band_proq_popup",
        minWidthDp = 224,
        maxWidthDp = 260,
        onDismiss = onDismiss
    ) {
        // Dynamic EQ section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF21242B))
                .border(1.dp, if (dynamicEnabled) accentColor else Color(0xFF353A44), RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("DYNAMIC EQ", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dynamicEnabled) {
                            Text(
                                text = "DYN %+.1f dB".format(liveDynGainDb),
                                fontFamily = HelveticaFontFamily,
                                color = Color(0xFF4FC3F7),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (dynamicEnabled) accentColor else Color(0xFF2E333D))
                                .clickable { onToggleDynamic(!dynamicEnabled) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("eq_popup_dynamic_toggle")
                        ) {
                            Text(
                                text = if (dynamicEnabled) "ON" else "OFF",
                                fontFamily = HelveticaFontFamily,
                                color = if (dynamicEnabled) Color.Black else Color.LightGray,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
                if (dynamicEnabled) {
                    val dynFrac = (kotlin.math.abs(liveDynGainDb) / 18f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF14161A))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(dynFrac)
                                .fillMaxHeight()
                                .background(if (liveDynGainDb >= 0f) Color(0xFF4FC3F7) else Color(0xFFFFB74D))
                        )
                    }
                }
                Text("THRESHOLD: %.1f dB".format(thresholdDb), fontFamily = HelveticaFontFamily, color = Color(0xFFA0A8B4), fontSize = 9.sp)
                Slider(
                    value = thresholdDb,
                    onValueChange = onChangeThreshold,
                    valueRange = -48f..0f,
                    enabled = dynamicEnabled,
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
                Text("DYN RANGE: %+.1f dB".format(rangeDb), fontFamily = HelveticaFontFamily, color = Color(0xFFA0A8B4), fontSize = 9.sp)
                Slider(
                    value = rangeDb,
                    onValueChange = onChangeRange,
                    valueRange = -18f..18f,
                    enabled = dynamicEnabled,
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor),
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            }

            // Mask EQ (Resonance Suppressor) section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF21242B))
                    .border(1.dp, if (maskEnabled) Color(0xFFFF6B6B) else Color(0xFF353A44), RoundedCornerShape(6.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("MASK EQ (SUPPRESS)", fontFamily = HelveticaFontFamily, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (maskEnabled) {
                            Text(
                                text = "CUT %.1f dB".format(liveMaskCutDb),
                                fontFamily = HelveticaFontFamily,
                                color = Color(0xFFFF6B6B),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (maskEnabled) Color(0xFFFF6B6B) else Color(0xFF2E333D))
                                .clickable { onToggleMask(!maskEnabled) }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("eq_popup_mask_toggle")
                        ) {
                            Text(
                                text = if (maskEnabled) "ON" else "OFF",
                                fontFamily = HelveticaFontFamily,
                                color = if (maskEnabled) Color.Black else Color.LightGray,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
                if (maskEnabled) {
                    val maskFrac = (kotlin.math.abs(liveMaskCutDb) / 12f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF14161A))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(maskFrac)
                                .fillMaxHeight()
                                .background(Color(0xFFFF6B6B))
                        )
                    }
                }
                Text("SUPPRESSION: ${(maskSensitivity * 100).toInt()}%", fontFamily = HelveticaFontFamily, color = Color(0xFFA0A8B4), fontSize = 9.sp)
                Slider(
                    value = maskSensitivity,
                    onValueChange = onChangeMaskSens,
                    valueRange = 0f..1f,
                    enabled = maskEnabled,
                    colors = SliderDefaults.colors(thumbColor = Color(0xFFFF6B6B), activeTrackColor = Color(0xFFFF6B6B)),
                    modifier = Modifier.fillMaxWidth().height(24.dp)
                )
            }
    }
}
