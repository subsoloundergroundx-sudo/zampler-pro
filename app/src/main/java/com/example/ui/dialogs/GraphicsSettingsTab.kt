package com.example.ui.dialogs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.NativeEngine
import com.example.core.PerformanceScheduler
import com.example.shizuku.ShizukuBridge
import com.example.ui.graphics.GraphicsBackend
import com.example.ui.graphics.GraphicsCapabilities
import com.example.ui.graphics.GraphicsSettings
import com.example.ui.graphics.VisualQualityTier
import com.example.ui.graphics.openAndroidDeveloperOptions
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun GraphicsSettingsTab(
    settings: GraphicsSettings,
    capabilities: GraphicsCapabilities,
    onUpdateSettings: (GraphicsSettings) -> Unit,
    hyperFocusEnabled: Boolean = false,
    onToggleHyperFocus: (Boolean) -> Unit = {}
) {
    val v = LocalPadForgeVisuals.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val shizukuState by ShizukuBridge.state.collectAsStateWithLifecycle()
    val activeWorkspace by PerformanceScheduler.workspace.collectAsStateWithLifecycle()
    var showHyperFocusInfo by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ShizukuBridge.init(context)
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copiado: $label", Toast.LENGTH_SHORT).show()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_graphics_tab_content"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Live Pipeline Diagnostics Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgSurface)
                .border(1.dp, v.accentSecondary.copy(alpha = 0.65f), RoundedCornerShape(v.cornerRadiusDp))
                .padding(10.dp)
                .testTag("graphics_diagnostics_card"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "STATUS DO RENDERIZADOR GRÁFICO",
                color = v.accentSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.titleFont
            )
            Text(
                text = "Pipeline ativa: ${capabilities.activePipelineSummary}",
                color = v.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.bodyFont
            )
            Text(
                text = "Aceleração GPU: ${if (capabilities.isHardwareAccelerated) "SIM (HWUI)" else "NÃO"} • Android ${capabilities.androidRelease} (API ${capabilities.androidSdk})",
                color = v.textSecondary,
                fontSize = 10.sp,
                fontFamily = v.bodyFont
            )
            Text(
                text = "Vulkan: ${capabilities.vulkanVersionLabel} • OpenGL ES: ${capabilities.glEsVersion}",
                color = v.textSecondary,
                fontSize = 10.sp,
                fontFamily = v.bodyFont
            )
            Text(
                text = "Tela atual: ${capabilities.currentRefreshRateHz.roundToInt()} Hz (suporta: ${capabilities.supportedRefreshRatesHz.joinToString("/") { "${it}Hz" }})",
                color = v.textSecondary,
                fontSize = 10.sp,
                fontFamily = v.bodyFont
            )
        }

        // 1b. Smart Hyperfocus / Freezer Mode
        val freezerStatus = remember(hyperFocusEnabled, activeWorkspace) {
            NativeEngine.getSmartDisableStatus()
        }
        val totalFreezerPlugins = freezerStatus.sleepingPlugins + freezerStatus.activePlugins
        val focusLabel = PerformanceScheduler.focusStatusLabel(activeWorkspace)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(if (hyperFocusEnabled) v.statusPositive.copy(alpha = 0.14f) else v.bgSurface)
                .border(
                    1.5.dp,
                    if (hyperFocusEnabled) v.statusPositive else v.borderColor,
                    RoundedCornerShape(v.cornerRadiusDp)
                )
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag("settings_hyperfocus_card"),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "HIPERFOCO MÁXIMO (FREEZER)",
                        color = if (hyperFocusEnabled) v.statusPositive else v.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                    Text(
                        text = "Foco: $focusLabel",
                        color = v.textSecondary,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.bodyFont
                    )
                }
                IconButton(
                    onClick = { showHyperFocusInfo = true },
                    modifier = Modifier
                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("settings_hyperfocus_info_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Informações sobre o Hiperfoco Máximo",
                        tint = if (hyperFocusEnabled) v.statusPositive else v.accentSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (hyperFocusEnabled) v.statusPositive else v.bgPanel)
                        .border(
                            1.dp,
                            if (hyperFocusEnabled) v.statusPositive else v.borderColor,
                            RoundedCornerShape(v.cornerRadiusDp)
                        )
                        .clickable { onToggleHyperFocus(!hyperFocusEnabled) }
                        .semantics {
                            contentDescription = "Alternar Hiperfoco Máximo Freezer Inteligente"
                        }
                        .testTag("settings_hyperfocus_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hyperFocusEnabled) "ON" else "OFF",
                        color = if (hyperFocusEnabled) Color(0xFF0E1014) else v.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                }
            }
            Text(
                text = if (hyperFocusEnabled) {
                    if (totalFreezerPlugins > 0) {
                        "Ativo: ${freezerStatus.sleepingPlugins}/$totalFreezerPlugins plugins em freezer • abas ocultas, medidores e efeitos pausados."
                    } else {
                        "Ativo: plugins silenciosos (0,35s seco / 1,2s cauda), abas ocultas, fundos animados e efeitos em freezer."
                    }
                } else {
                    "Coloca plugins ociosos e abas fora da tela em economia para focar CPU/GPU onde você está produzindo."
                },
                color = v.textSecondary,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontFamily = v.bodyFont
            )
        }

        if (showHyperFocusInfo) {
            AlertDialog(
                onDismissRequest = { showHyperFocusInfo = false },
                containerColor = v.bgPanel,
                title = {
                    Text(
                        text = "Hiperfoco Máximo (Freezer)",
                        color = v.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                },
                text = {
                    Text(
                        text = "O que entra em freezer:\n" +
                            "• Plugins sem áudio dormem mais rápido (0,35s em insert seco; 1,2s em reverb/delay) e acordam em 0 ms assim que o sinal volta.\n" +
                            "• Abas fora da tela reduzem leitura de telemetria, medidores e automações.\n" +
                            "• Fundos animados e efeitos decorativos ficam pausados para liberar GPU.\n\n" +
                            "O motor de áudio em tempo real mantém prioridade máxima sem cortes.\n\n" +
                            "Ative em projetos pesados ou ao editar no Piano Roll, Sequencer ou Pads. Desative apenas se quiser manter animações de fundo e medidores globais sempre ativos.",
                        color = v.textSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        fontFamily = v.bodyFont
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { showHyperFocusInfo = false },
                        modifier = Modifier.testTag("settings_hyperfocus_info_ok")
                    ) {
                        Text("ENTENDI", color = v.accentPrimary, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        // 2. Display Refresh Rate (Real Display.Mode selection)
        Text(
            text = "TAXA DE ATUALIZAÇÃO DA TELA (HZ)",
            color = v.accentPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = v.titleFont
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val hzOptions = listOf(0) + capabilities.supportedRefreshRatesHz.take(3)
            hzOptions.forEach { hz ->
                val selected = settings.targetRefreshRateHz == hz
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (selected) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (selected) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onUpdateSettings(settings.copy(targetRefreshRateHz = hz)) }
                        .testTag("graphics_hz_${hz}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hz == 0) "AUTO" else "${hz}Hz",
                        color = if (selected) Color.White else v.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.bodyFont
                    )
                }
            }
        }

        // 3. Real Visual Quality / Smoothness Tier
        Text(
            text = "QUALIDADE VISUAL & FLUIDEZ",
            color = v.accentPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = v.titleFont
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            VisualQualityTier.entries.forEach { tier ->
                val selected = settings.qualityTier == tier
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (selected) v.accentPrimary else v.bgSurface)
                        .border(1.dp, if (selected) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onUpdateSettings(settings.copy(qualityTier = tier)) }
                        .testTag("graphics_quality_${tier.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tier.label,
                        color = if (selected) Color.White else v.textPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.bodyFont
                    )
                }
            }
        }
        Text(
            text = settings.qualityTier.description,
            color = v.textSecondary,
            fontSize = 9.sp,
            fontFamily = v.bodyFont
        )

        // 4. Immediate Smoothness Toggles
        GraphicsToggleRow(
            title = "MEDIDOR DE FPS AO VIVO",
            subtitle = "Mostra FPS e frame-time (ms) no canto da tela via Choreographer.",
            checked = settings.showFpsOverlay,
            testTagName = "graphics_fps_overlay_toggle",
            onToggle = { onUpdateSettings(settings.copy(showFpsOverlay = !settings.showFpsOverlay)) }
        )

        GraphicsToggleRow(
            title = "REDUZIR SOMBRAS E BRILHOS",
            subtitle = "Alivia GPU em celulares mais simples durante zoom e scroll.",
            checked = settings.reduceShadowsAndGlows,
            testTagName = "graphics_reduce_shadows_toggle",
            onToggle = { onUpdateSettings(settings.copy(reduceShadowsAndGlows = !settings.reduceShadowsAndGlows)) }
        )

        GraphicsToggleRow(
            title = "SUAVIZAR MEDIDORES NO GESTO",
            subtitle = "Limita FFT/VU durante pinça ou arraste para manter 60+ FPS.",
            checked = settings.throttleMetersDuringGesture,
            testTagName = "graphics_throttle_meters_toggle",
            onToggle = { onUpdateSettings(settings.copy(throttleMetersDuringGesture = !settings.throttleMetersDuringGesture)) }
        )

        // 5. Developer Graphics Mode (Unlocked manually; default OFF / System Default)
        GraphicsToggleRow(
            title = "MODO DESENVOLVEDOR GRÁFICO",
            subtitle = "Libera a seleção entre OpenGL ES e Vulkan (padrão: sistema).",
            checked = settings.devModeEnabled,
            accentColor = v.accentSecondary,
            testTagName = "graphics_dev_mode_toggle",
            onToggle = { onUpdateSettings(settings.copy(devModeEnabled = !settings.devModeEnabled)) }
        )

        if (settings.devModeEnabled) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                    .background(v.accentSecondary.copy(alpha = 0.08f))
                    .border(1.5.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                    .padding(10.dp)
                    .testTag("graphics_dev_panel"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "BACKEND GRÁFICO PREFERIDO (DEV)",
                    color = v.accentSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    fontFamily = v.titleFont
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GraphicsBackend.entries.forEach { backend ->
                        val selected = settings.preferredBackend == backend
                        val supported = backend != GraphicsBackend.VULKAN || capabilities.hasVulkan
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(
                                    when {
                                        selected -> v.accentSecondary
                                        !supported -> v.bgPanel.copy(alpha = 0.5f)
                                        else -> v.bgSurface
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (selected) v.accentSecondary else v.borderColor,
                                    RoundedCornerShape(v.cornerRadiusDp)
                                )
                                .clickable(enabled = supported) {
                                    onUpdateSettings(settings.copy(preferredBackend = backend))
                                }
                                .testTag("graphics_backend_${backend.id}")
                                .semantics {
                                    contentDescription = "Selecionar backend ${backend.label}"
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (supported) backend.label else "VK N/A",
                                color = if (selected) v.onAccentSecondary else if (supported) v.textPrimary else v.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.bodyFont
                            )
                        }
                    }
                }

                Text(
                    text = "Nota técnica: no Android sem root, a pipeline HWUI (SkiaGL / SkiaVK) é aplicada ao iniciar o app. Use Shizuku abaixo para aplicar direto sem PC, ou copie o comando ADB.",
                    color = v.textSecondary,
                    fontSize = 9.sp,
                    lineHeight = 12.sp,
                    fontFamily = v.bodyFont
                )

                // Direct 1-tap Shizuku button
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(
                            if (shizukuState.canExecute) Color(0xFF34C759).copy(alpha = 0.18f)
                            else v.accentPrimary.copy(alpha = 0.16f)
                        )
                        .border(
                            1.2.dp,
                            if (shizukuState.canExecute) Color(0xFF34C759) else v.accentPrimary,
                            RoundedCornerShape(v.cornerRadiusDp)
                        )
                        .clickable(enabled = !shizukuState.isBusy) {
                            if (shizukuState.canExecute) {
                                scope.launch {
                                    val res = ShizukuBridge.applyGraphicsBackend(settings.preferredBackend)
                                    Toast.makeText(
                                        context,
                                        if (res.isSuccess) "Aplicado via Shizuku: ${settings.preferredBackend.label}. Reinicie o app."
                                        else "Erro Shizuku: ${res.stderr.ifBlank { "exit ${res.exitCode}" }}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            } else if (shizukuState.isBinderAlive) {
                                ShizukuBridge.requestPermission()
                            } else if (!ShizukuBridge.openShizukuManager(context)) {
                                Toast.makeText(
                                    context,
                                    "Instale e inicie o app Shizuku (ou use a aba SHIZUKU).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .testTag("graphics_apply_shizuku_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            shizukuState.isBusy -> "APLICANDO VIA SHIZUKU..."
                            shizukuState.canExecute -> "APLICAR ${settings.preferredBackend.label} VIA SHIZUKU"
                            shizukuState.isBinderAlive -> "AUTORIZAR SHIZUKU P/ APLICAR"
                            else -> "SHIZUKU INATIVO (ABRIR / ABA SHIZUKU)"
                        },
                        color = if (shizukuState.canExecute) Color(0xFF34C759) else v.accentPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                }

                // Copyable ADB commands
                val switchCmd = capabilities.setRendererCommand(settings.preferredBackend)
                val checkCmd = capabilities.checkPipelineCommand()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgPanel)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { copyToClipboard("Comando ${settings.preferredBackend.label}", switchCmd) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("graphics_copy_setprop_cmd")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "TOQUE P/ COPIAR (ALTERNAR):",
                            color = v.accentSecondary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = v.bodyFont
                        )
                        Text(
                            text = switchCmd,
                            color = v.textPrimary,
                            fontSize = 9.sp,
                            fontFamily = v.bodyFont
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(v.bgPanel)
                        .border(1.dp, v.borderColor, RoundedCornerShape(4.dp))
                        .clickable { copyToClipboard("Verificar pipeline ativa", checkCmd) }
                        .padding(horizontal = 10.dp, vertical = 10.dp)
                        .testTag("graphics_copy_check_cmd")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "TOQUE P/ COPIAR (VER QUAL ESTÁ ATIVA):",
                            color = v.accentPrimary,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = v.bodyFont
                        )
                        Text(
                            text = checkCmd,
                            color = v.textPrimary,
                            fontSize = 9.sp,
                            fontFamily = v.bodyFont
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            if (!openAndroidDeveloperOptions(context)) {
                                Toast.makeText(
                                    context,
                                    "Ative as Opções do Desenvolvedor nas Configurações do Android.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .testTag("graphics_open_dev_options_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "ABRIR OPÇÕES DO DESENVOLVEDOR DO ANDROID",
                        color = v.accentSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphicsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color? = null,
    testTagName: String,
    onToggle: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    val activeAccent = accentColor ?: v.accentPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (checked) activeAccent.copy(alpha = 0.12f) else v.bgSurface)
            .border(1.dp, if (checked) activeAccent else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTagName),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = if (checked) activeAccent else v.textPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.titleFont
            )
            Text(
                text = subtitle,
                color = v.textSecondary,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                fontFamily = v.bodyFont
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .sizeIn(minWidth = 56.dp, minHeight = 48.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(if (checked) activeAccent else v.bgPanel)
                .border(1.dp, if (checked) activeAccent else v.borderColor, RoundedCornerShape(v.cornerRadiusDp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (checked) "ON" else "OFF",
                color = if (checked) Color.White else v.textPrimary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.titleFont
            )
        }
    }
}
