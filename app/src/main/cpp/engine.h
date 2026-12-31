#pragma once

#include <oboe/Oboe.h>
#include <atomic>
#include <memory>
#include <cstdint>
#include <cmath>
#include <algorithm>
#include <mutex>
#include <thread>
#include <vector>
#include <string>
#include "LockFreeQueue.h"
#include "SpfcRingBuffer.h"
#include "SimdMix.h"
#include "StaticMemoryPool.h"
#include "ThreadAffinity.h"
#include "dsp_modules.h"
#include "rust_bridge.h"
#include "RustEngineAdapter.h"
#include "synfonex_dsp.h"
#include "zampler_rack_dsp.h"
#include "exciter_x_dsp.h"
#include "super_comp_dsp.h"
#include "transient_shape_dsp.h"
#include "spatial_pan_3d.h"

constexpr size_t VOICE_POOL_SIZE = 48;
constexpr size_t NUM_PADS = 64;
constexpr size_t MAX_BUILTIN_SAMPLES = 16;
constexpr size_t MAX_COMMANDS_PER_BLOCK = 128;
constexpr size_t MAX_PARAMS = 64;

constexpr size_t MAX_STEPS = 256;
constexpr size_t MAX_TICKS = 512; // 32nd-note resolution (2 ticks per 16th-note step, up to 16 bars)
constexpr size_t MAX_SCHEDULED_TRIGGERS = 96;
constexpr size_t MAX_MELODIC_NOTES = 768; // Extra pitched / chord notes for melodic Piano Roll

enum class PlayMode : uint8_t {
    OneShot = 0,
    Gate = 1,
    Loop = 2
};

enum class EnvelopeState : uint8_t {
    OFF = 0,
    ATTACK = 1,
    SUSTAIN = 2,
    RELEASE = 3,
    FAST_RELEASE = 4, // 2ms clickless choke/steal fade-out
    DECAY = 5
};

enum class CommandType : uint8_t {
    NOTE_ON = 1,
    NOTE_OFF = 2,
    SET_PARAM = 3,
    STOP_ALL = 4,
    SET_PAD_PARAM = 5,
    SWAP_SAMPLE = 6,
    SET_STEP = 7,
    CLEAR_PATTERN = 8,
    CLEAR_PAD_PATTERN = 9,
    LOAD_PRESET = 10,
    SET_MIXER_SLOT = 11,
    SWAP_TIMELINE_CLIP = 12,
    SWAP_PREVIEW_SAMPLE = 13,
    PREVIEW_CONTROL = 14,
    SEEK_TIMELINE = 15,
    SWAP_PADS = 16
};

// Pad Parameter IDs for SET_PAD_PARAM
enum PadParamId : uint8_t {
    PAD_PARAM_MODE = 10,
    PAD_PARAM_PITCH = 11,
    PAD_PARAM_GAIN = 12,
    PAD_PARAM_PAN = 13,
    PAD_PARAM_ATTACK = 14,
    PAD_PARAM_RELEASE = 15,
    PAD_PARAM_CHOKE = 16,
    PAD_PARAM_START_FRAME = 17,
    PAD_PARAM_END_FRAME = 18,
    PAD_PARAM_MIXER_CH = 19,       // -1 = MAIN, 0..9 = CH 1..CH 10
    PAD_PARAM_STRETCH_EN = 20,     // 0.0f = off, 1.0f = stretch to BPM
    PAD_PARAM_STRETCH_BEATS = 21,  // 1, 2, 4, 8, 16, 32 beats (4 beats = 1 bar)
    PAD_PARAM_EQ_ENABLED = 22,
    PAD_PARAM_EQ_LOW_FREQ = 23,
    PAD_PARAM_EQ_LOW_GAIN = 24,
    PAD_PARAM_EQ_MID_FREQ = 25,
    PAD_PARAM_EQ_MID_GAIN = 26,
    PAD_PARAM_EQ_MID_Q = 27,
    PAD_PARAM_EQ_HIGH_FREQ = 28,
    PAD_PARAM_EQ_HIGH_GAIN = 29,
    PAD_PARAM_EQ_LOW_DYN = 30,
    PAD_PARAM_EQ_LOW_DYN_THRESH = 31,
    PAD_PARAM_EQ_LOW_DYN_RANGE = 32,
    PAD_PARAM_EQ_LOW_MASK = 33,
    PAD_PARAM_EQ_LOW_MASK_SENS = 34,
    PAD_PARAM_EQ_MID_DYN = 35,
    PAD_PARAM_EQ_MID_DYN_THRESH = 36,
    PAD_PARAM_EQ_MID_DYN_RANGE = 37,
    PAD_PARAM_EQ_MID_MASK = 38,
    PAD_PARAM_EQ_MID_MASK_SENS = 39,
    PAD_PARAM_EQ_HIGH_DYN = 40,
    PAD_PARAM_EQ_HIGH_DYN_THRESH = 41,
    PAD_PARAM_EQ_HIGH_DYN_RANGE = 42,
    PAD_PARAM_EQ_HIGH_MASK = 43,
    PAD_PARAM_EQ_HIGH_MASK_SENS = 44,
    PAD_PARAM_DECAY = 45,          // ms (5..4000)
    PAD_PARAM_SUSTAIN = 46,        // 0.0..1.0
    PAD_PARAM_FILTER_CUTOFF = 47,  // Hz (40..20000)
    PAD_PARAM_FILTER_RES = 48      // 0.0..0.92
};

// Global Parameter IDs for setParam(id, value)
enum GlobalParamId : uint8_t {
    PARAM_MASTER_GAIN = 0,
    PARAM_FILTER_CUTOFF = 1,
    PARAM_FILTER_RES = 2,
    PARAM_MASTER_PITCH = 3,
    PARAM_BITCRUSH = 4,
    PARAM_DRIVE = 5,
    PARAM_REVERB = 6,
    PARAM_DELAY = 7,
    PARAM_TEMPO = 8,
    PARAM_SWING = 9,

    // Filter Effect
    PARAM_FILTER_BYPASS = 10,
    PARAM_FILTER_TYPE = 11,     // 0 = Low-pass, 1 = High-pass
    PARAM_FILTER_WET = 12,

    // Bitcrush Effect
    PARAM_CRUSH_BYPASS = 13,
    PARAM_CRUSH_RATE = 14,      // Downsample rate reduction (1 to 32)
    PARAM_CRUSH_WET = 15,

    // Delay Effect
    PARAM_DELAY_BYPASS = 16,
    PARAM_DELAY_FEEDBACK = 17,
    PARAM_DELAY_WET = 18,

    // Reverb Effect
    PARAM_REVERB_BYPASS = 19,
    PARAM_REVERB_DAMP = 20,
    PARAM_REVERB_WET = 21,

    // Compressor Effect
    PARAM_COMP_BYPASS = 22,
    PARAM_COMP_THRESH = 23,     // -40 dB to 0 dB
    PARAM_COMP_RATIO = 24,      // 1 to 20
    PARAM_COMP_ATTACK = 25,     // 1 to 100 ms
    PARAM_COMP_RELEASE = 26,    // 20 to 500 ms
    PARAM_COMP_MAKEUP = 27,     // 0 to 18 dB
    PARAM_COMP_WET = 28,
    PARAM_TOUCH_VELOCITY = 29   // Fixed touch velocity 0.1 .. 1.0
};

struct SampleData {
    float* left{nullptr};
    float* right{nullptr};
    int32_t frames{0};
    int32_t sampleRate{48000};
    bool isBuiltin{false};
};

struct StepData {
    std::atomic<uint8_t> active{0};
    std::atomic<float> velocity{1.0f};
    std::atomic<float> shift{0.0f};          // -0.50f (50% early) .. +0.75f (e.g. +0.70f FL-style late)
    std::atomic<uint16_t> durationTicks{2}; // 1..256 32nd-note ticks (default 2 = one 16th step)
    std::atomic<float> pitchOffset{0.0f};   // Melodic piano-roll offset in semitones
};

struct MelodicStepData {
    std::atomic<uint8_t> active{0};
    std::atomic<uint8_t> pad{0};
    std::atomic<uint16_t> tick{0};
    std::atomic<float> velocity{1.0f};
    std::atomic<float> shift{0.0f};
    std::atomic<uint16_t> durationTicks{2};
    std::atomic<float> pitchOffset{0.0f};
};

struct ScheduledStepTrigger {
    bool used{false};
    uint8_t pad{0};
    float velocity{1.0f};
    int32_t delayFrames{0};
    int32_t gateHoldFrames{0};
    float pitchOffset{0.0f};
};

struct EngineCommand {
    CommandType type{CommandType::NOTE_ON};
    uint8_t padIndex{0};
    uint8_t paramId{0};
    uint16_t stepIndex{0};
    uint8_t stepActive{0};
    int16_t poolIndex{-1};
    float value{0.0f};
    float velocity{1.0f};
    SampleData* samplePtr{nullptr};
};

struct PadConfig {
    int32_t sampleId{0};
    int32_t startFrame{0};
    int32_t endFrame{0};
    float gain{0.9f};
    float pan{0.0f}; // -1.0 (Left) to +1.0 (Right)
    float pitchSemitones{0.0f};
    PlayMode mode{PlayMode::OneShot};
    float attackMs{2.0f};   // Minimum 2 ms to prevent clicks
    float decayMs{250.0f};  // ADSR decay time
    float sustain{1.0f};    // ADSR sustain level (0..1)
    float releaseMs{45.0f}; // Minimum 2 ms
    float filterCutoffHz{20000.0f}; // Per-pad LP filter (20k = bypass)
    float filterRes{0.0f};          // Per-pad filter resonance (0..0.92)
    int8_t chokeGroup{-1};  // -1: none, 0+: exclusive choke group
    int8_t mixerChannel{-1}; // -1: MAIN, 0..9: Mixer CH 1..CH 10
    bool stretchEnabled{false};
    float stretchBeats{16.0f}; // Default 4 bars (16 beats)
};

struct Voice {
    bool active{false};
    uint8_t padIndex{0};
    int8_t chokeGroup{-1};
    PlayMode mode{PlayMode::OneShot};
    const SampleData* sample{nullptr};

    double position{0.0};
    double increment{1.0};
    double pitchIncrement{1.0};
    double targetPitchIncrement{1.0};
    double baseSrRatio{1.0};
    float pitchSemitones{0.0f};
    float extraPitchSemitones{0.0f};
    float voiceVelocity{1.0f};
    float pitchSmoothingRate{0.012f};
    float engineSampleRate{48000.0f};
    int32_t startFrame{0};
    int32_t endFrame{0};

    // Dual-grain Hann OLA time-stretch state (zero allocation)
    bool stretchEnabled{false};
    float stretchBeats{16.0f};
    double grainPosA{0.0};
    double grainPosB{0.0};
    double grainPhase{0.0};
    double grainSizeFrames{2048.0};

    EnvelopeState envelopeState{EnvelopeState::OFF};
    float envelopeLevel{0.0f};
    float attackStep{0.01f};
    float decayStep{0.001f};
    float sustainLevel{1.0f};
    float releaseStep{0.01f};
    float fastReleaseStep{0.01f};

    float targetGainL{1.0f};
    float targetGainR{1.0f};
    float currentGainL{1.0f};
    float currentGainR{1.0f};
    float gainSmoothingRate{0.005f};

    uint64_t age{0};

    void init() noexcept {
        active = false;
        padIndex = 0;
        chokeGroup = -1;
        mode = PlayMode::OneShot;
        sample = nullptr;
        position = 0.0;
        increment = 1.0;
        pitchIncrement = 1.0;
        targetPitchIncrement = 1.0;
        baseSrRatio = 1.0;
        pitchSemitones = 0.0f;
        extraPitchSemitones = 0.0f;
        voiceVelocity = 1.0f;
        pitchSmoothingRate = 0.012f;
        engineSampleRate = 48000.0f;
        startFrame = 0;
        endFrame = 0;
        stretchEnabled = false;
        stretchBeats = 16.0f;
        grainPosA = 0.0;
        grainPosB = 0.0;
        grainPhase = 0.0;
        grainSizeFrames = 2048.0;
        envelopeState = EnvelopeState::OFF;
        envelopeLevel = 0.0f;
        attackStep = 0.01f;
        decayStep = 0.001f;
        sustainLevel = 1.0f;
        releaseStep = 0.01f;
        fastReleaseStep = 0.01f;
        targetGainL = 1.0f;
        targetGainR = 1.0f;
        currentGainL = 1.0f;
        currentGainR = 1.0f;
        gainSmoothingRate = 0.005f;
        age = 0;
    }

