package com.example.ui.theme

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppThemeStyle(
    val label: String,
    val subtitle: String,
    val glass: Boolean = false,
    val isLowPower: Boolean = false
) {
    WINDOWS_PHONE_8("Windows Phone 8", "Metro flat tiles, clean geometry & live pulses", false),
    BITWIG("Bitwig Studio", "Charcoal DAW panels, orange/cyan accents & modular grid", false),
    RETRO_KOALA("Retro Koala", "Warm burgundy pads, coral trim & classic sampler vibe", false),
    DARK_HARDWARE_SYNTH("Dark Hardware Synth", "Obsidian smoked glass, OLED cyan/amber LEDs & studio depth", true),
    LOGIC_PRO("Logic Pro", "Graphite studio slate, Logic blue/emerald MIDI regions & crisp dividers", false),
    EIGHT_BIT_LITE("8-Bit Lite", "Ultra-light flat pixel palette, zero animations or gradients", false, isLowPower = true)
}

enum class Wp8Accent(val id: String, val label: String, val color: Color, val secondary: Color) {
    COBALT("cobalt", "COBALT", Color(0xFF0078D7), Color(0xFF1BA1E2)),
    EMERALD("emerald", "EMERALD", Color(0xFF008A00), Color(0xFF60A917)),
    CRIMSON("crimson", "CRIMSON", Color(0xFFA20025), Color(0xFFE51400)),
    MAGENTA("magenta", "MAGENTA", Color(0xFFD80073), Color(0xFFAA00FF)),
    AMBER("amber", "AMBER", Color(0xFFF0A30A), Color(0xFFFA6800)),
    CYAN("cyan", "CYAN", Color(0xFF1BA1E2), Color(0xFF00ABA9))
}

@Immutable
data class PadForgeVisualTokens(
    val style: AppThemeStyle,
    val wp8Accent: Wp8Accent,
    val liveTilesEnabled: Boolean,
    val bgPrimary: Color,
    val bgTopBar: Color,
    val bgPanel: Color,
    val bgSurface: Color,
    val bgTileEmpty: Color,
    val bgTileLoaded: Color,
    val borderColor: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val accentRecord: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val cornerRadiusDp: Dp,
    val padTileCornerDp: Dp,
    val titleFont: FontFamily,
    val bodyFont: FontFamily,
    val isWp8: Boolean,
    val isBitwig: Boolean,
    val isGlass: Boolean = false,
    // Harmonic mini-editor tokens (PadInlineEditor + TimelineClipEditor)
    val editorBg: Color,
    val editorAccent: Color,
    val editorSecondaryAccent: Color,
    val editorTabInactive: Color,
    val editorControlSurface: Color,
    val editorControlText: Color,
    val editorWaveformBg: Color,
    val editorBorder: Color
)

