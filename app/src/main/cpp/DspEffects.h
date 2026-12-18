#pragma once

#include <cmath>
#include <algorithm>
#include <cstdint>

namespace dsp {

// Parameter smoother for click-free parameter transitions
class ParameterSmoother {
public:
    void init(float initialValue, float smoothingFactor = 0.005f) {
        current_ = initialValue;
        target_ = initialValue;
        factor_ = smoothingFactor;
    }

    void setTarget(float target) noexcept {
        target_ = target;
    }

    float next() noexcept {
        current_ += (target_ - current_) * factor_;
        return current_;
    }

    float get() const noexcept {
        return current_;
    }

private:
    float current_{0.0f};
    float target_{0.0f};
    float factor_{0.005f};
};

// Resonant Biquad Filter (Low-pass, High-pass, Band-pass)
class BiquadFilter {
public:
    enum class Type {
        BYPASS = 0,
        LOWPASS = 1,
        HIGHPASS = 2,
        BANDPASS = 3
    };

    void reset() noexcept {
        x1_ = x2_ = y1_ = y2_ = 0.0f;
    }

    void configure(Type type, float cutoffHz, float resonance, float sampleRate) noexcept {
        if (type == Type::BYPASS || cutoffHz <= 20.0f || cutoffHz >= sampleRate * 0.49f) {
            type_ = Type::BYPASS;
            return;
        }

        type_ = type;
        const float omega = 2.0f * 3.14159265359f * cutoffHz / sampleRate;
        const float sinOmega = std::sin(omega);
        const float cosOmega = std::cos(omega);
        const float alpha = sinOmega / (2.0f * std::max(0.1f, resonance));

        float a0 = 1.0f + alpha;

        switch (type) {
            case Type::LOWPASS:
                b0_ = ((1.0f - cosOmega) * 0.5f) / a0;
                b1_ = (1.0f - cosOmega) / a0;
                b2_ = ((1.0f - cosOmega) * 0.5f) / a0;
                a1_ = (-2.0f * cosOmega) / a0;
                a2_ = (1.0f - alpha) / a0;
                break;
            case Type::HIGHPASS:
                b0_ = ((1.0f + cosOmega) * 0.5f) / a0;
                b1_ = (-(1.0f + cosOmega)) / a0;
                b2_ = ((1.0f + cosOmega) * 0.5f) / a0;
                a1_ = (-2.0f * cosOmega) / a0;
                a2_ = (1.0f - alpha) / a0;
                break;
            case Type::BANDPASS:
                b0_ = alpha / a0;
                b1_ = 0.0f;
                b2_ = -alpha / a0;
                a1_ = (-2.0f * cosOmega) / a0;
                a2_ = (1.0f - alpha) / a0;
                break;
            default:
                type_ = Type::BYPASS;
                break;
        }
    }

    float process(float in) noexcept {
        if (type_ == Type::BYPASS) return in;

        float out = b0_ * in + b1_ * x1_ + b2_ * x2_ - a1_ * y1_ - a2_ * y2_;
        x2_ = x1_;
        x1_ = in;
        y2_ = y1_;
        y1_ = out;
        return out;
    }

private:
    Type type_{Type::BYPASS};
    float b0_{1.0f}, b1_{0.0f}, b2_{0.0f};
    float a1_{0.0f}, a2_{0.0f};
    float x1_{0.0f}, x2_{0.0f};
    float y1_{0.0f}, y2_{0.0f};
};

// Detail Preserving Clipper (DPC)
// Soft-saturating non-linear waveshaper with input drive, threshold, output ceiling
class DetailPreservingClipper {
public:
    float process(float in, float inputGainLinear, float thresholdLinear, float outputGainLinear) noexcept {
        float x = in * inputGainLinear;
        float absX = std::abs(x);

        if (absX <= thresholdLinear) {
            return x * outputGainLinear;
        }

        // Soft polynomial knee preserving high-frequency transients and nuances
        float excess = absX - thresholdLinear;
        float compressed = thresholdLinear + std::tanh(excess * 1.5f) * 0.5f;
        float signedOut = (x >= 0.0f) ? compressed : -compressed;

        return signedOut * outputGainLinear;
    }
};

// 8-Bit Retro Bitcrusher
class Bitcrusher {
public:
    void reset() noexcept {
        hold_ = 0.0f;
        counter_ = 0;
    }

