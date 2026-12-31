package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.audio.BpmAnalysisResult
import com.example.audio.SmartBpmAnalyzer
import com.example.ui.theme.LocalPadForgeVisuals

data class PendingSmartBpmFit(
    val trackIndex: Int,
    val clipName: String,
    val analysis: BpmAnalysisResult
)

/**
 * Fluid Smart BPM Fit popup shown when placing an acapella, vocal, or audio loop on the Timeline.
 * Strictly inherits colors and typography from LocalPadForgeVisuals.current.
 */
@Composable
fun SmartBpmFitDialog(
    pending: PendingSmartBpmFit,
    projectBpm: Float,
    onFitClipToProject: (sourceBpm: Float) -> Unit,
    onSetProjectToClip: (detectedBpm: Float) -> Unit,
    onKeepRaw: () -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val initialSelected = remember(pending.trackIndex, pending.analysis.bpm, projectBpm) {
        if (pending.analysis.isVocalLike) {
            SmartBpmAnalyzer.bestOctaveMatch(pending.analysis.bpm, projectBpm)
        } else {
            pending.analysis.bpm
        }
    }
    var selectedBpm by remember(pending.trackIndex, initialSelected) { mutableFloatStateOf(initialSelected) }
    val halfBpm = remember(pending.analysis.bpm) { SmartBpmAnalyzer.halfTime(pending.analysis.bpm) }
    val doubleBpm = remember(pending.analysis.bpm) { SmartBpmAnalyzer.doubleTime(pending.analysis.bpm) }
    val confidencePct = (pending.analysis.confidence * 100f).toInt().coerceIn(5, 99)
    val stretchPct = ((projectBpm / selectedBpm.coerceAtLeast(10f)) * 100f).toInt()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = v.bgPopup,
        modifier = Modifier.testTag("smart_bpm_fit_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp.coerceAtLeast(6.dp)))
                        .background(
                            if (pending.analysis.isVocalLike) v.accentSecondary.copy(alpha = 0.22f)
                            else v.accentPrimary.copy(alpha = 0.22f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (pending.analysis.isVocalLike) Icons.Default.Mic else Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (pending.analysis.isVocalLike) v.accentSecondary else v.accentPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pending.analysis.isVocalLike) "SMART BPM • ACAPELLA / VOZ" else "SMART BPM • AUDIO",
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 12.sp,
                        color = if (pending.analysis.isVocalLike) v.accentSecondary else v.accentPrimary
                    )
                    Text(
                        text = pending.clipName,
                        fontFamily = v.bodyFont,
                        fontSize = 10.sp,
                        color = v.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Detected BPM readout + confidence
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgPanelDeep)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "DETECTADO ($confidencePct% conf.)",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = v.textSecondary
                        )
                        Text(
                            text = "%.1f BPM".format(selectedBpm),
                            fontFamily = v.titleFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            color = v.textPrimary
                        )
                        val stabPct = (pending.analysis.stability * 100f).toInt().coerceIn(0, 99)
                        Text(
                            text = "1.1 @ %.2fs • Stab %d%%".format(pending.analysis.phaseOffsetSec, stabPct),
                            fontFamily = v.bodyFont,
                            fontSize = 8.sp,
                            color = v.accentSecondary.copy(alpha = 0.85f)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "PROJETO",
                            fontFamily = v.bodyFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = v.textSecondary
                        )
                        Text(
                            text = "%.1f BPM".format(projectBpm),
                            fontFamily = v.titleFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 15.sp,
                            color = v.accentPrimary
                        )
                    }
                }

                // Octave correction chips (½x | 1x | 2x)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "½× %.0f".format(halfBpm) to halfBpm,
                        "1× %.0f".format(pending.analysis.bpm) to pending.analysis.bpm,
                        "2× %.0f".format(doubleBpm) to doubleBpm
                    ).forEach { (label, bpmVal) ->
                        val isSel = kotlin.math.abs(selectedBpm - bpmVal) < 0.25f
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) v.accentPrimary else v.bgPanelDeep)
                                .border(
                                    1.dp,
                                    if (isSel) v.textPrimary else v.borderColor,
                                    RoundedCornerShape(6.dp)
                                )
                                .clickable { selectedBpm = bpmVal }
                                .testTag("smart_bpm_opt_${label.take(2)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontFamily = v.bodyFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = if (isSel) v.onAccentPrimary else v.textPrimary
                            )
                        }
                    }
                }

                // Primary action: Fit clip smoothly to Project BPM
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.accentPrimary)
                        .clickable { onFitClipToProject(selectedBpm) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("smart_bpm_fit_project_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ENCAIXAR NO PROJETO (%.0f BPM • %d%%)".format(projectBpm, stretchPct),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        color = v.onAccentPrimary
                    )
                }

                // Secondary action: Set Project BPM to match clip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.accentSecondary.copy(alpha = 0.2f))
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(6.dp))
                        .clickable { onSetProjectToClip(selectedBpm) }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("smart_bpm_set_project_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AJUSTAR PROJETO -> %.1f BPM".format(selectedBpm),
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = v.accentSecondary
                    )
                }

                // Raw option
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(v.bgPanelDeep)
                        .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                        .clickable { onKeepRaw() }
                        .testTag("smart_bpm_raw_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "MANTER ORIGINAL (SEM STRETCH)",
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = v.textSecondary
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("FECHAR", color = v.textSecondary, fontFamily = v.bodyFont, fontWeight = FontWeight.Bold)
            }
        }
    )
}
