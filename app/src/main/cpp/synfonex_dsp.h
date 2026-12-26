#pragma once

#include <atomic>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <algorithm>
#include "SpfcRingBuffer.h"

namespace zampler {

constexpr size_t SYNFONEX_NUM_PADS = 64;
constexpr size_t SYNFONEX_NUM_OSCS = 3;
constexpr size_t SYNFONEX_NUM_VOICES = 24;
constexpr size_t SYNFONEX_TABLE_FRAMES = 6;
constexpr size_t SYNFONEX_TABLE_SIZE = 256;
constexpr size_t SYNFONEX_NUM_PRESETS = 8;

enum SynfonexParamId : uint8_t {
    SX_OSC1_MORPH = 0,
    SX_OSC1_PITCH = 1,
    SX_OSC1_LEVEL = 2,
    SX_OSC1_ACTIVE = 3,
    SX_OSC2_MORPH = 4,
    SX_OSC2_PITCH = 5,
    SX_OSC2_LEVEL = 6,
    SX_OSC2_ACTIVE = 7,
    SX_OSC3_MORPH = 8,
    SX_OSC3_PITCH = 9,
    SX_OSC3_LEVEL = 10,
    SX_OSC3_ACTIVE = 11,
    SX_FILTER_CUTOFF = 12, // 0..1 normalized -> 60 Hz .. 18 kHz (log)
    SX_FILTER_RES = 13,    // 0..1 normalized -> 0.0 .. 0.90
    SX_DRIVE = 14,         // 0..1 normalized
    SX_XYZ_X = 15,         // 0..1 macro X (morphs osc wavetable positions)
    SX_XYZ_Y = 16,         // 0..1 macro Y (sweeps filter cutoff & resonance)
    SX_XYZ_Z = 17,         // 0..1 macro Z (drives saturation & harmonic spread)
    SX_ATTACK_MS = 18,     // ms (1..2000)
    SX_DECAY_MS = 19,      // ms (10..4000)
    SX_SUSTAIN = 20,       // 0..1
    SX_RELEASE_MS = 21,    // ms (5..4000)
    SX_PARAM_COUNT = 22
};

enum class SynfonexAutoScope : uint8_t {
    PATTERN = 0,
    TIMELINE = 1
};

struct SynfonexAutoEvent {
    uint32_t padId{0};
    uint32_t paramId{0};
    double tickPosition{0.0};
    float value{0.0f};
    SynfonexAutoScope scope{SynfonexAutoScope::PATTERN};
};

struct OscillatorState {
    uint8_t colorId{1}; // 1=Emerald, 2=Amber, 3=Cyan
    std::atomic<float> wavetablePos{0.0f};
    std::atomic<float> pitchOffset{0.0f}; // semitones (-24..+24)
    std::atomic<float> level{0.65f};
    std::atomic<bool> active{true};
};

struct SynfonexPresetData {
    const char* name;
    float oscMorph[3];
    float oscPitch[3];
    float oscLevel[3];
    bool  oscActive[3];
    float filterCutoff;
    float filterRes;
    float drive;
    float xyz[3];
    float attackMs;
    float decayMs;
    float sustain;
    float releaseMs;
};

static constexpr SynfonexPresetData kSynfonexPresets[SYNFONEX_NUM_PRESETS] = {
    // 0: INIT
    {"INIT",      {0.00f, 0.25f, 0.50f}, {0.0f,  0.0f,  0.0f},  {0.70f, 0.35f, 0.00f}, {true, true, false}, 0.85f, 0.12f, 0.08f, {0.25f, 0.78f, 0.15f}, 4.0f,   220.0f, 0.75f, 120.0f},
    // 1: PADS
    {"PADS",      {0.80f, 0.65f, 0.85f}, {0.0f,  0.08f, 7.0f},  {0.55f, 0.50f, 0.42f}, {true, true, true},  0.52f, 0.28f, 0.12f, {0.72f, 0.55f, 0.25f}, 240.0f, 650.0f, 0.88f, 750.0f},
    // 2: 808
    {"808",       {0.02f, 0.00f, 0.18f}, {-12.0f, -24.0f, 0.0f},{0.95f, 0.45f, 0.18f}, {true, true, false}, 0.28f, 0.18f, 0.55f, {0.05f, 0.28f, 0.60f}, 2.0f,   480.0f, 0.25f, 320.0f},
    // 3: CHILLWAVE
    {"CHILLWAVE", {0.42f, 0.75f, 0.90f}, {0.0f, -0.10f, 12.0f}, {0.60f, 0.48f, 0.30f}, {true, true, true},  0.48f, 0.36f, 0.22f, {0.60f, 0.48f, 0.30f}, 90.0f,  500.0f, 0.72f, 480.0f},
    // 4: PLUCK
    {"PLUCK",     {0.55f, 0.22f, 0.95f}, {0.0f,  12.0f, 7.0f},  {0.70f, 0.42f, 0.35f}, {true, true, true},  0.66f, 0.40f, 0.18f, {0.50f, 0.62f, 0.20f}, 2.0f,   160.0f, 0.08f, 140.0f},
    // 5: LEAD
    {"LEAD",      {0.48f, 0.62f, 0.45f}, {0.0f,  0.07f, -12.0f},{0.68f, 0.60f, 0.42f}, {true, true, true},  0.82f, 0.46f, 0.42f, {0.55f, 0.80f, 0.48f}, 5.0f,   280.0f, 0.85f, 160.0f},
    // 6: BASS
    {"BASS",      {0.45f, 0.60f, 0.02f}, {-12.0f, -12.06f, -24.0f},{0.75f, 0.62f, 0.72f},{true, true, true}, 0.36f, 0.42f, 0.50f, {0.42f, 0.35f, 0.52f}, 2.0f,   240.0f, 0.55f, 110.0f},
    // 7: KEYS
    {"KEYS",      {0.18f, 0.88f, 0.32f}, {0.0f,  12.0f, 0.05f}, {0.65f, 0.35f, 0.40f}, {true, true, true},  0.64f, 0.14f, 0.14f, {0.32f, 0.64f, 0.16f}, 8.0f,   420.0f, 0.45f, 260.0f}
};

struct SynfonexInstance {
    uint32_t padId{0};
    std::atomic<bool> enabled{false};
    std::atomic<int32_t> presetId{0};
    OscillatorState osc[SYNFONEX_NUM_OSCS];
    std::atomic<float> filterCutoff{0.85f};
    std::atomic<float> filterRes{0.12f};
    std::atomic<float> drive{0.08f};
    std::atomic<float> xyzMacro[3]; // X, Y, Z
    std::atomic<float> attackMs{4.0f};
    std::atomic<float> decayMs{220.0f};
    std::atomic<float> sustain{0.75f};
    std::atomic<float> releaseMs{120.0f};

