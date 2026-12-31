package com.example.ui.theme

import android.graphics.BitmapFactory
import android.os.Build
import android.content.Context
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Seed colors extracted from the active wallpaper / background image (or Android 12+ system Material You).
 * Pure ARGB integer math so extraction works identically off-UI-thread and in JVM unit tests.
 */
@Immutable
data class MaterialYouSeed(
    val primary: Color,
    val secondary: Color,
    val surfaceBase: Color,
    val isDarkSource: Boolean = true
)

private fun argbToHueSatVal(argb: Int, out: FloatArray) {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    var h = 0f
    if (d > 1e-5f) {
        h = when (mx) {
            r -> ((g - b) / d) % 6f
            g -> ((b - r) / d) + 2f
            else -> ((r - g) / d) + 4f
        } * 60f
        if (h < 0f) h += 360f
    }
    val s = if (mx > 1e-5f) d / mx else 0f
    out[0] = h
    out[1] = s
    out[2] = mx
}

private fun hsvToColor(hue: Float, sat: Float, value: Float, alpha: Float = 1f): Color {
    val h = ((hue % 360f) + 360f) % 360f
    val s = sat.coerceIn(0f, 1f)
    val v = value.coerceIn(0f, 1f)
    val c = v * s
    val x = c * (1f - abs((h / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = alpha.coerceIn(0f, 1f)
    )
}

/**
 * Pure JVM-testable chroma-weighted hue bucket extractor.
 * Picks the strongest vibrant color as primary seed, a harmonious shifted hue as secondary,
 * and average luminance/tint as the dark/light surface anchor.
 */
fun extractMaterialYouSeedFromPixels(pixels: IntArray): MaterialYouSeed {
    if (pixels.isEmpty()) {
        return MaterialYouSeed(
            primary = Color(0xFF4F8FF7),
            secondary = Color(0xFF39C6A8),
            surfaceBase = Color(0xFF12161E),
            isDarkSource = true
        )
    }
    val hueBins = FloatArray(36)
    val binSatSum = FloatArray(36)
    val binCount = FloatArray(36)
    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var lumSum = 0.0
    var validCount = 0
    val hsv = FloatArray(3)

    for (argb in pixels) {
        val alpha = (argb ushr 24) and 0xFF
        if (alpha < 64) continue
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        rSum += r
        gSum += g
        bSum += b
        val lum = 0.299f * r + 0.587f * g + 0.114f * b
        lumSum += lum
        validCount++

        argbToHueSatVal(argb, hsv)
        val sat = hsv[1]
        val value = hsv[2]
        if (sat > 0.14f && value > 0.15f && value < 0.96f) {
            val bin = ((hsv[0] / 10f).toInt()).coerceIn(0, 35)
            val weight = sat * sat * (0.4f + 0.6f * (1f - abs(value - 0.62f)))
            hueBins[bin] += weight
            binSatSum[bin] += sat
            binCount[bin] += 1f
        }
    }

    if (validCount == 0) {
        return MaterialYouSeed(
            primary = Color(0xFF4F8FF7),
            secondary = Color(0xFF39C6A8),
            surfaceBase = Color(0xFF12161E),
            isDarkSource = true
        )
    }

    val avgR = (rSum / validCount).toFloat()
    val avgG = (gSum / validCount).toFloat()
    val avgB = (bSum / validCount).toFloat()
    val avgLum = (lumSum / validCount).toFloat()

    var bestBin = 0
    var bestWeight = 0f
    for (i in 0 until 36) {
        if (hueBins[i] > bestWeight) {
            bestWeight = hueBins[i]
            bestBin = i
        }
    }

    val primaryHue: Float
    val primarySat: Float
    if (bestWeight > 0.01f) {
        primaryHue = bestBin * 10f + 5f
        primarySat = ((binSatSum[bestBin] / max(1f, binCount[bestBin])) * 1.15f).coerceIn(0.42f, 0.80f)
    } else {
        argbToHueSatVal(Color(avgR, avgG, avgB).toArgb(), hsv)
        primaryHue = hsv[0]
        primarySat = 0.35f
    }

    // Find a distinct secondary hue bin at least 40 degrees away, or use harmonious split-analogous (+55 deg)
    var secBin = -1
    var secWeight = 0f
    for (i in 0 until 36) {
        val diffBins = min(abs(i - bestBin), 36 - abs(i - bestBin))
        if (diffBins in 4..16 && hueBins[i] > secWeight) {
            secWeight = hueBins[i]
            secBin = i
        }
    }
    val secondaryHue = if (secBin >= 0 && secWeight > bestWeight * 0.22f) {
        secBin * 10f + 5f
    } else {
        (primaryHue + 52f) % 360f
    }

    val isDark = avgLum < 0.62f
    val primaryColor = hsvToColor(primaryHue, primarySat, if (isDark) 0.90f else 0.72f)
    val secondaryColor = hsvToColor(secondaryHue, (primarySat * 0.90f).coerceIn(0.38f, 0.74f), if (isDark) 0.86f else 0.68f)
    val surfaceAnchor = hsvToColor(primaryHue, (primarySat * 0.24f).coerceIn(0.08f, 0.24f), if (isDark) 0.11f else 0.94f)

    return MaterialYouSeed(
        primary = primaryColor,
        secondary = secondaryColor,
        surfaceBase = surfaceAnchor,
        isDarkSource = isDark
    )
}

/**
 * Downsamples a wallpaper image file off the main thread (< 20 KB decoded) and extracts Material You seed colors.
 */
fun extractMaterialYouSeedFromFile(path: String?): MaterialYouSeed? {
    if (path.isNullOrBlank()) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val maxDim = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 64) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888
        }
        val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
        try {
            val w = bmp.width
            val h = bmp.height
            val pixels = IntArray(w * h)
            bmp.getPixels(pixels, 0, w, 0, 0, w, h)
            extractMaterialYouSeedFromPixels(pixels)
        } finally {
            bmp.recycle()
        }
    }.getOrNull()
}