fun resolveVisualTokens(
    style: AppThemeStyle,
    wp8Accent: Wp8Accent,
    liveTilesEnabled: Boolean
): PadForgeVisualTokens {
    return when (style) {
        AppThemeStyle.WINDOWS_PHONE_8 -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = liveTilesEnabled,
            bgPrimary = Color(0xFF000000),
            bgTopBar = Color(0xFF0A0A0A),
            bgPanel = Color(0xFF141414),
            bgSurface = Color(0xFF1F1F1F),
            bgTileEmpty = Color(0xFF171717),
            bgTileLoaded = wp8Accent.color,
            borderColor = Color(0xFF2D2D2D),
            accentPrimary = wp8Accent.color,
            accentSecondary = wp8Accent.secondary,
            accentRecord = Color(0xFFE51400),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFBDBDBD),
            cornerRadiusDp = 0.dp,
            padTileCornerDp = 0.dp,
            titleFont = HelveticaFontFamily,
            bodyFont = HelveticaFontFamily,
            isWp8 = true,
            isBitwig = false,
            isGlass = false,
            editorBg = Color(0xFF0F0F0F),
            editorAccent = wp8Accent.color,
            editorSecondaryAccent = wp8Accent.secondary,
            editorTabInactive = Color(0xFF1D1D1D),
            editorControlSurface = Color(0xFFFFFFFF),
            editorControlText = Color(0xFF0B0B0B),
            editorWaveformBg = Color(0xFF161616),
            editorBorder = wp8Accent.color.copy(alpha = 0.65f)
        )

        AppThemeStyle.BITWIG -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = false,
            bgPrimary = Color(0xFF1C1C1E),
            bgTopBar = Color(0xFF252528),
            bgPanel = Color(0xFF2B2B2F),
            bgSurface = Color(0xFF35353A),
            bgTileEmpty = Color(0xFF27272B),
            bgTileLoaded = Color(0xFFFF6B00),
            borderColor = Color(0xFF47474E),
            accentPrimary = Color(0xFFFF6B00),
            accentSecondary = Color(0xFF24A8E0),
            accentRecord = Color(0xFFFF3B30),
            textPrimary = Color(0xFFF3F4F6),
            textSecondary = Color(0xFFA6A8B1),
            cornerRadiusDp = 4.dp,
            padTileCornerDp = 4.dp,
            titleFont = HelveticaFontFamily,
            bodyFont = HelveticaFontFamily,
            isWp8 = false,
            isBitwig = true,
            isGlass = false,
            editorBg = Color(0xFF222226),
            editorAccent = Color(0xFFFF6B00),
            editorSecondaryAccent = Color(0xFF24A8E0),
            editorTabInactive = Color(0xFF313137),
            editorControlSurface = Color(0xFFE6E8EC),
            editorControlText = Color(0xFF18181B),
            editorWaveformBg = Color(0xFF18181B),
            editorBorder = Color(0xFF4D4D55)
        )

        AppThemeStyle.RETRO_KOALA -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = false,
            bgPrimary = KoalaBurgundyBg,
            bgTopBar = Color(0xFF2B1119),
            bgPanel = KoalaPanelWine,
            bgSurface = KoalaSlateSurface,
            bgTileEmpty = KoalaEmptyPad,
            bgTileLoaded = KoalaCyan,
            borderColor = Color(0xFF56343F),
            accentPrimary = KoalaCyan,
            accentSecondary = KoalaCoral,
            accentRecord = RetroRecordRed,
            textPrimary = Color(0xFFF5ECEF),
            textSecondary = Color(0xFFB399A2),
            cornerRadiusDp = 6.dp,
            padTileCornerDp = 6.dp,
            titleFont = HelveticaFontFamily,
            bodyFont = HelveticaFontFamily,
            isWp8 = false,
            isBitwig = false,
            isGlass = false,
            editorBg = KoalaBurgundyBg,
            editorAccent = KoalaCyan,
            editorSecondaryAccent = KoalaCoral,
            editorTabInactive = KoalaTealTab,
            editorControlSurface = Color(0xFFF4EFEF),
            editorControlText = KoalaBurgundyBg,
            editorWaveformBg = Color(0xFF3B1B27),
            editorBorder = KoalaCyan.copy(alpha = 0.55f)
        )

        AppThemeStyle.DARK_HARDWARE_SYNTH -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = false,
            bgPrimary = Color(0xFF0A0D12),
            bgTopBar = Color(0xD6111620),
            bgPanel = Color(0xCC141A24),
            bgSurface = Color(0xBF1E2634),
            bgTileEmpty = Color(0xB8141A24),
            bgTileLoaded = Color(0xE600D2FF),
            borderColor = Color(0x5264E8FF),
            accentPrimary = Color(0xFF00D2FF),
            accentSecondary = Color(0xFFFF9E2C),
            accentRecord = Color(0xFFFF385C),
            textPrimary = Color(0xFFF2F6FC),
            textSecondary = Color(0xFF98A7BC),
            cornerRadiusDp = 8.dp,
            padTileCornerDp = 8.dp,
            titleFont = HelveticaFontFamily,
            bodyFont = HelveticaFontFamily,
            isWp8 = false,
            isBitwig = false,
            isGlass = true,
            editorBg = Color(0xD910151F),
            editorAccent = Color(0xFF00D2FF),
            editorSecondaryAccent = Color(0xFFFF9E2C),
            editorTabInactive = Color(0xCC1A2230),
            editorControlSurface = Color(0xFFEAF6FF),
            editorControlText = Color(0xFF0C1118),
            editorWaveformBg = Color(0xCC090D13),
            editorBorder = Color(0x6600D2FF)
        )

        AppThemeStyle.LOGIC_PRO -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = false,
            bgPrimary = Color(0xFF282A2E),
            bgTopBar = Color(0xFF33363C),
            bgPanel = Color(0xFF2D3036),
            bgSurface = Color(0xFF3B3F46),
            bgTileEmpty = Color(0xFF2F3238),
            bgTileLoaded = Color(0xFF2E7EE6),
            borderColor = Color(0xFF4B5059),
            accentPrimary = Color(0xFF3587F5),
            accentSecondary = Color(0xFF34C770),
            accentRecord = Color(0xFFE53E3E),
            textPrimary = Color(0xFFECEFF4),
            textSecondary = Color(0xFF9EA6B2),
            cornerRadiusDp = 3.dp,
            padTileCornerDp = 3.dp,
            titleFont = HelveticaFontFamily,
            bodyFont = HelveticaFontFamily,
            isWp8 = false,
            isBitwig = false,
            isGlass = false,
            editorBg = Color(0xFF24262A),
            editorAccent = Color(0xFF3587F5),
            editorSecondaryAccent = Color(0xFF34C770),
            editorTabInactive = Color(0xFF34383F),
            editorControlSurface = Color(0xFF424750),
            editorControlText = Color(0xFFF2F5F8),
            editorWaveformBg = Color(0xFF1B1D21),
            editorBorder = Color(0xFF535963)
        )

        AppThemeStyle.EIGHT_BIT_LITE -> PadForgeVisualTokens(
            style = style,
            wp8Accent = wp8Accent,
            liveTilesEnabled = false,
            bgPrimary = Color(0xFF101418),
            bgTopBar = Color(0xFF161C22),
            bgPanel = Color(0xFF1A222A),
            bgSurface = Color(0xFF232E38),
            bgTileEmpty = Color(0xFF1B242D),
            bgTileLoaded = Color(0xFF2CE68A),
            borderColor = Color(0xFF394B5C),
            accentPrimary = Color(0xFF2CE68A),
            accentSecondary = Color(0xFFFFD447),
            accentRecord = Color(0xFFFF4D6D),
            textPrimary = Color(0xFFEBF5FF),
            textSecondary = Color(0xFF91A7BD),
            cornerRadiusDp = 0.dp,
            padTileCornerDp = 0.dp,
            titleFont = FontFamily.Monospace,
            bodyFont = FontFamily.Monospace,
            isWp8 = false,
            isBitwig = false,
            isGlass = false,
            editorBg = Color(0xFF12181E),
            editorAccent = Color(0xFF2CE68A),
            editorSecondaryAccent = Color(0xFFFFD447),
            editorTabInactive = Color(0xFF202A33),
            editorControlSurface = Color(0xFF2C3A47),
            editorControlText = Color(0xFFEBF5FF),
            editorWaveformBg = Color(0xFF0C1014),
            editorBorder = Color(0xFF3E5568)
        )
    }
}