    // Dual-scope automation state (Timeline overrides Pattern when active)
    std::atomic<float> patternCutoffOverride{-1.0f};
    std::atomic<float> timelineCutoffOverride{-1.0f};

    SynfonexInstance() noexcept {
        osc[0].colorId = 1;
        osc[1].colorId = 2;
        osc[2].colorId = 3;
        xyzMacro[0].store(0.25f, std::memory_order_relaxed);
        xyzMacro[1].store(0.78f, std::memory_order_relaxed);
        xyzMacro[2].store(0.15f, std::memory_order_relaxed);
    }

    void loadPreset(int32_t id) noexcept {
        if (id < 0 || static_cast<size_t>(id) >= SYNFONEX_NUM_PRESETS) id = 0;
        const SynfonexPresetData& p = kSynfonexPresets[id];
        presetId.store(id, std::memory_order_relaxed);
        for (size_t o = 0; o < SYNFONEX_NUM_OSCS; ++o) {
            osc[o].wavetablePos.store(p.oscMorph[o], std::memory_order_relaxed);
            osc[o].pitchOffset.store(p.oscPitch[o], std::memory_order_relaxed);
            osc[o].level.store(p.oscLevel[o], std::memory_order_relaxed);
            osc[o].active.store(p.oscActive[o], std::memory_order_relaxed);
        }
        filterCutoff.store(p.filterCutoff, std::memory_order_relaxed);
        filterRes.store(p.filterRes, std::memory_order_relaxed);
        drive.store(p.drive, std::memory_order_relaxed);
        xyzMacro[0].store(p.xyz[0], std::memory_order_relaxed);
        xyzMacro[1].store(p.xyz[1], std::memory_order_relaxed);
        xyzMacro[2].store(p.xyz[2], std::memory_order_relaxed);
        attackMs.store(p.attackMs, std::memory_order_relaxed);
        decayMs.store(p.decayMs, std::memory_order_relaxed);
        sustain.store(p.sustain, std::memory_order_relaxed);
        releaseMs.store(p.releaseMs, std::memory_order_relaxed);
        patternCutoffOverride.store(-1.0f, std::memory_order_relaxed);
        timelineCutoffOverride.store(-1.0f, std::memory_order_relaxed);
    }

