#pragma once

#include <atomic>
#include <algorithm>
#include <cmath>
#include <cstdint>

constexpr float kPi = 3.14159265359f;
constexpr int32_t MAX_AUDIO_CHUNK_FRAMES = 256;

constexpr size_t NUM_MIXER_CHANNELS = 10;
constexpr size_t MASTER_BUS_CHANNEL = 10;
constexpr size_t TOTAL_MIXER_BUSES = 11;
constexpr size_t NUM_MIXER_SLOTS = 10;
constexpr size_t MAX_TIMELINE_TRACKS = 8;

constexpr size_t MAX_CHAN_DELAY_POOL = 28;
constexpr int32_t CHAN_DELAY_SAMPLES = 24000; // 0.5s stereo at 48kHz
constexpr size_t MAX_CHAN_REVERB_POOL = 16;
constexpr size_t MAX_CHAN_CHORUS_POOL = 28;
constexpr int32_t CHAN_CHORUS_SAMPLES = 2048;
constexpr size_t MAX_CHAN_SIDECHAIN_POOL = 24;
constexpr size_t MAX_CHAN_PROEQ_POOL = 16;
constexpr size_t MAX_CHAN_OTT_POOL = 16;
constexpr size_t MAX_MIXER_SLOT_PARAMS = 24;

enum class MixerPluginType : uint8_t {
    NONE = 0,
    FILTER = 1,
    EQ3 = 2,
    COMPRESSOR = 3,
    SATURATOR = 4,
    BITCRUSHER = 5,
    DELAY = 6,
    REVERB = 7,
    CHORUS = 8,
    AUTOPAN = 9,
    LIMITER = 10,
    SIDECHAIN = 11,
    FREE_CLIP = 12,
    PRO_EQ_4V = 13,
    OTT = 14
};

inline float clampFloat(float v, float lo, float hi) noexcept {
    return (v < lo) ? lo : ((v > hi) ? hi : v);
}

inline float sanitizeFloat(float v) noexcept {
    return (std::abs(v) < 1e-18f) ? 0.0f : v;
}

// =============================================================================
// High-Precision Resampling Kernels (Linear, 6-Point Hermite, 64-pt & 512-pt Sinc)
// =============================================================================
constexpr int32_t RESAMPLE_LINEAR   = 0;
constexpr int32_t RESAMPLE_HERMITE6 = 1;
constexpr int32_t RESAMPLE_SINC64   = 2;
constexpr int32_t RESAMPLE_SINC512  = 3;

struct SincKernelBank {
    static constexpr int32_t NUM_PHASES = 64;
    static constexpr int32_t TAPS64 = 64;
    static constexpr int32_t HALF64 = 32;
    static constexpr int32_t TAPS512 = 512;
    static constexpr int32_t HALF512 = 256;

    float k64[NUM_PHASES + 1][TAPS64];
    float k512[NUM_PHASES + 1][TAPS512];

    SincKernelBank() noexcept {
        buildTable(TAPS64, HALF64, &k64[0][0]);
        buildTable(TAPS512, HALF512, &k512[0][0]);
    }

    static inline float blackmanHarris4(double u) noexcept {
        // u in [0, 1]
        constexpr double a0 = 0.35875;
        constexpr double a1 = 0.48829;
        constexpr double a2 = 0.14128;
        constexpr double a3 = 0.01168;
        const double twoPi = 2.0 * 3.14159265358979323846;
        return static_cast<float>(
            a0
            - a1 * std::cos(twoPi * u)
            + a2 * std::cos(2.0 * twoPi * u)
            - a3 * std::cos(3.0 * twoPi * u)
        );
    }

    static void buildTable(int32_t taps, int32_t halfTaps, float* outFlat) noexcept {
        constexpr double piD = 3.14159265358979323846;
        const double invDenom = 1.0 / static_cast<double>(taps - 1);
        for (int32_t p = 0; p <= NUM_PHASES; ++p) {
            double frac = static_cast<double>(p) / static_cast<double>(NUM_PHASES);
            double sum = 0.0;
            float* row = outFlat + (p * taps);
            for (int32_t i = 0; i < taps; ++i) {
                int32_t offset = i - (halfTaps - 1);
                double x = static_cast<double>(offset) - frac;
                double sinc = (std::abs(x) < 1e-8) ? 1.0 : (std::sin(piD * x) / (piD * x));
                double u = (static_cast<double>(i) - frac) * invDenom;
                double w = (u >= 0.0 && u <= 1.0) ? static_cast<double>(blackmanHarris4(u)) : 0.0;
                double val = sinc * w;
                row[i] = static_cast<float>(val);
                sum += val;
            }
            float invSum = (std::abs(sum) > 1e-8) ? static_cast<float>(1.0 / sum) : 1.0f;
            for (int32_t i = 0; i < taps; ++i) {
                row[i] *= invSum;
            }
        }
    }

    static const SincKernelBank& instance() noexcept {
        static const SincKernelBank bank;
        return bank;
    }
};

// 6-point 5th-order optimal spline (Olli Niemitalo)
inline float hermite6At(const float* buffer, int32_t idx, float frac, int32_t minFrame, int32_t maxFrameExcl) noexcept {
    auto sampleAt = [buffer, minFrame, maxFrameExcl](int32_t i) noexcept -> float {
        int32_t c = (i < minFrame) ? minFrame : ((i >= maxFrameExcl) ? (maxFrameExcl - 1) : i);
        return buffer[c];
    };
    const float ym2 = sampleAt(idx - 2);
    const float ym1 = sampleAt(idx - 1);
    const float y0  = sampleAt(idx);
    const float y1  = sampleAt(idx + 1);
    const float y2  = sampleAt(idx + 2);
    const float y3  = sampleAt(idx + 3);

    float z = frac - 0.5f;
    float even1 = y1 + y0, odd1 = y1 - y0;
    float even2 = y2 + ym1, odd2 = y2 - ym1;
    float even3 = y3 + ym2, odd3 = y3 - ym2;

    float c0 = even1 * 0.42685983409379380f + even2 * 0.07238123511170030f + even3 * 0.00075893079450573f;
    float c1 = odd1  * 0.35831772348893259f + odd2  * 0.20451644554758297f + odd3  * 0.00562658797241955f;
    float c2 = even1 * -0.21700917722129243f + even2 * 0.20051376594086157f + even3 * 0.01649541128043211f;
    float c3 = odd1  * -0.25112715343740988f + odd2  * 0.04223025992200458f + odd3  * 0.02488727472995134f;
    float c4 = even1 * 0.04166946673533273f + even2 * -0.06250420114356986f + even3 * 0.02083473440841799f;
    float c5 = odd1  * 0.08349799235675044f + odd2  * -0.04174912841630993f + odd3  * 0.00834987866042734f;

    return ((((c5 * z + c4) * z + c3) * z + c2) * z + c1) * z + c0;
}

inline float interpSampleQuality(
    const float* buffer,
    double pos,
    int32_t minFrame,
    int32_t maxFrameExcl,
    int32_t quality
) noexcept {
    if (!buffer || maxFrameExcl <= minFrame) return 0.0f;
    if (pos < static_cast<double>(minFrame)) return 0.0f;
    if (pos >= static_cast<double>(maxFrameExcl - 1)) return buffer[maxFrameExcl - 1];

    int32_t idx = static_cast<int32_t>(pos);
    float frac = static_cast<float>(pos - static_cast<double>(idx));

    if (quality <= RESAMPLE_LINEAR) {
        return buffer[idx] * (1.0f - frac) + buffer[idx + 1] * frac;
    }
    if (quality == RESAMPLE_HERMITE6) {
        return hermite6At(buffer, idx, frac, minFrame, maxFrameExcl);
    }

    const SincKernelBank& bank = SincKernelBank::instance();
    float pScaled = frac * static_cast<float>(SincKernelBank::NUM_PHASES);
    int32_t p0 = static_cast<int32_t>(pScaled);
    if (p0 >= SincKernelBank::NUM_PHASES) p0 = SincKernelBank::NUM_PHASES - 1;
    int32_t p1 = p0 + 1;
    float pf = pScaled - static_cast<float>(p0);

    if (quality == RESAMPLE_SINC64) {
        const float* kA = bank.k64[p0];
        const float* kB = bank.k64[p1];
        if (idx - (SincKernelBank::HALF64 - 1) >= minFrame && idx + SincKernelBank::HALF64 < maxFrameExcl) {
            const float* src = buffer + (idx - (SincKernelBank::HALF64 - 1));
            float accA = 0.0f, accB = 0.0f;
            for (int32_t t = 0; t < SincKernelBank::TAPS64; ++t) {
                float s = src[t];
                accA += s * kA[t];
                accB += s * kB[t];
            }
            return accA * (1.0f - pf) + accB * pf;
        }
        float accA = 0.0f, accB = 0.0f;
        for (int32_t t = 0; t < SincKernelBank::TAPS64; ++t) {
            int32_t si = idx + (t - (SincKernelBank::HALF64 - 1));
            int32_t clamped = (si < minFrame) ? minFrame : ((si >= maxFrameExcl) ? (maxFrameExcl - 1) : si);
            float s = buffer[clamped];
            accA += s * kA[t];
            accB += s * kB[t];
        }
        return accA * (1.0f - pf) + accB * pf;
    }

    // RESAMPLE_SINC512 (512-point windowed Sinc)
    const float* kA = bank.k512[p0];
    const float* kB = bank.k512[p1];
    if (idx - (SincKernelBank::HALF512 - 1) >= minFrame && idx + SincKernelBank::HALF512 < maxFrameExcl) {
        const float* src = buffer + (idx - (SincKernelBank::HALF512 - 1));
        float accA = 0.0f, accB = 0.0f;
        for (int32_t t = 0; t < SincKernelBank::TAPS512; ++t) {
            float s = src[t];
            accA += s * kA[t];
            accB += s * kB[t];
        }
        return accA * (1.0f - pf) + accB * pf;
    }
    float accA = 0.0f, accB = 0.0f;
    for (int32_t t = 0; t < SincKernelBank::TAPS512; ++t) {
        int32_t si = idx + (t - (SincKernelBank::HALF512 - 1));
        int32_t clamped = (si < minFrame) ? minFrame : ((si >= maxFrameExcl) ? (maxFrameExcl - 1) : si);
        float s = buffer[clamped];
        accA += s * kA[t];
        accB += s * kB[t];
    }
    return accA * (1.0f - pf) + accB * pf;
}

