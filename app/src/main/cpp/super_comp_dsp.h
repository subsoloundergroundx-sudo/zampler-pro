#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include "dsp_modules.h"

namespace Zampler {

/**
 * SuperCompDSP: Waves RCompressor-inspired musical compressor/expander.
 * Features:
 *   - OPTO (optical cell memory: slower near 0 dB GR) vs ELECTRO (faster recovery near 0 dB GR)
 *   - ARC (Auto Release Control: dual-stage program-dependent transient + RMS release)
 *   - SMOOTH (clean linear VCA) vs WARM (gentle even-harmonic tube/transformer saturation + DC block)
 *   - Soft knee (0..12 dB) + Ratio supporting expansion (0.5:1 .. <1:1) & compression (1:1 .. 50:1)
 *
 * Strictly lock-free, zero heap allocation, denormal-flushed, NaN/Inf-guarded.
 */
struct SuperCompDSP {
    float envDb{-90.0f};
    float fastEnvDb{-90.0f};
    float slowEnvDb{-90.0f};
    float smoothGrDb{0.0f};
    float smoothGain{1.0f};
    float dcX1L{0.0f}, dcY1L{0.0f};
    float dcX1R{0.0f}, dcY1R{0.0f};

    float smoothThresh{0.667f};
    float smoothRatio{0.34f};
    float smoothMakeup{0.50f};
    float smoothMix{1.0f};

    float meterIn{0.0f};
    float meterOut{0.0f};
    float meterGrNorm{0.0f};   // 0..1 corresponding to 0..24 dB gain reduction (or expansion indicator)
    float meterArcNorm{0.0f};  // 0..1 effective auto-release speed activity
    float meterWarm{0.0f};     // 0..1 warm saturation harmonic activity

    void reset() noexcept {
        envDb = -90.0f;
        fastEnvDb = -90.0f;
        slowEnvDb = -90.0f;
        smoothGrDb = 0.0f;
        smoothGain = 1.0f;
        dcX1L = dcY1L = dcX1R = dcY1R = 0.0f;
        smoothThresh = 0.667f;
        smoothRatio = 0.34f;
        smoothMakeup = 0.50f;
        smoothMix = 1.0f;
        meterIn = meterOut = meterGrNorm = meterArcNorm = meterWarm = 0.0f;
    }

    static inline float safeFinite(float v) noexcept {
        return std::isfinite(v) ? sanitizeFloat(v) : 0.0f;
    }

    static inline float ratioFromNorm(float norm) noexcept {
        const float n = clampFloat(norm, 0.0f, 1.0f);
        if (n < 0.20f) {
            // 0.0 -> 0.5:1 (expansion), 0.20 -> 1.0:1 (unity)
            return 0.5f + (n / 0.20f) * 0.5f;
        }
        // Exponential mapping from 1.0:1 at 0.20 to 50.0:1 at 1.00
        const float t = (n - 0.20f) / 0.80f;
        return std::pow(50.0f, t);
    }

    static inline float attackMsFromNorm(float norm) noexcept {
        const float n = clampFloat(norm, 0.0f, 1.0f);
        return 0.5f * std::pow(1000.0f, n); // 0.5 ms .. 500 ms
    }

    static inline float releaseMsFromNorm(float norm) noexcept {
        const float n = clampFloat(norm, 0.0f, 1.0f);
        return 5.0f * std::pow(1000.0f, n); // 5 ms .. 5000 ms
    }

    static inline float computeOutputDb(float inDb, float threshDb, float ratio, float kneeDb) noexcept {
        const float safeRatio = clampFloat(ratio, 0.5f, 50.0f);
        const float slope = (1.0f / safeRatio) - 1.0f; // negative for compression, positive for expansion
        if (kneeDb > 0.05f) {
            const float halfK = kneeDb * 0.5f;
            const float delta = inDb - threshDb;
            if (delta <= -halfK) {
                return inDb;
            }
            if (delta >= halfK) {
                return threshDb + delta / safeRatio;
            }
            const float x = delta + halfK;
            return inDb + (slope * x * x) / (2.0f * kneeDb);
        }
        if (inDb <= threshDb) return inDb;
        return threshDb + (inDb - threshDb) / safeRatio;
    }