    void setParam(uint8_t paramId, float value) noexcept {
        auto clamp01 = [](float v) { return v < 0.0f ? 0.0f : (v > 1.0f ? 1.0f : v); };
        switch (paramId) {
            case SX_OSC1_MORPH: osc[0].wavetablePos.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC1_PITCH: osc[0].pitchOffset.store(std::max(-24.0f, std::min(24.0f, value)), std::memory_order_relaxed); break;
            case SX_OSC1_LEVEL: osc[0].level.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC1_ACTIVE: osc[0].active.store(value > 0.5f, std::memory_order_relaxed); break;
            case SX_OSC2_MORPH: osc[1].wavetablePos.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC2_PITCH: osc[1].pitchOffset.store(std::max(-24.0f, std::min(24.0f, value)), std::memory_order_relaxed); break;
            case SX_OSC2_LEVEL: osc[1].level.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC2_ACTIVE: osc[1].active.store(value > 0.5f, std::memory_order_relaxed); break;
            case SX_OSC3_MORPH: osc[2].wavetablePos.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC3_PITCH: osc[2].pitchOffset.store(std::max(-24.0f, std::min(24.0f, value)), std::memory_order_relaxed); break;
            case SX_OSC3_LEVEL: osc[2].level.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_OSC3_ACTIVE: osc[2].active.store(value > 0.5f, std::memory_order_relaxed); break;
            case SX_FILTER_CUTOFF: filterCutoff.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_FILTER_RES: filterRes.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_DRIVE: drive.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_XYZ_X: {
                float x = clamp01(value);
                xyzMacro[0].store(x, std::memory_order_relaxed);
                // X dynamically morphs wavetable positions smoothly in real time
                osc[0].wavetablePos.store(x, std::memory_order_relaxed);
                osc[1].wavetablePos.store(clamp01(x * 0.85f + 0.12f), std::memory_order_relaxed);
                break;
            }
            case SX_XYZ_Y: {
                float y = clamp01(value);
                xyzMacro[1].store(y, std::memory_order_relaxed);
                filterCutoff.store(y, std::memory_order_relaxed);
                break;
            }
            case SX_XYZ_Z: {
                float z = clamp01(value);
                xyzMacro[2].store(z, std::memory_order_relaxed);
                drive.store(z, std::memory_order_relaxed);
                filterRes.store(clamp01(0.10f + z * 0.65f), std::memory_order_relaxed);
                break;
            }
            case SX_ATTACK_MS: attackMs.store(std::max(1.0f, std::min(2000.0f, value)), std::memory_order_relaxed); break;
            case SX_DECAY_MS: decayMs.store(std::max(10.0f, std::min(4000.0f, value)), std::memory_order_relaxed); break;
            case SX_SUSTAIN: sustain.store(clamp01(value), std::memory_order_relaxed); break;
            case SX_RELEASE_MS: releaseMs.store(std::max(5.0f, std::min(4000.0f, value)), std::memory_order_relaxed); break;
            default: break;
        }
    }