// =============================================================================
// Stereo Biquad Filter (RBJ Cookbook) for 3-Band Parametric EQ
// =============================================================================
struct StereoBiquad {
    float b0{1.0f}, b1{0.0f}, b2{0.0f};
    float a1{0.0f}, a2{0.0f};
    float z1L{0.0f}, z2L{0.0f};
    float z1R{0.0f}, z2R{0.0f};

    void resetState() noexcept {
        z1L = z2L = z1R = z2R = 0.0f;
    }

    void setIdentity() noexcept {
        b0 = 1.0f; b1 = 0.0f; b2 = 0.0f;
        a1 = 0.0f; a2 = 0.0f;
    }

    void configureLowShelf(float freq, float gainDb, float q, float sampleRate) noexcept {
        if (std::abs(gainDb) < 0.05f) {
            setIdentity();
            return;
        }
        float f = clampFloat(freq, 20.0f, sampleRate * 0.45f);
        float A = std::pow(10.0f, gainDb * 0.025f);
        float w0 = 2.0f * kPi * f / sampleRate;
        float cosW = std::cos(w0);
        float sinW = std::sin(w0);
        float alpha = sinW / (2.0f * clampFloat(q, 0.3f, 4.0f));
        float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        float nb0 = A * ((A + 1.0f) - (A - 1.0f) * cosW + twoSqrtAAlpha);
        float nb1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW);
        float nb2 = A * ((A + 1.0f) - (A - 1.0f) * cosW - twoSqrtAAlpha);
        float na0 = (A + 1.0f) + (A - 1.0f) * cosW + twoSqrtAAlpha;
        float na1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosW);
        float na2 = (A + 1.0f) + (A - 1.0f) * cosW - twoSqrtAAlpha;

        float invA0 = 1.0f / std::max(1e-6f, na0);
        b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
        a1 = na1 * invA0; a2 = na2 * invA0;
    }

    void configurePeaking(float freq, float gainDb, float q, float sampleRate) noexcept {
        if (std::abs(gainDb) < 0.05f) {
            setIdentity();
            return;
        }
        float f = clampFloat(freq, 20.0f, sampleRate * 0.45f);
        float A = std::pow(10.0f, gainDb * 0.025f);
        float w0 = 2.0f * kPi * f / sampleRate;
        float cosW = std::cos(w0);
        float sinW = std::sin(w0);
        float alpha = sinW / (2.0f * clampFloat(q, 0.3f, 16.0f));

        float nb0 = 1.0f + alpha * A;
        float nb1 = -2.0f * cosW;
        float nb2 = 1.0f - alpha * A;
        float na0 = 1.0f + alpha / A;
        float na1 = -2.0f * cosW;
        float na2 = 1.0f - alpha / A;

        float invA0 = 1.0f / std::max(1e-6f, na0);
        b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
        a1 = na1 * invA0; a2 = na2 * invA0;
    }

    void configureHighShelf(float freq, float gainDb, float q, float sampleRate) noexcept {
        if (std::abs(gainDb) < 0.05f) {
            setIdentity();
            return;
        }
        float f = clampFloat(freq, 20.0f, sampleRate * 0.45f);
        float A = std::pow(10.0f, gainDb * 0.025f);
        float w0 = 2.0f * kPi * f / sampleRate;
        float cosW = std::cos(w0);
        float sinW = std::sin(w0);
        float alpha = sinW / (2.0f * clampFloat(q, 0.3f, 4.0f));
        float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;

        float nb0 = A * ((A + 1.0f) + (A - 1.0f) * cosW + twoSqrtAAlpha);
        float nb1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW);
        float nb2 = A * ((A + 1.0f) + (A - 1.0f) * cosW - twoSqrtAAlpha);
        float na0 = (A + 1.0f) - (A - 1.0f) * cosW + twoSqrtAAlpha;
        float na1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosW);
        float na2 = (A + 1.0f) - (A - 1.0f) * cosW - twoSqrtAAlpha;

        float invA0 = 1.0f / std::max(1e-6f, na0);
        b0 = nb0 * invA0; b1 = nb1 * invA0; b2 = nb2 * invA0;
        a1 = na1 * invA0; a2 = na2 * invA0;
    }

    inline void processSample(float& inL, float& inR) noexcept {
        float outL = b0 * inL + z1L;
        z1L = sanitizeFloat(b1 * inL - a1 * outL + z2L);
        z2L = sanitizeFloat(b2 * inL - a2 * outL);
        inL = outL;

        float outR = b0 * inR + z1R;
        z1R = sanitizeFloat(b1 * inR - a1 * outR + z2R);
        z2R = sanitizeFloat(b2 * inR - a2 * outR);
        inR = outR;
    }
};

// =============================================================================
// 3-Band Parametric EQ (Used Per-Pad AND as Mixer EQ3 Plugin)
// =============================================================================
struct PadEqParams {
    std::atomic<uint8_t> enabled{1};
    std::atomic<float> lowFreq{100.0f};
    std::atomic<float> lowGainDb{0.0f};
    std::atomic<float> midFreq{1000.0f};
    std::atomic<float> midGainDb{0.0f};
    std::atomic<float> midQ{1.4f};
    std::atomic<float> highFreq{6500.0f};
    std::atomic<float> highGainDb{0.0f};

    // Per-band Dynamic EQ & Mask EQ (Resonance Suppressor)
    std::atomic<uint8_t> lowDynamic{0};
    std::atomic<float> lowDynThresholdDb{-18.0f};
    std::atomic<float> lowDynRangeDb{-6.0f};
    std::atomic<uint8_t> lowMask{0};
    std::atomic<float> lowMaskSens{0.45f};

    std::atomic<uint8_t> midDynamic{0};
    std::atomic<float> midDynThresholdDb{-18.0f};
    std::atomic<float> midDynRangeDb{-6.0f};
    std::atomic<uint8_t> midMask{0};
    std::atomic<float> midMaskSens{0.45f};

    std::atomic<uint8_t> highDynamic{0};
    std::atomic<float> highDynThresholdDb{-18.0f};
    std::atomic<float> highDynRangeDb{-6.0f};
    std::atomic<uint8_t> highMask{0};
    std::atomic<float> highMaskSens{0.45f};

    // Lock-free live metering updated on audio thread, read by UI at 60fps
    std::atomic<float> liveDynGainDb[3]{};
    std::atomic<float> liveMaskCutDb[3]{};

    PadEqParams() noexcept {
        for (int i = 0; i < 3; ++i) {
            liveDynGainDb[i].store(0.0f, std::memory_order_relaxed);
            liveMaskCutDb[i].store(0.0f, std::memory_order_relaxed);
        }
    }
};

struct ThreeBandEqDsp {
    StereoBiquad lowShelf;
    StereoBiquad midBell;
    StereoBiquad highShelf;

    float sLowF{100.0f}, sLowG{0.0f};
    float sMidF{1000.0f}, sMidG{0.0f}, sMidQ{1.4f};
    float sHighF{6500.0f}, sHighG{0.0f};
    float sBypass{0.0f}; // 0 = enabled, 1 = bypassed

    // Zero-allocation 1-pole crossover detectors for Dynamic EQ & Mask EQ
    float splitLpLow{0.0f};
    float splitLpHigh{0.0f};
    float envRms[3]{0.0f, 0.0f, 0.0f};
    float envPeak[3]{0.0f, 0.0f, 0.0f};
    float envBroad{0.0f};
    float sDynDb[3]{0.0f, 0.0f, 0.0f};
    float sMaskDb[3]{0.0f, 0.0f, 0.0f};

