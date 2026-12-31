#pragma once

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdint>
#include "dsp_modules.h"

namespace Zampler {

/**
 * TransientShapeDSP: Dual-envelope differential transient & sustain shaper
 * with frequency focus weighting, soft-clip ceiling guard, and live visualizer telemetry.
 *
 * Params:
 *   0: ATTACK  (0..1 -> -100%..+100%)
 *   1: SUSTAIN (0..1 -> -100%..+100%)
 *   2: SPEED   (0..1 -> tight/fast vs broad/slow detector timing)
 *   3: FOCUS   (0..1 -> low punch <250Hz / full / high snap >2.5kHz)
 *   4: CLIP    (0..1 -> soft-clip ceiling guard for hot transients)
 *   5: MIX     (0..1 -> dry/wet parallel blend)
 *   6: OUT     (0..1 -> -12..+12 dB output trim)
 *
 * Strictly lock-free, zero heap allocation, denormal-flushed, NaN/Inf-guarded.
 */
struct TransientShapeDSP {
    float focusLpL{0.0f}, focusLpR{0.0f};
    float focusHpL{0.0f}, focusHpR{0.0f};
    float focusPrevL{0.0f}, focusPrevR{0.0f};

    float attFast{0.0f};
    float attSlow{0.0f};
    float susFast{0.0f};
    float susSlow{0.0f};
    float smoothGainDb{0.0f};

    float smoothAtt{0.5f};
    float smoothSus{0.5f};
    float smoothMix{1.0f};
    float smoothOut{0.5f};

    // Telemetry mirrored to slot.meterValues[0..4]
    float meterIn{0.0f};
    float meterOut{0.0f};
    float meterTransient{0.0f};   // 0..1 detected transient spike energy
    float meterSustain{0.0f};     // 0..1 detected sustain body energy
    float meterGainDelta{0.5f};   // 0..1 (0.5 = 0 dB, >0.5 = boost, <0.5 = cut)

    void reset() noexcept {
        focusLpL = focusLpR = focusHpL = focusHpR = 0.0f;
        focusPrevL = focusPrevR = 0.0f;
        attFast = attSlow = susFast = susSlow = 0.0f;
        smoothGainDb = 0.0f;
        smoothAtt = smoothSus = 0.5f;
        smoothMix = 1.0f;
        smoothOut = 0.5f;
        meterIn = meterOut = meterTransient = meterSustain = 0.0f;
        meterGainDelta = 0.5f;
    }

    static inline float safeFinite(float v) noexcept {
        return std::isfinite(v) ? sanitizeFloat(v) : 0.0f;
    }

    inline void processBlock(float* buf,
                             int32_t frames,
                             const std::atomic<float>* params,
                             float sr,
                             float alpha) noexcept {
        const float safeSr = clampFloat(sr, 8000.0f, 192000.0f);
        const float pAtt   = clampFloat(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pSus   = clampFloat(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pSpeed = clampFloat(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pFocus = clampFloat(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pClip  = clampFloat(params[4].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pMix   = clampFloat(params[5].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float pOut   = clampFloat(params[6].load(std::memory_order_relaxed), 0.0f, 1.0f);

        // SPEED: 0 = tight drum transients, 1 = broader melodic/bus envelope
        const float attFastMs = 0.25f + pSpeed * 2.25f;
        const float attSlowMs = 9.0f + pSpeed * 31.0f;
        const float attRelMs  = 28.0f + pSpeed * 112.0f;

        const float susRelFastMs = 22.0f + pSpeed * 58.0f;
        const float susRelSlowMs = 150.0f + pSpeed * 500.0f;

        const float cAttFastA = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * attFastMs * safeSr));
        const float cAttSlowA = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * attSlowMs * safeSr));
        const float cAttRel   = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * attRelMs  * safeSr));

        const float cSusRelF  = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * susRelFastMs * safeSr));
        const float cSusRelS  = 1.0f - std::exp(-1.0f / std::max(1.0f, 0.001f * susRelSlowMs * safeSr));

        // Focus filter coefficients (sidechain detector only)
        const float lpCoeff = 1.0f - std::exp(-2.0f * kPi * 260.0f / safeSr);
        const float hpCoeff = std::exp(-2.0f * kPi * 2400.0f / safeSr);
        const float lowW  = clampFloat((0.5f - pFocus) * 2.0f, 0.0f, 1.0f);
        const float highW = clampFloat((pFocus - 0.5f) * 2.0f, 0.0f, 1.0f);
        const float fullW = 1.0f - std::max(lowW, highW);

        float blkIn = 0.0f;
        float blkOut = 0.0f;
        float blkTrn = 0.0f;
        float blkSus = 0.0f;
        float blkPeakDeltaDb = 0.0f;