    void trigger(uint8_t pad,
                 const PadConfig& config,
                 const SampleData* sampleData,
                 float velocity,
                 float engSampleRate,
                 uint64_t currentAge,
                 float extraPitchSemitonesArg = 0.0f) noexcept {
        if (!sampleData || sampleData->frames <= 0 || !sampleData->left) {
            active = false;
            return;
        }

        padIndex = pad;
        chokeGroup = config.chokeGroup;
        mode = config.mode;
        sample = sampleData;
        age = currentAge;
        engineSampleRate = std::max(8000.0f, engSampleRate);
        extraPitchSemitones = extraPitchSemitonesArg;
        voiceVelocity = std::max(0.01f, std::min(1.0f, velocity));
        pitchSemitones = config.pitchSemitones + extraPitchSemitones;
        stretchEnabled = config.stretchEnabled;
        stretchBeats = std::max(0.25f, config.stretchBeats);

        startFrame = std::max(0, std::min(config.startFrame, sample->frames - 1));
        endFrame = (config.endFrame > startFrame && config.endFrame <= sample->frames)
                       ? config.endFrame
                       : sample->frames;

        position = static_cast<double>(startFrame);

        // Pitch calculations: ratio = 2^(semitones / 12) * (sampleRate / engineRate)
        baseSrRatio = static_cast<double>(sample->sampleRate) / static_cast<double>(engineSampleRate);
        double pitchRatio = std::pow(2.0, static_cast<double>(pitchSemitones) / 12.0);
        pitchIncrement = baseSrRatio * pitchRatio;
        targetPitchIncrement = pitchIncrement;
        increment = pitchIncrement;
        pitchSmoothingRate = std::max(0.002f, std::min(0.05f, 1.0f / (0.004f * engineSampleRate)));

        double trimLen = std::max(16.0, static_cast<double>(endFrame - startFrame));
        grainSizeFrames = std::min(2048.0, std::max(256.0, trimLen * 0.25));
        grainPhase = 0.0;
        grainPosA = position;
        grainPosB = position;

        // Equal power stereo panning law
        float panClamped = std::max(-1.0f, std::min(1.0f, config.pan));
        float panRad = (panClamped + 1.0f) * (0.25f * 3.14159265359f); // 0 to PI/2
        float effectiveGain = config.gain * voiceVelocity;

        targetGainL = std::cos(panRad) * effectiveGain;
        targetGainR = std::sin(panRad) * effectiveGain;
        currentGainL = targetGainL;
        currentGainR = targetGainR;

        // Click-free ADSR envelopes: minimum 2 ms fade-in and fade-out
        float minSamples2ms = std::max(96.0f, 0.002f * engineSampleRate);
        float attackSamples = std::max(minSamples2ms, (config.attackMs * 0.001f) * engineSampleRate);
        float decaySamples = std::max(minSamples2ms, (std::max(5.0f, config.decayMs) * 0.001f) * engineSampleRate);
        float releaseSamples = std::max(minSamples2ms, (config.releaseMs * 0.001f) * engineSampleRate);

        sustainLevel = std::max(0.0f, std::min(1.0f, config.sustain));
        attackStep = 1.0f / attackSamples;
        decayStep = (1.0f - sustainLevel) / decaySamples;
        releaseStep = 1.0f / releaseSamples;
        fastReleaseStep = 1.0f / minSamples2ms; // 2 ms clickless choke / voice steal

        envelopeLevel = 0.0f; // Always ramp in smoothly from 0 to eliminate initial DC click
        envelopeState = EnvelopeState::ATTACK;
        active = true;
    }

    void noteOff() noexcept {
        if (!active) return;
        if (mode == PlayMode::Gate || mode == PlayMode::Loop) {
            if (envelopeState != EnvelopeState::RELEASE && envelopeState != EnvelopeState::FAST_RELEASE) {
                envelopeState = EnvelopeState::RELEASE;
            }
        }
    }

    void fastRelease() noexcept {
        if (!active) return;
        if (envelopeState != EnvelopeState::FAST_RELEASE) {
            envelopeState = EnvelopeState::FAST_RELEASE;
        }
    }

    /** Updates live pitch/gain/pan targets smoothly while a voice is sounding (zero click/jump). */
    inline void updateLiveModulation(const PadConfig& config) noexcept {
        if (!active || !sample) return;
        const float nextPitch = config.pitchSemitones + extraPitchSemitones;
        if (std::abs(nextPitch - pitchSemitones) > 1e-4f) {
            pitchSemitones = nextPitch;
            targetPitchIncrement = baseSrRatio * std::pow(2.0, static_cast<double>(pitchSemitones) / 12.0);
        }
        const float panClamped = std::max(-1.0f, std::min(1.0f, config.pan));
        const float panRad = (panClamped + 1.0f) * (0.25f * 3.14159265359f);
        const float effectiveGain = config.gain * voiceVelocity;
        targetGainL = std::cos(panRad) * effectiveGain;
        targetGainR = std::sin(panRad) * effectiveGain;
    }

    inline float interpolateSample(const float* buffer, double pos, int32_t totalFrames, int32_t quality = 0) const noexcept {
        if (quality <= 0) {
            int32_t idx = static_cast<int32_t>(pos);
            if (idx < 0) return 0.0f;
            if (idx >= totalFrames - 1) return buffer[totalFrames - 1];
            float frac = static_cast<float>(pos - idx);
            return buffer[idx] * (1.0f - frac) + buffer[idx + 1] * frac;
        }
        return interpSampleQuality(buffer, pos, startFrame, std::min(totalFrames, endFrame + 1), quality);
    }

    inline double wrapInRange(double pos) const noexcept {
        double lo = static_cast<double>(startFrame);
        double hi = static_cast<double>(endFrame);
        double len = hi - lo;
        if (len <= 1.0) return lo;
        if (pos >= hi) {
            return lo + std::fmod(pos - lo, len);
        }
        if (pos < lo) {
            return lo;
        }
        return pos;
    }

    void renderAdd(float* outBuffer, int32_t numFrames, float currentBpm = 120.0f, int32_t resampleQuality = 0) noexcept {
        if (!active || !sample || !sample->left) return;

        const float* leftBuf = sample->left;
        const float* rightBuf = sample->right ? sample->right : sample->left;
        const int32_t totalFrames = sample->frames;

        double timeAdvanceStep = pitchIncrement;
        double grainStep = 1.0 / std::max(128.0, grainSizeFrames);
        if (stretchEnabled) {
            double trimFrames = std::max(1.0, static_cast<double>(endFrame - startFrame));
            double safeBpm = std::max(40.0, std::min(300.0, static_cast<double>(currentBpm)));
            double targetOutputSamples = (static_cast<double>(std::max(0.25f, stretchBeats)) * 60.0 / safeBpm)
                                         * static_cast<double>(engineSampleRate);
            timeAdvanceStep = trimFrames / std::max(static_cast<double>(engineSampleRate) * 0.02, targetOutputSamples);
        }

        for (int32_t i = 0; i < numFrames; ++i) {
            // 1. Advance ADSR Envelope State Machine
            if (envelopeState == EnvelopeState::ATTACK) {
                envelopeLevel += attackStep;
                if (envelopeLevel >= 1.0f) {
                    envelopeLevel = 1.0f;
                    envelopeState = (sustainLevel < 0.999f) ? EnvelopeState::DECAY : EnvelopeState::SUSTAIN;
                }
            } else if (envelopeState == EnvelopeState::DECAY) {
                envelopeLevel -= decayStep;
                if (envelopeLevel <= sustainLevel) {
                    envelopeLevel = sustainLevel;
                    envelopeState = EnvelopeState::SUSTAIN;
                }
            } else if (envelopeState == EnvelopeState::RELEASE) {
                envelopeLevel -= releaseStep;
                if (envelopeLevel <= 0.0001f) {
                    envelopeLevel = 0.0f;
                    envelopeState = EnvelopeState::OFF;
                    active = false;
                    break;
                }
            } else if (envelopeState == EnvelopeState::FAST_RELEASE) {
                envelopeLevel -= fastReleaseStep;
                if (envelopeLevel <= 0.0001f) {
                    envelopeLevel = 0.0f;
                    envelopeState = EnvelopeState::OFF;
                    active = false;
                    break;
                }
            }

            float sL = 0.0f;
            float sR = 0.0f;

            if (!stretchEnabled) {
                // Standard pitch-shifted interpolated playback
                sL = interpolateSample(leftBuf, position, totalFrames, resampleQuality);
                sR = interpolateSample(rightBuf, position, totalFrames, resampleQuality);
                position += pitchIncrement;
            } else {
                // Dual-Hann-window overlap-add time-stretch synced to project BPM & Pitch
                double prevPhase = grainPhase;
                grainPhase += grainStep;
                if (grainPhase >= 1.0) {
                    grainPhase -= 1.0;
                    grainPosA = position;
                }
                if (prevPhase < 0.5 && grainPhase >= 0.5) {
                    grainPosB = position;
                }

                float phaseA = static_cast<float>(grainPhase);
                float phaseB = phaseA + 0.5f;
                if (phaseB >= 1.0f) phaseB -= 1.0f;

                float wA = 0.5f * (1.0f - std::cos(2.0f * kPi * phaseA));
                float wB = 1.0f - wA;

                double rA = wrapInRange(grainPosA);
                double rB = wrapInRange(grainPosB);

                sL = interpolateSample(leftBuf, rA, totalFrames, resampleQuality) * wA +
                     interpolateSample(leftBuf, rB, totalFrames, resampleQuality) * wB;
                sR = interpolateSample(rightBuf, rA, totalFrames, resampleQuality) * wA +
                     interpolateSample(rightBuf, rB, totalFrames, resampleQuality) * wB;

                grainPosA += pitchIncrement;
                grainPosB += pitchIncrement;
                position += timeAdvanceStep;
            }

            // Smooth real-time pitch glide (silky Koala-style pitch bends, zero zipper noise)
            const double pDiff = targetPitchIncrement - pitchIncrement;
            if (std::abs(pDiff) > 1e-7) {
                pitchIncrement += pDiff * static_cast<double>(pitchSmoothingRate);
            } else {
                pitchIncrement = targetPitchIncrement;
            }

            // 3. Smooth gains & accumulate into stereo buffer
            currentGainL += (targetGainL - currentGainL) * gainSmoothingRate;
            currentGainR += (targetGainR - currentGainR) * gainSmoothingRate;

            outBuffer[i * 2]     += sL * envelopeLevel * currentGainL;
            outBuffer[i * 2 + 1] += sR * envelopeLevel * currentGainR;

            if (position < static_cast<double>(startFrame)) {
                position = static_cast<double>(startFrame);
            }

            if (position >= static_cast<double>(endFrame)) {
                if (mode == PlayMode::Loop) {
                    double loopLen = static_cast<double>(endFrame - startFrame);
                    if (loopLen > 1.0) {
                        position = static_cast<double>(startFrame) + std::fmod(position - static_cast<double>(endFrame), loopLen);
                    } else {
                        position = static_cast<double>(startFrame);
                    }
                } else {
                    envelopeState = EnvelopeState::FAST_RELEASE;
                }
            }
        }
    }
};

// =============================================================================
// DSP MODULES (Pre-allocated, Zero Heap Allocation in Audio Callback)
// =============================================================================

// 1. Andy Simper State Variable Filter (Trapezoidal SVF) - Clean Low/High Pass
struct SVFilter {
    float s1L{0.0f}, s2L{0.0f};
    float s1R{0.0f}, s2R{0.0f};

    // Smoothed parameter state
    float smoothCutoff{20000.0f};
    float smoothRes{0.0f};
    float smoothWet{1.0f};
    float smoothBypass{1.0f}; // 1.0 = bypassed, 0.0 = active

    void reset() noexcept {
        s1L = s2L = 0.0f;
        s1R = s2R = 0.0f;
        smoothCutoff = 20000.0f;
        smoothRes = 0.0f;
        smoothWet = 1.0f;
        smoothBypass = 1.0f;
    }

    inline void processSample(float& inL, float& inR,
                              float targetCutoff, float targetRes,
                              float targetType, float targetWet,
                              float targetBypass,
                              float sampleRate, float alpha) noexcept {
        // One-pole smoothing (~10ms) per sample
        smoothCutoff += (targetCutoff - smoothCutoff) * alpha;
        smoothRes    += (targetRes - smoothRes) * alpha;
        smoothWet    += (targetWet - smoothWet) * alpha;
        smoothBypass += (targetBypass - smoothBypass) * alpha;

        float effectiveWet = (1.0f - smoothBypass) * smoothWet;
        if (effectiveWet < 0.0001f) {
            // Filter is bypassed, smoothly passthrough dry
            return;
        }

        // Clamp cutoff to safe bounds [20 Hz .. Nyquist * 0.49]
        float maxFreq = sampleRate * 0.49f;
        float clampedCutoff = std::max(20.0f, std::min(maxFreq, smoothCutoff));
        float g = std::tan(3.14159265359f * clampedCutoff / sampleRate);
        float k = 2.0f - 1.95f * std::max(0.0f, std::min(0.98f, smoothRes));

        float a1 = 1.0f / (1.0f + g * (g + k));
        float a2 = g * a1;
        float a3 = g * a2;

        // Left Channel
        float v3L = inL - s2L;
        float v1L = a1 * s1L + a2 * v3L;
        float v2L = s2L + a2 * s1L + a3 * v3L;
        s1L = 2.0f * v1L - s1L;
        s2L = 2.0f * v2L - s2L;
        float lpL = v2L;
        float hpL = inL - k * v1L - v2L;
        float filteredL = (targetType > 0.5f) ? hpL : lpL;

        // Right Channel
        float v3R = inR - s2R;
        float v1R = a1 * s1R + a2 * v3R;
        float v2R = s2R + a2 * s1R + a3 * v3R;
        s1R = 2.0f * v1R - s1R;
        s2R = 2.0f * v2R - s2R;
        float lpR = v2R;
        float hpR = inR - k * v1R - v2R;
        float filteredR = (targetType > 0.5f) ? hpR : lpR;

        // In-place Wet/Dry crossfade
        inL = inL * (1.0f - effectiveWet) + filteredL * effectiveWet;
        inR = inR * (1.0f - effectiveWet) + filteredR * effectiveWet;
    }
};

