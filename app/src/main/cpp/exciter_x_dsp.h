#pragma once

#include <atomic>
#include <algorithm>
#include <cmath>
#include <cstdint>

/**
 * Exciter X — 3-Band Harmonic Exciter (iZotope Ozone Exciter-inspired)
 *
 * Real-time hard guarantees:
 *  - Zero heap allocations, zero locks, zero I/O, zero logging inside processBlock().
 *  - Switchable 3-band crossover:
 *      * MIN (0): Zero-latency 4th-order Linkwitz-Riley IIR (LR4) crossover.
 *      * LIN (1): Low-latency 31-tap odd-symmetric Hann-windowed sinc linear-phase FIR
 *                 (exact complementary sum: Mid = delayed - Low - High, 15-sample group delay).
 *  - 7 selectable saturation modes per band:
 *      0 = WARM, 1 = ANALOG, 2 = TAPE, 3 = TUBE, 4 = TRIODE, 5 = DIODE, 6 = DUAL_TRIODE
 *  - 4 routing modes:
 *      0 = ST (Stereo), 1 = MID, 2 = SIDE, 3 = M/S (independent Mid & Side drives per band)
 *  - Per-band DC blocker + denormal flush + NaN/Inf output guards.
 *
 * Parameter mapping (indices 0..23 inside MixerPluginSlotDsp::params):
 *   0: XOV LO (60..1200 Hz log)      1: XOV HI (1500..12000 Hz log)
 *   2: PHASE  (0=MIN, 1=LIN)         3: ROUTE  (0=ST, 0.333=MID, 0.667=SIDE, 1=M/S)
 *   4: MIX    (0..1 global wet)      5: OUT    (0..1 -> -12..+12 dB)
 *   Band LOW  (6..11):  DRV, SAT(0..6/6), MIX, M/S_BAL, DRV_M, DRV_S
 *   Band MID  (12..17): DRV, SAT(0..6/6), MIX, M/S_BAL, DRV_M, DRV_S
 *   Band HIGH (18..23): DRV, SAT(0..6/6), MIX, M/S_BAL, DRV_M, DRV_S
 */
struct ExciterXPoolItem {
    static constexpr int32_t NUM_BANDS = 3;
    static constexpr int32_t FIR_TAPS = 31;
    static constexpr int32_t FIR_HALF = 15;
    static constexpr int32_t FIR_RING = 32; // power-of-two mask

    struct BiquadState {
        float b0{1.0f}, b1{0.0f}, b2{0.0f};
        float a1{0.0f}, a2{0.0f};
        float z1{0.0f}, z2{0.0f};

        void reset() noexcept { z1 = z2 = 0.0f; }

        inline float process(float x) noexcept {
            const float y = b0 * x + z1;
            float nz1 = b1 * x - a1 * y + z2;
            float nz2 = b2 * x - a2 * y;
            if (!std::isfinite(nz1) || std::fabs(nz1) < 1e-18f) nz1 = 0.0f;
            if (!std::isfinite(nz2) || std::fabs(nz2) < 1e-18f) nz2 = 0.0f;
            z1 = nz1;
            z2 = nz2;
            return (std::isfinite(y) && std::fabs(y) >= 1e-18f) ? y : 0.0f;
        }

        void setButterworthLP(float fc, float sr) noexcept {
            const float safeSr = (sr > 8000.0f) ? sr : 48000.0f;
            const float f = std::max(20.0f, std::min(safeSr * 0.45f, fc));
            const float w0 = 6.28318530718f * f / safeSr;
            const float cosW = std::cos(w0);
            const float sinW = std::sin(w0);
            const float alpha = sinW * 0.70710678f; // Q = 1/sqrt(2)
            const float invA0 = 1.0f / (1.0f + alpha);
            b0 = ((1.0f - cosW) * 0.5f) * invA0;
            b1 = (1.0f - cosW) * invA0;
            b2 = b0;
            a1 = (-2.0f * cosW) * invA0;
            a2 = (1.0f - alpha) * invA0;
        }

