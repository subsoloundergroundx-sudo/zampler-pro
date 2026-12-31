package com.example.browser

import android.content.Context
import android.util.LruCache
import com.example.audio.AudioDecoder
import com.example.audio.SmartBpmAnalyzer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Persistent favorite samples store organized by category (e.g. "AUDIO", "MIDI", "KITS", "SYNTH").
 */
class BrowserFavoritesStore(context: Context) {
    private val prefs = context.getSharedPreferences("padforge_browser_favs", Context.MODE_PRIVATE)

    fun loadAll(): Map<String, Set<String>> {
        val out = mutableMapOf<String, Set<String>>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("cat_") && v is Set<*>) {
                val cat = k.removePrefix("cat_")
                out[cat] = v.filterIsInstance<String>().toSet()
            }
        }
        return out
    }

    fun isFavorite(category: String, key: String): Boolean {
        return prefs.getStringSet("cat_$category", emptySet())?.contains(key) == true
    }

    fun toggleFavorite(category: String, key: String): Set<String> {
        val prefKey = "cat_$category"
        val cur = prefs.getStringSet(prefKey, emptySet())?.toMutableSet() ?: mutableSetOf()
        if (!cur.add(key)) cur.remove(key)
        prefs.edit().putStringSet(prefKey, cur).apply()
        return cur
    }

    fun allFavoriteKeys(): Set<String> {
        val out = mutableSetOf<String>()
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("cat_") && v is Set<*>) {
                v.filterIsInstance<String>().forEach { out.add(it) }
            }
        }
        return out
    }
}

data class SampleBadgeInfo(
    val isOneShot: Boolean,
    val keyLabel: String?,
    val bpmLabel: String?,
    val durationSec: Float
) {
    fun compactLabel(): String = when {
        isOneShot -> keyLabel ?: ""
        bpmLabel != null && keyLabel != null -> "$bpmLabel • $keyLabel"
        bpmLabel != null -> bpmLabel
        else -> keyLabel ?: ""
    }
}

object SampleInfoAnalyzer {
    private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
    private val cache = LruCache<String, SampleBadgeInfo>(160)

    fun entryKey(entry: BrowserEntry): String =
        entry.localFile?.absolutePath ?: entry.uri?.toString() ?: entry.name

    fun getCached(key: String): SampleBadgeInfo? = cache.get(key)

    /**
     * Pure JVM-testable fundamental pitch/key detector using short-window DFT peak around musical notes.
     */
    fun detectMusicalKeyLabel(monoSamples: FloatArray, sampleRate: Int): String? {
        if (monoSamples.size < 512 || sampleRate <= 0) return null
        val n = minOf(monoSamples.size, 4096)
        // Find max-energy window start to skip leading silence
        var bestStart = 0
        var bestEnergy = 0f
        var pos = 0
        while (pos + n <= monoSamples.size) {
            var e = 0f
            var i = pos
            val end = pos + n
            while (i < end) {
                val s = monoSamples[i]
                e += s * s
                i += 4
            }
            if (e > bestEnergy) {
                bestEnergy = e
                bestStart = pos
            }
            pos += n / 2
        }
        if (bestEnergy < 1e-4f) return null

        val pitchClassEnergy = FloatArray(12)
        // Probe musical MIDI pitches C2 (36) .. B5 (83) using Goertzel-style correlation
        for (midi in 36..83) {
            val freq = 440.0 * Math.pow(2.0, (midi - 69) / 12.0)
            if (freq >= sampleRate * 0.45) continue
            val omega = 2.0 * PI * freq / sampleRate
            var re = 0.0
            var im = 0.0
            for (i in 0 until n step 2) {
                val w = 0.5 - 0.5 * cos(2.0 * PI * i / n)
                val s = monoSamples[bestStart + i] * w
                val ang = omega * i
                re += s * cos(ang)
                im += s * sin(ang)
            }
            val mag = sqrt(re * re + im * im).toFloat()
            pitchClassEnergy[midi % 12] += mag
        }
        var bestPc = 0
        var bestMag = 0f
        var sumMag = 0f
        for (pc in 0 until 12) {
            sumMag += pitchClassEnergy[pc]
            if (pitchClassEnergy[pc] > bestMag) {
                bestMag = pitchClassEnergy[pc]
                bestPc = pc
            }
        }
        if (sumMag <= 0f || bestMag / sumMag < 0.14f) return null
        val minorIdx = (bestPc + 3) % 12
        val fifthIdx = (bestPc + 7) % 12
        val thirdIdx = (bestPc + 4) % 12
        val isMinor = pitchClassEnergy[minorIdx] > bestMag * 0.25f &&
            pitchClassEnergy[minorIdx] > pitchClassEnergy[thirdIdx] * 1.15f &&
            pitchClassEnergy[fifthIdx] > bestMag * 0.15f
        return NOTE_NAMES[bestPc] + if (isMinor) "m" else ""
    }