// 2. Retro 8-Bit Bitcrusher with Quantization & Downsampling
struct BitCrusher {
    float holdL{0.0f};
    float holdR{0.0f};
    float phaseAcc{0.0f};

    float smoothDepth{0.0f};
    float smoothRate{1.0f};
    float smoothWet{1.0f};
    float smoothBypass{1.0f};

    void reset() noexcept {
        holdL = holdR = 0.0f;
        phaseAcc = 0.0f;
        smoothDepth = 0.0f;
        smoothRate = 1.0f;
        smoothWet = 1.0f;
        smoothBypass = 1.0f;
    }

    inline void processSample(float& inL, float& inR,
                              float targetDepth, float targetRate,
                              float targetWet, float targetBypass,
                              float alpha) noexcept {
        smoothDepth  += (targetDepth - smoothDepth) * alpha;
        smoothRate   += (targetRate - smoothRate) * alpha;
        smoothWet    += (targetWet - smoothWet) * alpha;
        smoothBypass += (targetBypass - smoothBypass) * alpha;

        float effectiveWet = (1.0f - smoothBypass) * smoothWet;
        if (effectiveWet < 0.0001f) {
            return;
        }

        // Downsampling (Sample and Hold)
        float rate = std::max(1.0f, std::min(32.0f, smoothRate));
        phaseAcc += 1.0f;
        if (phaseAcc >= rate) {
            phaseAcc -= rate;
            holdL = inL;
            holdR = inR;
        }

        // Bit Depth Quantization
        float depth = std::max(0.0f, std::min(1.0f, smoothDepth));
        float crushedL = holdL;
        float crushedR = holdR;

        if (depth > 0.001f) {
            // Steps from 64 (at min) down to 2 steps (at max 1-bit / 2-bit crunch)
            float steps = std::max(2.0f, 64.0f * (1.0f - depth * 0.97f));
            crushedL = std::round(holdL * steps) / steps;
            crushedR = std::round(holdR * steps) / steps;
        }

        inL = inL * (1.0f - effectiveWet) + crushedL * effectiveWet;
        inR = inR * (1.0f - effectiveWet) + crushedR * effectiveWet;
    }
};

// 3. Stereo Feedback Delay (Preallocated 2.0s ring buffer)
constexpr int32_t MAX_DELAY_SAMPLES = 96000; // 2.0 seconds at 48kHz
struct StereoDelay {
    float bufferL[MAX_DELAY_SAMPLES];
    float bufferR[MAX_DELAY_SAMPLES];
    int32_t writeIdx{0};

    float smoothTime{0.25f};
    float smoothFeedback{0.35f};
    float smoothWet{0.5f};
    float smoothBypass{1.0f};

    void init() noexcept {
        std::fill(std::begin(bufferL), std::end(bufferL), 0.0f);
        std::fill(std::begin(bufferR), std::end(bufferR), 0.0f);
        writeIdx = 0;
        smoothTime = 0.25f;
        smoothFeedback = 0.35f;
        smoothWet = 0.5f;
        smoothBypass = 1.0f;
    }

    inline void processSample(float& inL, float& inR,
                              float targetTime, float targetFeedback,
                              float targetWet, float targetBypass,
                              float sampleRate, float alpha) noexcept {
        smoothTime     += (targetTime - smoothTime) * alpha;
        smoothFeedback += (targetFeedback - smoothFeedback) * alpha;
        smoothWet      += (targetWet - smoothWet) * alpha;
        smoothBypass   += (targetBypass - smoothBypass) * alpha;

        float effectiveWet = (1.0f - smoothBypass) * smoothWet;

        // Delay in samples (clamped between 10ms and 1.95s, bounded inside MAX_DELAY_SAMPLES)
        float delaySec = std::max(0.01f, std::min(1.95f, smoothTime));
        float delaySamples = clampFloat(delaySec * sampleRate, 1.0f, static_cast<float>(MAX_DELAY_SAMPLES - 2));
        float feedback = std::max(0.0f, std::min(0.85f, smoothFeedback));

        // Linear interpolation read on ring buffer
        float readPos = static_cast<float>(writeIdx) - delaySamples;
        while (readPos < 0.0f) readPos += static_cast<float>(MAX_DELAY_SAMPLES);

        int32_t idx0 = static_cast<int32_t>(readPos) % MAX_DELAY_SAMPLES;
        int32_t idx1 = (idx0 + 1) % MAX_DELAY_SAMPLES;
        float frac = readPos - std::floor(readPos);

        float delayedL = bufferL[idx0] * (1.0f - frac) + bufferL[idx1] * frac;
        float delayedR = bufferR[idx0] * (1.0f - frac) + bufferR[idx1] * frac;

        // Write current input + feedback into delay line
        bufferL[writeIdx] = inL + delayedL * feedback;
        bufferR[writeIdx] = inR + delayedR * feedback;

        writeIdx = (writeIdx + 1) % MAX_DELAY_SAMPLES;

        if (effectiveWet >= 0.0001f) {
            inL = inL * (1.0f - effectiveWet) + delayedL * effectiveWet;
            inR = inR * (1.0f - effectiveWet) + delayedR * effectiveWet;
        }
    }
};

// 4. Freeverb Reverb (Schroeder-Moorer Architecture from scratch)
// 8 Parallel Comb Filters + 4 Series Allpass Filters per channel
constexpr int32_t NUM_COMBS = 8;
constexpr int32_t NUM_ALLPASS = 4;
constexpr int32_t MAX_COMB_BUF = 4096;
constexpr int32_t MAX_ALLPASS_BUF = 1600;

struct CombFilter {
    float buffer[MAX_COMB_BUF];
    int32_t bufSize{1200};
    int32_t bufIdx{0};
    float filterStore{0.0f};

    void init(int32_t size) noexcept {
        bufSize = std::min(size, MAX_COMB_BUF);
        bufIdx = 0;
        filterStore = 0.0f;
        std::fill(std::begin(buffer), std::end(buffer), 0.0f);
    }

    inline float process(float input, float feedback, float damp) noexcept {
        float output = buffer[bufIdx];
        filterStore = (output * (1.0f - damp)) + (filterStore * damp);
        buffer[bufIdx] = input + (filterStore * feedback);
        if (++bufIdx >= bufSize) bufIdx = 0;
        return output;
    }
};

struct AllpassFilter {
    float buffer[MAX_ALLPASS_BUF];
    int32_t bufSize{500};
    int32_t bufIdx{0};

    void init(int32_t size) noexcept {
        bufSize = std::min(size, MAX_ALLPASS_BUF);
        bufIdx = 0;
        std::fill(std::begin(buffer), std::end(buffer), 0.0f);
    }

    inline float process(float input) noexcept {
        float bufOut = buffer[bufIdx];
        float output = -input + bufOut;
        buffer[bufIdx] = input + (bufOut * 0.5f);
        if (++bufIdx >= bufSize) bufIdx = 0;
        return output;
    }
};

struct Freeverb {
    CombFilter combsL[NUM_COMBS];
    CombFilter combsR[NUM_COMBS];
    AllpassFilter allpassL[NUM_ALLPASS];
    AllpassFilter allpassR[NUM_ALLPASS];

    float smoothSize{0.5f};
    float smoothDamp{0.5f};
    float smoothWet{0.3f};
    float smoothBypass{1.0f};
    static constexpr int32_t PRE_DELAY_MAX = 8192; // ~170ms @ 48kHz for BPM-synced pre-delay
    float preDelayBuf[PRE_DELAY_MAX]{};
    int32_t preDelayWriteIdx{0};

    void init(float sampleRate) noexcept {
        float safeSr = std::min(std::max(8000.0f, sampleRate), 96000.0f);
        float scale = safeSr / 44100.0f;
        const int32_t combLengths[NUM_COMBS] = {1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617};
        const int32_t allpassLengths[NUM_ALLPASS] = {556, 441, 341, 225};

        for (int32_t i = 0; i < NUM_COMBS; ++i) {
            int32_t lenL = static_cast<int32_t>(combLengths[i] * scale);
            int32_t lenR = static_cast<int32_t>((combLengths[i] + 23) * scale); // Stereo spread
            combsL[i].init(lenL);
            combsR[i].init(lenR);
        }

        for (int32_t i = 0; i < NUM_ALLPASS; ++i) {
            int32_t lenL = static_cast<int32_t>(allpassLengths[i] * scale);
            int32_t lenR = static_cast<int32_t>((allpassLengths[i] + 23) * scale);
            allpassL[i].init(lenL);
            allpassR[i].init(lenR);
        }

        std::fill(std::begin(preDelayBuf), std::end(preDelayBuf), 0.0f);
        preDelayWriteIdx = 0;

        smoothSize = 0.5f;
        smoothDamp = 0.5f;
        smoothWet = 0.3f;
        smoothBypass = 1.0f;
    }

    inline void processSample(float& inL, float& inR,
                              float targetSize, float targetDamp,
                              float targetWet, float targetBypass,
                              float alpha,
                              int32_t preDelaySamps = 0) noexcept {
        smoothSize   += (targetSize - smoothSize) * alpha;
        smoothDamp   += (targetDamp - smoothDamp) * alpha;
        smoothWet    += (targetWet - smoothWet) * alpha;
        smoothBypass += (targetBypass - smoothBypass) * alpha;

        float effectiveWet = (1.0f - smoothBypass) * smoothWet;
        if (effectiveWet < 0.0001f) {
            return;
        }

        float feedback = 0.7f + 0.28f * std::max(0.0f, std::min(1.0f, smoothSize));
        float damp = std::max(0.0f, std::min(0.95f, smoothDamp * 0.4f));

        float rawMono = (inL + inR) * 0.015f; // Headroom gain reduction
        preDelayBuf[preDelayWriteIdx] = sanitizeFloat(rawMono);
        int32_t dSamps = std::max(0, std::min(PRE_DELAY_MAX - 1, preDelaySamps));
        int32_t rIdx = preDelayWriteIdx - dSamps;
        if (rIdx < 0) rIdx += PRE_DELAY_MAX;
        float inputMono = (dSamps > 0) ? preDelayBuf[rIdx] : rawMono;
        preDelayWriteIdx = (preDelayWriteIdx + 1) & (PRE_DELAY_MAX - 1);

        // 8 Parallel Comb Filters
        float outL = 0.0f;
        float outR = 0.0f;
        for (int32_t i = 0; i < NUM_COMBS; ++i) {
            outL += combsL[i].process(inputMono, feedback, damp);
            outR += combsR[i].process(inputMono, feedback, damp);
        }

        // 4 Series Allpass Filters
        for (int32_t i = 0; i < NUM_ALLPASS; ++i) {
            outL = allpassL[i].process(outL);
            outR = allpassR[i].process(outR);
        }

        // Blend wet reverb with dry signal
        inL = inL * (1.0f - effectiveWet) + outL * effectiveWet * 2.0f;
        inR = inR * (1.0f - effectiveWet) + outR * effectiveWet * 2.0f;
    }
};

// 5. Dynamic Range Compressor (Feedforward VCA with Attack & Release)
struct MasterCompressor {
    float envelopeDb{0.0f};

    float smoothThresh{-12.0f};
    float smoothRatio{4.0f};
    float smoothAttack{10.0f};
    float smoothRelease{100.0f};
    float smoothMakeup{0.0f};
    float smoothWet{1.0f};
    float smoothBypass{1.0f};

    void reset() noexcept {
        envelopeDb = 0.0f;
        smoothThresh = -12.0f;
        smoothRatio = 4.0f;
        smoothAttack = 10.0f;
        smoothRelease = 100.0f;
        smoothMakeup = 0.0f;
        smoothWet = 1.0f;
        smoothBypass = 1.0f;
    }

