package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.project.AutomationPoint
import com.example.ui.theme.LocalPadForgeVisuals
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

enum class AutomationLfoWave(val label: String) {
    SIN("SIN"),
    TRI("TRI"),
    SAW("SAW"),
    RAMP("RMP"),
    SQR("SQR")
}

enum class AutomationLfoRateMode(val label: String) {
    TEMPO_SYNC("SYNC"),
    HERTZ("HZ")
}

data class AutomationLfoConfig(
    val wave: AutomationLfoWave = AutomationLfoWave.SIN,
    val rateMode: AutomationLfoRateMode = AutomationLfoRateMode.TEMPO_SYNC,
    val syncBeats: Float = 1.0f, // e.g. 0.25 = 1/16, 0.5 = 1/8, 1.0 = 1/4, 2.0 = 1/2, 4.0 = 1 BAR
    val rateHz: Float = 2.0f,
    val depth: Float = 0.85f,
    val center: Float = 0.50f,
    val phaseNorm: Float = 0.0f
)

val LFO_SYNC_OPTIONS: List<Pair<Float, String>> = listOf(
    0.25f to "1/16",
    0.5f to "1/8",
    1.0f to "1/4",
    2.0f to "1/2",
    4.0f to "1B",
    8.0f to "2B"
)

fun evaluateLfoWave(wave: AutomationLfoWave, phase01: Float): Float {
    val p = ((phase01 % 1f) + 1f) % 1f
    return when (wave) {
        AutomationLfoWave.SIN -> sin(p * 2.0 * PI).toFloat()
        AutomationLfoWave.TRI -> 1f - 4f * abs(p - 0.5f)
        AutomationLfoWave.SAW -> 1f - 2f * p
        AutomationLfoWave.RAMP -> 2f * p - 1f
        AutomationLfoWave.SQR -> if (p < 0.5f) 1f else -1f
    }
}

/**
 * Generates smooth, deterministic automation curve points across [0..clipLengthBeats]
 * using either tempo-synced beat divisions or free-running Hertz rate.
 */
fun generateLfoAutomationPoints(
    clipLengthBeats: Float,
    bpm: Float,
    config: AutomationLfoConfig,
    samplesPerCycle: Int = 16
): List<AutomationPoint> {
    val lenBeats = clipLengthBeats.coerceAtLeast(0.25f)
    val safeBpm = bpm.coerceIn(40f, 300f)
    val beatsPerCycle = when (config.rateMode) {
        AutomationLfoRateMode.TEMPO_SYNC -> config.syncBeats.coerceIn(0.125f, 16f)
        AutomationLfoRateMode.HERTZ -> {
            val beatsPerSec = safeBpm / 60f
            (beatsPerSec / config.rateHz.coerceIn(0.1f, 20f)).coerceAtLeast(0.0625f)
        }
    }
    val cycles = lenBeats / beatsPerCycle
    val totalPoints = (cycles * samplesPerCycle).toInt().coerceIn(8, 128)
    val halfDepth = (config.depth.coerceIn(0f, 1f) * 0.5f)
    val center = config.center.coerceIn(0f, 1f)
    val out = ArrayList<AutomationPoint>(totalPoints + 1)
    for (i in 0..totalPoints) {
        val frac = i.toFloat() / totalPoints.toFloat()
        val beatOffset = frac * lenBeats
        val phase = (beatOffset / beatsPerCycle) + config.phaseNorm
        val v = (center + evaluateLfoWave(config.wave, phase) * halfDepth).coerceIn(0f, 1f)
        out.add(AutomationPoint(beatOffset = beatOffset, valueNorm = v))
    }
    return out
}

@Composable
fun AutomationLfoControlPanel(
    clipLengthBeats: Float,
    bpm: Float,
    onApplyPoints: (List<AutomationPoint>) -> Unit,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    var cfg by remember { mutableStateOf(AutomationLfoConfig()) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .background(v.bgPanel)
            .border(1.dp, v.accentSecondary.copy(alpha = 0.55f), RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(4.dp)))
            .padding(6.dp)
            .testTag("auto_lfo_panel"),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LFO",
                fontFamily = v.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 9.sp,
                color = v.accentSecondary
            )
            AutomationLfoRateMode.entries.forEach { mode ->
                val sel = cfg.rateMode == mode
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) v.accentSecondary else v.bgSurface)
                        .border(1.dp, if (sel) v.accentSecondary else v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { cfg = cfg.copy(rateMode = mode) }
                        .padding(horizontal = 6.dp)
                        .testTag("auto_lfo_mode_${mode.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (sel) v.onAccentSecondary else v.textPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(v.accentPrimary)
                    .clickable {
                        onApplyPoints(generateLfoAutomationPoints(clipLengthBeats, bpm, cfg))
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("auto_lfo_apply_btn"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "APLICAR",
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 9.sp,
                    color = v.onAccentPrimary
                )
            }
        }

        // Waveform row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AutomationLfoWave.entries.forEach { w ->
                val sel = cfg.wave == w
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (sel) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { cfg = cfg.copy(wave = w) }
                        .padding(horizontal = 8.dp)
                        .testTag("auto_lfo_wave_${w.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = w.label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = if (sel) v.onAccentPrimary else v.textPrimary
                    )
                }
            }
        }

        if (cfg.rateMode == AutomationLfoRateMode.TEMPO_SYNC) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LFO_SYNC_OPTIONS.forEach { (beats, lbl) ->
                    val sel = abs(cfg.syncBeats - beats) < 0.01f
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) v.accentSecondary else v.bgSurface)
                            .border(1.dp, if (sel) v.accentSecondary else v.borderColor, RoundedCornerShape(4.dp))
                            .clickable { cfg = cfg.copy(syncBeats = beats) }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = lbl,
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = if (sel) v.onAccentSecondary else v.textPrimary
                        )
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "%.1f Hz".format(cfg.rateHz),
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 9.sp,
                    color = v.accentSecondary,
                    modifier = Modifier.width(44.dp)
                )
                Slider(
                    value = cfg.rateHz,
                    onValueChange = { cfg = cfg.copy(rateHz = it.coerceIn(0.1f, 20f)) },
                    valueRange = 0.1f..16f,
                    colors = SliderDefaults.colors(
                        thumbColor = v.accentSecondary,
                        activeTrackColor = v.accentSecondary
                    ),
                    modifier = Modifier.weight(1f).testTag("auto_lfo_hz_slider")
                )
            }
        }

        // Depth slider
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "AMP ${(cfg.depth * 100).toInt()}%",
                fontFamily = v.bodyFont,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = v.textSecondary,
                modifier = Modifier.width(52.dp)
            )
            Slider(
                value = cfg.depth,
                onValueChange = { cfg = cfg.copy(depth = it.coerceIn(0f, 1f)) },
                valueRange = 0.05f..1f,
                colors = SliderDefaults.colors(
                    thumbColor = v.accentPrimary,
                    activeTrackColor = v.accentPrimary
                ),
                modifier = Modifier.weight(1f).testTag("auto_lfo_depth_slider")
            )
        }
    }
}
