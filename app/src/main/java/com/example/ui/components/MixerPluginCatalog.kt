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
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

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
            MixerPluginParamSpec("WET", 1.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MODE", 0.00f) { saturatorModeLabel(it) }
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
        title = "Sidechain Pro (Duck / Soothe / Gullfoss)",
        shortName = "SIDECHAIN",
        accentColor = KoalaCyan,
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("SENS", 0.62f) { "%.0fdB".format(-2f - it * 42f) },
            MixerPluginParamSpec("DEPTH", 0.85f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("ATT", 0.04f) { "%.1fms".format(0.5f + it * 79.5f) },
            MixerPluginParamSpec("REL", 0.28f) { "%.0fms".format(15f + it * 585f) },
            MixerPluginParamSpec("MODE", 0.00f) { sidechainModeLabel(it) },
            MixerPluginParamSpec("SOURCE", 11f / 74f) { sidechainSourceShortLabel(sidechainSourceCodeFromNorm(it)) }
        )
    ),
    FREE_CLIP(
        id = 12,
        title = "Free Clip",
        shortName = "F-CLIP",
        accentColor = Color(0xFFFF7A3D),
        category = "CLIPPER",
        params = listOf(
            MixerPluginParamSpec("GAIN", 0.42f) { "%+.1fdB".format(-12f + it * 36f) },
            MixerPluginParamSpec("CEIL", 0.85f) { "%.1fdB".format(-18f + it * 18f) },
            MixerPluginParamSpec("CURVE", 0.60f) { freeClipTypeLabel(it) },
            MixerPluginParamSpec("DPC", 0.25f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("EROSION", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    PRO_EQ_4V(
        id = 13,
        title = "Pro EQ 4V",
        shortName = "PRO EQ",
        accentColor = Color(0xFFFFD54F),
        category = "EQ",
        params = buildList {
            val defaultsF = floatArrayOf(0.225f, 0.401f, 0.680f, 0.876f)
            val defaultsQ = floatArrayOf(0.25f, 0.45f, 0.45f, 0.25f)
            for (b in 0 until 4) {
                val n = b + 1
                add(MixerPluginParamSpec("B$n Hz", defaultsF[b]) { formatProEqFreq(proEqFreqFromNorm(it)) })
                add(MixerPluginParamSpec("B$n dB", 0.50f) { "%+.1fdB".format(proEqGainFromNorm(it)) })
                add(MixerPluginParamSpec("B$n Q", defaultsQ[b]) { "%.2f".format(proEqQFromNorm(it)) })
                add(MixerPluginParamSpec("B$n MS", 0.00f) { proEqMsLabel(it) })
            }
            add(MixerPluginParamSpec("B1 SHP", 0.33f) { proEqShapeLabel(it, 0) })
            add(MixerPluginParamSpec("B2 SHP", 0.00f) { proEqShapeLabel(it, 1) })
            add(MixerPluginParamSpec("B3 SHP", 0.00f) { proEqShapeLabel(it, 2) })
            add(MixerPluginParamSpec("B4 SHP", 0.66f) { proEqShapeLabel(it, 3) })
            add(MixerPluginParamSpec("RES", 0.00f) { "%.0f%%".format(it * 100f) })
            add(MixerPluginParamSpec("SENS", 0.55f) { "%.0f%%".format(it * 100f) })
            add(MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) })
            add(MixerPluginParamSpec("MON", 0.00f) { proEqMsLabel(it) })
        }
    ),
    OTT(
        id = 14,
        title = "OTT Multiband",
        shortName = "OTT",
        accentColor = Color(0xFF29C7FF),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("DEPTH", 0.75f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TIME", 0.50f) { "%.0f%%".format(ottTimePercent(it)) },
            MixerPluginParamSpec("IN", 0.50f) { "%+.1fdB".format((it - 0.5f) * 36f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 36f) },
            MixerPluginParamSpec("UPWD", 0.50f) { "%.0f%%".format(it * 200f) },
            MixerPluginParamSpec("DNWD", 0.50f) { "%.0f%%".format(it * 200f) },
            MixerPluginParamSpec("L GAIN", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("M GAIN", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("H GAIN", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            MixerPluginParamSpec("L THR", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M THR", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H THR", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L BIAS", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M BIAS", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H BIAS", 0.50f) { "%.0f%%".format(it * 100f) }
        )
    ),
    EXCITER(
        id = 21,
        title = "Exciter 3-Band M/S",
        shortName = "EXC",
        accentColor = Color(0xFFFFB020),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("L M.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L M.MIX", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L S.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L S.MIX", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M M.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M M.MIX", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M S.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M S.MIX", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H M.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H M.MIX", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H S.DRV", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H S.MIX", 0.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    VULF_COMP(
        id = 15,
        title = "Vulf Compressor",
        shortName = "VULF",
        accentColor = Color(0xFFD99B26),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("COMP", 0.45f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("LO-FI", 0.25f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("WOW", 0.18f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("DRIVE", 0.30f) { "%.1fx".format(1f + it * 3.8f) },
            MixerPluginParamSpec("MIX", 0.85f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) }
        )
    ),
    GHZ_TAPE(
        id = 16,
        title = "Ghz Tape",
        shortName = "GHZ TAPE",
        accentColor = Color(0xFF7B9E6B),
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("DRIVE", 0.35f) { "%.1fx".format(1f + it * 4.5f) },
            MixerPluginParamSpec("WOW", 0.22f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("FLUT", 0.16f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TONE", 0.60f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("HISS", 0.12f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("SPEED", 0.50f) { ghzSpeedLabel(it) },
            MixerPluginParamSpec("MIX", 0.90f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) }
        )
    ),
    GHZ_TUPE(
        id = 17,
        title = "Ghz Tupe",
        shortName = "GHZ TUPE",
        accentColor = Color(0xFFD66A3E),
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("DRIVE", 0.32f) { "+%.1fdB".format(it * 24f) },
            MixerPluginParamSpec("TUBE", 0.55f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TAPE", 0.42f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("EMPH", 0.55f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("BIAS", 0.52f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MODE", 1.00f) { ghzTupeModeLabel(it) },
            MixerPluginParamSpec("MIX", 0.85f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) }
        )
    ),
    PUNCHER(
        id = 18,
        title = "Puncher",
        shortName = "PUNCHER",
        accentColor = Color(0xFF22C55E),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("ATTACK", 0.50f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("SUSTAIN", 0.50f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("BIAS", 0.50f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    TRANSIENT_STEREO(
        id = 19,
        title = "Transient Stereo",
        shortName = "TRN ST",
        accentColor = Color(0xFF38BDF8),
        category = "STEREO",
        params = listOf(
            MixerPluginParamSpec("THRESH", 0.25f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("TRN W", 0.65f) { "%.0f%%".format(it * 200f) },
            MixerPluginParamSpec("BODY W", 0.50f) { "%.0f%%".format(it * 200f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    KARBURATOR(
        id = 20,
        title = "Karburator",
        shortName = "KARB",
        accentColor = Color(0xFFF97316),
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("MODE", 0.333f) { karburatorModeLabel(it) },
            MixerPluginParamSpec("DRIVE", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("COLOR", 0.50f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("TURBO", 0.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("SAFE", 0.55f) { "%+.2f".format(it - 0.5f) }
        )
    );

    companion object {
        fun fromId(id: Int): MixerPluginId = entries.find { it.id == id } ?: NONE
        val selectablePlugins: List<MixerPluginId> =
            listOf(PUNCHER, TRANSIENT_STEREO, KARBURATOR, OTT, PRO_EQ_4V, FREE_CLIP, SIDECHAIN, VULF_COMP, GHZ_TAPE, GHZ_TUPE) + entries.filter {
                it != NONE && it != SIDECHAIN && it != FREE_CLIP && it != PRO_EQ_4V && it != OTT &&
                    it != VULF_COMP && it != GHZ_TAPE && it != GHZ_TUPE &&
                    it != PUNCHER && it != TRANSIENT_STEREO && it != KARBURATOR
            }
    }
}

val KARBURATOR_MODE_LABELS: List<String> = listOf("FUZZ", "TUBE", "TAPE", "SP404")
fun karburatorModeIndex(norm: Float): Int = (norm.coerceIn(0f, 1f) * 3f + 0.5f).toInt().coerceIn(0, 3)
fun karburatorModeLabel(norm: Float): String = KARBURATOR_MODE_LABELS[karburatorModeIndex(norm)]

val PRO_EQ_RES_FREQS_HZ: FloatArray = floatArrayOf(160f, 380f, 900f, 2100f, 4400f, 8200f)
val PRO_EQ_BAND_COLORS: List<Color> = listOf(
    Color(0xFF4FC3F7), // Band 1 - Cyan
    Color(0xFFFFD54F), // Band 2 - FabFilter Amber Gold
    Color(0xFFFF8A65), // Band 3 - Coral Orange
    Color(0xFFCE93D8)  // Band 4 - Soft Violet
)

fun ottTimePercent(norm: Float): Float = 10f * 100f.pow(norm.coerceIn(0f, 1f))

fun proEqFreqFromNorm(norm: Float): Float = 20f * 1000f.pow(norm.coerceIn(0f, 1f))
fun proEqNormFromFreq(hz: Float): Float = (ln(hz.coerceIn(20f, 20000f) / 20f) / ln(1000f)).coerceIn(0f, 1f)
fun proEqGainFromNorm(norm: Float): Float = (norm.coerceIn(0f, 1f) - 0.5f) * 36f
fun proEqNormFromGain(db: Float): Float = ((db.coerceIn(-18f, 18f) / 36f) + 0.5f).coerceIn(0f, 1f)
fun proEqQFromNorm(norm: Float): Float = 0.30f * 33.333f.pow(norm.coerceIn(0f, 1f))

fun formatProEqFreq(hz: Float): String =
    if (hz >= 1000f) "%.1fk".format(hz / 1000f) else "%.0fHz".format(hz)

fun proEqMsIndex(norm: Float): Int = when {
    norm < 0.25f -> 0
    norm < 0.75f -> 1
    else -> 2
}

fun proEqMsLabel(norm: Float): String = when (proEqMsIndex(norm)) {
    0 -> "ST"
    1 -> "MID"
    else -> "SIDE"
}

fun proEqShapeIndex(norm: Float): Int = when {
    norm < 0.17f -> 0 // BELL
    norm < 0.50f -> 1 // L-SHELF
    norm < 0.83f -> 2 // H-SHELF
    else -> 3         // CUT (HP for B1/B2, LP for B3/B4)
}

fun proEqShapeLabel(norm: Float, bandIdx: Int): String = when (proEqShapeIndex(norm)) {
    0 -> "BELL"
    1 -> "L-SHF"
    2 -> "H-SHF"
    else -> if (bandIdx < 2) "H-CUT" else "L-CUT"
}

/**
 * Computes exact RBJ biquad magnitude response (dB) at [freqHz] for a Pro EQ 4V band.
 * Matches C++ ProEqBiquad::setCoeffs pixel-for-pixel.
 */
fun evaluateProEqBandDb(
    freqHz: Float,
    bandFreqHz: Float,
    gainDb: Float,
    qVal: Float,
    shapeIdx: Int,
    bandIdx: Int,
    sampleRate: Float = 48000f
): Float {
    val fc = bandFreqHz.coerceIn(20f, sampleRate * 0.45f)
    val q = qVal.coerceIn(0.25f, 12f)
    val w0 = (2.0 * PI * fc / sampleRate)
    val cosW = cos(w0)
    val sinW = sin(w0)
    val alpha = sinW / (2.0 * q)
    val aAmp = 10.0.pow(gainDb.coerceIn(-24f, 24f) * 0.025)
    val actualShape = if (shapeIdx == 3) (if (bandIdx < 2) 3 else 4) else shapeIdx

    val b0: Double; val b1: Double; val b2: Double
    val a0: Double; val a1: Double; val a2: Double
    when (actualShape) {
        1 -> {
            val t = 2.0 * sqrt(aAmp) * alpha
            b0 = aAmp * ((aAmp + 1) - (aAmp - 1) * cosW + t)
            b1 = 2 * aAmp * ((aAmp - 1) - (aAmp + 1) * cosW)
            b2 = aAmp * ((aAmp + 1) - (aAmp - 1) * cosW - t)
            a0 = (aAmp + 1) + (aAmp - 1) * cosW + t
            a1 = -2 * ((aAmp - 1) + (aAmp + 1) * cosW)
            a2 = (aAmp + 1) + (aAmp - 1) * cosW - t
        }
        2 -> {
            val t = 2.0 * sqrt(aAmp) * alpha
            b0 = aAmp * ((aAmp + 1) + (aAmp - 1) * cosW + t)
            b1 = -2 * aAmp * ((aAmp - 1) + (aAmp + 1) * cosW)
            b2 = aAmp * ((aAmp + 1) + (aAmp - 1) * cosW - t)
            a0 = (aAmp + 1) - (aAmp - 1) * cosW + t
            a1 = 2 * ((aAmp - 1) - (aAmp + 1) * cosW)
            a2 = (aAmp + 1) - (aAmp - 1) * cosW - t
        }
        3 -> { // HP Cut
            b0 = (1 + cosW) * 0.5; b1 = -(1 + cosW); b2 = (1 + cosW) * 0.5
            a0 = 1 + alpha; a1 = -2 * cosW; a2 = 1 - alpha
        }
        4 -> { // LP Cut
            b0 = (1 - cosW) * 0.5; b1 = 1 - cosW; b2 = (1 - cosW) * 0.5
            a0 = 1 + alpha; a1 = -2 * cosW; a2 = 1 - alpha
        }
        else -> { // Bell
            b0 = 1 + alpha * aAmp; b1 = -2 * cosW; b2 = 1 - alpha * aAmp
            a0 = 1 + alpha / aAmp; a1 = -2 * cosW; a2 = 1 - alpha / aAmp
        }
    }
    val w = 2.0 * PI * freqHz.coerceIn(10f, sampleRate * 0.49f) / sampleRate
    val cw = cos(w); val sw = sin(w)
    val c2w = cos(2 * w); val s2w = sin(2 * w)
    val numRe = b0 + b1 * cw + b2 * c2w
    val numIm = -(b1 * sw + b2 * s2w)
    val denRe = a0 + a1 * cw + a2 * c2w
    val denIm = -(a1 * sw + a2 * s2w)
    val numSq = numRe * numRe + numIm * numIm
    val denSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-12)
    val mag = sqrt(numSq / denSq).coerceAtLeast(1e-6)
    return (20.0 * log10(mag)).toFloat().coerceIn(-30f, 30f)
}

/**
 * Sums the live dynamic Resonance Suppression dip curve (negative dB) across all 6 detector bands.
 */
fun evaluateProEqResSuppressionDb(freqHz: Float, resCutDb6: FloatArray, qSharp: Float = 3.6f): Float {
    var totalDb = 0f
    val logF = ln(freqHz.coerceIn(20f, 20000f))
    val sigma = (0.38f / (qSharp.coerceIn(1.5f, 8f) / 3.6f)).coerceIn(0.14f, 0.5f)
    for (r in 0 until minOf(PRO_EQ_RES_FREQS_HZ.size, resCutDb6.size)) {
        val cut = resCutDb6[r]
        if (cut < -0.02f) {
            val d = (logF - ln(PRO_EQ_RES_FREQS_HZ[r])) / sigma
            totalDb += cut * kotlin.math.exp(-d * d)
        }
    }
    return totalDb.coerceIn(-18f, 0f)
}

val FREE_CLIP_CURVE_LABELS: List<String> = listOf("HARD", "QUINTIC", "CUBIC", "TANH", "ARCTAN", "SIN")

fun freeClipTypeIndex(norm: Float): Int =
    round(norm.coerceIn(0f, 1f) * 5f).toInt().coerceIn(0, 5)

fun freeClipTypeLabel(norm: Float): String =
    FREE_CLIP_CURVE_LABELS[freeClipTypeIndex(norm)]

fun freeClipShapeSample(u: Float, clipType: Int): Float = when (clipType) {
    0 -> u.coerceIn(-1f, 1f)
    1 -> {
        val v = (u * 0.8f).coerceIn(-1f, 1f)
        val v2 = v * v
        (v - v2 * v2 * v * 0.2f) * 1.25f
    }
    2 -> {
        val v = (u / 1.5f).coerceIn(-1f, 1f)
        1.5f * v - 0.5f * v * v * v
    }
    3 -> tanh((u * 1.4f).toDouble()).toFloat()
    4 -> (atan((u * 1.8f).toDouble()) * (2.0 / PI)).toFloat()
    else -> sin((u.coerceIn(-1f, 1f) * (PI * 0.5)).toDouble()).toFloat()
}

fun sidechainModeLabel(norm: Float): String = when {
    norm < 0.25f -> "DUCK"
    norm < 0.75f -> "SOOTHE"
    else -> "GULLFOSS"
}

fun sidechainModeSubtitle(norm: Float): String = when {
    norm < 0.25f -> "Broadband pumping • Clean zero-EQ ducking"
    norm < 0.75f -> "Soothe2 resonance tamer • Keyed or Master self"
    else -> "Adaptive EQ • Dynamic Recover & Tame balance"
}

fun ghzSpeedIndex(norm: Float): Int = when {
    norm < 0.33f -> 0
    norm < 0.67f -> 1
    else -> 2
}

fun ghzSpeedLabel(norm: Float): String = when (ghzSpeedIndex(norm)) {
    0 -> "7.5 IPS"
    1 -> "15 IPS"
    else -> "30 IPS"
}

val GHZ_TUPE_MODE_LABELS: List<String> = listOf("OPTO", "TRIODE", "TAPE", "BOTH")

fun ghzTupeModeIndex(norm: Float): Int =
    round(norm.coerceIn(0f, 1f) * 3f).toInt().coerceIn(0, 3)

fun ghzTupeModeLabel(norm: Float): String = GHZ_TUPE_MODE_LABELS[ghzTupeModeIndex(norm)]

fun evaluateGhzTupeCurve(x: Float, driveNorm: Float, tubeNorm: Float, tapeNorm: Float, biasNorm: Float, modeIdx: Int): Float {
    val driveGain = 10f.pow((driveNorm.coerceIn(0f, 1f) * 24f) * 0.05f)
    val biasOff = (biasNorm.coerceIn(0f, 1f) - 0.5f) * 0.42f
    val tubeGain = if (modeIdx == 2) 0f else (tubeNorm * if (modeIdx == 0) 0.7f else 1f)
    val tapeGain = if (modeIdx == 1) 0f else (tapeNorm * if (modeIdx == 0) 0.55f else 1f)
    var v = x * driveGain
    if (tubeGain > 0.005f) {
        val b = v * (1f + tubeGain * 2.8f) + biasOff
        val t = if (b >= 0f) tanh((b * 1.25f).toDouble()).toFloat() else b / (1f + kotlin.math.abs(b) * 0.65f)
        v = v * (1f - tubeGain) + t * tubeGain
    }
    if (tapeGain > 0.005f) {
        val tp = tanh((v * (1f + tapeGain * 2.1f)).toDouble()).toFloat() * 0.96f
        v = v * (1f - tapeGain) + tp * tapeGain
    }
    return (v / sqrt(driveGain)).coerceIn(-1.2f, 1.2f)
}

fun evaluateVulfCompGainDb(inDb: Float, compNorm: Float): Float {
    val threshDb = -4f - compNorm.coerceIn(0f, 1f) * 30f
    val ratio = 2f + compNorm.coerceIn(0f, 1f) * 10f
    return if (inDb > threshDb) threshDb + (inDb - threshDb) / ratio else inDb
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

const val MIXER_SLOT_MS_PARAM_INDEX = 23

val SATURATOR_MODE_LABELS: List<String> = listOf("TAPE", "TUBE", "VCA", "TURBO")

fun saturatorModeIndex(norm: Float): Int =
    round(norm.coerceIn(0f, 1f) * 3f).toInt().coerceIn(0, 3)

fun saturatorModeLabel(norm: Float): String =
    SATURATOR_MODE_LABELS[saturatorModeIndex(norm)]

fun saturatorShapeSample(x: Float, modeIdx: Int): Float = when (modeIdx) {
    1 -> { // Tube: warm asymmetric curve
        val bias = x + 0.14f * x * x
        tanh((bias * 0.95f).toDouble()).toFloat() * 1.02f
    }
    2 -> { // VCA: punchy soft-knee console saturation
        val ax = kotlin.math.abs(x)
        val shaped = ax / (1f + 0.35f * ax * ax)
        (if (x < 0f) -shaped else shaped) * 1.15f
    }
    3 -> { // Turbo: aggressive high-crest drive
        val t = tanh((x * 1.65f).toDouble()).toFloat()
        (t + 0.18f * sin((x * 2.2f).toDouble()).toFloat()).coerceIn(-1f, 1f)
    }
    else -> tanh(x.toDouble()).toFloat() // Tape
}

fun slotMsModeIndex(norm: Float): Int = when {
    norm < 0.25f -> 0
    norm < 0.75f -> 1
    else -> 2
}

fun slotMsModeLabel(norm: Float): String = when (slotMsModeIndex(norm)) {
    0 -> "STEREO"
    1 -> "MID"
    else -> "SIDE"
}

/**
 * Pure helper to swap or reorder mixer insert slots on a channel (0..9).
 */
fun reorderMixerSlots(slots: List<MixerSlotConfig>, fromIdx: Int, toIdx: Int): List<MixerSlotConfig> {
    if (fromIdx == toIdx || fromIdx !in 0 until 10 || toIdx !in 0 until 10) return slots
    val padded = MutableList(10) { idx -> slots.getOrElse(idx) { MixerSlotConfig(slotIndex = idx) } }
    val moved = padded.removeAt(fromIdx)
    padded.add(toIdx, moved)
    return padded.mapIndexed { idx, s -> s.copy(slotIndex = idx) }
}

/**
 * Deep-copies a channel's plugin chain (all 10 slots) cleanly for pasting onto another channel.
 */
fun cloneMixerPluginChain(slots: List<MixerSlotConfig>): List<MixerSlotConfig> =
    List(10) { idx ->
        val src = slots.getOrNull(idx)
        if (src == null) MixerSlotConfig(slotIndex = idx)
        else src.copy(slotIndex = idx, params = src.params.toList())
    }

/**
 * Deep-copies a single plugin slot for pasting onto any slot/channel.
 */
fun cloneMixerSlot(slot: MixerSlotConfig, targetSlotIndex: Int): MixerSlotConfig =
    slot.copy(slotIndex = targetSlotIndex, params = slot.params.toList())

/**
 * Moves or swaps a plugin slot between two channels (drag-out / drag-in).
 * When the destination slot is empty, the plugin moves cleanly leaving source empty.
 * Returns Pair(updatedSourceSlots, updatedDestSlots).
 */
fun swapSlotsAcrossChannels(
    srcSlots: List<MixerSlotConfig>,
    srcSlotIdx: Int,
    dstSlots: List<MixerSlotConfig>,
    dstSlotIdx: Int
): Pair<List<MixerSlotConfig>, List<MixerSlotConfig>> {
    val srcPadded = MutableList(10) { idx -> srcSlots.getOrElse(idx) { MixerSlotConfig(slotIndex = idx) } }
    val dstPadded = MutableList(10) { idx -> dstSlots.getOrElse(idx) { MixerSlotConfig(slotIndex = idx) } }
    if (srcSlotIdx !in 0 until 10 || dstSlotIdx !in 0 until 10) return srcPadded to dstPadded
    val a = srcPadded[srcSlotIdx]
    val b = dstPadded[dstSlotIdx]
    srcPadded[srcSlotIdx] = b.copy(slotIndex = srcSlotIdx, params = b.params.toList())
    dstPadded[dstSlotIdx] = a.copy(slotIndex = dstSlotIdx, params = a.params.toList())
    return srcPadded to dstPadded
}

sealed class SlotDropResult {
    data object None : SlotDropResult()
    data object DeleteToTrash : SlotDropResult()
    data class MoveToSlot(val channelIndex: Int, val slotIndex: Int) : SlotDropResult()
}

/**
 * Resolves the active drop target for a dragged mixer plugin slot.
 * Trash drop zone takes priority over underlying slots so deletion always feels decisive.
 */
fun resolveSlotDropTarget(
    slotBounds: Map<Pair<Int, Int>, androidx.compose.ui.geometry.Rect>,
    trashBounds: androidx.compose.ui.geometry.Rect?,
    pointerRootPos: androidx.compose.ui.geometry.Offset,
    sourceKey: Pair<Int, Int>
): SlotDropResult {
    if (trashBounds != null && trashBounds.inflate(14f).contains(pointerRootPos)) {
        return SlotDropResult.DeleteToTrash
    }
    for ((key, rect) in slotBounds) {
        if (rect.contains(pointerRootPos)) {
            return if (key == sourceKey) SlotDropResult.None
            else SlotDropResult.MoveToSlot(key.first, key.second)
        }
    }
    return SlotDropResult.None
}

/**
 * Returns true if at least one insert slot on the channel holds an active plugin.
 */
fun hasLoadedSlots(slots: List<MixerSlotConfig>): Boolean =
    slots.any { MixerPluginId.fromId(it.pluginType) != MixerPluginId.NONE }

/**
 * Returns true when the channel has at least one loaded plugin and ALL loaded plugins are bypassed.
 */
fun allLoadedSlotsBypassed(slots: List<MixerSlotConfig>): Boolean {
    val loaded = slots.filter { MixerPluginId.fromId(it.pluginType) != MixerPluginId.NONE }
    return loaded.isNotEmpty() && loaded.all { it.bypassed }
}

/**
 * Sets bypassed flag on all loaded insert slots of a channel while preserving empty slots cleanly.
 */
fun setAllSlotsBypass(slots: List<MixerSlotConfig>, bypassed: Boolean): List<MixerSlotConfig> =
    List(10) { idx ->
        val slot = slots.getOrNull(idx) ?: MixerSlotConfig(slotIndex = idx)
        if (MixerPluginId.fromId(slot.pluginType) != MixerPluginId.NONE) {
            slot.copy(slotIndex = idx, bypassed = bypassed, params = slot.params.toList())
        } else {
            slot.copy(slotIndex = idx, params = slot.params.toList())
        }
    }