val LocalPadForgeVisuals = staticCompositionLocalOf {
    resolveVisualTokens(AppThemeStyle.WINDOWS_PHONE_8, Wp8Accent.COBALT, true)
}

class ThemePreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("padforge_theme_prefs", Context.MODE_PRIVATE)

    fun loadThemeStyle(): AppThemeStyle {
        val raw = prefs.getString("theme_style", AppThemeStyle.WINDOWS_PHONE_8.name)
        return runCatching { AppThemeStyle.valueOf(raw ?: "") }.getOrDefault(AppThemeStyle.WINDOWS_PHONE_8)
    }

    fun saveThemeStyle(style: AppThemeStyle) {
        prefs.edit().putString("theme_style", style.name).apply()
    }

    fun loadWp8Accent(): Wp8Accent {
        val raw = prefs.getString("wp8_accent", Wp8Accent.COBALT.name)
        return runCatching { Wp8Accent.valueOf(raw ?: "") }.getOrDefault(Wp8Accent.COBALT)
    }

    fun saveWp8Accent(accent: Wp8Accent) {
        prefs.edit().putString("wp8_accent", accent.name).apply()
    }

    fun loadLiveTilesEnabled(): Boolean = prefs.getBoolean("live_tiles", true)

    fun saveLiveTilesEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("live_tiles", enabled).apply()
    }

    fun loadBgImagePath(): String? = prefs.getString("bg_image_path", null)

    fun saveBgImagePath(path: String?) {
        prefs.edit().apply {
            if (path.isNullOrBlank()) remove("bg_image_path") else putString("bg_image_path", path)
        }.apply()
    }

    fun loadBgScaleMode(): BgScaleMode {
        val raw = prefs.getString("bg_scale_mode", BgScaleMode.CROP.name)
        return runCatching { BgScaleMode.valueOf(raw ?: "") }.getOrDefault(BgScaleMode.CROP)
    }

    fun saveBgScaleMode(mode: BgScaleMode) {
        prefs.edit().putString("bg_scale_mode", mode.name).apply()
    }

    fun loadBgDimAlpha(): Float = prefs.getFloat("bg_dim_alpha", 0.58f).coerceIn(0.15f, 0.92f)

    fun saveBgDimAlpha(alpha: Float) {
        prefs.edit().putFloat("bg_dim_alpha", alpha.coerceIn(0.15f, 0.92f)).apply()
    }
}
