package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NativeEngine
import com.example.project.AutomationTargetType
import com.example.ui.theme.LocalPadForgeVisuals

/**
 * Global floating XYZ Dynamic Pad popup launched by long-pressing any slider or knob
 * across the entire app (Sampler, Mixer, FX, Synfonex).
 *
 * - X axis sweeps the target parameter directly across its full range (or fine window with Z).
 * - Y axis sweeps paired depth / secondary modulation (or vertical sensitivity / resonance).
 * - Z slider controls fine range / depth scale or direct Z expression.
 * - Live drags apply lock-free to the native audio engine and record automation when REC is armed.
 */
@Composable
fun XyzDynamicPadPopup(
    spec: AutomationTargetSpec,
    isRecording: Boolean,
    isPlaying: Boolean,
    onCreateAutoClip: (AutomationTargetSpec) -> Unit,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val autoRecorder = LocalAutomationRecorder.current
    val accent = Color(spec.colorHex)
    val corner = v.cornerRadiusDp.coerceAtLeast(6.dp)

    var padX by remember(spec) { mutableFloatStateOf(spec.currentNormalized()) }
    var padY by remember(spec) { mutableFloatStateOf(0.5f) }
    var padZ by remember(spec) { mutableFloatStateOf(1.0f) } // range depth / macro scale
    var holdOnRelease by remember(spec) { mutableStateOf(true) }
    var liveValue by remember(spec) { mutableFloatStateOf(spec.currentValue) }

    val originNorm = remember(spec) { spec.currentNormalized() }

    fun applyCoords(nx: Float, ny: Float, nz: Float) {
        val clampedX = nx.coerceIn(0f, 1f)
        val clampedY = ny.coerceIn(0f, 1f)
        val clampedZ = nz.coerceIn(0.05f, 1f)
        padX = clampedX
        padY = clampedY
        padZ = clampedZ

        // Z scales X excursion around center or full sweep when Z = 1.0
        val effectiveNorm = (originNorm + (clampedX - originNorm) * clampedZ).coerceIn(0f, 1f)
        val mapped = spec.minValue + effectiveNorm * (spec.maxValue - spec.minValue)
        liveValue = mapped
        applyAutomationSpecValue(spec, mapped, clampedY, clampedZ)
        if (isRecording) {
            autoRecorder?.invoke(spec.copy(currentValue = mapped))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.example.media.RegisterOverlayWindow()
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 360.dp)
                .clip(RoundedCornerShape(corner))
                .background(v.bgPopup)
                .border(1.dp, v.borderColor, RoundedCornerShape(corner))
                .padding(12.dp)
                .testTag("xyz_dynamic_pad_popup"),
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
                        text = "XYZ DYNAMIC PAD",
                        fontFamily = v.titleFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp,
                        color = accent,
                        maxLines = 1
                    )
                    Text(
                        text = spec.label,
                        fontFamily = v.bodyFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        color = v.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (isRecording) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(v.accentRecord.copy(alpha = 0.20f))
                            .border(1.dp, v.accentRecord, RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = if (isPlaying) "REC AUTO" else "ARMED",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Black,
                            color = v.accentRecord
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { onDismiss() }
                        .testTag("xyz_popup_close_btn")
                        .semantics { contentDescription = "Close XYZ Dynamic Pad" },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, tint = v.textPrimary, modifier = Modifier.size(18.dp))
                }
            }

            // Clean objective 2D XY surface
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.35f)
                    .clip(RoundedCornerShape(6.dp))
                    .background(v.bgSurface)
                    .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
                    .pointerInput(spec, isRecording, isPlaying, holdOnRelease) {
                        detectTapGestures { pos ->
                            val nx = (pos.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val ny = (1f - pos.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            applyCoords(nx, ny, padZ)
                        }
                    }
                    .pointerInput(spec, isRecording, isPlaying, holdOnRelease) {
                        detectDragGestures(
                            onDragEnd = {
                                if (!holdOnRelease) {
                                    applyCoords(originNorm, 0.5f, padZ)
                                }
                            },
                            onDragCancel = {
                                if (!holdOnRelease) {
                                    applyCoords(originNorm, 0.5f, padZ)
                                }
                            }
                        ) { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            val ny = (1f - change.position.y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            applyCoords(nx, ny, padZ)
                        }
                    }
                    .testTag("xyz_popup_surface")
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    for (i in 1..3) {
                        val gx = w * i / 4f
                        val gy = h * i / 4f
                        drawLine(v.borderColor.copy(alpha = 0.45f), Offset(gx, 0f), Offset(gx, h), 1f)
                        drawLine(v.borderColor.copy(alpha = 0.45f), Offset(0f, gy), Offset(w, gy), 1f)
                    }
                    val cx = padX * w
                    val cy = (1f - padY) * h
                    drawLine(accent.copy(alpha = 0.55f), Offset(cx, 0f), Offset(cx, h), 1.5f)
                    drawLine(accent.copy(alpha = 0.55f), Offset(0f, cy), Offset(w, cy), 1.5f)
                    drawCircle(accent.copy(alpha = 0.22f), radius = 14.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(accent, radius = 5.5.dp.toPx(), center = Offset(cx, cy))
                }
                Text(
                    text = "X ${(padX * 100).toInt()}%  Y ${(padY * 100).toInt()}%",
                    fontFamily = v.bodyFont,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = v.textSecondary,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                )
                Text(
                    text = "%.2f".format(liveValue),
                    fontFamily = v.bodyFont,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Black,
                    color = accent,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                )
            }

            // Z depth / expression slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Z DEPTH",
                    fontFamily = v.bodyFont,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = v.textSecondary
                )
                Slider(
                    value = padZ,
                    onValueChange = { applyCoords(padX, padY, it) },
                    valueRange = 0.05f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = accent,
                        activeTrackColor = accent,
                        inactiveTrackColor = v.borderColor
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(32.dp)
                        .testTag("xyz_popup_z_slider")
                )
                Text(
                    text = "${(padZ * 100).toInt()}%",
                    fontFamily = v.bodyFont,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }

            // Action strip: HOLD / RETURN, RESET, AUTO CLIP
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (holdOnRelease) accent.copy(alpha = 0.18f) else v.bgSurface)
                        .border(1.dp, if (holdOnRelease) accent else v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { holdOnRelease = !holdOnRelease }
                        .testTag("xyz_popup_hold_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (holdOnRelease) "HOLD" else "SPRING",
                        fontFamily = v.bodyFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (holdOnRelease) accent else v.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { applyCoords(originNorm, 0.5f, 1.0f) }
                        .testTag("xyz_popup_reset_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "RESET",
                        fontFamily = v.bodyFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = v.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1.3f)
                        .sizeIn(minHeight = 48.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(accent)
                        .clickable {
                            onDismiss()
                            onCreateAutoClip(spec.copy(currentValue = liveValue))
                        }
                        .testTag("xyz_popup_autoclip_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "AUTO CLIPE",
                        fontFamily = v.bodyFont,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Black,
                        color = v.onAccentPrimary
                    )
                }
            }
        }
    }
}

