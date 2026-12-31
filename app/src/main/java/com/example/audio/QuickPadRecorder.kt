package com.example.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Lightweight real microphone AudioRecord helper writing 16-bit mono PCM WAV directly
 * into cacheDir so empty pads can capture mic recordings with zero mocks.
 */
class QuickMicPadRecorder(private val context: Context) {
    private val recording = AtomicBoolean(false)
    private var workerThread: Thread? = null
    @Volatile private var activeOutputFile: File? = null

    fun isRecording(): Boolean = recording.get()

    @SuppressLint("MissingPermission")
    fun startRecording(sampleRate: Int = 48000): Result<File> {
        if (recording.get()) return Result.failure(IllegalStateException("Already recording"))
        val safeRate = sampleRate.coerceIn(16000, 48000)
        val minBuf = AudioRecord.getMinBufferSize(
            safeRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                safeRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2
            )
        }.getOrElse { return Result.failure(it) }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return Result.failure(IllegalStateException("Microfone não disponível"))
        }

        val outFile = File(context.cacheDir, "pad_mic_${System.currentTimeMillis()}.wav")
        activeOutputFile = outFile
        recording.set(true)

        val t = Thread({
            val pcmStream = ByteArrayOutputStream()
            val buf = ByteArray(minBuf)
            try {
                recorder.startRecording()
                while (recording.get()) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read > 0) {
                        pcmStream.write(buf, 0, read)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
            val pcm = pcmStream.toByteArray()
            writeWav16Mono(outFile, pcm, safeRate)
        }, "QuickMicPadRec")
        workerThread = t
        t.start()
        return Result.success(outFile)
    }

    fun stopRecording(): File? {
        recording.set(false)
        runCatching { workerThread?.join(1500L) }
        workerThread = null
        return activeOutputFile?.takeIf { it.exists() && it.length() > 44L }
    }

    private fun writeWav16Mono(file: File, pcm: ByteArray, sampleRate: Int) {
        val dataSize = pcm.size
        val byteRate = sampleRate * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataSize)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(1) // mono
            putInt(sampleRate)
            putInt(byteRate)
            putShort(2) // block align
            putShort(16) // bits per sample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataSize)
        }.array()
        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(pcm)
        }
    }
}