    inline void processBlock(float* buf,
                             int32_t frames,
                             const std::atomic<float>* params,
                             float sr,
                             float alpha) noexcept {
        const float safeSr = clampFloat(sr, 8000.0f, 192000.0f);
        const float pThresh = clampFloat(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pRatio  = clampFloat(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pAttack = clampFloat(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pRel    = clampFloat(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pGain   = clampFloat(params[4].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const bool isArc    = params[5].load(std::memory_order_relaxed) >= 0.5f;
        const bool isElectro= params[6].load(std::memory_order_relaxed) >= 0.5f;
        const bool isWarm   = params[7].load(std::memory_order_relaxed) >= 0.5f;
        const float pKnee   = clampFloat(params[8].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pMix    = clampFloat(params[9].load(std::memory_order_relaxed), 0.0f, 1.0f);

        const float attMs = attackMsFromNorm(pAttack);
        const float baseRelMs = releaseMsFromNorm(pRel);
        const float kneeDb = pKnee * 12.0f;

        const float attCoeff = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * attMs * safeSr));
        const float fastRelC = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.035f * safeSr));
        const float slowRelC = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.650f * safeSr));
        const float warmDrive = isWarm ? 1.0f : 0.0f;

        float blkIn = 0.0f;
        float blkOut = 0.0f;
        float blkMaxGrDb = 0.0f;
        float blkArc = 0.0f;
        float blkWarm = 0.0f;

        for (int32_t i = 0; i < frames; ++i) {
            smoothThresh += (pThresh - smoothThresh) * alpha;
            smoothRatio  += (pRatio  - smoothRatio)  * alpha;
            smoothMakeup += (pGain   - smoothMakeup) * alpha;
            smoothMix    += (pMix    - smoothMix)    * alpha;

            const float threshDb = -60.0f + smoothThresh * 60.0f;
            const float ratio = ratioFromNorm(smoothRatio);
            const float makeupDb = (smoothMakeup - 0.5f) * 48.0f; // -24..+24 dB

            const float dryL = safeFinite(buf[i * 2]);
            const float dryR = safeFinite(buf[i * 2 + 1]);
            const float inPeak = std::max(std::abs(dryL), std::abs(dryR));
            if (inPeak > blkIn) blkIn = inPeak;

            // True RMS-like weighted detector (gentle stereo link)
            const float rmsSq = 0.5f * (dryL * dryL + dryR * dryR);
            const float detLin = std::max(inPeak * 0.45f, std::sqrt(std::max(0.0f, rmsSq)) * 1.15f);
            const float detDb = (detLin > 1e-5f) ? (20.0f * std::log10(detLin)) : -90.0f;

            // Track fast & slow envelopes for ARC
            if (detDb > fastEnvDb) {
                fastEnvDb += (detDb - fastEnvDb) * attCoeff;
            } else {
                fastEnvDb += (detDb - fastEnvDb) * fastRelC;
            }
            if (detDb > slowEnvDb) {
                slowEnvDb += (detDb - slowEnvDb) * (attCoeff * 0.35f);
            } else {
                slowEnvDb += (detDb - slowEnvDb) * slowRelC;
            }
            fastEnvDb = clampFloat(safeFinite(fastEnvDb), -90.0f, 18.0f);
            slowEnvDb = clampFloat(safeFinite(slowEnvDb), -90.0f, 18.0f);

            // RComp gain computer with soft knee (supports expansion <1:1 and compression >1:1)
            const float outDb = computeOutputDb(detDb, threshDb, ratio, kneeDb);
            const float targetGrDb = clampFloat(outDb - detDb, -36.0f, 18.0f);

            // Adaptive release shaping (OPTO vs ELECTRO + ARC program-dependence)
            const float absGrDb = std::abs(smoothGrDb);
            float relMult = 1.0f;
            if (isElectro) {
                // ELECTRO: faster recovery as GR approaches 0 dB (modern punchy leveling)
                relMult = 0.42f + 0.90f * clampFloat(absGrDb / 10.0f, 0.0f, 1.0f);
            } else {
                // OPTO: fast recovery from deep dips, long graceful tail near 0 dB
                relMult = 0.60f + 1.25f * std::exp(-absGrDb / 4.5f);
            }

            float effRelMs = baseRelMs * relMult;
            if (isArc) {
                // ARC blends fast transient release with slow sustained RMS release
                const float crestDb = clampFloat(fastEnvDb - slowEnvDb, 0.0f, 18.0f);
                const float arcFastWeight = clampFloat(crestDb / 12.0f, 0.0f, 1.0f);
                const float autoMs = 40.0f * arcFastWeight + 420.0f * (1.0f - arcFastWeight);
                effRelMs = autoMs * (0.55f + 0.45f * relMult);
                if (arcFastWeight > blkArc) blkArc = arcFastWeight;
            }

            const float relCoeff = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * clampFloat(effRelMs, 8.0f, 6000.0f) * safeSr));
            const float coeff = (targetGrDb < smoothGrDb) ? attCoeff : relCoeff;
            smoothGrDb = clampFloat(safeFinite(smoothGrDb + (targetGrDb - smoothGrDb) * coeff), -36.0f, 18.0f);