    float process(float in, float crushAmount, int downsampleFactor = 4) noexcept {
        if (crushAmount <= 0.01f) return in;

        // Sample rate reduction (Sample and Hold)
        if (++counter_ >= downsampleFactor) {
            counter_ = 0;
            // Quantize to steps
            float steps = std::max(4.0f, 256.0f * (1.0f - crushAmount * 0.95f));
            hold_ = std::round(in * steps) / steps;
        }
        return hold_;
    }

private:
    float hold_{0.0f};
    int counter_{0};
};

// Stereo Delay with Feedback
constexpr size_t DELAY_BUFFER_SIZE = 48000; // ~1 second at 48kHz

class StereoDelay {
public:
    void reset() noexcept {
        for (size_t i = 0; i < DELAY_BUFFER_SIZE; ++i) {
            bufferL_[i] = 0.0f;
            bufferR_[i] = 0.0f;
        }
        writePos_ = 0;
    }

    void process(float inL, float inR, float delaySamples, float feedback, float mix, float& outL, float& outR) noexcept {
        if (mix <= 0.001f) {
            outL = inL;
            outR = inR;
            return;
        }

        delaySamples = std::max(1.0f, std::min(delaySamples, static_cast<float>(DELAY_BUFFER_SIZE - 2)));
        size_t readPos = (writePos_ + DELAY_BUFFER_SIZE - static_cast<size_t>(delaySamples)) % DELAY_BUFFER_SIZE;

        float delayedL = bufferL_[readPos];
        float delayedR = bufferR_[readPos];

        bufferL_[writePos_] = inL + delayedL * feedback;
        bufferR_[writePos_] = inR + delayedR * feedback;

        writePos_ = (writePos_ + 1) % DELAY_BUFFER_SIZE;

        outL = inL * (1.0f - mix) + delayedL * mix;
        outR = inR * (1.0f - mix) + delayedR * mix;
    }

private:
    float bufferL_[DELAY_BUFFER_SIZE]{0.0f};
    float bufferR_[DELAY_BUFFER_SIZE]{0.0f};
    size_t writePos_{0};
};

// Simple Reverb using lightweight comb filters
constexpr size_t REVERB_COMB_SIZE_1 = 1116;
constexpr size_t REVERB_COMB_SIZE_2 = 1356;
constexpr size_t REVERB_COMB_SIZE_3 = 1422;
constexpr size_t REVERB_COMB_SIZE_4 = 1617;

class SimpleReverb {
public:
    void reset() noexcept {
        std::fill_n(c1_, REVERB_COMB_SIZE_1, 0.0f);
        std::fill_n(c2_, REVERB_COMB_SIZE_2, 0.0f);
        std::fill_n(c3_, REVERB_COMB_SIZE_3, 0.0f);
        std::fill_n(c4_, REVERB_COMB_SIZE_4, 0.0f);
        p1_ = p2_ = p3_ = p4_ = 0;
    }

    void process(float inL, float inR, float roomSize, float mix, float& outL, float& outR) noexcept {
        if (mix <= 0.001f) {
            outL = inL;
            outR = inR;
            return;
        }

        float input = (inL + inR) * 0.5f;
        float feedback = std::min(0.92f, std::max(0.2f, roomSize));

        float o1 = c1_[p1_];
        c1_[p1_] = input + o1 * feedback;
        p1_ = (p1_ + 1) % REVERB_COMB_SIZE_1;

        float o2 = c2_[p2_];
        c2_[p2_] = input + o2 * feedback;
        p2_ = (p2_ + 1) % REVERB_COMB_SIZE_2;

        float o3 = c3_[p3_];
        c3_[p3_] = input + o3 * feedback;
        p3_ = (p3_ + 1) % REVERB_COMB_SIZE_3;

        float o4 = c4_[p4_];
        c4_[p4_] = input + o4 * feedback;
        p4_ = (p4_ + 1) % REVERB_COMB_SIZE_4;

        float wetL = (o1 + o3) * 0.25f;
        float wetR = (o2 + o4) * 0.25f;

        outL = inL * (1.0f - mix) + wetL * mix;
        outR = inR * (1.0f - mix) + wetR * mix;
    }

private:
    float c1_[REVERB_COMB_SIZE_1]{0.0f};
    float c2_[REVERB_COMB_SIZE_2]{0.0f};
    float c3_[REVERB_COMB_SIZE_3]{0.0f};
    float c4_[REVERB_COMB_SIZE_4]{0.0f};
    size_t p1_{0}, p2_{0}, p3_{0}, p4_{0};
};

} // namespace dsp
