package com.example.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

data class BpmAnalysisResult(
    val bpm: Float,
    val confidence: Float,
    val isVocalLike: Boolean = false,
    val halfTimeBpm: Float = bpm,
    val doubleTimeBpm: Float = bpm,
    val modeLabel: String = if (isVocalLike) "VOCAL / ACAPELLA" else "BEAT / MIX",
    /** Estimated first-downbeat anchor in seconds (Serato/FL grid sync cue). */
    val phaseOffsetSec: Float = 0f,
    /** 0..1 tempo stability score derived from beat-grid comb consistency across the track. */
    val stability: Float = 0f,
    val suggestedBarBeats: Int = 4
)

/**
 * Smart DSP Tempo Detector with dedicated Vocal / Acapella analysis mode.
 *
 * - For drums & full mixes: dual broad + high-transient onset flux with multi-harmonic comb scoring.
 * - For acapellas / solo vocals: detects vocal-band dominance (250–3400 Hz), phrase silence gaps,
 *   and softer transient crest factor, then runs a syllable/vowel onset envelope with adaptive
 *   local-baseline subtraction, silence-gap gating, and 1/2/4-beat harmonic comb alignment so
 *   vocals lock cleanly onto the true musical tempo instead of syllable rates or breath pauses.
 */
object SmartBpmAnalyzer {

    suspend fun analyze(
        stereoFloatBuffer: ByteBuffer,
        frames: Int,
        sampleRate: Int,
        hintIsVocal: Boolean = false,
        context: android.content.Context? = null,
        assetKey: String? = null
    ): BpmAnalysisResult = withContext(Dispatchers.Default) {
        if (frames <= 0 || sampleRate <= 0) {
            return@withContext BpmAnalysisResult(120.0f, 0.0f)
        }
        val safeRate = sampleRate.coerceIn(8000, 192000)
        val cacheKey = assetKey ?: runCatching {
            SmartBpmCache.computeKeyFromBuffer(stereoFloatBuffer, frames, safeRate, hintIsVocal)
        }.getOrNull()
        if (cacheKey != null) {
            SmartBpmCache.get(cacheKey, context)?.let { return@withContext it }
        }

        // Bias background BPM analysis to efficiency ("little") cores so live pad DSP is never stalled.
        com.example.NativeEngine.pinCurrentThreadToEfficiencyCores()

        val maxFrames = min(frames, safeRate * 60)
        val ro = stereoFloatBuffer.asReadOnlyBuffer().order(ByteOrder.nativeOrder())
        val fb = ro.asFloatBuffer()
        val availableFrames = min(maxFrames, fb.remaining() / 2)
        if (availableFrames < safeRate / 2) {
            return@withContext BpmAnalysisResult(120.0f, 0.0f)
        }

        val mono = FloatArray(availableFrames)
        for (i in 0 until availableFrames) {
            val l = fb.get()
            val r = fb.get()
            mono[i] = 0.5f * (l + r)
        }
        val result = analyzeMonoSamples(mono, safeRate, hintIsVocal = hintIsVocal)
        if (cacheKey != null && result.confidence > 0f) {
            SmartBpmCache.put(cacheKey, result, context)
        }
        result
    }