    inline void processSample(float& inL, float& inR,
                              float targetThresh, float targetRatio,
                              float targetAttack, float targetRelease,
                              float targetMakeup, float targetWet,
                              float targetBypass,
                              float sampleRate, float alpha) noexcept {
        smoothThresh   += (targetThresh - smoothThresh) * alpha;
        smoothRatio    += (targetRatio - smoothRatio) * alpha;
        smoothAttack   += (targetAttack - smoothAttack) * alpha;
        smoothRelease  += (targetRelease - smoothRelease) * alpha;
        smoothMakeup   += (targetMakeup - smoothMakeup) * alpha;
        smoothWet      += (targetWet - smoothWet) * alpha;
        smoothBypass   += (targetBypass - smoothBypass) * alpha;

        float effectiveWet = (1.0f - smoothBypass) * smoothWet;
        if (effectiveWet < 0.0001f) {
            return;
        }

        // 1. Peak detector
        float peak = std::max(std::abs(inL), std::abs(inR));
        float peakDb = (peak > 1e-6f) ? 20.0f * std::log10(peak) : -120.0f;

        // 2. Gain Computer
        float thresh = std::min(0.0f, std::max(-40.0f, smoothThresh));
        float ratio = std::max(1.0f, std::min(20.0f, smoothRatio));
        float gainReductionDb = 0.0f;

        if (peakDb > thresh) {
            gainReductionDb = (thresh - peakDb) * (1.0f - 1.0f / ratio);
        }

        // 3. Ballistics (Attack / Release Envelope)
        float attackMs = std::max(1.0f, smoothAttack);
        float releaseMs = std::max(10.0f, smoothRelease);
        float attCoeff = 1.0f - std::exp(-1.0f / (0.001f * attackMs * sampleRate));
        float relCoeff = 1.0f - std::exp(-1.0f / (0.001f * releaseMs * sampleRate));

        if (gainReductionDb < envelopeDb) {
            envelopeDb += (gainReductionDb - envelopeDb) * attCoeff; // Attack
        } else {
            envelopeDb += (gainReductionDb - envelopeDb) * relCoeff; // Release
        }

        // 4. Apply Gain Reduction + Makeup Gain
        float totalGainDb = envelopeDb + smoothMakeup;
        float linearGain = std::pow(10.0f, totalGainDb * 0.05f);

        float compL = inL * linearGain;
        float compR = inR * linearGain;

        inL = inL * (1.0f - effectiveWet) + compL * effectiveWet;
        inR = inR * (1.0f - effectiveWet) + compR * effectiveWet;
    }
};

// =============================================================================
// 10-CHANNEL MIXER x 10 INSERT PLUGIN SLOTS (Preallocated, Zero Heap in Audio)
// =============================================================================
struct RetiredPoolItem {
    uint8_t pluginType{0};
    int16_t poolIndex{-1};
};

struct MixerPluginSlotDsp {
    MixerPluginType activeType{MixerPluginType::NONE};
    int16_t poolIndex{-1};

    std::atomic<uint8_t> uiPluginType{0};
    std::atomic<uint8_t> bypassed{0};
    std::atomic<float> params[MAX_MIXER_SLOT_PARAMS];
    std::atomic<float> meterValues[5];

    // Lightweight inline per-slot DSP states (no large delay lines here)
    SVFilter svf;
    ThreeBandEqDsp eq3;
    BitCrusher crusher;
    MasterCompressor comp;
    float lfoPhase{0.0f};
    float limiterEnv{1.0f};
    float toneLpL{0.0f}, toneLpR{0.0f};
    // Free Clip (6 curves + DPC treble transient exciter + Erosion grit)
    float dpcHpStateL{0.0f}, dpcHpStateR{0.0f};
    float dpcFastEnv{0.0f}, dpcSlowEnv{0.0f};
    float erosionPhase{0.0f};
    uint32_t erosionRng{0x12345678u};
    float freeClipInMeter{0.0f}, freeClipOutMeter{0.0f}, freeClipGrMeter{0.0f};
    float freeClipDpcMeter{0.0f}, freeClipErosionMeter{0.0f};
    // Goodhertz Tupe inline state
    GhzTupeState ghzTupe;
    // Zampler Rack inline DSP states (zero heap, lock-free)
    Zampler::PuncherDSP puncherDsp;
    Zampler::TransientStereoDSP transientStereoDsp;
    Zampler::KarburatorDSP karburatorDsp;
    Zampler::SuperCompDSP superCompDsp;
    Zampler::TransientShapeDSP transientShapeDsp;

    // Smart Disable (FL Studio-style intelligent CPU rest mode, zero alloc/lock)
    uint32_t silentFrames{0};
    std::atomic<uint8_t> smartSleeping{0};
    std::atomic<uint8_t> wakeRequested{0};

    void init() noexcept {
        activeType = MixerPluginType::NONE;
        poolIndex = -1;
        uiPluginType.store(0, std::memory_order_relaxed);
        bypassed.store(0, std::memory_order_relaxed);
        for (size_t i = 0; i < MAX_MIXER_SLOT_PARAMS; ++i) {
            params[i].store(0.5f, std::memory_order_relaxed);
        }
        params[MAX_MIXER_SLOT_PARAMS - 1].store(0.0f, std::memory_order_relaxed);
        for (int i = 0; i < 5; ++i) {
            meterValues[i].store(0.0f, std::memory_order_relaxed);
        }
        silentFrames = 0;
        smartSleeping.store(0, std::memory_order_relaxed);
        wakeRequested.store(0, std::memory_order_relaxed);
        resetDsp();
    }

    void resetDsp() noexcept {
        svf.reset();
        eq3.reset();
        crusher.reset();
        comp.reset();
        lfoPhase = 0.0f;
        limiterEnv = 1.0f;
        toneLpL = toneLpR = 0.0f;
        dpcHpStateL = dpcHpStateR = 0.0f;
        dpcFastEnv = dpcSlowEnv = 0.0f;
        erosionPhase = 0.0f;
        erosionRng = 0x12345678u;
        freeClipInMeter = freeClipOutMeter = freeClipGrMeter = 0.0f;
        freeClipDpcMeter = freeClipErosionMeter = 0.0f;
        ghzTupe.reset();
        puncherDsp.reset();
        transientStereoDsp.reset();
        karburatorDsp.reset();
        superCompDsp.reset();
        transientShapeDsp.reset();
        silentFrames = 0;
        smartSleeping.store(0, std::memory_order_relaxed);
        wakeRequested.store(0, std::memory_order_relaxed);
        for (int i = 0; i < 5; ++i) {
            meterValues[i].store(0.0f, std::memory_order_relaxed);
        }
    }
};

struct MixerChannelDsp {
    std::atomic<float> volume{0.85f};
    std::atomic<float> pan{0.0f};   // 3D Spatial X: Left (-1) .. Right (+1)
    std::atomic<float> panY{0.0f};  // 3D Spatial Y: Back (-1) .. Front (+1)
    std::atomic<float> panZ{0.0f};  // 3D Spatial Z: Low (-1)  .. High/Air (+1)
    std::atomic<uint8_t> mute{0};
    std::atomic<uint8_t> solo{0};
    std::atomic<float> peakLevel{0.0f};
    std::atomic<float> peakLevelL{0.0f};
    std::atomic<float> peakLevelR{0.0f};

    float smoothGainL{0.85f * 0.707f};
    float smoothGainR{0.85f * 0.707f};
    float smoothVol{0.85f};
    SpatialPan3dDsp spatialPan;

    MixerPluginSlotDsp slots[NUM_MIXER_SLOTS];

    void init() noexcept {
        volume.store(0.85f, std::memory_order_relaxed);
        pan.store(0.0f, std::memory_order_relaxed);
        panY.store(0.0f, std::memory_order_relaxed);
        panZ.store(0.0f, std::memory_order_relaxed);
        mute.store(0, std::memory_order_relaxed);
        solo.store(0, std::memory_order_relaxed);
        peakLevel.store(0.0f, std::memory_order_relaxed);
        peakLevelL.store(0.0f, std::memory_order_relaxed);
        peakLevelR.store(0.0f, std::memory_order_relaxed);
        smoothGainL = 0.85f * 0.707f;
        smoothGainR = 0.85f * 0.707f;
        smoothVol = 0.85f;
        spatialPan.init();
        for (size_t s = 0; s < NUM_MIXER_SLOTS; ++s) {
            slots[s].init();
        }
    }
};

struct TimelineTrackDsp {
    SampleData* sample{nullptr};
    std::atomic<float> startBeat{0.0f};
    std::atomic<float> sourceBpm{120.0f};
    std::atomic<float> gain{0.9f};
    std::atomic<uint8_t> mute{0};
    std::atomic<uint8_t> stretchEnabled{1};
    std::atomic<float> trimStartNorm{0.0f};
    std::atomic<float> trimEndNorm{1.0f};
    std::atomic<float> lengthBeats{0.0f};
    std::atomic<uint8_t> loopEnabled{0};
    std::atomic<float> pitchSemitones{0.0f};
    std::atomic<float> pan{0.0f};
    std::atomic<uint8_t> solo{0};
    std::atomic<uint8_t> bypassMasterFx{0};
    std::atomic<int32_t> mixerChannel{-1};
    std::atomic<int32_t> cachedFrames{0};
    std::atomic<int32_t> cachedSampleRate{48000};

    double grainPosA{0.0};
    double grainPosB{0.0};
    double grainPhase{0.0};
    double grainSizeFrames{2048.0};
    double lastExpectedPos{-1000.0};

    void init() noexcept {
        sample = nullptr;
        startBeat.store(0.0f, std::memory_order_relaxed);
        sourceBpm.store(120.0f, std::memory_order_relaxed);
        gain.store(0.9f, std::memory_order_relaxed);
        mute.store(0, std::memory_order_relaxed);
        stretchEnabled.store(1, std::memory_order_relaxed);
        trimStartNorm.store(0.0f, std::memory_order_relaxed);
        trimEndNorm.store(1.0f, std::memory_order_relaxed);
        lengthBeats.store(0.0f, std::memory_order_relaxed);
        loopEnabled.store(0, std::memory_order_relaxed);
        pitchSemitones.store(0.0f, std::memory_order_relaxed);
        pan.store(0.0f, std::memory_order_relaxed);
        solo.store(0, std::memory_order_relaxed);
        bypassMasterFx.store(0, std::memory_order_relaxed);
        mixerChannel.store(-1, std::memory_order_relaxed);
        cachedFrames.store(0, std::memory_order_relaxed);
        cachedSampleRate.store(48000, std::memory_order_relaxed);
        grainPosA = 0.0;
        grainPosB = 0.0;
        grainPhase = 0.0;
        grainSizeFrames = 2048.0;
        lastExpectedPos = -1000.0;
    }

    inline double computeEffectiveBeats(float projectBpm) const noexcept {
        int32_t totalFrames = cachedFrames.load(std::memory_order_relaxed);
        int32_t sr = std::max(8000, cachedSampleRate.load(std::memory_order_relaxed));
        if (totalFrames <= 1) return 0.0;
        float t0 = clampFloat(trimStartNorm.load(std::memory_order_relaxed), 0.0f, 0.98f);
        float t1 = clampFloat(trimEndNorm.load(std::memory_order_relaxed), t0 + 0.01f, 1.0f);
        double trimDurSec = (static_cast<double>(totalFrames) * static_cast<double>(t1 - t0)) / static_cast<double>(sr);
        float customLen = lengthBeats.load(std::memory_order_relaxed);
        if (customLen > 0.05f) return static_cast<double>(customLen);
        bool stretchOn = (stretchEnabled.load(std::memory_order_relaxed) != 0);
        float effBpm = stretchOn
            ? clampFloat(sourceBpm.load(std::memory_order_relaxed), 40.0f, 300.0f)
            : clampFloat(projectBpm, 40.0f, 300.0f);
        return std::max(0.25, trimDurSec * static_cast<double>(effBpm) / 60.0);
    }