        for (int32_t i = 0; i < frames; ++i) {
            smoothAtt += (pAtt - smoothAtt) * alpha;
            smoothSus += (pSus - smoothSus) * alpha;
            smoothMix += (pMix - smoothMix) * alpha;
            smoothOut += (pOut - smoothOut) * alpha;

            const float dryL = safeFinite(buf[i * 2]);
            const float dryR = safeFinite(buf[i * 2 + 1]);
            const float inPk = std::max(std::abs(dryL), std::abs(dryR));
            if (inPk > blkIn) blkIn = inPk;

            // Detector tilt weighting (never colors dry signal)
            focusLpL = safeFinite(focusLpL + (dryL - focusLpL) * lpCoeff);
            focusLpR = safeFinite(focusLpR + (dryR - focusLpR) * lpCoeff);
            focusHpL = safeFinite(hpCoeff * (focusHpL + dryL - focusPrevL));
            focusHpR = safeFinite(hpCoeff * (focusHpR + dryR - focusPrevR));
            focusPrevL = dryL;
            focusPrevR = dryR;

            const float detL = lowW * focusLpL + fullW * dryL + highW * focusHpL;
            const float detR = lowW * focusLpR + fullW * dryR + highW * focusHpR;
            const float det = std::max(std::abs(detL), std::abs(detR));

            // Dual differential attack envelope
            attFast = safeFinite(attFast + (det - attFast) * ((det > attFast) ? cAttFastA : cAttRel));
            attSlow = safeFinite(attSlow + (det - attSlow) * ((det > attSlow) ? cAttSlowA : cAttRel));
            const float trnDiff = std::max(0.0f, attFast - attSlow);
            const float trnNorm = clampFloat(trnDiff / std::max(0.015f, attSlow + 0.025f), 0.0f, 1.5f);

            // Dual differential sustain envelope
            susFast = safeFinite(susFast + (det - susFast) * ((det > susFast) ? cAttFastA : cSusRelF));
            susSlow = safeFinite(susSlow + (det - susSlow) * ((det > susSlow) ? cAttFastA : cSusRelS));
            const float susDiff = std::max(0.0f, susSlow - susFast);
            const float susNorm = clampFloat(susDiff / std::max(0.015f, susSlow + 0.025f), 0.0f, 1.5f);

            const float attAmt = (smoothAtt - 0.5f) * 2.0f; // -1..+1
            const float susAmt = (smoothSus - 0.5f) * 2.0f; // -1..+1

            const float targetDb = clampFloat(attAmt * trnNorm * 15.0f + susAmt * susNorm * 14.0f, -18.0f, 18.0f);
            smoothGainDb = safeFinite(smoothGainDb + (targetDb - smoothGainDb) * ((std::abs(targetDb) > std::abs(smoothGainDb)) ? 0.35f : 0.08f));

            if (trnNorm > blkTrn) blkTrn = trnNorm;
            if (susNorm > blkSus) blkSus = susNorm;
            if (std::abs(smoothGainDb) > std::abs(blkPeakDeltaDb)) blkPeakDeltaDb = smoothGainDb;

            const float shaperGain = std::pow(10.0f, smoothGainDb * 0.05f);
            const float outTrim = std::pow(10.0f, ((smoothOut - 0.5f) * 24.0f) * 0.05f);

            float wetL = dryL * shaperGain;
            float wetR = dryR * shaperGain;

            // Optional soft-clip ceiling guard so aggressive +Attack stays musical
            if (pClip > 0.01f) {
                const float cL = std::tanh(wetL * (1.0f + pClip * 0.45f)) / (1.0f + pClip * 0.12f);
                const float cR = std::tanh(wetR * (1.0f + pClip * 0.45f)) / (1.0f + pClip * 0.12f);
                wetL = wetL * (1.0f - pClip) + cL * pClip;
                wetR = wetR * (1.0f - pClip) + cR * pClip;
            }

            const float oL = clampFloat(safeFinite((dryL * (1.0f - smoothMix) + wetL * smoothMix) * outTrim), -4.0f, 4.0f);
            const float oR = clampFloat(safeFinite((dryR * (1.0f - smoothMix) + wetR * smoothMix) * outTrim), -4.0f, 4.0f);
            buf[i * 2] = oL;
            buf[i * 2 + 1] = oR;

            const float oPk = std::max(std::abs(oL), std::abs(oR));
            if (oPk > blkOut) blkOut = oPk;
        }

        meterIn = std::max(clampFloat(blkIn, 0.0f, 1.5f), meterIn * 0.84f);
        meterOut = std::max(clampFloat(blkOut, 0.0f, 1.5f), meterOut * 0.84f);
        meterTransient = std::max(clampFloat(blkTrn / 1.25f, 0.0f, 1.0f), meterTransient * 0.78f);
        meterSustain = std::max(clampFloat(blkSus / 1.25f, 0.0f, 1.0f), meterSustain * 0.84f);
        const float targetDeltaNorm = clampFloat(0.5f + blkPeakDeltaDb / 36.0f, 0.0f, 1.0f);
        meterGainDelta = meterGainDelta * 0.65f + targetDeltaNorm * 0.35f;
    }
};

} // namespace Zampler