    /**
     * Classifies short one-shots (< 1.6s) by Key only, and longer loops (>= 1.6s) by BPM (plus Key).
     */
    suspend fun analyzeEntry(context: Context, entry: BrowserEntry): SampleBadgeInfo? {
        if (entry.fileType != BrowserFileType.AUDIO) return null
        val key = entryKey(entry)
        cache.get(key)?.let { return it }

        // First try fast filename hint for instant zero-I/O badges
        val filenameHint = parseFilenameBadge(entry.name)

        val decoded = runCatching {
            when {
                entry.localFile != null && entry.localFile.exists() ->
                    AudioDecoder.decodeAudioFile(entry.localFile, 48000).getOrNull()
                entry.uri != null ->
                    AudioDecoder.decodeAudioUri(context, entry.uri, 48000).getOrNull()
                else -> null
            }
        }.getOrNull() ?: return filenameHint?.also { cache.put(key, it) }

        val frames = decoded.frames.coerceAtLeast(1)
        val sr = decoded.sampleRate.coerceAtLeast(8000)
        val durationSec = frames.toFloat() / sr.toFloat()
        val isOneShot = durationSec < 1.6f

        val buf = decoded.directBuffer
        val maxAnalyzeFrames = minOf(frames, sr * 8)
        val mono = FloatArray(maxAnalyzeFrames)
        for (i in 0 until maxAnalyzeFrames) {
            val l = buf.get(i * 2)
            val r = buf.get(i * 2 + 1)
            mono[i] = 0.5f * (l + r)
        }

        val detectedKey = detectMusicalKeyLabel(mono, sr) ?: filenameHint?.keyLabel
        val bpmLabel = if (!isOneShot) {
            val bpmRes = runCatching { SmartBpmAnalyzer.analyzeMonoSamples(mono, sr) }.getOrNull()
            if (bpmRes != null && bpmRes.bpm in 55f..210f && bpmRes.confidence > 0.15f) {
                "${bpmRes.bpm.roundToInt()} BPM"
            } else {
                filenameHint?.bpmLabel
            }
        } else null

        val info = SampleBadgeInfo(
            isOneShot = isOneShot,
            keyLabel = detectedKey,
            bpmLabel = bpmLabel,
            durationSec = durationSec
        )
        cache.put(key, info)
        return info
    }

    fun parseFilenameBadge(name: String): SampleBadgeInfo? {
        val bpmRegex = Regex("""(?:^|[^0-9])([5-9]\d|1\d\d|200)\s*(?i:bpm)(?:$|[^A-Za-z])""")
        val bpmMatch = bpmRegex.find(name)?.groupValues?.getOrNull(1)
        val keyRegex = Regex("""(?:^|[_\-\s])([A-G][#b]?m?)(?:[_\-\s.]|$)""")
        val keyMatch = keyRegex.find(name)?.groupValues?.getOrNull(1)
        if (bpmMatch == null && keyMatch == null) return null
        return SampleBadgeInfo(
            isOneShot = bpmMatch == null,
            keyLabel = keyMatch,
            bpmLabel = bpmMatch?.let { "$it BPM" },
            durationSec = 0f
        )
    }

    fun midiFromFreq(freqHz: Float): Int =
        (69.0 + 12.0 * log2((freqHz.coerceAtLeast(20f) / 440f).toDouble())).roundToInt()
}
