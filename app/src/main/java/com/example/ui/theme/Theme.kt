package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

@Composable
fun PadSamplerTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.WINDOWS_PHONE_8,
    wp8Accent: Wp8Accent = Wp8Accent.COBALT,
    liveTilesEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val visuals = resolveVisualTokens(themeStyle, wp8Accent, liveTilesEnabled)
    val colorScheme = darkColorScheme(
        primary = visuals.accentPrimary,
        secondary = visuals.accentSecondary,
        tertiary = when (themeStyle) {
            AppThemeStyle.WINDOWS_PHONE_8 -> Color(0xFFF0A30A)
            AppThemeStyle.BITWIG -> Color(0xFFFFB300)
            AppThemeStyle.DARK_HARDWARE_SYNTH -> Color(0xFF00E5FF)
            AppThemeStyle.RETRO_KOALA -> PastelYellow
            AppThemeStyle.LOGIC_PRO -> Color(0xFF34C770)
            AppThemeStyle.EIGHT_BIT_LITE -> Color(0xFFFFD447)
        },
        background = visuals.bgPrimary,
        surface = visuals.bgPanel,
        surfaceVariant = visuals.bgSurface,
        onPrimary = Color.White,
        onSecondary = Color.White,
        onBackground = visuals.textPrimary,
        onSurface = visuals.textPrimary,
        onSurfaceVariant = visuals.textSecondary,
        outline = visuals.borderColor,
        error = RetroRecordRed
    )

    CompositionLocalProvider(LocalPadForgeVisuals provides visuals) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
