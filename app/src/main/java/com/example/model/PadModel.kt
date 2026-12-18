package com.example.model

import androidx.compose.ui.graphics.Color

enum class PadBank(val index: Int, val label: String, val symbol: String, val baseColor: Color) {
    BANK_A(0, "A", "□", Color(0xFFFF7EB6)), // Square [□] - Pastel Pink
    BANK_B(1, "B", "○", Color(0xFF7EE787)), // Circle [○] - Pastel Mint
    BANK_C(2, "C", "✕", Color(0xFF79C0FF)), // Cross [✕] - Pastel Lavender Blue
    BANK_D(3, "D", "Δ", Color(0xFFFFE066))  // Triangle [Δ] - Pastel Warm Yellow
}

data class PadState(
    val id: Int,
    val bankIndex: Int,
    val localIndex: Int, // 0..15
    val name: String,
    val busId: Int = bankIndex,
    val isOneShot: Boolean = true,
    val isLoop: Boolean = false,
    val isReverse: Boolean = false,
    val cropStart: Float = 0.0f,
    val cropEnd: Float = 1.0f,
    val volume: Float = 0.9f,
    val pan: Float = 0.0f,
    val pitchSemi: Float = 0.0f,
    val waveformPoints: List<Float> = emptyList(),
    val isPlaying: Boolean = false
)

data class BusState(
    val id: Int,
    val name: String,
    val symbol: String,
    val color: Color,
    val volume: Float = 0.85f,
    val pan: Float = 0.0f,
    val isMuted: Boolean = false,
    val isSoloed: Boolean = false,
    // DPC Clipper
    val dpcEnabled: Boolean = false,
    val dpcInputGainDb: Float = 0.0f,
    val dpcThresholdDb: Float = -1.0f,
    val dpcOutputGainDb: Float = 0.0f,
    // Filter
    val filterType: Int = 0, // 0: Bypass, 1: LP, 2: HP, 3: BP
    val filterCutoff: Float = 12000f,
    val filterResonance: Float = 1.0f
)

enum class PerformPreset {
    VANILLA,
    STRAWBERRY
}

enum class NavigationTab {
    SAMPLE,
    SEQUENCE,
    PERFORM
}

enum class SettingsTab {
    GENERAL,
    AUDIO,
    MIDI,
    EXTRAS
}