        void setButterworthHP(float fc, float sr) noexcept {
            const float safeSr = (sr > 8000.0f) ? sr : 48000.0f;
            const float f = std::max(20.0f, std::min(safeSr * 0.45f, fc));
            const float w0 = 6.28318530718f * f / safeSr;
            const float cosW = std::cos(w0);
            const float sinW = std::sin(w0);
            const float alpha = sinW * 0.70710678f;
            const float invA0 = 1.0f / (1.0f + alpha);
            b0 = ((1.0f + cosW) * 0.5f) * invA0;
            b1 = (-(1.0f + cosW)) * invA0;
            b2 = b0;
            a1 = (-2.0f * cosW) * invA0;
            a2 = (1.0f - alpha) * invA0;
        }
    };

    struct DcBlocker {
        float x1{0.0f}, y1{0.0f};
        void reset() noexcept { x1 = y1 = 0.0f; }
        inline float process(float x) noexcept {
            float y = x - x1 + 0.995f * y1;
            if (!std::isfinite(y) || std::fabs(y) < 1e-18f) y = 0.0f;
            x1 = (std::isfinite(x) && std::fabs(x) >= 1e-18f) ? x : 0.0f;
            y1 = y;
            return y;
        }
    };

    // LR4 (cascaded 2x Butterworth) crossover states for M/S lanes (index 0=M, 1=S)
    BiquadState lrLoLp1[2], lrLoLp2[2], lrLoHp1[2], lrLoHp2[2];
    BiquadState lrHiLp1[2], lrHiLp2[2], lrHiHp1[2], lrHiHp2[2];
    // Exact LR4 allpass (LP4 + HP4 at hiHz) phase-aligns low band with mid+hi
    BiquadState lrApLp1[2], lrApLp2[2], lrApHp1[2], lrApHp2[2];

    // Compact 31-tap linear-phase FIR state (M=0, S=1)
    float firBuf[2][FIR_RING]{};
    int32_t firIdx{0};
    float firLoTaps[FIR_TAPS]{};
    float firHiTaps[FIR_TAPS]{};

    // Per-band DC blockers (3 bands x 2 M/S lanes) & tape emphasis states
    DcBlocker dcBlock[NUM_BANDS][2];
    float tapePreL[NUM_BANDS][2]{};

    // Cached crossover frequencies & sample rate
    float cachedLoHz{-1.0f};
    float cachedHiHz{-1.0f};
    float cachedSr{-1.0f};

    // Lock-free telemetry atomics for live Exciter X popup
    std::atomic<float> liveMidRms[NUM_BANDS]{};
    std::atomic<float> liveSideRms[NUM_BANDS]{};
    std::atomic<float> liveExciteLevel[NUM_BANDS]{};
    std::atomic<float> liveStereoRatio{0.0f};

    void init() noexcept {
        for (int c = 0; c < 2; ++c) {
            lrLoLp1[c].reset(); lrLoLp2[c].reset();
            lrLoHp1[c].reset(); lrLoHp2[c].reset();
            lrHiLp1[c].reset(); lrHiLp2[c].reset();
            lrHiHp1[c].reset(); lrHiHp2[c].reset();
            lrApLp1[c].reset(); lrApLp2[c].reset();
            lrApHp1[c].reset(); lrApHp2[c].reset();
            for (int i = 0; i < FIR_RING; ++i) firBuf[c][i] = 0.0f;
            for (int b = 0; b < NUM_BANDS; ++b) {
                dcBlock[b][c].reset();
                tapePreL[b][c] = 0.0f;
            }
        }
        firIdx = 0;
        cachedLoHz = cachedHiHz = cachedSr = -1.0f;
        for (int b = 0; b < NUM_BANDS; ++b) {
            liveMidRms[b].store(0.0f, std::memory_order_relaxed);
            liveSideRms[b].store(0.0f, std::memory_order_relaxed);
            liveExciteLevel[b].store(0.0f, std::memory_order_relaxed);
        }
        liveStereoRatio.store(0.0f, std::memory_order_relaxed);
    }

