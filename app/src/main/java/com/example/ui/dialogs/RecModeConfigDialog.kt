package com.example.ui.dialogs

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.example.media.InAppRecConfig
import com.example.media.InAppRecState
import com.example.media.RecCaptureEngine
import com.example.media.RecCodec
import com.example.media.RecResolutionPreset
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.xperiaSkeuomorphicBevel
import java.io.File
import java.util.Locale

@Composable
fun RecModeConfigDialog(
    config: InAppRecConfig,
    state: InAppRecState,
    onUpdateConfig: (InAppRecConfig) -> Unit,
    onToggleRecord: () -> Unit,
    onPickOutputFolder: () -> Unit = {},
    onClearOutputFolder: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val bridgeInfo = remember(state.isRecording, state.muxPacketsWritten) {
        NativeEngine.getRustBridgeInfo()
    }
    val rustLinked = remember { NativeEngine.isRustCoreLinked() }
    val activeAccent = if (state.isRecording) Color(0xFFFF3B30) else v.accentPrimary

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.example.media.RegisterOverlayWindow()
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 520.dp)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.14f)
                .border(1.5.dp, activeAccent, RoundedCornerShape(v.cornerRadiusDp))
                .padding(14.dp)
                .testTag("rec_mode_config_dialog")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (v.isWp8) "rec mode" else "REC MODE • VIDEO + MASTER",
                        color = v.textPrimary,
                        fontSize = if (v.isWp8) 20.sp else 14.sp,
                        fontWeight = if (v.isWp8) FontWeight.Light else FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                    Text(
                        text = "Zero-copy GPU Surface • Aspect ratio travado • Master PCM",
                        color = v.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = v.bodyFont
                    )
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.16f)
                        .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onDismiss() }
                        .testTag("rec_mode_close_btn")
                        .semantics { contentDescription = "Fechar Rec Mode" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("OK", color = v.accentPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live status & Rust bridge card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.10f)
                        .border(1.dp, activeAccent.copy(alpha = 0.55f), RoundedCornerShape(v.cornerRadiusDp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val elapsedSec = state.elapsedMs / 1000L
                    val mm = elapsedSec / 60L
                    val ss = elapsedSec % 60L
                    val usedMb = state.ringUsedBytes.toDouble() / (1024.0 * 1024.0)
                    val budgetMb = (state.ringBudgetBytes.toDouble() / (1024.0 * 1024.0)).coerceAtLeast(1.0)
                    Text(
                        text = when {
                            state.isRecording -> String.format(Locale.US, "GRAVANDO • %02d:%02d (%dx%d)", mm, ss, state.width, state.height)
                            state.isFinalizing -> "FINALIZANDO ARQUIVO MP4..."
                            else -> "PRONTO PARA GRAVAR"
                        },
                        color = if (state.isRecording) Color(0xFFFF5A52) else v.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                    Text(
                        text = String.format(
                            Locale.US,
                            "Frames: %d (drop %d) • Audio blks: %d (drop %d) • Ring: %.1f/%.0f MB",
                            state.framesPushed,
                            state.framesDropped,
                            state.audioBlocksPushed,
                            state.audioBlocksDropped,
                            usedMb,
                            budgetMb
                        ),
                        color = v.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = v.bodyFont
                    )
                    Text(
                        text = "Bridge: $bridgeInfo",
                        color = if (rustLinked) Color(0xFF4CD964) else v.accentSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = v.bodyFont
                    )
                    if (!rustLinked) {
                        Text(
                            text = "Crate Rust zampler-recorder (ABI v3) pronta em app/rust/. Este build usa paridade C++17 + MediaCodec/MediaMuxer até compilar libzampler_ffi.a com cargo-ndk.",
                            color = v.textSecondary,
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            fontFamily = v.bodyFont
                        )
                    }
                    val savedDisplay = state.lastSavedLocation ?: state.lastOutputPath?.let { File(it).name }
                    savedDisplay?.let { loc ->
                        Text(
                            text = "Salvo em: $loc",
                            color = v.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = v.bodyFont,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    state.errorMessage?.let { err ->
                        Text(
                            text = err,
                            color = Color(0xFFFF5A52),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = v.bodyFont
                        )
                    }
                }

                // Capture Engine (GPU zero-copy w/ ALL pop-ups vs App-Only fallback)
                RecOptionSection(title = "MOTOR DE CAPTURA") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        RecCaptureEngine.entries.forEach { engine ->
                            RecChip(
                                label = engine.label,
                                selected = config.captureEngine == engine,
                                enabled = !state.isRecording,
                                testTag = "rec_engine_${engine.name.lowercase()}",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(captureEngine = engine)) }
                            )
                        }
                    }
                    Text(
                        text = config.captureEngine.subtitle,
                        color = v.textSecondary,
                        fontSize = 9.sp,
                        lineHeight = 12.sp,
                        fontFamily = v.bodyFont
                    )
                }

                // FPS
                RecOptionSection(title = "TAXAS DE QUADROS (FPS)") {
                    val fpsOptions = listOf(24, 30, 48, 60)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        fpsOptions.forEach { fps ->
                            RecChip(
                                label = "${fps}",
                                selected = config.fps == fps,
                                enabled = !state.isRecording,
                                testTag = "rec_fps_$fps",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(fps = fps)) }
                            )
                        }
                    }
                }

                // Resolution
                RecOptionSection(title = "RESOLUÇÃO") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        RecResolutionPreset.entries.forEach { preset ->
                            RecChip(
                                label = preset.label,
                                selected = config.resolution == preset,
                                enabled = !state.isRecording,
                                testTag = "rec_res_${preset.name.lowercase()}",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(resolution = preset)) }
                            )
                        }
                    }
                }

                // Codec
                RecOptionSection(title = "CODEC DE VÍDEO") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        RecCodec.entries.forEach { codec ->
                            RecChip(
                                label = codec.label,
                                selected = config.codec == codec,
                                enabled = !state.isRecording,
                                testTag = "rec_codec_${codec.name.lowercase()}",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(codec = codec)) }
                            )
                        }
                    }
                }

                // Bitrate
                RecOptionSection(title = "BITRATE (Mbps)") {
                    val options = listOf(4, 8, 12, 20, 32)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        options.forEach { mbps ->
                            RecChip(
                                label = "$mbps",
                                selected = config.bitrateMbps == mbps,
                                enabled = !state.isRecording,
                                testTag = "rec_bitrate_$mbps",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(bitrateMbps = mbps)) }
                            )
                        }
                    }
                }

                // Ring Buffer
                RecOptionSection(title = "RING BUFFER (MB • DESCARTA FRAME ANTIGO, NUNCA TRAVA ÁUDIO)") {
                    val options = listOf(32, 64, 128, 192)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        options.forEach { mb ->
                            RecChip(
                                label = "${mb}MB",
                                selected = config.ringMb == mb,
                                enabled = !state.isRecording,
                                testTag = "rec_ring_$mb",
                                modifier = Modifier.weight(1f),
                                onClick = { onUpdateConfig(config.copy(ringMb = mb)) }
                            )
                        }
                    }
                }

                // Local Android Save Folder
                RecOptionSection(title = "LOCAL DE SALVAMENTO (ANDROID)") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.bgSurface)
                                .border(
                                    width = 1.dp,
                                    color = if (!config.outputDirLabel.isNullOrBlank()) v.accentPrimary else v.borderColor,
                                    shape = RoundedCornerShape(v.cornerRadiusDp)
                                )
                                .clickable(enabled = !state.isRecording) { onPickOutputFolder() }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("rec_pick_folder_btn")
                                .semantics {
                                    contentDescription = "Escolher pasta local no Android para salvar gravações MP4"
                                },
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(
                                    text = config.displaySaveLocation(),
                                    color = if (!config.outputDirLabel.isNullOrBlank()) v.accentPrimary else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.bodyFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (!config.outputDirLabel.isNullOrBlank()) {
                                        "Pasta personalizada • Toque para alterar"
                                    } else {
                                        "Toque para escolher outra pasta no Android"
                                    },
                                    color = v.textSecondary,
                                    fontSize = 9.sp,
                                    fontFamily = v.bodyFont,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        if (!config.outputDirLabel.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(v.bgSurface)
                                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable(enabled = !state.isRecording) { onClearOutputFolder() }
                                    .padding(horizontal = 8.dp)
                                    .testTag("rec_clear_folder_btn")
                                    .semantics { contentDescription = "Voltar para pasta padrão Movies/Zampler" },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("X", color = Color(0xFFFF5A52), fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                // Resolution info note (aspect lock explanation)
                Text(
                    text = "A resolução mantém a proporção real da tela (sem amassar em 20:9/21:9 em 1080p ou NATIVO). Modo GPU grava todos os pop-ups de plugins em 60 FPS.",
                    color = v.textSecondary,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontFamily = v.bodyFont
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Primary Start / Stop CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(if (state.isRecording) Color(0xCCFF3B30) else v.accentPrimary)
                    .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.18f)
                    .clickable(enabled = !state.isFinalizing) { onToggleRecord() }
                    .testTag("rec_mode_primary_toggle_btn")
                    .semantics {
                        contentDescription = if (state.isRecording) "Parar gravação MP4" else "Iniciar gravação MP4"
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        state.isFinalizing -> "FINALIZANDO..."
                        state.isRecording -> "PARAR E SALVAR MP4"
                        else -> "INICIAR GRAVAÇÃO (${config.sanitizedFps} FPS • ${config.resolution.label})"
                    },
                    color = if (state.isRecording) Color.White else Color.Black,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = v.titleFont
                )
            }
        }
    }
}

@Composable
private fun RecOptionSection(
    title: String,
    content: @Composable () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = title,
            color = v.textSecondary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = v.titleFont
        )
        content()
    }
}

@Composable
private fun RecChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (selected) v.accentPrimary.copy(alpha = 0.24f) else v.bgSurface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) v.accentPrimary else v.borderColor,
                shape = RoundedCornerShape(v.cornerRadiusDp)
            )
            .clickable(enabled = enabled) { onClick() }
            .testTag(testTag)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) v.accentPrimary else v.textPrimary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontFamily = v.bodyFont
        )
    }
}
