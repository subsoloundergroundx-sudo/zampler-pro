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
            MixerPluginParamSpec("TIME", 0.45f) { "%.0fms".format(10f + it * 940f) },
            MixerPluginParamSpec("FDBK", 0.35f) { "%.0f%%".format(it * 85f) },
            MixerPluginParamSpec("TONE", 0.70f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("WET", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("SYNC", 0.00f) { if (it >= 0.5f) "BPM" else "FREE" },
            MixerPluginParamSpec("DIV", 7f / 13f) { bpmSyncDivLabel(it) }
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
            MixerPluginParamSpec("WET", 0.30f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("SYNC", 0.00f) { if (it >= 0.5f) "BPM" else "FREE" },
            MixerPluginParamSpec("DIV", 10f / 13f) { bpmSyncDivLabel(it) }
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
            MixerPluginParamSpec("SOURCE", 11f / 74f) { sidechainSourceShortLabel(sidechainSourceCodeFromNorm(it)) },
            MixerPluginParamSpec("PHASE", 0.50f) { sidechainPhaseLabel(it) },
            MixerPluginParamSpec("MASK", 0.00f) { "%.0f%%".format(it * 100f) }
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
    ),
    EXCITER_X(
        id = 21,
        title = "Exciter X",
        shortName = "EXCITER X",
        accentColor = Color(0xFF00E5FF),
        category = "COLOR",
        params = listOf(
            MixerPluginParamSpec("XOV LO", 0.42f) { formatProEqFreq(exciterXLoFreqFromNorm(it)) },
            MixerPluginParamSpec("XOV HI", 0.48f) { formatProEqFreq(exciterXHiFreqFromNorm(it)) },
            MixerPluginParamSpec("PHASE", 0.00f) { if (it >= 0.5f) "LIN" else "MIN" },
            MixerPluginParamSpec("ROUTE", 0.00f) { exciterXRouteLabel(it) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) },
            // LOW (6..11)
            MixerPluginParamSpec("L DRV", 0.28f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L SAT", 0.00f) { exciterXSatLabel(it) },
            MixerPluginParamSpec("L MIX", 0.85f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L BAL", 0.50f) { exciterXBalanceLabel(it) },
            MixerPluginParamSpec("L DRV M", 0.28f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("L DRV S", 0.15f) { "%.0f%%".format(it * 100f) },
            // MID (12..17)
            MixerPluginParamSpec("M DRV", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M SAT", 2f / 6f) { exciterXSatLabel(it) },
            MixerPluginParamSpec("M MIX", 0.85f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M BAL", 0.50f) { exciterXBalanceLabel(it) },
            MixerPluginParamSpec("M DRV M", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("M DRV S", 0.30f) { "%.0f%%".format(it * 100f) },
            // HIGH (18..23)
            MixerPluginParamSpec("H DRV", 0.40f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H SAT", 3f / 6f) { exciterXSatLabel(it) },
            MixerPluginParamSpec("H MIX", 0.90f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H BAL", 0.50f) { exciterXBalanceLabel(it) },
            MixerPluginParamSpec("H DRV M", 0.30f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("H DRV S", 0.48f) { "%.0f%%".format(it * 100f) }
        )
    ),
    SUPER_COMP(
        id = 22,
        title = "SuperComp",
        shortName = "SUPERCOMP",
        accentColor = Color(0xFFFF8C42),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("THRESH", 0.667f) { "%.1fdB".format(-60f + it * 60f) },
            MixerPluginParamSpec("RATIO", 0.34f) { "%.2f:1".format(superCompRatioFromNorm(it)) },
            MixerPluginParamSpec("ATTACK", 0.35f) {
                val ms = superCompAttackMsFromNorm(it)
                if (ms < 10f) "%.1fms".format(ms) else "%.0fms".format(ms)
            },
            MixerPluginParamSpec("RELEASE", 0.36f) {
                val ms = superCompReleaseMsFromNorm(it)
                if (ms >= 1000f) "%.2fs".format(ms / 1000f) else "%.0fms".format(ms)
            },
            MixerPluginParamSpec("GAIN", 0.50f) { "%+.1fdB".format((it - 0.5f) * 48f) },
            MixerPluginParamSpec("ARC", 1.00f) { if (it >= 0.5f) "ARC" else "MAN" },
            MixerPluginParamSpec("MODE", 0.00f) { if (it >= 0.5f) "ELECTRO" else "OPTO" },
            MixerPluginParamSpec("CHAR", 1.00f) { if (it >= 0.5f) "WARM" else "SMOOTH" },
            MixerPluginParamSpec("KNEE", 0.50f) { "%.1fdB".format(it * 12f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) }
        )
    ),
    TRANSIENT_SHAPE(
        id = 23,
        title = "TransientShape",
        shortName = "TRN SHAPE",
        accentColor = Color(0xFF00F0B5),
        category = "DYNAMICS",
        params = listOf(
            MixerPluginParamSpec("ATTACK", 0.50f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("SUSTAIN", 0.50f) { "%+.0f%%".format((it - 0.5f) * 200f) },
            MixerPluginParamSpec("SPEED", 0.40f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("FOCUS", 0.50f) {
                when {
                    it < 0.35f -> "LOW"
                    it > 0.65f -> "HIGH"
                    else -> "FULL"
                }
            },
            MixerPluginParamSpec("CLIP", 0.35f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("MIX", 1.00f) { "%.0f%%".format(it * 100f) },
            MixerPluginParamSpec("OUT", 0.50f) { "%+.1fdB".format((it - 0.5f) * 24f) }
        )
    );

    companion object {
        fun fromId(id: Int): MixerPluginId = entries.find { it.id == id } ?: NONE
        val selectablePlugins: List<MixerPluginId> =
            listOf(
                EXCITER_X, SUPER_COMP, TRANSIENT_SHAPE,
                PUNCHER, TRANSIENT_STEREO, KARBURATOR, OTT, PRO_EQ_4V,
                FREE_CLIP, SIDECHAIN, VULF_COMP, GHZ_TAPE, GHZ_TUPE
            ) + entries.filter {
                it != NONE && it != EXCITER_X && it != SUPER_COMP && it != TRANSIENT_SHAPE &&
                    it != SIDECHAIN && it != FREE_CLIP && it != PRO_EQ_4V && it != OTT &&
                    it != VULF_COMP && it != GHZ_TAPE && it != GHZ_TUPE &&
                    it != PUNCHER && it != TRANSIENT_STEREO && it != KARBURATOR
            }
    }
}

val BPM_SYNC_DIV_LABELS: List<String> = listOf(
    "1/1", "1/2", "1/2D", "1/2T",
    "1/4", "1/4D", "1/4T",
    "1/8", "1/8D", "1/8T",
    "1/16", "1/16D", "1/16T", "1/32"
)

val BPM_SYNC_DIV_BEATS: FloatArray = floatArrayOf(
    4f, 2f, 3f, 4f / 3f,
    1f, 1.5f, 2f / 3f,
    0.5f, 0.75f, 1f / 3f,
    0.25f, 0.375f, 1f / 6f, 0.125f
)

fun bpmSyncDivIndex(norm: Float): Int =
    round(norm.coerceIn(0f, 1f) * 13f).toInt().coerceIn(0, 13)

fun bpmSyncDivLabel(norm: Float): String = BPM_SYNC_DIV_LABELS[bpmSyncDivIndex(norm)]

fun bpmSyncDivMs(divIdx: Int, bpm: Float): Float {
    val safeBpm = bpm.coerceIn(40f, 300f)
    val beats = BPM_SYNC_DIV_BEATS[divIdx.coerceIn(0, 13)]
    return (60000f / safeBpm) * beats
}

fun sidechainPhaseLabel(norm: Float): String = when {
    norm < 0.25f -> "OFF"
    norm < 0.75f -> "ALIGN"
    else -> "INV"
}

/**
 * Pure Kotlin mirror of C++ SuperCompDSP transfer curve & scaling for UI visualization and unit tests.
 */
fun superCompRatioFromNorm(norm: Float): Float {
    val n = norm.coerceIn(0f, 1f)
    return if (n < 0.20f) {
        0.5f + (n / 0.20f) * 0.5f
    } else {
        50f.pow((n - 0.20f) / 0.80f)
    }
}

fun superCompAttackMsFromNorm(norm: Float): Float =
    0.5f * 1000f.pow(norm.coerceIn(0f, 1f))

fun superCompReleaseMsFromNorm(norm: Float): Float =
    5f * 1000f.pow(norm.coerceIn(0f, 1f))

fun evaluateSuperCompCurveDb(inDb: Float, threshDb: Float, ratio: Float, kneeDb: Float): Float {
    val safeRatio = ratio.coerceIn(0.5f, 50f)
    val slope = (1f / safeRatio) - 1f
    if (kneeDb > 0.05f) {
        val halfK = kneeDb * 0.5f
        val delta = inDb - threshDb
        if (delta <= -halfK) return inDb
        if (delta >= halfK) return threshDb + delta / safeRatio
        val x = delta + halfK
        return inDb + (slope * x * x) / (2f * kneeDb)
    }
    return if (inDb <= threshDb) inDb else threshDb + (inDb - threshDb) / safeRatio
}

val KARBURATOR_MODE_LABELS: List<String> = listOf("FUZZ", "TUBE", "TAPE", "SP404")
fun karburatorModeIndex(norm: Float): Int = (norm.coerceIn(0f, 1f) * 3f + 0.5f).toInt().coerceIn(0, 3)
fun karburatorModeLabel(norm: Float): String = KARBURATOR_MODE_LABELS[karburatorModeIndex(norm)]

val EXCITER_X_SAT_LABELS: List<String> = listOf("WARM", "ANALOG", "TAPE", "TUBE", "TRIODE", "DIODE", "DUAL TRI")
val EXCITER_X_SAT_SHORT_LABELS: List<String> = listOf("WARM", "ANLG", "TAPE", "TUBE", "TRIO", "DIOD", "2xTR")
val EXCITER_X_ROUTE_LABELS: List<String> = listOf("ST", "MID", "SIDE", "M/S")
val EXCITER_X_BAND_NAMES: List<String> = listOf("LOW", "MID", "HIGH")
val EXCITER_X_BAND_COLORS: List<Color> = listOf(
    Color(0xFFFF9800), // LOW - Amber
    Color(0xFF00E5FF), // MID - Cyan
    Color(0xFFE040FB)  // HIGH - Magenta
)

fun exciterXLoFreqFromNorm(norm: Float): Float = 60f * 20f.pow(norm.coerceIn(0f, 1f))
fun exciterXLoNormFromFreq(hz: Float): Float = (ln(hz.coerceIn(60f, 1200f) / 60f) / ln(20f)).coerceIn(0f, 1f)
fun exciterXHiFreqFromNorm(norm: Float): Float = 1500f * 8f.pow(norm.coerceIn(0f, 1f))
fun exciterXHiNormFromFreq(hz: Float): Float = (ln(hz.coerceIn(1500f, 12000f) / 1500f) / ln(8f)).coerceIn(0f, 1f)

fun exciterXSatIndex(norm: Float): Int = round(norm.coerceIn(0f, 1f) * 6f).toInt().coerceIn(0, 6)
fun exciterXSatLabel(norm: Float): String = EXCITER_X_SAT_LABELS[exciterXSatIndex(norm)]
fun exciterXRouteIndex(norm: Float): Int = round(norm.coerceIn(0f, 1f) * 3f).toInt().coerceIn(0, 3)
fun exciterXRouteLabel(norm: Float): String = EXCITER_X_ROUTE_LABELS[exciterXRouteIndex(norm)]
fun exciterXBalanceLabel(norm: Float): String = when {
    norm < 0.45f -> "M+${((0.5f - norm) * 200f).toInt()}"
    norm > 0.55f -> "S+${((norm - 0.5f) * 200f).toInt()}"
    else -> "CTR"
}

/**
 * Computes reactive band color intensity (0.14..0.92) combining user drive setting and live harmonic energy.
 */
fun exciterXBandGlowIntensity(driveNorm: Float, liveExcite: Float, isActive: Boolean): Float {
    val base = if (isActive) 0.18f else 0.10f
    val driven = (driveNorm.coerceIn(0f, 1f) * 0.46f) + (liveExcite.coerceIn(0f, 1f) * 0.34f)
    return (base + driven).coerceIn(0.10f, 0.92f)
}

/**
 * Pure Kotlin mirror of C++ ExciterXPoolItem::saturateMode for curves and unit tests.
 */
fun exciterXSaturateSample(x: Float, modeIdx: Int, driveNorm: Float): Float {
    val d = driveNorm.coerceIn(0f, 1f)
    if (d <= 0.0005f) return x
    val g = 1f + d * 6.5f
    val inp = (x * g).coerceIn(-8f, 8f)
    val y = when (modeIdx.coerceIn(0, 6)) {
        0 -> { // WARM
            val biased = inp + 0.12f * inp * inp
            tanh((biased * 0.85f).toDouble()).toFloat() * 1.05f
        }
        1 -> { // ANALOG
            val a = tanh((inp * 0.92f).toDouble()).toFloat()
            val q = 0.08f * inp * inp * (if (inp >= 0f) 1f else -0.6f)
            a + q * 0.45f
        }
        2 -> { // TAPE
            tanh((inp * 1.15f).toDouble()).toFloat() * 0.96f
        }
        3 -> { // TUBE
            if (inp >= 0f) tanh((inp * 1.25f).toDouble()).toFloat()
            else inp / (1f + kotlin.math.abs(inp) * 0.72f)
        }
        4 -> { // TRIODE
            val b = inp + 0.18f
            val shaped = if (b >= 0f) tanh((b * 1.08f).toDouble()).toFloat()
            else b / (1f + kotlin.math.abs(b) * 0.52f)
            shaped - tanh((0.18f * 1.08f).toDouble()).toFloat()
        }
        5 -> { // DIODE
            if (inp >= 0f) (atan((inp * 2.1f).toDouble()) * (2.0 / PI)).toFloat()
            else tanh((inp * 0.78f).toDouble()).toFloat() * 0.86f
        }
        else -> { // DUAL TRIODE
            val s1 = if (inp >= 0f) tanh((inp * 1.15f).toDouble()).toFloat()
            else inp / (1f + kotlin.math.abs(inp) * 0.60f)
            val s2 = s1 * (1f + d * 0.85f) + 0.10f * s1 * s1
            tanh((s2 * 1.12f).toDouble()).toFloat() * 0.95f
        }
    }
    val comp = 1f / sqrt(1f + d * 2.4f)
    return (y * comp).coerceIn(-1.5f, 1.5f)
}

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