    void reset() noexcept {
        lowShelf.resetState(); lowShelf.setIdentity();
        midBell.resetState(); midBell.setIdentity();
        highShelf.resetState(); highShelf.setIdentity();
        sLowF = 100.0f; sLowG = 0.0f;
        sMidF = 1000.0f; sMidG = 0.0f; sMidQ = 1.4f;
        sHighF = 6500.0f; sHighG = 0.0f;
        sBypass = 0.0f;
        splitLpLow = 0.0f;
        splitLpHigh = 0.0f;
        envBroad = 0.0f;
        for (int i = 0; i < 3; ++i) {
            envRms[i] = 0.0f;
            envPeak[i] = 0.0f;
            sDynDb[i] = 0.0f;
            sMaskDb[i] = 0.0f;
        }
    }

    inline void processBlock(float* buffer,
                             int32_t numFrames,
                             float tLowF, float tLowG,
                             float tMidF, float tMidG, float tMidQ,
                             float tHighF, float tHighG,
                             bool enabled,
                             float sampleRate,
                             PadEqParams* dynParams = nullptr) noexcept {
        float targetBypass = enabled ? 0.0f : 1.0f;
        float blockAlpha = clampFloat(static_cast<float>(numFrames) / (0.010f * sampleRate), 0.05f, 1.0f);

        sLowF  += (tLowF  - sLowF)  * blockAlpha;
        sLowG  += (tLowG  - sLowG)  * blockAlpha;
        sMidF  += (tMidF  - sMidF)  * blockAlpha;
        sMidG  += (tMidG  - sMidG)  * blockAlpha;
        sMidQ  += (tMidQ  - sMidQ)  * blockAlpha;
        sHighF += (tHighF - sHighF) * blockAlpha;
        sHighG += (tHighG - sHighG) * blockAlpha;
        sBypass += (targetBypass - sBypass) * blockAlpha;

        const bool anyDynOrMask = (dynParams != nullptr) && (
            dynParams->lowDynamic.load(std::memory_order_relaxed) != 0 ||
            dynParams->midDynamic.load(std::memory_order_relaxed) != 0 ||
            dynParams->highDynamic.load(std::memory_order_relaxed) != 0 ||
            dynParams->lowMask.load(std::memory_order_relaxed) != 0 ||
            dynParams->midMask.load(std::memory_order_relaxed) != 0 ||
            dynParams->highMask.load(std::memory_order_relaxed) != 0
        );

        float wet = 1.0f - sBypass;
        bool isFlat = !anyDynOrMask && (std::abs(sLowG) < 0.05f && std::abs(sMidG) < 0.05f && std::abs(sHighG) < 0.05f);
        if (wet < 0.001f || isFlat) {
            if (dynParams) {
                for (int b = 0; b < 3; ++b) {
                    sDynDb[b] *= 0.85f;
                    sMaskDb[b] *= 0.85f;
                    dynParams->liveDynGainDb[b].store(sDynDb[b], std::memory_order_relaxed);
                    dynParams->liveMaskCutDb[b].store(sMaskDb[b], std::memory_order_relaxed);
                }
            }
            return;
        }

        // Fast per-block Dynamic EQ & Mask EQ (resonance suppressor) energy detection
        float dynTarget[3]{0.0f, 0.0f, 0.0f};
        float maskTarget[3]{0.0f, 0.0f, 0.0f};
        if (anyDynOrMask && numFrames > 0) {
            const float cLow = clampFloat(2.0f * kPi * clampFloat(sLowF * 1.4f, 60.0f, 600.0f) / sampleRate, 0.002f, 0.45f);
            const float cHigh = clampFloat(2.0f * kPi * clampFloat(sHighF * 0.5f, 1200.0f, 8000.0f) / sampleRate, 0.02f, 0.85f);
            float sumSq[3]{0.0f, 0.0f, 0.0f};
            float peakB[3]{0.0f, 0.0f, 0.0f};
            float broadSq = 0.0f;

            for (int32_t i = 0; i < numFrames; ++i) {
                const float mono = 0.5f * (buffer[i * 2] + buffer[i * 2 + 1]);
                splitLpLow = sanitizeFloat(splitLpLow + cLow * (mono - splitLpLow));
                splitLpHigh = sanitizeFloat(splitLpHigh + cHigh * (mono - splitLpHigh));
                const float bLow = splitLpLow;
                const float bMid = splitLpHigh - splitLpLow;
                const float bHigh = mono - splitLpHigh;

                const float a0 = std::abs(bLow);
                const float a1 = std::abs(bMid);
                const float a2 = std::abs(bHigh);
                sumSq[0] += bLow * bLow;
                sumSq[1] += bMid * bMid;
                sumSq[2] += bHigh * bHigh;
                if (a0 > peakB[0]) peakB[0] = a0;
                if (a1 > peakB[1]) peakB[1] = a1;
                if (a2 > peakB[2]) peakB[2] = a2;
                broadSq += mono * mono;
            }

            const float invN = 1.0f / static_cast<float>(numFrames);
            const float broadRms = std::sqrt(broadSq * invN + 1e-10f);
            envBroad += (broadRms - envBroad) * ((broadRms > envBroad) ? 0.55f : 0.14f);

            const bool dynOn[3]{
                dynParams->lowDynamic.load(std::memory_order_relaxed) != 0,
                dynParams->midDynamic.load(std::memory_order_relaxed) != 0,
                dynParams->highDynamic.load(std::memory_order_relaxed) != 0
            };
            const float dynThresh[3]{
                dynParams->lowDynThresholdDb.load(std::memory_order_relaxed),
                dynParams->midDynThresholdDb.load(std::memory_order_relaxed),
                dynParams->highDynThresholdDb.load(std::memory_order_relaxed)
            };
            const float dynRange[3]{
                dynParams->lowDynRangeDb.load(std::memory_order_relaxed),
                dynParams->midDynRangeDb.load(std::memory_order_relaxed),
                dynParams->highDynRangeDb.load(std::memory_order_relaxed)
            };
            const bool maskOn[3]{
                dynParams->lowMask.load(std::memory_order_relaxed) != 0,
                dynParams->midMask.load(std::memory_order_relaxed) != 0,
                dynParams->highMask.load(std::memory_order_relaxed) != 0
            };
            const float maskSens[3]{
                clampFloat(dynParams->lowMaskSens.load(std::memory_order_relaxed), 0.0f, 1.0f),
                clampFloat(dynParams->midMaskSens.load(std::memory_order_relaxed), 0.0f, 1.0f),
                clampFloat(dynParams->highMaskSens.load(std::memory_order_relaxed), 0.0f, 1.0f)
            };

            for (int b = 0; b < 3; ++b) {
                const float rms = std::sqrt(sumSq[b] * invN + 1e-10f);
                envRms[b] += (rms - envRms[b]) * ((rms > envRms[b]) ? 0.60f : 0.14f);
                envPeak[b] += (peakB[b] - envPeak[b]) * ((peakB[b] > envPeak[b]) ? 0.65f : 0.16f);

                if (dynOn[b]) {
                    const float levelDb = 20.0f * std::log10(std::max(1e-5f, envRms[b]));
                    const float overDb = levelDb - dynThresh[b];
                    if (overDb > 0.0f) {
                        const float ratio = clampFloat(overDb / 18.0f, 0.0f, 1.0f);
                        dynTarget[b] = dynRange[b] * ratio;
                    }
                }
                if (maskOn[b] && envBroad > 1e-4f) {
                    // Resonance ratio: how strongly this band spikes relative to RMS & broadband energy
                    const float crest = envPeak[b] / std::max(1e-4f, envRms[b]);
                    const float domRatio = envRms[b] / std::max(1e-4f, envBroad);
                    const float excess = std::max(0.0f, (crest - 1.35f) * 0.45f + (domRatio - 0.55f) * 1.15f);
                    maskTarget[b] = -clampFloat(excess * maskSens[b] * 14.0f, 0.0f, 12.0f * maskSens[b]);
                }

                // Smooth ballistic tracking (fast attack, musical release)
                const float aDyn = (std::abs(dynTarget[b]) > std::abs(sDynDb[b])) ? 0.55f : 0.16f;
                const float aMask = (maskTarget[b] < sMaskDb[b]) ? 0.55f : 0.16f;
                sDynDb[b] += (dynTarget[b] - sDynDb[b]) * aDyn;
                sMaskDb[b] += (maskTarget[b] - sMaskDb[b]) * aMask;
                if (std::abs(sDynDb[b]) < 0.01f) sDynDb[b] = 0.0f;
                if (std::abs(sMaskDb[b]) < 0.01f) sMaskDb[b] = 0.0f;
                dynParams->liveDynGainDb[b].store(sDynDb[b], std::memory_order_relaxed);
                dynParams->liveMaskCutDb[b].store(sMaskDb[b], std::memory_order_relaxed);
            }
        } else {
            for (int b = 0; b < 3; ++b) {
                sDynDb[b] *= 0.85f;
                sMaskDb[b] *= 0.85f;
                if (dynParams) {
                    dynParams->liveDynGainDb[b].store(sDynDb[b], std::memory_order_relaxed);
                    dynParams->liveMaskCutDb[b].store(sMaskDb[b], std::memory_order_relaxed);
                }
            }
        }

        const float effLowG = clampFloat(sLowG + sDynDb[0] + sMaskDb[0], -24.0f, 24.0f);
        const float effMidG = clampFloat(sMidG + sDynDb[1] + sMaskDb[1], -24.0f, 24.0f);
        const float effHighG = clampFloat(sHighG + sDynDb[2] + sMaskDb[2], -24.0f, 24.0f);

        lowShelf.configureLowShelf(sLowF, effLowG, 0.707f, sampleRate);
        midBell.configurePeaking(sMidF, effMidG, sMidQ, sampleRate);
        highShelf.configureHighShelf(sHighF, effHighG, 0.707f, sampleRate);

        for (int32_t i = 0; i < numFrames; ++i) {
            float dryL = buffer[i * 2];
            float dryR = buffer[i * 2 + 1];
            float wetL = dryL;
            float wetR = dryR;

            lowShelf.processSample(wetL, wetR);
            midBell.processSample(wetL, wetR);
            highShelf.processSample(wetL, wetR);

            buffer[i * 2]     = dryL * (1.0f - wet) + wetL * wet;
            buffer[i * 2 + 1] = dryR * (1.0f - wet) + wetR * wet;
        }
    }
};

