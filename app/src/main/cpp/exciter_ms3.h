// Exciter3BandMS - minimal 3-band mid/side saturator ("exciter").
// Standalone: not referenced by the engine yet, so it cannot affect the current build.
//
// Band split: complementary 2nd-order TPT state-variable lowpasses.
//   low  = LP(f1)(x)
//   mid  = LP(f2)(x - low)
//   high = (x - low) - mid
// low + mid + high == x exactly, so the bands sum back flat when drive is 0.
//
// Per band, mid and side are saturated independently:
//   sat(x)  = tanh(d * x) / tanh(d)        (unity gain at small signals)
//   out     = x * (1 - mix) + sat(x) * mix
#pragma once

#include <cmath>
#include <algorithm>

namespace zampler {

class Exciter3BandMS {
public:
    static constexpr int kBands = 3;

    struct BandParams {
        float midDrive = 1.0f;   // 1 = mild, larger = more harmonics
        float midMix = 0.0f;     // 0..1
        float sideDrive = 1.0f;
        float sideMix = 0.0f;    // 0..1
    };

    void prepare(float sampleRate) {
        sr_ = sampleRate;
        setCrossovers(200.0f, 2000.0f);
        reset();
    }

    void reset() {
        for (auto& f : lo_) f.reset();
        for (auto& f : mi_) f.reset();
    }

    void setCrossovers(float lowHz, float highHz) {
        const float maxHz = 0.45f * sr_;
        lowHz = std::clamp(lowHz, 20.0f, maxHz);
        highHz = std::clamp(highHz, lowHz + 1.0f, maxHz);
        for (auto& f : lo_) f.setLowpass(lowHz, sr_);
        for (auto& f : mi_) f.setLowpass(highHz, sr_);
    }

    void setBand(int band, const BandParams& p) {
        if (band < 0 || band >= kBands) return;
        bands_[band] = p;
    }

    // Process one stereo frame in place.
    void processFrame(float& left, float& right) {
        // Split L and R into 3 bands each (per channel filters).
        float lb[kBands], rb[kBands];
        splitChannel(left, lo_[0], mi_[0], lb);
        splitChannel(right, lo_[1], mi_[1], rb);

        float outL = 0.0f, outR = 0.0f;
        for (int b = 0; b < kBands; ++b) {
            // Mid/side for this band.
            const float m = 0.5f * (lb[b] + rb[b]);
            const float s = 0.5f * (lb[b] - rb[b]);
            const float mOut = shape(m, bands_[b].midDrive, bands_[b].midMix);
            const float sOut = shape(s, bands_[b].sideDrive, bands_[b].sideMix);
            outL += mOut + sOut;
            outR += mOut - sOut;
        }
        left = outL;
        right = outR;
    }

private:
    struct Svf {
        float ic1 = 0.0f, ic2 = 0.0f;
        float a1 = 0.0f, a2 = 0.0f, a3 = 0.0f;
        float k = 1.41421356f; // Q = 0.707 (Butterworth)

        void reset() { ic1 = ic2 = 0.0f; }

        void setLowpass(float fc, float sr) {
            const float g = std::tan(3.14159265f * fc / sr);
            a1 = 1.0f / (1.0f + g * (g + k));
            a2 = g * a1;
            a3 = g * a2;
        }

        float lp(float x) {
            const float v3 = x - ic2;
            const float v1 = a1 * ic1 + a2 * v3;
            const float v2 = ic2 + a2 * ic1 + a3 * v3;
            ic1 = 2.0f * v1 - ic1;
            ic2 = 2.0f * v2 - ic2;
            return v2;
        }
    };

    // One split stage: x -> low, mid, high (channel-local filter state).
    static void splitChannel(float x, Svf& lowF, Svf& midF, float out[kBands]) {
        const float low = lowF.lp(x);
        const float rest = x - low;
        const float mid = midF.lp(rest);
        out[0] = low;
        out[1] = mid;
        out[2] = rest - mid;
    }

    static float shape(float x, float drive, float mix) {
        mix = std::clamp(mix, 0.0f, 1.0f);
        if (mix <= 0.0f) return x;
        // tanh(d*x)/d: unity gain for small signals (no level jump at low
        // levels), odd harmonics appear as the signal approaches full scale.
        const float d = std::max(drive, 1.0f);
        const float sat = std::tanh(d * x) / d;
        return x * (1.0f - mix) + sat * mix;
    }

    float sr_ = 48000.0f;
    Svf lo_[2];   // [0]=L channel, [1]=R channel (low crossover)
    Svf mi_[2];   // [0]=L channel, [1]=R channel (high crossover)
    BandParams bands_[kBands];
};

} // namespace zampler