            if (std::abs(smoothGrDb) > blkMaxGrDb) blkMaxGrDb = std::abs(smoothGrDb);

            const float targetLin = std::pow(10.0f, (smoothGrDb + makeupDb) * 0.05f);
            smoothGain = clampFloat(safeFinite(smoothGain + (targetLin - smoothGain) * 0.25f), 0.0f, 16.0f);

            float wetL = dryL * smoothGain;
            float wetR = dryR * smoothGain;

            // Optional WARM classic analog coloration (even harmonics + subtle soft clip + DC block)
            if (warmDrive > 0.5f) {
                const float grHeat = clampFloat(std::abs(smoothGrDb) / 18.0f, 0.0f, 1.0f);
                const float amt = 0.055f + grHeat * 0.14f;
                const float sL = std::tanh((wetL + amt * wetL * wetL) * (1.0f + grHeat * 0.18f)) / (1.0f + grHeat * 0.10f);
                const float sR = std::tanh((wetR + amt * wetR * wetR) * (1.0f + grHeat * 0.18f)) / (1.0f + grHeat * 0.10f);
                // Gentle 1-pole DC blocker removes asymmetric even-harmonic offset
                const float yL = safeFinite(sL - dcX1L + 0.995f * dcY1L);
                const float yR = safeFinite(sR - dcX1R + 0.995f * dcY1R);
                dcX1L = sL; dcY1L = yL;
                dcX1R = sR; dcY1R = yR;
                const float diff = std::max(std::abs(yL - wetL), std::abs(yR - wetR));
                if (diff > blkWarm) blkWarm = diff;
                wetL = yL;
                wetR = yR;
            }

            const float oL = clampFloat(safeFinite(dryL * (1.0f - smoothMix) + wetL * smoothMix), -4.0f, 4.0f);
            const float oR = clampFloat(safeFinite(dryR * (1.0f - smoothMix) + wetR * smoothMix), -4.0f, 4.0f);
            buf[i * 2] = oL;
            buf[i * 2 + 1] = oR;

            const float oPk = std::max(std::abs(oL), std::abs(oR));
            if (oPk > blkOut) blkOut = oPk;
        }

        meterIn = std::max(clampFloat(blkIn, 0.0f, 1.5f), meterIn * 0.84f);
        meterOut = std::max(clampFloat(blkOut, 0.0f, 1.5f), meterOut * 0.84f);
        meterGrNorm = std::max(clampFloat(blkMaxGrDb / 24.0f, 0.0f, 1.0f), meterGrNorm * 0.84f);
        meterArcNorm = isArc ? std::max(clampFloat(blkArc, 0.0f, 1.0f), meterArcNorm * 0.86f) : 0.0f;
        meterWarm = isWarm ? std::max(clampFloat(blkWarm * 3.0f, 0.0f, 1.0f), meterWarm * 0.84f) : 0.0f;
    }
};

} // namespace Zampler
