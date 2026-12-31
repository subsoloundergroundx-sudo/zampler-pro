package com.example.ui.dialogs

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.ui.graphics.GraphicsCapabilities
import com.example.ui.graphics.GraphicsSettings
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.BgScaleMode
import com.example.ui.theme.LocalPadForgeVisuals
import com.example.ui.theme.MaterialYouSeed
import com.example.ui.theme.Wp8Accent
import com.example.media.InAppRecConfig
import com.example.media.InAppRecState
import com.example.ui.theme.xperiaSkeuomorphicBevel

@Composable
fun AppSettingsDialog(
    currentTheme: AppThemeStyle,
    currentWp8Accent: Wp8Accent,
    liveTilesEnabled: Boolean,
    audioRouteLabel: String,
    sampleRateHz: Int,
    bufferSizeFrames: Int,
    fixedVelocity: Float,
    onSelectTheme: (AppThemeStyle) -> Unit,
    onSelectWp8Accent: (Wp8Accent) -> Unit,
    onToggleLiveTiles: (Boolean) -> Unit,
    onApplyAudioConfig: (sampleRate: Int, framesPerBurst: Int) -> Unit,
    onChangeFixedVelocity: (Float) -> Unit,
    bgImagePath: String? = null,
    bgScaleMode: BgScaleMode = BgScaleMode.CROP,
    bgDimAlpha: Float = 0.58f,
    onPickWallpaper: () -> Unit = {},
    onSelectBgScaleMode: (BgScaleMode) -> Unit = {},
    onChangeBgDimAlpha: (Float) -> Unit = {},
    onClearWallpaper: () -> Unit = {},
    uiScaleDpi: Float = 1.0f,
    onChangeUiScaleDpi: (Float) -> Unit = {},
    iconOnlyUiEnabled: Boolean = false,
    onToggleIconOnlyUi: (Boolean) -> Unit = {},
    isEngineRunning: Boolean = false,
    onOpenProjectMenu: () -> Unit = {},
    onPanicStop: () -> Unit = {},
    onToggleEngine: () -> Unit = {},
    bitPerfectUsbEnabled: Boolean = false,
    isUsbDacConnected: Boolean = false,
    usbSupportedRates: List<Int> = emptyList(),
    onToggleBitPerfectUsb: (Boolean) -> Unit = {},
    smartDisableEnabled: Boolean = true,
    onToggleSmartDisable: (Boolean) -> Unit = {},
    hyperFocusEnabled: Boolean = false,
    onToggleHyperFocus: (Boolean) -> Unit = {},
    materialYouEnabled: Boolean = false,
    materialYouSeed: MaterialYouSeed? = null,
    onToggleMaterialYou: (Boolean) -> Unit = {},
    recCountIn3sEnabled: Boolean = false,
    onToggleRecCountIn3s: (Boolean) -> Unit = {},
    graphicsSettings: GraphicsSettings = GraphicsSettings(),
    graphicsCapabilities: GraphicsCapabilities? = null,
    onUpdateGraphicsSettings: (GraphicsSettings) -> Unit = {},
    inAppRecConfig: InAppRecConfig = InAppRecConfig(),
    inAppRecState: InAppRecState = InAppRecState(),
    onUpdateInAppRecConfig: (InAppRecConfig) -> Unit = {},
    onToggleInAppRecord: () -> Unit = {},
    onPickInAppRecFolder: () -> Unit = {},
    onClearInAppRecFolder: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    var showRecModeConfig by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(0) } // 0 = THEMES, 1 = AUDIO, 2 = GRAPHICS, 3 = SHIZUKU
    var selectedRate by remember(sampleRateHz) { mutableStateOf(if (sampleRateHz == 44100) 44100 else 48000) }
    var selectedBurst by remember(bufferSizeFrames) {
        mutableStateOf(
            when {
                bufferSizeFrames <= 256 -> 192
                bufferSizeFrames <= 512 -> 256
                else -> 512
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        com.example.media.RegisterOverlayWindow()
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(v.cornerRadiusDp))
                .background(v.bgPanel)
                .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.14f)
                .border(1.5.dp, if (v.isSkeuomorphic) Color(0xFF8DA0B8).copy(alpha = 0.65f) else v.accentPrimary, RoundedCornerShape(v.cornerRadiusDp))
                .padding(14.dp)
                .testTag("settings_dialog")
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = if (v.isWp8) "settings" else "SYSTEM SETTINGS",
                        color = v.textPrimary,
                        fontSize = if (v.isWp8) 22.sp else 16.sp,
                        fontWeight = if (v.isWp8) FontWeight.Light else FontWeight.Black,
                        fontFamily = v.titleFont
                    )
                    Text(
                        text = "THEME APPEARANCE • AUDIO HARDWARE",
                        color = v.textSecondary,
                        fontSize = 10.sp,
                        fontFamily = v.bodyFont
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val recActive = inAppRecState.isRecording
                    val recColor = if (recActive) Color(0xFFFF3B30) else v.accentSecondary
                    @OptIn(ExperimentalFoundationApi::class)
                    Box(
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (recActive) Color(0x33FF3B30) else v.bgSurface)
                            .xperiaSkeuomorphicBevel(v.isSkeuomorphic, v.cornerRadiusDp, glossAlpha = 0.16f)
                            .border(1.dp, recColor, RoundedCornerShape(v.cornerRadiusDp))
                            .combinedClickable(
                                onClick = { onToggleInAppRecord() },
                                onLongClick = { showRecModeConfig = true }
                            )
                            .padding(horizontal = 10.dp)
                            .testTag("settings_rec_mode_btn")
                            .semantics {
                                contentDescription = if (recActive) {
                                    "Parar gravação Rec Mode. Segure para configurar."
                                } else {
                                    "Iniciar gravação Rec Mode. Segure para configurar."
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (inAppRecState.isFinalizing) "MUX..." else if (recActive) "● REC" else "REC MODE",
                            color = recColor,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            fontFamily = v.titleFont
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
                            .padding(horizontal = 10.dp)
                            .testTag("settings_close_btn")
                            .semantics { contentDescription = "Close Settings" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("DONE", color = v.accentPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (showRecModeConfig) {
                RecModeConfigDialog(
                    config = inAppRecConfig,
                    state = inAppRecState,
                    onUpdateConfig = onUpdateInAppRecConfig,
                    onToggleRecord = onToggleInAppRecord,
                    onPickOutputFolder = onPickInAppRecFolder,
                    onClearOutputFolder = onClearInAppRecFolder,
                    onDismiss = { showRecModeConfig = false }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick System Actions (PROJ / PANIC / LIVE) moved from TopBar into Settings Gear
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(v.bgSurface)
                        .border(1.dp, v.accentSecondary, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable {
                            onDismiss()
                            onOpenProjectMenu()
                        }
                        .testTag("project_menu_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PROJ",
                        color = v.accentSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(Color(0x33FF3B30))
                        .border(1.dp, Color(0xFFFF3B30), RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onPanicStop() }
                        .testTag("panic_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "PANIC",
                        color = Color(0xFFFF453A),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                        .background(if (isEngineRunning) Color(0x3334C759) else v.bgSurface)
                        .border(1.dp, if (isEngineRunning) Color(0xFF34C759) else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                        .clickable { onToggleEngine() }
                        .testTag("stream_toggle_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isEngineRunning) "LIVE" else "OFF",
                        color = if (isEngineRunning) Color(0xFF34C759) else v.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Section Tabs (48dp height)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf("THEMES", "AUDIO", "GRAPHICS", "SHIZUKU")
                tabs.forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (selected) v.accentPrimary else v.bgSurface)
                            .border(
                                1.dp,
                                if (selected) v.accentPrimary else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .clickable { activeTab = idx }
                            .testTag("settings_tab_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) Color.White else v.textSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = v.titleFont,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (activeTab == 0) {
                    Text(
                        text = "SELECT INTERFACE THEME",
                        color = v.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )

                    // 1. Windows Phone 8 (Metro) — First Theme Option
                    ThemeOptionTile(
                        style = AppThemeStyle.WINDOWS_PHONE_8,
                        selected = currentTheme == AppThemeStyle.WINDOWS_PHONE_8,
                        previewColor = currentWp8Accent.color,
                        testTagName = "theme_option_wp8",
                        onClick = { onSelectTheme(AppThemeStyle.WINDOWS_PHONE_8) }
                    )

                    // 2. Bitwig Studio — Second Theme Option
                    ThemeOptionTile(
                        style = AppThemeStyle.BITWIG,
                        selected = currentTheme == AppThemeStyle.BITWIG,
                        previewColor = Color(0xFFFF6B00),
                        testTagName = "theme_option_bitwig",
                        onClick = { onSelectTheme(AppThemeStyle.BITWIG) }
                    )

                    // 3. Retro Koala Classic
                    ThemeOptionTile(
                        style = AppThemeStyle.RETRO_KOALA,
                        selected = currentTheme == AppThemeStyle.RETRO_KOALA,
                        previewColor = Color(0xFF1CC8F4),
                        testTagName = "theme_option_retro",
                        onClick = { onSelectTheme(AppThemeStyle.RETRO_KOALA) }
                    )

                    // 4. Dark Hardware Synth (Glassmorphic)
                    ThemeOptionTile(
                        style = AppThemeStyle.DARK_HARDWARE_SYNTH,
                        selected = currentTheme == AppThemeStyle.DARK_HARDWARE_SYNTH,
                        previewColor = Color(0xFF00D2FF),
                        testTagName = "theme_option_hardware_synth",
                        onClick = { onSelectTheme(AppThemeStyle.DARK_HARDWARE_SYNTH) }
                    )

                    // 5. Logic Pro
                    ThemeOptionTile(
                        style = AppThemeStyle.LOGIC_PRO,
                        selected = currentTheme == AppThemeStyle.LOGIC_PRO,
                        previewColor = Color(0xFF3587F5),
                        testTagName = "theme_option_logic_pro",
                        onClick = { onSelectTheme(AppThemeStyle.LOGIC_PRO) }
                    )

                    // 6. 8-Bit Lite (Ultra-Low Overhead)
                    ThemeOptionTile(
                        style = AppThemeStyle.EIGHT_BIT_LITE,
                        selected = currentTheme == AppThemeStyle.EIGHT_BIT_LITE,
                        previewColor = Color(0xFF2CE68A),
                        testTagName = "theme_option_8bit_lite",
                        onClick = { onSelectTheme(AppThemeStyle.EIGHT_BIT_LITE) }
                    )

                    // 7. Studio Light (White / Daylight)
                    ThemeOptionTile(
                        style = AppThemeStyle.STUDIO_LIGHT,
                        selected = currentTheme == AppThemeStyle.STUDIO_LIGHT,
                        previewColor = Color(0xFF0078D7),
                        testTagName = "theme_option_studio_light",
                        onClick = { onSelectTheme(AppThemeStyle.STUDIO_LIGHT) }
                    )

                    // 8. Xperia X8 (2010 Skeuomorphic Glossy Dark Glass + Brushed Silver + Timescape Blue)
                    ThemeOptionTile(
                        style = AppThemeStyle.XPERIA_X8,
                        selected = currentTheme == AppThemeStyle.XPERIA_X8,
                        previewColor = Color(0xFF2A9DF4),
                        testTagName = "theme_option_xperia_x8",
                        onClick = { onSelectTheme(AppThemeStyle.XPERIA_X8) }
                    )

                    if (currentTheme == AppThemeStyle.WINDOWS_PHONE_8) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "WINDOWS PHONE 8 ACCENT COLOR",
                            color = v.accentPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = v.titleFont
                        )

                        // Accent color tile grid (every swatch is >= 48dp touch target)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Wp8Accent.values().forEach { accent ->
                                val isSel = currentWp8Accent == accent
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .background(accent.color)
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) Color.White else Color(0xFF222222)
                                        )
                                        .clickable { onSelectWp8Accent(accent) }
                                        .testTag("wp8_accent_${accent.id}")
                                        .semantics { contentDescription = "WP8 Accent ${accent.label}" },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSel) {
                                        Text("✓", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .background(v.bgSurface)
                                .border(1.dp, v.borderColor)
                                .clickable { onToggleLiveTiles(!liveTilesEnabled) }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("live_tiles_toggle"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "LIVE TILES ANIMATION",
                                    color = v.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                                Text(
                                    text = "Flipping WP8 status tiles, pad meters & activity tickers",
                                    color = v.textSecondary,
                                    fontSize = 10.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .background(if (liveTilesEnabled) v.accentPrimary else v.bgPanelElevated)
                                    .border(1.dp, if (liveTilesEnabled) v.accentPrimary else v.borderColor)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = if (liveTilesEnabled) "ON" else "OFF",
                                    color = if (liveTilesEnabled) v.onTileLoaded else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.bodyFont
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (iconOnlyUiEnabled) v.accentPrimary.copy(alpha = 0.14f) else v.bgSurface)
                            .border(
                                1.2.dp,
                                if (iconOnlyUiEnabled) v.accentPrimary else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .clickable { onToggleIconOnlyUi(!iconOnlyUiEnabled) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("settings_icon_only_toggle"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MODO ÍCONES (SEM TEXTO)",
                                color = if (iconOnlyUiEnabled) v.accentPrimary else v.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.titleFont
                            )
                            Text(
                                text = "Usa ícones no lugar dos textos em abas, botões e editor para evitar sobreposição em DPI alto.",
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
                                .background(if (iconOnlyUiEnabled) v.accentPrimary else v.bgPanelElevated)
                                .border(
                                    1.dp,
                                    if (iconOnlyUiEnabled) v.accentPrimary else v.borderColor,
                                    RoundedCornerShape(v.cornerRadiusDp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (iconOnlyUiEnabled) "ON" else "OFF",
                                color = if (iconOnlyUiEnabled) v.onAccentPrimary else v.textPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.titleFont
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "SIZE DPI (ESCALA DA INTERFACE): ${(uiScaleDpi * 100).toInt()}%",
                        color = v.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgSurface)
                            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(0.85f to "85%", 1.0f to "100%", 1.15f to "115%", 1.30f to "130%").forEach { (preset, label) ->
                                val selected = kotlin.math.abs(uiScaleDpi - preset) < 0.03f
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (selected) v.accentPrimary else v.bgPanel)
                                        .border(1.dp, if (selected) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable { onChangeUiScaleDpi(preset) }
                                        .testTag("settings_dpi_preset_${(preset * 100).toInt()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else v.textPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = v.bodyFont
                                    )
                                }
                            }
                        }
                        Slider(
                            value = uiScaleDpi,
                            onValueChange = onChangeUiScaleDpi,
                            valueRange = 0.80f..1.35f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_dpi_slider")
                        )
                        Text(
                            text = "Ajuste automático: em telas estreitas o limite de DPI se adapta para manter tudo sem sobreposição.",
                            color = v.textSecondary,
                            fontSize = 9.sp,
                            lineHeight = 12.sp,
                            fontFamily = v.bodyFont
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "FUNDO DO APP (PNG / JPG / GIF ANIMADO)",
                        color = v.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = v.titleFont
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(v.cornerRadiusDp))
                                .background(v.accentPrimary)
                                .clickable { onPickWallpaper() }
                                .padding(horizontal = 10.dp)
                                .testTag("wallpaper_pick_btn"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (bgImagePath.isNullOrBlank()) "ESCOLHER IMAGEM / GIF" else "TROCAR IMAGEM / GIF",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.titleFont
                            )
                        }
                        if (!bgImagePath.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .weight(0.7f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(v.bgSurface)
                                    .border(1.dp, v.accentRecord, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable { onClearWallpaper() }
                                    .testTag("wallpaper_clear_btn"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "LIMPAR",
                                    color = v.accentRecord,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BgScaleMode.values().forEach { mode ->
                            val sel = bgScaleMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (sel) v.accentPrimary else v.bgSurface)
                                    .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable { onSelectBgScaleMode(mode) }
                                    .testTag("bg_scale_${mode.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = if (sel) Color.White else v.textPrimary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.bodyFont
                                )
                            }
                        }
                    }
                    if (!bgImagePath.isNullOrBlank()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(v.bgSurface)
                                .border(1.dp, v.borderColor)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "ESCURIDÃO OVERLAY: ${(bgDimAlpha * 100).toInt()}%",
                                color = v.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = v.bodyFont
                            )
                            Slider(
                                value = bgDimAlpha,
                                onValueChange = onChangeBgDimAlpha,
                                valueRange = 0.15f..0.90f,
                                modifier = Modifier.fillMaxWidth().testTag("bg_dim_slider")
                            )
                        }
                    }
                    // Material You Dynamic Color (harmonizes ALL UI + Sample Editor with wallpaper/system)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (materialYouEnabled) v.accentPrimary.copy(alpha = 0.14f) else v.bgSurface)
                            .border(
                                1.5.dp,
                                if (materialYouEnabled) v.accentPrimary else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .clickable { onToggleMaterialYou(!materialYouEnabled) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("settings_material_you_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "MATERIAL YOU (CORES DO FUNDO)",
                                    color = if (materialYouEnabled) v.accentPrimary else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                                Text(
                                    text = "Harmoniza pads, mixer, timeline e Editor de Sample com o papel de parede.",
                                    color = v.textSecondary,
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                    fontFamily = v.bodyFont
                                )
                                if (materialYouEnabled && materialYouSeed != null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        listOf(
                                            materialYouSeed.primary,
                                            materialYouSeed.secondary,
                                            androidx.compose.ui.graphics.lerp(materialYouSeed.surfaceBase, materialYouSeed.primary, 0.28f),
                                            materialYouSeed.surfaceBase
                                        ).forEach { sw ->
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(sw)
                                                    .border(1.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (materialYouEnabled) v.accentPrimary else v.bgPanel)
                                    .border(1.dp, if (materialYouEnabled) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable { onToggleMaterialYou(!materialYouEnabled) }
                                    .semantics { contentDescription = "Toggle Material You dynamic color from wallpaper" }
                                    .testTag("settings_material_you_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (materialYouEnabled) "ON" else "OFF",
                                    color = if (materialYouEnabled) v.onAccentPrimary else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                            }
                        }
                    }
                } else if (activeTab == 1) {
                    // AUDIO ENGINE TAB
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(v.bgSurface)
                            .border(1.dp, v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("AUDIO ROUTE & LATENCY", color = v.accentPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            Text("Route: $audioRouteLabel", color = v.textPrimary, fontSize = 12.sp)
                            Text(
                                text = "Latency: ${"%.1f".format(NativeEngine.getLatencyMillis())} ms • XRuns: ${NativeEngine.getXRunCount()} • CPU: ${(NativeEngine.getCpuLoad() * 100f).toInt()}%",
                                color = v.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Bit-Perfect USB-C DAC Mode Toggle & Live Stream Status
                    val streamStatus = remember(sampleRateHz, bufferSizeFrames, bitPerfectUsbEnabled, isUsbDacConnected) {
                        NativeEngine.getAudioStreamStatus()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (bitPerfectUsbEnabled) v.accentPrimary.copy(alpha = 0.14f) else v.bgSurface)
                            .border(
                                1.5.dp,
                                if (bitPerfectUsbEnabled && isUsbDacConnected) v.statusPositive else if (bitPerfectUsbEnabled) v.accentPrimary else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .padding(10.dp)
                            .testTag("settings_bit_perfect_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "BIT-PERFECT USB-C DAC",
                                        color = if (bitPerfectUsbEnabled) v.accentPrimary else v.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = v.titleFont
                                    )
                                    Text(
                                        text = if (isUsbDacConnected) {
                                            val ratesLabel = usbSupportedRates.takeIf { it.isNotEmpty() }
                                                ?.joinToString("/") { "${it / 1000.0}k" }
                                                ?: "${sampleRateHz / 1000.0}k"
                                            "DAC USB detectado • Suporta: $ratesLabel"
                                        } else {
                                            "Aguardando fone/DAC USB-C (otimiza automaticamente)"
                                        },
                                        color = if (isUsbDacConnected) v.statusPositive else v.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = v.bodyFont
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (bitPerfectUsbEnabled) v.accentPrimary else v.bgPanel)
                                        .border(1.dp, if (bitPerfectUsbEnabled) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable { onToggleBitPerfectUsb(!bitPerfectUsbEnabled) }
                                        .semantics { contentDescription = "Toggle Bit-Perfect USB-C DAC mode" }
                                        .testTag("settings_bit_perfect_toggle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (bitPerfectUsbEnabled) "ON" else "OFF",
                                        color = if (bitPerfectUsbEnabled) v.onAccentPrimary else v.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = v.titleFont
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val modeTag = if (streamStatus.isExclusive) "EXCLUSIVE" else "SHARED"
                                val modeColor = if (streamStatus.isExclusive) v.statusPositive else v.statusWarning
                                Text(
                                    text = "${streamStatus.apiName} • $modeTag • ${streamStatus.sampleRate / 1000.0} kHz • ${streamStatus.framesPerBurst}f",
                                    color = modeColor,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.bodyFont
                                )
                            }
                            Text(
                                text = "Modo exclusivo sem SRC depende do driver HAL do aparelho. Em DACs USB compatíveis, entrega saída direta Float em baixa latência.",
                                color = v.textSecondary,
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                fontFamily = v.bodyFont
                            )
                        }
                    }

                    // Smart Disable (FL Studio-style intelligent DSP sleep / CPU saver)
                    val smartStatus = remember(smartDisableEnabled, sampleRateHz, bufferSizeFrames) {
                        NativeEngine.getSmartDisableStatus()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (smartDisableEnabled) v.statusPositive.copy(alpha = 0.12f) else v.bgSurface)
                            .border(
                                1.5.dp,
                                if (smartDisableEnabled) v.statusPositive else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .padding(10.dp)
                            .testTag("settings_smart_disable_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "SMART DISABLE (REPOUSO DE CPU)",
                                        color = if (smartDisableEnabled) v.statusPositive else v.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = v.titleFont
                                    )
                                    val totalPlugins = smartStatus.sleepingPlugins + smartStatus.activePlugins
                                    Text(
                                        text = if (smartDisableEnabled) {
                                            if (totalPlugins > 0) "${smartStatus.sleepingPlugins}/$totalPlugins plugins em repouso"
                                            else "Ativo: suspende plugins silenciosos automaticamente"
                                        } else {
                                            "Desativado: todos os plugins processam sempre"
                                        },
                                        color = v.textSecondary,
                                        fontSize = 10.sp,
                                        fontFamily = v.bodyFont
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                        .clip(RoundedCornerShape(v.cornerRadiusDp))
                                        .background(if (smartDisableEnabled) v.statusPositive else v.bgPanel)
                                        .border(1.dp, if (smartDisableEnabled) v.statusPositive else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                        .clickable { onToggleSmartDisable(!smartDisableEnabled) }
                                        .semantics { contentDescription = "Toggle Smart Disable CPU sleep mode" }
                                        .testTag("settings_smart_disable_toggle"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (smartDisableEnabled) "ON" else "OFF",
                                        color = if (smartDisableEnabled) Color(0xFF0E1014) else v.textPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = v.titleFont
                                    )
                                }
                            }
                            Text(
                                text = if (hyperFocusEnabled) {
                                    "Hiperfoco Máximo ativo (aba Gráficos): cauda reduzida para freezer mais rápido (0,35s seco / 1,2s reverb/delay) e economia em abas ocultas."
                                } else {
                                    "Ao editar MIDI ou arranjo em silêncio, plugins sem sinal entram em repouso após a cauda e acordam na hora quando o áudio volta."
                                },
                                color = if (hyperFocusEnabled) v.statusPositive else v.textSecondary,
                                fontSize = 9.sp,
                                lineHeight = 12.sp,
                                fontFamily = v.bodyFont
                            )
                        }
                    }

                    // FL Studio-style 3-second Count-In Recording toggle
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(v.cornerRadiusDp))
                            .background(if (recCountIn3sEnabled) v.accentRecord.copy(alpha = 0.14f) else v.bgSurface)
                            .border(
                                1.5.dp,
                                if (recCountIn3sEnabled) v.accentRecord else v.borderColor,
                                RoundedCornerShape(v.cornerRadiusDp)
                            )
                            .clickable { onToggleRecCountIn3s(!recCountIn3sEnabled) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("settings_rec_countin_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "REC COUNT-IN 3 SEGUNDOS",
                                    color = if (recCountIn3sEnabled) v.accentRecord else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                                Text(
                                    text = "Contagem regressiva 3… 2… 1… antes de iniciar gravação (estilo FL Studio).",
                                    color = v.textSecondary,
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                    fontFamily = v.bodyFont
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .sizeIn(minWidth = 64.dp, minHeight = 48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (recCountIn3sEnabled) v.accentRecord else v.bgPanel)
                                    .border(1.dp, if (recCountIn3sEnabled) v.accentRecord else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable { onToggleRecCountIn3s(!recCountIn3sEnabled) }
                                    .semantics { contentDescription = "Toggle 3 second recording count-in" }
                                    .testTag("settings_rec_countin_toggle"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (recCountIn3sEnabled) "ON" else "OFF",
                                    color = if (recCountIn3sEnabled) Color.White else v.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = v.titleFont
                                )
                            }
                        }
                    }

                    Text("SAMPLE RATE", color = v.accentPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(44100, 48000).forEach { sr ->
                            val sel = selectedRate == sr
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (sel) v.accentPrimary else v.bgSurface)
                                    .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable {
                                        selectedRate = sr
                                        onApplyAudioConfig(selectedRate, selectedBurst)
                                    }
                                    .testTag("settings_sr_$sr"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("${sr / 1000.0} kHz", color = if (sel) Color.White else v.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text("BUFFER BURST FRAMES", color = v.accentPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(192, 256, 512).forEach { burst ->
                            val sel = selectedBurst == burst
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(v.cornerRadiusDp))
                                    .background(if (sel) v.accentPrimary else v.bgSurface)
                                    .border(1.dp, if (sel) v.accentPrimary else v.borderColor, RoundedCornerShape(v.cornerRadiusDp))
                                    .clickable {
                                        selectedBurst = burst
                                        onApplyAudioConfig(selectedRate, selectedBurst)
                                    }
                                    .testTag("settings_burst_$burst"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("$burst frames", color = if (sel) Color.White else v.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = "FIXED PAD TOUCH VELOCITY: ${(fixedVelocity * 100).toInt()}%",
                        color = v.accentPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = fixedVelocity,
                        onValueChange = onChangeFixedVelocity,
                        valueRange = 0.2f..1.0f,
                        modifier = Modifier.fillMaxWidth().testTag("settings_velocity_slider")
                    )
                } else if (activeTab == 2 && graphicsCapabilities != null) {
                    GraphicsSettingsTab(
                        settings = graphicsSettings,
                        capabilities = graphicsCapabilities,
                        onUpdateSettings = onUpdateGraphicsSettings,
                        hyperFocusEnabled = hyperFocusEnabled,
                        onToggleHyperFocus = onToggleHyperFocus
                    )
                } else if (activeTab == 3) {
                    DevShizukuSettingsTab(
                        graphicsSettings = graphicsSettings,
                        capabilities = graphicsCapabilities,
                        onUpdateGraphicsSettings = onUpdateGraphicsSettings
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionTile(
    style: AppThemeStyle,
    selected: Boolean,
    previewColor: Color,
    testTagName: String,
    onClick: () -> Unit
) {
    val v = LocalPadForgeVisuals.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(v.cornerRadiusDp))
            .background(if (selected) v.accentPrimary.copy(alpha = 0.22f) else v.bgSurface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) v.accentPrimary else v.borderColor,
                shape = RoundedCornerShape(v.cornerRadiusDp)
            )
            .clickable { onClick() }
            .padding(12.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mini Live Tile Swatch Preview
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(
                    when (style) {
                        AppThemeStyle.WINDOWS_PHONE_8 -> Color.Black
                        AppThemeStyle.BITWIG -> Color(0xFF1C1C1E)
                        AppThemeStyle.RETRO_KOALA -> Color(0xFF2B0B1B)
                        AppThemeStyle.DARK_HARDWARE_SYNTH -> Color(0xFF0A0D12)
                        AppThemeStyle.LOGIC_PRO -> Color(0xFF282A2E)
                        AppThemeStyle.EIGHT_BIT_LITE -> Color(0xFF101418)
                        AppThemeStyle.STUDIO_LIGHT -> Color(0xFFF3F5F8)
                        AppThemeStyle.XPERIA_X8 -> Color(0xFF141B26)
                    }
                )
                .border(
                    width = 1.5.dp,
                    color = if (style == AppThemeStyle.XPERIA_X8) Color(0xFF8DA0B8) else previewColor
                ),
            contentAlignment = Alignment.Center
        ) {
            if (style == AppThemeStyle.XPERIA_X8) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.verticalGradient(
                                colors = listOf(Color(0x3DFFFFFF), Color.Transparent, Color(0x55000000))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .background(
                                    androidx.compose.ui.graphics.Brush.verticalGradient(
                                        colors = listOf(Color(0xFF52B4FF), Color(0xFF1F6EB3))
                                    )
                                )
                                .border(0.8.dp, Color(0xFF9EB4CC))
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(Color(0xFF4CD964))
                        )
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    Box(modifier = Modifier.size(14.dp).background(previewColor))
                    Box(modifier = Modifier.size(14.dp).background(previewColor.copy(alpha = 0.55f)))
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = style.label,
                color = v.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = v.titleFont
            )
            Text(
                text = style.subtitle,
                color = v.textSecondary,
                fontSize = 10.sp
            )
        }

        Box(
            modifier = Modifier
                .background(if (selected) v.accentPrimary else Color.Transparent)
                .border(1.dp, if (selected) v.accentPrimary else v.borderColor)
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                text = if (selected) "ACTIVE" else "SELECT",
                color = if (selected) Color.White else v.textSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