// =============================================================================
// Compact Pooled DSP Modules for Mixer Channels
// =============================================================================
struct ChannelDelayPoolItem {
    float bufferL[CHAN_DELAY_SAMPLES];
    float bufferR[CHAN_DELAY_SAMPLES];
    int32_t writeIdx{0};
    float lpL{0.0f}, lpR{0.0f};
    float sTime{0.25f}, sFb{0.35f}, sTone{0.7f}, sWet{0.4f};

    void init() noexcept {
        std::fill(std::begin(bufferL), std::end(bufferL), 0.0f);
        std::fill(std::begin(bufferR), std::end(bufferR), 0.0f);
        writeIdx = 0;
        lpL = lpR = 0.0f;
        sTime = 0.25f; sFb = 0.35f; sTone = 0.7f; sWet = 0.4f;
    }

    inline void processBlock(float* buf, int32_t frames,
                             float pTime, float pFb, float pTone, float pWet,
                             float sr, float alpha) noexcept {
        for (int32_t i = 0; i < frames; ++i) {
            sTime += (pTime - sTime) * alpha;
            sFb   += (pFb   - sFb)   * alpha;
            sTone += (pTone - sTone) * alpha;
            sWet  += (pWet  - sWet)  * alpha;

            float delaySec = 0.01f + sTime * 0.47f; // 10ms .. 480ms
            float delaySamps = clampFloat(delaySec * sr, 1.0f, static_cast<float>(CHAN_DELAY_SAMPLES - 2));
            float fb = clampFloat(sFb * 0.85f, 0.0f, 0.85f);
            float toneCoeff = 0.08f + clampFloat(sTone, 0.0f, 1.0f) * 0.90f;

            float readPos = static_cast<float>(writeIdx) - delaySamps;
            if (readPos < 0.0f) readPos += static_cast<float>(CHAN_DELAY_SAMPLES);
            int32_t i0 = static_cast<int32_t>(readPos) % CHAN_DELAY_SAMPLES;
            int32_t i1 = (i0 + 1) % CHAN_DELAY_SAMPLES;
            float frac = readPos - std::floor(readPos);

            float dL = bufferL[i0] * (1.0f - frac) + bufferL[i1] * frac;
            float dR = bufferR[i0] * (1.0f - frac) + bufferR[i1] * frac;

            lpL = sanitizeFloat(lpL + (dL - lpL) * toneCoeff);
            lpR = sanitizeFloat(lpR + (dR - lpR) * toneCoeff);

            float inL = buf[i * 2];
            float inR = buf[i * 2 + 1];
            bufferL[writeIdx] = inL + lpL * fb;
            bufferR[writeIdx] = inR + lpR * fb;
            writeIdx = (writeIdx + 1) % CHAN_DELAY_SAMPLES;

            buf[i * 2]     = inL * (1.0f - sWet) + lpL * sWet;
            buf[i * 2 + 1] = inR * (1.0f - sWet) + lpR * sWet;
        }
    }
};

struct ChannelChorusPoolItem {
    float bufferL[CHAN_CHORUS_SAMPLES];
    float bufferR[CHAN_CHORUS_SAMPLES];
    int32_t writeIdx{0};
    float lfoPhase{0.0f};
    float sRate{0.25f}, sDepth{0.5f}, sFb{0.2f}, sWet{0.5f};

    void init() noexcept {
        std::fill(std::begin(bufferL), std::end(bufferL), 0.0f);
        std::fill(std::begin(bufferR), std::end(bufferR), 0.0f);
        writeIdx = 0;
        lfoPhase = 0.0f;
        sRate = 0.25f; sDepth = 0.5f; sFb = 0.2f; sWet = 0.5f;
    }

    inline void processBlock(float* buf, int32_t frames,
                             float pRate, float pDepth, float pFb, float pWet,
                             float sr, float alpha) noexcept {
        for (int32_t i = 0; i < frames; ++i) {
            sRate  += (pRate  - sRate)  * alpha;
            sDepth += (pDepth - sDepth) * alpha;
            sFb    += (pFb    - sFb)    * alpha;
            sWet   += (pWet   - sWet)   * alpha;

            float lfoHz = 0.1f + sRate * 4.9f;
            lfoPhase += lfoHz / sr;
            if (lfoPhase >= 1.0f) lfoPhase -= 1.0f;

            float modL = 0.5f * (1.0f + std::sin(2.0f * kPi * lfoPhase));
            float modR = 0.5f * (1.0f + std::sin(2.0f * kPi * (lfoPhase + 0.25f))); // quadrature stereo

            float baseDelaySamps = 0.006f * sr;
            float depthSamps = sDepth * (0.014f * sr);

            auto readInterp = [this](const float* b, float delaySamps) -> float {
                float r = static_cast<float>(writeIdx) - clampFloat(delaySamps, 1.0f, static_cast<float>(CHAN_CHORUS_SAMPLES - 2));
                if (r < 0.0f) r += static_cast<float>(CHAN_CHORUS_SAMPLES);
                int32_t i0 = static_cast<int32_t>(r) % CHAN_CHORUS_SAMPLES;
                int32_t i1 = (i0 + 1) % CHAN_CHORUS_SAMPLES;
                float frac = r - std::floor(r);
                return b[i0] * (1.0f - frac) + b[i1] * frac;
            };

            float cL = readInterp(bufferL, baseDelaySamps + modL * depthSamps);
            float cR = readInterp(bufferR, baseDelaySamps + modR * depthSamps);

            float inL = buf[i * 2];
            float inR = buf[i * 2 + 1];
            float fb = clampFloat(sFb * 0.6f, 0.0f, 0.6f);
            bufferL[writeIdx] = inL + cL * fb;
            bufferR[writeIdx] = inR + cR * fb;
            writeIdx = (writeIdx + 1) % CHAN_CHORUS_SAMPLES;

            buf[i * 2]     = inL * (1.0f - sWet) + cL * sWet;
            buf[i * 2 + 1] = inR * (1.0f - sWet) + cR * sWet;
        }
    }
};

// =============================================================================
// Sidechain Compressor (Broadband Duck + 4-Band Frequency Masking, Chilorex/Trackspacer style)
// =============================================================================
struct ZdfCrossoverLp {
    float s1L{0.0f}, s2L{0.0f};
    float s1R{0.0f}, s2R{0.0f};

    void reset() noexcept {
        s1L = s2L = s1R = s2R = 0.0f;
    }

    inline void split(float inL, float inR, float a1, float a2, float a3, float k,
                      float& lpL, float& hpL, float& lpR, float& hpR) noexcept {
        float v3L = inL - s2L;
        float v1L = a1 * s1L + a2 * v3L;
        float v2L = s2L + a2 * s1L + a3 * v3L;
        s1L = sanitizeFloat(2.0f * v1L - s1L);
        s2L = sanitizeFloat(2.0f * v2L - s2L);
        lpL = v2L;
        hpL = inL - k * v1L - v2L;

        float v3R = inR - s2R;
        float v1R = a1 * s1R + a2 * v3R;
        float v2R = s2R + a2 * s1R + a3 * v3R;
        s1R = sanitizeFloat(2.0f * v1R - s1R);
        s2R = sanitizeFloat(2.0f * v2R - s2R);
        lpR = v2R;
        hpR = inR - k * v1R - v2R;
    }
};