private fun applyAutomationSpecValue(
    spec: AutomationTargetSpec,
    value: Float,
    yNorm: Float,
    zNorm: Float
) {
    when (spec.targetType) {
        AutomationTargetType.GLOBAL_PARAM -> {
            if (spec.targetId >= 0) NativeEngine.setParam(spec.targetId, value)
        }
        AutomationTargetType.PAD_GAIN -> NativeEngine.setPadGain(spec.targetId, value)
        AutomationTargetType.PAD_PITCH -> NativeEngine.setPadPitch(spec.targetId, value)
        AutomationTargetType.PAD_PAN -> NativeEngine.setPadPan(spec.targetId, value)
        AutomationTargetType.MIXER_CH_VOL -> NativeEngine.setMixerChannelVolume(spec.targetId, value)
        AutomationTargetType.MIXER_CH_PAN -> NativeEngine.setMixerChannelPan(spec.targetId, value)
        AutomationTargetType.MIXER_SLOT_PARAM -> {
            NativeEngine.setMixerSlotParam(spec.targetId, spec.targetSubId, spec.targetParamId, value)
        }
        AutomationTargetType.TIMELINE_TRACK_GAIN -> NativeEngine.setTimelineTrackParam(spec.targetId, 0, value)
        AutomationTargetType.TIMELINE_TRACK_PITCH -> NativeEngine.setTimelineTrackParam(spec.targetId, 1, value)
        AutomationTargetType.TIMELINE_TRACK_PAN -> NativeEngine.setTimelineTrackParam(spec.targetId, 2, value)
        AutomationTargetType.SYNFONEX_PARAM -> {
            NativeEngine.setSynfonexParam(spec.targetId, spec.targetParamId, value)
            // Paired Y & Z expression on Synfonex filter cutoff & drive for tactile 3D feel
            if (spec.targetParamId != NativeEngine.SX_FILTER_CUTOFF) {
                NativeEngine.setSynfonexParam(spec.targetId, NativeEngine.SX_FILTER_CUTOFF, yNorm.coerceIn(0.05f, 1f))
            }
            if (spec.targetParamId != NativeEngine.SX_XYZ_Z) {
                NativeEngine.setSynfonexParam(spec.targetId, NativeEngine.SX_XYZ_Z, (1f - zNorm).coerceIn(0f, 1f))
            }
        }
    }
}
