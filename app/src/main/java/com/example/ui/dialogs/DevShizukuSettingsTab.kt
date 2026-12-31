package com.example.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.NativeEngine
import com.example.shizuku.ShizukuAuthStatus
import com.example.shizuku.ShizukuBridge
import com.example.shizuku.ShizukuState
import com.example.ui.graphics.GraphicsBackend
import com.example.ui.graphics.GraphicsCapabilities
import com.example.ui.graphics.GraphicsSettings
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.xperiaSkeuomorphicBevel
import kotlinx.coroutines.launch

@Composable
fun DevShizukuSettingsTab(
    graphicsSettings: GraphicsSettings,
    capabilities: GraphicsCapabilities?,
    onUpdateGraphicsSettings: (GraphicsSettings) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by ShizukuBridge.state.collectAsStateWithLifecycle()

    var showRestartConfirm by remember { mutableStateOf(false) }
    var activeHelpTopic by remember { mutableStateOf<ShizukuHelpTopic?>(null) }
    var audioStatus by remember { mutableStateOf(NativeEngine.getAudioStreamStatus()) }
    var latencyMs by remember { mutableFloatStateOf(NativeEngine.getLatencyMillis()) }
    var bigCorePinned by remember { mutableStateOf(NativeEngine.isAudioThreadPinnedToBigCores()) }

    LaunchedEffect(Unit) {
        ShizukuBridge.init(context)
        if (ShizukuBridge.state.value.canExecute) {
            ShizukuBridge.refreshDevSnapshot()
        }
        audioStatus = NativeEngine.getAudioStreamStatus()
        latencyMs = NativeEngine.getLatencyMillis()
        bigCorePinned = NativeEngine.isAudioThreadPinnedToBigCores()
    }

    fun copyText(label: String, value: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, value))
        Toast.makeText(context, "Copiado: $label", Toast.LENGTH_SHORT).show()
    }

    if (showRestartConfirm) {
        AlertDialog(
            onDismissRequest = { showRestartConfirm = false },
            containerColor = v.bgPopup,
            title = {
                Text(
                    "Reiniciar para aplicar HWUI?",
                    color = v.textPrimary,
                    fontFamily = v.titleFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 15.sp
                )
            },
            text = {
                Text(
                    "O Android só troca Vulkan (SkiaVK) ↔ OpenGL ES (SkiaGL) quando o processo é reiniciado. Salve seu projeto antes de continuar.",
                    color = v.textSecondary,
                    fontFamily = v.bodyFont,
                    fontSize = 12.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestartConfirm = false
                        scope.launch { ShizukuBridge.restartSelfViaShizuku() }
                    },
                    modifier = Modifier.testTag("shizuku_confirm_restart_btn")
                ) {
                    Text("REINICIAR", color = v.accentPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestartConfirm = false }) {
                    Text("CANCELAR", color = v.textSecondary)
                }
            }
        )
    }

    activeHelpTopic?.let { topic ->
        ShizukuHelpDialog(topic = topic, onDismiss = { activeHelpTopic = null })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_shizuku_tab_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Shizuku Authorization Status Card
        ShizukuStatusCard(
            state = state,
            onRequestPermission = {
                val requested = ShizukuBridge.requestPermission()
                if (!requested) {
                    Toast.makeText(
                        context,
                        "Inicie o serviço no app Shizuku primeiro.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onOpenShizuku = {
                if (!ShizukuBridge.openShizukuManager(context)) {
                    Toast.makeText(
                        context,
                        "App Shizuku não encontrado neste aparelho.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onRefresh = {
                scope.launch {
                    ShizukuBridge.refreshStatus()
                    if (ShizukuBridge.state.value.canExecute) {
                        ShizukuBridge.refreshDevSnapshot()
                    }
                    audioStatus = NativeEngine.getAudioStreamStatus()
                    latencyMs = NativeEngine.getLatencyMillis()
                    bigCorePinned = NativeEngine.isAudioThreadPinnedToBigCores()
                }
            }
        )

        val enabled = state.canExecute && !state.isBusy

        // 2. Vulkan / OpenGL ES Switch via Shizuku
        DevSectionHeader("GRÁFICOS • VULKAN ↔ OPENGL ES (HWUI)", ShizukuHelpTopics.HWUI_RENDERER) { activeHelpTopic = it }
        val activeProp = state.snapshot.hwuiRenderer.ifBlank {
            capabilities?.hwuiRendererProp.orEmpty()
        }
        DevLabelWithInfo(
            text = "debug.hwui.renderer = ${activeProp.ifBlank { "(padrão do sistema)" }}",
            monospace = true,
            topic = ShizukuHelpTopics.HWUI_RENDERER,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GraphicsBackend.entries.forEach { backend ->
                val active = when (backend) {
                    GraphicsBackend.SYSTEM_DEFAULT -> activeProp.isBlank()
                    GraphicsBackend.OPENGL_ES -> activeProp.equals("skiagl", ignoreCase = true)
                    GraphicsBackend.VULKAN -> activeProp.equals("skiavk", ignoreCase = true)
                }
                val supported = backend != GraphicsBackend.VULKAN || (capabilities?.hasVulkan != false)
                ShizukuChipButton(
                    label = if (supported) backend.label else "VK N/A",
                    selected = active,
                    enabled = enabled && supported,
                    accent = v.accentSecondary,
                    testTagName = "shizuku_hwui_${backend.id}",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onUpdateGraphicsSettings(
                            graphicsSettings.copy(
                                devModeEnabled = true,
                                preferredBackend = backend
                            )
                        )
                        scope.launch {
                            val res = ShizukuBridge.applyGraphicsBackend(backend)
                            Toast.makeText(
                                context,
                                if (res.isSuccess) "HWUI → ${backend.label} (reinicie o app)"
                                else "Falha: ${res.stderr.ifBlank { "erro ${res.exitCode}" }}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShizukuActionButton(
                label = "VER PIPELINE ATIVA",
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_read_pipeline_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.readGfxPipelineDiagnostics() } }
            )
            ShizukuActionButton(
                label = "REINICIAR APP",
                enabled = enabled,
                accent = v.accentPrimary,
                testTagName = "shizuku_restart_app_btn",
                modifier = Modifier.weight(1f),
                onClick = { showRestartConfirm = true }
            )
        }
        if (state.snapshot.gfxPipelineReport.isNotBlank()) {
            ShizukuReportBox(
                title = "GFXINFO PIPELINE",
                content = state.snapshot.gfxPipelineReport,
                onCopy = { copyText("Pipeline GFX", state.snapshot.gfxPipelineReport) }
            )
        }

        // 3. Real Audio Engine / Oboe / AAudio Low-Latency Developer Controls
        DevSectionHeader("ÁUDIO • MOTOR OBOE / AAUDIO (DEV)", ShizukuHelpTopics.OBOE_TELEMETRY) { activeHelpTopic = it }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgSurface)
                .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Oboe: ${audioStatus.apiName} • ${if (audioStatus.isExclusive) "EXCLUSIVE" else "SHARED"} • ${audioStatus.sampleRate}Hz • ${audioStatus.framesPerBurst} frames",
                    color = v.textPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = v.bodyFont,
                    modifier = Modifier.weight(1f)
                )
                DevInfoIconButton("Info Oboe Telemetry", ShizukuHelpTopics.OBOE_TELEMETRY) { activeHelpTopic = it }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Latência real: ${"%.2f".format(latencyMs)} ms • Big-Core: ${if (bigCorePinned) "ATIVO" else "PADRÃO"} • Bit-Perfect: ${if (audioStatus.bitPerfectEnabled) "ON" else "OFF"}",
                    color = v.textSecondary,
                    fontSize = 9.sp,
                    fontFamily = v.bodyFont,
                    modifier = Modifier.weight(1f)
                )
                DevInfoIconButton("Info Latência e Big-Core", ShizukuHelpTopics.BIG_CORE_AND_LATENCY) { activeHelpTopic = it }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MMAP: ${state.snapshot.aaudioMmapPolicy.ifBlank { "?" }} • Exclusive: ${state.snapshot.aaudioMmapExclusivePolicy.ifBlank { "?" }} • BurstMin: ${state.snapshot.aaudioHwBurstMinUsec.ifBlank { "?" }}µs",
                    color = v.accentPrimary,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.weight(1f)
                )
                DevInfoIconButton("Info MMAP / BurstMin", ShizukuHelpTopics.MMAP_POLICY) { activeHelpTopic = it }
            }
        }

        DevLabelWithInfo(
            text = "AAUDIO MMAP POLICY (aaudio.mmap_policy)",
            bold = true,
            topic = ShizukuHelpTopics.MMAP_POLICY,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1 to "NEVER (1)", 2 to "AUTO (2)", 3 to "ALWAYS (3)").forEach { (p, lbl) ->
                ShizukuChipButton(
                    label = lbl,
                    selected = state.snapshot.aaudioMmapPolicy == p.toString(),
                    enabled = enabled,
                    accent = v.accentPrimary,
                    testTagName = "shizuku_mmap_$p",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setAaudioMmapPolicy(p) } }
                )
            }
        }

        DevLabelWithInfo(
            text = "AAUDIO EXCLUSIVE POLICY (aaudio.mmap_exclusive_policy)",
            bold = true,
            topic = ShizukuHelpTopics.EXCLUSIVE_POLICY,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1 to "NEVER (1)", 2 to "AUTO (2)", 3 to "ALWAYS (3)").forEach { (p, lbl) ->
                ShizukuChipButton(
                    label = lbl,
                    selected = state.snapshot.aaudioMmapExclusivePolicy == p.toString(),
                    enabled = enabled,
                    accent = v.accentPrimary,
                    testTagName = "shizuku_mmap_ex_$p",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setAaudioMmapExclusivePolicy(p) } }
                )
            }
        }

        DevLabelWithInfo(
            text = "HW BURST MÍNIMO (aaudio.hw_burst_min_usec)",
            bold = true,
            topic = ShizukuHelpTopics.HW_BURST_MIN,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(1000, 2000, 4000).forEach { usec ->
                ShizukuChipButton(
                    label = "${usec}µs",
                    selected = state.snapshot.aaudioHwBurstMinUsec == usec.toString(),
                    enabled = enabled,
                    accent = v.accentPrimary,
                    testTagName = "shizuku_hw_burst_$usec",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setAaudioHwBurstMinUsec(usec) } }
                )
            }
        }

        // Toggle Audio Offload Disable + Bit-Perfect Oboe directly
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DevLabelWithInfo(
                text = "OFFLOAD & BIT-PERFECT",
                bold = true,
                topic = ShizukuHelpTopics.AUDIO_OFFLOAD,
                onShowHelp = { activeHelpTopic = it },
                modifier = Modifier.weight(1f)
            )
            DevInfoIconButton("Info Bit-Perfect", ShizukuHelpTopics.BIT_PERFECT) { activeHelpTopic = it }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val offloadDisabled = state.snapshot.audioOffloadDisable.equals("true", ignoreCase = true)
            ShizukuActionButton(
                label = if (offloadDisabled) "OFFLOAD: OFF" else "DESATIVAR OFFLOAD",
                enabled = enabled,
                accent = if (offloadDisabled) Color(0xFF34C759) else v.accentSecondary,
                testTagName = "shizuku_audio_offload_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.setAudioOffloadDisable(!offloadDisabled) } }
            )
            ShizukuActionButton(
                label = if (audioStatus.bitPerfectEnabled) "BIT-PERFECT: ON" else "BIT-PERFECT: OFF",
                enabled = true,
                accent = if (audioStatus.bitPerfectEnabled) Color(0xFF34C759) else v.accentPrimary,
                testTagName = "shizuku_toggle_bitperfect_btn",
                modifier = Modifier.weight(1f),
                onClick = {
                    val next = !audioStatus.bitPerfectEnabled
                    NativeEngine.setBitPerfectMode(next, 0)
                    audioStatus = NativeEngine.getAudioStreamStatus()
                    latencyMs = NativeEngine.getLatencyMillis()
                }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShizukuActionButton(
                label = "AUDIO FLINGER",
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_dump_audioflinger_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.readAudioFlingerDump() } }
            )
            ShizukuActionButton(
                label = "AAUDIO DUMP",
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_dump_aaudio_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.readAaudioDump() } }
            )
            ShizukuActionButton(
                label = "CPU / TEMP",
                enabled = enabled,
                accent = v.accentPrimary,
                testTagName = "shizuku_dump_cpu_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.readCpuGovernorSnapshot() } }
            )
        }
        if (state.snapshot.audioTelemetryReport.isNotBlank()) {
            ShizukuReportBox(
                title = "TELEMETRIA DE ÁUDIO / CPU",
                content = state.snapshot.audioTelemetryReport,
                onCopy = { copyText("Telemetria Audio", state.snapshot.audioTelemetryReport) }
            )
        }

        // 4. Studio Performance & Power Management
        DevSectionHeader("PERFORMANCE DE ESTÚDIO & ENERGIA", ShizukuHelpTopics.FIXED_PERF_MODE) { activeHelpTopic = it }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShizukuActionButton(
                label = "PERF FIXA ON",
                enabled = enabled,
                accent = Color(0xFF34C759),
                testTagName = "shizuku_fixed_perf_on_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.setFixedPerformanceMode(true) } }
            )
            ShizukuActionButton(
                label = "PERF FIXA OFF",
                enabled = enabled,
                accent = v.borderColor,
                testTagName = "shizuku_fixed_perf_off_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.setFixedPerformanceMode(false) } }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShizukuActionButton(
                label = if (state.snapshot.isDozeWhitelisted) "DOZE: ISENTO ✓" else "ISENTAR DO DOZE",
                enabled = enabled,
                accent = if (state.snapshot.isDozeWhitelisted) Color(0xFF34C759) else v.accentPrimary,
                testTagName = "shizuku_doze_whitelist_btn",
                modifier = Modifier.weight(1f),
                onClick = {
                    scope.launch {
                        ShizukuBridge.setDozeWhitelist(!state.snapshot.isDozeWhitelisted)
                    }
                }
            )
            ShizukuActionButton(
                label = "APPOPS ESTÚDIO",
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_appops_btn",
                modifier = Modifier.weight(1f),
                onClick = { scope.launch { ShizukuBridge.grantStudioAppOps() } }
            )
        }

        DevLabelWithInfo(
            text = "TELA SEMPRE ATIVA (svc power stayon)",
            bold = true,
            topic = ShizukuHelpTopics.STAY_ON,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf("false" to "NORMAL", "usb" to "USB", "true" to "SEMPRE").forEach { (mode, lbl) ->
                ShizukuChipButton(
                    label = lbl,
                    selected = (mode == "false" && state.snapshot.stayOnSetting in listOf("", "0", "null")),
                    enabled = enabled,
                    accent = v.accentPrimary,
                    testTagName = "shizuku_stayon_$mode",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setStayOnMode(mode) } }
                )
            }
        }

        DevLabelWithInfo(
            text = "REFRESH RATE DO SISTEMA (settings system)",
            bold = true,
            topic = ShizukuHelpTopics.REFRESH_RATE,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0 to "AUTO", 60 to "60Hz", 90 to "90Hz", 120 to "120Hz").forEach { (hz, lbl) ->
                val cur = state.snapshot.peakRefreshRate.toFloatOrNull()?.toInt() ?: 0
                ShizukuChipButton(
                    label = lbl,
                    selected = if (hz == 0) cur == 0 else cur == hz,
                    enabled = enabled,
                    accent = v.accentSecondary,
                    testTagName = "shizuku_hz_$hz",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setSystemRefreshRate(hz) } }
                )
            }
        }

        // 5. Developer UI / Layout / GPU Debug Overlays
        DevSectionHeader("DEBUG DE LAYOUT & GPU (DESENVOLVEDOR)", ShizukuHelpTopics.GPU_DEBUG_OVERLAYS) { activeHelpTopic = it }
        DevLabelWithInfo(
            text = "ESCALA DE ANIMAÇÃO (window/transition/animator)",
            bold = true,
            topic = ShizukuHelpTopics.ANIM_SCALE,
            onShowHelp = { activeHelpTopic = it }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(0f to "0x (SNAP)", 0.5f to "0.5x", 1f to "1.0x").forEach { (scale, lbl) ->
                val active = state.snapshot.windowAnimScale.toFloatOrNull() == scale
                ShizukuChipButton(
                    label = lbl,
                    selected = active,
                    enabled = enabled,
                    accent = v.accentSecondary,
                    testTagName = "shizuku_anim_${lbl.take(3)}",
                    modifier = Modifier.weight(1f),
                    onClick = { scope.launch { ShizukuBridge.setAnimationScale(scale) } }
                )
            }
        }

        val layoutBoundsOn = state.snapshot.debugLayout.equals("true", ignoreCase = true)
        val overdrawOn = state.snapshot.hwuiOverdraw.equals("show", ignoreCase = true)
        val profileBarsOn = state.snapshot.hwuiProfile.equals("visual_bars", ignoreCase = true)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ShizukuChipButton(
                label = if (layoutBoundsOn) "BOUNDS: ON" else "LAYOUT BOUNDS",
                selected = layoutBoundsOn,
                enabled = enabled,
                accent = v.accentPrimary,
                testTagName = "shizuku_debug_layout_btn",
                modifier = Modifier.sizeIn(minWidth = 108.dp),
                onClick = { scope.launch { ShizukuBridge.setDebugLayoutBounds(!layoutBoundsOn) } }
            )
            ShizukuChipButton(
                label = if (overdrawOn) "OVERDRAW: ON" else "GPU OVERDRAW",
                selected = overdrawOn,
                enabled = enabled,
                accent = v.accentPrimary,
                testTagName = "shizuku_overdraw_btn",
                modifier = Modifier.sizeIn(minWidth = 108.dp),
                onClick = { scope.launch { ShizukuBridge.setHwuiOverdraw(!overdrawOn) } }
            )
            ShizukuChipButton(
                label = if (profileBarsOn) "BARRAS GPU: ON" else "BARRAS GPU",
                selected = profileBarsOn,
                enabled = enabled,
                accent = v.accentPrimary,
                testTagName = "shizuku_hwui_bars_btn",
                modifier = Modifier.sizeIn(minWidth = 104.dp),
                onClick = { scope.launch { ShizukuBridge.setHwuiProfileBars(!profileBarsOn) } }
            )
            ShizukuChipButton(
                label = "NO HW OVERLAYS",
                selected = false,
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_disable_overlays_btn",
                modifier = Modifier.sizeIn(minWidth = 114.dp),
                onClick = { scope.launch { ShizukuBridge.setDisableHwOverlays(true) } }
            )
            ShizukuChipButton(
                label = "AUTO OVERLAYS",
                selected = false,
                enabled = enabled,
                accent = v.accentSecondary,
                testTagName = "shizuku_enable_overlays_btn",
                modifier = Modifier.sizeIn(minWidth = 114.dp),
                onClick = { scope.launch { ShizukuBridge.setDisableHwOverlays(false) } }
            )
        }

        // 6. Real Execution Log
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            DevSectionHeader("LOG REAL DE COMANDOS SHIZUKU")
            if (state.logs.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .clickable { ShizukuBridge.clearLogs() }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("LIMPAR", color = v.textSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (state.logs.isEmpty()) {
            Text(
                text = "Nenhum comando executado ainda. Autorize o Shizuku acima para aplicar ajustes reais.",
                color = v.textSecondary,
                fontSize = 9.sp,
                fontFamily = v.bodyFont
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.bgPanel)
                    .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.logs.take(5).forEach { entry ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { copyText(entry.label, "${entry.command}\n${entry.output}") }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${entry.timestamp} • ${entry.label}",
                                color = if (entry.isSuccess) Color(0xFF34C759) else Color(0xFFFF453A),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.bodyFont
                            )
                            Text(
                                text = "exit ${entry.exitCode}",
                                color = if (entry.isSuccess) Color(0xFF34C759) else Color(0xFFFF453A),
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Text(
                            text = entry.output.take(260),
                            color = v.textSecondary,
                            fontSize = 8.sp,
                            lineHeight = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Text(
            text = "Observação: em alguns celulares (ROMs bloqueadas), certas propriedades setprop como aaudio.hw_burst_min_usec ou audio.offload.disable exigem root; o log acima mostra sempre o resultado real retornado pelo Android.",
            color = v.textSecondary,
            fontSize = 8.sp,
            lineHeight = 11.sp,
            fontFamily = v.bodyFont
        )
    }
}

@Composable
private fun ShizukuStatusCard(
    state: ShizukuState,
    onRequestPermission: () -> Unit,
    onOpenShizuku: () -> Unit,
    onRefresh: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val statusColor = when (state.authStatus) {
        ShizukuAuthStatus.READY_ROOT,
        ShizukuAuthStatus.READY_SHELL,
        ShizukuAuthStatus.READY_OTHER -> Color(0xFF34C759)
        ShizukuAuthStatus.PERMISSION_REQUIRED -> Color(0xFFFFB300)
        ShizukuAuthStatus.SERVICE_STOPPED -> v.accentSecondary
        ShizukuAuthStatus.NOT_INSTALLED -> Color(0xFFFF453A)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(v.bgSurface)
            .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.14f)
            .border(1.5.dp, statusColor.copy(alpha = 0.75f), RoundedCornerShape(v.cornerRadiusDp))
            .padding(10.dp)
            .testTag("shizuku_status_card"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "SHIZUKU • ${state.authStatus.label}",
                    color = statusColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = v.titleFont
                )
                val subtitle = when {
                    state.isBusy -> "Executando comando via Shizuku..."
                    state.canExecute -> "App autorizado na lista do Shizuku.${if (state.snapshot.lastRefreshedAt.isNotBlank()) " Sync: ${state.snapshot.lastRefreshedAt}" else ""}"
                    !state.isInstalled -> "Instale e inicie o app Shizuku para liberar comandos ADB sem PC."
                    !state.isBinderAlive -> "Abra o Shizuku e toque em 'Iniciar' (Depuração sem fio)."
                    else -> "Toque em AUTORIZAR para o app aparecer liberado no Shizuku."
                }
                Text(
                    text = subtitle,
                    color = v.textSecondary,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontFamily = v.bodyFont
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (state.isBinderAlive && !state.isPermissionGranted) {
                ShizukuActionButton(
                    label = "AUTORIZAR SHIZUKU",
                    enabled = true,
                    accent = Color(0xFFFFB300),
                    testTagName = "shizuku_authorize_btn",
                    modifier = Modifier.weight(1.3f),
                    onClick = onRequestPermission
                )
            }
            if (state.isInstalled) {
                ShizukuActionButton(
                    label = "ABRIR SHIZUKU",
                    enabled = true,
                    accent = v.accentSecondary,
                    testTagName = "shizuku_open_app_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenShizuku
                )
            }
            ShizukuActionButton(
                label = "ATUALIZAR",
                enabled = !state.isBusy,
                accent = v.accentPrimary,
                testTagName = "shizuku_refresh_btn",
                modifier = Modifier.weight(0.9f),
                onClick = onRefresh
            )
        }
    }
}

@Composable
private fun DevSectionHeader(
    text: String,
    topic: ShizukuHelpTopic? = null,
    onShowHelp: ((ShizukuHelpTopic) -> Unit)? = null
) {
    val v = LocalPadForgeVisuals.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = text,
            color = v.accentPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Black,
            fontFamily = v.titleFont
        )
        if (topic != null && onShowHelp != null) {
            DevInfoIconButton(
                contentDesc = "Explicar $text",
                topic = topic,
                onShowHelp = onShowHelp
            )
        }
    }
}