    float getParam(uint8_t paramId) const noexcept {
        switch (paramId) {
            case SX_OSC1_MORPH: return osc[0].wavetablePos.load(std::memory_order_relaxed);
            case SX_OSC1_PITCH: return osc[0].pitchOffset.load(std::memory_order_relaxed);
            case SX_OSC1_LEVEL: return osc[0].level.load(std::memory_order_relaxed);
            case SX_OSC1_ACTIVE: return osc[0].active.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
            case SX_OSC2_MORPH: return osc[1].wavetablePos.load(std::memory_order_relaxed);
            case SX_OSC2_PITCH: return osc[1].pitchOffset.load(std::memory_order_relaxed);
            case SX_OSC2_LEVEL: return osc[1].level.load(std::memory_order_relaxed);
            case SX_OSC2_ACTIVE: return osc[1].active.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
            case SX_OSC3_MORPH: return osc[2].wavetablePos.load(std::memory_order_relaxed);
            case SX_OSC3_PITCH: return osc[2].pitchOffset.load(std::memory_order_relaxed);
            case SX_OSC3_LEVEL: return osc[2].level.load(std::memory_order_relaxed);
            case SX_OSC3_ACTIVE: return osc[2].active.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
            case SX_FILTER_CUTOFF: return filterCutoff.load(std::memory_order_relaxed);
            case SX_FILTER_RES: return filterRes.load(std::memory_order_relaxed);
            case SX_DRIVE: return drive.load(std::memory_order_relaxed);
            case SX_XYZ_X: return xyzMacro[0].load(std::memory_order_relaxed);
            case SX_XYZ_Y: return xyzMacro[1].load(std::memory_order_relaxed);
            case SX_XYZ_Z: return xyzMacro[2].load(std::memory_order_relaxed);
            case SX_ATTACK_MS: return attackMs.load(std::memory_order_relaxed);
            case SX_DECAY_MS: return decayMs.load(std::memory_order_relaxed);
            case SX_SUSTAIN: return sustain.load(std::memory_order_relaxed);
            case SX_RELEASE_MS: return releaseMs.load(std::memory_order_relaxed);
            default: return 0.0f;
        }
    }
};

struct SynfonexVoice {
    bool active{false};
    uint8_t padIndex{0};
    int8_t chokeGroup{-1};
    uint64_t age{0};
    float velocity{1.0f};
    float baseFreqHz{130.81f}; // C3 default
    double oscPhase[SYNFONEX_NUM_OSCS]{0.0, 0.0, 0.0};
    // ADSR envelope
    uint8_t envStage{0}; // 0=OFF, 1=A, 2=D, 3=S, 4=R, 5=FAST_R
    float envLevel{0.0f};
    // Decoupled 2-pole SVF state
    float svfLow{0.0f};
    float svfBand{0.0f};
    float smoothCut{0.75f};
    float smoothRes{0.12f};
};

class SynfonexBank {
public:
    SynfonexBank() noexcept {
        for (size_t p = 0; p < SYNFONEX_NUM_PADS; ++p) {
            instances_[p].padId = static_cast<uint32_t>(p);
            instances_[p].loadPreset(0);
        }
        initWavetables();
    }

    SynfonexInstance& instance(size_t pad) noexcept {
        return instances_[pad % SYNFONEX_NUM_PADS];
    }

    const SynfonexInstance& instance(size_t pad) const noexcept {
        return instances_[pad % SYNFONEX_NUM_PADS];
    }

    bool isPadEnabled(size_t pad) const noexcept {
        return pad < SYNFONEX_NUM_PADS && instances_[pad].enabled.load(std::memory_order_acquire);
    }

    void setPadEnabled(size_t pad, bool on) noexcept {
        if (pad >= SYNFONEX_NUM_PADS) return;
        instances_[pad].enabled.store(on, std::memory_order_release);
        if (!on) {
            for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
                if (voices_[v].active && voices_[v].padIndex == pad) {
                    voices_[v].envStage = 5; // clickless fast release
                }
            }
        }
    }

    bool pushAutoEvent(const SynfonexAutoEvent& ev) noexcept {
        return autoQueue_.push(ev);
    }

    void drainAutoEvents() noexcept {
        SynfonexAutoEvent ev{};
        while (autoQueue_.pop(ev)) {
            if (ev.padId >= SYNFONEX_NUM_PADS) continue;
            auto& inst = instances_[ev.padId];
            if (ev.paramId == SX_FILTER_CUTOFF) {
                if (ev.scope == SynfonexAutoScope::TIMELINE) {
                    inst.timelineCutoffOverride.store(ev.value, std::memory_order_relaxed);
                } else {
                    inst.patternCutoffOverride.store(ev.value, std::memory_order_relaxed);
                }
            }
            inst.setParam(static_cast<uint8_t>(ev.paramId), ev.value);
        }
    }

