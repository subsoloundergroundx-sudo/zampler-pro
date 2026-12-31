package com.example.audio

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

data class DecodedAudio(
    val name: String,
    val directBuffer: ByteBuffer,
    val frames: Int,
    val sampleRate: Int,
    val durationSec: Float,
    val waveform: FloatArray,
    val sampleId: String = java.util.UUID.randomUUID().toString()
)

object AudioDecoder {
    private const val TAG = "AudioDecoder"
    private const val TIMEOUT_US = 10000L

    suspend fun decodeAudioUri(
        context: Context,
        uri: Uri,
        targetSampleRate: Int
    ): Result<DecodedAudio> = withContext(Dispatchers.Default) {
        val fileName = getFileName(context, uri) ?: "imported_sample"
        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
            ?: return@withContext Result.failure(Exception("Could not open file descriptor for: $uri"))

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(pfd.fileDescriptor)
            decodeFromExtractor(extractor, fileName, targetSampleRate)
        } catch (e: Exception) {
            Log.e(TAG, "Audio decode error for URI", e)
            Result.failure(e)
        } finally {
            try {
                extractor.release()
                pfd.close()
            } catch (t: Throwable) {
                // Ignore cleanup errors
            }
        }
    }

    // Bounded LRU cache for instant timbre/sample previews without re-decoding on every tap
    private const val MAX_PREVIEW_CACHE_ENTRIES = 6
    private const val MAX_PREVIEW_CACHE_BYTES = 24L * 1024L * 1024L
    private val previewCacheLock = Any()
    private var previewCacheBytes = 0L
    private val previewCache = object : LinkedHashMap<String, DecodedAudio>(MAX_PREVIEW_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DecodedAudio>?): Boolean {
            if (eldest != null && (size > MAX_PREVIEW_CACHE_ENTRIES || previewCacheBytes > MAX_PREVIEW_CACHE_BYTES)) {
                previewCacheBytes -= eldest.value.directBuffer.capacity().toLong()
                return true
            }
            return false
        }
    }

    fun getCachedPreview(key: String): DecodedAudio? = synchronized(previewCacheLock) {
        previewCache[key]
    }

    fun putCachedPreview(key: String, decoded: DecodedAudio) = synchronized(previewCacheLock) {
        val cap = decoded.directBuffer.capacity().toLong()
        if (cap > MAX_PREVIEW_CACHE_BYTES / 2) return@synchronized
        previewCache.remove(key)?.let { previewCacheBytes -= it.directBuffer.capacity().toLong() }
        previewCache[key] = decoded
        previewCacheBytes += cap
    }

    suspend fun decodeAudioFile(
        file: java.io.File,
        targetSampleRate: Int
    ): Result<DecodedAudio> = withContext(Dispatchers.Default) {
        if (!file.exists()) {
            return@withContext Result.failure(Exception("File not found: ${file.absolutePath}"))
        }
        val cacheKey = "${file.absolutePath}:${file.lastModified()}:${file.length()}:$targetSampleRate"
        getCachedPreview(cacheKey)?.let { cached ->
            return@withContext Result.success(cached)
        }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val res = decodeFromExtractor(extractor, file.name, targetSampleRate)
            res.onSuccess { putCachedPreview(cacheKey, it) }
            res
        } catch (e: Exception) {
            Log.e(TAG, "Audio decode error for file: ${file.name}", e)
            Result.failure(e)
        } finally {
            try {
                extractor.release()
            } catch (t: Throwable) {
                // Ignore
            }
        }
    }

    private fun decodeFromExtractor(
        extractor: MediaExtractor,
        fileName: String,
        targetSampleRate: Int
    ): Result<DecodedAudio> {
        var codec: MediaCodec? = null
        return try {
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = format
                    break
                }
            }

            if (audioTrackIndex < 0 || audioFormat == null) {
                return Result.failure(Exception("No valid audio track found in file"))
            }

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val pcmDataStream = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var isEos = false

            var outputSampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE, 48000)
            var channelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT, 2)
            var pcmEncoding = AudioFormat.ENCODING_PCM_16BIT

            while (!isEos) {
                // Feed input buffer
                val inIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                if (inIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inIndex)
                    if (inputBuffer != null) {
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        } else {
                            codec.queueInputBuffer(inIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                // Drain output buffer
                var outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                while (outIndex >= 0) {
                    val outBuffer = codec.getOutputBuffer(outIndex)
                    if (outBuffer != null && bufferInfo.size > 0) {
                        outBuffer.position(bufferInfo.offset)
                        outBuffer.limit(bufferInfo.offset + bufferInfo.size)
                        val chunk = ByteArray(bufferInfo.size)
                        outBuffer.get(chunk)
                        pcmDataStream.write(chunk)
                    }
                    codec.releaseOutputBuffer(outIndex, false)

                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        isEos = true
                        break
                    }
                    outIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                }

                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = codec.outputFormat
                    outputSampleRate = newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE, outputSampleRate)
                    channelCount = newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                    if (newFormat.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        pcmEncoding = newFormat.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                }
            }

            val rawBytes = pcmDataStream.toByteArray()
            if (rawBytes.isEmpty()) {
                return Result.failure(Exception("Decoded audio buffer is empty"))
            }

            // Convert PCM bytes to float stereo array [-1.0f .. +1.0f]
            val stereoFloats = convertToInterleavedStereoFloat(rawBytes, channelCount, pcmEncoding)

            // Resample to target engine sample rate if needed
            val targetFloats = if (outputSampleRate != targetSampleRate && outputSampleRate > 0) {
                resampleStereo(stereoFloats, outputSampleRate, targetSampleRate)
            } else {
                stereoFloats
            }

            val totalFrames = targetFloats.size / 2
            if (totalFrames <= 0) {
                return Result.failure(Exception("Invalid decoded frame count: $totalFrames"))
            }

            // Normalize peak to 0.95
            var maxPeak = 0.0f
            for (i in targetFloats.indices) {
                val a = abs(targetFloats[i])
                if (a > maxPeak) maxPeak = a
            }

            if (maxPeak > 0.001f) {
                val scale = 0.95f / maxPeak
                for (i in targetFloats.indices) {
                    targetFloats[i] *= scale
                }
            }

            // Extract high-detail waveform + 4-level LOD min/max mipmap pyramid off the UI thread
            val miniWaveform = generateWaveformPeaks(targetFloats, 256)
            val sampleId = java.util.UUID.randomUUID().toString()
            val pyramid = WaveformMipmapEngine.buildPyramidFromStereoPcm(sampleId, targetFloats)
            WaveformMipmapEngine.storeMipmap(pyramid)

            // Copy to direct ByteBuffer in native byte order for zero-copy C++ consumption
            val directBuffer = ByteBuffer.allocateDirect(totalFrames * 2 * 4).order(ByteOrder.nativeOrder())
            val floatBuffer = directBuffer.asFloatBuffer()
            floatBuffer.put(targetFloats)
            floatBuffer.flip()

            val durationSec = totalFrames.toFloat() / targetSampleRate.toFloat()

            Result.success(
                DecodedAudio(
                    name = fileName,
                    directBuffer = directBuffer,
                    frames = totalFrames,
                    sampleRate = targetSampleRate,
                    durationSec = durationSec,
                    waveform = miniWaveform,
                    sampleId = sampleId
                )
            )
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to decode audio file", e)
            Result.failure(e)
        } finally {
            try {
                codec?.stop()
                codec?.release()
            } catch (t: Throwable) {
                // Ignore cleanup error
            }
        }
    }

    private fun convertToInterleavedStereoFloat(
        rawBytes: ByteArray,
        channelCount: Int,
        encoding: Int
    ): FloatArray {
        val byteBuffer = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN)

        if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
            val floatCount = rawBytes.size / 4
            val inFloats = FloatArray(floatCount)
            byteBuffer.asFloatBuffer().get(inFloats)

            val inFrames = floatCount / channelCount
            val outStereo = FloatArray(inFrames * 2)

            for (f in 0 until inFrames) {
                val left = inFloats[f * channelCount]
                val right = if (channelCount >= 2) inFloats[f * channelCount + 1] else left
                outStereo[f * 2] = left
                outStereo[f * 2 + 1] = right
            }
            return outStereo
        } else {
            // Standard 16-bit PCM
            val sampleCount = rawBytes.size / 2
            val shorts = ShortArray(sampleCount)
            byteBuffer.asShortBuffer().get(shorts)

            val inFrames = sampleCount / channelCount
            val outStereo = FloatArray(inFrames * 2)

            for (f in 0 until inFrames) {
                val left = shorts[f * channelCount].toFloat() / 32768.0f
                val right = if (channelCount >= 2) {
                    shorts[f * channelCount + 1].toFloat() / 32768.0f
                } else {
                    left
                }
                outStereo[f * 2] = left
                outStereo[f * 2 + 1] = right
            }
            return outStereo
        }
    }

    private fun resampleStereo(
        inStereo: FloatArray,
        inRate: Int,
        outRate: Int
    ): FloatArray {
        val inFrames = inStereo.size / 2
        val ratio = inRate.toDouble() / outRate.toDouble()
        val outFrames = (inFrames / ratio).toInt()
        val outStereo = FloatArray(outFrames * 2)

        for (i in 0 until outFrames) {
            val srcPos = i * ratio
            val srcIdx = srcPos.toInt()
            val frac = (srcPos - srcIdx).toFloat()

            if (srcIdx < inFrames - 1) {
                val l0 = inStereo[srcIdx * 2]
                val l1 = inStereo[(srcIdx + 1) * 2]
                val r0 = inStereo[srcIdx * 2 + 1]
                val r1 = inStereo[(srcIdx + 1) * 2 + 1]

                outStereo[i * 2] = l0 + (l1 - l0) * frac
                outStereo[i * 2 + 1] = r0 + (r1 - r0) * frac
            } else if (srcIdx < inFrames) {
                outStereo[i * 2] = inStereo[srcIdx * 2]
                outStereo[i * 2 + 1] = inStereo[srcIdx * 2 + 1]
            }
        }
        return outStereo
    }

    private fun generateWaveformPeaks(stereoFloats: FloatArray, points: Int): FloatArray {
        val peaks = FloatArray(points)
        val frames = stereoFloats.size / 2
        if (frames <= 0) return peaks

        val framesPerPoint = frames.toFloat() / points.toFloat()
        for (p in 0 until points) {
            val startFrame = (p * framesPerPoint).toInt().coerceIn(0, frames - 1)
            val endFrame = (((p + 1) * framesPerPoint).toInt()).coerceIn(startFrame + 1, frames)
            var maxVal = 0.0f
            for (f in startFrame until endFrame) {
                val l = abs(stereoFloats[f * 2])
                val r = abs(stereoFloats[f * 2 + 1])
                val s = max(l, r)
                if (s > maxVal) maxVal = s
            }
            peaks[p] = maxVal.coerceIn(0.005f, 1.0f)
        }
        return peaks
    }

    private fun getFileName(context: Context, uri: Uri): String? {
        var result: String? = null
        if (uri.scheme == "content") {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex != -1) {
                            result = cursor.getString(nameIndex)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Could not query display name", t)
            }
        }
        if (result == null) {
            result = uri.path
            val cut = result?.lastIndexOf('/') ?: -1
            if (cut != -1 && result != null) {
                result = result?.substring(cut + 1)
            }
        }
        return result
    }
}