/**
 * System fallback Material You seed for Android 12+ when no custom wallpaper is configured.
 */
fun extractSystemMaterialYouSeed(context: Context, preferLight: Boolean): MaterialYouSeed? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return runCatching {
        val cs = if (preferLight) dynamicLightColorScheme(context) else dynamicDarkColorScheme(context)
        MaterialYouSeed(
            primary = cs.primary,
            secondary = cs.tertiary,
            surfaceBase = cs.background,
            isDarkSource = !preferLight
        )
    }.getOrNull()
}

/**
 * Harmonizes ALL PadForge visual tokens — including the Sample Editor tokens — to match
 * the extracted wallpaper Material You seed palette while keeping crisp legibility.
 */
fun harmonizeTokensWithMaterialYou(
    base: PadForgeVisualTokens,
    seed: MaterialYouSeed
): PadForgeVisualTokens {
    val light = base.isLight
    val bg = if (light) {
        lerp(Color(0xFFF5F6F8), seed.primary, 0.08f)
    } else {
        lerp(Color(0xFF0A0C10), seed.surfaceBase, 0.85f)
    }
    val topBar = if (light) lerp(bg, Color.White, 0.55f) else lerp(bg, seed.primary, 0.11f)
    val panel = if (light) lerp(bg, seed.primary, 0.05f) else lerp(bg, seed.primary, 0.09f)
    val surface = if (light) lerp(bg, seed.primary, 0.10f) else lerp(bg, seed.primary, 0.15f)
    val emptyTile = if (light) lerp(Color.White, seed.primary, 0.07f) else lerp(bg, seed.primary, 0.11f)
    val border = if (light) lerp(Color(0xFFB8C0CC), seed.primary, 0.30f) else lerp(Color(0xFF3E4654), seed.primary, 0.36f)
    val textMain = if (light) lerp(Color(0xFF13161B), seed.primary, 0.08f) else lerp(Color(0xFFF3F6FA), seed.primary, 0.06f)
    val textSub = if (light) lerp(Color(0xFF4C5563), seed.primary, 0.18f) else lerp(Color(0xFFA0ABBA), seed.primary, 0.18f)
    val loadedTile = if (base.isGlass) seed.primary.copy(alpha = 0.90f) else seed.primary
    val wfBg = if (light) lerp(Color(0xFFE7ECF2), seed.primary, 0.09f) else lerp(Color(0xFF07090D), seed.surfaceBase, 0.65f)
    val ctrlSurface = if (light) Color.White else lerp(Color(0xFFE8EEF5), seed.primary, 0.14f)
    val ctrlText = if (light) Color(0xFF12151B) else lerp(Color(0xFF0C1016), seed.surfaceBase, 0.45f)

    return base.copy(
        bgPrimary = bg.copy(alpha = if (base.isGlass) 0.94f else 1f),
        bgTopBar = topBar.copy(alpha = if (base.isGlass) 0.88f else 1f),
        bgPanel = panel.copy(alpha = if (base.isGlass) 0.84f else 1f),
        bgSurface = surface.copy(alpha = if (base.isGlass) 0.80f else 1f),
        bgTileEmpty = emptyTile.copy(alpha = if (base.isGlass) 0.78f else 1f),
        bgTileLoaded = loadedTile,
        borderColor = border,
        accentPrimary = seed.primary,
        accentSecondary = seed.secondary,
        textPrimary = textMain,
        textSecondary = textSub,
        editorBg = panel.copy(alpha = if (base.isGlass) 0.90f else 1f),
        editorAccent = seed.primary,
        editorSecondaryAccent = seed.secondary,
        editorTabInactive = surface,
        editorControlSurface = ctrlSurface,
        editorControlText = ctrlText,
        editorWaveformBg = wfBg,
        editorBorder = seed.primary.copy(alpha = if (light) 0.45f else 0.58f)
    )
}
