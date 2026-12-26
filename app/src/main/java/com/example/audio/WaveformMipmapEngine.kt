package com.example.audio

import androidx.compose.ui.graphics.Path
import com.example.project.TimelineTrackConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Multi-resolution min/max peak pyramid (FL Studio style LOD mipmap).
 * Generated asynchronously on a background thread; never reads raw PCM during UI draw.
 */
data class WaveformMipmapLevel(
    val samplesPerBlock: Int,
    val minPeaks: FloatArray,
    val maxPeaks: FloatArray
) {
    val blockCount: Int get() = minPeaks.size
}

class WaveformMipmap(
    val sampleId: String,
    val totalFrames: Int,
    val levels: List<WaveformMipmapLevel>
) {
    /**
     * Picks the finest LOD level that prevents aliasing without over-drawing.
     * At maximum horizontal zoom (low framesPerPixel), returns the finest level (64 samples/block).
     */
    fun selectLevel(framesPerPixel: Float): WaveformMipmapLevel {
        if (levels.isEmpty()) return WaveformMipmapLevel(64, FloatArray(0), FloatArray(0))
        // Pick the coarsest level whose samplesPerBlock <= framesPerPixel * 1.15f, else finest
        val target = (framesPerPixel * 1.15f).coerceAtLeast(1f)
        var best = levels.first()
        for (lvl in levels) {
            if (lvl.samplesPerBlock <= target) {
                best = lvl
            } else {
                break
            }
        }
        return best
    }
}

data class WaveformTileKey(
    val sampleId: String,
    val lodSamplesPerBlock: Int,
    val blockIndex: Int,
    val paramsHash: Int
)

data class WaveformTileEntry(
    val widthPx: Float,
    val heightPx: Float,
    val strokePath: Path,
    val fillPath: Path
)

/**
 * Central asynchronous mipmap store + bounded LRU tile cache with selective per-sample invalidation.
 */
object WaveformMipmapEngine {
    val LOD_BLOCK_SIZES = intArrayOf(64, 256, 1024, 4096)
    const val TILE_WIDTH_PX = 256
    private const val MAX_CACHED_TILES = 160
    private const val MAX_MIPMAPS = 64