    /**
     * Quick filename heuristic to hint vocal / acapella analysis when the file is clearly labeled.
     */
    fun isVocalFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.contains("acap") ||
            lower.contains("vocal") ||
            lower.contains("vox") ||
            lower.contains("voz") ||
            lower.contains("capela") ||
            lower.contains("sing") ||
            lower.contains("rap") ||
            lower.contains("stem_vox")
    }

    fun analyzeMonoSamples(
        mono: FloatArray,
        sampleRate: Int,
        hintIsVocal: Boolean = false
    ): BpmAnalysisResult {
        if (mono.size < sampleRate / 2 || sampleRate <= 0) {
            return BpmAnalysisResult(120.0f, 0.0f, isVocalLike = hintIsVocal)
        }

        // Hop ~10 ms (~100 frames/sec envelope resolution)
        val hop = max(1, (sampleRate * 0.010f).toInt())
        val fps = sampleRate.toFloat() / hop.toFloat()
        val numEnvFrames = mono.size / hop
        if (numEnvFrames < 32) {
            return BpmAnalysisResult(120.0f, 0.0f, isVocalLike = hintIsVocal)
        }

        // Simple 1-pole vocal bandpass (~260 Hz HPF + ~3400 Hz LPF) coefficients
        val dt = 1.0f / sampleRate.toFloat()
        val rcHp = (1.0 / (2.0 * PI * 260.0)).toFloat()
        val alphaHp = rcHp / (rcHp + dt)
        val rcLp = (1.0 / (2.0 * PI * 3400.0)).toFloat()
        val alphaLp = dt / (rcLp + dt)

        // Sub-bass LPF (~160 Hz) to distinguish kick-driven beats from acapellas
        val rcSub = (1.0 / (2.0 * PI * 160.0)).toFloat()
        val alphaSub = dt / (rcSub + dt)

        val broadEnv = FloatArray(numEnvFrames)
        val kickEnv = FloatArray(numEnvFrames)
        val vocalEnv = FloatArray(numEnvFrames)
        val transientEnv = FloatArray(numEnvFrames)
        val rawVocalRms = FloatArray(numEnvFrames)

        var prevSample = 0f
        var hpPrevIn = 0f
        var hpPrevOut = 0f
        var lpPrev = 0f
        var subPrev = 0f

        var totalBroadEnergy = 0f
        var totalVocalEnergy = 0f
        var totalSubEnergy = 0f
        var peakRms = 0f

        for (k in 0 until numEnvFrames) {
            val start = k * hop
            val end = min(mono.size, start + hop)
            var sumSq = 0f
            var vocSumSq = 0f
            var subSumSq = 0f
            var hpSumSq = 0f
            for (n in start until end) {
                val x = mono[n]
                sumSq += x * x

                // High-pass @ ~260 Hz -> Low-pass @ ~3400 Hz (vocal/snare mid band)
                val hpV = alphaHp * (hpPrevOut + x - hpPrevIn)
                hpPrevIn = x
                hpPrevOut = hpV
                lpPrev += alphaLp * (hpV - lpPrev)
                vocSumSq += lpPrev * lpPrev

                // Sub-bass kick energy (<160 Hz)
                subPrev += alphaSub * (x - subPrev)
                subSumSq += subPrev * subPrev

                // High-frequency crisp transient detector (hi-hat / rim / snare crack)
                val hiTrans = x - 0.92f * prevSample
                prevSample = x
                hpSumSq += hiTrans * hiTrans
            }
            val invCount = 1f / (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq * invCount)
            val subRms = sqrt(subSumSq * invCount)
            val vocRms = sqrt(vocSumSq * invCount)
            val hpRms = sqrt(hpSumSq * invCount)

            totalBroadEnergy += sumSq
            totalVocalEnergy += vocSumSq
            totalSubEnergy += subSumSq
            if (rms > peakRms) peakRms = rms

            rawVocalRms[k] = vocRms
            broadEnv[k] = ln(1f + 32f * rms)
            kickEnv[k] = ln(1f + 42f * subRms)
            vocalEnv[k] = ln(1f + 22f * vocRms)
            transientEnv[k] = ln(1f + 40f * hpRms)
        }

        val safeTotal = totalBroadEnergy.coerceAtLeast(1e-9f)
        val vocalRatio = totalVocalEnergy / safeTotal
        val subRatio = totalSubEnergy / safeTotal

        var silenceFrames = 0
        val silenceThresh = (peakRms * 0.12f).coerceAtLeast(1e-5f)
        for (k in 0 until numEnvFrames) {
            if (rawVocalRms[k] < silenceThresh) silenceFrames++
        }
        val silenceRatio = silenceFrames.toFloat() / numEnvFrames.toFloat()

        // Vocal/acapella heuristic: strong mid-band ratio, low sub-bass kick energy, and phrasing pauses
        val isVocalLike = hintIsVocal || (
            vocalRatio > 0.34f && subRatio < 0.22f && silenceRatio > 0.08f
        ) || (
            vocalRatio > 0.52f && subRatio < 0.14f
        )

        // Build onset flux tailored to signal type (3-band hybrid kick+mid+high for beat/mix)
        val flux = FloatArray(numEnvFrames)
        if (isVocalLike) {
            // Adaptive local baseline (window +/- 60 ms) isolates syllable attacks from slow vocal swells
            val halfWin = max(2, (0.06f * fps).toInt())
            val smoothVoc = FloatArray(numEnvFrames)
            for (k in 0 until numEnvFrames) {
                val lo = max(0, k - 1)
                val hi = min(numEnvFrames - 1, k + 1)
                var s = 0f
                for (i in lo..hi) s += vocalEnv[i]
                smoothVoc[k] = s / (hi - lo + 1).toFloat()
            }
            for (k in 1 until numEnvFrames) {
                if (rawVocalRms[k] < silenceThresh * 0.85f) {
                    flux[k] = 0f
                    continue
                }
                val lo = max(0, k - halfWin)
                val hi = min(numEnvFrames - 1, k + halfWin)
                var localMean = 0f
                for (i in lo..hi) localMean += smoothVoc[i]
                localMean /= (hi - lo + 1).toFloat()

                val rise = max(0f, smoothVoc[k] - smoothVoc[k - 1])
                val excess = max(0f, smoothVoc[k] - localMean)
                val crisp = max(0f, transientEnv[k] - transientEnv[k - 1])
                flux[k] = 0.50f * rise + 0.35f * excess + 0.15f * crisp
            }
        } else {
            // Serato + FL + Koala hybrid beat flux: kick sub punch + snare/body mid + crisp high transient
            val kickWeight = if (subRatio > 0.16f) 0.48f else 0.25f
            val midWeight = 0.27f
            val hiWeight = 1f - kickWeight - midWeight
            for (k in 1 until numEnvFrames) {
                val dKick = max(0f, kickEnv[k] - kickEnv[k - 1])
                val dMid = max(0f, vocalEnv[k] - vocalEnv[k - 1])
                val dBroad = max(0f, broadEnv[k] - broadEnv[k - 1])
                val dTrans = max(0f, transientEnv[k] - transientEnv[k - 1])
                flux[k] = kickWeight * dKick + midWeight * (0.6f * dBroad + 0.4f * dMid) + hiWeight * dTrans
            }
        }

        // Light 3-tap smoothing on vocal flux so slightly loose human timing peaks cleanly
        val analysisFlux = if (isVocalLike) {
            FloatArray(numEnvFrames) { k ->
                val a = flux[max(0, k - 1)]
                val b = flux[k]
                val c = flux[min(numEnvFrames - 1, k + 1)]
                0.22f * a + 0.56f * b + 0.22f * c
            }
        } else {
            flux
        }

        var fluxSum = 0f
        var fluxEnergy = 0f
        for (v in analysisFlux) {
            fluxSum += v
            fluxEnergy += v * v
        }
        if (fluxEnergy < 1e-6f) {
            return BpmAnalysisResult(120.0f, 0.0f, isVocalLike = isVocalLike)
        }
        val meanFlux = fluxSum / numEnvFrames.toFloat()
        val centeredFlux = FloatArray(numEnvFrames) { analysisFlux[it] - meanFlux }

        var varSum = 0f
        for (v in centeredFlux) varSum += v * v
        val normDenom = varSum.coerceAtLeast(1e-6f)

        val minLag = max(2, (60f * fps / 240f).toInt())
        val maxLag = min(numEnvFrames - 4, (60f * fps / 35f).toInt() + 2)
        if (maxLag <= minLag + 2) {
            return BpmAnalysisResult(120.0f, 0.0f, isVocalLike = isVocalLike)
        }

        // Unbiased normalized autocorrelation across valid lags
        val acf = FloatArray(maxLag + 1)
        for (lag in minLag..maxLag) {
            val overlap = numEnvFrames - lag
            if (overlap <= 8) continue
            var dot = 0f
            for (i in 0 until overlap) {
                dot += centeredFlux[i] * centeredFlux[i + lag]
            }
            val scale = numEnvFrames.toFloat() / overlap.toFloat()
            acf[lag] = (dot * scale) / normDenom
        }

        fun acfAtFloatLag(lagF: Float): Float {
            if (lagF < minLag.toFloat() || lagF >= maxLag.toFloat()) return 0f
            val i0 = lagF.toInt()
            val i1 = min(maxLag, i0 + 1)
            val frac = lagF - i0.toFloat()
            return acf[i0] * (1f - frac) + acf[i1] * frac
        }

        val minBpm = 60.0f
        val maxBpm = 200.0f
        val stepBpm = 0.5f
        val numCandidates = (((maxBpm - minBpm) / stepBpm).toInt()) + 1
        val scores = FloatArray(numCandidates)

        val logCenter = if (isVocalLike) ln(102.0f) else ln(118.0f)
        val sigmaLog = if (isVocalLike) 0.58f else 0.54f

        var bestIdx = 0
        var bestScore = Float.NEGATIVE_INFINITY
        for (idx in 0 until numCandidates) {
            val candBpm = minBpm + idx * stepBpm
            val periodLag = 60f * fps / candBpm
            val c1 = acfAtFloatLag(periodLag)
            val c2 = acfAtFloatLag(periodLag * 2f)
            val c3 = acfAtFloatLag(periodLag * 3f)
            val c4 = acfAtFloatLag(periodLag * 4f)
            val cHalf = acfAtFloatLag(periodLag * 0.5f)
            val comb = if (isVocalLike) {
                c1 + 0.65f * max(0f, c2) + 0.45f * max(0f, c4) + 0.18f * max(0f, cHalf)
            } else {
                // Strong 1/2/4-beat comb + subtle 3-beat guard for 3/4 or triplet grooves
                c1 + 0.60f * max(0f, c2) + 0.35f * max(0f, c4) + 0.10f * max(0f, c3) + 0.22f * max(0f, cHalf)
            }

            val logDiff = (ln(candBpm) - logCenter) / sigmaLog
            val prior = exp(-0.5f * logDiff * logDiff)
            val weighted = comb * (0.72f + 0.28f * prior)
            scores[idx] = weighted
            if (weighted > bestScore) {
                bestScore = weighted
                bestIdx = idx
            }
        }

        // Parabolic peak refinement on candidate grid + 0.1 BPM snapping
        var refinedBpm = minBpm + bestIdx * stepBpm
        if (bestIdx in 1 until (numCandidates - 1)) {
            val y0 = scores[bestIdx - 1]
            val y1 = scores[bestIdx]
            val y2 = scores[bestIdx + 1]
            val denom = (y0 - 2f * y1 + y2)
            if (abs(denom) > 1e-6f) {
                val offset = (0.5f * (y0 - y2) / denom).coerceIn(-0.5f, 0.5f)
                refinedBpm += offset * stepBpm
            }
        }

        val sortedScores = scores.sortedArray()
        val medianScore = sortedScores[sortedScores.size / 2]
        val contrast = (bestScore - medianScore).coerceAtLeast(0f)
        val rawConf = if (isVocalLike) contrast * 1.25f else contrast * 1.45f
        val confidence = rawConf.coerceIn(0.08f, 0.99f)

        val roundedBpm = (round(refinedBpm * 10f) / 10f).coerceIn(55f, 200f)

        // First-downbeat phase anchor (Serato/FL grid sync cue):
        // Search 0..periodLag frames maximizing kick+onset comb alignment across the whole sample.
        val periodFrames = (60f * fps / roundedBpm).coerceAtLeast(4f)
        val phaseSearchSteps = min(numEnvFrames - 1, periodFrames.toInt().coerceAtLeast(1))
        var bestPhaseFrame = 0
        var bestPhaseScore = Float.NEGATIVE_INFINITY
        var secondBestPhaseScore = Float.NEGATIVE_INFINITY
        for (p in 0 until phaseSearchSteps) {
            var pScore = 0f
            var pos = p.toFloat()
            var beats = 0
            while (pos < numEnvFrames - 1 && beats < 64) {
                val idx = pos.toInt().coerceIn(0, numEnvFrames - 1)
                // Downbeat accent + kick energy gives strong anchor to bar 1 beat 1
                val barBonus = if (beats % 4 == 0) 1.35f else 1.0f
                val kBoost = if (!isVocalLike) max(0f, kickEnv[idx]) * 0.25f else 0f
                pScore += (analysisFlux[idx] + kBoost) * barBonus
                pos += periodFrames
                beats++
            }
            if (pScore > bestPhaseScore) {
                secondBestPhaseScore = bestPhaseScore
                bestPhaseScore = pScore
                bestPhaseFrame = p
            } else if (pScore > secondBestPhaseScore) {
                secondBestPhaseScore = pScore
            }
        }
        val phaseOffsetSec = (round((bestPhaseFrame.toFloat() / fps) * 1000f) / 1000f).coerceAtLeast(0f)

        // Tempo stability score: combines peak contrast + harmonic agreement between 1x and 2x lags
        val beatLag = 60f * fps / roundedBpm
        val c1Best = max(0f, acfAtFloatLag(beatLag))
        val c2Best = max(0f, acfAtFloatLag(beatLag * 2f))
        val phaseSharpness = if (bestPhaseScore > 1e-5f) {
            ((bestPhaseScore - max(0f, secondBestPhaseScore)) / bestPhaseScore).coerceIn(0f, 1f)
        } else 0f
        val stability = ((0.55f * c1Best + 0.30f * c2Best + 0.15f * phaseSharpness) * 1.35f).coerceIn(0.05f, 0.99f)

        return BpmAnalysisResult(
            bpm = roundedBpm,
            confidence = confidence,
            isVocalLike = isVocalLike,
            halfTimeBpm = halfTime(roundedBpm),
            doubleTimeBpm = doubleTime(roundedBpm),
            modeLabel = if (isVocalLike) "VOCAL / ACAPELLA" else "BEAT / MIX",
            phaseOffsetSec = phaseOffsetSec,
            stability = stability,
            suggestedBarBeats = 4
        )
    }

    fun halfTime(bpm: Float): Float {
        val halved = bpm * 0.5f
        return if (halved >= 45f) (round(halved * 10f) / 10f) else bpm
    }

    fun doubleTime(bpm: Float): Float {
        val doubled = bpm * 2.0f
        return if (doubled <= 220f) (round(doubled * 10f) / 10f) else bpm
    }

    /**
     * Picks the closest octave-equivalent BPM (0.5x, 1x, or 2x) relative to targetProjectBpm
     * so an acapella detected at e.g. 70 BPM stretches cleanly onto a 140 BPM trap beat.
     */
    fun bestOctaveMatch(detectedBpm: Float, projectBpm: Float): Float {
        if (detectedBpm <= 10f || projectBpm <= 10f) return detectedBpm
        val candidates = listOf(detectedBpm * 0.5f, detectedBpm, detectedBpm * 2.0f)
            .filter { it in 45f..220f }
        return candidates.minByOrNull { abs(ln(it / projectBpm)) }
            ?.let { round(it * 10f) / 10f }
            ?: detectedBpm
    }
}
