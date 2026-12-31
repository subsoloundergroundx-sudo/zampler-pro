package com.example.ui.graphics

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.provider.Settings
import android.view.Display
import android.view.Window
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalPadForgeVisuals
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GraphicsBackend(
    val id: String,
    val label: String,
    val hwuiPropValue: String?
) {
    SYSTEM_DEFAULT("system", "PADRÃO", null),
    OPENGL_ES("opengl", "OPENGL ES", "skiagl"),
    VULKAN("vulkan", "VULKAN", "skiavk");

    companion object {
        fun fromId(raw: String?): GraphicsBackend =
            entries.firstOrNull { it.id == raw } ?: SYSTEM_DEFAULT
    }
}

enum class VisualQualityTier(
    val id: String,
    val label: String,
    val description: String
) {
    FULL("full", "FULL", "Sombras, brilhos e animações completas"),
    BALANCED("balanced", "EQUILIBRADO", "Reduz brilhos pesados mantendo nitidez"),
    PERFORMANCE("perf", "60+ FPS", "Visual limpo e mínimo overhead de GPU");

    companion object {
        fun fromId(raw: String?): VisualQualityTier =
            entries.firstOrNull { it.id == raw } ?: FULL
    }
}

@Stable
data class GraphicsSettings(
    val devModeEnabled: Boolean = false,
    val preferredBackend: GraphicsBackend = GraphicsBackend.SYSTEM_DEFAULT,
    /** 0 means System Auto refresh rate; otherwise target Hz (e.g., 60, 90, 120). */
    val targetRefreshRateHz: Int = 0,
    val qualityTier: VisualQualityTier = VisualQualityTier.FULL,
    val showFpsOverlay: Boolean = false,
    val reduceShadowsAndGlows: Boolean = false,
    val throttleMetersDuringGesture: Boolean = true
)

data class GraphicsCapabilities(
    val androidSdk: Int,
    val androidRelease: String,
    val isHardwareAccelerated: Boolean,
    val glEsVersion: String,
    val hasVulkan: Boolean,
    val vulkanHardwareLevel: Int,
    val vulkanVersionLabel: String,
    val currentRefreshRateHz: Float,
    val supportedRefreshRatesHz: List<Int>,
    val hwuiRendererProp: String?,
    val packageName: String
) {
    val activePipelineSummary: String
        get() = when (hwuiRendererProp?.lowercase()) {
            "skiavk", "vulkan" -> "Vulkan (SkiaVK)"
            "skiagl", "opengl" -> "OpenGL ES (SkiaGL)"
            else -> if (androidSdk >= 34 && hasVulkan) {
                "Sistema (provavelmente Vulkan / SkiaVK)"
            } else {
                "Sistema (definido pelo Android / OEM)"
            }
        }

    fun checkPipelineCommand(): String =
        "adb shell dumpsys gfxinfo $packageName | grep -i pipeline"

    fun setRendererCommand(backend: GraphicsBackend): String = when (backend) {
        GraphicsBackend.VULKAN -> "adb shell setprop debug.hwui.renderer skiavk"
        GraphicsBackend.OPENGL_ES -> "adb shell setprop debug.hwui.renderer skiagl"
        GraphicsBackend.SYSTEM_DEFAULT -> "adb shell setprop debug.hwui.renderer \"\""
    }
}

val LocalGraphicsSettings = compositionLocalOf { GraphicsSettings() }

class GraphicsPreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("padforge_graphics_prefs", Context.MODE_PRIVATE)

    fun load(): GraphicsSettings = GraphicsSettings(
        devModeEnabled = prefs.getBoolean("dev_mode_enabled", false),
        preferredBackend = GraphicsBackend.fromId(prefs.getString("preferred_backend", GraphicsBackend.SYSTEM_DEFAULT.id)),
        targetRefreshRateHz = prefs.getInt("target_refresh_rate_hz", 0).coerceAtLeast(0),
        qualityTier = VisualQualityTier.fromId(prefs.getString("quality_tier", VisualQualityTier.FULL.id)),
        showFpsOverlay = prefs.getBoolean("show_fps_overlay", false),
        reduceShadowsAndGlows = prefs.getBoolean("reduce_shadows_glows", false),
        throttleMetersDuringGesture = prefs.getBoolean("throttle_meters_gesture", true)
    )

    fun save(settings: GraphicsSettings) {
        prefs.edit()
            .putBoolean("dev_mode_enabled", settings.devModeEnabled)
            .putString("preferred_backend", settings.preferredBackend.id)
            .putInt("target_refresh_rate_hz", settings.targetRefreshRateHz.coerceAtLeast(0))
            .putString("quality_tier", settings.qualityTier.id)
            .putBoolean("show_fps_overlay", settings.showFpsOverlay)
            .putBoolean("reduce_shadows_glows", settings.reduceShadowsAndGlows)
            .putBoolean("throttle_meters_gesture", settings.throttleMetersDuringGesture)
            .apply()
    }
}

