package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Lightweight fallback synthesizer for environments where the native ARM64 engine
 * is not running (e.g. host tests or x86_64 emulator without ARM translation).
 */
class AudioTrackSynthesizer {
    private var audioTrack: AudioTrack? = null
    private var synthJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    @Volatile
    private var activeFreq = 0f

    @Volatile
    private var activeGain = 0f

    fun start() {
        if (audioTrack != null) return
        val sampleRate = 44100
        val bufferSize = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ) * 2

        try {
            audioTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()

            audioTrack?.play()

            synthJob = scope.launch {
                val shortBuffer = ShortArray(512)
                var phase = 0.0
                while (isActive) {
                    val freq = activeFreq
                    val gain = activeGain
                    for (i in shortBuffer.indices) {
                        if (gain > 0.001f && freq > 20f) {
                            phase += 2.0 * PI * freq / sampleRate
                            if (phase > 2.0 * PI) phase -= 2.0 * PI
                            val sample = (sin(phase) * gain * 30000).toInt()
                            shortBuffer[i] = sample.coerceIn(-32768, 32767).toShort()
                        } else {
                            shortBuffer[i] = 0
                        }
                    }
                    if (activeGain > 0.001f) {
                        activeGain *= 0.995f
                    }
                    audioTrack?.write(shortBuffer, 0, shortBuffer.size)
                }
            }
        } catch (_: Exception) {
            // AudioTrack unavailable
        }
    }

    fun trigger(padId: Int, velocity: Float) {
        val baseFreq = when (padId % 16) {
            0 -> 65.41f
            1 -> 130.81f
            2 -> 261.63f
            3 -> 329.63f
            4 -> 392.00f
            5 -> 523.25f
            6 -> 587.33f
            7 -> 659.25f
            8 -> 783.99f
            9 -> 880.00f
            10 -> 987.77f
            11 -> 1046.50f
            12 -> 1174.66f
            13 -> 1318.51f
            14 -> 1567.98f
            else -> 1760.00f
        }
        activeFreq = baseFreq
        activeGain = velocity.coerceIn(0.1f, 1.0f)
    }

    fun stop() {
        synthJob?.cancel()
        synthJob = null
        try {
            audioTrack?.stop()
            audioTrack?.release()
        } catch (_: Exception) {}
        audioTrack = null
    }
}
