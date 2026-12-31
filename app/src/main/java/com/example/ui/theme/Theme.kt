package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

import androidx.compose.material3.lightColorScheme

@Composable
fun PadSamplerTheme(
    themeStyle: AppThemeStyle = AppThemeStyle.WINDOWS_PHONE_8,
    wp8Accent: Wp8Accent = Wp8Accent.COBALT,
    liveTilesEnabled: Boolean = true,
    materialYouSeed: MaterialYouSeed? = null,
    iconOnlyUi: Boolean = false,
    content: @Composable () -> Unit
) {
    val baseVisuals = resolveVisualTokens(themeStyle, wp8Accent, liveTilesEnabled, iconOnlyUi)
    val visuals = if (materialYouSeed != null) {
        harmonizeTokensWithMaterialYou(baseVisuals, materialYouSeed)
    } else {
        baseVisuals
    }
    val tertiaryCol = materialYouSeed?.secondary ?: when (themeStyle) {
        AppThemeStyle.WINDOWS_PHONE_8 -> Color(0xFFF0A30A)
        AppThemeStyle.BITWIG -> Color(0xFFFFB300)
        AppThemeStyle.DARK_HARDWARE_SYNTH -> Color(0xFF00E5FF)
        AppThemeStyle.RETRO_KOALA -> PastelYellow
        AppThemeStyle.LOGIC_PRO -> Color(0xFF34C770)
        AppThemeStyle.EIGHT_BIT_LITE -> Color(0xFFFFD447)
        AppThemeStyle.STUDIO_LIGHT -> Color(0xFF0E9F6E)
        AppThemeStyle.XPERIA_X8 -> Color(0xFF4CD964)
    }
    val colorScheme = if (visuals.isLight) {
        lightColorScheme(
            primary = visuals.accentPrimary,
            secondary = visuals.accentSecondary,
            tertiary = tertiaryCol,
            background = visuals.bgPrimary,
            surface = visuals.bgPanel,
            surfaceVariant = visuals.bgSurface,
            onPrimary = visuals.onAccentPrimary,
            onSecondary = visuals.onAccentSecondary,
            onBackground = visuals.textPrimary,
            onSurface = visuals.textPrimary,
            onSurfaceVariant = visuals.textSecondary,
            outline = visuals.borderColor,
            error = visuals.accentRecord
        )
    } else {
        darkColorScheme(
            primary = visuals.accentPrimary,
            secondary = visuals.accentSecondary,
            tertiary = tertiaryCol,
            background = visuals.bgPrimary,
            surface = visuals.bgPanel,
            surfaceVariant = visuals.bgSurface,
            onPrimary = visuals.onAccentPrimary,
            onSecondary = visuals.onAccentSecondary,
            onBackground = visuals.textPrimary,
            onSurface = visuals.textPrimary,
            onSurfaceVariant = visuals.textSecondary,
            outline = visuals.borderColor,
            error = visuals.accentRecord
        )
    }

    CompositionLocalProvider(LocalPadForgeVisuals provides visuals) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