    void triggerVoice(uint8_t pad, int8_t chokeGroup, float velocity, float pitchSemitones, uint64_t age) noexcept {
        if (pad >= SYNFONEX_NUM_PADS) return;
        if (chokeGroup >= 0) {
            for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
                if (voices_[v].active && voices_[v].chokeGroup == chokeGroup) {
                    voices_[v].envStage = 5;
                }
            }
        }
        int32_t slot = -1;
        uint64_t oldest = UINT64_MAX;
        for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
            if (!voices_[v].active) {
                slot = static_cast<int32_t>(v);
                break;
            }
            if (voices_[v].age < oldest) {
                oldest = voices_[v].age;
                slot = static_cast<int32_t>(v);
            }
        }
        if (slot < 0) return;
        SynfonexVoice& vc = voices_[slot];
        vc.active = true;
        vc.padIndex = pad;
        vc.chokeGroup = chokeGroup;
        vc.age = age;
        vc.velocity = std::max(0.05f, std::min(1.0f, velocity));
        vc.baseFreqHz = 130.81278f * std::pow(2.0f, pitchSemitones / 12.0f);
        vc.oscPhase[0] = 0.0;
        vc.oscPhase[1] = 0.07;
        vc.oscPhase[2] = 0.19;
        vc.envStage = 1; // Attack
        vc.envLevel = 0.0f;
        vc.svfLow = 0.0f;
        vc.svfBand = 0.0f;
        vc.smoothCut = instances_[pad].filterCutoff.load(std::memory_order_relaxed);
        vc.smoothRes = instances_[pad].filterRes.load(std::memory_order_relaxed);
    }

    void releasePad(uint8_t pad) noexcept {
        for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
            if (voices_[v].active && voices_[v].padIndex == pad && voices_[v].envStage < 4) {
                voices_[v].envStage = 4;
            }
        }
    }

    void stopAll() noexcept {
        for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
            if (voices_[v].active) voices_[v].envStage = 5;
        }
    }

    // Lock-free, zero-allocation real-time block render into per-pad stereo mix buffers
    template <size_t StrideFloats>
    void renderIntoPadBuffers(
        float padMixBuffers[SYNFONEX_NUM_PADS][StrideFloats],
        bool padActive[SYNFONEX_NUM_PADS],
        int32_t frames,
        float sampleRate,
        float masterPitchSemis,
        const float padPitchSemis[SYNFONEX_NUM_PADS],
        const float padGains[SYNFONEX_NUM_PADS],
        const float padPans[SYNFONEX_NUM_PADS]
    ) noexcept {
        drainAutoEvents();
        if (frames <= 0 || sampleRate <= 1000.0f) return;
        const float invSr = 1.0f / sampleRate;
        constexpr float kPi = 3.14159265358979323846f;

        for (size_t v = 0; v < SYNFONEX_NUM_VOICES; ++v) {
            SynfonexVoice& vc = voices_[v];
            if (!vc.active) continue;
            const uint8_t p = vc.padIndex % SYNFONEX_NUM_PADS;
            const SynfonexInstance& inst = instances_[p];
            if (!inst.enabled.load(std::memory_order_acquire)) {
                vc.active = false;
                continue;
            }

            if (!padActive[p]) {
                std::memset(padMixBuffers[p], 0, static_cast<size_t>(frames) * 2 * sizeof(float));
                padActive[p] = true;
            }

            // Read relaxed atomics once per block (smooth zipper-free interpolation per sample)
            const float oscPos[3] = {
                inst.osc[0].wavetablePos.load(std::memory_order_relaxed),
                inst.osc[1].wavetablePos.load(std::memory_order_relaxed),
                inst.osc[2].wavetablePos.load(std::memory_order_relaxed)
            };
            const float oscLvl[3] = {
                inst.osc[0].level.load(std::memory_order_relaxed),
                inst.osc[1].level.load(std::memory_order_relaxed),
                inst.osc[2].level.load(std::memory_order_relaxed)
            };
            const bool oscOn[3] = {
                inst.osc[0].active.load(std::memory_order_relaxed),
                inst.osc[1].active.load(std::memory_order_relaxed),
                inst.osc[2].active.load(std::memory_order_relaxed)
            };
            const double oscInc[3] = {
                (vc.baseFreqHz * std::pow(2.0f, (masterPitchSemis + padPitchSemis[p] + inst.osc[0].pitchOffset.load(std::memory_order_relaxed)) / 12.0f)) * invSr,
                (vc.baseFreqHz * std::pow(2.0f, (masterPitchSemis + padPitchSemis[p] + inst.osc[1].pitchOffset.load(std::memory_order_relaxed)) / 12.0f)) * invSr,
                (vc.baseFreqHz * std::pow(2.0f, (masterPitchSemis + padPitchSemis[p] + inst.osc[2].pitchOffset.load(std::memory_order_relaxed)) / 12.0f)) * invSr
            };

            const float tlCut = inst.timelineCutoffOverride.load(std::memory_order_relaxed);
            const float patCut = inst.patternCutoffOverride.load(std::memory_order_relaxed);
            const float targetCut = (tlCut >= 0.0f) ? tlCut
                : (patCut >= 0.0f ? patCut : inst.filterCutoff.load(std::memory_order_relaxed));
            const float targetRes = inst.filterRes.load(std::memory_order_relaxed);
            const float driveGain = 1.0f + inst.drive.load(std::memory_order_relaxed) * 4.5f;

            const float atkStep = 1.0f / std::max(1.0f, inst.attackMs.load(std::memory_order_relaxed) * 0.001f * sampleRate);
            const float decStep = 1.0f / std::max(1.0f, inst.decayMs.load(std::memory_order_relaxed) * 0.001f * sampleRate);
            const float susLvl = inst.sustain.load(std::memory_order_relaxed);
            const float relStep = 1.0f / std::max(1.0f, inst.releaseMs.load(std::memory_order_relaxed) * 0.001f * sampleRate);
            const float fastStep = 1.0f / std::max(1.0f, 0.004f * sampleRate);

            const float g = padGains[p] * vc.velocity * 0.42f;
            const float pan = std::max(-1.0f, std::min(1.0f, padPans[p]));
            const float panAngle = (pan + 1.0f) * 0.25f * kPi;
            const float gL = g * std::cos(panAngle);
            const float gR = g * std::sin(panAngle);

            float* dst = padMixBuffers[p];
            for (int32_t i = 0; i < frames; ++i) {
                // ADSR envelope
                switch (vc.envStage) {
                    case 1: // Attack
                        vc.envLevel += atkStep;
                        if (vc.envLevel >= 1.0f) { vc.envLevel = 1.0f; vc.envStage = 2; }
                        break;
                    case 2: // Decay
                        vc.envLevel -= (vc.envLevel - susLvl) * std::min(1.0f, decStep * 4.0f) + 0.00001f;
                        if (vc.envLevel <= susLvl + 0.001f) { vc.envLevel = susLvl; vc.envStage = 3; }
                        break;
                    case 3: // Sustain
                        vc.envLevel = susLvl;
                        break;
                    case 4: // Release
                        vc.envLevel -= relStep;
                        if (vc.envLevel <= 0.0005f) { vc.envLevel = 0.0f; vc.active = false; }
                        break;
                    case 5: // Fast clickless choke/steal fade
                        vc.envLevel -= fastStep;
                        if (vc.envLevel <= 0.0005f) { vc.envLevel = 0.0f; vc.active = false; }
                        break;
                    default:
                        vc.active = false;
                        break;
                }
                if (!vc.active) break;

                // SIMD-friendly 3-oscillator continuous wavetable morph sum
                float sum = 0.0f;
                for (size_t o = 0; o < SYNFONEX_NUM_OSCS; ++o) {
                    if (!oscOn[o]) continue;
                    sum += readWavetableInterpolated(vc.oscPhase[o], oscPos[o]) * oscLvl[o];
                    vc.oscPhase[o] += oscInc[o];
                    if (vc.oscPhase[o] >= 1.0) vc.oscPhase[o] -= std::floor(vc.oscPhase[o]);
                }

                // Smooth filter cutoff/resonance + 2-pole SVF low-pass
                vc.smoothCut += (targetCut - vc.smoothCut) * 0.015f;
                vc.smoothRes += (targetRes - vc.smoothRes) * 0.015f;
                const float fcHz = 60.0f * std::pow(300.0f, std::max(0.0f, std::min(1.0f, vc.smoothCut)));
                const float f = std::min(0.85f, 2.0f * std::sin(kPi * std::min(fcHz, sampleRate * 0.40f) * invSr));
                const float q = std::max(0.12f, 1.0f - vc.smoothRes * 0.88f);
                const float high = sum - vc.svfLow - q * vc.svfBand;
                vc.svfBand += f * high;
                vc.svfLow  += f * vc.svfBand;

                // Warm soft-knee saturation + envelope
                const float sat = std::tanh(vc.svfLow * driveGain) * (1.0f / std::tanh(driveGain));
                const float outS = sat * vc.envLevel;
                dst[i * 2]     += outS * gL;
                dst[i * 2 + 1] += outS * gR;
            }
        }
    }