    inline void renderAdd(float* outInterleaved, int32_t frames, double beatAtStart, float projectBpm, float engineSr, bool anySolo = false, int32_t resampleQuality = 0) noexcept {
        if (!sample || sample->frames <= 1 || !sample->left) return;
        if (mute.load(std::memory_order_relaxed) != 0) return;
        if (anySolo && solo.load(std::memory_order_relaxed) == 0) return;
        float g = clampFloat(gain.load(std::memory_order_relaxed), 0.0f, 1.5f);
        if (g < 0.0005f) return;

        float panVal = clampFloat(pan.load(std::memory_order_relaxed), -1.0f, 1.0f);
        float panRad = (panVal + 1.0f) * (0.25f * kPi);
        float gainL = g * std::cos(panRad) * 1.41421356f;
        float gainR = g * std::sin(panRad) * 1.41421356f;

        float t0 = clampFloat(trimStartNorm.load(std::memory_order_relaxed), 0.0f, 0.98f);
        float t1 = clampFloat(trimEndNorm.load(std::memory_order_relaxed), t0 + 0.01f, 1.0f);
        int32_t sStart = std::max(0, std::min(sample->frames - 2, static_cast<int32_t>(t0 * sample->frames)));
        int32_t sEnd = std::max(sStart + 1, std::min(sample->frames - 1, static_cast<int32_t>(t1 * sample->frames)));
        double trimFrames = static_cast<double>(sEnd - sStart);

        double sb = static_cast<double>(std::max(0.0f, startBeat.load(std::memory_order_relaxed)));
        double projBpmD = static_cast<double>(clampFloat(projectBpm, 40.0f, 300.0f));
        double beatsPerFrame = projBpmD / (60.0 * static_cast<double>(engineSr));
        bool stretchOn = (stretchEnabled.load(std::memory_order_relaxed) != 0);
        float srcBpm = clampFloat(sourceBpm.load(std::memory_order_relaxed), 40.0f, 300.0f);
        float pitchSt = clampFloat(pitchSemitones.load(std::memory_order_relaxed), -24.0f, 24.0f);
        double pitchScale = std::pow(2.0, static_cast<double>(pitchSt) / 12.0);
        double srcRateRatio = (static_cast<double>(sample->sampleRate) / static_cast<double>(engineSr)) * pitchScale;

        double naturalTrimSec = trimFrames / static_cast<double>(std::max(8000, sample->sampleRate));
        double naturalBeats = stretchOn
            ? std::max(0.125, naturalTrimSec * static_cast<double>(srcBpm) / 60.0)
            : std::max(0.125, naturalTrimSec * projBpmD / 60.0);

        float customLenBeats = lengthBeats.load(std::memory_order_relaxed);
        bool loopOn = (loopEnabled.load(std::memory_order_relaxed) != 0);
        double clipMaxBeats = (customLenBeats > 0.05f) ? static_cast<double>(customLenBeats) : naturalBeats;
        double stretchFactorToCustom = (!loopOn && customLenBeats > 0.05f)
            ? (naturalBeats / static_cast<double>(customLenBeats))
            : 1.0;

        double tempoScale = (stretchOn ? (projBpmD / static_cast<double>(srcBpm)) : 1.0) * stretchFactorToCustom;
        double posStepPerFrame = srcRateRatio * tempoScale;

        const float* L = sample->left;
        const float* R = sample->right ? sample->right : sample->left;
        int32_t maxFrameExcl = std::min(sample->frames, sEnd + 1);

        auto readInterp = [L, R, sStart, sEnd, maxFrameExcl, resampleQuality](double pos, float& outL, float& outR) noexcept {
            if (pos < static_cast<double>(sStart) || pos >= static_cast<double>(sEnd)) {
                outL = 0.0f;
                outR = 0.0f;
                return;
            }
            if (resampleQuality <= 0) {
                int32_t i0 = static_cast<int32_t>(pos);
                float frac = static_cast<float>(pos - static_cast<double>(i0));
                outL = L[i0] + (L[i0 + 1] - L[i0]) * frac;
                outR = R[i0] + (R[i0 + 1] - R[i0]) * frac;
            } else {
                outL = interpSampleQuality(L, pos, sStart, maxFrameExcl, resampleQuality);
                outR = interpSampleQuality(R, pos, sStart, maxFrameExcl, resampleQuality);
            }
        };

        bool useOla = (stretchOn || (!loopOn && customLenBeats > 0.05f)) && (std::abs(tempoScale - 1.0) > 0.015);

        for (int32_t i = 0; i < frames; ++i) {
            double beat = beatAtStart + static_cast<double>(i) * beatsPerFrame;
            double elapsedBeats = beat - sb;
            if (elapsedBeats < 0.0 || elapsedBeats >= clipMaxBeats) continue;

            double localBeats = loopOn ? std::fmod(elapsedBeats, naturalBeats) : (elapsedBeats * stretchFactorToCustom);
            double effBpm = stretchOn ? static_cast<double>(srcBpm) : projBpmD;
            double targetPos = static_cast<double>(sStart) + ((localBeats * 60.0) / effBpm) * static_cast<double>(sample->sampleRate);
            if (targetPos >= static_cast<double>(sEnd)) continue;

            if (!useOla && std::abs(pitchScale - 1.0) < 0.001) {
                float sL = 0.0f, sR = 0.0f;
                readInterp(targetPos, sL, sR);
                outInterleaved[i * 2]     += sL * gainL;
                outInterleaved[i * 2 + 1] += sR * gainR;
                lastExpectedPos = targetPos + posStepPerFrame;
            } else {
                if (std::abs(targetPos - lastExpectedPos) > grainSizeFrames * 1.5) {
                    grainSizeFrames = std::max(512.0, std::min(4096.0, static_cast<double>(sample->sampleRate) * 0.045));
                    grainPosA = targetPos;
                    grainPosB = targetPos;
                    grainPhase = 0.0;
                }
                lastExpectedPos = targetPos + posStepPerFrame;

                double halfGrain = grainSizeFrames * 0.5;
                float wA = 0.5f * (1.0f - std::cos(static_cast<float>((2.0 * kPi * grainPhase) / grainSizeFrames)));
                float wB = 1.0f - wA;

                float sAL = 0.0f, sAR = 0.0f;
                float sBL = 0.0f, sBR = 0.0f;
                readInterp(grainPosA, sAL, sAR);
                readInterp(grainPosB, sBL, sBR);

                outInterleaved[i * 2]     += (sAL * wA + sBL * wB) * gainL;
                outInterleaved[i * 2 + 1] += (sAR * wA + sBR * wB) * gainR;

                grainPosA += srcRateRatio;
                grainPosB += srcRateRatio;
                grainPhase += 1.0;

                double macroAdvance = (posStepPerFrame - srcRateRatio) * halfGrain;
                if (grainPhase >= grainSizeFrames) {
                    grainPhase -= grainSizeFrames;
                    grainPosA = targetPos;
                }
                double nextPhB = grainPhase + halfGrain;
                if (nextPhB >= grainSizeFrames && (nextPhB - 1.0) < grainSizeFrames) {
                    grainPosB = targetPos + macroAdvance * 0.5;
                }
            }
        }
    }
};

constexpr size_t MAX_TIMELINE_PATTERN_SLOTS = 24;
constexpr size_t MAX_TIMELINE_SLOT_NOTES = 256;
constexpr size_t MAX_TIMELINE_PAT_CLIPS = 96;

struct TimelineSlotNote {
    uint8_t pad{0};
    uint16_t tick{0};
    float velocity{1.0f};
    float shift{0.0f};
    uint16_t durationTicks{2};
    float pitchOffset{0.0f};
};

struct TimelinePatternSlotDsp {
    int32_t lengthSteps{16};
    int32_t noteCount{0};
    TimelineSlotNote notes[MAX_TIMELINE_SLOT_NOTES];
};

struct TimelinePatternClipDsp {
    bool active{false};
    uint8_t patternIdx{0};
    float startBeat{0.0f};
    float lengthBeats{4.0f};
    bool mute{false};
};

struct TimelineArrangementSnapshot {
    TimelinePatternSlotDsp slots[MAX_TIMELINE_PATTERN_SLOTS];
    TimelinePatternClipDsp clips[MAX_TIMELINE_PAT_CLIPS];
    int32_t clipCount{0};
};

constexpr size_t MAX_AUTOMATION_CLIPS = 32;
constexpr size_t MAX_AUTOMATION_POINTS = 64;

enum AutomationTargetType : uint8_t {
    AUTO_GLOBAL_PARAM = 0,
    AUTO_PAD_GAIN = 1,
    AUTO_PAD_PITCH = 2,
    AUTO_PAD_PAN = 3,
    AUTO_MIXER_CH_VOL = 4,
    AUTO_MIXER_CH_PAN = 5,
    AUTO_MIXER_SLOT_PARAM = 6,
    AUTO_TIMELINE_TRACK_GAIN = 7,
    AUTO_TIMELINE_TRACK_PITCH = 8,
    AUTO_TIMELINE_TRACK_PAN = 9,
    AUTO_SYNFONEX_PARAM = 10
};

struct AutomationPointDsp {
    float beatOffset{0.0f};
    float valueNorm{0.5f};
};

struct AutomationClipDsp {
    bool active{false};
    bool mute{false};
    uint8_t targetType{0};
    int16_t targetId{0};
    int16_t targetSubId{0};
    int16_t targetParamId{0};
    float startBeat{0.0f};
    float lengthBeats{4.0f};
    float minVal{0.0f};
    float maxVal{1.0f};
    int32_t pointCount{0};
    int16_t patternIndex{-1}; // -1 = Song/Timeline global, >=0 = Pattern-Exclusive
    AutomationPointDsp points[MAX_AUTOMATION_POINTS];
};

struct AutomationSnapshot {
    AutomationClipDsp clips[MAX_AUTOMATION_CLIPS];
    int32_t clipCount{0};
};