    private val mipmaps = LinkedHashMap<String, WaveformMipmap>(MAX_MIPMAPS, 0.75f, true)
    private val tileCache = object : LinkedHashMap<WaveformTileKey, WaveformTileEntry>(MAX_CACHED_TILES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<WaveformTileKey, WaveformTileEntry>?): Boolean {
            return size > MAX_CACHED_TILES
        }
    }

    /**
     * Build a 4-level min/max mipmap pyramid from interleaved stereo PCM floats.
     * Must be called off the main/audio threads (runs on Dispatchers.Default via [buildAndStoreAsync]).
     */
    fun buildPyramidFromStereoPcm(sampleId: String, stereoFloats: FloatArray): WaveformMipmap {
        val totalFrames = stereoFloats.size / 2
        if (totalFrames <= 0) {
            return WaveformMipmap(sampleId, 0, emptyList())
        }
        val levels = ArrayList<WaveformMipmapLevel>(LOD_BLOCK_SIZES.size)

        // Level 0: scan stereo PCM in 64-frame blocks computing signed true min/max
        val baseBlock = LOD_BLOCK_SIZES[0]
        val baseCount = ((totalFrames + baseBlock - 1) / baseBlock).coerceAtLeast(1)
        val baseMin = FloatArray(baseCount)
        val baseMax = FloatArray(baseCount)
        for (b in 0 until baseCount) {
            val start = b * baseBlock
            val end = min(start + baseBlock, totalFrames)
            var lo = 0f
            var hi = 0f
            for (f in start until end) {
                val l = stereoFloats[f * 2]
                val r = stereoFloats[f * 2 + 1]
                val s = if (abs(l) >= abs(r)) l else r
                if (s < lo) lo = s
                if (s > hi) hi = s
            }
            baseMin[b] = lo.coerceIn(-1f, 0f)
            baseMax[b] = hi.coerceIn(0f, 1f)
        }
        levels.add(WaveformMipmapLevel(baseBlock, baseMin, baseMax))

        // Higher levels: downsample hierarchically from previous level (O(N/64) total cost!)
        var prevMin = baseMin
        var prevMax = baseMax
        var prevBlock = baseBlock
        for (li in 1 until LOD_BLOCK_SIZES.size) {
            val block = LOD_BLOCK_SIZES[li]
            val ratio = (block / prevBlock).coerceAtLeast(2)
            val count = ((prevMin.size + ratio - 1) / ratio).coerceAtLeast(1)
            val mins = FloatArray(count)
            val maxs = FloatArray(count)
            for (b in 0 until count) {
                val s = b * ratio
                val e = min(s + ratio, prevMin.size)
                var lo = 0f
                var hi = 0f
                for (i in s until e) {
                    if (prevMin[i] < lo) lo = prevMin[i]
                    if (prevMax[i] > hi) hi = prevMax[i]
                }
                mins[b] = lo
                maxs[b] = hi
            }
            levels.add(WaveformMipmapLevel(block, mins, maxs))
            prevMin = mins
            prevMax = maxs
            prevBlock = block
        }
        return WaveformMipmap(sampleId, totalFrames, levels)
    }

    /**
     * Synthesizes a symmetric LOD pyramid from legacy 256-pt peak lists saved in older projects.
     */
    fun buildPyramidFromLegacyPeaks(sampleId: String, peaks: List<Float>, approxFrames: Int): WaveformMipmap {
        if (peaks.isEmpty()) return WaveformMipmap(sampleId, 0, emptyList())
        val n = peaks.size
        val baseMin = FloatArray(n) { i -> -peaks[i].coerceIn(0f, 1f) }
        val baseMax = FloatArray(n) { i -> peaks[i].coerceIn(0f, 1f) }
        val levels = ArrayList<WaveformMipmapLevel>(LOD_BLOCK_SIZES.size)
        levels.add(WaveformMipmapLevel(64, baseMin, baseMax))
        var prevMin = baseMin
        var prevMax = baseMax
        for (li in 1 until LOD_BLOCK_SIZES.size) {
            val ratio = 4
            val count = ((prevMin.size + ratio - 1) / ratio).coerceAtLeast(1)
            val mins = FloatArray(count)
            val maxs = FloatArray(count)
            for (b in 0 until count) {
                val s = b * ratio
                val e = min(s + ratio, prevMin.size)
                var lo = 0f
                var hi = 0f
                for (i in s until e) {
                    if (prevMin[i] < lo) lo = prevMin[i]
                    if (prevMax[i] > hi) hi = prevMax[i]
                }
                mins[b] = lo
                maxs[b] = hi
            }
            levels.add(WaveformMipmapLevel(LOD_BLOCK_SIZES[li], mins, maxs))
            prevMin = mins
            prevMax = maxs
        }
        return WaveformMipmap(sampleId, approxFrames.coerceAtLeast(n * 64), levels)
    }

    @Synchronized
    fun storeMipmap(mipmap: WaveformMipmap) {
        if (mipmap.sampleId.isBlank()) return
        if (mipmaps.size >= MAX_MIPMAPS && !mipmaps.containsKey(mipmap.sampleId)) {
            val firstKey = mipmaps.keys.firstOrNull()
            if (firstKey != null) {
                mipmaps.remove(firstKey)
                evictTilesLocked(firstKey)
            }
        }
        mipmaps[mipmap.sampleId] = mipmap
        evictTilesLocked(mipmap.sampleId)
    }

    suspend fun buildAndStoreAsync(sampleId: String, stereoFloats: FloatArray): WaveformMipmap =
        withContext(Dispatchers.Default) {
            val m = buildPyramidFromStereoPcm(sampleId, stereoFloats)
            storeMipmap(m)
            m
        }

    @Synchronized
    fun getMipmap(sampleId: String): WaveformMipmap? = mipmaps[sampleId]

    @Synchronized
    fun getOrCreateFromLegacy(sampleId: String, peaks: List<Float>, durationSec: Float): WaveformMipmap? {
        mipmaps[sampleId]?.let { return it }
        if (peaks.isEmpty()) return null
        val approxFrames = (durationSec.coerceAtLeast(0.25f) * 48000f).toInt()
        val built = buildPyramidFromLegacyPeaks(sampleId, peaks, approxFrames)
        mipmaps[sampleId] = built
        return built
    }

    /**
     * Clones a mipmap under a brand-new sampleId (used by "Make Unique").
     */
    @Synchronized
    fun cloneMipmapForUnique(srcSampleId: String, dstSampleId: String): WaveformMipmap? {
        val src = mipmaps[srcSampleId] ?: return null
        val copyLevels = src.levels.map {
            WaveformMipmapLevel(it.samplesPerBlock, it.minPeaks.copyOf(), it.maxPeaks.copyOf())
        }
        val cloned = WaveformMipmap(dstSampleId, src.totalFrames, copyLevels)
        mipmaps[dstSampleId] = cloned
        return cloned
    }

    /**
     * Hash ONLY visually-altering clip parameters so moving/panning/muting reuses 100% of cached tiles.
     */
    fun computeVisualParamsHash(track: TimelineTrackConfig, tileHeightQuantized: Int): Int {
        var h = 17
        h = 31 * h + if (track.reverse) 1 else 0
        h = 31 * h + if (track.normalize) 1 else 0
        h = 31 * h + if (track.reversePolarity) 1 else 0
        h = 31 * h + if (track.fadeStereo) 1 else 0
        h = 31 * h + (track.trimStartNorm * 1000f).toInt()
        h = 31 * h + (track.trimEndNorm * 1000f).toInt()
        h = 31 * h + (track.inFadeNorm * 100f).toInt()
        h = 31 * h + (track.outFadeNorm * 100f).toInt()
        h = 31 * h + tileHeightQuantized
        return h
    }

    /**
     * Selectively invalidates only tiles belonging to [sampleId].
     */
    @Synchronized
    fun invalidateSample(sampleId: String) {
        evictTilesLocked(sampleId)
    }

    private fun evictTilesLocked(sampleId: String) {
        val it = tileCache.entries.iterator()
        while (it.hasNext()) {
            if (it.next().key.sampleId == sampleId) it.remove()
        }
    }

    /**
     * Synchronously stores precomputed flat absolute peak buckets `[64, 256, 1024]` into the mipmap
     * cache and evicts stale tiles so waveforms redraw instantaneously after consolidate/bounce.
     */
    @Synchronized
    fun storeMipmapFromFlatBuckets(
        sampleId: String,
        totalFrames: Int,
        peaks64: FloatArray,
        peaks256: FloatArray,
        peaks1024: FloatArray
    ): WaveformMipmap {
        evictTilesLocked(sampleId)
        fun symmetricLevel(blockSize: Int, flat: FloatArray): WaveformMipmapLevel {
            val mins = FloatArray(flat.size) { i -> -flat[i].coerceIn(0f, 1f) }
            val maxs = FloatArray(flat.size) { i -> flat[i].coerceIn(0f, 1f) }
            return WaveformMipmapLevel(blockSize, mins, maxs)
        }
        val levels = listOf(
            symmetricLevel(1024, peaks64),
            symmetricLevel(256, peaks256),
            symmetricLevel(64, peaks1024)
        ).sortedBy { it.samplesPerBlock }
        val mip = WaveformMipmap(sampleId, totalFrames.coerceAtLeast(1), levels)
        mipmaps[sampleId] = mip
        return mip
    }

    @Synchronized
    fun getCachedTileCount(): Int = tileCache.size

    @Synchronized
    fun clearAll() {
        mipmaps.clear()
        tileCache.clear()
    }

    /**
     * Fetches or builds a single cached horizontal waveform tile [WaveformTileEntry].
     * Paths are built in tile-local coordinates [0..tileW] x [0..heightPx] so scrolling/moving never rebuilds paths.
     */
    @Synchronized
    fun getOrBuildTile(
        sampleId: String,
        mipmap: WaveformMipmap,
        level: WaveformMipmapLevel,
        tileIndex: Int,
        tileCount: Int,
        tileWidthPx: Float,
        tileHeightPx: Float,
        track: TimelineTrackConfig
    ): WaveformTileEntry {
        val hQuant = (tileHeightPx / 4f).toInt()
        val paramsHash = computeVisualParamsHash(track, hQuant) * 31 + tileCount
        val key = WaveformTileKey(sampleId, level.samplesPerBlock, tileIndex, paramsHash)
        tileCache[key]?.let { existing ->
            if (abs(existing.widthPx - tileWidthPx) < 1f && abs(existing.heightPx - tileHeightPx) < 1f) {
                return existing
            }
        }

        val strokePath = Path()
        val fillPath = Path()
        val midY = tileHeightPx * 0.5f
        val maxAmp = tileHeightPx * 0.44f

        val count = level.blockCount
        if (count > 0 && tileWidthPx > 0.5f && tileHeightPx > 1f) {
            val tStart = track.trimStartNorm.coerceIn(0f, 0.99f)
            val tEnd = track.trimEndNorm.coerceIn(tStart + 0.01f, 1f)
            val spanNorm = tEnd - tStart
            val tileStartNorm = tileIndex.toFloat() / tileCount.coerceAtLeast(1)
            val tileEndNorm = (tileIndex + 1).toFloat() / tileCount.coerceAtLeast(1)

            // Normalize scale computed over the active slice when Normalize toggle is on
            var normGain = 1f
            if (track.normalize) {
                var peak = 0.01f
                val sIdx = (tStart * count).toInt().coerceIn(0, count - 1)
                val eIdx = (tEnd * count).toInt().coerceIn(sIdx + 1, count)
                for (i in sIdx until eIdx) {
                    val m = max(abs(level.minPeaks[i]), abs(level.maxPeaks[i]))
                    if (m > peak) peak = m
                }
                normGain = (0.96f / peak).coerceIn(0.5f, 4f)
            }

            val cols = tileWidthPx.toInt().coerceIn(16, 256)
            val stepX = tileWidthPx / cols.toFloat()
            val polarity = if (track.reversePolarity) -1f else 1f
            val inFade = track.inFadeNorm.coerceIn(0f, 0.45f)
            val outFade = track.outFadeNorm.coerceIn(0f, 0.45f)
            val stereoFadeEdge = if (track.fadeStereo) 0.08f else 0f

            // Upper contour for smooth filled silhouette + vertical min/max lines for crisp transients
            var first = true
            for (c in 0..cols) {
                val uLocal = c.toFloat() / cols.toFloat()
                val clipNorm = tileStartNorm + uLocal * (tileEndNorm - tileStartNorm)
                val sampleNormRaw = tStart + clipNorm * spanNorm
                val sampleNorm = if (track.reverse) (tEnd - (sampleNormRaw - tStart)) else sampleNormRaw

                val idxF = sampleNorm.coerceIn(0f, 1f) * (count - 1).coerceAtLeast(0)
                val i0 = floor(idxF).toInt().coerceIn(0, count - 1)
                val i1 = ceil(idxF).toInt().coerceIn(0, count - 1)
                val frac = idxF - i0

                // Next column span ensures we don't drop sharp drum transients at low zoom
                val nextClipNorm = tileStartNorm + ((c + 1).toFloat() / cols.toFloat()) * (tileEndNorm - tileStartNorm)
                val nextRaw = tStart + nextClipNorm * spanNorm
                val nextNorm = if (track.reverse) (tEnd - (nextRaw - tStart)) else nextRaw
                val iNext = (nextNorm.coerceIn(0f, 1f) * (count - 1)).toInt().coerceIn(0, count - 1)
                val loIdx = min(i0, iNext)
                val hiIdx = max(i1, iNext)

                var lo = 0f
                var hi = 0f
                if (hiIdx - loIdx <= 1) {
                    // Sub-block linear interpolation for razor-sharp max zoom
                    lo = level.minPeaks[i0] + (level.minPeaks[i1] - level.minPeaks[i0]) * frac
                    hi = level.maxPeaks[i0] + (level.maxPeaks[i1] - level.maxPeaks[i0]) * frac
                } else {
                    for (k in loIdx..hiIdx) {
                        if (level.minPeaks[k] < lo) lo = level.minPeaks[k]
                        if (level.maxPeaks[k] > hi) hi = level.maxPeaks[k]
                    }
                }

                // Envelope gain (Fade In / Fade Out / Fade Stereo)
                var env = normGain
                if (inFade > 0.005f && clipNorm < inFade) env *= (clipNorm / inFade)
                if (outFade > 0.005f && clipNorm > 1f - outFade) env *= ((1f - clipNorm) / outFade)
                if (stereoFadeEdge > 0f) {
                    if (clipNorm < stereoFadeEdge) env *= (clipNorm / stereoFadeEdge)
                    if (clipNorm > 1f - stereoFadeEdge) env *= ((1f - clipNorm) / stereoFadeEdge)
                }

                val vLo = (lo * polarity * env).coerceIn(-1f, 1f)
                val vHi = (hi * polarity * env).coerceIn(-1f, 1f)
                val yTop = midY - max(vHi, vLo) * maxAmp
                val yBot = midY - min(vHi, vLo) * maxAmp
                val x = c * stepX

                if (c < cols) {
                    strokePath.moveTo(x + stepX * 0.5f, yTop)
                    strokePath.lineTo(x + stepX * 0.5f, yBot)
                }
                if (first) {
                    fillPath.moveTo(x, yTop)
                    first = false
                } else {
                    fillPath.lineTo(x, yTop)
                }
            }

            // Close bottom contour right-to-left for silhouette fill
            for (c in cols downTo 0) {
                val uLocal = c.toFloat() / cols.toFloat()
                val clipNorm = tileStartNorm + uLocal * (tileEndNorm - tileStartNorm)
                val sampleNormRaw = tStart + clipNorm * spanNorm
                val sampleNorm = if (track.reverse) (tEnd - (sampleNormRaw - tStart)) else sampleNormRaw
                val idx = (sampleNorm.coerceIn(0f, 1f) * (count - 1)).toInt().coerceIn(0, count - 1)
                val valLow = if (track.reversePolarity) -level.maxPeaks[idx] else level.minPeaks[idx]
                var env = normGain
                if (inFade > 0.005f && clipNorm < inFade) env *= (clipNorm / inFade)
                if (outFade > 0.005f && clipNorm > 1f - outFade) env *= ((1f - clipNorm) / outFade)
                if (stereoFadeEdge > 0f) {
                    if (clipNorm < stereoFadeEdge) env *= (clipNorm / stereoFadeEdge)
                    if (clipNorm > 1f - stereoFadeEdge) env *= ((1f - clipNorm) / stereoFadeEdge)
                }
                val yBot = midY - (valLow * env).coerceIn(-1f, 1f) * maxAmp
                fillPath.lineTo(c * stepX, yBot)
            }
            fillPath.close()
        }

        val entry = WaveformTileEntry(tileWidthPx, tileHeightPx, strokePath, fillPath)
        tileCache[key] = entry
        return entry
    }
}