struct ChannelSidechainPoolItem {
    // 3 cascading crossovers => 4 exact-sum frequency bands:
    // Band 0 (<180Hz), Band 1 (180..900Hz), Band 2 (900..3600Hz), Band 3 (>3600Hz)
    ZdfCrossoverLp keyX1, keyX2, keyX3;
    ZdfCrossoverLp tgtX1, tgtX2, tgtX3;

    float broadEnv{0.0f};
    float bandEnv[4]{0.0f, 0.0f, 0.0f, 0.0f};

    float smoothThresh{0.45f};
    float smoothDepth{0.75f};
    float smoothAtt{0.15f};
    float smoothRel{0.35f};

    // Smoothed meter outputs [0..1] for UI telemetry
    float meterBroad{0.0f};
    float meterBands[4]{0.0f, 0.0f, 0.0f, 0.0f};

    // Cached crossover & envelope coefficients (skips tan/exp when params unchanged)
    float cachedSr{0.0f};
    float cachedAtt{-1.0f};
    float cachedRel{-1.0f};
    float a1_1{0.0f}, a2_1{0.0f}, a3_1{0.0f};
    float a1_2{0.0f}, a2_2{0.0f}, a3_2{0.0f};
    float a1_3{0.0f}, a2_3{0.0f}, a3_3{0.0f};
    float attCoeff{0.01f};
    float relCoeff{0.001f};

    void init() noexcept {
        keyX1.reset(); keyX2.reset(); keyX3.reset();
        tgtX1.reset(); tgtX2.reset(); tgtX3.reset();
        broadEnv = 0.0f;
        for (int b = 0; b < 4; ++b) {
            bandEnv[b] = 0.0f;
            meterBands[b] = 0.0f;
        }
        meterBroad = 0.0f;
        smoothThresh = 0.45f;
        smoothDepth = 0.75f;
        smoothAtt = 0.15f;
        smoothRel = 0.35f;
        cachedSr = 0.0f;
        cachedAtt = cachedRel = -1.0f;
    }

    inline void processBlock(float* tgtBuf,
                             const float* keyBuf,
                             bool hasKeySignal,
                             int32_t frames,
                             float pThresh,
                             float pDepth,
                             float pAtt,
                             float pRel,
                             float pMode,
                             float sr,
                             float alpha) noexcept {
        // Mode: <0.25 = DUCK (broadband), 0.25..0.75 = MASK (4-band spectral), >=0.75 = DUAL (both)
        const bool useBroadband = (pMode < 0.25f) || (pMode >= 0.75f);
        const bool useMasking   = (pMode >= 0.25f);

        constexpr float kCross = 1.41421356f;
        if (sr != cachedSr) {
            cachedSr = sr;
            cachedAtt = cachedRel = -1.0f;
            auto calcSvf = [sr, kCross](float fc, float& a1, float& a2, float& a3) noexcept {
                float f = clampFloat(fc, 20.0f, sr * 0.45f);
                float g = std::tan(kPi * f / sr);
                a1 = 1.0f / (1.0f + g * (g + kCross));
                a2 = g * a1;
                a3 = g * a2;
            };
            calcSvf(180.0f,  a1_1, a2_1, a3_1);
            calcSvf(900.0f,  a1_2, a2_2, a3_2);
            calcSvf(3600.0f, a1_3, a2_3, a3_3);
        }

        if (std::abs(pAtt - cachedAtt) > 1e-4f) {
            cachedAtt = pAtt;
            float attMs = 1.0f + clampFloat(pAtt, 0.0f, 1.0f) * 79.0f;
            attCoeff = 1.0f - std::exp(-1.0f / (0.001f * attMs * sr));
        }
        if (std::abs(pRel - cachedRel) > 1e-4f) {
            cachedRel = pRel;
            float relMs = 15.0f + clampFloat(pRel, 0.0f, 1.0f) * 585.0f;
            relCoeff = 1.0f - std::exp(-1.0f / (0.001f * relMs * sr));
        }

        float maxBlockGrBroad = 0.0f;
        float maxBlockGrBand[4]{0.0f, 0.0f, 0.0f, 0.0f};

        for (int32_t i = 0; i < frames; ++i) {
            smoothThresh += (pThresh - smoothThresh) * alpha;
            smoothDepth  += (pDepth  - smoothDepth)  * alpha;

            // Threshold linear (-48 dB at p=1.0 -> sensitive, -2 dB at p=0.0 -> insensitive)
            // Interpret pThresh intuitively as SENSITIVITY / THRESH: higher pThresh = triggers easier!
            float threshDb = -2.0f - clampFloat(smoothThresh, 0.0f, 1.0f) * 42.0f; // -2dB .. -44dB
            float threshLin = std::pow(10.0f, threshDb * 0.05f);
            float depth = clampFloat(smoothDepth, 0.0f, 1.0f);

            float kL = hasKeySignal ? keyBuf[i * 2] : 0.0f;
            float kR = hasKeySignal ? keyBuf[i * 2 + 1] : 0.0f;
            float kPeak = std::max(std::abs(kL), std::abs(kR));

            // 1. Broadband Key Envelope
            float cBroad = (kPeak > broadEnv) ? attCoeff : relCoeff;
            broadEnv = sanitizeFloat(broadEnv + (kPeak - broadEnv) * cBroad);

            float grBroad = 0.0f;
            if (useBroadband && broadEnv > threshLin) {
                float over = (broadEnv - threshLin) / std::max(0.01f, broadEnv + threshLin * 0.25f);
                grBroad = clampFloat(over * 1.6f * depth, 0.0f, 0.96f * depth);
            }

            float inL = tgtBuf[i * 2];
            float inR = tgtBuf[i * 2 + 1];

            if (useMasking) {
                // Split Key into 4 bands
                float kb0L, khi1L, kb0R, khi1R;
                keyX1.split(kL, kR, a1_1, a2_1, a3_1, kCross, kb0L, khi1L, kb0R, khi1R);
                float kb1L, khi2L, kb1R, khi2R;
                keyX2.split(khi1L, khi1R, a1_2, a2_2, a3_2, kCross, kb1L, khi2L, kb1R, khi2R);
                float kb2L, kb3L, kb2R, kb3R;
                keyX3.split(khi2L, khi2R, a1_3, a2_3, a3_3, kCross, kb2L, kb3L, kb2R, kb3R);

                // Split Target into identical 4 bands (flat unity sum!)
                float tb0L, thi1L, tb0R, thi1R;
                tgtX1.split(inL, inR, a1_1, a2_1, a3_1, kCross, tb0L, thi1L, tb0R, thi1R);
                float tb1L, thi2L, tb1R, thi2R;
                tgtX2.split(thi1L, thi1R, a1_2, a2_2, a3_2, kCross, tb1L, thi2L, tb1R, thi2R);
                float tb2L, tb3L, tb2R, tb3R;
                tgtX3.split(thi2L, thi2R, a1_3, a2_3, a3_3, kCross, tb2L, tb3L, tb2R, tb3R);

                float kBandPeak[4] = {
                    std::max(std::abs(kb0L), std::abs(kb0R)),
                    std::max(std::abs(kb1L), std::abs(kb1R)),
                    std::max(std::abs(kb2L), std::abs(kb2R)),
                    std::max(std::abs(kb3L), std::abs(kb3R))
                };

                // Slight spectral tilt sensitivity (high bands have less raw amplitude than sub)
                const float bandSens[4] = { 1.0f, 1.35f, 1.65f, 2.0f };
                float gBand[4];
                for (int b = 0; b < 4; ++b) {
                    float kp = kBandPeak[b] * bandSens[b];
                    float cb = (kp > bandEnv[b]) ? attCoeff : relCoeff;
                    bandEnv[b] = sanitizeFloat(bandEnv[b] + (kp - bandEnv[b]) * cb);

                    float grB = 0.0f;
                    if (bandEnv[b] > threshLin) {
                        float over = (bandEnv[b] - threshLin) / std::max(0.01f, bandEnv[b] + threshLin * 0.25f);
                        grB = clampFloat(over * 1.75f * depth, 0.0f, 0.96f * depth);
                    }
                    if (pMode >= 0.75f) {
                        // DUAL mode: combine broadband + spectral carve
                        float combined = 1.0f - (1.0f - grBroad * 0.55f) * (1.0f - grB * 0.75f);
                        grB = clampFloat(combined, 0.0f, 0.96f);
                    }
                    if (grB > maxBlockGrBand[b]) maxBlockGrBand[b] = grB;
                    gBand[b] = 1.0f - grB;
                }

                float outL = tb0L * gBand[0] + tb1L * gBand[1] + tb2L * gBand[2] + tb3L * gBand[3];
                float outR = tb0R * gBand[0] + tb1R * gBand[1] + tb2R * gBand[2] + tb3R * gBand[3];
                tgtBuf[i * 2]     = outL;
                tgtBuf[i * 2 + 1] = outR;

                float avgB = (maxBlockGrBand[0] + maxBlockGrBand[1] + maxBlockGrBand[2] + maxBlockGrBand[3]) * 0.25f;
                if (avgB > maxBlockGrBroad) maxBlockGrBroad = avgB;
            } else {
                // Pure Broadband DUCK mode
                float g = 1.0f - grBroad;
                tgtBuf[i * 2]     = inL * g;
                tgtBuf[i * 2 + 1] = inR * g;
                if (grBroad > maxBlockGrBroad) maxBlockGrBroad = grBroad;
                for (int b = 0; b < 4; ++b) {
                    if (grBroad > maxBlockGrBand[b]) maxBlockGrBand[b] = grBroad;
                }
            }
        }

        meterBroad = std::max(maxBlockGrBroad, meterBroad * 0.85f);
        for (int b = 0; b < 4; ++b) {
            meterBands[b] = std::max(maxBlockGrBand[b], meterBands[b] * 0.85f);
        }
    }
};

