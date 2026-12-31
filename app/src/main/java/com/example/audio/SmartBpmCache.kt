package com.example.audio

import android.content.Context
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Thread-safe LRU + SharedPreferences cache for Smart BPM analysis results,
 * keyed by a fast deterministic SHA-256 asset fingerprint so repeated vocal/acapella
 * imports never stall or re-run onset/autocorrelation DSP.
 */
object SmartBpmCache {
    private const val PREFS_NAME = "smart_bpm_cache_v1"
    private const val PREFS_KEY = "entries_json"
    private const val MAX_ENTRIES = 64

    private val lock = Any()
    private val memoryCache = object : LinkedHashMap<String, BpmAnalysisResult>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BpmAnalysisResult>?): Boolean {
            return size > MAX_ENTRIES
        }
    }
    @Volatile
    private var loadedFromDisk = false

    /**
     * Computes a deterministic SHA-256 key using metadata + up to 512 evenly strided
     * sample bytes from the audio buffer (runs in microseconds, zero full-buffer copy).
     */
    fun computeKeyFromBuffer(
        stereoFloatBuffer: ByteBuffer,
        frames: Int,
        sampleRate: Int,
        hintIsVocal: Boolean
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        val header = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(frames)
        header.putInt(sampleRate)
        header.putInt(stereoFloatBuffer.remaining())
        header.put(if (hintIsVocal) 1.toByte() else 0.toByte())
        md.update(header.array())

        val ro = stereoFloatBuffer.asReadOnlyBuffer()
        val startPos = ro.position()
        val limit = ro.limit()
        val byteLen = (limit - startPos).coerceAtLeast(0)
        if (byteLen > 0) {
            val sampleCount = minOf(512, byteLen)
            val stride = (byteLen / sampleCount).coerceAtLeast(1)
            val chunk = ByteArray(sampleCount)
            var outIdx = 0
            var pos = startPos
            while (outIdx < sampleCount && pos < limit) {
                chunk[outIdx++] = ro.get(pos)
                pos += stride
            }
            md.update(chunk, 0, outIdx)
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(32)
    }

    /**
     * Computes a deterministic SHA-256 key for mono float samples (used by tests & utilities).
     */
    fun computeKeyFromMono(mono: FloatArray, sampleRate: Int, hintIsVocal: Boolean): String {
        val md = MessageDigest.getInstance("SHA-256")
        val header = ByteBuffer.allocate(9).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(mono.size)
        header.putInt(sampleRate)
        header.put(if (hintIsVocal) 1.toByte() else 0.toByte())
        md.update(header.array())

        if (mono.isNotEmpty()) {
            val count = minOf(256, mono.size)
            val stride = (mono.size / count).coerceAtLeast(1)
            val sampleBuf = ByteBuffer.allocate(count * 4).order(ByteOrder.LITTLE_ENDIAN)
            var idx = 0
            var i = 0
            while (idx < count && i < mono.size) {
                sampleBuf.putFloat(mono[i])
                idx++
                i += stride
            }
            md.update(sampleBuf.array(), 0, idx * 4)
        }
        return md.digest().joinToString("") { "%02x".format(it) }.take(32)
    }

    private fun ensureLoadedLocked(context: Context?) {
        if (loadedFromDisk || context == null) return
        loadedFromDisk = true
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(PREFS_KEY, null) ?: return
            val root = JSONObject(raw)
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val obj = root.optJSONObject(k) ?: continue
                val bpm = obj.optDouble("bpm", 120.0).toFloat()
                val conf = obj.optDouble("conf", 0.0).toFloat()
                val vocal = obj.optBoolean("vocal", false)
                val half = obj.optDouble("half", bpm.toDouble()).toFloat()
                val dbl = obj.optDouble("dbl", bpm.toDouble()).toFloat()
                val label = obj.optString("mode", if (vocal) "VOCAL / ACAPELLA" else "BEAT / MIX")
                val phase = obj.optDouble("phase", 0.0).toFloat()
                val stab = obj.optDouble("stab", 0.0).toFloat()
                memoryCache[k] = BpmAnalysisResult(
                    bpm = bpm,
                    confidence = conf,
                    isVocalLike = vocal,
                    halfTimeBpm = half,
                    doubleTimeBpm = dbl,
                    modeLabel = label,
                    phaseOffsetSec = phase,
                    stability = stab
                )
            }
        }
    }

    private fun persistLocked(context: Context?) {
        if (context == null) return
        runCatching {
            val root = JSONObject()
            for ((k, v) in memoryCache) {
                val obj = JSONObject()
                    .put("bpm", v.bpm.toDouble())
                    .put("conf", v.confidence.toDouble())
                    .put("vocal", v.isVocalLike)
                    .put("half", v.halfTimeBpm.toDouble())
                    .put("dbl", v.doubleTimeBpm.toDouble())
                    .put("mode", v.modeLabel)
                    .put("phase", v.phaseOffsetSec.toDouble())
                    .put("stab", v.stability.toDouble())
                root.put(k, obj)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(PREFS_KEY, root.toString())
                .apply()
        }
    }

    fun get(key: String, context: Context? = null): BpmAnalysisResult? = synchronized(lock) {
        ensureLoadedLocked(context)
        memoryCache[key]
    }

    fun put(key: String, result: BpmAnalysisResult, context: Context? = null) {
        if (result.confidence <= 0f) return
        synchronized(lock) {
            ensureLoadedLocked(context)
            memoryCache[key] = result
            persistLocked(context)
        }
    }

    fun clear(context: Context? = null) {
        synchronized(lock) {
            memoryCache.clear()
            loadedFromDisk = false
            context?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                ?.edit()
                ?.clear()
                ?.apply()
        }
    }

    fun size(): Int = synchronized(lock) { memoryCache.size }
}
