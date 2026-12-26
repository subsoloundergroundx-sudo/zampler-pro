#pragma once

#include <atomic>
#include <cmath>
#include <algorithm>
#include <cstdint>

namespace Zampler {

// ============================================================
// 1. PARÂMETROS LOCK-FREE (UI <-> AUDIO THREAD)
// ============================================================
enum class SaturationMode : int {
    FUZZ  = 0,
    TUBE  = 1,
    TAPE  = 2,
    SP404 = 3
};

struct PuncherParams {
    std::atomic<float> attack{0.0f};      // -1.0 to +1.0
    std::atomic<float> sustain{0.0f};     // -1.0 to +1.0
    std::atomic<float> bias{0.5f};        // 0.0 to 1.0 (Zynaptiq-style harmonic bias)
    std::atomic<float> mix{1.0f};         // Dry/Wet
};

struct TransientStereoParams {
    std::atomic<float> threshold{0.25f};      // Transient detector threshold
    std::atomic<float> transientWidth{1.0f};  // Stereo width on peaks (0.0 to 2.0)
    std::atomic<float> bodyWidth{1.0f};       // Stereo width on sustain (0.0 to 2.0)
    std::atomic<float> mix{1.0f};
};

struct KarburatorParams {
    std::atomic<int>   mode{static_cast<int>(SaturationMode::TUBE)};
    std::atomic<float> drive{0.35f};      // 0.0 to 1.0
    std::atomic<float> color{0.0f};       // -1.0 (Dark) to +1.0 (Bright)
    std::atomic<float> stereoTurbo{0.0f}; // 0.0 to 1.0
    std::atomic<float> mix{1.0f};
    std::atomic<float> phaseSafetyThreshold{0.05f}; // Lock-free mono guard
};

struct TransportUIState {
    std::atomic<bool>  leftHandedLayout{false};
    std::atomic<bool>  quantizeBypassPerStep[16]{};
    std::atomic<float> uiPinchZoomScale{1.0f}; // Gesture pinch scaling
    std::atomic<bool>  isPopupCompactMode{true};
};

namespace detail {
inline float clampF(float v, float lo, float hi) noexcept {
    return (v < lo) ? lo : ((v > hi) ? hi : v);
}
inline float denormSafe(float v) noexcept {
    if (!std::isfinite(v) || std::fabs(v) < 1e-18f) return 0.0f;
    return v;
}
inline float srScale(float sr, float baseCoeff) noexcept {
    const float safeSr = (sr > 8000.0f) ? sr : 48000.0f;
    // Preserve time constants across 44.1 / 48 / 96 kHz without expensive pow()
    return clampF(baseCoeff * (48000.0f / safeSr), 0.0001f, 0.95f);
}
} // namespace detail

// ============================================================
// 2. PUNCHER (Transientes + Bias estilo Zynaptiq)
// ============================================================
class PuncherDSP {
private:
    float fastEnvL = 0.0f, slowEnvL = 0.0f;
    float fastEnvR = 0.0f, slowEnvR = 0.0f;

public:
    float meterIn = 0.0f;
    float meterOut = 0.0f;
    float meterTransient = 0.0f;
    float meterSustain = 0.0f;
    float meterGain = 0.5f;

    void reset() noexcept {
        fastEnvL = slowEnvL = fastEnvR = slowEnvR = 0.0f;
        meterIn = meterOut = meterTransient = meterSustain = 0.0f;
        meterGain = 0.5f;
    }

    inline void processSample(
        float& L, float& R,
        float atkParam, float susParam, float biasParam, float mix,
        float sr = 48000.0f
    ) noexcept {
        const float fAtt = detail::srScale(sr, 0.15f);
        const float fRel = detail::srScale(sr, 0.005f);
        const float sAtt = detail::srScale(sr, 0.01f);
        const float sRel = detail::srScale(sr, 0.001f);

        const float absL = std::fabs(L);
        fastEnvL += (absL > fastEnvL ? fAtt : fRel) * (absL - fastEnvL);
        slowEnvL += (absL > slowEnvL ? sAtt : sRel) * (absL - slowEnvL);
        const float transientDiffL = fastEnvL - slowEnvL;

        const float absR = std::fabs(R);
        fastEnvR += (absR > fastEnvR ? fAtt : fRel) * (absR - fastEnvR);
        slowEnvR += (absR > slowEnvR ? sAtt : sRel) * (absR - slowEnvR);
        const float transientDiffR = fastEnvR - slowEnvR;

        // Bias altera o ponto de articulação entre corpo e ataque
        const float biasWeight = 0.5f + (biasParam * 1.5f);
        const float gainL = std::max(0.05f, 1.0f + (transientDiffL * atkParam * 4.0f * biasWeight) + (slowEnvL * susParam * 1.5f));
        const float gainR = std::max(0.05f, 1.0f + (transientDiffR * atkParam * 4.0f * biasWeight) + (slowEnvR * susParam * 1.5f));

        const float wetL = std::tanh(L * gainL);
        const float wetR = std::tanh(R * gainR);

        L = detail::denormSafe(L * (1.0f - mix) + wetL * mix);
        R = detail::denormSafe(R * (1.0f - mix) + wetR * mix);
    }

