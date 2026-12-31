#pragma once

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>

/**
 * Lightweight, phase-safe, zero-allocation 3D XYZ Spatial Panner.
 * Exact C++ real-time mirror of `app/rust/crates/zampler-dsp/src/spatial_pan.rs`.
 *
 * Coordinates in [-1.0, +1.0]:
 *   - X: Left (-1) <-> Center (0) <-> Right (+1)   [equal-power azimuth + subtle ITD & ILD head shadow]
 *   - Y: Back (-1) <-> Neutral (0) <-> Front (+1)  [distance gain, air-absorption LPF & rear early-reflection halo]
 *   - Z: Low (-1)  <-> Ear-level (0) <-> Air (+1)  [gentle pinna high-shelf tilt & stereo width modulation]
 */
struct SpatialPan3dDsp {
    static constexpr size_t DELAY_LEN = 1024;
    static constexpr size_t DELAY_MASK = DELAY_LEN - 1;
    static constexpr float kTwoPi = 6.28318530717958647692f;
    static constexpr float kQuarterPi = 0.78539816339744830962f;
    static constexpr float kSqrt2 = 1.41421356237309504880f;
    static constexpr float kDenormalGuard = 1.0e-20f;

    float smoothX{0.0f};
    float smoothY{0.0f};
    float smoothZ{0.0f};
    float lpL{0.0f};
    float lpR{0.0f};
    float elevLpL{0.0f};
    float elevLpR{0.0f};
    float delayL[DELAY_LEN]{};
    float delayR[DELAY_LEN]{};
    size_t writeIdx{0};
    bool idleSettled{true};

    void init() noexcept {
        smoothX = 0.0f;
        smoothY = 0.0f;
        smoothZ = 0.0f;
        lpL = 0.0f;
        lpR = 0.0f;
        elevLpL = 0.0f;
        elevLpR = 0.0f;
        std::memset(delayL, 0, sizeof(delayL));
        std::memset(delayR, 0, sizeof(delayR));
        writeIdx = 0;
        idleSettled = true;
    }

    static inline float sanitizeFinite(float v) noexcept {
        return std::isfinite(v) ? v : 0.0f;
    }

    static inline float flushDenormal(float v) noexcept {
        return (std::fabs(v) < kDenormalGuard) ? 0.0f : v;
    }

    static inline float clampCoord(float v) noexcept {
        if (!std::isfinite(v)) return 0.0f;
        return std::max(-1.0f, std::min(1.0f, v));
    }

    static inline float readLinear(const float* buf, size_t wIdx, float delaySamples) noexcept {
        const float clamped = std::max(0.0f, std::min(static_cast<float>(DELAY_LEN - 2), delaySamples));
        const size_t dInt = static_cast<size_t>(clamped);
        const float frac = clamped - static_cast<float>(dInt);
        const size_t i0 = (wIdx - dInt) & DELAY_MASK;
        const size_t i1 = (i0 - 1) & DELAY_MASK;
        return buf[i0] + (buf[i1] - buf[i0]) * frac;
    }

    inline bool isBypassable(float targetX, float targetY, float targetZ) const noexcept {
        return idleSettled &&
               std::fabs(targetX) < 1.0e-3f &&
               std::fabs(targetY) < 1.0e-3f &&
               std::fabs(targetZ) < 1.0e-3f;
    }