    static inline float clampF(float v, float lo, float hi) noexcept {
        return (v < lo) ? lo : ((v > hi) ? hi : v);
    }

    static inline float safeF(float v) noexcept {
        return (std::isfinite(v) && std::fabs(v) >= 1e-18f) ? v : 0.0f;
    }

    static void buildWindowedSincLP(float* outTaps, float fc, float sr) noexcept {
        const float safeSr = (sr > 8000.0f) ? sr : 48000.0f;
        const float normFc = clampF(fc / safeSr, 0.002f, 0.45f);
        constexpr double kTwoPi = 6.28318530717958647692;
        double sum = 0.0;
        for (int i = 0; i < FIR_TAPS; ++i) {
            const int n = i - FIR_HALF;
            const double sinc = (n == 0)
                ? (2.0 * normFc)
                : (std::sin(kTwoPi * normFc * static_cast<double>(n)) / (3.14159265358979323846 * static_cast<double>(n)));
            const double win = 0.54 - 0.46 * std::cos(kTwoPi * static_cast<double>(i) / static_cast<double>(FIR_TAPS - 1));
            const double val = sinc * win;
            outTaps[i] = static_cast<float>(val);
            sum += val;
        }
        const float invSum = (std::fabs(sum) > 1e-7) ? static_cast<float>(1.0 / sum) : 1.0f;
        for (int i = 0; i < FIR_TAPS; ++i) outTaps[i] *= invSum;
    }

    void ensureCrossovers(float loHz, float hiHz, float sr) noexcept {
        if (std::fabs(loHz - cachedLoHz) < 0.5f &&
            std::fabs(hiHz - cachedHiHz) < 0.5f &&
            std::fabs(sr - cachedSr) < 1.0f) {
            return;
        }
        cachedLoHz = loHz;
        cachedHiHz = hiHz;
        cachedSr = sr;

        for (int c = 0; c < 2; ++c) {
            lrLoLp1[c].setButterworthLP(loHz, sr);
            lrLoLp2[c].setButterworthLP(loHz, sr);
            lrLoHp1[c].setButterworthHP(loHz, sr);
            lrLoHp2[c].setButterworthHP(loHz, sr);

            lrHiLp1[c].setButterworthLP(hiHz, sr);
            lrHiLp2[c].setButterworthLP(hiHz, sr);
            lrHiHp1[c].setButterworthHP(hiHz, sr);
            lrHiHp2[c].setButterworthHP(hiHz, sr);

            // Exact LR4 allpass (LP4 + HP4 at hiHz) phase-aligns low band with mid+hi
            lrApLp1[c].setButterworthLP(hiHz, sr);
            lrApLp2[c].setButterworthLP(hiHz, sr);
            lrApHp1[c].setButterworthHP(hiHz, sr);
            lrApHp2[c].setButterworthHP(hiHz, sr);
        }
        buildWindowedSincLP(firLoTaps, loHz, sr);
        buildWindowedSincLP(firHiTaps, hiHz, sr);
    }