    void processBlock(float* buf, int32_t frames, const std::atomic<float>* params, float sr) noexcept {
        if (!buf || frames <= 0 || !params) return;
        // params[0]=Attack (0..1 -> -1..+1), [1]=Sustain (0..1 -> -1..+1), [2]=Bias (0..1), [3]=Mix (0..1)
        const float atkParam  = (detail::clampF(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f;
        const float susParam  = (detail::clampF(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f;
        const float biasParam = detail::clampF(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float mix       = detail::clampF(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);

        float pkIn = 0.0f, pkOut = 0.0f, pkTr = 0.0f, pkSus = 0.0f;
        for (int32_t i = 0; i < frames; ++i) {
            float L = buf[i * 2];
            float R = buf[i * 2 + 1];
            const float aIn = std::max(std::fabs(L), std::fabs(R));
            if (aIn > pkIn) pkIn = aIn;

            processSample(L, R, atkParam, susParam, biasParam, mix, sr);
            buf[i * 2] = L;
            buf[i * 2 + 1] = R;

            const float aOut = std::max(std::fabs(L), std::fabs(R));
            if (aOut > pkOut) pkOut = aOut;
            const float tr = std::max(std::fabs(fastEnvL - slowEnvL), std::fabs(fastEnvR - slowEnvR));
            if (tr > pkTr) pkTr = tr;
            const float su = std::max(slowEnvL, slowEnvR);
            if (su > pkSus) pkSus = su;
        }
        meterIn = meterIn * 0.72f + detail::clampF(pkIn, 0.0f, 1.0f) * 0.28f;
        meterOut = meterOut * 0.72f + detail::clampF(pkOut, 0.0f, 1.0f) * 0.28f;
        meterTransient = meterTransient * 0.65f + detail::clampF(pkTr * 3.0f, 0.0f, 1.0f) * 0.35f;
        meterSustain = meterSustain * 0.75f + detail::clampF(pkSus * 2.0f, 0.0f, 1.0f) * 0.25f;
        meterGain = detail::clampF(0.5f + atkParam * meterTransient * 0.45f, 0.0f, 1.0f);
    }
};

// ============================================================
// 3. TRANSIENT ENHANCER (Estéreo por Transiente estilo Ozone)
// ============================================================
class TransientStereoDSP {
private:
    float envFast = 0.0f, envSlow = 0.0f;

public:
    float meterIn = 0.0f;
    float meterOut = 0.0f;
    float meterTransient = 0.0f;
    float meterWidth = 0.5f;
    float meterSide = 0.0f;

    void reset() noexcept {
        envFast = envSlow = 0.0f;
        meterIn = meterOut = meterTransient = meterSide = 0.0f;
        meterWidth = 0.5f;
    }

    inline void processSample(
        float& L, float& R,
        float thresh, float tWidth, float bWidth, float mix,
        float sr = 48000.0f,
        float* outTrFactor = nullptr,
        float* outWidth = nullptr
    ) noexcept {
        const float fAtt = detail::srScale(sr, 0.20f);
        const float fRel = detail::srScale(sr, 0.01f);
        const float sAtt = detail::srScale(sr, 0.02f);
        const float sRel = detail::srScale(sr, 0.002f);

        const float M = 0.5f * (L + R);
        const float S = 0.5f * (L - R);

        const float energy = std::max(std::fabs(L), std::fabs(R));
        envFast += (energy > envFast ? fAtt : fRel) * (energy - envFast);
        envSlow += (energy > envSlow ? sAtt : sRel) * (energy - envSlow);

        // Isola o quanto da amostra atual é transiente (0.0 a 1.0)
        const float transientFactor = detail::clampF((envFast - envSlow) / (thresh + 0.001f), 0.0f, 1.0f);
        const float activeWidth = bWidth * (1.0f - transientFactor) + tWidth * transientFactor;

        const float wetS = S * activeWidth;
        const float wetL = M + wetS;
        const float wetR = M - wetS;

        L = detail::denormSafe(L * (1.0f - mix) + wetL * mix);
        R = detail::denormSafe(R * (1.0f - mix) + wetR * mix);

        if (outTrFactor) *outTrFactor = transientFactor;
        if (outWidth) *outWidth = activeWidth;
    }

    void processBlock(float* buf, int32_t frames, const std::atomic<float>* params, float sr) noexcept {
        if (!buf || frames <= 0 || !params) return;
        // params[0]=Threshold (0..1), [1]=Transient Width (0..1 -> 0..2), [2]=Body Width (0..1 -> 0..2), [3]=Mix (0..1)
        const float thresh = detail::clampF(params[0].load(std::memory_order_relaxed), 0.02f, 1.0f);
        const float tWidth = detail::clampF(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f) * 2.0f;
        const float bWidth = detail::clampF(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f) * 2.0f;
        const float mix    = detail::clampF(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);

        float pkIn = 0.0f, pkOut = 0.0f, pkTr = 0.0f, lastWidth = 1.0f, pkSide = 0.0f;
        for (int32_t i = 0; i < frames; ++i) {
            float L = buf[i * 2];
            float R = buf[i * 2 + 1];
            const float aIn = std::max(std::fabs(L), std::fabs(R));
            if (aIn > pkIn) pkIn = aIn;

            float trF = 0.0f, wActive = 1.0f;
            processSample(L, R, thresh, tWidth, bWidth, mix, sr, &trF, &wActive);
            buf[i * 2] = L;
            buf[i * 2 + 1] = R;

            const float aOut = std::max(std::fabs(L), std::fabs(R));
            if (aOut > pkOut) pkOut = aOut;
            if (trF > pkTr) pkTr = trF;
            lastWidth = wActive;
            const float sAbs = 0.5f * std::fabs(L - R);
            if (sAbs > pkSide) pkSide = sAbs;
        }
        meterIn = meterIn * 0.72f + detail::clampF(pkIn, 0.0f, 1.0f) * 0.28f;
        meterOut = meterOut * 0.72f + detail::clampF(pkOut, 0.0f, 1.0f) * 0.28f;
        meterTransient = meterTransient * 0.62f + detail::clampF(pkTr, 0.0f, 1.0f) * 0.38f;
        meterWidth = meterWidth * 0.72f + detail::clampF(lastWidth * 0.5f, 0.0f, 1.0f) * 0.28f;
        meterSide = meterSide * 0.72f + detail::clampF(pkSide * 1.5f, 0.0f, 1.0f) * 0.28f;
    }
};

// ============================================================
// 4. KARBURATOR (Estética Faturator + 4 Saturações + Color + Fase Safe)
// ============================================================
class KarburatorDSP {
private:
    float corrLP = 1.0f; // Correlação L/R suavizada (-1..+1)
    float colorLpL = 0.0f, colorLpR = 0.0f;

    inline float applySaturationMode(float x, SaturationMode mode, float drive) const noexcept {
        const float g = 1.0f + drive * 8.0f;
        const float in = x * g;
        switch (mode) {
            case SaturationMode::FUZZ: {
                // Clipping agressivo + dobra sutil
                const float c = detail::clampF(in, -1.6f, 1.6f);
                return detail::clampF(c - 0.15f * c * c * c, -0.9f, 0.9f);
            }
            case SaturationMode::TUBE:
                // Assimétrico (harmônicos pares quentes)
                return (in >= 0.0f) ? std::tanh(in) : std::tanh(in * 0.85f) * 0.95f;
            case SaturationMode::TAPE:
                // Saturação suave de histerese magnética
                return std::atan(in * 1.2f) / 1.2f;
            case SaturationMode::SP404: {
                // Grão lo-fi / soft-clip com leve compressão de pico
                const float s = std::tanh(in * 1.4f);
                return s / (1.0f + 0.25f * std::fabs(s));
            }
            default:
                return x;
        }
    }

public:
    float meterIn = 0.0f;
    float meterOut = 0.0f;
    float meterDrive = 0.0f;
    float meterCorr = 1.0f;   // normalized 0..1 for UI (0=-1, 0.5=0, 1=+1)
    float meterGuard = 0.0f;  // mono-guard penalty 0..1

    void reset() noexcept {
        corrLP = 1.0f;
        colorLpL = colorLpR = 0.0f;
        meterIn = meterOut = meterDrive = meterGuard = 0.0f;
        meterCorr = 1.0f;
    }

    inline void processSample(
        float& L, float& R,
        SaturationMode mode, float drive, float color, float turbo, float mix, float safeT,
        float sr = 48000.0f,
        float* outPenalty = nullptr
    ) noexcept {
        // 1. Estágio de Saturação selecionável (Clickless)
        float wetL = applySaturationMode(L, mode, drive);
        float wetR = applySaturationMode(R, mode, drive);

        // 1b. Color tilt filter (-1 dark .. 0 flat .. +1 bright)
        const float lpAlpha = detail::clampF(1.0f - std::exp(-2.0f * 3.14159265f * 1100.0f / std::max(8000.0f, sr)), 0.01f, 0.75f);
        colorLpL += lpAlpha * (wetL - colorLpL);
        colorLpR += lpAlpha * (wetR - colorLpR);
        const float hiL = wetL - colorLpL;
        const float hiR = wetR - colorLpR;
        const float hiGain = 1.0f + color * 0.65f;
        const float loGain = 1.0f - color * 0.35f;
        wetL = colorLpL * loGain + hiL * hiGain;
        wetR = colorLpR * loGain + hiR * hiGain;

        // 2. Stereo Turbo (Alargamento em Mid/Side)
        const float M = 0.5f * (wetL + wetR);
        float S = 0.5f * (wetL - wetR) * (1.0f + turbo * 1.5f);

        // 3. Rede de Segurança de Fase (Normalized Pearson Auto Mono-Guard: -1..+1)
        const float testL = M + S;
        const float testR = M - S;
        const float energy = 0.5f * (testL * testL + testR * testR) + 1e-6f;
        const float instCorr = detail::clampF((testL * testR) / energy, -1.0f, 1.0f);
        const float corrAlpha = detail::srScale(sr, 0.01f);
        corrLP += corrAlpha * (instCorr - corrLP);

        float penalty = 0.0f;
        if (corrLP < safeT) {
            // Se a correlação cair pro negativo, comprime o canal Side automaticamente
            penalty = detail::clampF((safeT - corrLP) * 2.0f, 0.0f, 0.85f);
            S *= (1.0f - penalty);
        }

        wetL = M + S;
        wetR = M - S;

        L = detail::denormSafe(L * (1.0f - mix) + wetL * mix);
        R = detail::denormSafe(R * (1.0f - mix) + wetR * mix);
        if (outPenalty) *outPenalty = penalty;
    }

    void processBlock(float* buf, int32_t frames, const std::atomic<float>* params, float sr) noexcept {
        if (!buf || frames <= 0 || !params) return;
        // params[0]=Mode (0..1 -> 0..3), [1]=Drive (0..1), [2]=Color (0..1 -> -1..+1),
        // [3]=Stereo Turbo (0..1), [4]=Mix (0..1), [5]=Phase Guard Threshold (0..1 -> -0.5..+0.5)
        const int modeIdx = static_cast<int>(std::lround(detail::clampF(params[0].load(std::memory_order_relaxed), 0.0f, 1.0f) * 3.0f));
        const auto mode   = static_cast<SaturationMode>(std::max(0, std::min(3, modeIdx)));
        const float drive = detail::clampF(params[1].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float color = (detail::clampF(params[2].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 2.0f;
        const float turbo = detail::clampF(params[3].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float mix   = detail::clampF(params[4].load(std::memory_order_relaxed), 0.0f, 1.0f);
        const float safeT = (detail::clampF(params[5].load(std::memory_order_relaxed), 0.0f, 1.0f) - 0.5f) * 1.0f;

        float pkIn = 0.0f, pkOut = 0.0f, pkPen = 0.0f;
        for (int32_t i = 0; i < frames; ++i) {
            float L = buf[i * 2];
            float R = buf[i * 2 + 1];
            const float aIn = std::max(std::fabs(L), std::fabs(R));
            if (aIn > pkIn) pkIn = aIn;

            float pen = 0.0f;
            processSample(L, R, mode, drive, color, turbo, mix, safeT, sr, &pen);
            buf[i * 2] = L;
            buf[i * 2 + 1] = R;

            const float aOut = std::max(std::fabs(L), std::fabs(R));
            if (aOut > pkOut) pkOut = aOut;
            if (pen > pkPen) pkPen = pen;
        }
        meterIn = meterIn * 0.72f + detail::clampF(pkIn, 0.0f, 1.0f) * 0.28f;
        meterOut = meterOut * 0.72f + detail::clampF(pkOut, 0.0f, 1.0f) * 0.28f;
        meterDrive = meterDrive * 0.72f + detail::clampF(drive * meterIn * 1.6f, 0.0f, 1.0f) * 0.28f;
        meterCorr = detail::clampF((corrLP + 1.0f) * 0.5f, 0.0f, 1.0f);
        meterGuard = meterGuard * 0.70f + detail::clampF(pkPen, 0.0f, 1.0f) * 0.30f;
    }
};

} // namespace Zampler
