package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

/**
 * High-quality audio recording utility for direct mic sampling into pads.
 * Strictly executes on Dispatchers.IO to never block the UI thread.
 */
class AudioRecorder {
    private var isRecording = false
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    suspend fun recordSample(maxSeconds: Int = 4, onFinished: (FloatArray) -> Unit) = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ) * 2

        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )

            val maxSamples = sampleRate * maxSeconds
            val capturedShorts = ShortArray(maxSamples)
            val chunk = ShortArray(1024)

            audioRecord?.startRecording()
            isRecording = true

            var totalRead = 0
            while (isRecording && totalRead < maxSamples) {
                val read = audioRecord?.read(chunk, 0, minOf(chunk.size, maxSamples - totalRead)) ?: -1
                if (read > 0) {
                    System.arraycopy(chunk, 0, capturedShorts, totalRead, read)
                    totalRead += read
                } else {
                    break
                }
            }

            stopRecording()

            if (totalRead > 100) {
                // Normalize and convert to float array
                val floats = FloatArray(totalRead)
                var maxVal = 1f
                for (i in 0 until totalRead) {
                    val s = capturedShorts[i].toFloat()
                    floats[i] = s
                    maxVal = max(maxVal, kotlin.math.abs(s))
                }
                for (i in 0 until totalRead) {
                    floats[i] /= maxVal
                }
                withContext(Dispatchers.Default) {
                    onFinished(floats)
                }
            }
        } catch (_: Exception) {
            stopRecording()
        }
    }

    fun stopRecording() {
        isRecording = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
        } catch (_: Exception) {}
        audioRecord = null
    }
}