@Composable
private fun DevLabelWithInfo(
    text: String,
    topic: ShizukuHelpTopic,
    onShowHelp: (ShizukuHelpTopic) -> Unit,
    modifier: Modifier = Modifier,
    monospace: Boolean = false,
    bold: Boolean = false
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text,
            color = v.textSecondary,
            fontSize = 9.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            fontFamily = if (monospace) FontFamily.Monospace else v.bodyFont,
            modifier = Modifier.weight(1f)
        )
        DevInfoIconButton(
            contentDesc = "Info: ${topic.title}",
            topic = topic,
            onShowHelp = onShowHelp
        )
    }
}

@Composable
private fun DevInfoIconButton(
    contentDesc: String,
    topic: ShizukuHelpTopic,
    onShowHelp: (ShizukuHelpTopic) -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(28.dp)
            .clip(CircleShape)
            .clickable { onShowHelp(topic) }
            .testTag("shizuku_info_${topic.id}"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Info,
            contentDescription = contentDesc,
            tint = v.accentSecondary,
            modifier = Modifier.size(16.dp)
        )
    }
}

private data class ShizukuHelpTopic(
    val id: String,
    val title: String,
    val dawRole: String,
    val impact: String,
    val whenToUse: String
)

private object ShizukuHelpTopics {
    val HWUI_RENDERER = ShizukuHelpTopic(
        id = "hwui_renderer",
        title = "API Gráfica HWUI (Vulkan / OpenGL ES)",
        dawRole = "Define se o Android desenha os pads, waveforms e mixer usando SkiaVK (Vulkan) ou SkiaGL (OpenGL ES).",
        impact = "Vulkan costuma reduzir overhead da CPU na UI em aparelhos modernos; OpenGL ES pode ser mais estável em GPUs antigas.",
        whenToUse = "Teste Vulkan se notar travamentos ao dar zoom; volte para Padrão ou OpenGL se houver falhas visuais. Requer reiniciar o app."
    )
    val OBOE_TELEMETRY = ShizukuHelpTopic(
        id = "oboe_telemetry",
        title = "Telemetria Oboe / AAudio",
        dawRole = "Mostra a API nativa ativa (AAudio ou OpenSL ES), modo de compartilhamento, taxa (Hz) e tamanho do burst.",
        impact = "EXCLUSIVE + burst menor = resposta de toque quase instantânea; SHARED adiciona mistura do sistema e mais latência.",
        whenToUse = "Use para confirmar se o motor abriu no caminho de baixa latência após plugar fones USB ou alterar políticas MMAP."
    )
    val BIG_CORE_AND_LATENCY = ShizukuHelpTopic(
        id = "big_core_latency",
        title = "Latência Real & Big-Core Pinning",
        dawRole = "Exibe o atraso estimado do buffer de áudio (ms) e se a thread de áudio está fixada nos núcleos mais rápidos da CPU.",
        impact = "Fixar em núcleos grandes evita engasgos (xruns) durante batidas densas e automações pesadas, gastando um pouco mais de bateria.",
        whenToUse = "Ideal manter ativo ao tocar pads ao vivo ou usar muitos plugins; não precisa alterar em uso leve."
    )
    val MMAP_POLICY = ShizukuHelpTopic(
        id = "mmap_policy",
        title = "AAudio MMAP Policy",
        dawRole = "Controla se o AAudio escreve direto na memória compartilhada do driver de áudio, pulando camadas do Android.",
        impact = "ALWAYS (3) reduz latência drasticamente, mas pode causar estalos ou silêncio em ROMs/DACs incompatíveis.",
        whenToUse = "Use AUTO (2) no dia a dia; teste ALWAYS (3) se quiser latência mínima e volte para AUTO se o som falhar."
    )
    val EXCLUSIVE_POLICY = ShizukuHelpTopic(
        id = "exclusive_policy",
        title = "AAudio Exclusive Policy",
        dawRole = "Permite que a DAW assuma controle exclusivo do endpoint de áudio sem passar pelo mixer do sistema.",
        impact = "Menor jitter e resposta mais firme em pads e teclado MIDI, mas silencia notificações/outros apps durante o uso.",
        whenToUse = "Ative ALWAYS (3) para sessões focadas de produção; use AUTO (2) se precisar alternar entre apps com áudio."
    )
    val HW_BURST_MIN = ShizukuHelpTopic(
        id = "hw_burst_min",
        title = "HW Burst Mínimo (µs)",
        dawRole = "Define o tamanho mínimo de bloco (em microssegundos) negociado com o hardware de áudio.",
        impact = "1000µs dá menor atraso ao tocar, porém aumenta risco de xruns; 4000µs é mais seguro e estável.",
        whenToUse = "Tente 2000µs como equilíbrio; baixe para 1000µs em aparelhos potentes ou suba para 4000µs se ouvir cliques."
    )
    val AUDIO_OFFLOAD = ShizukuHelpTopic(
        id = "audio_offload",
        title = "Audio Offload (Desativar)",
        dawRole = "Impede que o Android desvie áudio para coprocessadores de economia de energia com buffers gigantes.",
        impact = "Mantém o processamento no caminho direto de baixa latência e evita variações de tempo em loops.",
        whenToUse = "Recomendado desligar o offload (OFFLOAD: OFF) durante produção musical e gravação ao vivo."
    )
    val BIT_PERFECT = ShizukuHelpTopic(
        id = "bit_perfect",
        title = "Modo Bit-Perfect (USB DAC)",
        dawRole = "Tenta casar a taxa do motor com a taxa nativa do DAC USB externo, evitando reamostragem.",
        impact = "Preserva fidelidade máxima e clareza em fones/interfaces USB, com leve aumento de uso se rodar em 96kHz.",
        whenToUse = "Ative quando conectar uma interface de áudio/DAC USB; em alto-falante interno não tem efeito."
    )
    val FIXED_PERF_MODE = ShizukuHelpTopic(
        id = "fixed_perf_mode",
        title = "Performance Fixa, Doze & AppOps",
        dawRole = "Mantém clocks da CPU estáveis (Perf Fixa), isenta o app de hibernação (Doze) e libera prioridades de estúdio (AppOps).",
        impact = "Reduz quedas de FPS e xruns causados por economia de energia agressiva durante gravações longas.",
        whenToUse = "Ative ao produzir projetos pesados ou gravar ao vivo; desative Perf Fixa depois para poupar bateria."
    )
    val STAY_ON = ShizukuHelpTopic(
        id = "stay_on",
        title = "Tela Sempre Ativa (StayOn)",
        dawRole = "Impede que a tela desligue automaticamente enquanto o cabo USB ou carregador estiver conectado.",
        impact = "Evita perda de foco e cortes de áudio em apresentações, MIDI USB ou gravação de takes longos.",
        whenToUse = "Use USB no estúdio; volte para NORMAL após terminar para evitar aquecimento/consumo."
    )
    val REFRESH_RATE = ShizukuHelpTopic(
        id = "refresh_rate",
        title = "Taxa de Atualização (Refresh Rate)",
        dawRole = "Fixa a frequência da tela (60/90/120Hz) para suavizar o movimento da agulha (playhead) e zoom em waveforms.",
        impact = "90/120Hz deixa a UI muito mais fluida; 60Hz economiza bateria e reduz carga térmica em projetos grandes.",
        whenToUse = "Escolha 90/120Hz se o aparelho aguenta bem; use AUTO ou 60Hz se esquentar."
    )
    val ANIM_SCALE = ShizukuHelpTopic(
        id = "anim_scale",
        title = "Escala de Animação do Sistema",
        dawRole = "Controla a velocidade de transições de janelas e pop-ups do Android.",
        impact = "0x (SNAP) abre diálogos e abas instantaneamente com menos trabalho de GPU durante a produção.",
        whenToUse = "Use 0.5x ou 0x para fluxo ágil estilo MPC/hardware; volte a 1.0x quando quiser animações padrão."
    )
    val GPU_DEBUG_OVERLAYS = ShizukuHelpTopic(
        id = "gpu_debug_overlays",
        title = "Overlays de Debug (Layout/Overdraw/GPU)",
        dawRole = "Ferramentas de diagnóstico visual do Android para achar gargalos de desenho, overdraw e limites de toque.",
        impact = "Não melhora áudio nem FPS por si só — adiciona sobreposições na tela para inspeção técnica.",
        whenToUse = "Ative apenas enquanto investiga travamentos de UI; deixe desligado ao produzir."
    )
}