// =============================================================================
// Pro EQ 4V (FabFilter Pro-Q 3 style 4-Band Mid/Side Parametric EQ + Resonance Suppressor)
// =============================================================================
struct ProEqBiquad {
    float b0{1.0f}, b1{0.0f}, b2{0.0f}, a1{0.0f}, a2{0.0f};
    float z1{0.0f}, z2{0.0f};

    void reset() noexcept { z1 = z2 = 0.0f; }

    inline float process(float x) noexcept {
        float y = b0 * x + z1;
        z1 = sanitizeFloat(b1 * x - a1 * y + z2);
        z2 = sanitizeFloat(b2 * x - a2 * y);
        return y;
    }

    void setCoeffs(int shape, float freqHz, float gainDb, float qVal, float sr) noexcept {
        const float fc = clampFloat(freqHz, 20.0f, sr * 0.45f);
        const float q = clampFloat(qVal, 0.25f, 12.0f);
        const float w0 = 2.0f * kPi * fc / sr;
        const float cosW = std::cos(w0);
        const float sinW = std::sin(w0);
        const float alpha = sinW / (2.0f * q);
        const float A = std::pow(10.0f, clampFloat(gainDb, -24.0f, 24.0f) * 0.025f); // 10^(dB/40)

        float nb0 = 1.0f, nb1 = 0.0f, nb2 = 0.0f, na0 = 1.0f, na1 = 0.0f, na2 = 0.0f;
        switch (shape) {
            case 1: { // Low Shelf
                const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
                nb0 = A * ((A + 1.0f) - (A - 1.0f) * cosW + twoSqrtAAlpha);
                nb1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW);
                nb2 = A * ((A + 1.0f) - (A - 1.0f) * cosW - twoSqrtAAlpha);
                na0 = (A + 1.0f) + (A - 1.0f) * cosW + twoSqrtAAlpha;
                na1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosW);
                na2 = (A + 1.0f) + (A - 1.0f) * cosW - twoSqrtAAlpha;
                break;
            }
            case 2: { // High Shelf
                const float twoSqrtAAlpha = 2.0f * std::sqrt(A) * alpha;
                nb0 = A * ((A + 1.0f) + (A - 1.0f) * cosW + twoSqrtAAlpha);
                nb1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW);
                nb2 = A * ((A + 1.0f) + (A - 1.0f) * cosW - twoSqrtAAlpha);
                na0 = (A + 1.0f) - (A - 1.0f) * cosW + twoSqrtAAlpha;
                na1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosW);
                na2 = (A + 1.0f) - (A - 1.0f) * cosW - twoSqrtAAlpha;
                break;
            }
            case 3: { // High-Pass Cut (12dB/oct)
                nb0 = (1.0f + cosW) * 0.5f;
                nb1 = -(1.0f + cosW);
                nb2 = (1.0f + cosW) * 0.5f;
                na0 = 1.0f + alpha;
                na1 = -2.0f * cosW;
                na2 = 1.0f - alpha;
                break;
            }
            case 4: { // Low-Pass Cut (12dB/oct)
                nb0 = (1.0f - cosW) * 0.5f;
                nb1 = 1.0f - cosW;
                nb2 = (1.0f - cosW) * 0.5f;
                na0 = 1.0f + alpha;
                na1 = -2.0f * cosW;
                na2 = 1.0f - alpha;
                break;
            }
            case 0: // Bell (Peaking)
            default: {
                nb0 = 1.0f + alpha * A;
                nb1 = -2.0f * cosW;
                nb2 = 1.0f - alpha * A;
                na0 = 1.0f + alpha / A;
                na1 = -2.0f * cosW;
                na2 = 1.0f - alpha / A;
                break;
            }
        }
        const float invA0 = 1.0f / std::max(1e-6f, na0);
        b0 = nb0 * invA0;
        b1 = nb1 * invA0;
        b2 = nb2 * invA0;
        a1 = na1 * invA0;
        a2 = na2 * invA0;
    }
};

struct ProEq4vPoolItem {
    // 4 parametric bands, processed in Mid/Side domain
    ProEqBiquad bandMid[4];
    ProEqBiquad bandSide[4];

    // 6-band dynamic Resonance Suppressor (Soothe / Pro-Q spectral tamer)
    static constexpr int RES_BANDS = 6;
    static constexpr float kResFreqs[RES_BANDS] = { 160.0f, 380.0f, 900.0f, 2100.0f, 4400.0f, 8200.0f };
    ProEqBiquad resDetectM[RES_BANDS];
    ProEqBiquad resCutM[RES_BANDS];
    ProEqBiquad resCutS[RES_BANDS];
    float resEnv[RES_BANDS]{};
    float resCutDb[RES_BANDS]{};
    float avgEnergyEnv{0.0f};
    float smoothOutGain{1.0f};

    // Live UI telemetry atomics (read lock-free by readMixerEqTelemetry)
    std::atomic<float> liveResCutDb[RES_BANDS];
    std::atomic<float> liveMidRms{0.0f};
    std::atomic<float> liveSideRms{0.0f};
    std::atomic<float> liveTotalSupDb{0.0f};

    // Dirty-parameter caches (skips pow/cos/sin/exp when parameters are static)
    float cachedSr{0.0f};
    float cachedBandF[4]{-1.0f, -1.0f, -1.0f, -1.0f};
    float cachedBandG[4]{-1.0f, -1.0f, -1.0f, -1.0f};
    float cachedBandQ[4]{-1.0f, -1.0f, -1.0f, -1.0f};
    float cachedBandSh[4]{-1.0f, -1.0f, -1.0f, -1.0f};
    float cachedResSens{-1.0f};
    float cachedResCutDb[RES_BANDS]{};
    float cachedOutParam{-1.0f};
    float cachedOutGainLin{1.0f};
    float cachedResQ{4.5f};
    float cachedAttC{0.005f};
    float cachedRelC{0.0005f};

    void init() noexcept {
        for (int b = 0; b < 4; ++b) {
            bandMid[b].reset();
            bandSide[b].reset();
            cachedBandF[b] = cachedBandG[b] = cachedBandQ[b] = cachedBandSh[b] = -1.0f;
        }
        for (int r = 0; r < RES_BANDS; ++r) {
            resDetectM[r].reset();
            resCutM[r].reset();
            resCutS[r].reset();
            resEnv[r] = 0.0f;
            resCutDb[r] = 0.0f;
            cachedResCutDb[r] = 99.0f;
            liveResCutDb[r].store(0.0f, std::memory_order_relaxed);
        }
        avgEnergyEnv = 0.0f;
        smoothOutGain = 1.0f;
        cachedSr = 0.0f;
        cachedResSens = cachedOutParam = -1.0f;
        cachedOutGainLin = 1.0f;
        liveMidRms.store(0.0f, std::memory_order_relaxed);
        liveSideRms.store(0.0f, std::memory_order_relaxed);
        liveTotalSupDb.store(0.0f, std::memory_order_relaxed);
    }

