package com.example.audio

import kotlin.math.ceil

/**
 * Koala Sampler-style playback/launch quantization modes configured inside the BPM popup.
 */
enum class KoalaLaunchQuantize(val id: String, val label: String) {
    OFF("off", "OFF"),
    BEAT_1("1_beat", "1 BEAT"),
    BAR_1("1_bar", "1 BAR"),
    SEQ_END("seq_end", "SEQ END"),
    AUTO_PLAY("auto_play", "AUTO PLAY");

    companion object {
        fun fromId(raw: String?): KoalaLaunchQuantize =
            entries.firstOrNull { it.id == raw } ?: OFF
    }
}

/**
 * Computes the quantized target beat for launching/switching a sequence or clip
 * according to the active KoalaLaunchQuantize mode.
 */
fun computeQuantizedLaunchBeat(
    currentBeat: Float,
    mode: KoalaLaunchQuantize,
    patternLengthBeats: Float = 4f
): Float {
    val safeBeat = currentBeat.coerceAtLeast(0f)
    val safePatLen = patternLengthBeats.coerceAtLeast(0.25f)
    return when (mode) {
        KoalaLaunchQuantize.OFF, KoalaLaunchQuantize.AUTO_PLAY -> safeBeat
        KoalaLaunchQuantize.BEAT_1 -> ceil(safeBeat.toDouble()).toFloat()
        KoalaLaunchQuantize.BAR_1 -> (ceil(safeBeat.toDouble() / 4.0) * 4.0).toFloat()
        KoalaLaunchQuantize.SEQ_END -> (ceil(safeBeat.toDouble() / safePatLen.toDouble()) * safePatLen.toDouble()).toFloat()
    }
}
