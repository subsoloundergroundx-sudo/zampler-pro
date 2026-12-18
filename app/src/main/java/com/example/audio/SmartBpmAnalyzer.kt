package com.example.audio

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

data class BpmAnalysisResult(
    val bpm: Float,
    val confidence: Float
)

/**
 * DSP Onset-Flux + Multi-Harmonic Autocorrelation BPM Detector for PadForge Timeline.
 * Analyzes up to 45 seconds of stereo float32 PCM on Dispatchers.Default and estimates
 * tempo in 60..180 BPM with octave-prior weighting and sub-BPM parabolic refinement.
 */
object SmartBpmAnalyzer {

    suspend fun analyze(
        stereoFloatBuffer: ByteBuffer,
        frames: Int,
        sampleRate: Int
    ): BpmAnalysisResult = withContext(Dispatchers.Default) {
        if (frames <= 0 || sampleRate <= 0) {
            return@withContext BpmAnalysisResult(120.0f, 0.0f)
        }
        val safeRate = sampleRate.coerceIn(8000, 192000)
        val maxFrames = min(frames, safeRate * 45)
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
        analyzeMonoSamples(mono, safeRate)
    }

    fun analyzeMonoSamples(
        mono: FloatArray,
        sampleRate: Int
    ): BpmAnalysisResult {
        if (mono.size < sampleRate / 2 || sampleRate <= 0) {
            return BpmAnalysisResult(120.0f, 0.0f)
        }

        // Hop ~10 ms (~100 frames/sec envelope resolution)
        val hop = max(1, (sampleRate * 0.010f).toInt())
        val fps = sampleRate.toFloat() / hop.toFloat()
        val numEnvFrames = mono.size / hop
        if (numEnvFrames < 32) {
            return BpmAnalysisResult(120.0f, 0.0f)
        }

        val broadEnv = FloatArray(numEnvFrames)
        val transientEnv = FloatArray(numEnvFrames)
        var prevSample = 0f

        for (k in 0 until numEnvFrames) {
            val start = k * hop
            val end = min(mono.size, start + hop)
            var sumSq = 0f
            var hpSumSq = 0f
            for (n in start until end) {
                val x = mono[n]
                sumSq += x * x
                val hp = x - 0.90f * prevSample
                prevSample = x
                hpSumSq += hp * hp
            }
            val invCount = 1f / (end - start).coerceAtLeast(1)
            val rms = sqrt(sumSq * invCount)
            val hpRms = sqrt(hpSumSq * invCount)
            broadEnv[k] = ln(1f + 32f * rms)
            transientEnv[k] = ln(1f + 40f * hpRms)
        }

        // Half-wave rectified onset flux
        val flux = FloatArray(numEnvFrames)
        for (k in 1 until numEnvFrames) {
            val dBroad = max(0f, broadEnv[k] - broadEnv[k - 1])
            val dTrans = max(0f, transientEnv[k] - transientEnv[k - 1])
            flux[k] = 0.65f * dBroad + 0.35f * dTrans
        }

        var fluxSum = 0f
        var fluxEnergy = 0f
        for (v in flux) {
            fluxSum += v
            fluxEnergy += v * v
        }
        if (fluxEnergy < 1e-6f) {
            return BpmAnalysisResult(120.0f, 0.0f)
        }
        val meanFlux = fluxSum / numEnvFrames.toFloat()
        val centeredFlux = FloatArray(numEnvFrames) { flux[it] - meanFlux }

        var varSum = 0f
        for (v in centeredFlux) varSum += v * v
        val normDenom = varSum.coerceAtLeast(1e-6f)

        val minLag = max(2, (60f * fps / 240f).toInt())
        val maxLag = min(numEnvFrames - 4, (60f * fps / 45f).toInt() + 2)
        if (maxLag <= minLag + 2) {
            return BpmAnalysisResult(120.0f, 0.0f)
        }

        // Unbiased normalized autocorrelation table across valid lags
        val acf = FloatArray(maxLag + 1)
        for (lag in minLag..maxLag) {
            val overlap = numEnvFrames - lag
            if (overlap <= 8) continue
            var dot = 0f
            for (i in 0 until overlap) {
                dot += centeredFlux[i] * centeredFlux[i + lag]
            }
            // Scale by full-length / overlap so longer lags aren't attenuated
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

        // Evaluate candidate tempos from 60.0 to 180.0 BPM at 0.5 BPM grid
        val minBpm = 60.0f
        val maxBpm = 180.0f
        val stepBpm = 0.5f
        val numCandidates = (((maxBpm - minBpm) / stepBpm).toInt()) + 1
        val scores = FloatArray(numCandidates)

        val logCenter = ln(114.0f)
        val sigmaLog = 0.50f

        var bestIdx = 0
        var bestScore = Float.NEGATIVE_INFINITY
        for (idx in 0 until numCandidates) {
            val candBpm = minBpm + idx * stepBpm
            val periodLag = 60f * fps / candBpm
            val c1 = acfAtFloatLag(periodLag)
            val c2 = acfAtFloatLag(periodLag * 2f)
            val cHalf = acfAtFloatLag(periodLag * 0.5f)
            val comb = c1 + 0.55f * max(0f, c2) + 0.25f * max(0f, cHalf)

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

        // Estimate confidence from contrast over sorted median score
        val sortedScores = scores.sortedArray()
        val medianScore = sortedScores[sortedScores.size / 2]
        val contrast = (bestScore - medianScore).coerceAtLeast(0f)
        val confidence = (contrast * 1.45f).coerceIn(0.05f, 0.99f)

        val roundedBpm = (round(refinedBpm * 10f) / 10f).coerceIn(55f, 200f)
        return BpmAnalysisResult(
            bpm = roundedBpm,
            confidence = confidence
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
}