fun inspectGraphicsCapabilities(context: Context, window: Window?): GraphicsCapabilities {
    val pm = context.packageManager
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val glEsVersion = runCatching { am?.deviceConfigurationInfo?.glEsVersion ?: "N/A" }.getOrDefault("N/A")

    val hasVulkan = pm.hasSystemFeature(PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL)
    val availableFeatures = runCatching { pm.systemAvailableFeatures }.getOrNull().orEmpty()
    val vulkanLevel = if (hasVulkan) {
        availableFeatures
            .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_LEVEL }
            ?.version ?: 0
    } else -1

    val vulkanVerRaw = availableFeatures
        .firstOrNull { it.name == PackageManager.FEATURE_VULKAN_HARDWARE_VERSION }
        ?.version ?: 0
    val vulkanVersionLabel = if (hasVulkan && vulkanVerRaw > 0) {
        val major = (vulkanVerRaw shr 22) and 0x3FF
        val minor = (vulkanVerRaw shr 12) and 0x3FF
        val patch = vulkanVerRaw and 0xFFF
        "$major.$minor.$patch"
    } else if (hasVulkan) {
        "Suportado (nível $vulkanLevel)"
    } else {
        "Não suportado"
    }

    val dm = context.getSystemService(DisplayManager::class.java)
    val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
    val currentHz = display?.refreshRate ?: 60f
    val curMode = display?.mode
    val supportedHz = display?.supportedModes
        ?.filter { mode -> curMode == null || (mode.physicalWidth == curMode.physicalWidth && mode.physicalHeight == curMode.physicalHeight) }
        ?.map { it.refreshRate.roundToInt() }
        ?.filter { it >= 30 }
        ?.distinct()
        ?.sorted()
        ?.takeIf { it.isNotEmpty() }
        ?: listOf(currentHz.roundToInt().coerceAtLeast(60))

    val isHwAccel = window?.decorView?.isHardwareAccelerated ?: true
    val hwuiProp = readHwuiRendererProp()

    return GraphicsCapabilities(
        androidSdk = Build.VERSION.SDK_INT,
        androidRelease = Build.VERSION.RELEASE ?: "?",
        isHardwareAccelerated = isHwAccel,
        glEsVersion = glEsVersion,
        hasVulkan = hasVulkan,
        vulkanHardwareLevel = vulkanLevel,
        vulkanVersionLabel = vulkanVersionLabel,
        currentRefreshRateHz = currentHz,
        supportedRefreshRatesHz = supportedHz,
        hwuiRendererProp = hwuiProp,
        packageName = context.packageName
    )
}

private fun readHwuiRendererProp(): String? = runCatching {
    val proc = Runtime.getRuntime().exec(arrayOf("getprop", "debug.hwui.renderer"))
    val out = proc.inputStream.bufferedReader().use { it.readLine() }?.trim().orEmpty()
    proc.waitFor()
    out.takeIf { it.isNotBlank() }
}.getOrNull()

/**
 * Selects the matching hardware Display.Mode closest to [targetHz] (or 0 for system default).
 */
fun pickBestDisplayModeId(modes: List<Pair<Int, Float>>, targetHz: Int): Int {
    if (targetHz <= 0 || modes.isEmpty()) return 0
    return modes.minByOrNull { abs(it.second - targetHz.toFloat()) }?.first ?: 0
}

fun applyWindowRefreshRate(activity: Activity?, targetHz: Int) {
    val act = activity ?: return
    val win = act.window ?: return
    val dm = act.getSystemService(DisplayManager::class.java)
    val display = dm?.getDisplay(Display.DEFAULT_DISPLAY) ?: return
    val curMode = display.mode
    val matchingModes = display.supportedModes
        .filter { it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight }
        .map { it.modeId to it.refreshRate }
    val attrs = win.attributes
    val newModeId = if (targetHz <= 0) 0 else pickBestDisplayModeId(matchingModes, targetHz)
    val newPrefHz = if (targetHz <= 0) 0f else targetHz.toFloat()
    if (attrs.preferredDisplayModeId != newModeId || attrs.preferredRefreshRate != newPrefHz) {
        attrs.preferredDisplayModeId = newModeId
        attrs.preferredRefreshRate = newPrefHz
        win.attributes = attrs
    }
}

fun openAndroidDeveloperOptions(context: Context): Boolean {
    return runCatching {
        val intent = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

@Composable
fun FpsMeterOverlay(
    graphicsSettings: GraphicsSettings,
    modifier: Modifier = Modifier
) {
    val v = LocalPadForgeVisuals.current
    var fps by remember { mutableIntStateOf(0) }
    var frameMs by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNs = 0L
        var frames = 0
        var accumNs = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (lastNs != 0L) {
                    val dt = now - lastNs
                    if (dt in 1L..500_000_000L) {
                        accumNs += dt
                        frames++
                        if (accumNs >= 400_000_000L) {
                            fps = ((frames * 1_000_000_000.0) / accumNs.toDouble()).roundToInt()
                            frameMs = (accumNs / 1_000_000.0f) / frames.toFloat()
                            frames = 0
                            accumNs = 0L
                        }
                    }
                }
                lastNs = now
            }
        }
    }

    val fpsColor = when {
        fps >= 55 -> Color(0xFF34C759)
        fps >= 40 -> Color(0xFFFFB300)
        else -> Color(0xFFFF453A)
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xCC0D1016))
            .border(1.dp, fpsColor.copy(alpha = 0.7f), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("fps_meter_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${fps} FPS",
                color = fpsColor,
                fontFamily = v.bodyFont,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                maxLines = 1
            )
            Text(
                text = "%.1fms".format(frameMs),
                color = Color(0xFFD0D6E2),
                fontFamily = v.bodyFont,
                fontSize = 9.sp,
                maxLines = 1
            )
            Text(
                text = graphicsSettings.preferredBackend.label.take(3),
                color = v.accentSecondary,
                fontFamily = v.bodyFont,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