private:
    alignas(64) float tables_[SYNFONEX_TABLE_FRAMES][SYNFONEX_TABLE_SIZE]{};
    SynfonexInstance instances_[SYNFONEX_NUM_PADS];
    SynfonexVoice voices_[SYNFONEX_NUM_VOICES]{};
    SpfcRingBuffer<SynfonexAutoEvent, 256> autoQueue_;

    void initWavetables() noexcept {
        constexpr float kTwoPi = 6.28318530717958647692f;
        for (size_t i = 0; i < SYNFONEX_TABLE_SIZE; ++i) {
            const float ph = static_cast<float>(i) / static_cast<float>(SYNFONEX_TABLE_SIZE);
            const float ang = kTwoPi * ph;
            // Frame 0: Pure Sine
            tables_[0][i] = std::sin(ang);
            // Frame 1: Soft Triangle
            tables_[1][i] = (ph < 0.25f) ? (4.0f * ph) : (ph < 0.75f ? 2.0f - 4.0f * ph : 4.0f * ph - 4.0f);
            // Frame 2: Band-limited-ish Saw (10 harmonics)
            float saw = 0.0f;
            for (int h = 1; h <= 10; ++h) saw += (std::sin(ang * h) / static_cast<float>(h)) * (h % 2 == 0 ? -1.0f : 1.0f);
            tables_[2][i] = saw * 0.56f;
            // Frame 3: Rounded Square (odd harmonics)
            float sq = 0.0f;
            for (int h = 1; h <= 9; h += 2) sq += std::sin(ang * h) / static_cast<float>(h);
            tables_[3][i] = sq * 0.78f;
            // Frame 4: Warm Pad Chordal Fifth + Octave
            tables_[4][i] = 0.55f * std::sin(ang) + 0.26f * std::sin(ang * 2.0f) + 0.19f * std::sin(ang * 3.0f);
            // Frame 5: Formant Metallic Bell
            tables_[5][i] = 0.50f * std::sin(ang) + 0.30f * std::sin(ang * 4.0f) + 0.20f * std::sin(ang * 6.0f + 0.6f);
        }
    }

    inline float readWavetableInterpolated(double phase, float morphPos) const noexcept {
        const float mp = std::max(0.0f, std::min(1.0f, morphPos)) * static_cast<float>(SYNFONEX_TABLE_FRAMES - 1);
        const size_t f0 = std::min(SYNFONEX_TABLE_FRAMES - 1, static_cast<size_t>(mp));
        const size_t f1 = std::min(SYNFONEX_TABLE_FRAMES - 1, f0 + 1);
        const float fFrac = mp - static_cast<float>(f0);

        const double idxF = phase * static_cast<double>(SYNFONEX_TABLE_SIZE);
        const size_t i0 = static_cast<size_t>(idxF) & (SYNFONEX_TABLE_SIZE - 1);
        const size_t i1 = (i0 + 1) & (SYNFONEX_TABLE_SIZE - 1);
        const float pFrac = static_cast<float>(idxF - std::floor(idxF));

        const float s0 = tables_[f0][i0] + (tables_[f0][i1] - tables_[f0][i0]) * pFrac;
        const float s1 = tables_[f1][i0] + (tables_[f1][i1] - tables_[f1][i0]) * pFrac;
        return s0 + (s1 - s0) * fFrac;
    }
};

} // namespace zampler