    /**
     * Processes stereo input `inBuf` (interleaved), adds into `outMix` (interleaved),
     * and returns channel L/R output peaks via `outPeakL` / `outPeakR`.
     * Hard real-time safe: zero allocations, zero locks, arbitrary frame counts.
     */
    inline void processAndMixAdd(
        float* __restrict__ outMix,
        const float* __restrict__ inBuf,
        int32_t frames,
        float targetX,
        float targetY,
        float targetZ,
        float targetVol,
        float& smoothVol,
        float sampleRateHz,
        float alpha,
        float& outPeakL,
        float& outPeakR
    ) noexcept {
        const float sr = std::max(8000.0f, std::min(192000.0f, sampleRateHz));
        const float tx = clampCoord(targetX);
        const float ty = clampCoord(targetY);
        const float tz = clampCoord(targetZ);

        const float coordAlpha = std::max(0.0005f, std::min(0.25f, 1.0f - std::exp(-1.0f / (0.006f * sr))));
        const float elevC = std::max(0.02f, std::min(0.95f, 1.0f - std::exp(-kTwoPi * 4500.0f / sr)));
        const float maxItdSamples = std::max(1.0f, std::min(32.0f, 0.00040f * sr));
        const float maxTap = static_cast<float>(DELAY_LEN - 4);
        const float erTapL = std::min(maxTap, 0.0073f * sr);
        const float erTapR = std::min(maxTap, 0.0111f * sr);

        float pkL = 0.0f;
        float pkR = 0.0f;

        // Precompute block-level filter coefficients once per quantum (smoothly tracks 6ms coords).
        for (int32_t i = 0; i < frames; ++i) {
            smoothX += (tx - smoothX) * coordAlpha;
            smoothY += (ty - smoothY) * coordAlpha;
            smoothZ += (tz - smoothZ) * coordAlpha;
            smoothVol += (targetVol - smoothVol) * alpha;

            const float x = smoothX;
            const float y = smoothY;
            const float z = smoothZ;

            const float inL = sanitizeFinite(inBuf[i * 2]);
            const float inR = sanitizeFinite(inBuf[i * 2 + 1]);

            const size_t w = writeIdx;
            delayL[w] = inL;
            delayR[w] = inR;

            // 1. ITD micro-delay based on X azimuth
            const float itdL = (x > 0.0f) ? (x * maxItdSamples) : 0.0f;
            const float itdR = (x < 0.0f) ? (-x * maxItdSamples) : 0.0f;
            float l = readLinear(delayL, w, itdL);
            float r = readLinear(delayR, w, itdR);

            // 2. Back/Front depth Y: subtle cross-fed early reflections when pushed behind (Y < 0)
            const float backAmt = std::max(0.0f, -y);
            if (backAmt > 1.0e-4f) {
                const float erL = readLinear(delayR, w, erTapL);
                const float erR = readLinear(delayL, w, erTapR);
                const float erMix = backAmt * 0.14f;
                l = l * (1.0f - erMix * 0.35f) + erL * erMix;
                r = r * (1.0f - erMix * 0.35f) + erR * erMix;
            }

            // 3. Stereo width modulation (narrower far back, airier/wider when elevated or close)
            const float mid = 0.5f * (l + r);
            const float side = 0.5f * (l - r);
            const float width = std::max(0.45f, std::min(1.38f, 1.0f - backAmt * 0.42f + std::max(0.0f, y) * 0.14f + z * 0.16f));
            l = mid + side * width;
            r = mid - side * width;

            // 4. Distance air-absorption (Y) + ILD head-shadowing (X) 1-pole low-pass
            const float baseCutHz = 20000.0f * (1.0f - backAmt * 0.78f) + backAmt * 1600.0f;
            const float cutLHz = std::max(1400.0f, std::min(20000.0f, baseCutHz * (1.0f - std::max(0.0f, x) * 0.48f)));
            const float cutRHz = std::max(1400.0f, std::min(20000.0f, baseCutHz * (1.0f - std::max(0.0f, -x) * 0.48f)));
            const float cL = std::max(0.05f, std::min(0.99f, 1.0f - std::exp(-kTwoPi * cutLHz / sr)));
            const float cR = std::max(0.05f, std::min(0.99f, 1.0f - std::exp(-kTwoPi * cutRHz / sr)));
            lpL = flushDenormal(lpL + (l - lpL) * cL);
            lpR = flushDenormal(lpR + (r - lpR) * cR);
            l = lpL;
            r = lpR;

            // 5. Elevation Z: gentle pinna/air high-shelf tilt around 4.5 kHz
            elevLpL = flushDenormal(elevLpL + (l - elevLpL) * elevC);
            elevLpR = flushDenormal(elevLpR + (r - elevLpR) * elevC);
            const float hiL = l - elevLpL;
            const float hiR = r - elevLpR;
            const float airGain = z * 0.48f;
            l += hiL * airGain;
            r += hiR * airGain;

            // 6. Equal-power azimuth pan + Y distance gain
            const float panRad = (x + 1.0f) * kQuarterPi;
            const float depthGain = (y >= 0.0f) ? (1.0f + y * 0.20f) : (1.0f + y * 0.52f);
            const float gL = std::cos(panRad) * kSqrt2 * depthGain * smoothVol;
            const float gR = std::sin(panRad) * kSqrt2 * depthGain * smoothVol;

            const float outL = sanitizeFinite(l * gL);
            const float outR = sanitizeFinite(r * gR);
            outMix[i * 2] += outL;
            outMix[i * 2 + 1] += outR;

            const float aL = std::fabs(outL);
            const float aR = std::fabs(outR);
            if (aL > pkL) pkL = aL;
            if (aR > pkR) pkR = aR;

            writeIdx = (w + 1) & DELAY_MASK;
        }

        idleSettled = (std::fabs(tx) < 1.0e-3f && std::fabs(ty) < 1.0e-3f && std::fabs(tz) < 1.0e-3f &&
                       std::fabs(smoothX) < 1.0e-3f && std::fabs(smoothY) < 1.0e-3f && std::fabs(smoothZ) < 1.0e-3f &&
                       std::fabs(lpL) < 1.0e-5f && std::fabs(lpR) < 1.0e-5f);
        outPeakL = pkL;
        outPeakR = pkR;
    }
};