    inline float saturateMode(float x, int modeIdx, float drive, float& emphState) noexcept {
        if (drive <= 0.0005f) return x;
        const float g = 1.0f + drive * 6.5f;
        const float in = clampF(x * g, -8.0f, 8.0f);
        float y = in;
        switch (modeIdx) {
            case 0: { // WARM — silky even-order asymmetric curve
                const float biased = in + 0.12f * in * in;
                y = std::tanh(biased * 0.85f) * 1.05f;
                break;
            }
            case 1: { // ANALOG — class-A console harmonic blend
                const float a = std::tanh(in * 0.92f);
                const float q = 0.08f * in * in * (in >= 0.0f ? 1.0f : -0.6f);
                y = a + q * 0.45f;
                break;
            }
            case 2: { // TAPE — magnetic hysteresis with gentle HF pre/de-emphasis
                const float hp = in - emphState;
                emphState += 0.25f * hp;
                const float pre = in + 0.22f * hp;
                y = std::tanh(pre * 1.15f) * 0.96f;
                break;
            }
            case 3: { // TUBE — rich asymmetric pentode saturation
                const float pos = std::tanh(in * 1.25f);
                const float neg = in / (1.0f + std::fabs(in) * 0.72f);
                y = (in >= 0.0f) ? pos : neg;
                break;
            }
            case 4: { // TRIODE — smooth warm triode plate curve
                const float b = in + 0.18f;
                const float shaped = (b >= 0.0f) ? std::tanh(b * 1.08f) : (b / (1.0f + std::fabs(b) * 0.52f));
                y = shaped - std::tanh(0.18f * 1.08f);
                break;
            }
            case 5: { // DIODE — asymmetric crisp bite
                const float pos = std::atan(in * 2.1f) * 0.63661977f;
                const float neg = std::tanh(in * 0.78f) * 0.86f;
                y = (in >= 0.0f) ? pos : neg;
                break;
            }
            case 6: { // DUAL_TRIODE — cascaded twin-triode harmonic sheen
                const float s1 = (in >= 0.0f) ? std::tanh(in * 1.15f) : (in / (1.0f + std::fabs(in) * 0.60f));
                const float s2 = s1 * (1.0f + drive * 0.85f) + 0.10f * s1 * s1;
                y = std::tanh(s2 * 1.12f) * 0.95f;
                break;
            }
            default:
                y = std::tanh(in);
                break;
        }
        // Compensate makeup gently so boosting drive adds harmonic density without exploding level
        const float comp = 1.0f / std::sqrt(1.0f + drive * 2.4f);
        return clampF(safeF(y * comp), -1.5f, 1.5f);
    }

