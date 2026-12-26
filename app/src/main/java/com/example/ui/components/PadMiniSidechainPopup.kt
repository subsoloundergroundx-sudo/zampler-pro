package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NativeEngine
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/**
 * Compact per-pad Mini Sidechain popup:
 * - Multi-source pad routing (64-bit bitmask: many-to-one, one-to-many, one-to-one).
 * - DUCK (gain reduction + release ms)
 * - MASK (dynamic upper-mid masking dip driven by source envelope)
 * - ADAPT (Gullfoss-style adaptive tonal balance tilt EQ)
 */
@Composable
fun PadMiniSidechainPopup(
    targetPadIndex: Int,
    onStateChanged: () -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val corner = v.cornerRadiusDp.coerceAtLeast(6.dp)
    val bankLabels = listOf("A", "B", "C", "D")

    var viewBank by remember(targetPadIndex) { mutableIntStateOf((targetPadIndex / 16).coerceIn(0, 3)) }
    var srcMask by remember(targetPadIndex) { mutableLongStateOf(NativeEngine.getPadSidechainMask(targetPadIndex)) }
    val initParams = remember(targetPadIndex) { NativeEngine.getPadSidechainParams(targetPadIndex) }
    var duckAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(0) { 0f }) }
    var releaseMs by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(1) { 120f }.coerceIn(15f, 600f)) }
    var maskAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(2) { 0f }) }
    var adaptAmt by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(3) { 0f }) }
    var liveGr by remember(targetPadIndex) { mutableFloatStateOf(initParams.getOrElse(4) { 0f }) }

    LaunchedEffect(targetPadIndex) {
        while (isActive) {
            liveGr = NativeEngine.getPadSidechainGr(targetPadIndex).coerceIn(0f, 1f)
            delay(50L)
        }
    }

    fun pushParams() {
        NativeEngine.setPadSidechainParams(targetPadIndex, duckAmt, releaseMs, maskAmt, adaptAmt)
        onStateChanged()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 290.dp, max = 360.dp)
                .clip(RoundedCornerShape(corner))
                .background(v.bgPopup)
                .border(1.dp, v.borderColor, RoundedCornerShape(corner))
                .padding(12.dp)
                .testTag("pad_mini_sidechain_popup"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MINI SIDECHAIN • PAD %02d".format(targetPadIndex + 1),
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        color = v.accentPrimary
                    )
                    Text(
                        text = "Select one or more trigger pads",
                        fontFamily = v.bodyFont,
                        fontSize = 9.sp,
                        color = v.textSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 40.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable {
                            for (p in 0 until 64) {
                                if ((srcMask and (1L shl p)) != 0L) {
                                    NativeEngine.setPadSidechainSource(targetPadIndex, p, false)
                                }
                            }
                            srcMask = 0L
                            onStateChanged()
                        }
                        .padding(horizontal = 8.dp)
                        .testTag("pad_sc_clear_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("CLR", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = v.textSecondary)
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { onDismiss() }
                        .testTag("pad_sc_close_btn")
                        .semantics { contentDescription = "Close mini sidechain" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = v.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Live Gain Reduction Bar
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("GR METER", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = v.textSecondary)
                    Text("-${(liveGr * 24f).roundToInt()} dB", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = v.accentPrimary)
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(3.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(liveGr.coerceIn(0f, 1f))
                            .height(8.dp)
                            .background(v.accentPrimary)
                    )
                }
            }

            // Bank Tabs (A/B/C/D)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                bankLabels.forEachIndexed { bIdx, bLabel ->
                    val sel = viewBank == bIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (sel) v.accentPrimary else v.bgSurface)
                            .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(4.dp))
                            .clickable { viewBank = bIdx }
                            .testTag("pad_sc_bank_$bIdx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "BANK $bLabel",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (sel) v.onAccentPrimary else v.textSecondary
                        )
                    }
                }
            }

            // 4x4 Multi-Source Trigger Pad Toggle Grid
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                for (row in 0 until 4) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (col in 0 until 4) {
                            val padIdx = viewBank * 16 + row * 4 + col
                            val isSelf = padIdx == targetPadIndex
                            val isSrc = (srcMask and (1L shl padIdx)) != 0L
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minHeight = 40.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(
                                        when {
                                            isSelf -> v.bgPrimary
                                            isSrc -> v.accentPrimary
                                            else -> v.bgSurface
                                        }
                                    )
                                    .border(
                                        1.dp,
                                        if (isSrc) v.accentPrimary else v.borderColor,
                                        RoundedCornerShape(4.dp)
                                    )
                                    .clickable(enabled = !isSelf) {
                                        val next = !isSrc
                                        NativeEngine.setPadSidechainSource(targetPadIndex, padIdx, next)
                                        srcMask = if (next) (srcMask or (1L shl padIdx)) else (srcMask and (1L shl padIdx).inv())
                                        onStateChanged()
                                    }
                                    .testTag("pad_sc_src_$padIdx"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isSelf) "SELF" else "P${padIdx + 1}",
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelf -> v.textSecondary.copy(alpha = 0.4f)
                                        isSrc -> v.onAccentPrimary
                                        else -> v.textPrimary
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // DUCK / RELEASE / MASK / ADAPT sliders
            ScSliderRow("DUCK", duckAmt, 0f..1f, "${(duckAmt * 100).roundToInt()}%", v.accentPrimary, "pad_sc_duck") {
                duckAmt = it; pushParams()
            }
            ScSliderRow("REL", releaseMs, 15f..600f, "${releaseMs.roundToInt()}ms", v.accentPrimary, "pad_sc_rel") {
                releaseMs = it; pushParams()
            }
            ScSliderRow("MASK", maskAmt, 0f..1f, "${(maskAmt * 100).roundToInt()}%", v.accentSecondary, "pad_sc_mask") {
                maskAmt = it; pushParams()
            }
            ScSliderRow("ADAPT", adaptAmt, 0f..1f, "${(adaptAmt * 100).roundToInt()}%", Color(0xFF22C55E), "pad_sc_adapt") {
                adaptAmt = it; pushParams()
            }
        }
    }
}

@Composable
private fun ScSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    accent: Color,
    testTag: String,
    onChange: (Float) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = v.textSecondary,
            modifier = Modifier.widthIn(min = 38.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = v.borderColor
            ),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
                .testTag(testTag)
        )
        Text(
            text = readout,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            modifier = Modifier.widthIn(min = 40.dp)
        )
    }
}
