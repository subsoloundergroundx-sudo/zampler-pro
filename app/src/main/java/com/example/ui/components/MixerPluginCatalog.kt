package com.example.ui.components

import androidx.compose.ui.graphics.Color
import com.example.project.MixerChannelConfig
import com.example.project.MixerSlotConfig
import com.example.ui.theme.KoalaCoral
import com.example.ui.theme.KoalaCyan
import com.example.ui.theme.PastelBlue
import com.example.ui.theme.PastelMint
import com.example.ui.theme.PastelPink
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.RetroPlayGreen
import com.example.ui.theme.RetroRecordRed
import kotlin.math.pow

data class MixerPluginParamSpec(
    val name: String,
    val defaultNorm: Float,
    val formatter: (Float) -> String
)

enum class MixerPluginId(
    val id: Int,
    val title: String,
    val shortName: String,
    val accentColor: Color,
    val category: String,
    val params: List<MixerPluginParamSpec>
) {
    NONE(
        id = 0,
        title = "Empty Slot",
        shortName = "EMPTY",
        accentColor = Color(0xFF8B949E),
        category = "NONE",
        params = emptyList()
    ),
    FILTER(
        id = 1,
        title = "SVF Filter",
        shortName = "FILTER",
        accentColor = KoalaCyan,
        category = "TONE",
        params = listOf(
            MixerPluginParamSpec("CUTOFF", 0.75f) { norm ->
                val hz = 20f * 1000f.pow(norm.coerceIn(0f, 1f))
                if (hz >= 1000f) "%.1fk".format(hz / 1000f) else "%.0fHz".format(hz)
            },
            MixerPluginParamSpec("RES", 0.20f) { "%.0f%%".format(it * 92f) },
            MixerPluginParamSpec("MODE", 0.00f) { if (it >= 0.5f) "HP" else "LP" },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    EQ3(
        id = 2,
        title = "3-Band EQ",
        shortName = "EQ 3",
        accentColor = KoalaCoral,
        category = "TONE",
        params = listOf(
            MixerPluginParamSpec("LOW", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("MID", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("HIGH", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("MID HZ", 0.45f) { norm ->
                val hz = 180f * 35f.pow(norm.coerceIn(0f, 1f))
                if (hz >= 1000f) "%.1fk".format(hz / 1000f) else "%.0fHz".format(hz)
            }
        )
    ),
    COMPRESSOR(
        id = 3,
        title = "Bus Compressor",
        shortName = "COMP",
        accentColor = PastelYellow,
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("THRESH", 0.65f) { "%.0fdB".format(-40f + it * 40f) },
            MixerPluginParamSpec("RATIO", 0.25f) { "%.1f:1".format(1f + it * 19f) },
            MixerPluginParamSpec("MAKEUP", 0.20f) { "+%.1fdB".format(it * 18f) },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    SATURATOR(
        id = 4,
        title = "Tape Saturator",
        shortName = "SATUR",
        accentColor = PastelPink,
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("DRIVE", 0.35f) { "%.1fx".format(1f + it * 9f) },
            MixerPluginParamSpec("TONE", 0.70f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.75f) { "%.0f%%".format((0.25f + it) * 100f) },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    BITCRUSHER(
        id = 5,
        title = "Lo-Fi Bitcrusher",
        shortName = "CRUSH",
        accentColor = RetroRecordRed,
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("CRUSH", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("RATE", 0.15f) { "%.0fx".format(1f + it * 31f) },
            MixerPluginParamSpec("OUT", 0.85f) { "%.0f%%".format((0.2f + it) * 100f) },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    DELAY(
        id = 6,
        title = "Stereo Delay",
        shortName = "DELAY",
        accentColor = PastelBlue,
        category = "SPACE",
        params = listOf(
            MixerPluginParamSpec("TIME", 0.45f) { "%.0fms".format(10f + it * 470f) },
            MixerPluginParamSpec("FDBK", 0.35f) { "%.0f%%".format(it * 85f) },
            MixerPluginParamSpec("TONE", 0.70f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("WET", 0.35f) { "%.0f%%".format(it * 100f) }
        )
    ),
    REVERB(
        id = 7,
        title = "Hall Reverb",
        shortName = "REVERB",
        accentColor = PastelMint,
        category = "SPACE",
        params = listOf(
            MixerPluginParamSpec("SIZE", 0.55f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("DAMP", 0.45f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TAIL", 0.60f) { "%.0f%%".format((0.5f + it * 1.5f) * 50f) },
            MixerPluginParamSpec("WET", 0.30f) { "%.0f%%".format(it * 100f) }
        )
    ),
    CHORUS(
        id = 8,
        title = "Stereo Chorus",
        shortName = "CHORUS",
        accentColor = RetroPlayGreen,
        category = "MOD",
        params = listOf(
            MixerPluginParamSpec("RATE", 0.25f) { "%.1fHz".format(0.1f + it * 4.9f) },
            MixerPluginParamSpec("DEPTH", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("FDBK", 0.20f) { "%.0f%%".format(it * 60f) },
            MixerPluginParamSpec("WET", 0.50f) { "%.0f%%".format(it * 100f) }
        )
    ),
    AUTOPAN(
        id = 9,
        title = "Auto-Pan / Trem",
        shortName = "A-PAN",
        accentColor = PastelYellow,
        category = "MOD",
        params = listOf(
            MixerPluginParamSpec("RATE", 0.35f) { "%.1fHz".format(0.2f + it * 9.8f) },
            MixerPluginParamSpec("DEPTH", 0.65f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TREM", 0.00f) { if (it > 0.5f) "TREM" else "PAN" },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    LIMITER(
        id = 10,
        title = "Brickwall Limiter",
        shortName = "LIMIT",
        accentColor = KoalaCoral,
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("CEIL", 0.90f) { "%.1fdB".format(-12f + it * 12f) },
            MixerPluginParamSpec("GAIN", 0.25f) { "+%.1fdB".format(it * 12f) },
            MixerPluginParamSpec("REL", 0.40f) { "%.0fms".format(20f + it * 280f) },
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    SIDECHAIN(
        id = 11,
        title = "Sidechain Duck & Mask",
        shortName = "SIDECHAIN",
        accentColor = KoalaCyan,
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("SENS", 0.45f) { "%.0fdB".format(-2f - it * 42f) },
            MixerPluginParamSpec("DEPTH", 0.75f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("ATT", 0.15f) { "%.0fms".format(1f + it * 79f) },
            MixerPluginParamSpec("REL", 0.35f) { "%.0fms".format(15f + it * 585f) },
            MixerPluginParamSpec("MODE", 0.50f) { sidechainModeLabel(it) },
            MixerPluginParamSpec("SOURCE", 11f / 74f) { sidechainSourceShortLabel(sidechainSourceCodeFromNorm(it)) }
        )
    );

    companion object {
        fun fromId(id: Int): MixerPluginId = entries.find { it.id == id } ?: NONE
        val selectablePlugins: List<MixerPluginId> =
            listOf(SIDECHAIN) + entries.filter { it != NONE && it != SIDECHAIN }
    }
}

fun sidechainModeLabel(norm: Float): String = when {
    norm < 0.25f -> "DUCK"
    norm < 0.75f -> "MASK"
    else -> "DUAL"
}

fun sidechainSourceCodeFromNorm(norm: Float): Int =
    (norm.coerceIn(0f, 1f) * 74f).let { kotlin.math.round(it).toInt() }.coerceIn(0, 74)

fun sidechainSourceNormFromCode(code: Int): Float =
    (code.coerceIn(0, 74) / 74f).coerceIn(0f, 1f)

fun sidechainSourceLabel(code: Int): String = when {
    code <= 0 -> "OFF (NO KEY)"
    code in 1..10 -> "CHANNEL $code"
    code in 11..74 -> padSymbolLabel(code - 11)
    else -> "OFF"
}

fun sidechainSourceShortLabel(code: Int): String = when {
    code <= 0 -> "OFF"
    code in 1..10 -> "CH $code"
    code in 11..74 -> padSymbolLabel(code - 11)
    else -> "OFF"
}

fun defaultMixerChannels(): List<MixerChannelConfig> =
    (0 until 10).map { ch ->
        MixerChannelConfig(
            channelIndex = ch,
            volume = 0.85f,
            pan = 0.0f,
            mute = false,
            solo = false,
            slots = (0 until 10).map { slot -> MixerSlotConfig(slotIndex = slot) }
        )
    }

fun defaultMasterChannel(): MixerChannelConfig =
    MixerChannelConfig(
        channelIndex = 10,
        volume = 0.95f,
        pan = 0.0f,
        mute = false,
        solo = false,
        slots = (0 until 10).map { slot -> MixerSlotConfig(slotIndex = slot) }
    )