class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine() override;

    bool start();
    void stop();
    void restartStream();
    bool restartStreamSync();
    void setPreferredAudioConfig(int32_t sampleRate, int32_t framesPerBurst) noexcept;
    void setBitPerfectMode(bool enabled, int32_t dacSampleRateHz) noexcept;
    bool isBitPerfectMode() const noexcept { return bitPerfectMode_.load(std::memory_order_relaxed); }
    bool isStreamExclusive() const noexcept { return streamIsExclusive_.load(std::memory_order_relaxed); }
    int32_t getStreamApiCode() const noexcept { return streamApiCode_.load(std::memory_order_relaxed); }
    void setSmartDisableEnabled(bool enabled) noexcept { smartDisableEnabled_.store(enabled, std::memory_order_relaxed); }
    bool isSmartDisableEnabled() const noexcept { return smartDisableEnabled_.load(std::memory_order_relaxed); }
    void setSmartHyperFocusEnabled(bool enabled) noexcept { smartHyperFocus_.store(enabled, std::memory_order_relaxed); }
    bool isSmartHyperFocusEnabled() const noexcept { return smartHyperFocus_.load(std::memory_order_relaxed); }
    int32_t getSmartSleepingPluginCount() const noexcept { return smartSleepingCount_.load(std::memory_order_relaxed); }
    int32_t getSmartActivePluginCount() const noexcept { return smartActiveCount_.load(std::memory_order_relaxed); }

    // Lock-free API callable from JNI / UI threads
    bool triggerPad(uint8_t index, float velocity, float pitchOffset = 0.0f) noexcept;
    bool releasePad(uint8_t index) noexcept;
    bool setParam(uint8_t id, float value) noexcept;
    float getParam(uint8_t id) const noexcept;
    bool setPadParam(uint8_t padIndex, uint8_t paramId, float value) noexcept;
    bool swapSample(uint8_t padIndex, SampleData* newSample) noexcept;
    bool stopAll() noexcept;

    // Memory reclamation called on non-audio threads
    void drainFreeQueue() noexcept;
    void drainRetiredPoolQueue() noexcept;

    // Optional Rust zero-copy mmap slot swap pipeline (active when ZAMPLER_USE_RUST_CORE=1)
    void setRustSlotPipeline(ZSlotPipeline* pipeline) noexcept {
        slotPipeline_.store(pipeline, std::memory_order_release);
    }
    bool isSlotInUse(uint64_t id, uint32_t gen) const noexcept {
        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
            if (voiceSlotId_[v].load(std::memory_order_acquire) == id &&
                voiceSlotGen_[v].load(std::memory_order_acquire) == gen) {
                return true;
            }
        }
        return false;
    }
    uint32_t getRetireDropCount() const noexcept {
        return retireDropCount_.load(std::memory_order_relaxed);
    }

    // SYNFONEX 3-Oscillator Wavetable Synth Plugin API (lock-free atomics)
    void setSynfonexEnabled(uint8_t padIndex, bool enabled) noexcept {
        synfonexBank_.setPadEnabled(padIndex, enabled);
    }
    bool isSynfonexEnabled(uint8_t padIndex) const noexcept {
        return synfonexBank_.isPadEnabled(padIndex);
    }
    void setSynfonexParam(uint8_t padIndex, uint8_t paramId, float value) noexcept {
        if (padIndex < NUM_PADS) synfonexBank_.instance(padIndex).setParam(paramId, value);
    }
    float getSynfonexParam(uint8_t padIndex, uint8_t paramId) const noexcept {
        return (padIndex < NUM_PADS) ? synfonexBank_.instance(padIndex).getParam(paramId) : 0.0f;
    }
    void loadSynfonexPreset(uint8_t padIndex, int32_t presetId) noexcept {
        if (padIndex < NUM_PADS) synfonexBank_.instance(padIndex).loadPreset(presetId);
    }
    bool pushSynfonexAutoEvent(uint8_t padIndex, uint8_t paramId, double tickPos, float value, uint8_t scope) noexcept {
        zampler::SynfonexAutoEvent ev{};
        ev.padId = padIndex;
        ev.paramId = paramId;
        ev.tickPosition = tickPos;
        ev.value = value;
        ev.scope = (scope == 1) ? zampler::SynfonexAutoScope::TIMELINE : zampler::SynfonexAutoScope::PATTERN;
        return synfonexBank_.pushAutoEvent(ev);
    }

    // Mixer 10-Channel x 10-Slot Control API (control thread / atomic)
    bool setMixerChannelVolume(uint8_t ch, float vol) noexcept;
    float getMixerChannelVolume(uint8_t ch) const noexcept;
    bool setMixerChannelPan(uint8_t ch, float pan) noexcept;
    float getMixerChannelPan(uint8_t ch) const noexcept;
    bool setMixerChannelSpatialPan(uint8_t ch, float x, float y, float z) noexcept;
    float getMixerChannelPanY(uint8_t ch) const noexcept;
    float getMixerChannelPanZ(uint8_t ch) const noexcept;
    bool setMixerChannelMute(uint8_t ch, bool mute) noexcept;
    bool getMixerChannelMute(uint8_t ch) const noexcept;
    bool setMixerChannelSolo(uint8_t ch, bool solo) noexcept;
    bool getMixerChannelSolo(uint8_t ch) const noexcept;
    float getMixerChannelPeak(uint8_t ch) const noexcept;
    float getMixerChannelPeakL(uint8_t ch) const noexcept;
    float getMixerChannelPeakR(uint8_t ch) const noexcept;

    bool setMixerSlotPlugin(uint8_t ch, uint8_t slot, uint8_t pluginType) noexcept;
    uint8_t getMixerSlotPlugin(uint8_t ch, uint8_t slot) const noexcept;
    bool setMixerSlotBypass(uint8_t ch, uint8_t slot, bool bypassed) noexcept;
    bool getMixerSlotBypass(uint8_t ch, uint8_t slot) const noexcept;
    bool setMixerSlotParam(uint8_t ch, uint8_t slot, uint8_t paramIdx, float normValue) noexcept;
    float getMixerSlotParam(uint8_t ch, uint8_t slot, uint8_t paramIdx) const noexcept;
    void getMixerSlotMeters(uint8_t ch, uint8_t slot, float* outMeters5) const noexcept;
    void getOttMeters(uint8_t ch, uint8_t slot, float* outMeters9) const noexcept;
    void getSidechainMeters(uint8_t ch, uint8_t slot, float* outMeters12) const noexcept;
    void setMixerEqMonitorSlot(int32_t ch, int32_t slot) noexcept;
    bool readMixerEqTelemetry(float* out138) const noexcept;

    // Real-time telemetry readouts (wait-free atomics)
    float getPeakLevel() const noexcept { return peakLevel_.load(std::memory_order_relaxed); }
    float getMasterPeakL() const noexcept { return masterPeakL_.load(std::memory_order_relaxed); }
    float getMasterPeakR() const noexcept { return masterPeakR_.load(std::memory_order_relaxed); }
    float getMasterLufs() const noexcept { return masterLufs_.load(std::memory_order_relaxed); }
    float getMasterCorrelation() const noexcept { return masterCorrelation_.load(std::memory_order_relaxed); }
    bool readLiveScopeStereo(float* outL, float* outR, int32_t count) const noexcept;
    float getTimelinePlayheadBeat() const noexcept { return timelinePlayheadBeat_.load(std::memory_order_relaxed); }
    float getCpuLoad() const noexcept { return cpuLoad_.load(std::memory_order_relaxed); }
    int32_t getXRunCount() noexcept;
    float getLatencyMillis() const noexcept { return latencyMillis_.load(std::memory_order_relaxed); }
    int32_t getSampleRate() const noexcept { return sampleRate_; }
    int32_t getFramesPerBurst() const noexcept { return framesPerBurst_; }
    int32_t getBufferSize() const noexcept { return bufferSizeInFrames_.load(std::memory_order_relaxed); }
    bool isRunning() const noexcept { return isRunning_.load(std::memory_order_relaxed); }
    int32_t getActiveVoiceCount() const noexcept { return activeVoiceCount_.load(std::memory_order_relaxed); }

    // Timeline track API (FL-style audio track clips + smart BPM sync + pattern arrangement)
    bool swapTimelineClip(uint8_t trackIdx, SampleData* newSample) noexcept;
    bool setTimelineTrackParam(uint8_t trackIdx, uint8_t paramId, float value) noexcept;
    float getTimelineTrackParam(uint8_t trackIdx, uint8_t paramId) const noexcept;
    bool isTimelineTrackLoaded(uint8_t trackIdx) const noexcept;
    int32_t getTimelineTrackFrames(uint8_t trackIdx) const noexcept;
    int32_t getTimelineTrackSampleRate(uint8_t trackIdx) const noexcept;
    bool saveTimelineClipToWav(uint8_t trackIdx, const char* filePath) const noexcept;
    void setTimelineSongMode(bool songMode) noexcept { timelineSongMode_.store(songMode, std::memory_order_relaxed); }
    bool isTimelineSongMode() const noexcept { return timelineSongMode_.load(std::memory_order_relaxed); }
    void setTimelineLoop(bool loopEnabled, float loopEndBeat) noexcept;
    bool seekTimelineBeat(float beat) noexcept;
    void setTimelinePatternSlot(int32_t slotIdx, int32_t lengthSteps, int32_t count,
                                const int32_t* pads, const int32_t* ticks,
                                const float* velocities, const float* shifts,
                                const int32_t* durationTicks, const float* pitchOffsets) noexcept;
    void setTimelinePatternClips(int32_t count, const int32_t* patternIndices,
                                 const float* startBeats, const float* lengthBeats,
                                 const int32_t* mutes) noexcept;
    bool cloneTimelineClip(uint8_t srcTrackIdx, uint8_t dstTrackIdx) noexcept;
    void setTimelineAutomationClips(
        int32_t count,
        const int32_t* targetTypes,
        const int32_t* targetIds,
        const int32_t* targetSubIds,
        const int32_t* targetParamIds,
        const float* startBeats,
        const float* lengthBeats,
        const float* minVals,
        const float* maxVals,
        const int32_t* mutes,
        const int32_t* pointCounts,
        const float* flatPointBeats,
        const float* flatPointValues,
        const int32_t* patternIndices = nullptr) noexcept;

    // Koala Pad Swap / Copy / Merge / Append API
    bool swapPads(uint8_t padA, uint8_t padB) noexcept;
    bool copyPad(uint8_t srcIdx, uint8_t dstIdx) noexcept;
    bool mergePads(uint8_t srcIdx, uint8_t dstIdx) noexcept;
    bool appendPadToEnd(uint8_t srcIdx, uint8_t dstIdx) noexcept;

    // Media Browser Audio Preview Voice
    bool loadAndPlayPreview(SampleData* sample, bool loop) noexcept;
    bool stopPreview() noexcept;
    bool seekPreview(float normPos) noexcept;
    void setPreviewLoop(bool loop) noexcept { previewLoop_.store(loop, std::memory_order_relaxed); }
    void setPreviewVolume(float vol) noexcept { previewVolume_.store(clampFloat(vol, 0.0f, 1.5f), std::memory_order_relaxed); }
    bool isPreviewPlaying() const noexcept { return previewPlaying_.load(std::memory_order_relaxed); }
    float getPreviewPositionNorm() const noexcept { return previewPositionNorm_.load(std::memory_order_relaxed); }

    // Koala & FL Studio Offline Render Engine (WAV 16/24/32f, MP3 128/192/320, 44.1..96kHz, 512-pt Sinc, Oversampling, Tail Modes)
    bool renderOfflineToFile(const char* filePath, int32_t mode, int32_t format,
                             int32_t repeatCount, float tailSeconds,
                             bool normalize, bool includeMasterFx) noexcept;
    bool renderOfflineToFileEx(const char* filePath, int32_t mode, int32_t format,
                               int32_t targetSampleRate, int32_t interpolationMode,
                               int32_t oversampleFactor, int32_t tailMode,
                               float tailSeconds, bool ditherEnabled,
                               bool normalize, bool includeMasterFx,
                               int32_t repeatCount) noexcept;
    void setLiveOversampling(int32_t factor) noexcept;
    int32_t getLiveOversampling() const noexcept { return liveOversampling_.load(std::memory_order_relaxed); }
    float getRenderProgress() const noexcept { return renderProgress_.load(std::memory_order_relaxed); }
    void cancelOfflineRender() noexcept { renderCancelRequested_.store(true, std::memory_order_relaxed); }

    // Pattern Render & Consolidation (RAW vs WITH_FX, External Export vs Target Pad)
    bool renderPatternOfflinePcm(
        int32_t slotIdx,
        bool includeInsertsAndSends,
        bool includeMasterFx,
        int32_t targetSampleRate,
        int32_t interpolationMode,
        int32_t oversampleFactor,
        float tailSeconds,
        bool normalize,
        std::vector<float>& outInterleaved,
        int32_t& outSampleRate) noexcept;
    bool renderPatternToFile(
        int32_t slotIdx,
        const char* filePath,
        int32_t format,
        bool includeInsertsAndSends,
        bool includeMasterFx,
        int32_t targetSampleRate,
        int32_t interpolationMode,
        int32_t oversampleFactor,
        float tailSeconds,
        bool ditherEnabled,
        bool normalize,
        int32_t repeatCount) noexcept;
    bool consolidatePatternToPad(
        int32_t slotIdx,
        uint8_t targetPadIdx,
        bool includeInsertsAndSends,
        bool includeMasterFx,
        int32_t targetSampleRate,
        float tailMs = 250.0f,
        float maxTailFlushMs = 2000.0f,
        bool preserveLoopMode = true,
        float* outMipmapPeaks1344 = nullptr,
        int32_t* outFrames = nullptr) noexcept;

    // Master Bus Live Performance Recorder (lock-free SPSC ring drained by background writer)
    bool startMasterRecording(const char* tempRawPath, bool recordMasterBus) noexcept;
    bool stopMasterRecordingAndExport(
        const char* outFilePath,
        int32_t format,
        int32_t targetSampleRate = 48000,
        bool normalize = true) noexcept;
    void cancelMasterRecording() noexcept;
    bool isMasterRecording() const noexcept { return masterRecActive_.load(std::memory_order_relaxed); }
    int64_t getMasterRecordedFrames() const noexcept { return static_cast<int64_t>(masterRecTotalFrames_.load(std::memory_order_relaxed)); }

    // In-App Video+Audio Recorder Master PCM Tap (wait-free SPSC ring; never blocks DSP)
    bool startInAppRecAudioTap() noexcept;
    void stopInAppRecAudioTap() noexcept;
    int32_t drainInAppRecAudio(float* outInterleaved, int32_t maxFloats) noexcept;
    bool isInAppRecAudioActive() const noexcept { return inAppRecActive_.load(std::memory_order_acquire); }
    int64_t getInAppRecAudioDropped() const noexcept { return static_cast<int64_t>(inAppRecDroppedFloats_.load(std::memory_order_relaxed)); }
    int32_t getInAppRecAudioSampleRate() const noexcept { return sampleRate_ > 0 ? sampleRate_ : 48000; }

    // Unified Rust Engine Bridge (ABI v3 — links libzampler_ffi.a when ENABLE_RUST_BRIDGE=ON)
    void getRustBridgeInfo(char* outBuf, size_t outCap) const noexcept { rustAdapter_.formatBridgeInfo(outBuf, outCap); }
    int32_t getRustAbiVersion() const noexcept { return static_cast<int32_t>(rustAdapter_.abiVersion()); }
    bool isRustCoreLinked() const noexcept { return zampler::RustEngineAdapter::isRustLinked(); }
    void setRustRecorderConfig(int32_t fps, int32_t codec, int32_t width, int32_t height, int32_t bitrateMbps, int32_t ringMb, int32_t sampleRateHz, bool appOnly) noexcept;
    void updateRustRecorderTelemetry(const int64_t* stats9) noexcept;
    void getRustRecorderStats(int64_t* outStats9) const noexcept;

    // Pad config & EQ getters for UI sync
    PadConfig getPadConfig(uint8_t padIndex) const noexcept;
    int8_t getPadMixerChannel(uint8_t padIndex) const noexcept;
    bool isPadStretchEnabled(uint8_t padIndex) const noexcept;
    float getPadStretchBeats(uint8_t padIndex) const noexcept;
    bool isPadEqEnabled(uint8_t padIndex) const noexcept;
    float getPadEqParam(uint8_t padIndex, uint8_t eqParamId) const noexcept;
    void setEqMonitorPad(int32_t padIndex) noexcept;
    bool readLiveEqTelemetry(float* out134) const noexcept;
    bool isPadLoaded(uint8_t padIndex) const noexcept;
    int32_t getPadFrames(uint8_t padIndex) const noexcept;
    int32_t getPadStartFrame(uint8_t padIndex) const noexcept;
    int32_t getPadEndFrame(uint8_t padIndex) const noexcept;
    int32_t getPadSampleRate(uint8_t padIndex) const noexcept;
    float getPadPlayhead(uint8_t padIndex) const noexcept;
    bool setPadBounds(uint8_t padIndex, int32_t startFrame, int32_t endFrame) noexcept;
    int32_t findZeroCrossing(uint8_t padIndex, int32_t targetFrame, int32_t searchRadius) const noexcept;
    bool getWaveformPeaks(uint8_t padIndex, int32_t numPoints, float* outMinMax) const noexcept;
    bool getWaveformDetail(uint8_t padIndex, int32_t numPoints, float* outMinMaxRms) const noexcept;
    bool getWaveformSamplesRange(uint8_t padIndex, int32_t startFrame, int32_t frameCount, int32_t outCount, float* outSamples) const noexcept;

    // Per-Pad Mini Sidechain (Duck + Dynamic Mask + Gullfoss Adaptive EQ) — lock-free, multi-source bitmask
    void setPadSidechainSource(uint8_t targetPad, uint8_t sourcePad, bool enabled) noexcept {
        if (targetPad >= NUM_PADS || sourcePad >= NUM_PADS || targetPad == sourcePad) return;
        const uint64_t bit = (uint64_t(1) << sourcePad);
        if (enabled) scSrcMask_[targetPad].fetch_or(bit, std::memory_order_relaxed);
        else scSrcMask_[targetPad].fetch_and(~bit, std::memory_order_relaxed);
    }
    uint64_t getPadSidechainMask(uint8_t targetPad) const noexcept {
        return (targetPad < NUM_PADS) ? scSrcMask_[targetPad].load(std::memory_order_relaxed) : 0ULL;
    }
    void setPadSidechainParams(uint8_t targetPad, float duckAmt, float releaseMs, float maskAmt, float adaptAmt) noexcept {
        if (targetPad >= NUM_PADS) return;
        scDuckAmt_[targetPad].store(duckAmt < 0.0f ? 0.0f : (duckAmt > 1.0f ? 1.0f : duckAmt), std::memory_order_relaxed);
        scReleaseMs_[targetPad].store(releaseMs < 15.0f ? 15.0f : (releaseMs > 600.0f ? 600.0f : releaseMs), std::memory_order_relaxed);
        scMaskAmt_[targetPad].store(maskAmt < 0.0f ? 0.0f : (maskAmt > 1.0f ? 1.0f : maskAmt), std::memory_order_relaxed);
        scAdaptAmt_[targetPad].store(adaptAmt < 0.0f ? 0.0f : (adaptAmt > 1.0f ? 1.0f : adaptAmt), std::memory_order_relaxed);
    }
    void getPadSidechainParams(uint8_t targetPad, float* out5) const noexcept {
        if (!out5) return;
        if (targetPad >= NUM_PADS) {
            for (int i = 0; i < 5; ++i) out5[i] = 0.0f;
            return;
        }
        const float relRaw = scReleaseMs_[targetPad].load(std::memory_order_relaxed);
        out5[0] = scDuckAmt_[targetPad].load(std::memory_order_relaxed);
        out5[1] = (relRaw < 1.0f) ? 120.0f : relRaw;
        out5[2] = scMaskAmt_[targetPad].load(std::memory_order_relaxed);
        out5[3] = scAdaptAmt_[targetPad].load(std::memory_order_relaxed);
        out5[4] = scGrRead_[targetPad].load(std::memory_order_relaxed);
    }
    float getPadSidechainGr(uint8_t targetPad) const noexcept {
        return (targetPad < NUM_PADS) ? scGrRead_[targetPad].load(std::memory_order_relaxed) : 0.0f;
    }
    void getPadSidechainTelemetry(uint8_t targetPad, float* out3) const noexcept {
        if (!out3) return;
        if (targetPad >= NUM_PADS) {
            out3[0] = 0.0f; out3[1] = 0.0f; out3[2] = 0.0f;
            return;
        }
        out3[0] = scKeyPeakRead_[targetPad].load(std::memory_order_relaxed);
        out3[1] = scGrRead_[targetPad].load(std::memory_order_relaxed);
        out3[2] = scTargetPeakRead_[targetPad].load(std::memory_order_relaxed);
    }

    // Offline DSP operations (called on background thread; swapSample handles lock-free audio thread swap)
    bool normalizeSample(uint8_t padIndex) noexcept;
    bool reverseSample(uint8_t padIndex) noexcept;
    bool fadeSample(uint8_t padIndex, bool isFadeIn, int32_t fadeFrames) noexcept;
    bool savePadToWav(uint8_t padIndex, const char* filePath) const noexcept;

    // Step Sequencer & Live Recording API (Lock-free UI->Audio)
    bool setPlaying(bool play) noexcept;
    bool isPlaying() const noexcept { return isPlaying_.load(std::memory_order_relaxed); }
    bool setRecording(bool rec) noexcept;
    bool isRecording() const noexcept { return isRecording_.load(std::memory_order_relaxed); }
    void setRecQuantizeMode(int32_t mode) noexcept { recQuantizeMode_.store(mode < 0 ? 0 : (mode > 6 ? 6 : mode), std::memory_order_relaxed); }
    int32_t getRecQuantizeMode() const noexcept { return recQuantizeMode_.load(std::memory_order_relaxed); }
    uint64_t getActivePadPlaybackMask() const noexcept { return activePadPlaybackMask_.load(std::memory_order_relaxed); }
    bool setBpm(float bpm) noexcept;
    float getBpm() const noexcept { return bpm_.load(std::memory_order_relaxed); }
    bool setSwing(float swing) noexcept;
    float getSwing() const noexcept { return swing_.load(std::memory_order_relaxed); }
    bool setPatternLength(int32_t length) noexcept;
    int32_t getPatternLength() const noexcept { return patternLength_.load(std::memory_order_relaxed); }
    void setActivePatternIndex(int32_t idx) noexcept { activePatternIndex_.store(idx < 0 ? 0 : idx, std::memory_order_relaxed); }
    int32_t getActivePatternIndex() const noexcept { return activePatternIndex_.load(std::memory_order_relaxed); }
    int32_t getCurrentStep() const noexcept { return currentPlayheadStep_.load(std::memory_order_relaxed); }
    void setMetronome(bool enable) noexcept { metronomeEnabled_.store(enable, std::memory_order_relaxed); }
    bool isMetronomeEnabled() const noexcept { return metronomeEnabled_.load(std::memory_order_relaxed); }
    bool setStep(uint8_t pad, uint8_t step, bool active, float velocity) noexcept;
    bool setStepExtended(uint8_t pad, uint16_t tick, bool active, float velocity, float shift, uint16_t durationTicks) noexcept;
    bool setStepShift(uint8_t pad, uint16_t tick, float shift) noexcept;
    bool getStep(uint8_t pad, uint8_t step, bool& outActive, float& outVelocity) const noexcept;
    bool getTick(uint8_t pad, uint16_t tick, bool& outActive, float& outVelocity, float& outShift, uint16_t& outDurTicks) const noexcept;
    float getStepShift(uint8_t pad, uint16_t tick) const noexcept;
    uint16_t getStepDurationTicks(uint8_t pad, uint16_t tick) const noexcept;
    float getPlayheadStepFloat() const noexcept { return currentPlayheadFloat_.load(std::memory_order_relaxed); }
    bool applyPatternSnapshot(int32_t lengthSteps,
                              int32_t count,
                              const int32_t* pads,
                              const int32_t* ticks,
                              const float* velocities,
                              const float* shifts,
                              const int32_t* durationTicks,
                              const float* pitchOffsets = nullptr) noexcept;
    bool clearPattern() noexcept;
    bool clearPadPattern(uint8_t pad) noexcept;
    bool loadPresetPattern(int32_t presetId) noexcept;
    uint32_t getPatternVersion() const noexcept { return patternVersion_.load(std::memory_order_relaxed); }
    bool getMelodicNote(size_t slotIndex, uint8_t& outPad, uint16_t& outTick, float& outVel, float& outShift, uint16_t& outDur, float& outPitch) const noexcept;

    // CPU Topology & Thread Affinity helpers (graceful fallback if unavailable)
    bool pinBackgroundThreadToEfficiencyCores() const noexcept {
        return zampler::pinCurrentThreadToEfficiencyCores(cpuTopology_);
    }
    bool isAudioThreadPinnedToBigCores() const noexcept {
        return audioThreadAffinityApplied_.load(std::memory_order_relaxed);
    }
    void getCpuTopologySummary(char* outBuf, size_t outCap) const noexcept {
        zampler::formatTopologySummary(cpuTopology_, outBuf, outCap);
    }

    // Oboe callbacks (Real-time Audio Thread)
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *audioStream,
        void *audioData,
        int32_t numFrames) noexcept override;

    void onErrorBeforeClose(oboe::AudioStream *audioStream, oboe::Result error) override;
    void onErrorAfterClose(oboe::AudioStream *audioStream, oboe::Result error) override;