    inline void processBlock(float* buf,
                             int32_t frames,
                             const std::atomic<float>* params,
                             float sr) noexcept {
        const bool srDirty = (sr != cachedSr);
        if (srDirty) {
            cachedSr = sr;
            cachedAttC = 1.0f - std::exp(-1.0f / (0.005f * sr));
            cachedRelC = 1.0f - std::exp(-1.0f / (0.075f * sr));
            cachedResSens = -1.0f;
        }

        // Unpack 4 parametric bands with dirty-flag coefficient cache
        int msMode[4];
        for (int b = 0; b < 4; ++b) {
            const float fNorm = params[b * 4 + 0].load(std::memory_order_relaxed);
            const float gNorm = params[b * 4 + 1].load(std::memory_order_relaxed);
            const float qNorm = params[b * 4 + 2].load(std::memory_order_relaxed);
            const float msNorm = params[b * 4 + 3].load(std::memory_order_relaxed);
            const float shNorm = params[16 + b].load(std::memory_order_relaxed);
            msMode[b] = (msNorm < 0.25f) ? 0 : ((msNorm < 0.75f) ? 1 : 2);

            if (srDirty ||
                std::abs(fNorm - cachedBandF[b]) > 1e-4f ||
                std::abs(gNorm - cachedBandG[b]) > 1e-4f ||
                std::abs(qNorm - cachedBandQ[b]) > 1e-4f ||
                std::abs(shNorm - cachedBandSh[b]) > 1e-4f) {
                cachedBandF[b] = fNorm;
                cachedBandG[b] = gNorm;
                cachedBandQ[b] = qNorm;
                cachedBandSh[b] = shNorm;

                const float freqHz = 20.0f * std::pow(1000.0f, clampFloat(fNorm, 0.0f, 1.0f));
                const float gainDb = (clampFloat(gNorm, 0.0f, 1.0f) - 0.5f) * 36.0f;
                const float qVal = 0.30f * std::pow(33.333f, clampFloat(qNorm, 0.0f, 1.0f));
                int shape = 0;
                if (shNorm < 0.17f) shape = 0;
                else if (shNorm < 0.50f) shape = 1;
                else if (shNorm < 0.83f) shape = 2;
                else shape = (b < 2) ? 3 : 4;

                bandMid[b].setCoeffs(shape, freqHz, gainDb, qVal, sr);
                bandSide[b].setCoeffs(shape, freqHz, gainDb, qVal, sr);
            }
        }

        const float resAmt = clampFloat(params[20].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float resSens = clampFloat(params[21].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float outParam = clampFloat(params[22].load(std::memory_order_relaxed), 0.0f, 1.0f);
        if (std::abs(outParam - cachedOutParam) > 1e-4f) {
            cachedOutParam = outParam;
            const float outGainDb = (outParam - 0.5f) * 24.0f;
            cachedOutGainLin = std::pow(10.0f, outGainDb * 0.05f);
        }
        const float targetOutGain = cachedOutGainLin;
        const float monNorm = params[23].load(std::memory_order_relaxed);
        const int monMode = (monNorm < 0.25f) ? 0 : ((monNorm < 0.75f) ? 1 : 2);

        const float attC = cachedAttC;
        const float relC = cachedRelC;
        const bool resDetDirty = srDirty || (std::abs(resSens - cachedResSens) > 1e-4f);
        if (resDetDirty) {
            cachedResSens = resSens;
            cachedResQ = 3.2f + resSens * 4.5f;
        }
        const float resQ = cachedResQ;
        for (int r = 0; r < RES_BANDS; ++r) {
            const float fc = clampFloat(kResFreqs[r], 40.0f, sr * 0.44f);
            if (resDetDirty) {
                const float w0 = 2.0f * kPi * fc / sr;
                const float cosW = std::cos(w0);
                const float sinW = std::sin(w0);
                const float alphaD = sinW / (2.0f * resQ);
                const float invA0 = 1.0f / (1.0f + alphaD);
                resDetectM[r].b0 = alphaD * invA0;
                resDetectM[r].b1 = 0.0f;
                resDetectM[r].b2 = -alphaD * invA0;
                resDetectM[r].a1 = (-2.0f * cosW) * invA0;
                resDetectM[r].a2 = (1.0f - alphaD) * invA0;
            }
            if (resDetDirty || std::abs(resCutDb[r] - cachedResCutDb[r]) > 0.02f) {
                cachedResCutDb[r] = resCutDb[r];
                resCutM[r].setCoeffs(0, fc, resCutDb[r], resQ * 0.9f, sr);
                resCutS[r].setCoeffs(0, fc, resCutDb[r], resQ * 0.9f, sr);
            }
        }

        constexpr float kSqrt2Inv = 0.70710678f;
        float midSqSum = 0.0f;
        float sideSqSum = 0.0f;
        float blockResPeak[RES_BANDS]{};

        for (int32_t i = 0; i < frames; ++i) {
            const float inL = buf[i * 2];
            const float inR = buf[i * 2 + 1];
            float m = (inL + inR) * kSqrt2Inv;
            float s = (inL - inR) * kSqrt2Inv;

            // 1. 4-Band M/S Parametric EQ
            for (int b = 0; b < 4; ++b) {
                if (msMode[b] == 0) {
                    m = bandMid[b].process(m);
                    s = bandSide[b].process(s);
                } else if (msMode[b] == 1) {
                    m = bandMid[b].process(m);
                } else {
                    s = bandSide[b].process(s);
                }
            }

            // 2. Dynamic Spectral Resonance Suppression
            const float sigAbs = std::max(std::abs(m), std::abs(s) * 0.8f);
            avgEnergyEnv = sanitizeFloat(avgEnergyEnv + (sigAbs - avgEnergyEnv) * ((sigAbs > avgEnergyEnv) ? attC : relC));
            if (resAmt > 0.005f) {
                for (int r = 0; r < RES_BANDS; ++r) {
                    const float det = std::abs(resDetectM[r].process(m));
                    const float c = (det > resEnv[r]) ? attC : relC;
                    resEnv[r] = sanitizeFloat(resEnv[r] + (det - resEnv[r]) * c);
                    if (resEnv[r] > blockResPeak[r]) blockResPeak[r] = resEnv[r];
                    m = resCutM[r].process(m);
                    s = resCutS[r].process(s);
                }
            }

            midSqSum += m * m;
            sideSqSum += s * s;

            smoothOutGain += (targetOutGain - smoothOutGain) * 0.002f;
            float outL, outR;
            if (monMode == 1) { // MID solo audition
                outL = m * smoothOutGain;
                outR = m * smoothOutGain;
            } else if (monMode == 2) { // SIDE solo audition
                outL = s * smoothOutGain;
                outR = -s * smoothOutGain;
            } else {
                outL = (m + s) * kSqrt2Inv * smoothOutGain;
                outR = (m - s) * kSqrt2Inv * smoothOutGain;
            }
            buf[i * 2] = sanitizeFloat(outL);
            buf[i * 2 + 1] = sanitizeFloat(outR);
        }

        // Compute dynamic cut dB for next block & telemetry (negative dB dips on FFT!)
        const float refFloor = std::max(0.015f, avgEnergyEnv * (0.62f - resSens * 0.34f));
        float maxCut = 0.0f;
        for (int r = 0; r < RES_BANDS; ++r) {
            float targetDb = 0.0f;
            if (resAmt > 0.005f && blockResPeak[r] > refFloor) {
                const float excess = (blockResPeak[r] - refFloor) / std::max(0.02f, refFloor);
                targetDb = -clampFloat(excess * 7.5f * resAmt, 0.0f, 12.0f * resAmt);
            }
            resCutDb[r] += (targetDb - resCutDb[r]) * 0.35f;
            if (std::abs(resCutDb[r]) < 0.05f) resCutDb[r] = 0.0f;
            liveResCutDb[r].store(resCutDb[r], std::memory_order_relaxed);
            if (-resCutDb[r] > maxCut) maxCut = -resCutDb[r];
        }

        const float invF = (frames > 0) ? (1.0f / static_cast<float>(frames)) : 0.0f;
        const float midRms = std::sqrt(midSqSum * invF);
        const float sideRms = std::sqrt(sideSqSum * invF);
        const float pm = liveMidRms.load(std::memory_order_relaxed);
        const float ps = liveSideRms.load(std::memory_order_relaxed);
        liveMidRms.store(std::max(midRms, pm * 0.85f), std::memory_order_relaxed);
        liveSideRms.store(std::max(sideRms, ps * 0.85f), std::memory_order_relaxed);
        liveTotalSupDb.store(maxCut, std::memory_order_relaxed);
    }
};

// =============================================================================
// Xfer Records OTT-Inspired 3-Band Upward/Downward Multiband Compressor
// Crossovers: 88 Hz (Low/Mid), 2500 Hz (Mid/High) using cached ZDF filters
// =============================================================================
struct OttPoolItem {
    ZdfCrossoverLp xLow;  // 88 Hz
    ZdfCrossoverLp xHigh; // 2500 Hz

    float env[3]{0.0f, 0.0f, 0.0f};
    float smoothGain[3]{1.0f, 1.0f, 1.0f};

    // Cached crossover & time coefficients
    float cachedSr{0.0f};
    float cachedTime{-1.0f};
    float a1L{0.0f}, a2L{0.0f}, a3L{0.0f};
    float a1H{0.0f}, a2H{0.0f}, a3H{0.0f};
    float attC[3]{0.01f, 0.02f, 0.03f};
    float relC[3]{0.001f, 0.0015f, 0.002f};

    // Cached gains
    float cachedIn{-1.0f}, inGainLin{1.0f};
    float cachedOut{-1.0f}, outGainLin{1.0f};
    float cachedBG[3]{-1.0f, -1.0f, -1.0f}, bGainLin[3]{1.0f, 1.0f, 1.0f};

    // Lock-free 9-float telemetry for Xfer-style popup visualizer
    std::atomic<float> meterPre[3];
    std::atomic<float> meterPost[3];
    std::atomic<float> meterDelta[3]; // signed: +upward boost, -downward cut (-1..+1)

    void init() noexcept {
        xLow.reset();
        xHigh.reset();
        for (int b = 0; b < 3; ++b) {
            env[b] = 0.0f;
            smoothGain[b] = 1.0f;
            cachedBG[b] = -1.0f;
            bGainLin[b] = 1.0f;
            meterPre[b].store(0.0f, std::memory_order_relaxed);
            meterPost[b].store(0.0f, std::memory_order_relaxed);
            meterDelta[b].store(0.0f, std::memory_order_relaxed);
        }
        cachedSr = 0.0f;
        cachedTime = cachedIn = cachedOut = -1.0f;
        inGainLin = outGainLin = 1.0f;
    }

    inline void processBlock(float* buf,
                             int32_t frames,
                             const std::atomic<float>* params,
                             float sr) noexcept {
        // Param layout:
        // 0=DEPTH, 1=TIME, 2=IN_GAIN, 3=OUT_GAIN, 4=UPWD, 5=DNWD,
        // 6..8=L/M/H GAIN, 9..11=L/M/H THRESH, 12..14=L/M/H UP/DN BIAS
        const float depth = clampFloat(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float timeNorm = clampFloat(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float inNorm = clampFloat(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float outNorm = clampFloat(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float upAmt = clampFloat(params[4].load(std::memory_order_relaxed), 0.0f, 1.0f) * 2.0f;   // 0..200%
        const float dnAmt = clampFloat(params[5].load(std::memory_order_relaxed), 0.0f, 1.0f) * 2.0f;   // 0..200%

        constexpr float kCross = 1.41421356f;
        const bool srDirty = (sr != cachedSr);
        if (srDirty) {
            cachedSr = sr;
            cachedTime = -1.0f;
            auto calcSvf = [sr, kCross](float fc, float& a1, float& a2, float& a3) noexcept {
                const float g = std::tan(kPi * clampFloat(fc, 20.0f, sr * 0.45f) / sr);
                a1 = 1.0f / (1.0f + g * (g + kCross));
                a2 = g * a1;
                a3 = g * a2;
            };
            calcSvf(88.0f, a1L, a2L, a3L);
            calcSvf(2500.0f, a1H, a2H, a3H);
        }

        if (std::abs(timeNorm - cachedTime) > 1e-4f) {
            cachedTime = timeNorm;
            const float timeMult = 0.1f * std::pow(100.0f, timeNorm); // 10% .. 1000%
            const float baseAttMs[3] = { 18.0f, 10.0f, 5.5f };
            const float baseRelMs[3] = { 210.0f, 145.0f, 95.0f };
            for (int b = 0; b < 3; ++b) {
                attC[b] = 1.0f - std::exp(-1.0f / (0.001f * std::max(0.8f, baseAttMs[b] * timeMult) * sr));
                relC[b] = 1.0f - std::exp(-1.0f / (0.001f * std::max(6.0f, baseRelMs[b] * timeMult) * sr));
            }
        }

        if (std::abs(inNorm - cachedIn) > 1e-4f) {
            cachedIn = inNorm;
            inGainLin = std::pow(10.0f, ((inNorm - 0.5f) * 36.0f) * 0.05f);
        }
        if (std::abs(outNorm - cachedOut) > 1e-4f) {
            cachedOut = outNorm;
            outGainLin = std::pow(10.0f, ((outNorm - 0.5f) * 36.0f) * 0.05f);
        }

        float thrShift[3];
        float bias[3];
        for (int b = 0; b < 3; ++b) {
            const float bg = clampFloat(params[6 + b].load(std::memory_order_relaxed), 0.0f, 1.0f);
            if (std::abs(bg - cachedBG[b]) > 1e-4f) {
                cachedBG[b] = bg;
                bGainLin[b] = std::pow(10.0f, ((bg - 0.5f) * 24.0f) * 0.05f);
            }
            thrShift[b] = (clampFloat(params[9 + b].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 0.35f;
            bias[b] = clampFloat(params[12 + b].load(std::memory_order_relaxed), 0.0f, 1.0f);
        }

        // Authentic OTT upward/downward thresholds (linear reference levels)
        const float baseDnThr[3] = { 0.34f, 0.28f, 0.22f };
        const float baseUpThr[3] = { 0.14f, 0.11f, 0.09f };

        float blkPre[3]{}, blkPost[3]{}, blkDelta[3]{};

        for (int32_t i = 0; i < frames; ++i) {
            const float dryL = buf[i * 2];
            const float dryR = buf[i * 2 + 1];
            const float inL = dryL * inGainLin;
            const float inR = dryR * inGainLin;

            float b0L, midHiL, b0R, midHiR;
            xLow.split(inL, inR, a1L, a2L, a3L, kCross, b0L, midHiL, b0R, midHiR);
            float b1L, b2L, b1R, b2R;
            xHigh.split(midHiL, midHiR, a1H, a2H, a3H, kCross, b1L, b2L, b1R, b2R);

            float bandL[3] = { b0L, b1L, b2L };
            float bandR[3] = { b0R, b1R, b2R };
            float wetL = 0.0f;
            float wetR = 0.0f;

            for (int b = 0; b < 3; ++b) {
                const float pk = std::max(std::abs(bandL[b]), std::abs(bandR[b]));
                if (pk > blkPre[b]) blkPre[b] = pk;

                const float c = (pk > env[b]) ? attC[b] : relC[b];
                env[b] = sanitizeFloat(env[b] + (pk - env[b]) * c);

                const float dnThr = clampFloat(baseDnThr[b] + thrShift[b], 0.08f, 0.85f);
                const float upThr = clampFloat(baseUpThr[b] + thrShift[b] * 0.5f, 0.02f, dnThr * 0.85f);

                // Band bias shifts upward vs downward intensity (0.5 = balanced)
                const float bUpScale = upAmt * (0.4f + (1.0f - bias[b]) * 1.2f);
                const float bDnScale = dnAmt * (0.4f + bias[b] * 1.2f);

                float targetGain = 1.0f;
                float signedDelta = 0.0f;
                if (env[b] > dnThr) {
                    // Downward compression above threshold (ratio ~5:1 scaled by DNWD)
                    const float ratioOver = (env[b] - dnThr) / std::max(0.02f, env[b]);
                    const float cut = clampFloat(ratioOver * 0.72f * bDnScale, 0.0f, 0.86f);
                    targetGain = 1.0f - cut;
                    signedDelta = -cut;
                } else if (env[b] > 0.002f && env[b] < upThr) {
                    // Upward compression lifts quiet tails & details aggressively like Xfer OTT!
                    const float under = (upThr - env[b]) / std::max(0.02f, upThr);
                    const float boost = clampFloat(under * 1.95f * bUpScale, 0.0f, 3.2f);
                    targetGain = 1.0f + boost;
                    signedDelta = clampFloat(boost / 3.2f, 0.0f, 1.0f);
                }

                smoothGain[b] += (targetGain - smoothGain[b]) * 0.012f;
                const float g = smoothGain[b] * bGainLin[b];
                const float oL = bandL[b] * g;
                const float oR = bandR[b] * g;
                wetL += oL;
                wetR += oR;

                const float opk = std::max(std::abs(oL), std::abs(oR));
                if (opk > blkPost[b]) blkPost[b] = opk;
                if (std::abs(signedDelta) > std::abs(blkDelta[b])) blkDelta[b] = signedDelta;
            }

            // Soft ceiling guard on extreme OTT makeup + Depth dry/wet mix
            wetL = std::tanh(wetL * 0.85f * outGainLin) * 1.15f;
            wetR = std::tanh(wetR * 0.85f * outGainLin) * 1.15f;
            buf[i * 2]     = sanitizeFloat(dryL * (1.0f - depth) + wetL * depth);
            buf[i * 2 + 1] = sanitizeFloat(dryR * (1.0f - depth) + wetR * depth);
        }

        for (int b = 0; b < 3; ++b) {
            const float prevPre = meterPre[b].load(std::memory_order_relaxed);
            const float prevPost = meterPost[b].load(std::memory_order_relaxed);
            const float prevDel = meterDelta[b].load(std::memory_order_relaxed);
            meterPre[b].store(std::max(clampFloat(blkPre[b], 0.0f, 1.2f), prevPre * 0.84f), std::memory_order_relaxed);
            meterPost[b].store(std::max(clampFloat(blkPost[b], 0.0f, 1.2f), prevPost * 0.84f), std::memory_order_relaxed);
            meterDelta[b].store(prevDel + (blkDelta[b] - prevDel) * 0.45f, std::memory_order_relaxed);
        }
    }
};