@Composable
private fun ShizukuHelpDialog(
    topic: ShizukuHelpTopic,
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = v.bgPopup,
        title = {
            Text(
                text = topic.title,
                color = v.textPrimary,
                fontFamily = v.titleFont,
                fontWeight = FontWeight.Black,
                fontSize = 14.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "O que faz na DAW:\n${topic.dawRole}",
                    color = v.textPrimary,
                    fontFamily = v.bodyFont,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
                Text(
                    text = "Latência / estabilidade:\n${topic.impact}",
                    color = v.textSecondary,
                    fontFamily = v.bodyFont,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
                Text(
                    text = "Quando usar:\n${topic.whenToUse}",
                    color = v.accentSecondary,
                    fontFamily = v.bodyFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("shizuku_help_close_btn")
            ) {
                Text("ENTENDI", color = v.accentPrimary, fontWeight = FontWeight.Black)
            }
        }
    )
}

@Composable
private fun ShizukuChipButton(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    accent: Color,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(
                when {
                    selected -> accent
                    !enabled -> v.bgPanel.copy(alpha = 0.45f)
                    else -> v.bgSurface
                }
            )
            .border(
                1.dp,
                when {
                    selected -> accent
                    !enabled -> v.borderColor.copy(alpha = 0.45f)
                    else -> v.borderColor
                },
                RoundedCornerShape(v.cornerRadiusDp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = when {
                selected -> Color.Black
                !enabled -> v.textSecondary.copy(alpha = 0.6f)
                else -> v.textPrimary
            },
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = v.bodyFont,
            maxLines = 1
        )
    }
}

@Composable
private fun ShizukuActionButton(
    label: String,
    enabled: Boolean,
    accent: Color,
    testTagName: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (enabled) accent.copy(alpha = 0.16f) else v.bgPanel.copy(alpha = 0.45f))
            .border(1.dp, if (enabled) accent else v.borderColor.copy(alpha = 0.4f), RoundedCornerShape(v.cornerRadiusDp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp)
            .testTag(testTagName),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) accent else v.textSecondary.copy(alpha = 0.55f),
            fontSize = 9.sp,
            fontWeight = FontWeight.Black,
            fontFamily = v.titleFont,
            maxLines = 1
        )
    }
}

@Composable
private fun ShizukuReportBox(
    title: String,
    content: String,
    onCopy: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(v.bgPanel)
            .border(1.dp, v.borderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onCopy)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                color = v.accentSecondary,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.titleFont
            )
            Text(
                text = "TOQUE P/ COPIAR",
                color = v.textSecondary,
                fontSize = 8.sp,
                fontFamily = v.bodyFont
            )
        }
        Spacer(modifier = Modifier.width(2.dp))
        Text(
            text = content.take(900),
            color = v.textPrimary,
            fontSize = 8.sp,
            lineHeight = 11.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}
