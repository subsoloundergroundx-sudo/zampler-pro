package com.example.ui.dialogs

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.NativeEngine
import com.example.audio.AudioDecoder
import com.example.audio.ConsolidationMode
import com.example.audio.MasterTimelineCommitter
import com.example.browser.MediaFolderStore
import com.example.notifications.RenderNotificationHelper
import com.example.ui.components.WindowsRenderProgressDialog
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RenderExportDialog(
    defaultTitle: String,
    activePatternIndex: Int,
    hasTimelineArrangement: Boolean,
    isPreviewPlaying: Boolean,
    onStopPreview: () -> Unit,
    onPlayRenderedPreview: (File) -> Unit,
    onSaveToDeviceSaf: (File, String, String) -> Unit,
    selectedPadLabel: String = "PAD 1",
    onConsolidateToSelectedPad: ((ConsolidationMode) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var renderMode by remember {
        mutableIntStateOf(
            if (hasTimelineArrangement) NativeEngine.RENDER_MODE_TIMELINE
            else NativeEngine.RENDER_MODE_PATTERN
        )
    }
    var format by remember { mutableIntStateOf(NativeEngine.RENDER_FMT_WAV16) }
    var targetSampleRate by remember { mutableIntStateOf(48000) }
    var interpolationMode by remember { mutableIntStateOf(NativeEngine.INTERP_SINC512) }
    var oversampleFactor by remember { mutableIntStateOf(1) }
    var tailMode by remember { mutableIntStateOf(NativeEngine.TAIL_LEAVE) }
    var ditherEnabled by remember { mutableStateOf(true) }
    var repeatCount by remember { mutableIntStateOf(1) }
    var tailSeconds by remember { mutableFloatStateOf(2.0f) }
    var normalize by remember { mutableStateOf(true) }
    var includeMasterFx by remember { mutableStateOf(true) }
    var consolidationMode by remember { mutableStateOf(ConsolidationMode.WITH_FX) }
    var fileBaseName by remember {
        mutableStateOf(
            defaultTitle.ifBlank { "PadForge_Mix" }.replace(Regex("[^A-Za-z0-9_\\-]"), "_")
        )
    }

    var isRendering by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var elapsedSeconds by remember { mutableIntStateOf(0) }
    var activeRenderFileName by remember { mutableStateOf("") }
    var renderedFile by remember { mutableStateOf<File?>(null) }
    var statusText by remember { mutableStateOf("") }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val ext = when (format) {
        NativeEngine.RENDER_FMT_MP3_320, NativeEngine.RENDER_FMT_MP3_192, NativeEngine.RENDER_FMT_MP3_128 -> "mp3"
        else -> "wav"
    }
    val formatLabel = when (format) {
        NativeEngine.RENDER_FMT_WAV24 -> "WAV 24-bit"
        NativeEngine.RENDER_FMT_WAV32F -> "WAV 32-bit Float"
        NativeEngine.RENDER_FMT_MP3_320 -> "MP3 320 kbps"
        NativeEngine.RENDER_FMT_MP3_192 -> "MP3 192 kbps"
        NativeEngine.RENDER_FMT_MP3_128 -> "MP3 128 kbps"
        else -> "WAV 16-bit"
    }
    val mimeType = if (ext == "mp3") "audio/mpeg" else "audio/wav"

    LaunchedEffect(isRendering) {
        if (isRendering) {
            val startMs = System.currentTimeMillis()
            while (isRendering) {
                progress = NativeEngine.getRenderProgress().coerceIn(0f, 1f)
                elapsedSeconds = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                delay(50)
            }
        }
    }

    if (isRendering) {
        val stageText = when {
            progress < 0.78f -> "Mixando áudio e efeitos (${targetSampleRate / 1000.0} kHz)..."
            progress < 0.85f -> "Normalizando true-peak e headroom..."
            ext == "mp3" -> "Codificando MP3 em alta fidelidade..."
            else -> "Gravando arquivo WAV..."
        }
        WindowsRenderProgressDialog(
            fileName = activeRenderFileName.ifBlank { "${fileBaseName}.$ext" },
            formatLabel = formatLabel,
            stageLabel = stageText,
            progress = progress,
            elapsedSeconds = elapsedSeconds,
            onCancel = { NativeEngine.cancelOfflineRender() }
        )
    }

    Dialog(
        onDismissRequest = { if (!isRendering) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .heightIn(max = 660.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPrimary)
                .border(1.5.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                .padding(14.dp)
                .testTag("render_export_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (v.isWp8) "export & render" else "EXPORT / RENDER AUDIO",
                        color = v.textPrimary,
                        fontSize = if (v.isWp8) 20.sp else 14.sp,
                        fontWeight = if (v.isWp8) FontWeight.Light else FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                    Text(
                        text = "Offline mixdown • Timeline Song or Active Pattern",
                        color = v.accentPrimary,
                        fontSize = 10.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable(enabled = !isRendering) { onDismiss() }
                        .testTag("render_close_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close", tint = v.textPrimary)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // File name
                OutlinedTextField(
                    value = fileBaseName,
                    onValueChange = { fileBaseName = it.take(40) },
                    label = { Text("Export file name (.$ext)", fontSize = 11.sp) },
                    singleLine = true,
                    enabled = !isRendering,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = v.accentPrimary,
                        unfocusedBorderColor = v.borderColor,
                        focusedTextColor = v.textPrimary,
                        unfocusedTextColor = v.textPrimary,
                        focusedContainerColor = v.bgPanel,
                        unfocusedContainerColor = v.bgPanel
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("render_filename_input")
                )

                // Source: Timeline Song vs Active Pattern
                Text("SOURCE", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RenderOptionTile(
                        title = "ENTIRE SONG",
                        subtitle = "Timeline playlist + tracks + FX",
                        selected = renderMode == NativeEngine.RENDER_MODE_TIMELINE,
                        enabled = !isRendering,
                        modifier = Modifier.weight(1f).testTag("render_mode_timeline"),
                        onClick = { renderMode = NativeEngine.RENDER_MODE_TIMELINE }
                    )
                    RenderOptionTile(
                        title = "PATTERN P${activePatternIndex + 1}",
                        subtitle = "Active loop pattern only",
                        selected = renderMode == NativeEngine.RENDER_MODE_PATTERN,
                        enabled = !isRendering,
                        modifier = Modifier.weight(1f).testTag("render_mode_pattern"),
                        onClick = { renderMode = NativeEngine.RENDER_MODE_PATTERN }
                    )
                }

                if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                    Text("CONSOLIDATION (PATTERN)", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RenderOptionTile(
                            title = "RAW (SEM FX)",
                            subtitle = "Dry pad playback • No inserts/sends",
                            selected = consolidationMode == ConsolidationMode.RAW,
                            enabled = !isRendering,
                            modifier = Modifier.weight(1f).testTag("render_pat_mode_raw"),
                            onClick = { consolidationMode = ConsolidationMode.RAW }
                        )
                        RenderOptionTile(
                            title = "WITH FX",
                            subtitle = "Includes EQ, inserts & sends",
                            selected = consolidationMode == ConsolidationMode.WITH_FX,
                            enabled = !isRendering,
                            modifier = Modifier.weight(1f).testTag("render_pat_mode_fx"),
                            onClick = { consolidationMode = ConsolidationMode.WITH_FX }
                        )
                    }
                    if (onConsolidateToSelectedPad != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.bgSurface)
                                .border(1.5.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                                .clickable(enabled = !isRendering) {
                                    onConsolidateToSelectedPad(consolidationMode)
                                    onDismiss()
                                }
                                .testTag("render_consolidate_pad_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "CONSOLIDATE P${activePatternIndex + 1} (${consolidationMode.name}) -> $selectedPadLabel",
                                color = v.accentSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }

                // Format: WAV 16 / WAV 24 / WAV 32f / MP3 320 / MP3 192 / MP3 128
                Text("FORMAT", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            NativeEngine.RENDER_FMT_WAV16 to "WAV 16",
                            NativeEngine.RENDER_FMT_WAV24 to "WAV 24",
                            NativeEngine.RENDER_FMT_WAV32F to "WAV 32f"
                        ).forEach { (fmtId, label) ->
                            val sel = format == fmtId
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (sel) v.accentPrimary else v.bgSurface)
                                    .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable(enabled = !isRendering) { format = fmtId }
                                    .testTag("render_fmt_$fmtId"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) Color.White else v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            NativeEngine.RENDER_FMT_MP3_320 to "MP3 320",
                            NativeEngine.RENDER_FMT_MP3_192 to "MP3 192",
                            NativeEngine.RENDER_FMT_MP3_128 to "MP3 128"
                        ).forEach { (fmtId, label) ->
                            val sel = format == fmtId
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (sel) v.accentPrimary else v.bgSurface)
                                    .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable(enabled = !isRendering) { format = fmtId }
                                    .testTag("render_fmt_$fmtId"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = if (sel) Color.White else v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Sample Rate & Resampling (512-pt Sinc / Hermite / Oversampling)
                Text("QUALITY (${targetSampleRate / 1000.0}kHz • ${if (interpolationMode == NativeEngine.INTERP_SINC512) "512-pt Sinc" else if (interpolationMode == NativeEngine.INTERP_SINC64) "64-pt Sinc" else "Hermite"} • ${oversampleFactor}x)", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(44100 to "44.1k", 48000 to "48k", 96000 to "96k").forEach { (sr, lbl) ->
                        val sel = targetSampleRate == sr
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(if (sel) v.accentSecondary else v.bgSurface)
                                .border(1.dp, if (sel) v.accentSecondary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                .clickable(enabled = !isRendering) { targetSampleRate = sr },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (sel) Color.White else v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    listOf(NativeEngine.INTERP_HERMITE6 to "6pt", NativeEngine.INTERP_SINC512 to "512pt").forEach { (iq, lbl) ->
                        val sel = interpolationMode == iq
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(if (sel) v.accentPrimary else v.bgSurface)
                                .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                .clickable(enabled = !isRendering) { interpolationMode = iq },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (sel) Color.White else v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Loop Repeats + Tail Ring-out
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("REPEATS", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(1, 2, 4).forEach { r ->
                                val sel = repeatCount == r
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (sel) v.accentPrimary else v.bgSurface)
                                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable(enabled = !isRendering) { repeatCount = r },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${r}x", color = if (sel) Color.White else v.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("FX TAIL", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0f to "0s", 2f to "2s", 4f to "4s").forEach { (sec, label) ->
                                val sel = tailSeconds == sec
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (sel) v.accentPrimary else v.bgSurface)
                                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable(enabled = !isRendering) { tailSeconds = sec },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = if (sel) Color.White else v.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Toggles: Normalize & Master FX
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgSurface)
                            .border(1.dp, if (normalize) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable(enabled = !isRendering) { normalize = !normalize }
                            .padding(horizontal = 10.dp)
                            .testTag("render_normalize_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("NORMALIZE", color = v.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Switch(checked = normalize, onCheckedChange = if (!isRendering) { { normalize = it } } else null)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgSurface)
                            .border(1.dp, if (includeMasterFx) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable(enabled = !isRendering) { includeMasterFx = !includeMasterFx }
                            .padding(horizontal = 10.dp)
                            .testTag("render_masterfx_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("MASTER FX", color = v.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Switch(checked = includeMasterFx, onCheckedChange = if (!isRendering) { { includeMasterFx = it } } else null)
                    }
                }

                if (isRendering || statusText.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgPanel)
                            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isRendering) "RENDERING... ${(progress * 100).toInt()}%" else statusText,
                            color = v.accentPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isRendering) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth().height(6.dp),
                                color = v.accentPrimary,
                                trackColor = v.borderColor
                            )
                        }
                    }
                }
            }

            // Action Footer
            val outReady = renderedFile
            if (outReady != null && outReady.exists() && !isRendering) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (isPreviewPlaying) v.accentRecord else v.bgSurface)
                            .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                            .clickable {
                                if (isPreviewPlaying) onStopPreview() else onPlayRenderedPreview(outReady)
                            }
                            .testTag("render_preview_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                            contentDescription = "Preview Mix",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(if (isPreviewPlaying) "STOP" else "LISTEN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.accentSecondary)
                            .clickable { onSaveToDeviceSaf(outReady, outReady.name, mimeType) }
                            .testTag("render_save_saf_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "Save Copy", tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("SAVE COPY...", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isRendering) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.accentRecord)
                            .clickable { NativeEngine.cancelOfflineRender() }
                            .testTag("render_cancel_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("CANCEL RENDER", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.accentPrimary)
                            .clickable {
                                val exportsDir = MediaFolderStore.getExportsDir(context)
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                val safeName = fileBaseName.ifBlank { "PadForge_Mix" }
                                val outBase = if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                                    MasterTimelineCommitter.patternExportBaseName(safeName, consolidationMode)
                                } else {
                                    safeName
                                }
                                val target = File(exportsDir, "${outBase}_$stamp.$ext")
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                    !RenderNotificationHelper.hasNotificationPermission(context)
                                ) {
                                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                                activeRenderFileName = target.name
                                elapsedSeconds = 0
                                renderedFile = null
                                isRendering = true
                                progress = 0f
                                statusText = ""
                                scope.launch {
                                    val ok = withContext(Dispatchers.IO) {
                                        if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                                            val opts = MasterTimelineCommitter.resolveConsolidationOptions(consolidationMode)
                                            NativeEngine.renderPatternToFile(
                                                slotIdx = activePatternIndex,
                                                filePath = target.absolutePath,
                                                format = format,
                                                includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                                                includeMasterFx = opts.includeMasterFx,
                                                targetSampleRate = targetSampleRate,
                                                interpolationMode = interpolationMode,
                                                oversampleFactor = oversampleFactor,
                                                tailSeconds = if (tailMode == NativeEngine.TAIL_CUT) 0f else tailSeconds,
                                                ditherEnabled = ditherEnabled,
                                                normalize = normalize,
                                                repeatCount = repeatCount
                                            )
                                        } else {
                                            NativeEngine.renderOfflineToFileEx(
                                                filePath = target.absolutePath,
                                                mode = renderMode,
                                                format = format,
                                                targetSampleRate = targetSampleRate,
                                                interpolationMode = interpolationMode,
                                                oversampleFactor = oversampleFactor,
                                                tailMode = tailMode,
                                                tailSeconds = tailSeconds,
                                                ditherEnabled = ditherEnabled,
                                                normalize = normalize,
                                                includeMasterFx = includeMasterFx,
                                                repeatCount = repeatCount
                                            )
                                        }
                                    }
                                    isRendering = false
                                    if (ok && target.exists()) {
                                        renderedFile = target
                                        val sizeStr = MediaFolderStore.formatSize(target.length())
                                        statusText = "Saved in Exports/${target.name} ($sizeStr)"
                                        RenderNotificationHelper.postRenderComplete(
                                            context = context,
                                            fileName = target.name,
                                            sizeLabel = sizeStr,
                                            formatLabel = formatLabel
                                        )
                                    } else {
                                        statusText = "Nothing to render (add notes or audio to timeline/pattern)."
                                    }
                                }
                            }
                            .testTag("render_start_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "RENDER ${ext.uppercase()}",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = v.titleFont
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderOptionTile(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (selected) v.accentPrimary.copy(alpha = 0.22f) else v.bgSurface)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) v.accentPrimary else v.borderColor,
                RoundedCornerShape(v.cornerRadiusDp)
            )
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            color = if (selected) v.accentPrimary else v.textPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Text(
            text = subtitle,
            color = v.textSecondary,
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
