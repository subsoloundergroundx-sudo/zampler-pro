package com.example.ui.components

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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.NativeEngine
import com.example.audio.ConsolidationMode
import com.example.audio.MasterTimelineCommitter
import com.example.browser.MediaFolderStore
import com.example.notifications.RenderNotificationHelper
import com.example.project.ProjectManager
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.BgScaleMode
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.MaterialYouSeed
import com.example.ui.theme.Wp8Accent
import com.example.ui.theme.xperiaSkeuomorphicBevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DawWorkbenchSection(val label: String) {
    ALL("ALL"),
    RENDER("MIXDOWN"),
    AUDIO("AUDIO"),
    LAYOUT("LAYOUT")
}

@Composable
fun StudioMixdownTab(
    defaultTitle: String,
    activePatternIndex: Int,
    hasTimelineArrangement: Boolean,
    isPreviewPlaying: Boolean,
    activePreviewName: String?,
    onStopPreview: () -> Unit,
    onPlayRenderedPreview: (File) -> Unit,
    onSaveToDeviceSaf: (File, String, String) -> Unit,
    audioRouteLabel: String,
    sampleRateHz: Int,
    bufferSizeFrames: Int,
    latencyMillis: Float,
    xRunCount: Int,
    cpuLoad: Float,
    liveOversampling: Int,
    fixedVelocity: Float,
    onApplyAudioConfig: (sampleRate: Int, framesPerBurst: Int) -> Unit,
    onSetLiveOversampling: (Int) -> Unit,
    onChangeFixedVelocity: (Float) -> Unit,
    currentTheme: AppThemeStyle,
    currentWp8Accent: Wp8Accent,
    liveTilesEnabled: Boolean,
    isLayoutEditMode: Boolean,
    isEditorOnTopPortrait: Boolean,
    onSelectTheme: (AppThemeStyle) -> Unit,
    onSelectWp8Accent: (Wp8Accent) -> Unit,
    onToggleLiveTiles: (Boolean) -> Unit,
    onToggleLayoutEditMode: (Boolean) -> Unit,
    onSwapSamplePortraitOrder: () -> Unit,
    onResetLayoutDefaults: () -> Unit,
    bgImagePath: String? = null,
    bgScaleMode: BgScaleMode = BgScaleMode.CROP,
    bgDimAlpha: Float = 0.58f,
    onPickWallpaper: () -> Unit = {},
    onSelectBgScaleMode: (BgScaleMode) -> Unit = {},
    onChangeBgDimAlpha: (Float) -> Unit = {},
    onClearWallpaper: () -> Unit = {},
    materialYouEnabled: Boolean = false,
    materialYouSeed: MaterialYouSeed? = null,
    onToggleMaterialYou: (Boolean) -> Unit = {},
    activeProjectId: String = "default",
    projectRefreshKey: Int = 0,
    onSaveNamedProject: (String) -> Unit = {},
    onLoadNamedProject: (ProjectManager.ProjectEntryInfo) -> Unit = {},
    onDeleteNamedProject: (ProjectManager.ProjectEntryInfo) -> Unit = {},
    selectedPadLabel: String = "PAD 1",
    onConsolidatePatternToPad: ((slotIdx: Int, mode: ConsolidationMode) -> Unit)? = null,
    customRenderDirLabel: String? = null,
    onPickRenderFolder: (() -> Unit)? = null,
    onClearRenderFolder: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var section by remember { mutableStateOf(DawWorkbenchSection.ALL) }

    // FL Studio Render parameters
    var fileBaseName by remember(defaultTitle) {
        mutableStateOf(defaultTitle.ifBlank { "PadForge_Master" }.replace(Regex("[^A-Za-z0-9_\\-]"), "_"))
    }
    var renderMode by remember {
        mutableIntStateOf(
            if (hasTimelineArrangement) NativeEngine.RENDER_MODE_TIMELINE
            else NativeEngine.RENDER_MODE_PATTERN
        )
    }
    var format by remember { mutableIntStateOf(NativeEngine.RENDER_FMT_WAV32F) }
    var targetSampleRate by remember { mutableIntStateOf(48000) }
    var interpolationMode by remember { mutableIntStateOf(NativeEngine.INTERP_SINC512) }
    var oversampleFactor by remember { mutableIntStateOf(2) }
    var renderElapsedSec by remember { mutableIntStateOf(0) }
    var activeRenderFileName by remember { mutableStateOf("") }
    val mixdownNotifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }
    var tailMode by remember { mutableIntStateOf(NativeEngine.TAIL_LEAVE) }
    var tailSeconds by remember { mutableFloatStateOf(2.0f) }
    var repeatCount by remember { mutableIntStateOf(1) }
    var includeVstFx by remember { mutableStateOf(true) }
    var patternConsolidationMode by remember { mutableStateOf(ConsolidationMode.WITH_FX) }
    var maxPluginsQuality by remember { mutableStateOf(true) }
    var normalize by remember { mutableStateOf(true) }
    var ditherEnabled by remember { mutableStateOf(true) }

    var isRendering by remember { mutableStateOf(false) }
    var renderProgress by remember { mutableFloatStateOf(0f) }
    var lastRenderedFile by remember { mutableStateOf<File?>(null) }
    var statusMessage by remember { mutableStateOf("") }
    var newProjectName by remember(defaultTitle) { mutableStateOf(defaultTitle.ifBlank { "Beat Session" }) }
    var savedProjects by remember(projectRefreshKey) {
        mutableStateOf(ProjectManager.listNamedProjects(context))
    }

    var recentExports by remember {
        mutableStateOf(
            MediaFolderStore.getExportsDir(context).listFiles()
                ?.filter { it.isFile && (it.extension.equals("wav", true) || it.extension.equals("mp3", true)) }
                ?.sortedByDescending { it.lastModified() }
                ?.take(5)
                ?: emptyList()
        )
    }

    var selectedLiveRate by remember(sampleRateHz) {
        mutableIntStateOf(if (sampleRateHz == 44100 || sampleRateHz == 96000) sampleRateHz else 48000)
    }
    var selectedBufferBurst by remember(bufferSizeFrames) {
        mutableIntStateOf(
            when {
                bufferSizeFrames <= 144 -> 128
                bufferSizeFrames <= 224 -> 192
                bufferSizeFrames <= 384 -> 256
                bufferSizeFrames <= 768 -> 512
                else -> 1024
            }
        )
    }

    val ext = when (format) {
        NativeEngine.RENDER_FMT_MP3_320, NativeEngine.RENDER_FMT_MP3_192, NativeEngine.RENDER_FMT_MP3_128 -> "mp3"
        else -> "wav"
    }
    if (isRendering) {
        val activeFormatLabel = when (format) {
            NativeEngine.RENDER_FMT_WAV24 -> "WAV 24-bit"
            NativeEngine.RENDER_FMT_WAV32F -> "WAV 32-bit Float"
            NativeEngine.RENDER_FMT_MP3_320 -> "MP3 320 kbps"
            NativeEngine.RENDER_FMT_MP3_192 -> "MP3 192 kbps"
            NativeEngine.RENDER_FMT_MP3_128 -> "MP3 128 kbps"
            else -> "WAV 16-bit"
        }
        val stageText = when {
            renderProgress < 0.78f -> "Mixando master e plugins (${targetSampleRate / 1000.0} kHz • ${oversampleFactor}x OS)..."
            renderProgress < 0.85f -> "Normalizando true-peak e headroom..."
            ext == "mp3" -> "Codificando MP3 em alta fidelidade..."
            else -> "Gravando master WAV..."
        }
        WindowsRenderProgressDialog(
            fileName = activeRenderFileName.ifBlank { "$fileBaseName.$ext" },
            formatLabel = activeFormatLabel,
            stageLabel = stageText,
            progress = renderProgress,
            elapsedSeconds = renderElapsedSec,
            onCancel = { NativeEngine.cancelOfflineRender() }
        )
    }
    val mimeType = if (ext == "mp3") "audio/mpeg" else "audio/wav"

    LaunchedEffect(isRendering) {
        while (isRendering) {
            renderProgress = NativeEngine.getRenderProgress().coerceIn(0f, 1f)
            delay(50)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(v.bgPrimary.copy(alpha = if (bgImagePath.isNullOrBlank()) 1f else 0.72f))
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag("studio_mixdown_tab"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Header + Sub-nav Filter Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (v.isWp8) "mixdown & daw" else "FL MIXDOWN • DAW CONFIG",
                    color = v.textPrimary,
                    fontSize = if (v.isWp8) 20.sp else 14.sp,
                    fontWeight = if (v.isWp8) FontWeight.Light else FontWeight.Black,
                    fontFamily = v.titleFont
                )
                Text(
                    text = "Master Render (512-pt Sinc • 32-bit Float • 96kHz) & Studio Setup",
                    color = v.accentPrimary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            DawWorkbenchSection.values().forEach { s ->
                val sel = section == s
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (sel) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { section = s }
                        .testTag("daw_section_${s.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = s.label,
                        color = if (sel) Color.White else v.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // =========================================================================
            // 0. PROJECTS LIST & SESSION SLOTS
            // =========================================================================
            if (section == DawWorkbenchSection.ALL || section == DawWorkbenchSection.RENDER) {
                DawSectionCard(title = "PROJECTS & SESSIONS (${savedProjects.size})", accent = v.accentSecondary) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newProjectName,
                            onValueChange = { newProjectName = it.take(36) },
                            label = { Text("Project Name (Active: $activeProjectId)", fontSize = 10.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("projects_name_input")
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.accentSecondary)
                                .clickable {
                                    val cleanName = newProjectName.trim().ifBlank { "Session_${System.currentTimeMillis() % 10000}" }
                                    onSaveNamedProject(cleanName)
                                    savedProjects = ProjectManager.listNamedProjects(context)
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("projects_save_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("SAVE SLOT", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                        }
                    }
                    if (savedProjects.isEmpty()) {
                        Text(
                            text = "No named slots yet. Save current project above to build your session bank.",
                            color = v.textSecondary,
                            fontSize = 10.sp
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("projects_list"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            savedProjects.take(8).forEach { entry ->
                                val isCur = entry.id == activeProjectId
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (isCur) v.accentPrimary.copy(alpha = 0.18f) else v.bgPrimary)
                                        .border(1.dp, if (isCur) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, color = v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${entry.bpm.toInt()} BPM", color = v.textSecondary, fontSize = 9.sp)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                                            .background(v.accentPrimary)
                                            .clickable { onLoadNamedProject(entry) }
                                            .padding(horizontal = 8.dp)
                                            .testTag("project_load_${entry.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("LOAD", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                                            .background(v.accentRecord.copy(alpha = 0.25f))
                                            .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                                            .clickable {
                                                onDeleteNamedProject(entry)
                                                savedProjects = ProjectManager.listNamedProjects(context)
                                            }
                                            .testTag("project_delete_${entry.id}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("DEL", color = v.accentRecord, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 1. FL STUDIO MASTER MIXDOWN & OFFLINE RENDER
            // =========================================================================
            if (section == DawWorkbenchSection.ALL || section == DawWorkbenchSection.RENDER) {
                DawSectionCard(title = "FL STUDIO MASTER MIXDOWN", accent = v.accentPrimary) {
                    OutlinedTextField(
                        value = fileBaseName,
                        onValueChange = { fileBaseName = it.take(40) },
                        label = { Text("Output File Name (.$ext)", fontSize = 11.sp) },
                        singleLine = true,
                        enabled = !isRendering,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = v.accentPrimary,
                            unfocusedBorderColor = v.borderColor,
                            focusedTextColor = v.textPrimary,
                            unfocusedTextColor = v.textPrimary,
                            focusedContainerColor = v.bgPrimary,
                            unfocusedContainerColor = v.bgPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("mixdown_filename_input")
                    )

                    // Source: Full Song Timeline vs Active Pattern
                    DawParamLabel("SOURCE")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DawChipTile(
                            title = "FULL SONG (TIMELINE)",
                            selected = renderMode == NativeEngine.RENDER_MODE_TIMELINE,
                            enabled = !isRendering,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1f).testTag("mixdown_mode_song"),
                            onClick = { renderMode = NativeEngine.RENDER_MODE_TIMELINE }
                        )
                        DawChipTile(
                            title = "PATTERN P${activePatternIndex + 1}",
                            selected = renderMode == NativeEngine.RENDER_MODE_PATTERN,
                            enabled = !isRendering,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1f).testTag("mixdown_mode_pattern"),
                            onClick = { renderMode = NativeEngine.RENDER_MODE_PATTERN }
                        )
                    }

                    if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                        DawParamLabel("PATTERN CONSOLIDATION (RAW / WITH FX)")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DawChipTile(
                                title = "RAW (SEM FX)",
                                selected = patternConsolidationMode == ConsolidationMode.RAW,
                                enabled = !isRendering,
                                accent = v.accentSecondary,
                                modifier = Modifier.weight(1f).testTag("mixdown_pat_raw"),
                                onClick = { patternConsolidationMode = ConsolidationMode.RAW }
                            )
                            DawChipTile(
                                title = "WITH FX (INSERTS/SENDS)",
                                selected = patternConsolidationMode == ConsolidationMode.WITH_FX,
                                enabled = !isRendering,
                                accent = v.accentSecondary,
                                modifier = Modifier.weight(1f).testTag("mixdown_pat_with_fx"),
                                onClick = { patternConsolidationMode = ConsolidationMode.WITH_FX }
                            )
                        }
                        if (onConsolidatePatternToPad != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(v.bgPrimary)
                                    .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable(enabled = !isRendering) {
                                        onConsolidatePatternToPad(activePatternIndex, patternConsolidationMode)
                                    }
                                    .testTag("mixdown_consolidate_pad_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "BOUNCE P${activePatternIndex + 1} (${patternConsolidationMode.name}) -> $selectedPadLabel",
                                    color = v.accentSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Black
                                )
                            }
                        }
                    }

                    if (onPickRenderFolder != null) {
                        DawParamLabel("PASTA DE RENDER")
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
                                    .background(v.bgPrimary)
                                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable(enabled = !isRendering) { onPickRenderFolder() }
                                    .padding(horizontal = 10.dp)
                                    .testTag("mixdown_pick_folder_btn"),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = customRenderDirLabel?.takeIf { it.isNotBlank() } ?: "PADRAO (ESCOLHER PASTA...)",
                                    color = if (!customRenderDirLabel.isNullOrBlank()) v.accentPrimary else v.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!customRenderDirLabel.isNullOrBlank() && onClearRenderFolder != null) {
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(v.bgPrimary)
                                        .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable(enabled = !isRendering) { onClearRenderFolder() }
                                        .padding(horizontal = 8.dp)
                                        .testTag("mixdown_clear_folder_btn"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("X", color = v.accentRecord, fontSize = 10.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }
                    }

                    // Format & Bit Depth
                    DawParamLabel("FORMAT & BIT DEPTH")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DawChipTile(
                            title = "WAV 16-bit",
                            selected = format == NativeEngine.RENDER_FMT_WAV16,
                            enabled = !isRendering,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1f).testTag("mixdown_fmt_wav16"),
                            onClick = { format = NativeEngine.RENDER_FMT_WAV16 }
                        )
                        DawChipTile(
                            title = "WAV 24-bit",
                            selected = format == NativeEngine.RENDER_FMT_WAV24,
                            enabled = !isRendering,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1f).testTag("mixdown_fmt_wav24"),
                            onClick = { format = NativeEngine.RENDER_FMT_WAV24 }
                        )
                        DawChipTile(
                            title = "WAV 32-bit Float",
                            selected = format == NativeEngine.RENDER_FMT_WAV32F,
                            enabled = !isRendering,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1.1f).testTag("mixdown_fmt_wav32f"),
                            onClick = { format = NativeEngine.RENDER_FMT_WAV32F }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DawChipTile(
                            title = "MP3 320 kbps",
                            selected = format == NativeEngine.RENDER_FMT_MP3_320,
                            enabled = !isRendering,
                            accent = v.accentSecondary,
                            modifier = Modifier.weight(1f).testTag("mixdown_fmt_mp3_320"),
                            onClick = { format = NativeEngine.RENDER_FMT_MP3_320 }
                        )
                        DawChipTile(
                            title = "MP3 192 kbps",
                            selected = format == NativeEngine.RENDER_FMT_MP3_192,
                            enabled = !isRendering,
                            accent = v.accentSecondary,
                            modifier = Modifier.weight(1f).testTag("mixdown_fmt_mp3_192"),
                            onClick = { format = NativeEngine.RENDER_FMT_MP3_192 }
                        )
                        DawChipTile(
                            title = "MP3 128 kbps",
                            selected = format == NativeEngine.RENDER_FMT_MP3_128,
                            enabled = !isRendering,
                            accent = v.accentSecondary,
                            modifier = Modifier.weight(1f).testTag("mixdown_fmt_mp3_128"),
                            onClick = { format = NativeEngine.RENDER_FMT_MP3_128 }
                        )
                    }

                    // Sample Rate Resolution
                    DawParamLabel("SAMPLE RATE RESOLUTION")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(44100 to "44.1 kHz", 48000 to "48 kHz", 88200 to "88.2 kHz", 96000 to "96 kHz").forEach { (sr, lbl) ->
                            DawChipTile(
                                title = lbl,
                                selected = targetSampleRate == sr,
                                enabled = !isRendering,
                                accent = v.accentPrimary,
                                modifier = Modifier.weight(1f).testTag("mixdown_sr_$sr"),
                                onClick = { targetSampleRate = sr }
                            )
                        }
                    }

                    // Resampling Quality (FL Studio 512-Point Sinc)
                    DawParamLabel("RESAMPLING INTERPOLATION")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            NativeEngine.INTERP_LINEAR to "Linear",
                            NativeEngine.INTERP_HERMITE6 to "6-pt Hermite",
                            NativeEngine.INTERP_SINC64 to "64-pt Sinc",
                            NativeEngine.INTERP_SINC512 to "512-pt Sinc"
                        ).forEach { (modeId, lbl) ->
                            DawChipTile(
                                title = lbl,
                                selected = interpolationMode == modeId,
                                enabled = !isRendering,
                                accent = v.accentPrimary,
                                modifier = Modifier.weight(1f).testTag("mixdown_interp_$modeId"),
                                onClick = { interpolationMode = modeId }
                            )
                        }
                    }

                    // Oversampling + Tail Behavior
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DawParamLabel("OVERSAMPLE")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(1, 2, 4).forEach { os ->
                                    DawChipTile(
                                        title = "${os}x",
                                        selected = oversampleFactor == os,
                                        enabled = !isRendering,
                                        accent = v.accentSecondary,
                                        modifier = Modifier.weight(1f).testTag("mixdown_os_$os"),
                                        onClick = { oversampleFactor = os }
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DawParamLabel("TAIL MODE")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    NativeEngine.TAIL_LEAVE to "Leave",
                                    NativeEngine.TAIL_CUT to "Cut",
                                    NativeEngine.TAIL_WRAP to "Wrap"
                                ).forEach { (tId, lbl) ->
                                    DawChipTile(
                                        title = lbl,
                                        selected = tailMode == tId,
                                        enabled = !isRendering,
                                        accent = v.accentPrimary,
                                        modifier = Modifier.weight(1f).testTag("mixdown_tail_$tId"),
                                        onClick = { tailMode = tId }
                                    )
                                }
                            }
                        }
                    }

                    // Loops & Tail Seconds
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DawParamLabel("REPEATS")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(1, 2, 4).forEach { r ->
                                    DawChipTile(
                                        title = "${r}x",
                                        selected = repeatCount == r,
                                        enabled = !isRendering,
                                        accent = v.accentPrimary,
                                        modifier = Modifier.weight(1f),
                                        onClick = { repeatCount = r }
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            DawParamLabel("TAIL RING-OUT")
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(0f to "0s", 2f to "2s", 4f to "4s").forEach { (sec, lbl) ->
                                    DawChipTile(
                                        title = lbl,
                                        selected = tailSeconds == sec,
                                        enabled = !isRendering && tailMode != NativeEngine.TAIL_CUT,
                                        accent = v.accentPrimary,
                                        modifier = Modifier.weight(1f),
                                        onClick = { tailSeconds = sec }
                                    )
                                }
                            }
                        }
                    }

                    // Processing Switches + High-Quality Offline Preset
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DawChipTile(
                            title = "OFFLINE HQ (512-SINC • MAX VST)",
                            selected = maxPluginsQuality && interpolationMode == NativeEngine.INTERP_SINC512 && oversampleFactor >= 2,
                            enabled = !isRendering,
                            accent = v.accentSecondary,
                            modifier = Modifier.weight(1f).testTag("mixdown_quality_high_btn"),
                            onClick = {
                                maxPluginsQuality = true
                                includeVstFx = true
                                interpolationMode = NativeEngine.INTERP_SINC512
                                oversampleFactor = 4
                                format = NativeEngine.RENDER_FMT_WAV32F
                            }
                        )
                    }
                    DawSwitchRow(
                        label = "MAX PLUGINS QUALITY (NON-REALTIME ENGINE)",
                        checked = maxPluginsQuality,
                        enabled = !isRendering,
                        testTagName = "mixdown_max_plugins_toggle",
                        onToggle = { enabled ->
                            maxPluginsQuality = enabled
                            if (enabled) {
                                includeVstFx = true
                                interpolationMode = NativeEngine.INTERP_SINC512
                                if (oversampleFactor < 2) oversampleFactor = 2
                            }
                        }
                    )
                    DawSwitchRow(
                        label = "ENABLE VST & MASTER BUS FX",
                        checked = includeVstFx,
                        enabled = !isRendering,
                        testTagName = "mixdown_vst_fx_toggle",
                        onToggle = { includeVstFx = it }
                    )
                    DawSwitchRow(
                        label = "NORMALIZE PEAK (-0.3 dBFS)",
                        checked = normalize,
                        enabled = !isRendering,
                        testTagName = "mixdown_normalize_toggle",
                        onToggle = { normalize = it }
                    )
                    if (format == NativeEngine.RENDER_FMT_WAV16 || format == NativeEngine.RENDER_FMT_WAV24) {
                        DawSwitchRow(
                            label = "TPDF TRIANGULAR DITHERING",
                            checked = ditherEnabled,
                            enabled = !isRendering,
                            testTagName = "mixdown_dither_toggle",
                            onToggle = { ditherEnabled = it }
                        )
                    }

                    if (isRendering || statusMessage.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(v.bgPrimary)
                                .border(1.dp, v.borderColor)
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isRendering) "MIXING DOWN (${targetSampleRate / 1000.0}kHz • ${oversampleFactor}x OS)... ${(renderProgress * 100).toInt()}%" else statusMessage,
                                color = v.accentPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isRendering) {
                                LinearProgressIndicator(
                                    progress = { renderProgress },
                                    modifier = Modifier.fillMaxWidth().height(6.dp),
                                    color = v.accentPrimary,
                                    trackColor = v.borderColor
                                )
                            }
                        }
                    }

                    // Render CTA
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isRendering) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(v.accentRecord)
                                    .clickable { NativeEngine.cancelOfflineRender() }
                                    .testTag("mixdown_cancel_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("CANCEL MIXDOWN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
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
                                        val safeName = fileBaseName.ifBlank { "PadForge_Master" }
                                        val outBase = if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                                            MasterTimelineCommitter.patternExportBaseName(safeName, patternConsolidationMode)
                                        } else {
                                            safeName
                                        }
                                        val target = File(exportsDir, "${outBase}_$stamp.$ext")
                                        val formatLabel = when (format) {
                                            NativeEngine.RENDER_FMT_WAV24 -> "WAV 24-bit"
                                            NativeEngine.RENDER_FMT_WAV32F -> "WAV 32-bit Float"
                                            NativeEngine.RENDER_FMT_MP3_320 -> "MP3 320 kbps"
                                            NativeEngine.RENDER_FMT_MP3_192 -> "MP3 192 kbps"
                                            NativeEngine.RENDER_FMT_MP3_128 -> "MP3 128 kbps"
                                            else -> "WAV 16-bit"
                                        }
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !RenderNotificationHelper.hasNotificationPermission(context)
                                        ) {
                                            mixdownNotifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                        activeRenderFileName = target.name
                                        renderElapsedSec = 0
                                        lastRenderedFile = null
                                        isRendering = true
                                        renderProgress = 0f
                                        statusMessage = ""
                                        scope.launch {
                                            val startMs = System.currentTimeMillis()
                                            val timerJob = launch {
                                                while (isRendering) {
                                                    renderElapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt()
                                                    delay(250)
                                                }
                                            }
                                            val ok = withContext(Dispatchers.IO) {
                                                NativeEngine.enableMaxPluginQuality(maxPluginsQuality)
                                                if (renderMode == NativeEngine.RENDER_MODE_PATTERN) {
                                                    val opts = MasterTimelineCommitter.resolveConsolidationOptions(patternConsolidationMode)
                                                    NativeEngine.renderPatternToFile(
                                                        slotIdx = activePatternIndex,
                                                        filePath = target.absolutePath,
                                                        format = format,
                                                        includeInsertsAndSends = opts.includeInserts || opts.includeSends,
                                                        includeMasterFx = opts.includeMasterFx,
                                                        targetSampleRate = targetSampleRate,
                                                        interpolationMode = if (maxPluginsQuality) NativeEngine.INTERP_SINC512 else interpolationMode,
                                                        oversampleFactor = if (maxPluginsQuality) maxOf(oversampleFactor, 2) else oversampleFactor,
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
                                                        interpolationMode = if (maxPluginsQuality) NativeEngine.INTERP_SINC512 else interpolationMode,
                                                        oversampleFactor = if (maxPluginsQuality) maxOf(oversampleFactor, 2) else oversampleFactor,
                                                        tailMode = tailMode,
                                                        tailSeconds = tailSeconds,
                                                        ditherEnabled = ditherEnabled,
                                                        normalize = normalize,
                                                        includeMasterFx = includeVstFx || maxPluginsQuality,
                                                        repeatCount = repeatCount
                                                    )
                                                }
                                            }
                                            timerJob.cancel()
                                            isRendering = false
                                            if (ok && target.exists()) {
                                                lastRenderedFile = target
                                                val sizeStr = MediaFolderStore.formatSize(target.length())
                                                statusMessage = "Rendered Exports/${target.name} ($sizeStr)"
                                                RenderNotificationHelper.postRenderComplete(
                                                    context = context,
                                                    fileName = target.name,
                                                    sizeLabel = sizeStr,
                                                    formatLabel = formatLabel
                                                )
                                                recentExports = exportsDir.listFiles()
                                                    ?.filter { it.isFile && (it.extension.equals("wav", true) || it.extension.equals("mp3", true)) }
                                                    ?.sortedByDescending { it.lastModified() }
                                                    ?.take(5)
                                                    ?: emptyList()
                                            } else {
                                                statusMessage = "Nothing to render (add notes or audio clips first)."
                                            }
                                        }
                                    }
                                    .testTag("mixdown_render_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "RENDER MASTER ${ext.uppercase()}",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    fontFamily = v.titleFont
                                )
                            }
                        }
                    }

                    val readyFile = lastRenderedFile
                    if (readyFile != null && readyFile.exists() && !isRendering) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val playingThis = isPreviewPlaying && activePreviewName == readyFile.name
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (playingThis) v.accentRecord else v.bgSurface)
                                    .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable {
                                        if (playingThis) onStopPreview() else onPlayRenderedPreview(readyFile)
                                    }
                                    .testTag("mixdown_listen_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(if (playingThis) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (playingThis) "STOP" else "LISTEN", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1.3f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(v.accentSecondary)
                                    .clickable { onSaveToDeviceSaf(readyFile, readyFile.name, mimeType) }
                                    .testTag("mixdown_save_saf_btn"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Download, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("SAVE COPY (SAF)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (recentExports.isNotEmpty()) {
                        DawParamLabel("RECENT MIXDOWNS (${recentExports.size})")
                        recentExports.take(3).forEachIndexed { idx, file ->
                            val isPlayingThis = isPreviewPlaying && activePreviewName == file.name
                            val fileMime = if (file.extension.equals("mp3", true)) "audio/mpeg" else "audio/wav"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .background(v.bgPrimary)
                                    .border(1.dp, v.borderColor)
                                    .padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.name, color = v.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(MediaFolderStore.formatSize(file.length()), color = v.textSecondary, fontSize = 9.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(if (isPlayingThis) v.accentRecord else v.accentPrimary)
                                        .clickable { if (isPlayingThis) onStopPreview() else onPlayRenderedPreview(file) }
                                        .testTag("mixdown_recent_play_$idx")
                                        .semantics { contentDescription = "Play ${file.name}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(if (isPlayingThis) Icons.Filled.Stop else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(v.bgSurface)
                                        .border(1.dp, v.accentSecondary)
                                        .clickable { onSaveToDeviceSaf(file, file.name, fileMime) }
                                        .semantics { contentDescription = "Save ${file.name}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Download, null, tint = v.accentSecondary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 2. DAW AUDIO ENGINE, BUFFER LATENCY & LIVE OVERSAMPLING
            // =========================================================================
            if (section == DawWorkbenchSection.ALL || section == DawWorkbenchSection.AUDIO) {
                DawSectionCard(title = "AUDIO ENGINE & LATENCY BUFFER", accent = v.accentSecondary) {
                    // Live telemetry strip
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(
                            "ROUTE" to audioRouteLabel,
                            "LATENCY" to "${"%.1f".format(latencyMillis)}ms",
                            "RATE" to "${sampleRateHz / 1000.0}kHz",
                            "XRUN" to "$xRunCount",
                            "CPU" to "${(cpuLoad * 100).toInt()}%"
                        ).forEach { (k, valTxt) ->
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(v.bgPrimary)
                                    .border(1.dp, v.borderColor)
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(k, color = v.textSecondary, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                Text(valTxt, color = v.accentSecondary, fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 1)
                            }
                        }
                    }

                    DawParamLabel("HARDWARE SAMPLE RATE")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(44100 to "44.1 kHz", 48000 to "48 kHz", 96000 to "96 kHz").forEach { (rate, lbl) ->
                            DawChipTile(
                                title = lbl,
                                selected = selectedLiveRate == rate,
                                enabled = true,
                                accent = v.accentPrimary,
                                modifier = Modifier.weight(1f).testTag("daw_sr_$rate"),
                                onClick = {
                                    selectedLiveRate = rate
                                    onApplyAudioConfig(rate, selectedBufferBurst)
                                }
                            )
                        }
                    }

                    DawParamLabel("BUFFER SIZE / LATENCY")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(128, 192, 256, 512, 1024).forEach { buf ->
                            val msEst = (buf.toFloat() / selectedLiveRate.coerceAtLeast(8000) * 1000f)
                            DawChipTile(
                                title = "$buf\n${"%.1f".format(msEst)}ms",
                                selected = selectedBufferBurst == buf,
                                enabled = true,
                                accent = v.accentSecondary,
                                modifier = Modifier.weight(1f).testTag("daw_buf_$buf"),
                                onClick = {
                                    selectedBufferBurst = buf
                                    onApplyAudioConfig(selectedLiveRate, buf)
                                }
                            )
                        }
                    }

                    DawParamLabel("LIVE DSP OVERSAMPLING")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1 to "1x REAL-TIME (LOW CPU)", 2 to "2x HQ ANTI-ALIAS").forEach { (os, lbl) ->
                            DawChipTile(
                                title = lbl,
                                selected = liveOversampling == os,
                                enabled = true,
                                accent = v.accentPrimary,
                                modifier = Modifier.weight(1f).testTag("daw_live_os_$os"),
                                onClick = { onSetLiveOversampling(os) }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(v.bgPrimary)
                            .border(1.dp, v.borderColor)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "FIXED PAD TOUCH VELOCITY: ${(fixedVelocity * 100).toInt()}%",
                            color = v.textPrimary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Slider(
                            value = fixedVelocity,
                            onValueChange = onChangeFixedVelocity,
                            valueRange = 0.1f..1.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = v.accentPrimary,
                                activeTrackColor = v.accentPrimary,
                                inactiveTrackColor = v.borderColor
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("daw_velocity_slider")
                        )
                    }
                }
            }

            // =========================================================================
            // 3. THEMES, LIVE TILES & WORKSPACE LAYOUT EDITOR
            // =========================================================================
            if (section == DawWorkbenchSection.ALL || section == DawWorkbenchSection.LAYOUT) {
                DawSectionCard(title = "THEME & WORKSPACE LAYOUT", accent = v.accentPrimary) {
                    DawParamLabel("INTERFACE THEME")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DawChipTile(
                            title = "WP8 METRO",
                            selected = currentTheme == AppThemeStyle.WINDOWS_PHONE_8,
                            enabled = true,
                            accent = v.accentPrimary,
                            modifier = Modifier.weight(1f).testTag("daw_theme_wp8"),
                            onClick = { onSelectTheme(AppThemeStyle.WINDOWS_PHONE_8) }
                        )
                        DawChipTile(
                            title = "BITWIG DAW",
                            selected = currentTheme == AppThemeStyle.BITWIG,
                            enabled = true,
                            accent = Color(0xFFFF6B00),
                            modifier = Modifier.weight(1f).testTag("daw_theme_bitwig"),
                            onClick = { onSelectTheme(AppThemeStyle.BITWIG) }
                        )
                        DawChipTile(
                            title = "RETRO KOALA",
                            selected = currentTheme == AppThemeStyle.RETRO_KOALA,
                            enabled = true,
                            accent = Color(0xFF1CC8F4),
                            modifier = Modifier.weight(1f).testTag("daw_theme_koala"),
                            onClick = { onSelectTheme(AppThemeStyle.RETRO_KOALA) }
                        )
                        DawChipTile(
                            title = "GLASS SYNTH",
                            selected = currentTheme == AppThemeStyle.DARK_HARDWARE_SYNTH,
                            enabled = true,
                            accent = Color(0xFF00E5FF),
                            modifier = Modifier.weight(1f).testTag("daw_theme_hardware_synth"),
                            onClick = { onSelectTheme(AppThemeStyle.DARK_HARDWARE_SYNTH) }
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DawChipTile(
                            title = "LOGIC PRO",
                            selected = currentTheme == AppThemeStyle.LOGIC_PRO,
                            enabled = true,
                            accent = Color(0xFF3587F5),
                            modifier = Modifier.weight(1f).testTag("daw_theme_logic_pro"),
                            onClick = { onSelectTheme(AppThemeStyle.LOGIC_PRO) }
                        )
                        DawChipTile(
                            title = "8-BIT LITE",
                            selected = currentTheme == AppThemeStyle.EIGHT_BIT_LITE,
                            enabled = true,
                            accent = Color(0xFF2CE68A),
                            modifier = Modifier.weight(1f).testTag("daw_theme_8bit_lite"),
                            onClick = { onSelectTheme(AppThemeStyle.EIGHT_BIT_LITE) }
                        )
                        DawChipTile(
                            title = "LIGHT",
                            selected = currentTheme == AppThemeStyle.STUDIO_LIGHT,
                            enabled = true,
                            accent = Color(0xFF0078D7),
                            modifier = Modifier.weight(1f).testTag("daw_theme_studio_light"),
                            onClick = { onSelectTheme(AppThemeStyle.STUDIO_LIGHT) }
                        )
                        DawChipTile(
                            title = "XPERIA X8",
                            selected = currentTheme == AppThemeStyle.XPERIA_X8,
                            enabled = true,
                            accent = Color(0xFF2A9DF4),
                            modifier = Modifier.weight(1f).testTag("daw_theme_xperia_x8"),
                            onClick = { onSelectTheme(AppThemeStyle.XPERIA_X8) }
                        )
                    }

                    DawParamLabel("CUSTOM WALLPAPER (PNG / JPG / GIF)")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DawChipTile(
                            title = if (bgImagePath.isNullOrBlank()) "ESCOLHER FUNDO" else "TROCAR FUNDO",
                            selected = !bgImagePath.isNullOrBlank(),
                            enabled = true,
                            accent = v.accentSecondary,
                            modifier = Modifier.weight(1.4f).testTag("daw_wallpaper_pick_btn"),
                            onClick = onPickWallpaper
                        )
                        if (!bgImagePath.isNullOrBlank()) {
                            DawChipTile(
                                title = "LIMPAR",
                                selected = false,
                                enabled = true,
                                accent = v.accentRecord,
                                modifier = Modifier.weight(0.7f).testTag("daw_wallpaper_clear_btn"),
                                onClick = onClearWallpaper
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        BgScaleMode.values().forEach { mode ->
                            DawChipTile(
                                title = mode.label,
                                selected = bgScaleMode == mode,
                                enabled = true,
                                accent = v.accentPrimary,
                                modifier = Modifier.weight(1f).testTag("daw_bg_scale_${mode.name.lowercase()}"),
                                onClick = { onSelectBgScaleMode(mode) }
                            )
                        }
                    }
                    if (!bgImagePath.isNullOrBlank()) {
                        Slider(
                            value = bgDimAlpha,
                            onValueChange = onChangeBgDimAlpha,
                            valueRange = 0.15f..0.90f,
                            modifier = Modifier.fillMaxWidth().testTag("daw_bg_dim_slider")
                        )
                    }
                    DawSwitchRow(
                        label = "MATERIAL YOU (CORES DO FUNDO)",
                        checked = materialYouEnabled,
                        enabled = true,
                        testTagName = "daw_material_you_toggle",
                        onToggle = onToggleMaterialYou
                    )
                    if (materialYouEnabled && materialYouSeed != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        ) {
                            listOf(
                                materialYouSeed.primary,
                                materialYouSeed.secondary,
                                androidx.compose.ui.graphics.lerp(materialYouSeed.surfaceBase, materialYouSeed.primary, 0.28f),
                                materialYouSeed.surfaceBase
                            ).forEach { sw ->
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(sw)
                                        .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                )
                            }
                            Text(
                                text = "Harmonizando toda a UI + Sample Editor",
                                color = v.textSecondary,
                                fontSize = 9.sp,
                                fontFamily = v.bodyFont
                            )
                        }
                    }

                    if (currentTheme == AppThemeStyle.WINDOWS_PHONE_8) {
                        DawParamLabel("WP8 METRO ACCENT")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Wp8Accent.values().forEach { accent ->
                                val isSel = currentWp8Accent == accent
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .background(accent.color)
                                        .border(if (isSel) 2.5.dp else 1.dp, if (isSel) Color.White else v.borderColor)
                                        .clickable { onSelectWp8Accent(accent) }
                                        .testTag("daw_accent_${accent.id}")
                                        .semantics { contentDescription = "Accent ${accent.label}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSel) Text("✓", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Black)
                                }
                            }
                        }

                        DawSwitchRow(
                            label = "WP8 LIVE TILES ANIMATION",
                            checked = liveTilesEnabled,
                            enabled = true,
                            testTagName = "daw_live_tiles_toggle",
                            onToggle = onToggleLiveTiles
                        )
                    }

                    DawParamLabel("WORKBENCH LAYOUT EDITOR")
                    DawSwitchRow(
                        label = if (isLayoutEditMode) "EDIT LAYOUT MODE (ACTIVE)" else "EDIT LAYOUT MODE (REORDER PANELS)",
                        checked = isLayoutEditMode,
                        enabled = true,
                        testTagName = "daw_edit_layout_toggle",
                        onToggle = onToggleLayoutEditMode
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.bgPrimary)
                                .border(1.dp, v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                                .clickable { onSwapSamplePortraitOrder() }
                                .padding(horizontal = 8.dp)
                                .testTag("daw_swap_sample_order_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isEditorOnTopPortrait) "SAMPLE: EDITOR ON TOP" else "SAMPLE: PADS ON TOP",
                                color = v.accentPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.bgSurface)
                                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                .clickable { onResetLayoutDefaults() }
                                .padding(horizontal = 8.dp)
                                .testTag("daw_reset_layout_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("RESET LAYOUT", color = v.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DawSectionCard(
    title: String,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.bgPanel.copy(alpha = if (v.isGlass && !v.isSkeuomorphic) 0.72f else 1f))
            .let { mod ->
                if (v.isSkeuomorphic) {
                    with(mod) {
                        xperiaSkeuomorphicBevel(true, v.cornerRadiusDp, glossAlpha = 0.14f)
                    }
                } else mod
            }
            .border(1.dp, if (v.isGlass) Color(0xFF8DA0B8).copy(alpha = if (v.isSkeuomorphic) 0.55f else 0.25f) else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = title,
            color = accent,
            fontSize = 11.sp,
            fontWeight = FontWeight.Black,
            fontFamily = v.titleFont
        )
        content()
    }
}

@Composable
private fun DawParamLabel(text: String) {
    val v = LocalPadForgeVisuals.current
    Text(
        text = text,
        color = v.textSecondary,
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun DawChipTile(
    title: String,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (selected) accent else v.bgSurface)
            .border(1.dp, if (selected) accent else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            color = if (selected) Color.White else if (enabled) v.textPrimary else v.textSecondary.copy(alpha = 0.5f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DawSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    testTagName: String,
    onToggle: (Boolean) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.bgSurface)
            .border(1.dp, if (checked) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
            .clickable(enabled = enabled) { onToggle(!checked) }
            .padding(horizontal = 10.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = v.textPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = if (enabled) onToggle else null)
    }
}
