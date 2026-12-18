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
    SIDECHAIN = 11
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
};

struct ThreeBandEqDsp {
    StereoBiquad lowShelf;
    StereoBiquad midBell;
    StereoBiquad highShelf;

    float sLowF{100.0f}, sLowG{0.0f};
    float sMidF{1000.0f}, sMidG{0.0f}, sMidQ{1.4f};
    float sHighF{6500.0f}, sHighG{0.0f};
    float sBypass{0.0f}; // 0 = enabled, 1 = bypassed

    void reset() noexcept {
        lowShelf.resetState(); lowShelf.setIdentity();
        midBell.resetState(); midBell.setIdentity();
        highShelf.resetState(); highShelf.setIdentity();
        sLowF = 100.0f; sLowG = 0.0f;
        sMidF = 1000.0f; sMidG = 0.0f; sMidQ = 1.4f;
        sHighF = 6500.0f; sHighG = 0.0f;
        sBypass = 0.0f;
    }

    inline void processBlock(float* buffer,
                             int32_t numFrames,
                             float tLowF, float tLowG,
                             float tMidF, float tMidG, float tMidQ,
                             float tHighF, float tHighG,
                             bool enabled,
                             float sampleRate) noexcept {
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

        float wet = 1.0f - sBypass;
        bool isFlat = (std::abs(sLowG) < 0.05f && std::abs(sMidG) < 0.05f && std::abs(sHighG) < 0.05f);
        if (wet < 0.001f || isFlat) {
            return;
        }

        lowShelf.configureLowShelf(sLowF, sLowG, 0.707f, sampleRate);
        midBell.configurePeaking(sMidF, sMidG, sMidQ, sampleRate);
        highShelf.configureHighShelf(sHighF, sHighG, 0.707f, sampleRate);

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

        // Precompute crossover SVF constants for 180Hz, 900Hz, 3600Hz (Butterworth Q = 0.707 -> k = 1.414)
        constexpr float kCross = 1.41421356f;
        auto calcSvf = [sr, kCross](float fc, float& a1, float& a2, float& a3) noexcept {
            float f = clampFloat(fc, 20.0f, sr * 0.45f);
            float g = std::tan(kPi * f / sr);
            a1 = 1.0f / (1.0f + g * (g + kCross));
            a2 = g * a1;
            a3 = g * a2;
        };
        float a1_1, a2_1, a3_1;
        float a1_2, a2_2, a3_2;
        float a1_3, a2_3, a3_3;
        calcSvf(180.0f,  a1_1, a2_1, a3_1);
        calcSvf(900.0f,  a1_2, a2_2, a3_2);
        calcSvf(3600.0f, a1_3, a2_3, a3_3);

        float attMs = 1.0f + clampFloat(pAtt, 0.0f, 1.0f) * 79.0f;   // 1..80 ms
        float relMs = 15.0f + clampFloat(pRel, 0.0f, 1.0f) * 585.0f; // 15..600 ms
        float attCoeff = 1.0f - std::exp(-1.0f / (0.001f * attMs * sr));
        float relCoeff = 1.0f - std::exp(-1.0f / (0.001f * relMs * sr));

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