    void processBlock(float* buf, int32_t frames, const std::atomic<float>* params, float sr) noexcept {
        if (!buf || frames <= 0 || !params) return;

        const float loNorm = clampF(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float hiNorm = clampF(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float loHz = 60.0f * std::pow(20.0f, loNorm);       // 60..1200 Hz
        const float hiHz = std::max(loHz * 1.45f, 1500.0f * std::pow(8.0f, hiNorm)); // 1500..12000 Hz
        const bool linearPhase = params[2].load(std::memory_order_relaxed) >= 0.5f;
        const float routeNorm = clampF(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);
        // 0=ST, 1=MID, 2=SIDE, 3=M/S
        const int routeMode = static_cast<int>(std::lround(routeNorm * 3.0f));
        const float globalMix = clampF(params[4].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float outGainDb = (clampF(params[5].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 24.0f;
        const float outGain = std::pow(10.0f, outGainDb * 0.05f);

        ensureCrossovers(loHz, hiHz, sr);

        float bDrv[NUM_BANDS], bMix[NUM_BANDS], bDrvM[NUM_BANDS], bDrvS[NUM_BANDS];
        int bSat[NUM_BANDS];
        for (int b = 0; b < NUM_BANDS; ++b) {
            const int base = 6 + b * 6;
            bDrv[b] = clampF(params[base + 0].load(std::memory_order_relaxed), 0.0f, 1.0f);
            bSat[b] = std::max(0, std::min(6, static_cast<int>(std::lround(clampF(params[base + 1].load(std::memory_order_relaxed), 0.0f, 1.0f) * 6.0f))));
            bMix[b] = clampF(params[base + 2].load(std::memory_order_relaxed), 0.0f, 1.0f);
            const float bal = clampF(params[base + 3].load(std::memory_order_relaxed), 0.0f, 1.0f);
            const float mMul = clampF(2.0f * (1.0f - bal), 0.0f, 1.35f);
            const float sMul = clampF(2.0f * bal, 0.0f, 1.35f);
            const float dM = clampF(params[base + 4].load(std::memory_order_relaxed), 0.0f, 1.0f);
            const float dS = clampF(params[base + 5].load(std::memory_order_relaxed), 0.0f, 1.0f);
            if (routeMode == 3) {
                bDrvM[b] = dM;
                bDrvS[b] = dS;
            } else if (routeMode == 1) {
                bDrvM[b] = bDrv[b];
                bDrvS[b] = 0.0f;
            } else if (routeMode == 2) {
                bDrvM[b] = 0.0f;
                bDrvS[b] = bDrv[b];
            } else {
                bDrvM[b] = clampF(bDrv[b] * mMul, 0.0f, 1.0f);
                bDrvS[b] = clampF(bDrv[b] * sMul, 0.0f, 1.0f);
            }
        }

        constexpr float kInvSqrt2 = 0.70710678f;
        float midAcc[NUM_BANDS]{0.0f, 0.0f, 0.0f};
        float sideAcc[NUM_BANDS]{0.0f, 0.0f, 0.0f};
        float excAcc[NUM_BANDS]{0.0f, 0.0f, 0.0f};
        float totMid = 0.0f, totSide = 0.0f;

        for (int32_t i = 0; i < frames; ++i) {
            const float inL = safeF(buf[i * 2]);
            const float inR = safeF(buf[i * 2 + 1]);
            const float inM = (inL + inR) * kInvSqrt2;
            const float inS = (inL - inR) * kInvSqrt2;

            float bands[NUM_BANDS][2];
            float dryM = inM;
            float dryS = inS;

            if (linearPhase) {
                // Store input in power-of-two ring buffer
                firBuf[0][firIdx] = inM;
                firBuf[1][firIdx] = inS;

                const int32_t delIdx = (firIdx - FIR_HALF) & (FIR_RING - 1);
                dryM = firBuf[0][delIdx];
                dryS = firBuf[1][delIdx];

                float loM = 0.0f, loS = 0.0f, midHiLpM = 0.0f, midHiLpS = 0.0f;
                // Exploiting odd symmetry: firTaps[k] == firTaps[FIR_TAPS - 1 - k]
                for (int32_t k = 0; k < FIR_HALF; ++k) {
                    const int32_t iA = (firIdx - k) & (FIR_RING - 1);
                    const int32_t iB = (firIdx - (FIR_TAPS - 1 - k)) & (FIR_RING - 1);
                    const float sumM = firBuf[0][iA] + firBuf[0][iB];
                    const float sumS = firBuf[1][iA] + firBuf[1][iB];
                    loM += sumM * firLoTaps[k];
                    loS += sumS * firLoTaps[k];
                    midHiLpM += sumM * firHiTaps[k];
                    midHiLpS += sumS * firHiTaps[k];
                }
                loM += dryM * firLoTaps[FIR_HALF];
                loS += dryS * firLoTaps[FIR_HALF];
                midHiLpM += dryM * firHiTaps[FIR_HALF];
                midHiLpS += dryS * firHiTaps[FIR_HALF];

                bands[0][0] = loM;
                bands[0][1] = loS;
                bands[2][0] = dryM - midHiLpM;
                bands[2][1] = dryS - midHiLpS;
                bands[1][0] = dryM - bands[0][0] - bands[2][0];
                bands[1][1] = dryS - bands[0][1] - bands[2][1];

                firIdx = (firIdx + 1) & (FIR_RING - 1);
            } else {
                // Zero-latency 4th-order Linkwitz-Riley IIR crossover on M and S
                for (int c = 0; c < 2; ++c) {
                    const float x = (c == 0) ? inM : inS;
                    float lo = lrLoLp2[c].process(lrLoLp1[c].process(x));
                    // Exact LR4 allpass (LP4 + HP4) matches mid+hi phase for flat 0dB sum
                    const float loA = lrApLp2[c].process(lrApLp1[c].process(lo));
                    const float loB = lrApHp2[c].process(lrApHp1[c].process(lo));
                    lo = loA + loB;
                    const float midHi = lrLoHp2[c].process(lrLoHp1[c].process(x));
                    const float mid = lrHiLp2[c].process(lrHiLp1[c].process(midHi));
                    const float hi = lrHiHp2[c].process(lrHiHp1[c].process(midHi));
                    bands[0][c] = lo;
                    bands[1][c] = mid;
                    bands[2][c] = hi;
                }
            }

            float wetM = 0.0f;
            float wetS = 0.0f;
            for (int b = 0; b < NUM_BANDS; ++b) {
                const float bm = bands[b][0];
                const float bs = bands[b][1];
                const float mixB = bMix[b];
                float satM = bm;
                float satS = bs;
                if (bDrvM[b] > 0.0005f) {
                    satM = dcBlock[b][0].process(saturateMode(bm, bSat[b], bDrvM[b], tapePreL[b][0]));
                }
                if (bDrvS[b] > 0.0005f) {
                    satS = dcBlock[b][1].process(saturateMode(bs, bSat[b], bDrvS[b], tapePreL[b][1]));
                }
                const float outM = bm * (1.0f - mixB) + satM * mixB;
                const float outS = bs * (1.0f - mixB) + satS * mixB;
                wetM += outM;
                wetS += outS;

                midAcc[b] += outM * outM;
                sideAcc[b] += outS * outS;
                const float diff = std::fabs(outM - bm) + std::fabs(outS - bs);
                excAcc[b] += diff;
            }

            const float finalM = safeF((dryM * (1.0f - globalMix) + wetM * globalMix) * outGain);
            const float finalS = safeF((dryS * (1.0f - globalMix) + wetS * globalMix) * outGain);
            totMid += finalM * finalM;
            totSide += finalS * finalS;

            const float outL = (finalM + finalS) * kInvSqrt2;
            const float outR = (finalM - finalS) * kInvSqrt2;
            buf[i * 2] = std::isfinite(outL) ? clampF(outL, -4.0f, 4.0f) : 0.0f;
            buf[i * 2 + 1] = std::isfinite(outR) ? clampF(outR, -4.0f, 4.0f) : 0.0f;
        }

        const float invN = 1.0f / static_cast<float>(frames);
        for (int b = 0; b < NUM_BANDS; ++b) {
            const float mRms = std::sqrt(midAcc[b] * invN);
            const float sRms = std::sqrt(sideAcc[b] * invN);
            const float ex = clampF(excAcc[b] * invN * 4.5f, 0.0f, 1.0f);
            const float prevM = liveMidRms[b].load(std::memory_order_relaxed);
            const float prevS = liveSideRms[b].load(std::memory_order_relaxed);
            const float prevE = liveExciteLevel[b].load(std::memory_order_relaxed);
            liveMidRms[b].store(prevM + (mRms - prevM) * (mRms > prevM ? 0.55f : 0.22f), std::memory_order_relaxed);
            liveSideRms[b].store(prevS + (sRms - prevS) * (sRms > prevS ? 0.55f : 0.22f), std::memory_order_relaxed);
            liveExciteLevel[b].store(prevE + (ex - prevE) * (ex > prevE ? 0.55f : 0.20f), std::memory_order_relaxed);
        }
        const float gm = std::sqrt(totMid * invN);
        const float gs = std::sqrt(totSide * invN);
        const float ratio = (gm + gs > 1e-4f) ? clampF(gs / (gm + gs), 0.0f, 1.0f) : 0.0f;
        liveStereoRatio.store(ratio, std::memory_order_relaxed);
    }
};