private:
    void preTouchMemory() noexcept;
    void initBuiltinSamples() noexcept;
    void freeBuiltinSamples() noexcept;
    void initDefaultPattern() noexcept;
    void triggerPadImmediate(uint8_t pad, float velocity, int32_t gateHoldFrames, float pitchOffset = 0.0f) noexcept;
    void scheduleTickBoundary(int32_t tickIndex, double baseStep16Frames, float curSwing, int32_t totalTicks) noexcept;
    void clearScheduledTriggers() noexcept;
    void renderMetronome(float* buffer, int32_t frames) noexcept;
    void processMixerSlot(uint8_t chIdx, uint8_t slotIdx, MixerPluginSlotDsp& slot, float* buf, int32_t frames, float sr, float alpha, const bool* padActive) noexcept;
    void renderAudioChunk(float* chunkOut, int32_t chunkFrames, int32_t resampleQuality = 0) noexcept;
    void renderOutputChunk(float* chunkOut, int32_t outFrames, int32_t osFactor, int32_t resampleQuality) noexcept;

    bool openStreamLocked();
    void closeStreamLocked();

    std::mutex streamMutex_; // NEVER acquired inside onAudioReady! Control/UI lifecycle only.
    std::mutex poolMutex_;   // Protects non-audio pool slot allocation in setMixerSlotPlugin. NEVER touched on audio thread!
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<bool> isRunning_{false};
    std::atomic<bool> shuttingDown_{false};
    std::atomic<bool> restartPending_{false};
    int32_t preferredSampleRate_{48000};
    int32_t preferredFramesPerBurst_{192};
    int32_t sampleRate_{48000};
    int32_t framesPerBurst_{192};
    std::atomic<int32_t> bufferSizeInFrames_{384};
    std::atomic<bool> bitPerfectMode_{false};
    std::atomic<int32_t> dacSampleRate_{0};
    std::atomic<bool> streamIsExclusive_{false};
    std::atomic<int32_t> streamApiCode_{0}; // 0 = Unknown, 1 = OpenSLES, 2 = AAudio

    // Preallocated fixed voice pool (VOICE_POOL_SIZE = 32)
    alignas(64) Voice voices_[VOICE_POOL_SIZE];
    int32_t activeGateFrames_[VOICE_POOL_SIZE]{0};
    uint64_t voiceAgeCounter_{0};

    // Pad configurations (owned and modified via audio thread commands)
    PadConfig padConfigs_[NUM_PADS];
    PadEqParams padEqParams_[NUM_PADS];
    ThreeBandEqDsp padEqDsps_[NUM_PADS];
    SVFilter padFilters_[NUM_PADS];

    // Wait-free live pad modulation atomics (never flood/drop in commandQueue_ during 120Hz drags)
    alignas(64) std::atomic<float> padLivePitch_[NUM_PADS];
    alignas(64) std::atomic<float> padLiveGain_[NUM_PADS];
    alignas(64) std::atomic<float> padLivePan_[NUM_PADS];
    alignas(64) std::atomic<float> padLiveFilterCutoff_[NUM_PADS];
    // Explicit atomic Master(-1)-to-channel(0..9) routing mirror (zero locks on audio callback)
    alignas(64) std::atomic<int32_t> padMixerChannel_[NUM_PADS];
    alignas(64) std::atomic<float> padLiveFilterRes_[NUM_PADS];
    alignas(64) std::atomic<uint8_t> padLiveModDirty_[NUM_PADS];

    // Lock-free real-time Pre/Post EQ FFT monitor ring (zero alloc, zero mutex)
    static constexpr uint32_t EQ_RING_SIZE = 1024;
    static constexpr uint32_t EQ_RING_MASK = EQ_RING_SIZE - 1;
    std::atomic<int32_t> eqMonitorPad_{-1};
    std::atomic<uint32_t> eqRingWriteIdx_{0};
    alignas(64) float eqPreRing_[EQ_RING_SIZE]{};
    alignas(64) float eqPostRing_[EQ_RING_SIZE]{};

    // Preallocated per-chunk mix buses & sidechain key dry snapshots (zero heap allocations)
    alignas(64) float padMixBuffers_[NUM_PADS][MAX_AUDIO_CHUNK_FRAMES * 2];
    alignas(64) float channelMixBuffers_[NUM_MIXER_CHANNELS][MAX_AUDIO_CHUNK_FRAMES * 2];
    alignas(64) float sidechainChannelDry_[NUM_MIXER_CHANNELS][MAX_AUDIO_CHUNK_FRAMES * 2];
    alignas(64) float osScratchBuffer_[MAX_AUDIO_CHUNK_FRAMES * 2];
    alignas(64) float directOutScratch_[MAX_AUDIO_CHUNK_FRAMES * 2];
    bool sidechainChannelHasSignal_[NUM_MIXER_CHANNELS]{false};
    std::atomic<bool> smartDisableEnabled_{true};
    std::atomic<bool> smartHyperFocus_{false};
    std::atomic<int32_t> smartSleepingCount_{0};
    std::atomic<int32_t> smartActiveCount_{0};
    std::atomic<int32_t> liveOversampling_{1};
    float decimLp1L_{0.0f}, decimLp1R_{0.0f};
    float decimLp2L_{0.0f}, decimLp2R_{0.0f};
    static constexpr int32_t DECIM_FIR_TAPS = 31;
    static constexpr int32_t DECIM_FIR_RING = 32;
    float decimFirL_[DECIM_FIR_RING]{};
    float decimFirR_[DECIM_FIR_RING]{};
    int32_t decimFirIdx_{0};

    // 10-Channel Mixer + MAIN Master Bus (index 10), each with 10 Plugin Slots + preallocated DSP pools
    alignas(64) MixerChannelDsp mixerChannels_[TOTAL_MIXER_BUSES];
    ChannelDelayPoolItem delayPool_[MAX_CHAN_DELAY_POOL];
    bool delayPoolUsed_[MAX_CHAN_DELAY_POOL]{false};
    Freeverb reverbPool_[MAX_CHAN_REVERB_POOL];
    bool reverbPoolUsed_[MAX_CHAN_REVERB_POOL]{false};
    ChannelChorusPoolItem chorusPool_[MAX_CHAN_CHORUS_POOL];
    bool chorusPoolUsed_[MAX_CHAN_CHORUS_POOL]{false};
    ChannelSidechainPoolItem sidechainPool_[MAX_CHAN_SIDECHAIN_POOL];
    bool sidechainPoolUsed_[MAX_CHAN_SIDECHAIN_POOL]{false};
    ProEq4vPoolItem proEqPool_[MAX_CHAN_PROEQ_POOL];
    bool proEqPoolUsed_[MAX_CHAN_PROEQ_POOL]{false};
    OttPoolItem ottPool_[MAX_CHAN_OTT_POOL];
    bool ottPoolUsed_[MAX_CHAN_OTT_POOL]{false};
    VulfCompPoolItem vulfPool_[MAX_CHAN_VULF_POOL];
    bool vulfPoolUsed_[MAX_CHAN_VULF_POOL]{false};
    GhzTapePoolItem tapePool_[MAX_CHAN_TAPE_POOL];
    bool tapePoolUsed_[MAX_CHAN_TAPE_POOL]{false};
    ExciterXPoolItem exciterXPool_[MAX_CHAN_EXCITER_X_POOL];
    bool exciterXPoolUsed_[MAX_CHAN_EXCITER_X_POOL]{false};

    // Lock-free real-time Pre/Post FFT monitor ring for Pro EQ 4V popup
    std::atomic<int32_t> proEqMonitorCh_{-1};
    std::atomic<int32_t> proEqMonitorSlot_{-1};
    std::atomic<uint32_t> proEqRingWriteIdx_{0};
    alignas(64) float proEqPreRing_[EQ_RING_SIZE]{};
    alignas(64) float proEqPostRing_[EQ_RING_SIZE]{};

    // Pad active sample pointers (swapped lock-free via commandQueue_)
    SampleData* padSamples_[NUM_PADS];

    // Pre-allocated SYNFONEX wavetable synth bank (64 pad slots, 24 poly voices, zero RT malloc)
    alignas(64) zampler::SynfonexBank synfonexBank_;

    // Zero-copy Rust mmap slot handles & fixed-size RT retire retry buffer (zero heap alloc)
    static constexpr size_t RETIRE_RETRY_CAPACITY = 64;
    std::atomic<ZSlotPipeline*> slotPipeline_{nullptr};
    ZSlotHandle activeSlot_[NUM_PADS]{};
    ZSlotRetire retireRetryBuf_[RETIRE_RETRY_CAPACITY]{};
    size_t retireRetryCount_{0};
    std::atomic<uint64_t> voiceSlotId_[VOICE_POOL_SIZE]{};
    std::atomic<uint32_t> voiceSlotGen_[VOICE_POOL_SIZE]{};
    std::atomic<uint32_t> retireDropCount_{0};

    // Timeline audio tracks (up to 8 stereo tracks synced to project BPM) + FL Pattern Arrangement
    TimelineTrackDsp timelineTracks_[MAX_TIMELINE_TRACKS];
    double timelineBeatPos_{0.0};
    std::atomic<float> timelinePlayheadBeat_{0.0f};
    std::atomic<bool> timelineSongMode_{false};
    std::atomic<bool> timelineLoopEnabled_{false};
    std::atomic<float> timelineLoopEndBeat_{16.0f};
    std::mutex arrangementMutex_;
    TimelineArrangementSnapshot arrangementBuffers_[2];
    std::atomic<int32_t> activeArrangementBuf_{0};

    std::mutex automationMutex_;
    AutomationSnapshot automationBuffers_[2];
    std::atomic<int32_t> activeAutomationBuf_{0};
    void evaluateAutomationAtBeat(double beat, bool isSongMode, int32_t activePatternIndex, double patternLengthBeats) noexcept;
    void performPadSwap(uint8_t padA, uint8_t padB) noexcept;

    // Browser Audio Preview state
    SampleData* previewSample_{nullptr};
    Voice previewVoice_;
    std::atomic<bool> previewPlaying_{false};
    std::atomic<bool> previewLoop_{false};
    std::atomic<float> previewVolume_{0.9f};
    std::atomic<float> previewPositionNorm_{0.0f};

    // Offline Render state
    std::atomic<bool> isOfflineRendering_{false};
    std::atomic<float> renderProgress_{0.0f};
    std::atomic<bool> renderCancelRequested_{false};

    // Master Live Performance Recorder (zero allocation / zero locks on audio thread)
    static constexpr uint32_t MASTER_REC_RING_FLOATS = 524288; // 262,144 stereo frames (~5.4s @ 48kHz)
    std::mutex masterRecLifecycleMutex_;
    std::atomic<bool> masterRecActive_{false};
    std::atomic<bool> masterRecRecordBus_{true};
    std::atomic<uint32_t> masterRecInCallback_{0};
    std::atomic<uint32_t> masterRecWriteIdx_{0};
    std::atomic<uint32_t> masterRecReadIdx_{0};
    std::atomic<uint64_t> masterRecTotalFrames_{0};
    float* masterRecRing_{nullptr};
    std::string masterRecTempPath_;
    std::thread masterRecWriterThread_;

    // In-App Video+Audio Recorder SPSC Master PCM Tap (262,144 floats = ~2.73s stereo @ 48kHz)
    static constexpr uint32_t INAPP_REC_RING_FLOATS = 262144;
    std::mutex inAppRecLifecycleMutex_;
    std::atomic<bool> inAppRecActive_{false};
    std::atomic<uint32_t> inAppRecWriteIdx_{0};
    std::atomic<uint32_t> inAppRecReadIdx_{0};
    std::atomic<uint64_t> inAppRecDroppedFloats_{0};
    float* inAppRecRing_{nullptr};

    // Unified Rust/C++ ABI v3 Adapter
    zampler::RustEngineAdapter rustAdapter_;

    bool writeInterleavedPcmToFile(
        const char* filePath,
        std::vector<float>& rendered,
        int32_t outputFrames,
        int32_t outSr,
        int32_t format,
        bool ditherEnabled,
        bool normalize) noexcept;

    void scheduleTimelineArrangementBeatInterval(double beat0, double beat1, double beatsPerFrame, const TimelineArrangementSnapshot& arr) noexcept;
    double computeArrangementEndBeat(const TimelineArrangementSnapshot& arr, float projectBpm) const noexcept;

    // Preallocated builtin sample buffers
    SampleData builtinSamples_[MAX_BUILTIN_SAMPLES];

    // Step Sequencer & Pattern storage (64 pads x 256 32nd-note ticks + melodic polyphonic note slots)
    StepData pattern_[NUM_PADS][MAX_TICKS];
    MelodicStepData melodicNotes_[MAX_MELODIC_NOTES];
    // Cache-line aligned static pool for O(1) micro-shifted trigger enqueue/release (zero malloc/free)
    alignas(64) zampler::StaticMemoryPool<ScheduledStepTrigger, MAX_SCHEDULED_TRIGGERS> scheduledTriggers_;

    // Sequencer atomics
    std::atomic<bool> isPlaying_{false};
    std::atomic<bool> isRecording_{false};
    // 0 = FREE (continuous micro-shift), 1 = 1/16 grid, 2 = 1/32 grid
    std::atomic<int32_t> recQuantizeMode_{1};
    std::atomic<float> bpm_{120.0f};
    std::atomic<float> swing_{0.0f};
    std::atomic<int32_t> patternLength_{16};
    std::atomic<int32_t> activePatternIndex_{0};
    std::atomic<int32_t> currentPlayheadStep_{0};
    std::atomic<float> currentPlayheadFloat_{0.0f};
    std::atomic<bool> metronomeEnabled_{false};
    std::atomic<uint32_t> patternVersion_{0};

    // Audio-thread owned Clock & Tick state (tick = 0 .. patternLength*2 - 1)
    int32_t currentTick_{0};
    double stepFrameCounter_{0.0};
    bool wasPlaying_{false};
    uint64_t totalRenderedFrames_{0};
    static constexpr size_t SUPPRESS_REC_RING = 4;
    int32_t suppressRecTicks_[NUM_PADS][SUPPRESS_REC_RING]{};
    uint64_t suppressRecUntil_[NUM_PADS][SUPPRESS_REC_RING]{};
    uint8_t suppressRecWriteIdx_[NUM_PADS]{};
    uint64_t suppressMelodicUntilFrame_[MAX_MELODIC_NOTES]{};

    inline void clearRecSuppression() noexcept {
        for (size_t p = 0; p < NUM_PADS; ++p) {
            suppressRecWriteIdx_[p] = 0;
            for (size_t s = 0; s < SUPPRESS_REC_RING; ++s) {
                suppressRecTicks_[p][s] = -1;
                suppressRecUntil_[p][s] = 0;
            }
        }
    }

    inline void recordRecSuppression(uint8_t pad, int32_t tick, uint64_t untilFrame) noexcept {
        if (pad >= NUM_PADS) return;
        const size_t idx = suppressRecWriteIdx_[pad] & (SUPPRESS_REC_RING - 1);
        suppressRecTicks_[pad][idx] = tick;
        suppressRecUntil_[pad][idx] = untilFrame;
        suppressRecWriteIdx_[pad] = static_cast<uint8_t>((idx + 1) & (SUPPRESS_REC_RING - 1));
    }

    inline bool consumeRecSuppression(uint8_t pad, int32_t tick, uint64_t nowFrame) noexcept {
        if (pad >= NUM_PADS) return false;
        for (size_t s = 0; s < SUPPRESS_REC_RING; ++s) {
            if (suppressRecTicks_[pad][s] == tick && nowFrame < suppressRecUntil_[pad][s]) {
                suppressRecTicks_[pad][s] = -1;
                suppressRecUntil_[pad][s] = 0;
                return true;
            }
        }
        return false;
    }

    // Per-Pad Mini Sidechain (Duck + Mask + Adaptive Gullfoss EQ) — zero heap allocs
    std::atomic<uint64_t> scSrcMask_[NUM_PADS]{};
    std::atomic<float> scDuckAmt_[NUM_PADS]{};
    std::atomic<float> scReleaseMs_[NUM_PADS]{};
    std::atomic<float> scMaskAmt_[NUM_PADS]{};
    std::atomic<float> scAdaptAmt_[NUM_PADS]{};
    std::atomic<float> scGrRead_[NUM_PADS]{};
    std::atomic<float> scKeyPeakRead_[NUM_PADS]{};
    std::atomic<float> scTargetPeakRead_[NUM_PADS]{};
    float scEnv_[NUM_PADS]{};
    float scPadChunkEnv_[NUM_PADS]{};
    float scMaskLpL_[NUM_PADS]{};
    float scMaskLpR_[NUM_PADS]{};
    float scAdaptLpL_[NUM_PADS]{};
    float scAdaptLpR_[NUM_PADS]{};
    float scAdaptEnvLo_[NUM_PADS]{};
    float scAdaptEnvHi_[NUM_PADS]{};

    // Metronome click synthesis
    float metronomePhase_{0.0f};
    float metronomePhaseInc_{0.0f};
    float metronomeAmp_{0.0f};
    float metronomeDecay_{0.0f};

    // Lock-free command, SPFC telemetry & reclamation queues
    LockFreeQueue<EngineCommand, 512> commandQueue_;
    LockFreeQueue<SampleData*, 128> freeQueue_;
    LockFreeQueue<RetiredPoolItem, 64> retiredPoolQueue_;
    SpfcRingBuffer<SpfcTelemetryPacket, 128> spfcTelemetryRing_;
    MnatAudioTimingCoordinator mnatCoordinator_;

    // Direct atomic parameters read once per block and smoothed per sample
    alignas(64) std::atomic<float> params_[MAX_PARAMS];
    float currentParams_[MAX_PARAMS];

    // Master DSP Effects Chain (legacy bypassable globals + telemetry smoothing)
    alignas(64) SVFilter filterFx_;
    alignas(64) BitCrusher crushFx_;
    alignas(64) StereoDelay delayFx_;
    alignas(64) Freeverb reverbFx_;
    alignas(64) MasterCompressor compFx_;

    // Performance & Mastering telemetry (wait-free atomics)
    std::atomic<float> peakLevel_{0.0f};
    std::atomic<float> masterPeakL_{0.0f};
    std::atomic<float> masterPeakR_{0.0f};
    std::atomic<float> masterLufs_{-70.0f};
    std::atomic<float> masterCorrelation_{1.0f};
    static constexpr uint32_t SCOPE_RING_SIZE = 512;
    static constexpr uint32_t SCOPE_RING_MASK = SCOPE_RING_SIZE - 1;
    alignas(64) float scopeRingL_[SCOPE_RING_SIZE]{};
    alignas(64) float scopeRingR_[SCOPE_RING_SIZE]{};
    std::atomic<uint32_t> scopeWriteIdx_{0};
    float lufsMeanSq_{0.0f};
    float corrNum_{0.0f};
    float corrDenL_{0.0f};
    float corrDenR_{0.0f};
    std::atomic<float> cpuLoad_{0.0f};
    std::atomic<int32_t> xrunCount_{0};
    std::atomic<float> latencyMillis_{0.0f};
    std::atomic<int32_t> activeVoiceCount_{0};
    alignas(64) std::atomic<float> padPlayhead_[NUM_PADS];
    std::atomic<uint64_t> activePadPlaybackMask_{0ULL};

    // CPU topology & one-shot audio-thread affinity state
    zampler::CpuTopology cpuTopology_{};
    std::atomic<bool> audioThreadPinned_{false};
    std::atomic<bool> audioThreadAffinityApplied_{false};
    float cachedAlphaSr_{0.0f};
    float cachedAlpha_{0.00208f};

    // Tuning state (non-audio thread, protected by streamMutex_)
    int32_t lastKnownXRuns_{0};
    int32_t repeatedXRunEvents_{0};
};
