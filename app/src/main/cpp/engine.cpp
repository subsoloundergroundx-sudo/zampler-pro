#include "engine.h"
#include "mp3_encoder.h"
#include <chrono>
#include <cstdio>
#include <cstring>
#include <thread>
#include <algorithm>
#include <random>
#include <vector>

AudioEngine::AudioEngine() {
    initBuiltinSamples();

    // Start clean with all 16 pads empty (user imports or loads saved project)
    for (size_t i = 0; i < NUM_PADS; ++i) {
        padConfigs_[i].sampleId = static_cast<int32_t>(i);
        padConfigs_[i].startFrame = 0;
        padConfigs_[i].gain = 0.9f;
        padConfigs_[i].pan = 0.0f;
        padConfigs_[i].pitchSemitones = 0.0f;
        padConfigs_[i].attackMs = 2.0f;   // Minimum 2 ms to prevent clicks
        padConfigs_[i].releaseMs = 50.0f; // Minimum 2 ms
        padConfigs_[i].chokeGroup = -1;
        padConfigs_[i].mode = PlayMode::OneShot;
        padSamples_[i] = nullptr;
        padConfigs_[i].endFrame = 0;
        padPlayhead_[i].store(-1.0f, std::memory_order_relaxed);
    }
    clearRecSuppression();

    // Initialize atomic parameter array and smoothed current values
    for (size_t p = 0; p < MAX_PARAMS; ++p) {
        params_[p].store(0.0f, std::memory_order_relaxed);
        currentParams_[p] = 0.0f;
    }

    // Global parameters defaults
    params_[PARAM_MASTER_GAIN].store(0.95f, std::memory_order_relaxed);
    currentParams_[PARAM_MASTER_GAIN] = 0.95f;
    params_[PARAM_MASTER_PITCH].store(0.0f, std::memory_order_relaxed);
    currentParams_[PARAM_MASTER_PITCH] = 0.0f;
    params_[PARAM_DRIVE].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_DRIVE] = 1.0f;
    params_[PARAM_TEMPO].store(120.0f, std::memory_order_relaxed);
    currentParams_[PARAM_TEMPO] = 120.0f;
    params_[PARAM_SWING].store(0.0f, std::memory_order_relaxed);
    currentParams_[PARAM_SWING] = 0.0f;

    // 1. Filter DSP defaults
    params_[PARAM_FILTER_CUTOFF].store(20000.0f, std::memory_order_relaxed);
    currentParams_[PARAM_FILTER_CUTOFF] = 20000.0f;
    params_[PARAM_FILTER_RES].store(0.0f, std::memory_order_relaxed);
    currentParams_[PARAM_FILTER_RES] = 0.0f;
    params_[PARAM_FILTER_BYPASS].store(1.0f, std::memory_order_relaxed); // 1.0 = Bypassed
    currentParams_[PARAM_FILTER_BYPASS] = 1.0f;
    params_[PARAM_FILTER_TYPE].store(0.0f, std::memory_order_relaxed);   // 0 = LP, 1 = HP
    currentParams_[PARAM_FILTER_TYPE] = 0.0f;
    params_[PARAM_FILTER_WET].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_FILTER_WET] = 1.0f;

    // 2. Bitcrush DSP defaults
    params_[PARAM_BITCRUSH].store(0.0f, std::memory_order_relaxed);
    currentParams_[PARAM_BITCRUSH] = 0.0f;
    params_[PARAM_CRUSH_BYPASS].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_CRUSH_BYPASS] = 1.0f;
    params_[PARAM_CRUSH_RATE].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_CRUSH_RATE] = 1.0f;
    params_[PARAM_CRUSH_WET].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_CRUSH_WET] = 1.0f;

    // 3. Delay DSP defaults
    params_[PARAM_DELAY].store(0.25f, std::memory_order_relaxed); // 250ms
    currentParams_[PARAM_DELAY] = 0.25f;
    params_[PARAM_DELAY_BYPASS].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_DELAY_BYPASS] = 1.0f;
    params_[PARAM_DELAY_FEEDBACK].store(0.35f, std::memory_order_relaxed);
    currentParams_[PARAM_DELAY_FEEDBACK] = 0.35f;
    params_[PARAM_DELAY_WET].store(0.4f, std::memory_order_relaxed);
    currentParams_[PARAM_DELAY_WET] = 0.4f;

    // 4. Reverb DSP defaults
    params_[PARAM_REVERB].store(0.5f, std::memory_order_relaxed); // Room Size
    currentParams_[PARAM_REVERB] = 0.5f;
    params_[PARAM_REVERB_BYPASS].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_REVERB_BYPASS] = 1.0f;
    params_[PARAM_REVERB_DAMP].store(0.5f, std::memory_order_relaxed);
    currentParams_[PARAM_REVERB_DAMP] = 0.5f;
    params_[PARAM_REVERB_WET].store(0.35f, std::memory_order_relaxed);
    currentParams_[PARAM_REVERB_WET] = 0.35f;

    // 5. Compressor DSP defaults
    params_[PARAM_COMP_BYPASS].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_BYPASS] = 1.0f;
    params_[PARAM_COMP_THRESH].store(-12.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_THRESH] = -12.0f;
    params_[PARAM_COMP_RATIO].store(4.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_RATIO] = 4.0f;
    params_[PARAM_COMP_ATTACK].store(10.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_ATTACK] = 10.0f;
    params_[PARAM_COMP_RELEASE].store(100.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_RELEASE] = 100.0f;
    params_[PARAM_COMP_MAKEUP].store(0.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_MAKEUP] = 0.0f;
    params_[PARAM_COMP_WET].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_COMP_WET] = 1.0f;
    params_[PARAM_TOUCH_VELOCITY].store(1.0f, std::memory_order_relaxed);
    currentParams_[PARAM_TOUCH_VELOCITY] = 1.0f;

    // Initialize DSP Modules
    filterFx_.reset();
    crushFx_.reset();
    delayFx_.init();
    reverbFx_.init(48000.0f);
    compFx_.reset();

    for (size_t i = 0; i < NUM_PADS; ++i) {
        padEqDsps_[i].reset();
        padFilters_[i].reset();
        padLivePitch_[i].store(0.0f, std::memory_order_relaxed);
        padLiveGain_[i].store(0.9f, std::memory_order_relaxed);
        padLivePan_[i].store(0.0f, std::memory_order_relaxed);
        padLiveFilterCutoff_[i].store(20000.0f, std::memory_order_relaxed);
        padLiveFilterRes_[i].store(0.0f, std::memory_order_relaxed);
        padLiveModDirty_[i].store(0, std::memory_order_relaxed);
        padMixerChannel_[i].store(-1, std::memory_order_release);
    }
    for (size_t c = 0; c < TOTAL_MIXER_BUSES; ++c) {
        mixerChannels_[c].init();
    }
    for (size_t t = 0; t < MAX_TIMELINE_TRACKS; ++t) {
        timelineTracks_[t].init();
    }
    for (size_t i = 0; i < MAX_CHAN_DELAY_POOL; ++i) {
        delayPool_[i].init();
        delayPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
        reverbPool_[i].init(48000.0f);
        reverbPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_CHORUS_POOL; ++i) {
        chorusPool_[i].init();
        chorusPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_SIDECHAIN_POOL; ++i) {
        sidechainPool_[i].init();
        sidechainPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_PROEQ_POOL; ++i) {
        proEqPool_[i].init();
        proEqPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_OTT_POOL; ++i) {
        ottPool_[i].init();
        ottPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_VULF_POOL; ++i) {
        vulfPool_[i].init();
        vulfPoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_TAPE_POOL; ++i) {
        tapePool_[i].init();
        tapePoolUsed_[i] = false;
    }
    for (size_t i = 0; i < MAX_CHAN_EXCITER_X_POOL; ++i) {
        exciterXPool_[i].init();
        exciterXPoolUsed_[i] = false;
    }

    previewVoice_.init();
    clearPattern();
    preTouchMemory();
}

AudioEngine::~AudioEngine() {
    shuttingDown_.store(true, std::memory_order_release);
    cancelMasterRecording();
    stopInAppRecAudioTap();
    stop();
    delete[] inAppRecRing_;
    inAppRecRing_ = nullptr;
    drainFreeQueue();
    drainRetiredPoolQueue();
    freeBuiltinSamples();

    // Clean up any remaining imported sample pointers
    for (size_t i = 0; i < NUM_PADS; ++i) {
        if (padSamples_[i] && !padSamples_[i]->isBuiltin) {
            delete[] padSamples_[i]->left;
            delete[] padSamples_[i]->right;
            delete padSamples_[i];
            padSamples_[i] = nullptr;
        }
    }
    for (size_t t = 0; t < MAX_TIMELINE_TRACKS; ++t) {
        if (timelineTracks_[t].sample && !timelineTracks_[t].sample->isBuiltin) {
            delete[] timelineTracks_[t].sample->left;
            delete[] timelineTracks_[t].sample->right;
            delete timelineTracks_[t].sample;
            timelineTracks_[t].sample = nullptr;
        }
    }
    if (previewSample_ && !previewSample_->isBuiltin) {
        delete[] previewSample_->left;
        delete[] previewSample_->right;
        delete previewSample_;
        previewSample_ = nullptr;
    }
}

void AudioEngine::initBuiltinSamples() noexcept {
    constexpr float twoPi = 2.0f * 3.14159265359f;
    constexpr float kSampleRate = 48000.0f;

    for (size_t s = 0; s < MAX_BUILTIN_SAMPLES; ++s) {
        int32_t numFrames = 48000; // 1.0 second
        if (s == 2) numFrames = 12000; // Closed Hat (0.25s)
        if (s == 3) numFrames = 36000; // Open Hat (0.75s)

        builtinSamples_[s].frames = numFrames;
        builtinSamples_[s].sampleRate = 48000;
        builtinSamples_[s].isBuiltin = true;
        builtinSamples_[s].left = new float[numFrames];
        builtinSamples_[s].right = new float[numFrames];

        float* L = builtinSamples_[s].left;
        float* R = builtinSamples_[s].right;

        uint32_t seed = static_cast<uint32_t>(s * 7919 + 1337);
        auto lcg = [&seed]() -> float {
            seed = seed * 1664525u + 1013904223u;
            return (static_cast<float>(seed & 0x7FFFFFFF) / static_cast<float>(0x7FFFFFFF)) * 2.0f - 1.0f;
        };

        switch (s) {
            case 0: { // 808-Style Pitch Sweep Kick
                for (int32_t i = 0; i < numFrames; ++i) {
                    float t = static_cast<float>(i) / kSampleRate;
                    float pitchDecay = std::exp(-t * 28.0f);
                    float freq = 42.0f + 160.0f * pitchDecay;
                    float phase = twoPi * freq * t;
                    float amp = std::exp(-t * 5.0f);
                    float v = std::tanh(std::sin(phase) * 1.5f) * amp * 0.95f;
                    L[i] = v;
                    R[i] = v;
                }
                break;
            }
            case 1: { // 8-Bit Retro Snare
                for (int32_t i = 0; i < numFrames; ++i) {
                    float t = static_cast<float>(i) / kSampleRate;
                    float body = std::sin(twoPi * 185.0f * t) * std::exp(-t * 22.0f) * 0.6f;
                    float noise = lcg() * std::exp(-t * 12.0f) * 0.7f;
                    float v = (body + noise) * 0.85f;
                    L[i] = v;
                    R[i] = v;
                }
                break;
            }
            case 2: { // Closed Hi-Hat (Choke Group 1)
                for (int32_t i = 0; i < numFrames; ++i) {
                    float t = static_cast<float>(i) / kSampleRate;
                    float n = lcg();
                    float metallic = (std::sin(twoPi * 8200.0f * t) + std::sin(twoPi * 11400.0f * t)) * 0.3f;
                    float v = (n * 0.7f + metallic) * std::exp(-t * 70.0f) * 0.75f;
                    L[i] = v;
                    R[i] = v;
                }
                break;
            }
            case 3: { // Open Hi-Hat (Choke Group 1)
                for (int32_t i = 0; i < numFrames; ++i) {
                    float t = static_cast<float>(i) / kSampleRate;
                    float n = lcg();
                    float metallic = (std::sin(twoPi * 7800.0f * t) + std::sin(twoPi * 10500.0f * t)) * 0.35f;
                    float v = (n * 0.65f + metallic) * std::exp(-t * 7.5f) * 0.75f;
                    L[i] = v;
                    R[i] = v;
                }
                break;
            }
            default: { // Synth sine baseline for backup
                for (int32_t i = 0; i < numFrames; ++i) {
                    float t = static_cast<float>(i) / kSampleRate;
                    float v = std::sin(twoPi * 440.0f * t) * std::exp(-t * 2.0f) * 0.6f;
                    L[i] = v;
                    R[i] = v;
                }
                break;
            }
        }
    }
}

void AudioEngine::freeBuiltinSamples() noexcept {
    for (size_t s = 0; s < MAX_BUILTIN_SAMPLES; ++s) {
        delete[] builtinSamples_[s].left;
        delete[] builtinSamples_[s].right;
        builtinSamples_[s].left = nullptr;
        builtinSamples_[s].right = nullptr;
        builtinSamples_[s].frames = 0;
    }
}

void AudioEngine::drainFreeQueue() noexcept {
    SampleData* toFree = nullptr;
    while (freeQueue_.pop(toFree)) {
        if (toFree && !toFree->isBuiltin) {
            delete[] toFree->left;
            delete[] toFree->right;
            delete toFree;
        }
    }
}

void AudioEngine::preTouchMemory() noexcept {
    cpuTopology_ = zampler::detectCpuTopology();
    audioThreadPinned_.store(false, std::memory_order_relaxed);
    audioThreadAffinityApplied_.store(false, std::memory_order_relaxed);
    scheduledTriggers_.reset();
    for (size_t i = 0; i < VOICE_POOL_SIZE; ++i) {
        voices_[i].init();
    }

    for (size_t s = 0; s < MAX_BUILTIN_SAMPLES; ++s) {
        if (builtinSamples_[s].left && builtinSamples_[s].frames > 0) {
            volatile float dummy = 0.0f;
            for (int32_t f = 0; f < builtinSamples_[s].frames; f += 1024) {
                dummy += builtinSamples_[s].left[f] + builtinSamples_[s].right[f];
            }
            (void)dummy;
        }
    }

    // Pre-touch delay line and reverb buffers
    volatile float dummyFx = 0.0f;
    for (int32_t i = 0; i < MAX_DELAY_SAMPLES; i += 1024) {
        dummyFx += delayFx_.bufferL[i] + delayFx_.bufferR[i];
    }
    for (int32_t c = 0; c < NUM_COMBS; ++c) {
        for (int32_t i = 0; i < MAX_COMB_BUF; i += 256) {
            dummyFx += reverbFx_.combsL[c].buffer[i] + reverbFx_.combsR[c].buffer[i];
        }
    }
    for (int32_t a = 0; a < NUM_ALLPASS; ++a) {
        for (int32_t i = 0; i < MAX_ALLPASS_BUF; i += 128) {
            dummyFx += reverbFx_.allpassL[a].buffer[i] + reverbFx_.allpassR[a].buffer[i];
        }
    }
    for (size_t p = 0; p < NUM_PADS; ++p) {
        std::fill(std::begin(padMixBuffers_[p]), std::end(padMixBuffers_[p]), 0.0f);
    }
    for (size_t c = 0; c < NUM_MIXER_CHANNELS; ++c) {
        std::fill(std::begin(channelMixBuffers_[c]), std::end(channelMixBuffers_[c]), 0.0f);
        std::fill(std::begin(sidechainChannelDry_[c]), std::end(sidechainChannelDry_[c]), 0.0f);
    }
    (void)dummyFx;
}

void AudioEngine::setPreferredAudioConfig(int32_t sampleRate, int32_t framesPerBurst) noexcept {
    if (sampleRate >= 8000 && sampleRate <= 192000) {
        preferredSampleRate_ = sampleRate;
        oboe::DefaultStreamValues::SampleRate = sampleRate;
    }
    if (framesPerBurst >= 16 && framesPerBurst <= 8192) {
        preferredFramesPerBurst_ = framesPerBurst;
        oboe::DefaultStreamValues::FramesPerBurst = framesPerBurst;
    }
    oboe::DefaultStreamValues::ChannelCount = 2;
}

void AudioEngine::setBitPerfectMode(bool enabled, int32_t dacSampleRateHz) noexcept {
    bitPerfectMode_.store(enabled, std::memory_order_relaxed);
    if (dacSampleRateHz >= 44100 && dacSampleRateHz <= 96000) {
        dacSampleRate_.store(dacSampleRateHz, std::memory_order_relaxed);
    } else if (dacSampleRateHz <= 0) {
        dacSampleRate_.store(0, std::memory_order_relaxed);
    }
}

void AudioEngine::closeStreamLocked() {
    isRunning_.store(false, std::memory_order_release);
    streamIsExclusive_.store(false, std::memory_order_relaxed);
    streamApiCode_.store(0, std::memory_order_relaxed);
    std::shared_ptr<oboe::AudioStream> localStream = std::move(stream_);
    if (!localStream) {
        return;
    }

    oboe::StreamState state = localStream->getState();
    if (state != oboe::StreamState::Closed &&
        state != oboe::StreamState::Closing &&
        state != oboe::StreamState::Uninitialized) {
        if (state == oboe::StreamState::Started ||
            state == oboe::StreamState::Starting ||
            state == oboe::StreamState::Pausing ||
            state == oboe::StreamState::Flushing ||
            state == oboe::StreamState::Stopping) {
            if (state != oboe::StreamState::Stopping) {
                localStream->requestStop();
            }
            const auto deadline = std::chrono::steady_clock::now() + std::chrono::milliseconds(200);
            oboe::StreamState current = localStream->getState();
            while (current != oboe::StreamState::Stopped &&
                   current != oboe::StreamState::Closed &&
                   current != oboe::StreamState::Closing &&
                   current != oboe::StreamState::Disconnected &&
                   current != oboe::StreamState::Uninitialized) {
                const auto remainingNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
                    deadline - std::chrono::steady_clock::now()
                ).count();
                if (remainingNs <= 0) {
                    break;
                }
                oboe::StreamState nextState = current;
                const oboe::Result waitRes = localStream->waitForStateChange(current, &nextState, remainingNs);
                if (waitRes != oboe::Result::OK) {
                    break;
                }
                current = nextState;
            }
        }
        localStream->close();
    }
}

bool AudioEngine::openStreamLocked() {
    if (stream_) {
        oboe::StreamState state = stream_->getState();
        if (state == oboe::StreamState::Started || state == oboe::StreamState::Starting) {
            isRunning_.store(true, std::memory_order_release);
            return true;
        }
        closeStreamLocked();
    }
    audioThreadPinned_.store(false, std::memory_order_relaxed);
    audioThreadAffinityApplied_.store(false, std::memory_order_relaxed);
    if (!cpuTopology_.detected) {
        cpuTopology_ = zampler::detectCpuTopology();
    }

    auto tryOpenAndStart = [this](oboe::SharingMode sharingMode, int32_t sampleRateHz) -> bool {
        oboe::AudioStreamBuilder builder;
        builder.setDirection(oboe::Direction::Output);
        builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
        builder.setSharingMode(sharingMode);
        builder.setFormat(oboe::AudioFormat::Float);
        builder.setChannelCount(oboe::ChannelCount::Stereo);
        const bool bitPerfect = bitPerfectMode_.load(std::memory_order_relaxed);
        builder.setUsage(bitPerfect ? oboe::Usage::Media : oboe::Usage::Game);
        builder.setContentType(oboe::ContentType::Music);
        if (sampleRateHz > 0) {
            builder.setSampleRate(sampleRateHz);
        }
        builder.setBufferCapacityInFrames(std::max(preferredFramesPerBurst_ * 16, 8192));
        builder.setSampleRateConversionQuality(oboe::SampleRateConversionQuality::None);
        builder.setChannelConversionAllowed(true);
        builder.setFormatConversionAllowed(true);
        builder.setDataCallback(this);
        builder.setErrorCallback(this);

        std::shared_ptr<oboe::AudioStream> candidate;
        oboe::Result openRes = builder.openStream(candidate);
        if (openRes != oboe::Result::OK || !candidate) {
            return false;
        }

        int32_t reportedRate = candidate->getSampleRate();
        sampleRate_ = (reportedRate > 0) ? reportedRate : (preferredSampleRate_ > 0 ? preferredSampleRate_ : 48000);

        int32_t burst = candidate->getFramesPerBurst();
        if (burst < 16) {
            burst = (preferredFramesPerBurst_ >= 16) ? preferredFramesPerBurst_ : 192;
        }
        framesPerBurst_ = burst;

        // Ensure 2-burst initial buffer size on AAudio Exclusive/LowLatency (or Bit-Perfect USB DAC),
        // and safe headroom on AudioTrack/OpenSL fallback to avoid emulator EVENT_MORE_DATA -1 underruns.
        int32_t callbackFrames = candidate->getFramesPerDataCallback();
        int32_t minTwoBursts = framesPerBurst_ * 2;
        const bool isAAudio = (candidate->getAudioApi() == oboe::AudioApi::AAudio);
        const bool isExclusive = (candidate->getSharingMode() == oboe::SharingMode::Exclusive);
        const bool isExclusiveAAudio = isAAudio && isExclusive;
        int32_t targetMinFrames = (isExclusiveAAudio || (bitPerfect && isAAudio)) ? minTwoBursts : std::max(minTwoBursts, framesPerBurst_ * 4);
        int32_t initialBufferSize = (callbackFrames > 0)
            ? std::max(targetMinFrames, callbackFrames * 2)
            : targetMinFrames;
        int32_t maxCapacity = candidate->getBufferCapacityInFrames();
        if (maxCapacity > 0) {
            initialBufferSize = std::min(initialBufferSize, maxCapacity);
        }
        candidate->setBufferSizeInFrames(initialBufferSize);

        // Initialize reverb scaled cleanly to actual device sample rate BEFORE audio starts
        reverbFx_.init(static_cast<float>(sampleRate_));
        delayFx_.init();

        oboe::Result startRes = candidate->requestStart();
        if (startRes != oboe::Result::OK) {
            candidate->close();
            return false;
        }

        streamIsExclusive_.store(isExclusive, std::memory_order_relaxed);
        streamApiCode_.store(isAAudio ? 2 : (candidate->getAudioApi() == oboe::AudioApi::OpenSLES ? 1 : 0), std::memory_order_relaxed);

        stream_ = std::move(candidate);
        mnatCoordinator_.onStreamConfigured(sampleRate_, preferredSampleRate_, framesPerBurst_);
        spfcTelemetryRing_.reset();
        bufferSizeInFrames_.store(stream_->getBufferSizeInFrames(), std::memory_order_relaxed);
        lastKnownXRuns_ = 0;
        repeatedXRunEvents_ = 0;
        xrunCount_.store(0, std::memory_order_relaxed);
        isRunning_.store(true, std::memory_order_release);
        return true;
    };

    const bool bitPerfect = bitPerfectMode_.load(std::memory_order_relaxed);
    const int32_t dacRate = dacSampleRate_.load(std::memory_order_relaxed);
    const int32_t targetRate = (bitPerfect && dacRate >= 44100 && dacRate <= 96000) ? dacRate : preferredSampleRate_;

    // 1. Float + LowLatency + Exclusive + target DAC/device sample rate (no Android SRC)
    if (tryOpenAndStart(oboe::SharingMode::Exclusive, targetRate)) {
        return true;
    }
    // 2. If Bit-Perfect DAC rate was rejected in Exclusive mode, also try preferredSampleRate_ Exclusive
    if (bitPerfect && dacRate > 0 && dacRate != preferredSampleRate_ &&
        tryOpenAndStart(oboe::SharingMode::Exclusive, preferredSampleRate_)) {
        return true;
    }
    // 3. Float + LowLatency + Shared + target sample rate
    if (tryOpenAndStart(oboe::SharingMode::Shared, targetRate)) {
        return true;
    }
    // 4. Fallback without pinned sample rate (e.g. Bluetooth SCO / exotic HAL)
    return tryOpenAndStart(oboe::SharingMode::Shared, oboe::Unspecified);
}

bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (shuttingDown_.load(std::memory_order_acquire)) {
        return false;
    }
    return openStreamLocked();
}

void AudioEngine::stop() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    closeStreamLocked();
}

bool AudioEngine::restartStreamSync() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (shuttingDown_.load(std::memory_order_acquire)) {
        return false;
    }
    closeStreamLocked();
    std::this_thread::sleep_for(std::chrono::milliseconds(40));
    if (shuttingDown_.load(std::memory_order_acquire)) {
        return false;
    }
    return openStreamLocked();
}

void AudioEngine::restartStream() {
    bool expected = false;
    if (!restartPending_.compare_exchange_strong(expected, true, std::memory_order_acq_rel)) {
        return;
    }
    std::thread([this]() {
        if (!shuttingDown_.load(std::memory_order_acquire)) {
            restartStreamSync();
        }
        restartPending_.store(false, std::memory_order_release);
    }).detach();
}

bool AudioEngine::triggerPad(uint8_t index, float velocity, float pitchOffset) noexcept {
    EngineCommand cmd;
    cmd.type = CommandType::NOTE_ON;
    cmd.padIndex = index % NUM_PADS;
    cmd.velocity = std::max(0.01f, std::min(1.0f, velocity));
    cmd.value = clampFloat(pitchOffset, -36.0f, 36.0f);
    return commandQueue_.push(cmd);
}

bool AudioEngine::releasePad(uint8_t index) noexcept {
    EngineCommand cmd;
    cmd.type = CommandType::NOTE_OFF;
    cmd.padIndex = index % NUM_PADS;
    return commandQueue_.push(cmd);
}

bool AudioEngine::setParam(uint8_t id, float value) noexcept {
    if (id >= MAX_PARAMS) return false;
    params_[id].store(value, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::SET_PARAM;
    cmd.paramId = id;
    cmd.value = value;
    return commandQueue_.push(cmd);
}

float AudioEngine::getParam(uint8_t id) const noexcept {
    if (id >= MAX_PARAMS) return 0.0f;
    return params_[id].load(std::memory_order_relaxed);
}

bool AudioEngine::setPadParam(uint8_t padIndex, uint8_t paramId, float value) noexcept {
    if (padIndex >= NUM_PADS) return false;
    // Update atomic pad EQ parameters immediately for wait-free readback + DSP smoothing
    switch (paramId) {
        case PAD_PARAM_EQ_ENABLED:
            padEqParams_[padIndex].enabled.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_FREQ:
            padEqParams_[padIndex].lowFreq.store(clampFloat(value, 30.0f, 400.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_GAIN:
            padEqParams_[padIndex].lowGainDb.store(clampFloat(value, -15.0f, 15.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_FREQ:
            padEqParams_[padIndex].midFreq.store(clampFloat(value, 150.0f, 8000.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_GAIN:
            padEqParams_[padIndex].midGainDb.store(clampFloat(value, -15.0f, 15.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_Q:
            padEqParams_[padIndex].midQ.store(clampFloat(value, 0.3f, 12.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_FREQ:
            padEqParams_[padIndex].highFreq.store(clampFloat(value, 2000.0f, 16000.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_GAIN:
            padEqParams_[padIndex].highGainDb.store(clampFloat(value, -15.0f, 15.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_DYN:
            padEqParams_[padIndex].lowDynamic.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_DYN_THRESH:
            padEqParams_[padIndex].lowDynThresholdDb.store(clampFloat(value, -48.0f, 0.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_DYN_RANGE:
            padEqParams_[padIndex].lowDynRangeDb.store(clampFloat(value, -18.0f, 18.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_MASK:
            padEqParams_[padIndex].lowMask.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_LOW_MASK_SENS:
            padEqParams_[padIndex].lowMaskSens.store(clampFloat(value, 0.0f, 1.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_DYN:
            padEqParams_[padIndex].midDynamic.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_DYN_THRESH:
            padEqParams_[padIndex].midDynThresholdDb.store(clampFloat(value, -48.0f, 0.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_DYN_RANGE:
            padEqParams_[padIndex].midDynRangeDb.store(clampFloat(value, -18.0f, 18.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_MASK:
            padEqParams_[padIndex].midMask.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_MID_MASK_SENS:
            padEqParams_[padIndex].midMaskSens.store(clampFloat(value, 0.0f, 1.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_DYN:
            padEqParams_[padIndex].highDynamic.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_DYN_THRESH:
            padEqParams_[padIndex].highDynThresholdDb.store(clampFloat(value, -48.0f, 0.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_DYN_RANGE:
            padEqParams_[padIndex].highDynRangeDb.store(clampFloat(value, -18.0f, 18.0f), std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_MASK:
            padEqParams_[padIndex].highMask.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case PAD_PARAM_EQ_HIGH_MASK_SENS:
            padEqParams_[padIndex].highMaskSens.store(clampFloat(value, 0.0f, 1.0f), std::memory_order_relaxed);
            return true;
        // Wait-free real-time pad performance controls (never drop in commandQueue_ during fast drags)
        case PAD_PARAM_PITCH:
            padLivePitch_[padIndex].store(clampFloat(value, -36.0f, 36.0f), std::memory_order_relaxed);
            padLiveModDirty_[padIndex].store(1, std::memory_order_release);
            return true;
        case PAD_PARAM_GAIN:
            padLiveGain_[padIndex].store(clampFloat(value, 0.0f, 2.0f), std::memory_order_relaxed);
            padLiveModDirty_[padIndex].store(1, std::memory_order_release);
            return true;
        case PAD_PARAM_PAN:
            padLivePan_[padIndex].store(clampFloat(value, -1.0f, 1.0f), std::memory_order_relaxed);
            padLiveModDirty_[padIndex].store(1, std::memory_order_release);
            return true;
        case PAD_PARAM_FILTER_CUTOFF:
            padLiveFilterCutoff_[padIndex].store(clampFloat(value, 40.0f, 20000.0f), std::memory_order_relaxed);
            padLiveModDirty_[padIndex].store(1, std::memory_order_release);
            return true;
        case PAD_PARAM_FILTER_RES:
            padLiveFilterRes_[padIndex].store(clampFloat(value, 0.0f, 0.92f), std::memory_order_relaxed);
            padLiveModDirty_[padIndex].store(1, std::memory_order_release);
            return true;
        default:
            break;
    }

    EngineCommand cmd;
    cmd.type = CommandType::SET_PAD_PARAM;
    cmd.padIndex = padIndex;
    cmd.paramId = paramId;
    cmd.value = value;
    return commandQueue_.push(cmd);
}

bool AudioEngine::swapSample(uint8_t padIndex, SampleData* newSample) noexcept {
    if (padIndex >= NUM_PADS) return false;
    EngineCommand cmd;
    cmd.type = CommandType::SWAP_SAMPLE;
    cmd.padIndex = padIndex;
    cmd.samplePtr = newSample;
    return commandQueue_.push(cmd);
}

bool AudioEngine::stopAll() noexcept {
    EngineCommand cmd;
    cmd.type = CommandType::STOP_ALL;
    return commandQueue_.push(cmd);
}

void AudioEngine::drainRetiredPoolQueue() noexcept {
    std::lock_guard<std::mutex> lock(poolMutex_);
    RetiredPoolItem item;
    while (retiredPoolQueue_.pop(item)) {
        if (item.poolIndex < 0) continue;
        auto type = static_cast<MixerPluginType>(item.pluginType);
        if (type == MixerPluginType::DELAY && static_cast<size_t>(item.poolIndex) < MAX_CHAN_DELAY_POOL) {
            delayPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::REVERB && static_cast<size_t>(item.poolIndex) < MAX_CHAN_REVERB_POOL) {
            reverbPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::CHORUS && static_cast<size_t>(item.poolIndex) < MAX_CHAN_CHORUS_POOL) {
            chorusPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::SIDECHAIN && static_cast<size_t>(item.poolIndex) < MAX_CHAN_SIDECHAIN_POOL) {
            sidechainPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::PRO_EQ_4V && static_cast<size_t>(item.poolIndex) < MAX_CHAN_PROEQ_POOL) {
            proEqPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::OTT && static_cast<size_t>(item.poolIndex) < MAX_CHAN_OTT_POOL) {
            ottPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::VULF_COMP && static_cast<size_t>(item.poolIndex) < MAX_CHAN_VULF_POOL) {
            vulfPoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::GHZ_TAPE && static_cast<size_t>(item.poolIndex) < MAX_CHAN_TAPE_POOL) {
            tapePoolUsed_[item.poolIndex] = false;
        } else if (type == MixerPluginType::EXCITER_X && static_cast<size_t>(item.poolIndex) < MAX_CHAN_EXCITER_X_POOL) {
            exciterXPoolUsed_[item.poolIndex] = false;
        }
    }
}

bool AudioEngine::setMixerChannelVolume(uint8_t ch, float vol) noexcept {
    if (ch >= TOTAL_MIXER_BUSES) return false;
    mixerChannels_[ch].volume.store(clampFloat(vol, 0.0f, 1.5f), std::memory_order_relaxed);
    return true;
}

float AudioEngine::getMixerChannelVolume(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].volume.load(std::memory_order_relaxed) : 0.85f;
}

bool AudioEngine::setMixerChannelPan(uint8_t ch, float pan) noexcept {
    if (ch >= TOTAL_MIXER_BUSES) return false;
    mixerChannels_[ch].pan.store(clampFloat(pan, -1.0f, 1.0f), std::memory_order_relaxed);
    return true;
}

float AudioEngine::getMixerChannelPan(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].pan.load(std::memory_order_relaxed) : 0.0f;
}

bool AudioEngine::setMixerChannelSpatialPan(uint8_t ch, float x, float y, float z) noexcept {
    if (ch >= TOTAL_MIXER_BUSES) return false;
    mixerChannels_[ch].pan.store(SpatialPan3dDsp::clampCoord(x), std::memory_order_relaxed);
    mixerChannels_[ch].panY.store(SpatialPan3dDsp::clampCoord(y), std::memory_order_relaxed);
    mixerChannels_[ch].panZ.store(SpatialPan3dDsp::clampCoord(z), std::memory_order_relaxed);
    return true;
}

float AudioEngine::getMixerChannelPanY(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].panY.load(std::memory_order_relaxed) : 0.0f;
}

float AudioEngine::getMixerChannelPanZ(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].panZ.load(std::memory_order_relaxed) : 0.0f;
}

bool AudioEngine::setMixerChannelMute(uint8_t ch, bool mute) noexcept {
    if (ch >= TOTAL_MIXER_BUSES) return false;
    mixerChannels_[ch].mute.store(mute ? 1 : 0, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getMixerChannelMute(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) && (mixerChannels_[ch].mute.load(std::memory_order_relaxed) != 0);
}

bool AudioEngine::setMixerChannelSolo(uint8_t ch, bool solo) noexcept {
    if (ch >= TOTAL_MIXER_BUSES) return false;
    mixerChannels_[ch].solo.store(solo ? 1 : 0, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getMixerChannelSolo(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) && (mixerChannels_[ch].solo.load(std::memory_order_relaxed) != 0);
}

float AudioEngine::getMixerChannelPeak(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].peakLevel.load(std::memory_order_relaxed) : 0.0f;
}

float AudioEngine::getMixerChannelPeakL(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].peakLevelL.load(std::memory_order_relaxed) : 0.0f;
}

float AudioEngine::getMixerChannelPeakR(uint8_t ch) const noexcept {
    return (ch < TOTAL_MIXER_BUSES) ? mixerChannels_[ch].peakLevelR.load(std::memory_order_relaxed) : 0.0f;
}

bool AudioEngine::setMixerSlotPlugin(uint8_t ch, uint8_t slot, uint8_t pluginType) noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return false;

    drainRetiredPoolQueue();

    int16_t allocatedPoolIdx = -1;
    auto typeEnum = static_cast<MixerPluginType>(pluginType);
    {
        std::lock_guard<std::mutex> lock(poolMutex_);
        if (typeEnum == MixerPluginType::DELAY) {
            for (size_t i = 0; i < MAX_CHAN_DELAY_POOL; ++i) {
                if (!delayPoolUsed_[i]) {
                    delayPoolUsed_[i] = true;
                    delayPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::REVERB) {
            for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
                if (!reverbPoolUsed_[i]) {
                    reverbPoolUsed_[i] = true;
                    reverbPool_[i].init(static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000));
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::CHORUS) {
            for (size_t i = 0; i < MAX_CHAN_CHORUS_POOL; ++i) {
                if (!chorusPoolUsed_[i]) {
                    chorusPoolUsed_[i] = true;
                    chorusPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::SIDECHAIN) {
            for (size_t i = 0; i < MAX_CHAN_SIDECHAIN_POOL; ++i) {
                if (!sidechainPoolUsed_[i]) {
                    sidechainPoolUsed_[i] = true;
                    sidechainPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::PRO_EQ_4V) {
            for (size_t i = 0; i < MAX_CHAN_PROEQ_POOL; ++i) {
                if (!proEqPoolUsed_[i]) {
                    proEqPoolUsed_[i] = true;
                    proEqPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::OTT) {
            for (size_t i = 0; i < MAX_CHAN_OTT_POOL; ++i) {
                if (!ottPoolUsed_[i]) {
                    ottPoolUsed_[i] = true;
                    ottPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::VULF_COMP) {
            for (size_t i = 0; i < MAX_CHAN_VULF_POOL; ++i) {
                if (!vulfPoolUsed_[i]) {
                    vulfPoolUsed_[i] = true;
                    vulfPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::GHZ_TAPE) {
            for (size_t i = 0; i < MAX_CHAN_TAPE_POOL; ++i) {
                if (!tapePoolUsed_[i]) {
                    tapePoolUsed_[i] = true;
                    tapePool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        } else if (typeEnum == MixerPluginType::EXCITER_X) {
            for (size_t i = 0; i < MAX_CHAN_EXCITER_X_POOL; ++i) {
                if (!exciterXPoolUsed_[i]) {
                    exciterXPoolUsed_[i] = true;
                    exciterXPool_[i].init();
                    allocatedPoolIdx = static_cast<int16_t>(i);
                    break;
                }
            }
            if (allocatedPoolIdx < 0) return false;
        }
    }

    // Set sensible musical defaults for each plugin type
    MixerPluginSlotDsp& s = mixerChannels_[ch].slots[slot];
    for (size_t k = 0; k < MAX_MIXER_SLOT_PARAMS; ++k) {
        s.params[k].store(0.5f, std::memory_order_relaxed);
    }
    s.params[MAX_MIXER_SLOT_PARAMS - 1].store(0.0f, std::memory_order_relaxed); // M/S routing: ST default
    switch (typeEnum) {
        case MixerPluginType::FILTER:
            s.params[0].store(0.75f, std::memory_order_relaxed); // Cutoff
            s.params[1].store(0.20f, std::memory_order_relaxed); // Res
            s.params[2].store(0.00f, std::memory_order_relaxed); // LP/HP
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::EQ3:
            s.params[0].store(0.50f, std::memory_order_relaxed); // Low 0dB
            s.params[1].store(0.50f, std::memory_order_relaxed); // Mid 0dB
            s.params[2].store(0.50f, std::memory_order_relaxed); // High 0dB
            s.params[3].store(0.45f, std::memory_order_relaxed); // Mid Freq
            break;
        case MixerPluginType::COMPRESSOR:
            s.params[0].store(0.65f, std::memory_order_relaxed); // Thresh
            s.params[1].store(0.25f, std::memory_order_relaxed); // Ratio
            s.params[2].store(0.20f, std::memory_order_relaxed); // Makeup
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::SATURATOR:
            s.params[0].store(0.35f, std::memory_order_relaxed); // Drive
            s.params[1].store(0.70f, std::memory_order_relaxed); // Tone
            s.params[2].store(0.75f, std::memory_order_relaxed); // Out
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            s.params[4].store(0.00f, std::memory_order_relaxed); // Mode: 0=TAPE, 0.33=TUBE, 0.66=VCA, 1=TURBO
            break;
        case MixerPluginType::BITCRUSHER:
            s.params[0].store(0.35f, std::memory_order_relaxed); // Crush depth
            s.params[1].store(0.15f, std::memory_order_relaxed); // Rate reduction
            s.params[2].store(0.85f, std::memory_order_relaxed); // Out
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::DELAY:
            s.params[0].store(0.45f, std::memory_order_relaxed); // Time
            s.params[1].store(0.35f, std::memory_order_relaxed); // Feedback
            s.params[2].store(0.70f, std::memory_order_relaxed); // Tone
            s.params[3].store(0.35f, std::memory_order_relaxed); // Wet
            s.params[4].store(0.00f, std::memory_order_relaxed); // BPM Sync: 0=FREE, 1=SYNC
            s.params[5].store(7.0f / 13.0f, std::memory_order_relaxed); // Div: 1/8
            break;
        case MixerPluginType::REVERB:
            s.params[0].store(0.55f, std::memory_order_relaxed); // Room Size
            s.params[1].store(0.45f, std::memory_order_relaxed); // Damping
            s.params[2].store(0.60f, std::memory_order_relaxed); // Tail level
            s.params[3].store(0.30f, std::memory_order_relaxed); // Wet
            s.params[4].store(0.00f, std::memory_order_relaxed); // BPM Sync: 0=FREE, 1=SYNC
            s.params[5].store(10.0f / 13.0f, std::memory_order_relaxed); // Div: 1/16 pre-delay / tail
            break;
        case MixerPluginType::CHORUS:
            s.params[0].store(0.25f, std::memory_order_relaxed); // Rate
            s.params[1].store(0.50f, std::memory_order_relaxed); // Depth
            s.params[2].store(0.20f, std::memory_order_relaxed); // Feedback
            s.params[3].store(0.50f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::AUTOPAN:
            s.params[0].store(0.35f, std::memory_order_relaxed); // Rate
            s.params[1].store(0.65f, std::memory_order_relaxed); // Depth
            s.params[2].store(0.00f, std::memory_order_relaxed); // Pan / Trem blend
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::LIMITER:
            s.params[0].store(0.90f, std::memory_order_relaxed); // Ceiling
            s.params[1].store(0.25f, std::memory_order_relaxed); // Input gain
            s.params[2].store(0.40f, std::memory_order_relaxed); // Release
            s.params[3].store(1.00f, std::memory_order_relaxed); // Wet
            break;
        case MixerPluginType::SIDECHAIN:
            s.params[0].store(0.62f, std::memory_order_relaxed); // Sens / Thresh (~-28dB)
            s.params[1].store(0.85f, std::memory_order_relaxed); // Depth / Amount
            s.params[2].store(0.04f, std::memory_order_relaxed); // Attack (fast ~3.5ms)
            s.params[3].store(0.28f, std::memory_order_relaxed); // Release (~180ms)
            s.params[4].store(0.00f, std::memory_order_relaxed); // Mode: 0=DUCK, 0.5=SOOTHE, 1=GULLFOSS
            s.params[5].store(11.0f / 74.0f, std::memory_order_relaxed); // Default Key: PAD 01 (Kick)
            s.params[6].store(0.50f, std::memory_order_relaxed); // Phase: 0=OFF, 0.5=ALIGN, 1=INV
            s.params[7].store(0.00f, std::memory_order_relaxed); // Spectral Mask blend (0..1 in DUCK)
            break;
        case MixerPluginType::FREE_CLIP:
            s.params[0].store(0.42f, std::memory_order_relaxed); // Input Gain (~+3.1 dB)
            s.params[1].store(0.85f, std::memory_order_relaxed); // Ceiling (~-2.7 dB)
            s.params[2].store(0.60f, std::memory_order_relaxed); // Clip Type: 0..5 (default TANH)
            s.params[3].store(0.25f, std::memory_order_relaxed); // DPC high-freq transient punch
            s.params[4].store(0.00f, std::memory_order_relaxed); // Erosion sine/noise grit
            s.params[5].store(1.00f, std::memory_order_relaxed); // Mix (Dry/Wet)
            break;
        case MixerPluginType::PRO_EQ_4V:
            // Band 1: Low Shelf @ ~95Hz (ST)
            s.params[0].store(0.225f, std::memory_order_relaxed);
            s.params[1].store(0.50f,  std::memory_order_relaxed);
            s.params[2].store(0.25f,  std::memory_order_relaxed);
            s.params[3].store(0.00f,  std::memory_order_relaxed);
            // Band 2: Lo-Mid Bell @ ~320Hz (ST)
            s.params[4].store(0.401f, std::memory_order_relaxed);
            s.params[5].store(0.50f,  std::memory_order_relaxed);
            s.params[6].store(0.45f,  std::memory_order_relaxed);
            s.params[7].store(0.00f,  std::memory_order_relaxed);
            // Band 3: Hi-Mid Bell @ ~2.2kHz (ST)
            s.params[8].store(0.680f, std::memory_order_relaxed);
            s.params[9].store(0.50f,  std::memory_order_relaxed);
            s.params[10].store(0.45f, std::memory_order_relaxed);
            s.params[11].store(0.00f, std::memory_order_relaxed);
            // Band 4: High Shelf @ ~8.5kHz (ST)
            s.params[12].store(0.876f, std::memory_order_relaxed);
            s.params[13].store(0.50f,  std::memory_order_relaxed);
            s.params[14].store(0.25f,  std::memory_order_relaxed);
            s.params[15].store(0.00f,  std::memory_order_relaxed);
            // Shapes: 0=Bell, 0.33=LShelf, 0.66=HShelf, 1.0=Cut
            s.params[16].store(0.33f, std::memory_order_relaxed);
            s.params[17].store(0.00f, std::memory_order_relaxed);
            s.params[18].store(0.00f, std::memory_order_relaxed);
            s.params[19].store(0.66f, std::memory_order_relaxed);
            // Global: Resonance Suppression (0% flat by default!), Sens, Out Gain (0dB), Monitor (ST)
            s.params[20].store(0.00f, std::memory_order_relaxed);
            s.params[21].store(0.55f, std::memory_order_relaxed);
            s.params[22].store(0.50f, std::memory_order_relaxed);
            s.params[23].store(0.00f, std::memory_order_relaxed);
            break;
        case MixerPluginType::OTT:
            s.params[0].store(0.75f, std::memory_order_relaxed);  // Depth 75%
            s.params[1].store(0.50f, std::memory_order_relaxed);  // Time 100%
            s.params[2].store(0.50f, std::memory_order_relaxed);  // In Gain 0dB
            s.params[3].store(0.50f, std::memory_order_relaxed);  // Out Gain 0dB
            s.params[4].store(0.50f, std::memory_order_relaxed);  // Upward 100%
            s.params[5].store(0.50f, std::memory_order_relaxed);  // Downward 100%
            for (int k = 6; k < 15; ++k) {
                s.params[k].store(0.50f, std::memory_order_relaxed); // L/M/H Gain, Thr, Bias
            }
            break;
        case MixerPluginType::VULF_COMP:
            s.params[0].store(0.45f, std::memory_order_relaxed); // Comp
            s.params[1].store(0.25f, std::memory_order_relaxed); // Lo-Fi
            s.params[2].store(0.18f, std::memory_order_relaxed); // Wow
            s.params[3].store(0.30f, std::memory_order_relaxed); // Drive
            s.params[4].store(0.85f, std::memory_order_relaxed); // Mix
            s.params[5].store(0.50f, std::memory_order_relaxed); // Out (0dB)
            break;
        case MixerPluginType::GHZ_TAPE:
            s.params[0].store(0.35f, std::memory_order_relaxed); // Drive
            s.params[1].store(0.22f, std::memory_order_relaxed); // Wow
            s.params[2].store(0.16f, std::memory_order_relaxed); // Flutter
            s.params[3].store(0.60f, std::memory_order_relaxed); // Tone
            s.params[4].store(0.12f, std::memory_order_relaxed); // Hiss
            s.params[5].store(0.50f, std::memory_order_relaxed); // Speed (15 IPS)
            s.params[6].store(0.90f, std::memory_order_relaxed); // Mix
            s.params[7].store(0.50f, std::memory_order_relaxed); // Out (0dB)
            break;
        case MixerPluginType::GHZ_TUPE:
            s.params[0].store(0.32f, std::memory_order_relaxed); // Drive
            s.params[1].store(0.55f, std::memory_order_relaxed); // Tube
            s.params[2].store(0.42f, std::memory_order_relaxed); // Tape
            s.params[3].store(0.55f, std::memory_order_relaxed); // Emphasis tilt
            s.params[4].store(0.52f, std::memory_order_relaxed); // Bias
            s.params[5].store(1.00f, std::memory_order_relaxed); // Mode: BOTH
            s.params[6].store(0.85f, std::memory_order_relaxed); // Mix
            s.params[7].store(0.50f, std::memory_order_relaxed); // Out (0dB)
            break;
        case MixerPluginType::PUNCHER:
            s.params[0].store(0.50f, std::memory_order_relaxed); // Attack (0.0)
            s.params[1].store(0.50f, std::memory_order_relaxed); // Sustain (0.0)
            s.params[2].store(0.50f, std::memory_order_relaxed); // Bias
            s.params[3].store(1.00f, std::memory_order_relaxed); // Mix
            break;
        case MixerPluginType::TRANSIENT_STEREO:
            s.params[0].store(0.25f, std::memory_order_relaxed); // Threshold
            s.params[1].store(0.65f, std::memory_order_relaxed); // Transient Width (1.3x)
            s.params[2].store(0.50f, std::memory_order_relaxed); // Body Width (1.0x)
            s.params[3].store(1.00f, std::memory_order_relaxed); // Mix
            break;
        case MixerPluginType::KARBURATOR:
            s.params[0].store(0.333f, std::memory_order_relaxed); // Mode: TUBE (1/3)
            s.params[1].store(0.35f, std::memory_order_relaxed);  // Drive
            s.params[2].store(0.50f, std::memory_order_relaxed);  // Color (0.0 flat)
            s.params[3].store(0.00f, std::memory_order_relaxed);  // Stereo Turbo
            s.params[4].store(1.00f, std::memory_order_relaxed);  // Mix
            s.params[5].store(0.55f, std::memory_order_relaxed);  // Phase Safety (+0.05)
            break;
        case MixerPluginType::EXCITER_X:
            s.params[0].store(0.42f, std::memory_order_relaxed);  // XOV LO (~210Hz)
            s.params[1].store(0.48f, std::memory_order_relaxed);  // XOV HI (~4.1kHz)
            s.params[2].store(0.00f, std::memory_order_relaxed);  // Phase: MIN (LR4)
            s.params[3].store(0.00f, std::memory_order_relaxed);  // Route: ST
            s.params[4].store(1.00f, std::memory_order_relaxed);  // Global Mix
            s.params[5].store(0.50f, std::memory_order_relaxed);  // Out 0dB
            // LOW band (6..11)
            s.params[6].store(0.28f, std::memory_order_relaxed);  // L DRV
            s.params[7].store(0.00f, std::memory_order_relaxed);  // L SAT: WARM
            s.params[8].store(0.85f, std::memory_order_relaxed);  // L MIX
            s.params[9].store(0.50f, std::memory_order_relaxed);  // L M/S bal
            s.params[10].store(0.28f, std::memory_order_relaxed); // L DRV M
            s.params[11].store(0.15f, std::memory_order_relaxed); // L DRV S
            // MID band (12..17)
            s.params[12].store(0.35f, std::memory_order_relaxed); // M DRV
            s.params[13].store(2.0f / 6.0f, std::memory_order_relaxed); // M SAT: TAPE
            s.params[14].store(0.85f, std::memory_order_relaxed); // M MIX
            s.params[15].store(0.50f, std::memory_order_relaxed); // M M/S bal
            s.params[16].store(0.35f, std::memory_order_relaxed); // M DRV M
            s.params[17].store(0.30f, std::memory_order_relaxed); // M DRV S
            // HIGH band (18..23)
            s.params[18].store(0.40f, std::memory_order_relaxed); // H DRV
            s.params[19].store(3.0f / 6.0f, std::memory_order_relaxed); // H SAT: TUBE
            s.params[20].store(0.90f, std::memory_order_relaxed); // H MIX
            s.params[21].store(0.50f, std::memory_order_relaxed); // H M/S bal
            s.params[22].store(0.30f, std::memory_order_relaxed); // H DRV M
            s.params[23].store(0.48f, std::memory_order_relaxed); // H DRV S
            break;
        case MixerPluginType::SUPER_COMP:
            s.params[0].store(0.667f, std::memory_order_relaxed); // Thresh: -20 dB
            s.params[1].store(0.34f, std::memory_order_relaxed);  // Ratio: ~3:1
            s.params[2].store(0.35f, std::memory_order_relaxed);  // Attack: ~5.6 ms
            s.params[3].store(0.36f, std::memory_order_relaxed);  // Release: ~60 ms
            s.params[4].store(0.50f, std::memory_order_relaxed);  // Gain: 0 dB
            s.params[5].store(1.00f, std::memory_order_relaxed);  // ARC: ON
            s.params[6].store(0.00f, std::memory_order_relaxed);  // Mode: OPTO (0=OPTO, 1=ELECTRO)
            s.params[7].store(1.00f, std::memory_order_relaxed);  // Char: WARM (0=SMOOTH, 1=WARM)
            s.params[8].store(0.50f, std::memory_order_relaxed);  // Knee: 6 dB
            s.params[9].store(1.00f, std::memory_order_relaxed);  // Mix: 100%
            break;
        case MixerPluginType::TRANSIENT_SHAPE:
            s.params[0].store(0.50f, std::memory_order_relaxed);  // Attack: 0%
            s.params[1].store(0.50f, std::memory_order_relaxed);  // Sustain: 0%
            s.params[2].store(0.40f, std::memory_order_relaxed);  // Speed
            s.params[3].store(0.50f, std::memory_order_relaxed);  // Focus: FULL
            s.params[4].store(0.35f, std::memory_order_relaxed);  // Soft Clip guard
            s.params[5].store(1.00f, std::memory_order_relaxed);  // Mix: 100%
            s.params[6].store(0.50f, std::memory_order_relaxed);  // Out: 0 dB
            break;
        case MixerPluginType::NONE:
        default:
            break;
    }

    s.uiPluginType.store(pluginType, std::memory_order_relaxed);
    s.bypassed.store(0, std::memory_order_relaxed);

    EngineCommand cmd;
    cmd.type = CommandType::SET_MIXER_SLOT;
    cmd.padIndex = ch;
    cmd.stepIndex = slot;
    cmd.stepActive = pluginType;
    cmd.poolIndex = allocatedPoolIdx;
    if (!commandQueue_.push(cmd)) {
        // Queue full: reclaim allocated pool index
        std::lock_guard<std::mutex> lock(poolMutex_);
        if (allocatedPoolIdx >= 0) {
            if (typeEnum == MixerPluginType::DELAY) delayPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::REVERB) reverbPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::CHORUS) chorusPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::SIDECHAIN) sidechainPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::PRO_EQ_4V) proEqPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::OTT) ottPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::VULF_COMP) vulfPoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::GHZ_TAPE) tapePoolUsed_[allocatedPoolIdx] = false;
            else if (typeEnum == MixerPluginType::EXCITER_X) exciterXPoolUsed_[allocatedPoolIdx] = false;
        }
        return false;
    }
    return true;
}

uint8_t AudioEngine::getMixerSlotPlugin(uint8_t ch, uint8_t slot) const noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return 0;
    return mixerChannels_[ch].slots[slot].uiPluginType.load(std::memory_order_relaxed);
}

bool AudioEngine::setMixerSlotBypass(uint8_t ch, uint8_t slot, bool bypassed) noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return false;
    mixerChannels_[ch].slots[slot].bypassed.store(bypassed ? 1 : 0, std::memory_order_relaxed);
    mixerChannels_[ch].slots[slot].wakeRequested.store(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getMixerSlotBypass(uint8_t ch, uint8_t slot) const noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return false;
    return mixerChannels_[ch].slots[slot].bypassed.load(std::memory_order_relaxed) != 0;
}

bool AudioEngine::setMixerSlotParam(uint8_t ch, uint8_t slot, uint8_t paramIdx, float normValue) noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS || paramIdx >= MAX_MIXER_SLOT_PARAMS) return false;
    mixerChannels_[ch].slots[slot].params[paramIdx].store(clampFloat(normValue, 0.0f, 1.0f), std::memory_order_relaxed);
    mixerChannels_[ch].slots[slot].wakeRequested.store(1, std::memory_order_relaxed);
    return true;
}

float AudioEngine::getMixerSlotParam(uint8_t ch, uint8_t slot, uint8_t paramIdx) const noexcept {
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS || paramIdx >= MAX_MIXER_SLOT_PARAMS) return 0.5f;
    return mixerChannels_[ch].slots[slot].params[paramIdx].load(std::memory_order_relaxed);
}

void AudioEngine::getMixerSlotMeters(uint8_t ch, uint8_t slot, float* outMeters5) const noexcept {
    if (!outMeters5) return;
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) {
        for (int i = 0; i < 5; ++i) outMeters5[i] = 0.0f;
        return;
    }
    for (int i = 0; i < 5; ++i) {
        outMeters5[i] = mixerChannels_[ch].slots[slot].meterValues[i].load(std::memory_order_relaxed);
    }
}

void AudioEngine::getOttMeters(uint8_t ch, uint8_t slot, float* outMeters9) const noexcept {
    if (!outMeters9) return;
    for (int i = 0; i < 9; ++i) outMeters9[i] = 0.0f;
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return;
    const MixerPluginSlotDsp& s = mixerChannels_[ch].slots[slot];
    if (s.activeType != MixerPluginType::OTT || s.poolIndex < 0 || static_cast<size_t>(s.poolIndex) >= MAX_CHAN_OTT_POOL) return;
    const OttPoolItem& ott = ottPool_[s.poolIndex];
    for (int b = 0; b < 3; ++b) {
        outMeters9[b]     = ott.meterPre[b].load(std::memory_order_relaxed);
        outMeters9[3 + b] = ott.meterPost[b].load(std::memory_order_relaxed);
        outMeters9[6 + b] = ott.meterDelta[b].load(std::memory_order_relaxed);
    }
}

void AudioEngine::getSidechainMeters(uint8_t ch, uint8_t slot, float* outMeters12) const noexcept {
    if (!outMeters12) return;
    for (int i = 0; i < 12; ++i) outMeters12[i] = 0.0f;
    if (ch >= TOTAL_MIXER_BUSES || slot >= NUM_MIXER_SLOTS) return;
    const MixerPluginSlotDsp& s = mixerChannels_[ch].slots[slot];
    if (s.activeType != MixerPluginType::SIDECHAIN || s.poolIndex < 0 || static_cast<size_t>(s.poolIndex) >= MAX_CHAN_SIDECHAIN_POOL) return;
    const ChannelSidechainPoolItem& sc = sidechainPool_[s.poolIndex];
    outMeters12[0] = sc.meterKeyPeak.load(std::memory_order_relaxed);
    outMeters12[1] = sc.meterBroadGr.load(std::memory_order_relaxed);
    for (int b = 0; b < 4; ++b) {
        outMeters12[2 + b] = sc.meterBandDelta[b].load(std::memory_order_relaxed);
    }
    outMeters12[6] = sc.meterOutPeak.load(std::memory_order_relaxed);
    outMeters12[7] = sc.meterModeIdx.load(std::memory_order_relaxed);
    outMeters12[8] = sc.meterKeyActive.load(std::memory_order_relaxed);
    outMeters12[9] = sc.meterThreshNorm.load(std::memory_order_relaxed);
    outMeters12[10] = sc.meterPhaseCorr.load(std::memory_order_relaxed);
    outMeters12[11] = sc.meterMaskGr.load(std::memory_order_relaxed);
}

bool AudioEngine::swapTimelineClip(uint8_t trackIdx, SampleData* newSample) noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return false;
    timelineTracks_[trackIdx].cachedFrames.store(newSample ? newSample->frames : 0, std::memory_order_relaxed);
    timelineTracks_[trackIdx].cachedSampleRate.store(newSample ? newSample->sampleRate : 48000, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::SWAP_TIMELINE_CLIP;
    cmd.padIndex = trackIdx;
    cmd.samplePtr = newSample;
    return commandQueue_.push(cmd);
}

bool AudioEngine::setTimelineTrackParam(uint8_t trackIdx, uint8_t paramId, float value) noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return false;
    switch (paramId) {
        case 0: // startBeat
            timelineTracks_[trackIdx].startBeat.store(std::max(0.0f, value), std::memory_order_relaxed);
            return true;
        case 1: // sourceBpm
            timelineTracks_[trackIdx].sourceBpm.store(clampFloat(value, 40.0f, 300.0f), std::memory_order_relaxed);
            return true;
        case 2: // gain
            timelineTracks_[trackIdx].gain.store(clampFloat(value, 0.0f, 1.5f), std::memory_order_relaxed);
            return true;
        case 3: // mute
            timelineTracks_[trackIdx].mute.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case 4: // stretchEnabled
            timelineTracks_[trackIdx].stretchEnabled.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case 5: { // trimStartNorm
            float endNorm = timelineTracks_[trackIdx].trimEndNorm.load(std::memory_order_relaxed);
            timelineTracks_[trackIdx].trimStartNorm.store(clampFloat(value, 0.0f, std::max(0.0f, endNorm - 0.01f)), std::memory_order_relaxed);
            return true;
        }
        case 6: { // trimEndNorm
            float startNorm = timelineTracks_[trackIdx].trimStartNorm.load(std::memory_order_relaxed);
            timelineTracks_[trackIdx].trimEndNorm.store(clampFloat(value, std::min(1.0f, startNorm + 0.01f), 1.0f), std::memory_order_relaxed);
            return true;
        }
        case 7: // lengthBeats (<=0 means auto natural duration)
            timelineTracks_[trackIdx].lengthBeats.store(value > 0.05f ? clampFloat(value, 0.25f, 512.0f) : 0.0f, std::memory_order_relaxed);
            return true;
        case 8: // loopEnabled
            timelineTracks_[trackIdx].loopEnabled.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case 9: // pitchSemitones
            timelineTracks_[trackIdx].pitchSemitones.store(clampFloat(value, -24.0f, 24.0f), std::memory_order_relaxed);
            return true;
        case 10: // pan
            timelineTracks_[trackIdx].pan.store(clampFloat(value, -1.0f, 1.0f), std::memory_order_relaxed);
            return true;
        case 11: // solo
            timelineTracks_[trackIdx].solo.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case 12: // bypassMasterFx (direct unrouted consolidated audio)
            timelineTracks_[trackIdx].bypassMasterFx.store(value > 0.5f ? 1 : 0, std::memory_order_relaxed);
            return true;
        case 13: { // mixerChannel (-1 = Master, 0..9 = Mixer CH 1..10)
            int32_t ch = static_cast<int32_t>(std::lround(value));
            if (ch < 0) ch = -1;
            else if (ch >= static_cast<int32_t>(NUM_MIXER_CHANNELS)) ch = static_cast<int32_t>(NUM_MIXER_CHANNELS) - 1;
            timelineTracks_[trackIdx].mixerChannel.store(ch, std::memory_order_release);
            return true;
        }
        default:
            return false;
    }
}

float AudioEngine::getTimelineTrackParam(uint8_t trackIdx, uint8_t paramId) const noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return 0.0f;
    switch (paramId) {
        case 0: return timelineTracks_[trackIdx].startBeat.load(std::memory_order_relaxed);
        case 1: return timelineTracks_[trackIdx].sourceBpm.load(std::memory_order_relaxed);
        case 2: return timelineTracks_[trackIdx].gain.load(std::memory_order_relaxed);
        case 3: return timelineTracks_[trackIdx].mute.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case 4: return timelineTracks_[trackIdx].stretchEnabled.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case 5: return timelineTracks_[trackIdx].trimStartNorm.load(std::memory_order_relaxed);
        case 6: return timelineTracks_[trackIdx].trimEndNorm.load(std::memory_order_relaxed);
        case 7: return timelineTracks_[trackIdx].lengthBeats.load(std::memory_order_relaxed);
        case 8: return timelineTracks_[trackIdx].loopEnabled.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case 9: return timelineTracks_[trackIdx].pitchSemitones.load(std::memory_order_relaxed);
        case 10: return timelineTracks_[trackIdx].pan.load(std::memory_order_relaxed);
        case 11: return timelineTracks_[trackIdx].solo.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case 12: return timelineTracks_[trackIdx].bypassMasterFx.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case 13: return static_cast<float>(timelineTracks_[trackIdx].mixerChannel.load(std::memory_order_relaxed));
        default: return 0.0f;
    }
}

bool AudioEngine::isTimelineTrackLoaded(uint8_t trackIdx) const noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return false;
    return timelineTracks_[trackIdx].cachedFrames.load(std::memory_order_relaxed) > 0;
}

int32_t AudioEngine::getTimelineTrackFrames(uint8_t trackIdx) const noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return 0;
    return timelineTracks_[trackIdx].cachedFrames.load(std::memory_order_relaxed);
}

int32_t AudioEngine::getTimelineTrackSampleRate(uint8_t trackIdx) const noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS) return 48000;
    return timelineTracks_[trackIdx].cachedSampleRate.load(std::memory_order_relaxed);
}

bool AudioEngine::saveTimelineClipToWav(uint8_t trackIdx, const char* filePath) const noexcept {
    if (trackIdx >= MAX_TIMELINE_TRACKS || !filePath) return false;
    const SampleData* sample = timelineTracks_[trackIdx].sample;
    if (!sample || !sample->left || sample->frames <= 0) return false;

    int32_t frames = sample->frames;
    int32_t sampleRate = sample->sampleRate;
    FILE* fp = fopen(filePath, "wb");
    if (!fp) return false;

    int32_t channels = 2;
    int32_t bytesPerSample = 2;
    int32_t dataSize = frames * channels * bytesPerSample;
    int32_t fileSize = 44 + dataSize;

    fwrite("RIFF", 1, 4, fp);
    int32_t chunkSize = fileSize - 8;
    fwrite(&chunkSize, 4, 1, fp);
    fwrite("WAVE", 1, 4, fp);
    fwrite("fmt ", 1, 4, fp);
    int32_t subchunk1Size = 16;
    fwrite(&subchunk1Size, 4, 1, fp);
    int16_t audioFormat = 1;
    fwrite(&audioFormat, 2, 1, fp);
    int16_t numChannels = static_cast<int16_t>(channels);
    fwrite(&numChannels, 2, 1, fp);
    fwrite(&sampleRate, 4, 1, fp);
    int32_t byteRate = sampleRate * channels * bytesPerSample;
    fwrite(&byteRate, 4, 1, fp);
    int16_t blockAlign = static_cast<int16_t>(channels * bytesPerSample);
    fwrite(&blockAlign, 2, 1, fp);
    int16_t bitsPerSample = 16;
    fwrite(&bitsPerSample, 2, 1, fp);
    fwrite("data", 1, 4, fp);
    fwrite(&dataSize, 4, 1, fp);

    const float* L = sample->left;
    const float* R = sample->right ? sample->right : sample->left;
    constexpr size_t CHUNK_FRAMES = 1024;
    int16_t pcmBuf[CHUNK_FRAMES * 2];
    for (int32_t f = 0; f < frames; f += CHUNK_FRAMES) {
        int32_t chunk = std::min(static_cast<int32_t>(CHUNK_FRAMES), frames - f);
        for (int32_t i = 0; i < chunk; ++i) {
            float valL = std::max(-1.0f, std::min(1.0f, L[f + i]));
            float valR = std::max(-1.0f, std::min(1.0f, R[f + i]));
            pcmBuf[i * 2]     = static_cast<int16_t>(valL * 32767.0f);
            pcmBuf[i * 2 + 1] = static_cast<int16_t>(valR * 32767.0f);
        }
        fwrite(pcmBuf, sizeof(int16_t), chunk * 2, fp);
    }
    fclose(fp);
    return true;
}

void AudioEngine::setTimelineLoop(bool loopEnabled, float loopEndBeat) noexcept {
    timelineLoopEnabled_.store(loopEnabled, std::memory_order_relaxed);
    timelineLoopEndBeat_.store(std::max(1.0f, loopEndBeat), std::memory_order_relaxed);
}

bool AudioEngine::seekTimelineBeat(float beat) noexcept {
    float safeBeat = std::max(0.0f, beat);
    timelinePlayheadBeat_.store(safeBeat, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::SEEK_TIMELINE;
    cmd.value = safeBeat;
    return commandQueue_.push(cmd);
}

void AudioEngine::setTimelinePatternSlot(
    int32_t slotIdx, int32_t lengthSteps, int32_t count,
    const int32_t* pads, const int32_t* ticks,
    const float* velocities, const float* shifts,
    const int32_t* durationTicks, const float* pitchOffsets) noexcept {
    if (slotIdx < 0 || slotIdx >= static_cast<int32_t>(MAX_TIMELINE_PATTERN_SLOTS)) return;
    std::lock_guard<std::mutex> lock(arrangementMutex_);
    int32_t active = activeArrangementBuf_.load(std::memory_order_relaxed);
    int32_t back = 1 - active;
    arrangementBuffers_[back] = arrangementBuffers_[active];
    TimelinePatternSlotDsp& slot = arrangementBuffers_[back].slots[slotIdx];
    slot.lengthSteps = (lengthSteps >= 1 && lengthSteps <= static_cast<int32_t>(MAX_STEPS)) ? lengthSteps : 16;
    int32_t safeCount = (count > 0 && pads && ticks && velocities && shifts && durationTicks)
        ? std::min<int32_t>(count, static_cast<int32_t>(MAX_TIMELINE_SLOT_NOTES))
        : 0;
    slot.noteCount = safeCount;
    for (int32_t i = 0; i < safeCount; ++i) {
        slot.notes[i].pad = static_cast<uint8_t>(std::max(0, std::min<int32_t>(static_cast<int32_t>(NUM_PADS) - 1, pads[i])));
        slot.notes[i].tick = static_cast<uint16_t>(std::max(0, std::min<int32_t>(static_cast<int32_t>(MAX_TICKS) - 1, ticks[i])));
        slot.notes[i].velocity = clampFloat(velocities[i], 0.01f, 1.0f);
        slot.notes[i].shift = clampFloat(shifts[i], -0.50f, 0.75f);
        slot.notes[i].durationTicks = static_cast<uint16_t>(std::max<int32_t>(1, std::min<int32_t>(static_cast<int32_t>(MAX_TICKS), durationTicks[i])));
        slot.notes[i].pitchOffset = pitchOffsets ? clampFloat(pitchOffsets[i], -36.0f, 36.0f) : 0.0f;
    }
    activeArrangementBuf_.store(back, std::memory_order_release);
}

void AudioEngine::setTimelinePatternClips(
    int32_t count, const int32_t* patternIndices,
    const float* startBeats, const float* lengthBeats,
    const int32_t* mutes) noexcept {
    std::lock_guard<std::mutex> lock(arrangementMutex_);
    int32_t active = activeArrangementBuf_.load(std::memory_order_relaxed);
    int32_t back = 1 - active;
    arrangementBuffers_[back] = arrangementBuffers_[active];
    int32_t safeCount = (count > 0 && patternIndices && startBeats && lengthBeats && mutes)
        ? std::min<int32_t>(count, static_cast<int32_t>(MAX_TIMELINE_PAT_CLIPS))
        : 0;
    arrangementBuffers_[back].clipCount = safeCount;
    for (int32_t i = 0; i < safeCount; ++i) {
        TimelinePatternClipDsp& clip = arrangementBuffers_[back].clips[i];
        clip.active = true;
        clip.patternIdx = static_cast<uint8_t>(std::max(0, std::min<int32_t>(static_cast<int32_t>(MAX_TIMELINE_PATTERN_SLOTS) - 1, patternIndices[i])));
        clip.startBeat = std::max(0.0f, startBeats[i]);
        clip.lengthBeats = std::max(0.25f, lengthBeats[i]);
        clip.mute = (mutes[i] != 0);
    }
    for (int32_t i = safeCount; i < static_cast<int32_t>(MAX_TIMELINE_PAT_CLIPS); ++i) {
        arrangementBuffers_[back].clips[i].active = false;
    }
    activeArrangementBuf_.store(back, std::memory_order_release);
}

bool AudioEngine::cloneTimelineClip(uint8_t srcTrackIdx, uint8_t dstTrackIdx) noexcept {
    if (srcTrackIdx >= MAX_TIMELINE_TRACKS || dstTrackIdx >= MAX_TIMELINE_TRACKS || srcTrackIdx == dstTrackIdx) {
        return false;
    }
    const SampleData* src = timelineTracks_[srcTrackIdx].sample;
    if (!src || !src->left || src->frames <= 0) return false;

    int32_t frames = src->frames;
    auto* copy = new SampleData();
    copy->frames = frames;
    copy->sampleRate = src->sampleRate;
    copy->isBuiltin = false;
    copy->left = new float[frames];
    copy->right = new float[frames];
    std::memcpy(copy->left, src->left, static_cast<size_t>(frames) * sizeof(float));
    if (src->right) {
        std::memcpy(copy->right, src->right, static_cast<size_t>(frames) * sizeof(float));
    } else {
        std::memcpy(copy->right, src->left, static_cast<size_t>(frames) * sizeof(float));
    }

    drainFreeQueue();
    if (!swapTimelineClip(dstTrackIdx, copy)) {
        delete[] copy->left;
        delete[] copy->right;
        delete copy;
        return false;
    }

    timelineTracks_[dstTrackIdx].startBeat.store(timelineTracks_[srcTrackIdx].startBeat.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].sourceBpm.store(timelineTracks_[srcTrackIdx].sourceBpm.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].gain.store(timelineTracks_[srcTrackIdx].gain.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].mute.store(timelineTracks_[srcTrackIdx].mute.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].stretchEnabled.store(timelineTracks_[srcTrackIdx].stretchEnabled.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].trimStartNorm.store(timelineTracks_[srcTrackIdx].trimStartNorm.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].trimEndNorm.store(timelineTracks_[srcTrackIdx].trimEndNorm.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].lengthBeats.store(timelineTracks_[srcTrackIdx].lengthBeats.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].loopEnabled.store(timelineTracks_[srcTrackIdx].loopEnabled.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].pitchSemitones.store(timelineTracks_[srcTrackIdx].pitchSemitones.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].pan.store(timelineTracks_[srcTrackIdx].pan.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].solo.store(timelineTracks_[srcTrackIdx].solo.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].mixerChannel.store(timelineTracks_[srcTrackIdx].mixerChannel.load(std::memory_order_relaxed), std::memory_order_relaxed);
    timelineTracks_[dstTrackIdx].bypassMasterFx.store(timelineTracks_[srcTrackIdx].bypassMasterFx.load(std::memory_order_relaxed), std::memory_order_relaxed);
    return true;
}

void AudioEngine::setTimelineAutomationClips(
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
    const int32_t* patternIndices) noexcept {
    std::lock_guard<std::mutex> lock(automationMutex_);
    int32_t active = activeAutomationBuf_.load(std::memory_order_relaxed);
    int32_t back = 1 - active;
    AutomationSnapshot& dst = automationBuffers_[back];
    int32_t safeCount = (count > 0 && targetTypes && targetIds && targetSubIds && targetParamIds &&
                         startBeats && lengthBeats && minVals && maxVals && mutes && pointCounts)
        ? std::min<int32_t>(count, static_cast<int32_t>(MAX_AUTOMATION_CLIPS))
        : 0;
    dst.clipCount = safeCount;
    int32_t pointCursor = 0;
    for (int32_t i = 0; i < safeCount; ++i) {
        AutomationClipDsp& clip = dst.clips[i];
        clip.active = true;
        clip.targetType = static_cast<uint8_t>(std::max(0, targetTypes[i]));
        clip.targetId = static_cast<int16_t>(targetIds[i]);
        clip.targetSubId = static_cast<int16_t>(targetSubIds[i]);
        clip.targetParamId = static_cast<int16_t>(targetParamIds[i]);
        clip.startBeat = std::max(0.0f, startBeats[i]);
        clip.lengthBeats = std::max(0.25f, lengthBeats[i]);
        clip.minVal = minVals[i];
        clip.maxVal = maxVals[i];
        clip.mute = (mutes[i] != 0);
        clip.patternIndex = (patternIndices != nullptr) ? static_cast<int16_t>(patternIndices[i]) : -1;
        int32_t rawPts = std::max(0, pointCounts[i]);
        int32_t safePts = std::min<int32_t>(rawPts, static_cast<int32_t>(MAX_AUTOMATION_POINTS));
        clip.pointCount = safePts;
        if (flatPointBeats && flatPointValues) {
            for (int32_t p = 0; p < safePts; ++p) {
                clip.points[p].beatOffset = clampFloat(flatPointBeats[pointCursor + p], 0.0f, clip.lengthBeats);
                clip.points[p].valueNorm = clampFloat(flatPointValues[pointCursor + p], 0.0f, 1.0f);
            }
        }
        pointCursor += rawPts;
    }
    for (int32_t i = safeCount; i < static_cast<int32_t>(MAX_AUTOMATION_CLIPS); ++i) {
        dst.clips[i].active = false;
        dst.clips[i].pointCount = 0;
        dst.clips[i].patternIndex = -1;
    }
    activeAutomationBuf_.store(back, std::memory_order_release);
}

void AudioEngine::evaluateAutomationAtBeat(
    double beat,
    bool isSongMode,
    int32_t activePatternIndex,
    double patternLengthBeats) noexcept {
    const AutomationSnapshot& snap = automationBuffers_[activeAutomationBuf_.load(std::memory_order_acquire)];
    if (snap.clipCount <= 0) return;

    // Pass 0: Global Timeline clips (evaluated in BOTH Song and Pattern modes whenever beat is in range,
    // matching UI AutomationSupport.evaluateAutomationClipsMap so live audio never diverges from UI).
    // Pass 1: Pattern-Exclusive clips (Pattern mode only, matching activePatternIndex), evaluated second
    // so they cleanly override Global clips targeting the same parameter.
    for (int32_t pass = 0; pass < (isSongMode ? 1 : 2); ++pass) {
        const bool patternPass = (pass == 1);
        for (int32_t c = 0; c < snap.clipCount; ++c) {
            const AutomationClipDsp& clip = snap.clips[c];
            if (!clip.active || clip.mute || clip.pointCount <= 0) continue;

            const bool isPatternClip = (clip.patternIndex >= 0);
            if (isPatternClip != patternPass) continue;

            float localBeat = 0.0f;
            if (isPatternClip) {
                if (clip.patternIndex != activePatternIndex) continue;
                double wrapLen = std::max(0.25, std::max(static_cast<double>(clip.lengthBeats), patternLengthBeats));
                double wrapped = std::fmod(beat, wrapLen);
                if (wrapped < 0.0) wrapped += wrapLen;
                localBeat = static_cast<float>(wrapped);
            } else {
                double startB = static_cast<double>(clip.startBeat);
                double endB = startB + static_cast<double>(clip.lengthBeats);
                if (beat < startB || beat > endB) continue;
                localBeat = static_cast<float>(beat - startB);
            }

            float normVal = clip.points[0].valueNorm;
            if (clip.pointCount > 1) {
                if (localBeat <= clip.points[0].beatOffset) {
                    normVal = clip.points[0].valueNorm;
                } else if (localBeat >= clip.points[clip.pointCount - 1].beatOffset) {
                    normVal = clip.points[clip.pointCount - 1].valueNorm;
                } else {
                    for (int32_t p = 0; p < clip.pointCount - 1; ++p) {
                        float b0 = clip.points[p].beatOffset;
                        float b1 = clip.points[p + 1].beatOffset;
                        if (localBeat >= b0 && localBeat <= b1) {
                            float denom = std::max(0.0001f, b1 - b0);
                            float frac = clampFloat((localBeat - b0) / denom, 0.0f, 1.0f);
                            normVal = clip.points[p].valueNorm + (clip.points[p + 1].valueNorm - clip.points[p].valueNorm) * frac;
                            break;
                        }
                    }
                }
            }
            float val = clip.minVal + normVal * (clip.maxVal - clip.minVal);

            switch (clip.targetType) {
                case AUTO_GLOBAL_PARAM: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(MAX_PARAMS)) {
                        params_[clip.targetId].store(val, std::memory_order_relaxed);
                        if (clip.targetId == PARAM_TEMPO) {
                            bpm_.store(clampFloat(val, 40.0f, 300.0f), std::memory_order_relaxed);
                        } else if (clip.targetId == PARAM_SWING) {
                            swing_.store(clampFloat(val, 0.0f, 0.75f), std::memory_order_relaxed);
                        }
                    }
                    break;
                }
                case AUTO_PAD_GAIN: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(NUM_PADS)) {
                        const uint8_t p = static_cast<uint8_t>(clip.targetId);
                        padConfigs_[p].gain = clampFloat(val, 0.0f, 2.0f);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == p) {
                                voices_[v].updateLiveModulation(padConfigs_[p]);
                            }
                        }
                    }
                    break;
                }
                case AUTO_PAD_PITCH: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(NUM_PADS)) {
                        const uint8_t p = static_cast<uint8_t>(clip.targetId);
                        padConfigs_[p].pitchSemitones = clampFloat(val, -24.0f, 24.0f);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == p) {
                                voices_[v].updateLiveModulation(padConfigs_[p]);
                            }
                        }
                    }
                    break;
                }
                case AUTO_PAD_PAN: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(NUM_PADS)) {
                        const uint8_t p = static_cast<uint8_t>(clip.targetId);
                        padConfigs_[p].pan = clampFloat(val, -1.0f, 1.0f);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == p) {
                                voices_[v].updateLiveModulation(padConfigs_[p]);
                            }
                        }
                    }
                    break;
                }
                case AUTO_MIXER_CH_VOL: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(TOTAL_MIXER_BUSES)) {
                        mixerChannels_[clip.targetId].volume.store(clampFloat(val, 0.0f, 1.5f), std::memory_order_relaxed);
                    }
                    break;
                }
                case AUTO_MIXER_CH_PAN: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(TOTAL_MIXER_BUSES)) {
                        mixerChannels_[clip.targetId].pan.store(clampFloat(val, -1.0f, 1.0f), std::memory_order_relaxed);
                    }
                    break;
                }
                case AUTO_MIXER_SLOT_PARAM: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(TOTAL_MIXER_BUSES) &&
                        clip.targetSubId >= 0 && clip.targetSubId < static_cast<int16_t>(NUM_MIXER_SLOTS) &&
                        clip.targetParamId >= 0 && clip.targetParamId < static_cast<int16_t>(MAX_MIXER_SLOT_PARAMS)) {
                        mixerChannels_[clip.targetId].slots[clip.targetSubId].params[clip.targetParamId].store(
                            clampFloat(val, 0.0f, 1.0f), std::memory_order_relaxed
                        );
                    }
                    break;
                }
                case AUTO_TIMELINE_TRACK_GAIN: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(MAX_TIMELINE_TRACKS)) {
                        timelineTracks_[clip.targetId].gain.store(clampFloat(val, 0.0f, 1.5f), std::memory_order_relaxed);
                    }
                    break;
                }
                case AUTO_TIMELINE_TRACK_PITCH: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(MAX_TIMELINE_TRACKS)) {
                        timelineTracks_[clip.targetId].pitchSemitones.store(clampFloat(val, -24.0f, 24.0f), std::memory_order_relaxed);
                    }
                    break;
                }
                case AUTO_TIMELINE_TRACK_PAN: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(MAX_TIMELINE_TRACKS)) {
                        timelineTracks_[clip.targetId].pan.store(clampFloat(val, -1.0f, 1.0f), std::memory_order_relaxed);
                    }
                    break;
                }
                case AUTO_SYNFONEX_PARAM: {
                    if (clip.targetId >= 0 && clip.targetId < static_cast<int16_t>(NUM_PADS) &&
                        clip.targetParamId >= 0 && clip.targetParamId < 24) {
                        synfonexBank_.instance(static_cast<uint8_t>(clip.targetId)).setParam(
                            static_cast<uint8_t>(clip.targetParamId),
                            val
                        );
                    }
                    break;
                }
                default:
                    break;
            }
        }
    }
}

void AudioEngine::scheduleTimelineArrangementBeatInterval(
    double beat0, double beat1, double beatsPerFrame,
    const TimelineArrangementSnapshot& arr) noexcept {
    if (beat1 <= beat0 || beatsPerFrame <= 0.0 || arr.clipCount <= 0) return;
    double curSwing = static_cast<double>(clampFloat(swing_.load(std::memory_order_relaxed), 0.0f, 0.75f));

    for (int32_t c = 0; c < arr.clipCount; ++c) {
        const TimelinePatternClipDsp& clip = arr.clips[c];
        if (!clip.active || clip.mute) continue;
        double clipStart = static_cast<double>(clip.startBeat);
        double clipEnd = clipStart + static_cast<double>(clip.lengthBeats);
        if (beat1 <= clipStart || beat0 >= clipEnd) continue;

        const TimelinePatternSlotDsp& slot = arr.slots[clip.patternIdx];
        double patBeats = std::max(0.25, static_cast<double>(slot.lengthSteps) * 0.25);

        for (int32_t n = 0; n < slot.noteCount; ++n) {
            const TimelineSlotNote& note = slot.notes[n];
            int32_t step16 = note.tick / 2;
            double swingBeatOffset = (step16 % 2 == 1) ? (curSwing * 0.25) : 0.0;
            double noteBeatInPat = (static_cast<double>(note.tick) * 0.125)
                + swingBeatOffset
                + (static_cast<double>(note.shift) * 0.25);

            // Wrap note beat inside [0, patBeats) cleanly
            while (noteBeatInPat < 0.0) noteBeatInPat += patBeats;
            while (noteBeatInPat >= patBeats) noteBeatInPat -= patBeats;

            double relStart = std::max(0.0, beat0 - clipStart);
            int32_t kStart = std::max(0, static_cast<int32_t>(std::floor(relStart / patBeats)) - 1);
            int32_t kEnd = static_cast<int32_t>(std::ceil((beat1 - clipStart) / patBeats));

            for (int32_t k = kStart; k <= kEnd; ++k) {
                double fireBeat = clipStart + static_cast<double>(k) * patBeats + noteBeatInPat;
                if (fireBeat >= beat0 && fireBeat < beat1 && fireBeat < clipEnd) {
                    int32_t delayFrames = static_cast<int32_t>(std::llround((fireBeat - beat0) / beatsPerFrame));
                    if (delayFrames < 0) delayFrames = 0;
                    uint8_t p = note.pad % NUM_PADS;
                    int32_t gateHold = (padConfigs_[p].mode == PlayMode::Gate || padConfigs_[p].mode == PlayMode::Loop)
                        ? std::max(64, static_cast<int32_t>(std::llround((static_cast<double>(note.durationTicks) * 0.125) / beatsPerFrame)))
                        : 0;
                    if (delayFrames == 0) {
                        triggerPadImmediate(p, note.velocity, gateHold, note.pitchOffset);
                    } else {
                        const size_t slot = scheduledTriggers_.acquireIndex();
                        if (slot < MAX_SCHEDULED_TRIGGERS) {
                            auto& trig = scheduledTriggers_[slot];
                            trig.used = true;
                            trig.pad = p;
                            trig.velocity = note.velocity;
                            trig.delayFrames = delayFrames;
                            trig.gateHoldFrames = gateHold;
                            trig.pitchOffset = note.pitchOffset;
                        } else {
                            triggerPadImmediate(p, note.velocity, gateHold, note.pitchOffset);
                        }
                    }
                }
            }
        }
    }
}

double AudioEngine::computeArrangementEndBeat(const TimelineArrangementSnapshot& arr, float projectBpm) const noexcept {
    double maxBeat = 0.0;
    for (size_t t = 0; t < MAX_TIMELINE_TRACKS; ++t) {
        if (timelineTracks_[t].cachedFrames.load(std::memory_order_relaxed) > 1 &&
            timelineTracks_[t].mute.load(std::memory_order_relaxed) == 0) {
            double sb = static_cast<double>(timelineTracks_[t].startBeat.load(std::memory_order_relaxed));
            double eb = timelineTracks_[t].computeEffectiveBeats(projectBpm);
            if (sb + eb > maxBeat) maxBeat = sb + eb;
        }
    }
    for (int32_t c = 0; c < arr.clipCount; ++c) {
        const TimelinePatternClipDsp& clip = arr.clips[c];
        if (clip.active && !clip.mute) {
            double ce = static_cast<double>(clip.startBeat) + static_cast<double>(clip.lengthBeats);
            if (ce > maxBeat) maxBeat = ce;
        }
    }
    const AutomationSnapshot& autoSnap = automationBuffers_[activeAutomationBuf_.load(std::memory_order_acquire)];
    for (int32_t a = 0; a < autoSnap.clipCount; ++a) {
        const AutomationClipDsp& ac = autoSnap.clips[a];
        if (ac.active && !ac.mute) {
            double ae = static_cast<double>(ac.startBeat) + static_cast<double>(ac.lengthBeats);
            if (ae > maxBeat) maxBeat = ae;
        }
    }
    return maxBeat;
}

bool AudioEngine::loadAndPlayPreview(SampleData* sample, bool loop) noexcept {
    if (!sample || sample->frames <= 0 || !sample->left) return false;
    previewLoop_.store(loop, std::memory_order_relaxed);
    previewPositionNorm_.store(0.0f, std::memory_order_relaxed);
    previewPlaying_.store(true, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::SWAP_PREVIEW_SAMPLE;
    cmd.samplePtr = sample;
    cmd.value = loop ? 1.0f : 0.0f;
    return commandQueue_.push(cmd);
}

bool AudioEngine::stopPreview() noexcept {
    previewPlaying_.store(false, std::memory_order_relaxed);
    previewPositionNorm_.store(0.0f, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::PREVIEW_CONTROL;
    cmd.paramId = 0; // stop
    return commandQueue_.push(cmd);
}

bool AudioEngine::seekPreview(float normPos) noexcept {
    float clamped = clampFloat(normPos, 0.0f, 0.999f);
    previewPositionNorm_.store(clamped, std::memory_order_relaxed);
    EngineCommand cmd;
    cmd.type = CommandType::PREVIEW_CONTROL;
    cmd.paramId = 1; // seek
    cmd.value = clamped;
    return commandQueue_.push(cmd);
}

void AudioEngine::setLiveOversampling(int32_t factor) noexcept {
    int32_t clamped = (factor >= 2) ? 2 : 1;
    liveOversampling_.store(clamped, std::memory_order_relaxed);
}

bool AudioEngine::renderOfflineToFile(
    const char* filePath, int32_t mode, int32_t format,
    int32_t repeatCount, float tailSeconds,
    bool normalize, bool includeMasterFx) noexcept {
    int32_t defaultSr = (sampleRate_ > 0) ? sampleRate_ : 48000;
    return renderOfflineToFileEx(
        filePath, mode, format, defaultSr,
        RESAMPLE_HERMITE6, 1, 0, tailSeconds,
        false, normalize, includeMasterFx, repeatCount
    );
}

bool AudioEngine::writeInterleavedPcmToFile(
    const char* filePath,
    std::vector<float>& rendered,
    int32_t outputFrames,
    int32_t outSr,
    int32_t format,
    bool ditherEnabled,
    bool normalize) noexcept {
    if (!filePath || outputFrames <= 0 || rendered.size() < static_cast<size_t>(outputFrames) * 2) {
        return false;
    }

    const bool isWav32Float = (format == 4);
    const bool isMp3Format = (format == 2 || format == 3 || format == 5);
    // Reserve -1.0 dBFS headroom for MP3 to prevent inter-sample decoder clipping
    const float normCeiling = isMp3Format ? 0.891f : 0.955f;
    if (normalize) {
        float peak = 0.0f;
        for (int32_t i = 0; i < outputFrames * 2; ++i) {
            float a = std::abs(rendered[i]);
            if (a > peak) peak = a;
        }
        if (peak > 1e-5f) {
            float scale = normCeiling / peak;
            for (int32_t i = 0; i < outputFrames * 2; ++i) {
                float s = rendered[i] * scale;
                rendered[i] = isWav32Float ? s : clampFloat(s, -1.0f, 1.0f);
            }
        }
    } else if (!isWav32Float) {
        // Gentle transparent ceiling for MP3 when unnormalized
        for (int32_t i = 0; i < outputFrames * 2; ++i) {
            float s = rendered[i];
            if (isMp3Format && std::abs(s) > normCeiling) {
                float sign = s >= 0.0f ? 1.0f : -1.0f;
                float excess = std::abs(s) - normCeiling;
                s = sign * (normCeiling + (0.99f - normCeiling) * std::tanh(excess / (0.99f - normCeiling)));
            }
            rendered[i] = clampFloat(s, -1.0f, 1.0f);
        }
    }
    renderProgress_.store(0.85f, std::memory_order_relaxed);

    bool ok = false;
    if (isMp3Format) {
        // MP3 (320, 192, 128 kbps). MPEG-1 Layer III supports max 48kHz, so apply 31-tap Blackman-sinc half-band FIR for 88.2->44.1 / 96->48.
        int32_t kbps = (format == 2) ? 320 : ((format == 3) ? 192 : 128);
        const float* mp3Input = rendered.data();
        int32_t mp3Frames = outputFrames;
        int32_t mp3Sr = outSr;
        std::vector<float> downsampled2x;
        if (outSr == 88200 || outSr == 96000) {
            constexpr int32_t kTaps = 31;
            constexpr int32_t kHalf = kTaps / 2;
            float fir[kTaps]{};
            float firSum = 0.0f;
            for (int32_t t = 0; t < kTaps; ++t) {
                float m = static_cast<float>(t - kHalf);
                float sinc = (std::abs(m) < 1e-6f) ? 0.45f : (std::sin(kPi * 0.45f * m) / (kPi * m));
                float w = 0.42f - 0.50f * std::cos(2.0f * kPi * static_cast<float>(t) / static_cast<float>(kTaps - 1))
                        + 0.08f * std::cos(4.0f * kPi * static_cast<float>(t) / static_cast<float>(kTaps - 1));
                fir[t] = sinc * w;
                firSum += fir[t];
            }
            if (firSum > 1e-6f) {
                for (int32_t t = 0; t < kTaps; ++t) fir[t] /= firSum;
            }
            int32_t decFrames = outputFrames / 2;
            downsampled2x.resize(static_cast<size_t>(decFrames) * 2, 0.0f);
            for (int32_t f = 0; f < decFrames; ++f) {
                int32_t center = f * 2;
                float accL = 0.0f, accR = 0.0f;
                for (int32_t t = 0; t < kTaps; ++t) {
                    int32_t src = center + t - kHalf;
                    if (src < 0) src = 0;
                    else if (src >= outputFrames) src = outputFrames - 1;
                    accL += rendered[static_cast<size_t>(src) * 2] * fir[t];
                    accR += rendered[static_cast<size_t>(src) * 2 + 1] * fir[t];
                }
                downsampled2x[static_cast<size_t>(f) * 2]     = clampFloat(accL, -1.0f, 1.0f);
                downsampled2x[static_cast<size_t>(f) * 2 + 1] = clampFloat(accR, -1.0f, 1.0f);
            }
            mp3Input = downsampled2x.data();
            mp3Frames = decFrames;
            mp3Sr = outSr / 2;
        }
        ok = padforge_mp3::writeMp3File(filePath, mp3Input, mp3Frames, mp3Sr, kbps, &renderProgress_);
    } else {
        // WAV 16-bit PCM (0), 24-bit PCM (1), or 32-bit IEEE Float (4)
        FILE* fp = std::fopen(filePath, "wb");
        if (fp) {
            int32_t channels = 2;
            int16_t bitsPerSample = isWav32Float ? 32 : ((format == 1) ? 24 : 16);
            int32_t bytesPerSample = bitsPerSample / 8;
            uint32_t dataSize = static_cast<uint32_t>(outputFrames) * static_cast<uint32_t>(channels) * static_cast<uint32_t>(bytesPerSample);
            uint32_t fileSize = 44u + dataSize;
            uint32_t chunkSize = fileSize - 8u;
            int32_t subchunk1Size = 16;
            int16_t audioFormat = isWav32Float ? 3 : 1; // 3 = IEEE_FLOAT, 1 = PCM
            int16_t numChannels = 2;
            int32_t srField = outSr;
            int32_t byteRate = outSr * channels * bytesPerSample;
            int16_t blockAlign = static_cast<int16_t>(channels * bytesPerSample);

            std::fwrite("RIFF", 1, 4, fp);
            std::fwrite(&chunkSize, 4, 1, fp);
            std::fwrite("WAVE", 1, 4, fp);
            std::fwrite("fmt ", 1, 4, fp);
            std::fwrite(&subchunk1Size, 4, 1, fp);
            std::fwrite(&audioFormat, 2, 1, fp);
            std::fwrite(&numChannels, 2, 1, fp);
            std::fwrite(&srField, 4, 1, fp);
            std::fwrite(&byteRate, 4, 1, fp);
            std::fwrite(&blockAlign, 2, 1, fp);
            std::fwrite(&bitsPerSample, 2, 1, fp);
            std::fwrite("data", 1, 4, fp);
            std::fwrite(&dataSize, 4, 1, fp);

            uint32_t rng = 0x12345678u;
            auto nextTriangularDither = [&rng]() noexcept -> float {
                rng = rng * 1664525u + 1013904223u;
                float u1 = static_cast<float>(rng >> 8) * (1.0f / 16777216.0f);
                rng = rng * 1664525u + 1013904223u;
                float u2 = static_cast<float>(rng >> 8) * (1.0f / 16777216.0f);
                return u1 - u2;
            };

            if (isWav32Float) {
                for (int32_t f = 0; f < outputFrames; f += 1024) {
                    int32_t chunk = std::min(1024, outputFrames - f);
                    std::fwrite(&rendered[static_cast<size_t>(f) * 2], sizeof(float), static_cast<size_t>(chunk) * 2, fp);
                }
            } else if (bitsPerSample == 24) {
                std::vector<uint8_t> buf24(1024 * 6);
                const float ditherLsb = ditherEnabled ? (1.0f / 8388607.0f) : 0.0f;
                for (int32_t f = 0; f < outputFrames; f += 1024) {
                    int32_t chunk = std::min(1024, outputFrames - f);
                    for (int32_t i = 0; i < chunk; ++i) {
                        for (int ch = 0; ch < 2; ++ch) {
                            float sampleF = rendered[(f + i) * 2 + ch];
                            if (ditherEnabled) sampleF += nextTriangularDither() * ditherLsb;
                            int32_t s = static_cast<int32_t>(std::llround(clampFloat(sampleF, -1.0f, 1.0f) * 8388607.0f));
                            size_t base = static_cast<size_t>(i * 6 + ch * 3);
                            buf24[base]     = static_cast<uint8_t>(s & 0xFF);
                            buf24[base + 1] = static_cast<uint8_t>((s >> 8) & 0xFF);
                            buf24[base + 2] = static_cast<uint8_t>((s >> 16) & 0xFF);
                        }
                    }
                    std::fwrite(buf24.data(), 1, static_cast<size_t>(chunk) * 6, fp);
                }
            } else {
                int16_t buf16[1024 * 2];
                const float ditherLsb = ditherEnabled ? (1.0f / 32767.0f) : 0.0f;
                for (int32_t f = 0; f < outputFrames; f += 1024) {
                    int32_t chunk = std::min(1024, outputFrames - f);
                    for (int32_t i = 0; i < chunk * 2; ++i) {
                        float sampleF = rendered[f * 2 + i];
                        if (ditherEnabled) sampleF += nextTriangularDither() * ditherLsb;
                        buf16[i] = static_cast<int16_t>(std::llround(clampFloat(sampleF, -1.0f, 1.0f) * 32767.0f));
                    }
                    std::fwrite(buf16, sizeof(int16_t), static_cast<size_t>(chunk) * 2, fp);
                }
            }
            std::fclose(fp);
            ok = true;
            renderProgress_.store(1.0f, std::memory_order_relaxed);
        }
    }
    return ok;
}

bool AudioEngine::renderOfflineToFileEx(
    const char* filePath,
    int32_t mode,
    int32_t format,
    int32_t targetSampleRate,
    int32_t interpolationMode,
    int32_t oversampleFactor,
    int32_t tailMode,
    float tailSeconds,
    bool ditherEnabled,
    bool normalize,
    bool includeMasterFx,
    int32_t repeatCount) noexcept {
    if (!filePath) return false;

    const int32_t outSr = (targetSampleRate == 44100 || targetSampleRate == 48000 ||
                           targetSampleRate == 88200 || targetSampleRate == 96000)
        ? targetSampleRate
        : 48000;
    const int32_t interpQ = std::max(0, std::min(3, interpolationMode));
    const int32_t osFactor = (oversampleFactor >= 4) ? 4 : ((oversampleFactor == 2) ? 2 : 1);
    const int32_t safeTailMode = (tailMode == 1 || tailMode == 2) ? tailMode : 0;

    renderCancelRequested_.store(false, std::memory_order_relaxed);
    renderProgress_.store(0.01f, std::memory_order_relaxed);

    // Pause live Oboe output callback while we snapshot & reuse the DSP buffers cleanly
    isOfflineRendering_.store(true, std::memory_order_release);
    std::this_thread::sleep_for(std::chrono::milliseconds(10));

    // Save mutable playback, sample rate & FX state
    const int32_t savedSampleRate = sampleRate_;
    const float savedDecim1L = decimLp1L_, savedDecim1R = decimLp1R_;
    const float savedDecim2L = decimLp2L_, savedDecim2R = decimLp2R_;
    bool savedIsPlaying = isPlaying_.load(std::memory_order_relaxed);
    bool savedWasPlaying = wasPlaying_;
    bool savedSongMode = timelineSongMode_.load(std::memory_order_relaxed);
    bool savedLoopEn = timelineLoopEnabled_.load(std::memory_order_relaxed);
    float savedLoopEnd = timelineLoopEndBeat_.load(std::memory_order_relaxed);
    double savedBeatPos = timelineBeatPos_;
    float savedPlayheadBeat = timelinePlayheadBeat_.load(std::memory_order_relaxed);
    int32_t savedTick = currentTick_;
    double savedStepFrameCounter = stepFrameCounter_;
    int32_t savedPlayheadStep = currentPlayheadStep_.load(std::memory_order_relaxed);
    float savedPlayheadFloat = currentPlayheadFloat_.load(std::memory_order_relaxed);
    bool savedMetronome = metronomeEnabled_.load(std::memory_order_relaxed);
    float savedFilterBypass = params_[PARAM_FILTER_BYPASS].load(std::memory_order_relaxed);
    float savedCrushBypass = params_[PARAM_CRUSH_BYPASS].load(std::memory_order_relaxed);
    float savedDelayBypass = params_[PARAM_DELAY_BYPASS].load(std::memory_order_relaxed);
    float savedReverbBypass = params_[PARAM_REVERB_BYPASS].load(std::memory_order_relaxed);
    float savedCompBypass = params_[PARAM_COMP_BYPASS].load(std::memory_order_relaxed);
    bool savedPreviewPlaying = previewVoice_.active;
    previewVoice_.active = false;

    std::vector<Voice> savedVoices(VOICE_POOL_SIZE);
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        savedVoices[v] = voices_[v];
        voices_[v].init();
    }
    int32_t savedGateFrames[VOICE_POOL_SIZE];
    std::memcpy(savedGateFrames, activeGateFrames_, sizeof(savedGateFrames));
    std::memset(activeGateFrames_, 0, sizeof(activeGateFrames_));
    clearScheduledTriggers();

    // Save Mixer channel/master slot bypasses if VST FX should be excluded
    uint8_t savedBusSlotBypass[TOTAL_MIXER_BUSES][NUM_MIXER_SLOTS]{};
    for (size_t ch = 0; ch < TOTAL_MIXER_BUSES; ++ch) {
        for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
            savedBusSlotBypass[ch][sl] = mixerChannels_[ch].slots[sl].bypassed.load(std::memory_order_relaxed);
            if (!includeMasterFx) {
                mixerChannels_[ch].slots[sl].bypassed.store(1, std::memory_order_relaxed);
            }
        }
    }
    if (!includeMasterFx) {
        params_[PARAM_FILTER_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_CRUSH_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_DELAY_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_REVERB_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_COMP_BYPASS].store(1.0f, std::memory_order_relaxed);
    }

    auto restoreState = [&]() {
        sampleRate_ = savedSampleRate;
        reverbFx_.init(static_cast<float>(savedSampleRate > 0 ? savedSampleRate : 48000));
        delayFx_.init();
        for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
            if (reverbPoolUsed_[i]) {
                reverbPool_[i].init(static_cast<float>(savedSampleRate > 0 ? savedSampleRate : 48000));
            }
        }
        decimLp1L_ = savedDecim1L; decimLp1R_ = savedDecim1R;
        decimLp2L_ = savedDecim2L; decimLp2R_ = savedDecim2R;

        params_[PARAM_FILTER_BYPASS].store(savedFilterBypass, std::memory_order_relaxed);
        params_[PARAM_CRUSH_BYPASS].store(savedCrushBypass, std::memory_order_relaxed);
        params_[PARAM_DELAY_BYPASS].store(savedDelayBypass, std::memory_order_relaxed);
        params_[PARAM_REVERB_BYPASS].store(savedReverbBypass, std::memory_order_relaxed);
        params_[PARAM_COMP_BYPASS].store(savedCompBypass, std::memory_order_relaxed);
        for (size_t ch = 0; ch < TOTAL_MIXER_BUSES; ++ch) {
            for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
                mixerChannels_[ch].slots[sl].bypassed.store(savedBusSlotBypass[ch][sl], std::memory_order_relaxed);
            }
        }
        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
            voices_[v] = savedVoices[v];
        }
        std::memcpy(activeGateFrames_, savedGateFrames, sizeof(savedGateFrames));
        clearScheduledTriggers();
        previewVoice_.active = savedPreviewPlaying;
        metronomeEnabled_.store(savedMetronome, std::memory_order_relaxed);
        timelineSongMode_.store(savedSongMode, std::memory_order_relaxed);
        timelineLoopEnabled_.store(savedLoopEn, std::memory_order_relaxed);
        timelineLoopEndBeat_.store(savedLoopEnd, std::memory_order_relaxed);
        timelineBeatPos_ = savedBeatPos;
        timelinePlayheadBeat_.store(savedPlayheadBeat, std::memory_order_relaxed);
        currentTick_ = savedTick;
        stepFrameCounter_ = savedStepFrameCounter;
        currentPlayheadStep_.store(savedPlayheadStep, std::memory_order_relaxed);
        currentPlayheadFloat_.store(savedPlayheadFloat, std::memory_order_relaxed);
        wasPlaying_ = savedWasPlaying;
        isPlaying_.store(savedIsPlaying, std::memory_order_release);
        isOfflineRendering_.store(false, std::memory_order_release);
    };

    const float bpm = clampFloat(bpm_.load(std::memory_order_relaxed), 40.0f, 300.0f);
    const int32_t reps = std::max(1, std::min(16, repeatCount));
    const float safeTailSec = (safeTailMode == 1) ? 0.0f : clampFloat(tailSeconds, 0.0f, 8.0f);
    const int32_t tailFrames = static_cast<int32_t>(std::llround(safeTailSec * static_cast<float>(outSr)));

    int32_t patLenSteps = patternLength_.load(std::memory_order_relaxed);
    if (patLenSteps <= 0 || patLenSteps > static_cast<int32_t>(MAX_STEPS)) patLenSteps = 16;

    double singlePassBeats = 0.0;
    double contentBeats = 0.0;
    if (mode == 0) {
        const TimelineArrangementSnapshot& arr = arrangementBuffers_[activeArrangementBuf_.load(std::memory_order_acquire)];
        singlePassBeats = computeArrangementEndBeat(arr, bpm);
        if (singlePassBeats < 0.25) {
            singlePassBeats = static_cast<double>(patLenSteps) * 0.25;
        }
        contentBeats = singlePassBeats * static_cast<double>(reps);
    } else {
        singlePassBeats = static_cast<double>(patLenSteps) * 0.25;
        contentBeats = singlePassBeats * static_cast<double>(reps);
    }

    int32_t contentFrames = static_cast<int32_t>(std::llround((contentBeats * 60.0 / static_cast<double>(bpm)) * static_cast<double>(outSr)));
    contentFrames = std::max(outSr / 10, std::min(outSr * 600, contentFrames));
    int32_t renderTotalFrames = contentFrames + tailFrames;

    if (interpQ >= RESAMPLE_SINC64) {
        (void)SincKernelBank::instance();
    }

    std::vector<float> rendered(static_cast<size_t>(renderTotalFrames) * 2, 0.0f);

    sampleRate_ = outSr;
    reverbFx_.init(static_cast<float>(outSr * osFactor));
    delayFx_.init();
    filterFx_.reset();
    crushFx_.reset();
    compFx_.reset();
    for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
        if (reverbPoolUsed_[i]) {
            reverbPool_[i].init(static_cast<float>(outSr * osFactor));
        }
    }
    for (size_t i = 0; i < MAX_CHAN_DELAY_POOL; ++i) {
        if (delayPoolUsed_[i]) delayPool_[i].init();
    }
    decimLp1L_ = decimLp1R_ = decimLp2L_ = decimLp2R_ = 0.0f;
    std::memset(decimFirL_, 0, sizeof(decimFirL_));
    std::memset(decimFirR_, 0, sizeof(decimFirR_));
    decimFirIdx_ = 0;
    clearRecSuppression();
    std::memset(suppressMelodicUntilFrame_, 0, sizeof(suppressMelodicUntilFrame_));

    metronomeEnabled_.store(false, std::memory_order_relaxed);
    if (mode == 0 && reps > 1) {
        timelineLoopEnabled_.store(true, std::memory_order_relaxed);
        timelineLoopEndBeat_.store(static_cast<float>(singlePassBeats), std::memory_order_relaxed);
    } else {
        timelineLoopEnabled_.store(false, std::memory_order_relaxed);
    }
    timelineSongMode_.store(mode == 0, std::memory_order_relaxed);
    wasPlaying_ = false;
    timelineBeatPos_ = 0.0;
    timelinePlayheadBeat_.store(0.0f, std::memory_order_relaxed);
    isPlaying_.store(true, std::memory_order_relaxed);

    const int32_t maxOutSlice = std::max(1, MAX_AUDIO_CHUNK_FRAMES / osFactor);
    int32_t renderedSoFar = 0;
    bool switchedToTail = false;
    while (renderedSoFar < renderTotalFrames) {
        if (renderCancelRequested_.load(std::memory_order_relaxed)) {
            restoreState();
            return false;
        }
        if (!switchedToTail && renderedSoFar >= contentFrames) {
            switchedToTail = true;
            isPlaying_.store(false, std::memory_order_relaxed);
            wasPlaying_ = false;
            clearScheduledTriggers();
        }
        int32_t stepTarget = (!switchedToTail)
            ? std::min(maxOutSlice, contentFrames - renderedSoFar)
            : std::min(maxOutSlice, renderTotalFrames - renderedSoFar);
        renderOutputChunk(
            rendered.data() + (static_cast<size_t>(renderedSoFar) * 2),
            stepTarget,
            osFactor,
            interpQ
        );
        renderedSoFar += stepTarget;
        renderProgress_.store(
            0.80f * (static_cast<float>(renderedSoFar) / static_cast<float>(std::max(1, renderTotalFrames))),
            std::memory_order_relaxed
        );
    }

    restoreState();

    int32_t outputFrames = renderTotalFrames;
    if (safeTailMode == 2 && contentFrames > 0) {
        for (int32_t i = 0; i < tailFrames; ++i) {
            int32_t dest = i % contentFrames;
            rendered[dest * 2]     += rendered[(contentFrames + i) * 2];
            rendered[dest * 2 + 1] += rendered[(contentFrames + i) * 2 + 1];
        }
        outputFrames = contentFrames;
        rendered.resize(static_cast<size_t>(outputFrames) * 2);
    } else if (safeTailMode == 1) {
        outputFrames = contentFrames;
        rendered.resize(static_cast<size_t>(outputFrames) * 2);
    }

    return writeInterleavedPcmToFile(filePath, rendered, outputFrames, outSr, format, ditherEnabled, normalize);
}

bool AudioEngine::renderPatternOfflinePcm(
    int32_t slotIdx,
    bool includeInsertsAndSends,
    bool includeMasterFx,
    int32_t targetSampleRate,
    int32_t interpolationMode,
    int32_t oversampleFactor,
    float tailSeconds,
    bool normalize,
    std::vector<float>& outInterleaved,
    int32_t& outSampleRate) noexcept {
    const int32_t outSr = (targetSampleRate == 44100 || targetSampleRate == 48000 ||
                           targetSampleRate == 88200 || targetSampleRate == 96000)
        ? targetSampleRate
        : (sampleRate_ > 0 ? sampleRate_ : 48000);
    outSampleRate = outSr;
    const int32_t interpQ = std::max(0, std::min(3, interpolationMode));
    const int32_t osFactor = (oversampleFactor >= 4) ? 4 : ((oversampleFactor == 2) ? 2 : 1);

    renderCancelRequested_.store(false, std::memory_order_relaxed);
    renderProgress_.store(0.01f, std::memory_order_relaxed);

    isOfflineRendering_.store(true, std::memory_order_release);
    std::this_thread::sleep_for(std::chrono::milliseconds(10));

    // Snapshot runtime engine & active pattern state
    const int32_t savedSampleRate = sampleRate_;
    const float savedDecim1L = decimLp1L_, savedDecim1R = decimLp1R_;
    const float savedDecim2L = decimLp2L_, savedDecim2R = decimLp2R_;
    bool savedIsPlaying = isPlaying_.load(std::memory_order_relaxed);
    bool savedWasPlaying = wasPlaying_;
    bool savedSongMode = timelineSongMode_.load(std::memory_order_relaxed);
    bool savedLoopEn = timelineLoopEnabled_.load(std::memory_order_relaxed);
    float savedLoopEnd = timelineLoopEndBeat_.load(std::memory_order_relaxed);
    double savedBeatPos = timelineBeatPos_;
    float savedPlayheadBeat = timelinePlayheadBeat_.load(std::memory_order_relaxed);
    int32_t savedTick = currentTick_;
    double savedStepFrameCounter = stepFrameCounter_;
    int32_t savedPlayheadStep = currentPlayheadStep_.load(std::memory_order_relaxed);
    float savedPlayheadFloat = currentPlayheadFloat_.load(std::memory_order_relaxed);
    bool savedMetronome = metronomeEnabled_.load(std::memory_order_relaxed);
    int32_t savedPatLen = patternLength_.load(std::memory_order_relaxed);
    bool savedPreviewPlaying = previewVoice_.active;
    previewVoice_.active = false;

    std::vector<Voice> savedVoices(VOICE_POOL_SIZE);
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        savedVoices[v] = voices_[v];
        voices_[v].init();
    }
    int32_t savedGateFrames[VOICE_POOL_SIZE];
    std::memcpy(savedGateFrames, activeGateFrames_, sizeof(savedGateFrames));
    std::memset(activeGateFrames_, 0, sizeof(activeGateFrames_));
    clearScheduledTriggers();

    // Save pattern_[][] and melodicNotes_[] if rendering a specific slotIdx
    const bool overrideFromSlot = (slotIdx >= 0 && slotIdx < static_cast<int32_t>(MAX_TIMELINE_PATTERN_SLOTS));
    struct SavedStep { uint8_t a; float v; float s; uint16_t d; float p; };
    struct SavedMel { uint8_t a; uint8_t pad; uint16_t tick; float v; float s; uint16_t d; float p; };
    std::vector<SavedStep> savedPattern;
    std::vector<SavedMel> savedMelodic;
    if (overrideFromSlot) {
        savedPattern.resize(NUM_PADS * MAX_TICKS);
        for (size_t p = 0; p < NUM_PADS; ++p) {
            for (size_t t = 0; t < MAX_TICKS; ++t) {
                SavedStep& st = savedPattern[p * MAX_TICKS + t];
                st.a = pattern_[p][t].active.load(std::memory_order_relaxed);
                st.v = pattern_[p][t].velocity.load(std::memory_order_relaxed);
                st.s = pattern_[p][t].shift.load(std::memory_order_relaxed);
                st.d = pattern_[p][t].durationTicks.load(std::memory_order_relaxed);
                st.p = pattern_[p][t].pitchOffset.load(std::memory_order_relaxed);
            }
        }
        savedMelodic.resize(MAX_MELODIC_NOTES);
        for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
            savedMelodic[m].a = melodicNotes_[m].active.load(std::memory_order_relaxed);
            savedMelodic[m].pad = melodicNotes_[m].pad.load(std::memory_order_relaxed);
            savedMelodic[m].tick = melodicNotes_[m].tick.load(std::memory_order_relaxed);
            savedMelodic[m].v = melodicNotes_[m].velocity.load(std::memory_order_relaxed);
            savedMelodic[m].s = melodicNotes_[m].shift.load(std::memory_order_relaxed);
            savedMelodic[m].d = melodicNotes_[m].durationTicks.load(std::memory_order_relaxed);
            savedMelodic[m].p = melodicNotes_[m].pitchOffset.load(std::memory_order_relaxed);
        }

        const TimelinePatternSlotDsp& slot = arrangementBuffers_[activeArrangementBuf_.load(std::memory_order_acquire)].slots[slotIdx];
        int32_t targetLen = (slot.lengthSteps >= 1 && slot.lengthSteps <= static_cast<int32_t>(MAX_STEPS)) ? slot.lengthSteps : 16;
        patternLength_.store(targetLen, std::memory_order_relaxed);
        for (size_t p = 0; p < NUM_PADS; ++p) {
            for (size_t t = 0; t < MAX_TICKS; ++t) {
                pattern_[p][t].active.store(0, std::memory_order_relaxed);
            }
        }
        for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
            melodicNotes_[m].active.store(0, std::memory_order_relaxed);
        }
        size_t melIdx = 0;
        for (int32_t n = 0; n < slot.noteCount; ++n) {
            const TimelineSlotNote& note = slot.notes[n];
            if (note.pad < NUM_PADS && note.tick < MAX_TICKS) {
                if (pattern_[note.pad][note.tick].active.load(std::memory_order_relaxed) == 0 && std::abs(note.pitchOffset) < 0.01f) {
                    pattern_[note.pad][note.tick].active.store(1, std::memory_order_relaxed);
                    pattern_[note.pad][note.tick].velocity.store(note.velocity, std::memory_order_relaxed);
                    pattern_[note.pad][note.tick].shift.store(note.shift, std::memory_order_relaxed);
                    pattern_[note.pad][note.tick].durationTicks.store(note.durationTicks, std::memory_order_relaxed);
                    pattern_[note.pad][note.tick].pitchOffset.store(0.0f, std::memory_order_relaxed);
                } else if (melIdx < MAX_MELODIC_NOTES) {
                    melodicNotes_[melIdx].pad.store(note.pad, std::memory_order_relaxed);
                    melodicNotes_[melIdx].tick.store(note.tick, std::memory_order_relaxed);
                    melodicNotes_[melIdx].velocity.store(note.velocity, std::memory_order_relaxed);
                    melodicNotes_[melIdx].shift.store(note.shift, std::memory_order_relaxed);
                    melodicNotes_[melIdx].durationTicks.store(note.durationTicks, std::memory_order_relaxed);
                    melodicNotes_[melIdx].pitchOffset.store(note.pitchOffset, std::memory_order_relaxed);
                    melodicNotes_[melIdx].active.store(1, std::memory_order_relaxed);
                    melIdx++;
                }
            }
        }
    }

    // Mute timeline audio tracks so single-pattern render never includes playlist audio tracks
    uint8_t savedTimelineTrackMutes[MAX_TIMELINE_TRACKS]{};
    for (size_t tr = 0; tr < MAX_TIMELINE_TRACKS; ++tr) {
        savedTimelineTrackMutes[tr] = timelineTracks_[tr].mute.load(std::memory_order_relaxed);
        timelineTracks_[tr].mute.store(1, std::memory_order_relaxed);
    }

    // Save Pad EQs & Mixer Channel Inserts (0..9) + Master Bus (10) & global Master FX
    uint8_t savedPadEqEnabled[NUM_PADS]{};
    for (size_t p = 0; p < NUM_PADS; ++p) {
        savedPadEqEnabled[p] = padEqParams_[p].enabled.load(std::memory_order_relaxed);
        if (!includeInsertsAndSends) {
            padEqParams_[p].enabled.store(0, std::memory_order_relaxed);
        }
    }

    uint8_t savedBusSlotBypass[TOTAL_MIXER_BUSES][NUM_MIXER_SLOTS]{};
    for (size_t ch = 0; ch < TOTAL_MIXER_BUSES; ++ch) {
        const bool bypassBus = (ch < NUM_MIXER_CHANNELS) ? !includeInsertsAndSends : !includeMasterFx;
        for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
            savedBusSlotBypass[ch][sl] = mixerChannels_[ch].slots[sl].bypassed.load(std::memory_order_relaxed);
            if (bypassBus) {
                mixerChannels_[ch].slots[sl].bypassed.store(1, std::memory_order_relaxed);
            }
        }
    }

    float savedFilterBypass = params_[PARAM_FILTER_BYPASS].load(std::memory_order_relaxed);
    float savedCrushBypass  = params_[PARAM_CRUSH_BYPASS].load(std::memory_order_relaxed);
    float savedDelayBypass  = params_[PARAM_DELAY_BYPASS].load(std::memory_order_relaxed);
    float savedReverbBypass = params_[PARAM_REVERB_BYPASS].load(std::memory_order_relaxed);
    float savedCompBypass   = params_[PARAM_COMP_BYPASS].load(std::memory_order_relaxed);
    float savedDrive        = params_[PARAM_DRIVE].load(std::memory_order_relaxed);
    if (!includeMasterFx) {
        params_[PARAM_FILTER_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_CRUSH_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_DELAY_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_REVERB_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_COMP_BYPASS].store(1.0f, std::memory_order_relaxed);
        params_[PARAM_DRIVE].store(1.0f, std::memory_order_relaxed);
    }

    auto restoreState = [&]() {
        sampleRate_ = savedSampleRate;
        reverbFx_.init(static_cast<float>(savedSampleRate > 0 ? savedSampleRate : 48000));
        delayFx_.init();
        for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
            if (reverbPoolUsed_[i]) {
                reverbPool_[i].init(static_cast<float>(savedSampleRate > 0 ? savedSampleRate : 48000));
            }
        }
        decimLp1L_ = savedDecim1L; decimLp1R_ = savedDecim1R;
        decimLp2L_ = savedDecim2L; decimLp2R_ = savedDecim2R;

        params_[PARAM_FILTER_BYPASS].store(savedFilterBypass, std::memory_order_relaxed);
        params_[PARAM_CRUSH_BYPASS].store(savedCrushBypass, std::memory_order_relaxed);
        params_[PARAM_DELAY_BYPASS].store(savedDelayBypass, std::memory_order_relaxed);
        params_[PARAM_REVERB_BYPASS].store(savedReverbBypass, std::memory_order_relaxed);
        params_[PARAM_COMP_BYPASS].store(savedCompBypass, std::memory_order_relaxed);
        params_[PARAM_DRIVE].store(savedDrive, std::memory_order_relaxed);

        for (size_t p = 0; p < NUM_PADS; ++p) {
            padEqParams_[p].enabled.store(savedPadEqEnabled[p], std::memory_order_relaxed);
        }
        for (size_t ch = 0; ch < TOTAL_MIXER_BUSES; ++ch) {
            for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
                mixerChannels_[ch].slots[sl].bypassed.store(savedBusSlotBypass[ch][sl], std::memory_order_relaxed);
            }
        }
        for (size_t tr = 0; tr < MAX_TIMELINE_TRACKS; ++tr) {
            timelineTracks_[tr].mute.store(savedTimelineTrackMutes[tr], std::memory_order_relaxed);
        }
        if (overrideFromSlot) {
            patternLength_.store(savedPatLen, std::memory_order_relaxed);
            for (size_t p = 0; p < NUM_PADS; ++p) {
                for (size_t t = 0; t < MAX_TICKS; ++t) {
                    const SavedStep& st = savedPattern[p * MAX_TICKS + t];
                    pattern_[p][t].active.store(st.a, std::memory_order_relaxed);
                    pattern_[p][t].velocity.store(st.v, std::memory_order_relaxed);
                    pattern_[p][t].shift.store(st.s, std::memory_order_relaxed);
                    pattern_[p][t].durationTicks.store(st.d, std::memory_order_relaxed);
                    pattern_[p][t].pitchOffset.store(st.p, std::memory_order_relaxed);
                }
            }
            for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
                melodicNotes_[m].active.store(savedMelodic[m].a, std::memory_order_relaxed);
                melodicNotes_[m].pad.store(savedMelodic[m].pad, std::memory_order_relaxed);
                melodicNotes_[m].tick.store(savedMelodic[m].tick, std::memory_order_relaxed);
                melodicNotes_[m].velocity.store(savedMelodic[m].v, std::memory_order_relaxed);
                melodicNotes_[m].shift.store(savedMelodic[m].s, std::memory_order_relaxed);
                melodicNotes_[m].durationTicks.store(savedMelodic[m].d, std::memory_order_relaxed);
                melodicNotes_[m].pitchOffset.store(savedMelodic[m].p, std::memory_order_relaxed);
            }
        }

        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
            voices_[v] = savedVoices[v];
        }
        std::memcpy(activeGateFrames_, savedGateFrames, sizeof(savedGateFrames));
        clearScheduledTriggers();
        previewVoice_.active = savedPreviewPlaying;
        metronomeEnabled_.store(savedMetronome, std::memory_order_relaxed);
        timelineSongMode_.store(savedSongMode, std::memory_order_relaxed);
        timelineLoopEnabled_.store(savedLoopEn, std::memory_order_relaxed);
        timelineLoopEndBeat_.store(savedLoopEnd, std::memory_order_relaxed);
        timelineBeatPos_ = savedBeatPos;
        timelinePlayheadBeat_.store(savedPlayheadBeat, std::memory_order_relaxed);
        currentTick_ = savedTick;
        stepFrameCounter_ = savedStepFrameCounter;
        currentPlayheadStep_.store(savedPlayheadStep, std::memory_order_relaxed);
        currentPlayheadFloat_.store(savedPlayheadFloat, std::memory_order_relaxed);
        wasPlaying_ = savedWasPlaying;
        isPlaying_.store(savedIsPlaying, std::memory_order_release);
        isOfflineRendering_.store(false, std::memory_order_release);
    };

    const float bpm = clampFloat(bpm_.load(std::memory_order_relaxed), 40.0f, 300.0f);
    int32_t patLenSteps = patternLength_.load(std::memory_order_relaxed);
    if (patLenSteps <= 0 || patLenSteps > static_cast<int32_t>(MAX_STEPS)) patLenSteps = 16;

    double contentBeats = static_cast<double>(patLenSteps) * 0.25;
    int32_t contentFrames = static_cast<int32_t>(std::llround((contentBeats * 60.0 / static_cast<double>(bpm)) * static_cast<double>(outSr)));
    contentFrames = std::max(outSr / 10, std::min(outSr * 120, contentFrames));
    const float safeTailSec = clampFloat(tailSeconds, 0.0f, 6.0f);
    const int32_t tailFrames = static_cast<int32_t>(std::llround(safeTailSec * static_cast<float>(outSr)));
    const int32_t renderTotalFrames = contentFrames + tailFrames;

    if (interpQ >= RESAMPLE_SINC64) {
        (void)SincKernelBank::instance();
    }

    outInterleaved.assign(static_cast<size_t>(renderTotalFrames) * 2, 0.0f);

    sampleRate_ = outSr;
    reverbFx_.init(static_cast<float>(outSr * osFactor));
    delayFx_.init();
    filterFx_.reset();
    crushFx_.reset();
    compFx_.reset();
    for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
        if (reverbPoolUsed_[i]) {
            reverbPool_[i].init(static_cast<float>(outSr * osFactor));
        }
    }
    for (size_t i = 0; i < MAX_CHAN_DELAY_POOL; ++i) {
        if (delayPoolUsed_[i]) delayPool_[i].init();
    }
    decimLp1L_ = decimLp1R_ = decimLp2L_ = decimLp2R_ = 0.0f;

    metronomeEnabled_.store(false, std::memory_order_relaxed);
    timelineLoopEnabled_.store(false, std::memory_order_relaxed);
    timelineSongMode_.store(false, std::memory_order_relaxed);
    wasPlaying_ = false;
    timelineBeatPos_ = 0.0;
    timelinePlayheadBeat_.store(0.0f, std::memory_order_relaxed);
    isPlaying_.store(true, std::memory_order_relaxed);

    const int32_t maxOutSlice = std::max(1, MAX_AUDIO_CHUNK_FRAMES / osFactor);
    int32_t renderedSoFar = 0;
    bool switchedToTail = false;
    while (renderedSoFar < renderTotalFrames) {
        if (renderCancelRequested_.load(std::memory_order_relaxed)) {
            restoreState();
            return false;
        }
        if (!switchedToTail && renderedSoFar >= contentFrames) {
            switchedToTail = true;
            isPlaying_.store(false, std::memory_order_relaxed);
            wasPlaying_ = false;
            clearScheduledTriggers();
        }
        int32_t stepTarget = (!switchedToTail)
            ? std::min(maxOutSlice, contentFrames - renderedSoFar)
            : std::min(maxOutSlice, renderTotalFrames - renderedSoFar);
        renderOutputChunk(
            outInterleaved.data() + (static_cast<size_t>(renderedSoFar) * 2),
            stepTarget,
            osFactor,
            interpQ
        );
        renderedSoFar += stepTarget;
        renderProgress_.store(
            0.80f * (static_cast<float>(renderedSoFar) / static_cast<float>(std::max(1, renderTotalFrames))),
            std::memory_order_relaxed
        );
    }

    restoreState();

    // Trim trailing near-silence past contentFrames down to a clean decay end
    int32_t trimmedFrames = contentFrames;
    if (tailFrames > 0) {
        int32_t lastLoud = contentFrames;
        for (int32_t f = renderTotalFrames - 1; f >= contentFrames; --f) {
            float l = std::abs(outInterleaved[static_cast<size_t>(f) * 2]);
            float r = std::abs(outInterleaved[static_cast<size_t>(f) * 2 + 1]);
            if (l > 0.0008f || r > 0.0008f) {
                lastLoud = std::min(renderTotalFrames, f + 256);
                break;
            }
        }
        trimmedFrames = lastLoud;
        outInterleaved.resize(static_cast<size_t>(trimmedFrames) * 2);
    }

    if (normalize && !outInterleaved.empty()) {
        float peak = 0.0f;
        for (float v : outInterleaved) {
            float a = std::abs(v);
            if (a > peak) peak = a;
        }
        if (peak > 1e-5f) {
            float scale = 0.95f / peak;
            for (float& v : outInterleaved) {
                v = clampFloat(v * scale, -1.0f, 1.0f);
            }
        }
    }

    return true;
}

bool AudioEngine::renderPatternToFile(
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
    int32_t repeatCount) noexcept {
    if (!filePath) return false;
    std::vector<float> singlePass;
    int32_t outSr = 48000;
    if (!renderPatternOfflinePcm(
            slotIdx,
            includeInsertsAndSends,
            includeMasterFx,
            targetSampleRate,
            interpolationMode,
            oversampleFactor,
            tailSeconds,
            false,
            singlePass,
            outSr)) {
        return false;
    }

    const int32_t passFrames = static_cast<int32_t>(singlePass.size() / 2);
    if (passFrames <= 0) return false;

    const int32_t reps = std::max(1, std::min(16, repeatCount));
    std::vector<float> full(static_cast<size_t>(passFrames) * static_cast<size_t>(reps) * 2);
    for (int32_t r = 0; r < reps; ++r) {
        std::memcpy(
            full.data() + static_cast<size_t>(r) * static_cast<size_t>(passFrames) * 2,
            singlePass.data(),
            static_cast<size_t>(passFrames) * 2 * sizeof(float)
        );
    }
    return writeInterleavedPcmToFile(filePath, full, passFrames * reps, outSr, format, ditherEnabled, normalize);
}

static void fillFlatMipmapBucket(
    const float* left,
    const float* right,
    int32_t frames,
    float* out,
    int32_t bucketCount) noexcept {
    if (!out || bucketCount <= 0 || frames <= 0) return;
    for (int32_t b = 0; b < bucketCount; ++b) {
        int32_t start = static_cast<int32_t>((static_cast<int64_t>(b) * frames) / bucketCount);
        int32_t end = static_cast<int32_t>((static_cast<int64_t>(b + 1) * frames) / bucketCount);
        if (end <= start) end = std::min(frames, start + 1);
        float peak = 0.0f;
        for (int32_t f = start; f < end; ++f) {
            float l = std::abs(left[f]);
            float r = std::abs(right[f]);
            float m = (l > r) ? l : r;
            if (m > peak) peak = m;
        }
        out[b] = clampFloat(peak, 0.0f, 1.0f);
    }
}

bool AudioEngine::consolidatePatternToPad(
    int32_t slotIdx,
    uint8_t targetPadIdx,
    bool includeInsertsAndSends,
    bool includeMasterFx,
    int32_t targetSampleRate,
    float tailMs,
    float maxTailFlushMs,
    bool preserveLoopMode,
    float* outMipmapPeaks1344,
    int32_t* outFrames) noexcept {
    if (targetPadIdx >= NUM_PADS) return false;
    std::vector<float> interleaved;
    int32_t outSr = (targetSampleRate > 0) ? targetSampleRate : 48000;

    // Exact loop cut when both tailMs <= 0 and maxTailFlushMs <= 0 (zero tail for seamless looping)
    const bool exactLoopCut = (tailMs <= 0.0f && maxTailFlushMs <= 0.0f);
    const float safeBaseTailMs = clampFloat(tailMs, 0.0f, 6000.0f);
    const float safeMaxFlushMs = clampFloat(maxTailFlushMs, safeBaseTailMs, 6000.0f);
    const float effectiveTailSec = exactLoopCut
        ? 0.0f
        : (includeInsertsAndSends
            ? (safeMaxFlushMs / 1000.0f)
            : (std::max(20.0f, safeBaseTailMs) / 1000.0f));

    if (!renderPatternOfflinePcm(
            slotIdx,
            includeInsertsAndSends,
            includeMasterFx,
            outSr,
            RESAMPLE_SINC512,
            1,
            effectiveTailSec,
            true,
            interleaved,
            outSr)) {
        return false;
    }
    int32_t frames = static_cast<int32_t>(interleaved.size() / 2);
    if (frames <= 0) return false;

    // Micro edge fade (16 samples ~= 0.3ms @ 48kHz) for exact seamless loops, or 64 samples when tail is kept
    const int32_t fadeLen = exactLoopCut
        ? std::min<int32_t>(16, frames / 8)
        : std::min<int32_t>(64, frames / 4);
    auto* consolidated = new SampleData();
    consolidated->frames = frames;
    consolidated->sampleRate = outSr;
    consolidated->isBuiltin = false;
    consolidated->left = new float[frames];
    consolidated->right = new float[frames];
    for (int32_t i = 0; i < frames; ++i) {
        float l = interleaved[static_cast<size_t>(i) * 2];
        float r = interleaved[static_cast<size_t>(i) * 2 + 1];
        if (fadeLen > 1 && i >= frames - fadeLen) {
            float t = static_cast<float>(frames - 1 - i) / static_cast<float>(fadeLen - 1);
            l *= t;
            r *= t;
        }
        consolidated->left[i] = l;
        consolidated->right[i] = r;
    }

    // Build synchronous [64, 256, 1024] mipmap peaks directly from committed PCM (64 + 256 + 1024 = 1344)
    if (outMipmapPeaks1344) {
        fillFlatMipmapBucket(consolidated->left, consolidated->right, frames, outMipmapPeaks1344, 64);
        fillFlatMipmapBucket(consolidated->left, consolidated->right, frames, outMipmapPeaks1344 + 64, 256);
        fillFlatMipmapBucket(consolidated->left, consolidated->right, frames, outMipmapPeaks1344 + 320, 1024);
    }
    if (outFrames) {
        *outFrames = frames;
    }

    volatile float touch = 0.0f;
    for (int32_t f = 0; f < frames; f += 1024) {
        touch += consolidated->left[f] + consolidated->right[f];
    }
    (void)touch;

    const bool wasLooping = exactLoopCut || (preserveLoopMode && (padConfigs_[targetPadIdx].mode == PlayMode::Loop));
    drainFreeQueue();
    if (!swapSample(targetPadIdx, consolidated)) {
        delete[] consolidated->left;
        delete[] consolidated->right;
        delete consolidated;
        return false;
    }
    // Hot-swap loop buffer without disabling Loop if target pad had loopEnabled
    setPadParam(
        targetPadIdx,
        PAD_PARAM_MODE,
        static_cast<float>(wasLooping ? PlayMode::Loop : PlayMode::OneShot)
    );
    setPadParam(targetPadIdx, PAD_PARAM_PITCH, 0.0f);
    setPadParam(targetPadIdx, PAD_PARAM_GAIN, 0.95f);
    setPadParam(targetPadIdx, PAD_PARAM_PAN, 0.0f);
    setPadParam(targetPadIdx, PAD_PARAM_ATTACK, 2.0f);
    setPadParam(targetPadIdx, PAD_PARAM_RELEASE, 50.0f);
    setPadParam(targetPadIdx, PAD_PARAM_START_FRAME, 0.0f);
    setPadParam(targetPadIdx, PAD_PARAM_END_FRAME, static_cast<float>(frames));
    setPadParam(targetPadIdx, PAD_PARAM_MIXER_CH, -1.0f);
    setPadParam(targetPadIdx, PAD_PARAM_STRETCH_EN, 0.0f);
    renderProgress_.store(1.0f, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::startMasterRecording(const char* tempRawPath, bool recordMasterBus) noexcept {
    std::lock_guard<std::mutex> lock(masterRecLifecycleMutex_);
    if (masterRecActive_.load(std::memory_order_relaxed)) {
        masterRecActive_.store(false, std::memory_order_release);
        if (masterRecWriterThread_.joinable()) masterRecWriterThread_.join();
    }
    while (masterRecInCallback_.load(std::memory_order_acquire) != 0) {
        std::this_thread::yield();
    }
    delete[] masterRecRing_;
    masterRecRing_ = nullptr;

    masterRecWriteIdx_.store(0, std::memory_order_relaxed);
    masterRecReadIdx_.store(0, std::memory_order_relaxed);
    masterRecTotalFrames_.store(0, std::memory_order_relaxed);
    masterRecRecordBus_.store(recordMasterBus, std::memory_order_relaxed);

    if (!recordMasterBus || !tempRawPath) {
        masterRecTempPath_.clear();
        masterRecActive_.store(true, std::memory_order_release);
        return true;
    }

    FILE* fp = std::fopen(tempRawPath, "wb");
    if (!fp) return false;

    masterRecTempPath_ = tempRawPath;
    masterRecRing_ = new float[MASTER_REC_RING_FLOATS]();
    masterRecActive_.store(true, std::memory_order_release);

    masterRecWriterThread_ = std::thread([this, fp]() {
        float scratch[4096];
        while (true) {
            uint32_t r = masterRecReadIdx_.load(std::memory_order_relaxed);
            uint32_t w = masterRecWriteIdx_.load(std::memory_order_acquire);
            bool stillActive = masterRecActive_.load(std::memory_order_acquire);
            if (r == w) {
                if (!stillActive) break;
                std::this_thread::sleep_for(std::chrono::milliseconds(8));
                continue;
            }
            uint32_t avail = (w >= r) ? (w - r) : (MASTER_REC_RING_FLOATS - r + w);
            uint32_t chunk = std::min<uint32_t>(avail, 4096);
            uint32_t firstPart = std::min<uint32_t>(chunk, MASTER_REC_RING_FLOATS - r);
            std::memcpy(scratch, masterRecRing_ + r, firstPart * sizeof(float));
            if (chunk > firstPart) {
                std::memcpy(scratch + firstPart, masterRecRing_, (chunk - firstPart) * sizeof(float));
            }
            std::fwrite(scratch, sizeof(float), chunk, fp);
            uint32_t nextR = (r + chunk) % MASTER_REC_RING_FLOATS;
            masterRecReadIdx_.store(nextR, std::memory_order_release);
            masterRecTotalFrames_.fetch_add(chunk / 2, std::memory_order_relaxed);
        }
        std::fflush(fp);
        std::fclose(fp);
    });
    return true;
}

bool AudioEngine::stopMasterRecordingAndExport(
    const char* outFilePath,
    int32_t format,
    int32_t targetSampleRate,
    bool normalize) noexcept {
    std::lock_guard<std::mutex> lock(masterRecLifecycleMutex_);
    masterRecActive_.store(false, std::memory_order_release);
    if (masterRecWriterThread_.joinable()) {
        masterRecWriterThread_.join();
    }
    while (masterRecInCallback_.load(std::memory_order_acquire) != 0) {
        std::this_thread::yield();
    }
    delete[] masterRecRing_;
    masterRecRing_ = nullptr;

    if (!outFilePath || masterRecTempPath_.empty()) {
        return false;
    }

    FILE* rawFp = std::fopen(masterRecTempPath_.c_str(), "rb");
    if (!rawFp) {
        std::remove(masterRecTempPath_.c_str());
        return false;
    }
    std::fseek(rawFp, 0, SEEK_END);
    long byteLen = std::ftell(rawFp);
    std::fseek(rawFp, 0, SEEK_SET);
    int32_t totalFloats = static_cast<int32_t>(byteLen / static_cast<long>(sizeof(float)));
    int32_t totalFrames = totalFloats / 2;
    if (totalFrames <= 0) {
        std::fclose(rawFp);
        std::remove(masterRecTempPath_.c_str());
        return false;
    }

    std::vector<float> pcm(static_cast<size_t>(totalFrames) * 2);
    size_t readCount = std::fread(pcm.data(), sizeof(float), static_cast<size_t>(totalFrames) * 2, rawFp);
    std::fclose(rawFp);
    std::remove(masterRecTempPath_.c_str());
    masterRecTempPath_.clear();

    int32_t actualFrames = static_cast<int32_t>(readCount / 2);
    if (actualFrames <= 0) return false;

    int32_t recSr = (targetSampleRate > 0) ? targetSampleRate : (sampleRate_ > 0 ? sampleRate_ : 48000);
    return writeInterleavedPcmToFile(outFilePath, pcm, actualFrames, recSr, format, format == 0 || format == 1, normalize);
}

void AudioEngine::cancelMasterRecording() noexcept {
    std::lock_guard<std::mutex> lock(masterRecLifecycleMutex_);
    masterRecActive_.store(false, std::memory_order_release);
    if (masterRecWriterThread_.joinable()) {
        masterRecWriterThread_.join();
    }
    while (masterRecInCallback_.load(std::memory_order_acquire) != 0) {
        std::this_thread::yield();
    }
    delete[] masterRecRing_;
    masterRecRing_ = nullptr;
    if (!masterRecTempPath_.empty()) {
        std::remove(masterRecTempPath_.c_str());
        masterRecTempPath_.clear();
    }
}

bool AudioEngine::startInAppRecAudioTap() noexcept {
    std::lock_guard<std::mutex> lock(inAppRecLifecycleMutex_);
    if (!inAppRecRing_) {
        inAppRecRing_ = new (std::nothrow) float[INAPP_REC_RING_FLOATS]();
        if (!inAppRecRing_) return false;
    }
    inAppRecWriteIdx_.store(0, std::memory_order_relaxed);
    inAppRecReadIdx_.store(0, std::memory_order_relaxed);
    inAppRecDroppedFloats_.store(0, std::memory_order_relaxed);
    // Keep ring allocated until ~AudioEngine() (after Oboe stop()) so RT reads are never UAF.
    inAppRecActive_.store(true, std::memory_order_release);
    return true;
}

void AudioEngine::stopInAppRecAudioTap() noexcept {
    std::lock_guard<std::mutex> lock(inAppRecLifecycleMutex_);
    inAppRecActive_.store(false, std::memory_order_release);
}

int32_t AudioEngine::drainInAppRecAudio(float* outInterleaved, int32_t maxFloats) noexcept {
    if (!outInterleaved || maxFloats <= 0 || !inAppRecRing_) return 0;
    const uint32_t r = inAppRecReadIdx_.load(std::memory_order_relaxed);
    const uint32_t w = inAppRecWriteIdx_.load(std::memory_order_acquire);
    if (r == w) return 0;
    const uint32_t avail = (w >= r) ? (w - r) : (INAPP_REC_RING_FLOATS - r + w);
    // Keep stereo frame alignment (even float count).
    uint32_t toRead = std::min<uint32_t>(avail, static_cast<uint32_t>(maxFloats)) & ~1u;
    if (toRead == 0) return 0;
    const uint32_t firstPart = std::min<uint32_t>(toRead, INAPP_REC_RING_FLOATS - r);
    std::memcpy(outInterleaved, inAppRecRing_ + r, firstPart * sizeof(float));
    if (toRead > firstPart) {
        std::memcpy(outInterleaved + firstPart, inAppRecRing_, (toRead - firstPart) * sizeof(float));
    }
    inAppRecReadIdx_.store((r + toRead) % INAPP_REC_RING_FLOATS, std::memory_order_release);
    return static_cast<int32_t>(toRead);
}

void AudioEngine::setRustRecorderConfig(
    int32_t fps, int32_t codec, int32_t width, int32_t height,
    int32_t bitrateMbps, int32_t ringMb, int32_t sampleRateHz, bool appOnly) noexcept {
    ZRecCfg cfg{};
    cfg.fps = static_cast<uint8_t>(std::clamp(fps, 15, 60));
    cfg.codec = (codec == 1) ? ZREC_CODEC_HEVC : ZREC_CODEC_H264;
    cfg.w = static_cast<uint16_t>(std::clamp(width, 320, 3840) & ~1);
    cfg.h = static_cast<uint16_t>(std::clamp(height, 240, 2160) & ~1);
    cfg.bitrate_mbps = static_cast<uint8_t>(std::clamp(bitrateMbps, 2, 50));
    cfg.ring_mb = static_cast<uint16_t>(std::clamp(ringMb, 8, 256));
    cfg.sample_rate_hz = static_cast<uint32_t>(sampleRateHz > 0 ? sampleRateHz : (sampleRate_ > 0 ? sampleRate_ : 48000));
    cfg.channels = 2u;
    cfg.app_only = appOnly ? 1u : 0u;
    rustAdapter_.setRecorderConfig(cfg);
}

void AudioEngine::updateRustRecorderTelemetry(const int64_t* stats9) noexcept {
    if (!stats9) return;
    ZRecStats s{};
    s.frames_pushed = static_cast<uint64_t>(std::max<int64_t>(0, stats9[0]));
    s.frames_dropped = static_cast<uint64_t>(std::max<int64_t>(0, stats9[1]));
    s.audio_blocks_pushed = static_cast<uint64_t>(std::max<int64_t>(0, stats9[2]));
    s.audio_blocks_dropped = static_cast<uint64_t>(std::max<int64_t>(0, stats9[3]));
    s.ring_used_bytes = static_cast<uint64_t>(std::max<int64_t>(0, stats9[4]));
    s.ring_budget_bytes = static_cast<uint64_t>(std::max<int64_t>(0, stats9[5]));
    s.mux_packets_written = static_cast<uint64_t>(std::max<int64_t>(0, stats9[6]));
    s.last_video_pts_ns = static_cast<uint64_t>(std::max<int64_t>(0, stats9[7]));
    s.last_audio_pts_ns = static_cast<uint64_t>(std::max<int64_t>(0, stats9[8]));
    rustAdapter_.updateFallbackRecorderStats(s);
}

void AudioEngine::getRustRecorderStats(int64_t* outStats9) const noexcept {
    if (!outStats9) return;
    const ZRecStats s = rustAdapter_.getRecorderStats();
    outStats9[0] = static_cast<int64_t>(s.frames_pushed);
    outStats9[1] = static_cast<int64_t>(s.frames_dropped);
    outStats9[2] = static_cast<int64_t>(s.audio_blocks_pushed);
    outStats9[3] = static_cast<int64_t>(s.audio_blocks_dropped);
    outStats9[4] = static_cast<int64_t>(s.ring_used_bytes);
    outStats9[5] = static_cast<int64_t>(s.ring_budget_bytes);
    outStats9[6] = static_cast<int64_t>(s.mux_packets_written);
    outStats9[7] = static_cast<int64_t>(s.last_video_pts_ns);
    outStats9[8] = static_cast<int64_t>(s.last_audio_pts_ns);
}

PadConfig AudioEngine::getPadConfig(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return PadConfig{};
    return padConfigs_[padIndex];
}

int8_t AudioEngine::getPadMixerChannel(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return -1;
    return static_cast<int8_t>(padMixerChannel_[padIndex].load(std::memory_order_acquire));
}

bool AudioEngine::isPadStretchEnabled(uint8_t padIndex) const noexcept {
    return (padIndex < NUM_PADS) && padConfigs_[padIndex].stretchEnabled;
}

float AudioEngine::getPadStretchBeats(uint8_t padIndex) const noexcept {
    return (padIndex < NUM_PADS) ? padConfigs_[padIndex].stretchBeats : 16.0f;
}

bool AudioEngine::isPadEqEnabled(uint8_t padIndex) const noexcept {
    return (padIndex < NUM_PADS) && (padEqParams_[padIndex].enabled.load(std::memory_order_relaxed) != 0);
}

float AudioEngine::getPadEqParam(uint8_t padIndex, uint8_t eqParamId) const noexcept {
    if (padIndex >= NUM_PADS) return 0.0f;
    switch (eqParamId) {
        case PAD_PARAM_EQ_ENABLED:   return padEqParams_[padIndex].enabled.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_LOW_FREQ:  return padEqParams_[padIndex].lowFreq.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_LOW_GAIN:  return padEqParams_[padIndex].lowGainDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_FREQ:  return padEqParams_[padIndex].midFreq.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_GAIN:  return padEqParams_[padIndex].midGainDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_Q:     return padEqParams_[padIndex].midQ.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_HIGH_FREQ: return padEqParams_[padIndex].highFreq.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_HIGH_GAIN: return padEqParams_[padIndex].highGainDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_LOW_DYN: return padEqParams_[padIndex].lowDynamic.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_LOW_DYN_THRESH: return padEqParams_[padIndex].lowDynThresholdDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_LOW_DYN_RANGE: return padEqParams_[padIndex].lowDynRangeDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_LOW_MASK: return padEqParams_[padIndex].lowMask.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_LOW_MASK_SENS: return padEqParams_[padIndex].lowMaskSens.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_DYN: return padEqParams_[padIndex].midDynamic.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_MID_DYN_THRESH: return padEqParams_[padIndex].midDynThresholdDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_DYN_RANGE: return padEqParams_[padIndex].midDynRangeDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_MID_MASK: return padEqParams_[padIndex].midMask.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_MID_MASK_SENS: return padEqParams_[padIndex].midMaskSens.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_HIGH_DYN: return padEqParams_[padIndex].highDynamic.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_HIGH_DYN_THRESH: return padEqParams_[padIndex].highDynThresholdDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_HIGH_DYN_RANGE: return padEqParams_[padIndex].highDynRangeDb.load(std::memory_order_relaxed);
        case PAD_PARAM_EQ_HIGH_MASK: return padEqParams_[padIndex].highMask.load(std::memory_order_relaxed) ? 1.0f : 0.0f;
        case PAD_PARAM_EQ_HIGH_MASK_SENS: return padEqParams_[padIndex].highMaskSens.load(std::memory_order_relaxed);
        default: return 0.0f;
    }
}

void AudioEngine::setEqMonitorPad(int32_t padIndex) noexcept {
    if (padIndex < 0 || padIndex >= static_cast<int32_t>(NUM_PADS)) {
        eqMonitorPad_.store(-1, std::memory_order_relaxed);
        return;
    }
    int32_t prev = eqMonitorPad_.exchange(padIndex, std::memory_order_relaxed);
    if (prev != padIndex) {
        std::memset(eqPreRing_, 0, sizeof(eqPreRing_));
        std::memset(eqPostRing_, 0, sizeof(eqPostRing_));
        eqRingWriteIdx_.store(0, std::memory_order_release);
    }
}

struct Fft1024Lut {
    float hann[1024]{};
    uint16_t bitRev[1024]{};
    float stageCos[10]{};
    float stageSin[10]{};

    Fft1024Lut() noexcept {
        constexpr int N = 1024;
        constexpr float invNm1 = 1.0f / static_cast<float>(N - 1);
        for (int i = 0; i < N; ++i) {
            hann[i] = 0.5f * (1.0f - std::cos(2.0f * kPi * static_cast<float>(i) * invNm1));
        }
        int j = 0;
        for (int i = 0; i < N; ++i) {
            bitRev[i] = static_cast<uint16_t>(j);
            int bit = N >> 1;
            for (; j & bit; bit >>= 1) j ^= bit;
            j ^= bit;
        }
        for (int s = 0; s < 10; ++s) {
            const int len = 2 << s;
            const float ang = -2.0f * kPi / static_cast<float>(len);
            stageCos[s] = std::cos(ang);
            stageSin[s] = std::sin(ang);
        }
    }
};

static const Fft1024Lut& getFft1024Lut() noexcept {
    static const Fft1024Lut lut;
    return lut;
}

static void runRadix2Fft1024(float* re, float* im) noexcept {
    constexpr int N = 1024;
    const Fft1024Lut& lut = getFft1024Lut();
    // Precomputed bit-reversal permutation (zero branch loop)
    for (int i = 1; i < N; ++i) {
        const int j = lut.bitRev[i];
        if (i < j) {
            std::swap(re[i], re[j]);
            std::swap(im[i], im[j]);
        }
    }
    // Iterative Cooley-Tukey butterflies using cached twiddle constants
    for (int s = 0; s < 10; ++s) {
        const int len = 2 << s;
        const int half = len >> 1;
        const float wlenRe = lut.stageCos[s];
        const float wlenIm = lut.stageSin[s];
        for (int i = 0; i < N; i += len) {
            float wRe = 1.0f;
            float wIm = 0.0f;
            for (int k = 0; k < half; ++k) {
                const float uRe = re[i + k];
                const float uIm = im[i + k];
                const float vRe = re[i + k + half] * wRe - im[i + k + half] * wIm;
                const float vIm = re[i + k + half] * wIm + im[i + k + half] * wRe;
                re[i + k] = uRe + vRe;
                im[i + k] = uIm + vIm;
                re[i + k + half] = uRe - vRe;
                im[i + k + half] = uIm - vIm;
                const float nextWRe = wRe * wlenRe - wIm * wlenIm;
                wIm = wRe * wlenIm + wIm * wlenRe;
                wRe = nextWRe;
            }
        }
    }
}

bool AudioEngine::readLiveEqTelemetry(float* out134) const noexcept {
    if (!out134) return false;
    const int32_t monPad = eqMonitorPad_.load(std::memory_order_relaxed);
    if (monPad < 0 || monPad >= static_cast<int32_t>(NUM_PADS)) return false;

    const uint32_t w = eqRingWriteIdx_.load(std::memory_order_acquire);
    const float sr = static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000);

    float preRe[EQ_RING_SIZE], preIm[EQ_RING_SIZE];
    float postRe[EQ_RING_SIZE], postIm[EQ_RING_SIZE];
    constexpr float invNMinus1 = 1.0f / static_cast<float>(EQ_RING_SIZE - 1);

    for (uint32_t i = 0; i < EQ_RING_SIZE; ++i) {
        const uint32_t idx = (w + i) & EQ_RING_MASK;
        const float win = 0.5f * (1.0f - std::cos(2.0f * kPi * static_cast<float>(i) * invNMinus1));
        preRe[i] = eqPreRing_[idx] * win;
        preIm[i] = 0.0f;
        postRe[i] = eqPostRing_[idx] * win;
        postIm[i] = 0.0f;
    }

    runRadix2Fft1024(preRe, preIm);
    runRadix2Fft1024(postRe, postIm);

    const float minLog = std::log(30.0f);
    const float maxLog = std::log(18000.0f);
    const float nyquistInv = static_cast<float>(EQ_RING_SIZE) / sr;
    constexpr float normScale = 2.0f / static_cast<float>(EQ_RING_SIZE);
    constexpr int BINS = 64;
    constexpr int MAX_FFT_BIN = static_cast<int>(EQ_RING_SIZE / 2) - 1;

    for (int k = 0; k < BINS; ++k) {
        const float t0 = static_cast<float>(k) / static_cast<float>(BINS);
        const float t1 = static_cast<float>(k + 1) / static_cast<float>(BINS);
        const float f0 = std::exp(minLog + t0 * (maxLog - minLog));
        const float f1 = std::exp(minLog + t1 * (maxLog - minLog));
        const float bf0 = f0 * nyquistInv;
        const float bf1 = f1 * nyquistInv;

        float preMag = 0.0f;
        float postMag = 0.0f;
        const int iStart = std::max(1, std::min(MAX_FFT_BIN, static_cast<int>(bf0)));
        const int iEnd = std::max(iStart, std::min(MAX_FFT_BIN, static_cast<int>(std::ceil(bf1))));

        if (iEnd <= iStart) {
            const float fBin = clampFloat(0.5f * (bf0 + bf1), 1.0f, static_cast<float>(MAX_FFT_BIN));
            const int b0 = static_cast<int>(fBin);
            const int b1 = std::min(MAX_FFT_BIN, b0 + 1);
            const float fr = fBin - static_cast<float>(b0);
            const float mPre0 = std::sqrt(preRe[b0] * preRe[b0] + preIm[b0] * preIm[b0]);
            const float mPre1 = std::sqrt(preRe[b1] * preRe[b1] + preIm[b1] * preIm[b1]);
            const float mPost0 = std::sqrt(postRe[b0] * postRe[b0] + postIm[b0] * postIm[b0]);
            const float mPost1 = std::sqrt(postRe[b1] * postRe[b1] + postIm[b1] * postIm[b1]);
            preMag = (mPre0 + (mPre1 - mPre0) * fr) * normScale;
            postMag = (mPost0 + (mPost1 - mPost0) * fr) * normScale;
        } else {
            for (int b = iStart; b <= iEnd; ++b) {
                const float mp = std::sqrt(preRe[b] * preRe[b] + preIm[b] * preIm[b]);
                const float mo = std::sqrt(postRe[b] * postRe[b] + postIm[b] * postIm[b]);
                if (mp > preMag) preMag = mp;
                if (mo > postMag) postMag = mo;
            }
            preMag *= normScale;
            postMag *= normScale;
        }

        // Convert to perceptual dB display scale (-72dB .. 0dB) with gentle tilt (+3dB/oct like Pro-Q)
        const float tiltDb = (t0 - 0.35f) * 9.0f;
        const float preDb = 20.0f * std::log10(std::max(1e-5f, preMag)) + tiltDb;
        const float postDb = 20.0f * std::log10(std::max(1e-5f, postMag)) + tiltDb;
        out134[k] = clampFloat((preDb + 72.0f) / 72.0f, 0.0f, 1.0f);
        out134[64 + k] = clampFloat((postDb + 72.0f) / 72.0f, 0.0f, 1.0f);
    }

    // Live per-band Dynamic EQ delta (dB) and Mask EQ suppression (dB)
    for (int b = 0; b < 3; ++b) {
        out134[128 + b] = padEqParams_[monPad].liveDynGainDb[b].load(std::memory_order_relaxed);
        out134[131 + b] = padEqParams_[monPad].liveMaskCutDb[b].load(std::memory_order_relaxed);
    }
    return true;
}

void AudioEngine::setMixerEqMonitorSlot(int32_t ch, int32_t slot) noexcept {
    if (ch < 0 || ch >= static_cast<int32_t>(TOTAL_MIXER_BUSES) || slot < 0 || slot >= static_cast<int32_t>(NUM_MIXER_SLOTS)) {
        proEqMonitorCh_.store(-1, std::memory_order_relaxed);
        proEqMonitorSlot_.store(-1, std::memory_order_relaxed);
        return;
    }
    const int32_t prevC = proEqMonitorCh_.exchange(ch, std::memory_order_relaxed);
    const int32_t prevS = proEqMonitorSlot_.exchange(slot, std::memory_order_relaxed);
    if (prevC != ch || prevS != slot) {
        std::memset(proEqPreRing_, 0, sizeof(proEqPreRing_));
        std::memset(proEqPostRing_, 0, sizeof(proEqPostRing_));
        proEqRingWriteIdx_.store(0, std::memory_order_release);
    }
}

bool AudioEngine::readMixerEqTelemetry(float* out138) const noexcept {
    if (!out138) return false;
    const int32_t monC = proEqMonitorCh_.load(std::memory_order_relaxed);
    const int32_t monS = proEqMonitorSlot_.load(std::memory_order_relaxed);
    if (monC < 0 || monC >= static_cast<int32_t>(TOTAL_MIXER_BUSES) || monS < 0 || monS >= static_cast<int32_t>(NUM_MIXER_SLOTS)) {
        return false;
    }

    const uint32_t w = proEqRingWriteIdx_.load(std::memory_order_acquire);
    const float sr = static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000);

    float preRe[EQ_RING_SIZE], preIm[EQ_RING_SIZE];
    float postRe[EQ_RING_SIZE], postIm[EQ_RING_SIZE];
    const float* hann = getFft1024Lut().hann;

    for (uint32_t i = 0; i < EQ_RING_SIZE; ++i) {
        const uint32_t idx = (w + i) & EQ_RING_MASK;
        const float win = hann[i];
        preRe[i] = proEqPreRing_[idx] * win;
        preIm[i] = 0.0f;
        postRe[i] = proEqPostRing_[idx] * win;
        postIm[i] = 0.0f;
    }

    runRadix2Fft1024(preRe, preIm);
    runRadix2Fft1024(postRe, postIm);

    const float minLog = std::log(20.0f);
    const float maxLog = std::log(20000.0f);
    const float nyquistInv = static_cast<float>(EQ_RING_SIZE) / sr;
    constexpr float normScale = 2.0f / static_cast<float>(EQ_RING_SIZE);
    constexpr int BINS = 64;
    constexpr int MAX_FFT_BIN = static_cast<int>(EQ_RING_SIZE / 2) - 1;

    for (int k = 0; k < BINS; ++k) {
        const float t0 = static_cast<float>(k) / static_cast<float>(BINS);
        const float t1 = static_cast<float>(k + 1) / static_cast<float>(BINS);
        const float f0 = std::exp(minLog + t0 * (maxLog - minLog));
        const float f1 = std::exp(minLog + t1 * (maxLog - minLog));
        const float bf0 = f0 * nyquistInv;
        const float bf1 = f1 * nyquistInv;

        float preMag = 0.0f;
        float postMag = 0.0f;
        const int iStart = std::max(1, std::min(MAX_FFT_BIN, static_cast<int>(bf0)));
        const int iEnd = std::max(iStart, std::min(MAX_FFT_BIN, static_cast<int>(std::ceil(bf1))));

        if (iEnd <= iStart) {
            const float fBin = clampFloat(0.5f * (bf0 + bf1), 1.0f, static_cast<float>(MAX_FFT_BIN));
            const int b0 = static_cast<int>(fBin);
            const int b1 = std::min(MAX_FFT_BIN, b0 + 1);
            const float fr = fBin - static_cast<float>(b0);
            const float mPre0 = std::sqrt(preRe[b0] * preRe[b0] + preIm[b0] * preIm[b0]);
            const float mPre1 = std::sqrt(preRe[b1] * preRe[b1] + preIm[b1] * preIm[b1]);
            const float mPost0 = std::sqrt(postRe[b0] * postRe[b0] + postIm[b0] * postIm[b0]);
            const float mPost1 = std::sqrt(postRe[b1] * postRe[b1] + postIm[b1] * postIm[b1]);
            preMag = (mPre0 + (mPre1 - mPre0) * fr) * normScale;
            postMag = (mPost0 + (mPost1 - mPost0) * fr) * normScale;
        } else {
            for (int b = iStart; b <= iEnd; ++b) {
                const float mp = std::sqrt(preRe[b] * preRe[b] + preIm[b] * preIm[b]);
                const float mo = std::sqrt(postRe[b] * postRe[b] + postIm[b] * postIm[b]);
                if (mp > preMag) preMag = mp;
                if (mo > postMag) postMag = mo;
            }
            preMag *= normScale;
            postMag *= normScale;
        }

        const float tiltDb = (t0 - 0.35f) * 10.5f; // +3dB/oct Pro-Q tilt
        const float preDb = 20.0f * std::log10(std::max(1e-5f, preMag)) + tiltDb;
        const float postDb = 20.0f * std::log10(std::max(1e-5f, postMag)) + tiltDb;
        out138[k] = clampFloat((preDb + 72.0f) / 72.0f, 0.0f, 1.0f);
        out138[64 + k] = clampFloat((postDb + 72.0f) / 72.0f, 0.0f, 1.0f);
    }

    const MixerPluginSlotDsp& slot = mixerChannels_[monC].slots[monS];
    const int16_t pidx = slot.poolIndex;
    if (slot.activeType == MixerPluginType::PRO_EQ_4V && pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_PROEQ_POOL) {
        const ProEq4vPoolItem& eq = proEqPool_[pidx];
        for (int r = 0; r < ProEq4vPoolItem::RES_BANDS; ++r) {
            out138[128 + r] = eq.liveResCutDb[r].load(std::memory_order_relaxed);
        }
        out138[134] = eq.liveMidRms.load(std::memory_order_relaxed);
        out138[135] = eq.liveSideRms.load(std::memory_order_relaxed);
        out138[136] = eq.liveTotalSupDb.load(std::memory_order_relaxed);
        out138[137] = (out138[134] + out138[135] > 1e-4f) ? (out138[135] / (out138[134] + out138[135])) : 0.0f;
    } else if (slot.activeType == MixerPluginType::EXCITER_X && pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_EXCITER_X_POOL) {
        const ExciterXPoolItem& ex = exciterXPool_[pidx];
        for (int b = 0; b < ExciterXPoolItem::NUM_BANDS; ++b) {
            out138[128 + b] = ex.liveMidRms[b].load(std::memory_order_relaxed);
            out138[131 + b] = ex.liveSideRms[b].load(std::memory_order_relaxed);
            out138[134 + b] = ex.liveExciteLevel[b].load(std::memory_order_relaxed);
        }
        out138[137] = ex.liveStereoRatio.load(std::memory_order_relaxed);
    } else {
        for (int k = 128; k < 138; ++k) out138[k] = 0.0f;
    }
    return true;
}

bool AudioEngine::isPadLoaded(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return false;
    return (padSamples_[padIndex] != nullptr && padSamples_[padIndex]->frames > 0);
}

int32_t AudioEngine::getPadFrames(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return 0;
    return padSamples_[padIndex] ? padSamples_[padIndex]->frames : 0;
}

int32_t AudioEngine::getPadStartFrame(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return 0;
    return padConfigs_[padIndex].startFrame;
}

int32_t AudioEngine::getPadEndFrame(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return 0;
    return padConfigs_[padIndex].endFrame;
}

int32_t AudioEngine::getPadSampleRate(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex]) return 48000;
    return padSamples_[padIndex]->sampleRate;
}

float AudioEngine::getPadPlayhead(uint8_t padIndex) const noexcept {
    if (padIndex >= NUM_PADS) return -1.0f;
    return padPlayhead_[padIndex].load(std::memory_order_relaxed);
}

bool AudioEngine::setPadBounds(uint8_t padIndex, int32_t startFrame, int32_t endFrame) noexcept {
    if (padIndex >= NUM_PADS) return false;
    bool s1 = setPadParam(padIndex, PAD_PARAM_START_FRAME, static_cast<float>(startFrame));
    bool s2 = setPadParam(padIndex, PAD_PARAM_END_FRAME, static_cast<float>(endFrame));
    return s1 && s2;
}

int32_t AudioEngine::findZeroCrossing(uint8_t padIndex, int32_t targetFrame, int32_t searchRadius) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left) {
        return targetFrame;
    }
    const SampleData* sample = padSamples_[padIndex];
    int32_t total = sample->frames;
    if (total <= 1) return 0;

    int32_t center = std::max(0, std::min(targetFrame, total - 1));
    int32_t minF = std::max(1, center - searchRadius);
    int32_t maxF = std::min(total - 1, center + searchRadius);

    const float* L = sample->left;
    int32_t bestFrame = center;
    float bestVal = std::abs(L[center]);

    for (int32_t f = minF; f <= maxF; ++f) {
        if ((L[f] >= 0.0f && L[f - 1] < 0.0f) || (L[f] <= 0.0f && L[f - 1] > 0.0f)) {
            return f;
        }
        float absV = std::abs(L[f]);
        if (absV < bestVal) {
            bestVal = absV;
            bestFrame = f;
        }
    }
    return bestFrame;
}

bool AudioEngine::getWaveformPeaks(uint8_t padIndex, int32_t numPoints, float* outMinMax) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left || numPoints <= 0 || !outMinMax) {
        return false;
    }
    const SampleData* sample = padSamples_[padIndex];
    int32_t totalFrames = sample->frames;
    if (totalFrames <= 0) return false;

    const float* L = sample->left;
    const float* R = sample->right ? sample->right : sample->left;

    double framesPerPoint = static_cast<double>(totalFrames) / static_cast<double>(numPoints);

    for (int32_t p = 0; p < numPoints; ++p) {
        int32_t startIdx = static_cast<int32_t>(p * framesPerPoint);
        int32_t endIdx = static_cast<int32_t>((p + 1) * framesPerPoint);
        if (endIdx > totalFrames) endIdx = totalFrames;
        if (endIdx <= startIdx) endIdx = startIdx + 1;

        float minVal = 0.0f;
        float maxVal = 0.0f;

        for (int32_t i = startIdx; i < endIdx; ++i) {
            float v = (L[i] + R[i]) * 0.5f;
            if (v < minVal) minVal = v;
            if (v > maxVal) maxVal = v;
        }

        outMinMax[p * 2]     = std::max(-1.0f, std::min(0.0f, minVal));
        outMinMax[p * 2 + 1] = std::max(0.0f, std::min(1.0f, maxVal));
    }
    return true;
}

bool AudioEngine::getWaveformDetail(uint8_t padIndex, int32_t numPoints, float* outMinMaxRms) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left || numPoints <= 0 || !outMinMaxRms) {
        return false;
    }
    const SampleData* sample = padSamples_[padIndex];
    const int32_t totalFrames = sample->frames;
    if (totalFrames <= 0) return false;

    const float* L = sample->left;
    const float* R = sample->right ? sample->right : sample->left;
    const double framesPerPoint = static_cast<double>(totalFrames) / static_cast<double>(numPoints);

    for (int32_t p = 0; p < numPoints; ++p) {
        int32_t startIdx = static_cast<int32_t>(p * framesPerPoint);
        int32_t endIdx = static_cast<int32_t>((p + 1) * framesPerPoint);
        if (endIdx > totalFrames) endIdx = totalFrames;
        if (endIdx <= startIdx) endIdx = startIdx + 1;

        float minVal = 0.0f;
        float maxVal = 0.0f;
        float sumSq = 0.0f;
        const int32_t count = endIdx - startIdx;
        // Stride lightly only for ultra-long >60s samples so waveform fetch stays <2ms
        const int32_t step = (count > 1024) ? (count / 512) : 1;
        int32_t sampled = 0;

        for (int32_t i = startIdx; i < endIdx; i += step) {
            const float v = 0.5f * (L[i] + R[i]);
            if (v < minVal) minVal = v;
            if (v > maxVal) maxVal = v;
            sumSq += v * v;
            sampled++;
        }
        const float rms = (sampled > 0) ? std::sqrt(sumSq / static_cast<float>(sampled)) : 0.0f;
        outMinMaxRms[p * 3]     = clampFloat(minVal, -1.0f, 0.0f);
        outMinMaxRms[p * 3 + 1] = clampFloat(maxVal, 0.0f, 1.0f);
        outMinMaxRms[p * 3 + 2] = clampFloat(rms, 0.0f, 1.0f);
    }
    return true;
}

bool AudioEngine::getWaveformSamplesRange(uint8_t padIndex, int32_t startFrame, int32_t frameCount, int32_t outCount, float* outSamples) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left || !outSamples || frameCount <= 0 || outCount <= 0) {
        return false;
    }
    const SampleData* sample = padSamples_[padIndex];
    const int32_t totalFrames = sample->frames;
    if (totalFrames <= 0) return false;
    const int32_t clampedStart = std::max(0, std::min(startFrame, totalFrames - 1));
    const int32_t clampedCount = std::max(1, std::min(frameCount, totalFrames - clampedStart));
    const float* L = sample->left;
    const float* R = sample->right ? sample->right : sample->left;

    if (outCount == 1) {
        outSamples[0] = clampFloat(0.5f * (L[clampedStart] + R[clampedStart]), -1.0f, 1.0f);
        return true;
    }

    const double span = static_cast<double>(clampedCount - 1);
    const double denom = static_cast<double>(outCount - 1);
    for (int32_t i = 0; i < outCount; ++i) {
        const double pos = static_cast<double>(clampedStart) + (static_cast<double>(i) * span) / denom;
        const int32_t idx0 = std::min(totalFrames - 1, static_cast<int32_t>(pos));
        const int32_t idx1 = std::min(totalFrames - 1, idx0 + 1);
        const float frac = static_cast<float>(pos - static_cast<double>(idx0));
        const float s0 = 0.5f * (L[idx0] + R[idx0]);
        const float s1 = 0.5f * (L[idx1] + R[idx1]);
        outSamples[i] = clampFloat(s0 + (s1 - s0) * frac, -1.0f, 1.0f);
    }
    return true;
}

bool AudioEngine::normalizeSample(uint8_t padIndex) noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left) {
        return false;
    }
    const SampleData* oldSample = padSamples_[padIndex];
    int32_t frames = oldSample->frames;
    if (frames <= 0) return false;

    float peak = 0.0f;
    for (int32_t i = 0; i < frames; ++i) {
        float l = std::abs(oldSample->left[i]);
        float r = oldSample->right ? std::abs(oldSample->right[i]) : l;
        if (l > peak) peak = l;
        if (r > peak) peak = r;
    }

    if (peak < 1e-5f) return false;
    float scale = 0.95f / peak;

    auto* newSample = new SampleData();
    newSample->frames = frames;
    newSample->sampleRate = oldSample->sampleRate;
    newSample->isBuiltin = false;
    newSample->left = new float[frames];
    newSample->right = new float[frames];

    for (int32_t i = 0; i < frames; ++i) {
        newSample->left[i] = oldSample->left[i] * scale;
        newSample->right[i] = oldSample->right ? (oldSample->right[i] * scale) : newSample->left[i];
    }

    drainFreeQueue();
    return swapSample(padIndex, newSample);
}

void AudioEngine::performPadSwap(uint8_t padA, uint8_t padB) noexcept {
    if (padA >= NUM_PADS || padB >= NUM_PADS || padA == padB) return;
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        if (voices_[v].active && (voices_[v].padIndex == padA || voices_[v].padIndex == padB)) {
            voices_[v].fastRelease();
        }
    }
    SampleData* tmpSample = padSamples_[padA];
    padSamples_[padA] = padSamples_[padB];
    padSamples_[padB] = tmpSample;

    PadConfig tmpCfg = padConfigs_[padA];
    padConfigs_[padA] = padConfigs_[padB];
    padConfigs_[padB] = tmpCfg;

    auto swapAtomF = [](std::atomic<float>& a, std::atomic<float>& b) noexcept {
        float va = a.load(std::memory_order_relaxed);
        float vb = b.load(std::memory_order_relaxed);
        a.store(vb, std::memory_order_relaxed);
        b.store(va, std::memory_order_relaxed);
    };
    uint8_t ea = padEqParams_[padA].enabled.load(std::memory_order_relaxed);
    uint8_t eb = padEqParams_[padB].enabled.load(std::memory_order_relaxed);
    padEqParams_[padA].enabled.store(eb, std::memory_order_relaxed);
    padEqParams_[padB].enabled.store(ea, std::memory_order_relaxed);
    swapAtomF(padEqParams_[padA].lowFreq, padEqParams_[padB].lowFreq);
    swapAtomF(padEqParams_[padA].lowGainDb, padEqParams_[padB].lowGainDb);
    swapAtomF(padEqParams_[padA].midFreq, padEqParams_[padB].midFreq);
    swapAtomF(padEqParams_[padA].midGainDb, padEqParams_[padB].midGainDb);
    swapAtomF(padEqParams_[padA].midQ, padEqParams_[padB].midQ);
    swapAtomF(padEqParams_[padA].highFreq, padEqParams_[padB].highFreq);
    swapAtomF(padEqParams_[padA].highGainDb, padEqParams_[padB].highGainDb);
    auto swapAtomU8 = [](std::atomic<uint8_t>& a, std::atomic<uint8_t>& b) noexcept {
        uint8_t va = a.load(std::memory_order_relaxed);
        uint8_t vb = b.load(std::memory_order_relaxed);
        a.store(vb, std::memory_order_relaxed);
        b.store(va, std::memory_order_relaxed);
    };
    swapAtomU8(padEqParams_[padA].lowDynamic, padEqParams_[padB].lowDynamic);
    swapAtomF(padEqParams_[padA].lowDynThresholdDb, padEqParams_[padB].lowDynThresholdDb);
    swapAtomF(padEqParams_[padA].lowDynRangeDb, padEqParams_[padB].lowDynRangeDb);
    swapAtomU8(padEqParams_[padA].lowMask, padEqParams_[padB].lowMask);
    swapAtomF(padEqParams_[padA].lowMaskSens, padEqParams_[padB].lowMaskSens);
    swapAtomU8(padEqParams_[padA].midDynamic, padEqParams_[padB].midDynamic);
    swapAtomF(padEqParams_[padA].midDynThresholdDb, padEqParams_[padB].midDynThresholdDb);
    swapAtomF(padEqParams_[padA].midDynRangeDb, padEqParams_[padB].midDynRangeDb);
    swapAtomU8(padEqParams_[padA].midMask, padEqParams_[padB].midMask);
    swapAtomF(padEqParams_[padA].midMaskSens, padEqParams_[padB].midMaskSens);
    swapAtomU8(padEqParams_[padA].highDynamic, padEqParams_[padB].highDynamic);
    swapAtomF(padEqParams_[padA].highDynThresholdDb, padEqParams_[padB].highDynThresholdDb);
    swapAtomF(padEqParams_[padA].highDynRangeDb, padEqParams_[padB].highDynRangeDb);
    swapAtomU8(padEqParams_[padA].highMask, padEqParams_[padB].highMask);
    swapAtomF(padEqParams_[padA].highMaskSens, padEqParams_[padB].highMaskSens);
}

bool AudioEngine::swapPads(uint8_t padA, uint8_t padB) noexcept {
    if (padA >= NUM_PADS || padB >= NUM_PADS || padA == padB) return false;
    if (!isRunning_.load(std::memory_order_acquire)) {
        performPadSwap(padA, padB);
        return true;
    }
    EngineCommand cmd;
    cmd.type = CommandType::SWAP_PADS;
    cmd.padIndex = padA;
    cmd.stepIndex = padB;
    return commandQueue_.push(cmd);
}

bool AudioEngine::copyPad(uint8_t srcIdx, uint8_t dstIdx) noexcept {
    if (srcIdx >= NUM_PADS || dstIdx >= NUM_PADS || srcIdx == dstIdx) return false;
    const SampleData* src = padSamples_[srcIdx];
    if (!src || !src->left || src->frames <= 0) return false;

    auto* copy = new SampleData();
    copy->frames = src->frames;
    copy->sampleRate = src->sampleRate;
    copy->isBuiltin = false;
    copy->left = new float[src->frames];
    copy->right = new float[src->frames];
    std::memcpy(copy->left, src->left, static_cast<size_t>(src->frames) * sizeof(float));
    if (src->right) {
        std::memcpy(copy->right, src->right, static_cast<size_t>(src->frames) * sizeof(float));
    } else {
        std::memcpy(copy->right, src->left, static_cast<size_t>(src->frames) * sizeof(float));
    }

    drainFreeQueue();
    if (!swapSample(dstIdx, copy)) {
        delete[] copy->left;
        delete[] copy->right;
        delete copy;
        return false;
    }
    setPadParam(dstIdx, PAD_PARAM_MODE, static_cast<float>(padConfigs_[srcIdx].mode));
    setPadParam(dstIdx, PAD_PARAM_PITCH, padConfigs_[srcIdx].pitchSemitones);
    setPadParam(dstIdx, PAD_PARAM_GAIN, padConfigs_[srcIdx].gain);
    setPadParam(dstIdx, PAD_PARAM_PAN, padConfigs_[srcIdx].pan);
    setPadParam(dstIdx, PAD_PARAM_ATTACK, padConfigs_[srcIdx].attackMs);
    setPadParam(dstIdx, PAD_PARAM_RELEASE, padConfigs_[srcIdx].releaseMs);
    setPadParam(dstIdx, PAD_PARAM_CHOKE, static_cast<float>(padConfigs_[srcIdx].chokeGroup));
    setPadParam(dstIdx, PAD_PARAM_MIXER_CH, static_cast<float>(padConfigs_[srcIdx].mixerChannel));
    setPadParam(dstIdx, PAD_PARAM_STRETCH_EN, padConfigs_[srcIdx].stretchEnabled ? 1.0f : 0.0f);
    setPadParam(dstIdx, PAD_PARAM_STRETCH_BEATS, padConfigs_[srcIdx].stretchBeats);
    return true;
}

bool AudioEngine::mergePads(uint8_t srcIdx, uint8_t dstIdx) noexcept {
    if (srcIdx >= NUM_PADS || dstIdx >= NUM_PADS || srcIdx == dstIdx) return false;
    const SampleData* src = padSamples_[srcIdx];
    const SampleData* dst = padSamples_[dstIdx];
    if (!src || !src->left || src->frames <= 0) return false;
    if (!dst || !dst->left || dst->frames <= 0) {
        return copyPad(srcIdx, dstIdx);
    }

    const int32_t outSr = std::max(8000, dst->sampleRate > 0 ? dst->sampleRate : 48000);
    auto computePadLenAndMix = [outSr](const SampleData* s, const PadConfig& cfg, std::vector<float>& outL, std::vector<float>& outR) {
        int32_t sf = std::max(0, std::min(cfg.startFrame, s->frames - 1));
        int32_t ef = (cfg.endFrame > sf && cfg.endFrame <= s->frames) ? cfg.endFrame : s->frames;
        int32_t trimFrames = std::max(1, ef - sf);
        double ratio = std::pow(2.0, static_cast<double>(cfg.pitchSemitones) / 12.0)
                     * (static_cast<double>(std::max(8000, s->sampleRate)) / static_cast<double>(outSr));
        int32_t outFrames = std::max(1, static_cast<int32_t>(std::ceil(static_cast<double>(trimFrames) / std::max(0.05, ratio))));
        outFrames = std::min(outFrames, outSr * 60); // safety cap 60s
        outL.assign(outFrames, 0.0f);
        outR.assign(outFrames, 0.0f);

        float panRad = (clampFloat(cfg.pan, -1.0f, 1.0f) + 1.0f) * (0.25f * kPi);
        float gL = std::cos(panRad) * clampFloat(cfg.gain, 0.0f, 2.0f) * 1.41421356f;
        float gR = std::sin(panRad) * clampFloat(cfg.gain, 0.0f, 2.0f) * 1.41421356f;
        const float* sL = s->left;
        const float* sR = s->right ? s->right : s->left;

        for (int32_t i = 0; i < outFrames; ++i) {
            double pos = static_cast<double>(sf) + static_cast<double>(i) * ratio;
            int32_t i0 = static_cast<int32_t>(pos);
            if (i0 >= ef - 1) break;
            float frac = static_cast<float>(pos - static_cast<double>(i0));
            float l = sL[i0] + (sL[i0 + 1] - sL[i0]) * frac;
            float r = sR[i0] + (sR[i0 + 1] - sR[i0]) * frac;
            outL[i] = l * gL;
            outR[i] = r * gR;
        }
    };

    std::vector<float> srcL, srcR, dstL, dstR;
    computePadLenAndMix(src, padConfigs_[srcIdx], srcL, srcR);
    computePadLenAndMix(dst, padConfigs_[dstIdx], dstL, dstR);

    int32_t mergedFrames = std::max(static_cast<int32_t>(srcL.size()), static_cast<int32_t>(dstL.size()));
    if (mergedFrames <= 0) return false;

    auto* merged = new SampleData();
    merged->frames = mergedFrames;
    merged->sampleRate = outSr;
    merged->isBuiltin = false;
    merged->left = new float[mergedFrames];
    merged->right = new float[mergedFrames];

    float peak = 0.0f;
    for (int32_t i = 0; i < mergedFrames; ++i) {
        float l = (i < static_cast<int32_t>(dstL.size()) ? dstL[i] : 0.0f) +
                  (i < static_cast<int32_t>(srcL.size()) ? srcL[i] : 0.0f);
        float r = (i < static_cast<int32_t>(dstR.size()) ? dstR[i] : 0.0f) +
                  (i < static_cast<int32_t>(srcR.size()) ? srcR[i] : 0.0f);
        if (!std::isfinite(l)) l = 0.0f;
        if (!std::isfinite(r)) r = 0.0f;
        merged->left[i] = l;
        merged->right[i] = r;
        peak = std::max(peak, std::max(std::abs(l), std::abs(r)));
    }
    if (peak > 0.96f) {
        float normScale = 0.96f / peak;
        for (int32_t i = 0; i < mergedFrames; ++i) {
            merged->left[i] *= normScale;
            merged->right[i] *= normScale;
        }
    }

    drainFreeQueue();
    if (!swapSample(dstIdx, merged)) {
        delete[] merged->left;
        delete[] merged->right;
        delete merged;
        return false;
    }
    setPadParam(dstIdx, PAD_PARAM_PITCH, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_GAIN, 0.9f);
    setPadParam(dstIdx, PAD_PARAM_PAN, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_START_FRAME, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_END_FRAME, static_cast<float>(mergedFrames));
    return true;
}

bool AudioEngine::appendPadToEnd(uint8_t srcIdx, uint8_t dstIdx) noexcept {
    if (srcIdx >= NUM_PADS || dstIdx >= NUM_PADS || srcIdx == dstIdx) return false;
    const SampleData* src = padSamples_[srcIdx];
    const SampleData* dst = padSamples_[dstIdx];
    if (!src || !src->left || src->frames <= 0) return false;
    if (!dst || !dst->left || dst->frames <= 0) {
        return copyPad(srcIdx, dstIdx);
    }

    const int32_t outSr = std::max(8000, dst->sampleRate > 0 ? dst->sampleRate : 48000);
    auto renderPadTrimmed = [outSr](const SampleData* s, const PadConfig& cfg, std::vector<float>& outL, std::vector<float>& outR) {
        int32_t sf = std::max(0, std::min(cfg.startFrame, s->frames - 1));
        int32_t ef = (cfg.endFrame > sf && cfg.endFrame <= s->frames) ? cfg.endFrame : s->frames;
        int32_t trimFrames = std::max(1, ef - sf);
        double ratio = std::pow(2.0, static_cast<double>(cfg.pitchSemitones) / 12.0)
                     * (static_cast<double>(std::max(8000, s->sampleRate)) / static_cast<double>(outSr));
        int32_t outFrames = std::max(1, static_cast<int32_t>(std::ceil(static_cast<double>(trimFrames) / std::max(0.05, ratio))));
        outFrames = std::min(outFrames, outSr * 60); // safety cap 60s per pad
        outL.assign(outFrames, 0.0f);
        outR.assign(outFrames, 0.0f);

        float panRad = (clampFloat(cfg.pan, -1.0f, 1.0f) + 1.0f) * (0.25f * kPi);
        float gL = std::cos(panRad) * clampFloat(cfg.gain, 0.0f, 2.0f) * 1.41421356f;
        float gR = std::sin(panRad) * clampFloat(cfg.gain, 0.0f, 2.0f) * 1.41421356f;
        const float* sL = s->left;
        const float* sR = s->right ? s->right : s->left;

        for (int32_t i = 0; i < outFrames; ++i) {
            double pos = static_cast<double>(sf) + static_cast<double>(i) * ratio;
            int32_t i0 = static_cast<int32_t>(pos);
            if (i0 >= ef - 1) break;
            float frac = static_cast<float>(pos - static_cast<double>(i0));
            float l = (sL[i0] + (sL[i0 + 1] - sL[i0]) * frac) * gL;
            float r = (sR[i0] + (sR[i0 + 1] - sR[i0]) * frac) * gR;
            outL[i] = std::isfinite(l) ? l : 0.0f;
            outR[i] = std::isfinite(r) ? r : 0.0f;
        }
    };

    std::vector<float> dstL, dstR, srcL, srcR;
    renderPadTrimmed(dst, padConfigs_[dstIdx], dstL, dstR);
    renderPadTrimmed(src, padConfigs_[srcIdx], srcL, srcR);

    const int64_t totalRaw = static_cast<int64_t>(dstL.size()) + static_cast<int64_t>(srcL.size());
    const int32_t totalFrames = static_cast<int32_t>(std::min<int64_t>(totalRaw, static_cast<int64_t>(outSr) * 120));
    if (totalFrames <= 0) return false;

    auto* appended = new SampleData();
    appended->frames = totalFrames;
    appended->sampleRate = outSr;
    appended->isBuiltin = false;
    appended->left = new float[totalFrames];
    appended->right = new float[totalFrames];

    const int32_t dstCount = std::min<int32_t>(static_cast<int32_t>(dstL.size()), totalFrames);
    const int32_t srcCount = std::min<int32_t>(static_cast<int32_t>(srcL.size()), totalFrames - dstCount);
    float peak = 0.0f;
    for (int32_t i = 0; i < dstCount; ++i) {
        appended->left[i] = dstL[i];
        appended->right[i] = dstR[i];
        peak = std::max(peak, std::max(std::abs(dstL[i]), std::abs(dstR[i])));
    }
    for (int32_t i = 0; i < srcCount; ++i) {
        appended->left[dstCount + i] = srcL[i];
        appended->right[dstCount + i] = srcR[i];
        peak = std::max(peak, std::max(std::abs(srcL[i]), std::abs(srcR[i])));
    }
    if (peak > 0.96f) {
        float normScale = 0.96f / peak;
        for (int32_t i = 0; i < totalFrames; ++i) {
            appended->left[i] *= normScale;
            appended->right[i] *= normScale;
        }
    }

    drainFreeQueue();
    if (!swapSample(dstIdx, appended)) {
        delete[] appended->left;
        delete[] appended->right;
        delete appended;
        return false;
    }
    setPadParam(dstIdx, PAD_PARAM_PITCH, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_GAIN, 0.9f);
    setPadParam(dstIdx, PAD_PARAM_PAN, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_START_FRAME, 0.0f);
    setPadParam(dstIdx, PAD_PARAM_END_FRAME, static_cast<float>(totalFrames));
    return true;
}

bool AudioEngine::reverseSample(uint8_t padIndex) noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left) {
        return false;
    }
    const SampleData* oldSample = padSamples_[padIndex];
    int32_t frames = oldSample->frames;
    if (frames <= 0) return false;

    auto* newSample = new SampleData();
    newSample->frames = frames;
    newSample->sampleRate = oldSample->sampleRate;
    newSample->isBuiltin = false;
    newSample->left = new float[frames];
    newSample->right = new float[frames];

    for (int32_t i = 0; i < frames; ++i) {
        int32_t src = frames - 1 - i;
        newSample->left[i] = oldSample->left[src];
        newSample->right[i] = oldSample->right ? oldSample->right[src] : newSample->left[i];
    }

    drainFreeQueue();
    return swapSample(padIndex, newSample);
}

bool AudioEngine::fadeSample(uint8_t padIndex, bool isFadeIn, int32_t fadeFrames) noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left) {
        return false;
    }
    const SampleData* oldSample = padSamples_[padIndex];
    int32_t frames = oldSample->frames;
    if (frames <= 0) return false;

    int32_t nFade = std::min(fadeFrames, frames);
    if (nFade <= 0) nFade = std::min(frames, 2400);

    auto* newSample = new SampleData();
    newSample->frames = frames;
    newSample->sampleRate = oldSample->sampleRate;
    newSample->isBuiltin = false;
    newSample->left = new float[frames];
    newSample->right = new float[frames];

    for (int32_t i = 0; i < frames; ++i) {
        float mult = 1.0f;
        if (isFadeIn && i < nFade) {
            mult = static_cast<float>(i) / static_cast<float>(nFade);
        } else if (!isFadeIn && i >= (frames - nFade)) {
            mult = static_cast<float>(frames - 1 - i) / static_cast<float>(nFade);
        }
        newSample->left[i] = oldSample->left[i] * mult;
        newSample->right[i] = oldSample->right ? (oldSample->right[i] * mult) : newSample->left[i];
    }

    drainFreeQueue();
    return swapSample(padIndex, newSample);
}

bool AudioEngine::savePadToWav(uint8_t padIndex, const char* filePath) const noexcept {
    if (padIndex >= NUM_PADS || !padSamples_[padIndex] || !padSamples_[padIndex]->left) {
        return false;
    }
    const SampleData* sample = padSamples_[padIndex];
    int32_t frames = sample->frames;
    int32_t sampleRate = sample->sampleRate;
    if (frames <= 0 || !filePath) return false;

    FILE* fp = fopen(filePath, "wb");
    if (!fp) return false;

    int32_t channels = 2;
    int32_t bytesPerSample = 2; // 16-bit PCM
    int32_t dataSize = frames * channels * bytesPerSample;
    int32_t fileSize = 44 + dataSize;

    // 1. RIFF Header
    fwrite("RIFF", 1, 4, fp);
    int32_t chunkSize = fileSize - 8;
    fwrite(&chunkSize, 4, 1, fp);
    fwrite("WAVE", 1, 4, fp);

    // 2. fmt chunk
    fwrite("fmt ", 1, 4, fp);
    int32_t subchunk1Size = 16;
    fwrite(&subchunk1Size, 4, 1, fp);
    int16_t audioFormat = 1; // PCM
    fwrite(&audioFormat, 2, 1, fp);
    int16_t numChannels = static_cast<int16_t>(channels);
    fwrite(&numChannels, 2, 1, fp);
    fwrite(&sampleRate, 4, 1, fp);
    int32_t byteRate = sampleRate * channels * bytesPerSample;
    fwrite(&byteRate, 4, 1, fp);
    int16_t blockAlign = static_cast<int16_t>(channels * bytesPerSample);
    fwrite(&blockAlign, 2, 1, fp);
    int16_t bitsPerSample = 16;
    fwrite(&bitsPerSample, 2, 1, fp);

    // 3. data chunk
    fwrite("data", 1, 4, fp);
    fwrite(&dataSize, 4, 1, fp);

    const float* L = sample->left;
    const float* R = sample->right ? sample->right : sample->left;

    // Stream chunked write
    constexpr size_t CHUNK_FRAMES = 1024;
    int16_t pcmBuf[CHUNK_FRAMES * 2];

    for (int32_t f = 0; f < frames; f += CHUNK_FRAMES) {
        int32_t chunk = std::min(static_cast<int32_t>(CHUNK_FRAMES), frames - f);
        for (int32_t i = 0; i < chunk; ++i) {
            float valL = std::max(-1.0f, std::min(1.0f, L[f + i]));
            float valR = std::max(-1.0f, std::min(1.0f, R[f + i]));
            pcmBuf[i * 2]     = static_cast<int16_t>(valL * 32767.0f);
            pcmBuf[i * 2 + 1] = static_cast<int16_t>(valR * 32767.0f);
        }
        fwrite(pcmBuf, sizeof(int16_t), chunk * 2, fp);
    }

    fclose(fp);
    return true;
}

void AudioEngine::initDefaultPattern() noexcept {
    auto setTickAtomic = [this](size_t p, size_t tick, uint8_t act, float vel, float shift = 0.0f, uint8_t dur = 2) {
        pattern_[p][tick].active.store(act, std::memory_order_relaxed);
        pattern_[p][tick].velocity.store(vel, std::memory_order_relaxed);
        pattern_[p][tick].shift.store(shift, std::memory_order_relaxed);
        pattern_[p][tick].durationTicks.store(dur, std::memory_order_relaxed);
    };

    for (size_t p = 0; p < NUM_PADS; ++p) {
        for (size_t t = 0; t < MAX_TICKS; ++t) {
            setTickAtomic(p, t, 0, 1.0f, 0.0f, 2);
        }
    }

    // Default preset 0: Groovy 8-Bit Electro Boom-Bap (16th steps mapped to even 32nd ticks s*2)
    setTickAtomic(0, 0 * 2, 1, 1.0f);
    setTickAtomic(0, 6 * 2, 1, 0.85f);
    setTickAtomic(0, 8 * 2, 1, 0.95f);
    setTickAtomic(0, 10 * 2, 1, 0.80f);
    setTickAtomic(0, 14 * 2, 1, 0.90f);

    setTickAtomic(1, 4 * 2, 1, 1.0f);
    setTickAtomic(1, 12 * 2, 1, 1.0f);

    for (size_t s = 0; s < 16; s += 2) {
        setTickAtomic(2, s * 2, 1, (s % 4 == 0) ? 0.75f : 0.60f);
    }

    setTickAtomic(3, 14 * 2, 1, 0.85f);

    patternVersion_.fetch_add(1, std::memory_order_relaxed);
}

void AudioEngine::clearScheduledTriggers() noexcept {
    for (size_t i = 0; i < MAX_SCHEDULED_TRIGGERS; ++i) {
        scheduledTriggers_[i].used = false;
    }
    scheduledTriggers_.reset();
}

void AudioEngine::triggerPadImmediate(uint8_t pad, float velocity, int32_t gateHoldFrames, float pitchOffset) noexcept {
    const PadConfig& config = padConfigs_[pad];
    if (synfonexBank_.isPadEnabled(pad)) {
        synfonexBank_.triggerVoice(pad, config.chokeGroup, velocity, config.pitchSemitones + pitchOffset, ++voiceAgeCounter_);
        return;
    }
    const SampleData* sample = padSamples_[pad];
    if (!sample || sample->frames <= 0) return;

    if (config.chokeGroup >= 0) {
        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
            if (voices_[v].active && voices_[v].chokeGroup == config.chokeGroup) {
                voices_[v].fastRelease();
                activeGateFrames_[v] = 0;
            }
        }
    }

    int32_t bestVoice = -1;
    uint64_t oldestAge = UINT64_MAX;
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        if (!voices_[v].active) {
            bestVoice = static_cast<int32_t>(v);
            break;
        }
        if (voices_[v].age < oldestAge) {
            oldestAge = voices_[v].age;
            bestVoice = static_cast<int32_t>(v);
        }
    }

    if (bestVoice >= 0) {
        voices_[bestVoice].trigger(
            pad,
            config,
            sample,
            velocity,
            static_cast<float>(sampleRate_),
            ++voiceAgeCounter_,
            pitchOffset
        );
        activeGateFrames_[bestVoice] = (gateHoldFrames > 0) ? gateHoldFrames : 0;
    }
}

void AudioEngine::scheduleTickBoundary(int32_t tickIndex, double baseStep16Frames, float curSwing, int32_t totalTicks) noexcept {
    if (totalTicks <= 0 || tickIndex < 0 || tickIndex >= static_cast<int32_t>(MAX_TICKS)) return;

    int32_t step16 = tickIndex / 2;
    double curStep16Len = (step16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                            : (baseStep16Frames * (1.0 - curSwing));
    double tickLen = std::max(1.0, curStep16Len * 0.5);

    auto enqueueTrigger = [this](uint8_t pad, float vel, int32_t delayFrames, int32_t gateHold, float pitchOffset) {
        if (delayFrames <= 0) {
            triggerPadImmediate(pad, vel, gateHold, pitchOffset);
            return;
        }
        const size_t slot = scheduledTriggers_.acquireIndex();
        if (slot < MAX_SCHEDULED_TRIGGERS) {
            auto& trig = scheduledTriggers_[slot];
            trig.used = true;
            trig.pad = pad;
            trig.velocity = vel;
            trig.delayFrames = delayFrames;
            trig.gateHoldFrames = gateHold;
            trig.pitchOffset = pitchOffset;
            return;
        }
        // Fallback if queue full: fire immediately rather than drop note
        triggerPadImmediate(pad, vel, gateHold, pitchOffset);
    };

    int32_t nextTick = (tickIndex + 1) % totalTicks;

    for (uint8_t p = 0; p < NUM_PADS; ++p) {
        // 1. Notes on current tick with shift >= 0 (on-time or delayed FL-style)
        if (pattern_[p][tickIndex].active.load(std::memory_order_relaxed)) {
            if (consumeRecSuppression(p, tickIndex, totalRenderedFrames_)) {
                // Skip one-shot replay of a note just recorded live while pressing this pad (Koala behavior!)
            } else {
                float sh = clampFloat(pattern_[p][tickIndex].shift.load(std::memory_order_relaxed), -0.50f, 0.75f);
                if (sh >= 0.0f) {
                    float vel = pattern_[p][tickIndex].velocity.load(std::memory_order_relaxed);
                    uint16_t durTicks = std::max<uint16_t>(1, pattern_[p][tickIndex].durationTicks.load(std::memory_order_relaxed));
                    float pitchOff = pattern_[p][tickIndex].pitchOffset.load(std::memory_order_relaxed);
                    int32_t delay = static_cast<int32_t>(std::llround(static_cast<double>(sh) * curStep16Len));
                    int32_t gateHold = (padConfigs_[p].mode == PlayMode::Gate || padConfigs_[p].mode == PlayMode::Loop)
                        ? std::max(64, static_cast<int32_t>(std::llround(static_cast<double>(durTicks) * (baseStep16Frames * 0.5))))
                        : 0;
                    enqueueTrigger(p, vel, delay, gateHold, pitchOff);
                }
            }
        }

        // 2. Lookahead next tick for notes with shift < 0 (rushed / advanced FL-style)
        if (pattern_[p][nextTick].active.load(std::memory_order_relaxed)) {
            if (consumeRecSuppression(p, nextTick, totalRenderedFrames_)) {
                // One-shot suppression consumed cleanly
            } else {
                float shNext = clampFloat(pattern_[p][nextTick].shift.load(std::memory_order_relaxed), -0.50f, 0.75f);
                if (shNext < 0.0f) {
                    int32_t nextStep16 = nextTick / 2;
                    double nextStep16Len = (nextStep16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                                 : (baseStep16Frames * (1.0 - curSwing));
                    float vel = pattern_[p][nextTick].velocity.load(std::memory_order_relaxed);
                    uint16_t durTicks = std::max<uint16_t>(1, pattern_[p][nextTick].durationTicks.load(std::memory_order_relaxed));
                    float pitchOff = pattern_[p][nextTick].pitchOffset.load(std::memory_order_relaxed);
                    int32_t delay = std::max(0, static_cast<int32_t>(std::llround(tickLen + static_cast<double>(shNext) * nextStep16Len)));
                    int32_t gateHold = (padConfigs_[p].mode == PlayMode::Gate || padConfigs_[p].mode == PlayMode::Loop)
                        ? std::max(64, static_cast<int32_t>(std::llround(static_cast<double>(durTicks) * (baseStep16Frames * 0.5))))
                        : 0;
                    enqueueTrigger(p, vel, delay, gateHold, pitchOff);
                }
            }
        }
    }

    // 3. Polyphonic / melodic piano-roll note pool (with one-shot live-record suppression!)
    for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
        if (melodicNotes_[m].active.load(std::memory_order_relaxed) == 0) continue;
        uint8_t p = melodicNotes_[m].pad.load(std::memory_order_relaxed) % NUM_PADS;
        uint16_t t = melodicNotes_[m].tick.load(std::memory_order_relaxed);
        float sh = clampFloat(melodicNotes_[m].shift.load(std::memory_order_relaxed), -0.50f, 0.75f);
        if (t == static_cast<uint16_t>(tickIndex) && sh >= 0.0f) {
            if (totalRenderedFrames_ < suppressMelodicUntilFrame_[m]) {
                suppressMelodicUntilFrame_[m] = 0;
                continue;
            }
            float vel = melodicNotes_[m].velocity.load(std::memory_order_relaxed);
            uint16_t durTicks = std::max<uint16_t>(1, melodicNotes_[m].durationTicks.load(std::memory_order_relaxed));
            float pitchOff = melodicNotes_[m].pitchOffset.load(std::memory_order_relaxed);
            int32_t delay = static_cast<int32_t>(std::llround(static_cast<double>(sh) * curStep16Len));
            int32_t gateHold = (padConfigs_[p].mode == PlayMode::Gate || padConfigs_[p].mode == PlayMode::Loop)
                ? std::max(64, static_cast<int32_t>(std::llround(static_cast<double>(durTicks) * (baseStep16Frames * 0.5))))
                : 0;
            enqueueTrigger(p, vel, delay, gateHold, pitchOff);
        } else if (t == static_cast<uint16_t>(nextTick) && sh < 0.0f) {
            if (totalRenderedFrames_ < suppressMelodicUntilFrame_[m]) {
                suppressMelodicUntilFrame_[m] = 0;
                continue;
            }
            int32_t nextStep16 = nextTick / 2;
            double nextStep16Len = (nextStep16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                         : (baseStep16Frames * (1.0 - curSwing));
            float vel = melodicNotes_[m].velocity.load(std::memory_order_relaxed);
            uint16_t durTicks = std::max<uint16_t>(1, melodicNotes_[m].durationTicks.load(std::memory_order_relaxed));
            float pitchOff = melodicNotes_[m].pitchOffset.load(std::memory_order_relaxed);
            int32_t delay = std::max(0, static_cast<int32_t>(std::llround(tickLen + static_cast<double>(sh) * nextStep16Len)));
            int32_t gateHold = (padConfigs_[p].mode == PlayMode::Gate || padConfigs_[p].mode == PlayMode::Loop)
                ? std::max(64, static_cast<int32_t>(std::llround(static_cast<double>(durTicks) * (baseStep16Frames * 0.5))))
                : 0;
            enqueueTrigger(p, vel, delay, gateHold, pitchOff);
        }
    }

    // Metronome click on quarter-note downbeats (every 4 16th steps = 8 32nd ticks)
    if (metronomeEnabled_.load(std::memory_order_relaxed) && (tickIndex % 8 == 0)) {
        bool isDownbeat = (tickIndex % 32 == 0);
        float freq = isDownbeat ? 1760.0f : 880.0f;
        metronomePhase_ = 0.0f;
        metronomePhaseInc_ = 2.0f * 3.14159265359f * freq / static_cast<float>(sampleRate_);
        metronomeAmp_ = isDownbeat ? 0.80f : 0.50f;
        metronomeDecay_ = std::exp(-1.0f / (0.012f * static_cast<float>(sampleRate_))); // 12ms decay
    }
}

void AudioEngine::renderMetronome(float* buffer, int32_t frames) noexcept {
    if (metronomeAmp_ < 0.0005f) return;
    for (int32_t i = 0; i < frames; ++i) {
        float click = std::sin(metronomePhase_) * metronomeAmp_;
        metronomePhase_ += metronomePhaseInc_;
        if (metronomePhase_ > 2.0f * 3.14159265359f) {
            metronomePhase_ -= 2.0f * 3.14159265359f;
        }
        metronomeAmp_ *= metronomeDecay_;
        buffer[i * 2]     += click;
        buffer[i * 2 + 1] += click;
        if (metronomeAmp_ < 0.0005f) {
            metronomeAmp_ = 0.0f;
            break;
        }
    }
}

bool AudioEngine::setPlaying(bool play) noexcept {
    if (play) {
        currentPlayheadStep_.store(0, std::memory_order_relaxed);
        currentPlayheadFloat_.store(0.0f, std::memory_order_relaxed);
        // Reset wasPlaying_ state will happen cleanly on the audio thread when renderAudioChunk sees playing && !wasPlaying_
        if (isPlaying_.load(std::memory_order_relaxed)) {
            // Force restart from beat 1 if already playing
            isPlaying_.store(false, std::memory_order_release);
        }
        isPlaying_.store(true, std::memory_order_release);
    } else {
        isPlaying_.store(false, std::memory_order_release);
        isRecording_.store(false, std::memory_order_relaxed);
        currentPlayheadStep_.store(0, std::memory_order_relaxed);
        currentPlayheadFloat_.store(0.0f, std::memory_order_relaxed);
    }
    return true;
}

bool AudioEngine::setRecording(bool rec) noexcept {
    isRecording_.store(rec, std::memory_order_relaxed);
    if (rec && !isPlaying_.load(std::memory_order_relaxed)) {
        setPlaying(true);
    }
    return true;
}

bool AudioEngine::setBpm(float bpm) noexcept {
    float clamped = std::max(40.0f, std::min(300.0f, bpm));
    bpm_.store(clamped, std::memory_order_relaxed);
    params_[PARAM_TEMPO].store(clamped, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::setSwing(float swing) noexcept {
    float clamped = std::max(0.0f, std::min(0.75f, swing));
    swing_.store(clamped, std::memory_order_relaxed);
    params_[PARAM_SWING].store(clamped, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::setPatternLength(int32_t length) noexcept {
    int32_t valid = (length >= 1 && length <= static_cast<int32_t>(MAX_STEPS)) ? length : 16;
    patternLength_.store(valid, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::setStep(uint8_t pad, uint8_t step, bool active, float velocity) noexcept {
    // uint8_t step is always in [0, 255] == [0, MAX_STEPS - 1].
    if (pad >= NUM_PADS) return false;
    uint16_t tick = static_cast<uint16_t>(step) * 2;
    pattern_[pad][tick].active.store(active ? 1 : 0, std::memory_order_relaxed);
    pattern_[pad][tick].velocity.store(std::max(0.01f, std::min(1.0f, velocity)), std::memory_order_relaxed);
    if (!active) {
        pattern_[pad][tick].shift.store(0.0f, std::memory_order_relaxed);
        pattern_[pad][tick].durationTicks.store(2, std::memory_order_relaxed);
    }
    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::setStepExtended(uint8_t pad, uint16_t tick, bool active, float velocity, float shift, uint16_t durationTicks) noexcept {
    if (pad >= NUM_PADS || tick >= MAX_TICKS) return false;
    pattern_[pad][tick].active.store(active ? 1 : 0, std::memory_order_relaxed);
    pattern_[pad][tick].velocity.store(std::max(0.01f, std::min(1.0f, velocity)), std::memory_order_relaxed);
    pattern_[pad][tick].shift.store(clampFloat(shift, -0.50f, 0.75f), std::memory_order_relaxed);
    pattern_[pad][tick].durationTicks.store(static_cast<uint16_t>(std::max<int>(1, std::min<int>(MAX_TICKS, durationTicks))), std::memory_order_relaxed);
    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::setStepShift(uint8_t pad, uint16_t tick, float shift) noexcept {
    if (pad >= NUM_PADS || tick >= MAX_TICKS) return false;
    pattern_[pad][tick].shift.store(clampFloat(shift, -0.50f, 0.75f), std::memory_order_relaxed);
    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getStep(uint8_t pad, uint8_t step, bool& outActive, float& outVelocity) const noexcept {
    // uint8_t step is always in [0, 255] == [0, MAX_STEPS - 1].
    if (pad >= NUM_PADS) {
        outActive = false;
        outVelocity = 0.0f;
        return false;
    }
    uint16_t tick = static_cast<uint16_t>(step) * 2;
    outActive = (pattern_[pad][tick].active.load(std::memory_order_relaxed) != 0);
    outVelocity = pattern_[pad][tick].velocity.load(std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getTick(uint8_t pad, uint16_t tick, bool& outActive, float& outVelocity, float& outShift, uint16_t& outDurTicks) const noexcept {
    if (pad >= NUM_PADS || tick >= MAX_TICKS) {
        outActive = false;
        outVelocity = 0.0f;
        outShift = 0.0f;
        outDurTicks = 2;
        return false;
    }
    outActive = (pattern_[pad][tick].active.load(std::memory_order_relaxed) != 0);
    outVelocity = pattern_[pad][tick].velocity.load(std::memory_order_relaxed);
    outShift = pattern_[pad][tick].shift.load(std::memory_order_relaxed);
    outDurTicks = pattern_[pad][tick].durationTicks.load(std::memory_order_relaxed);
    return true;
}

float AudioEngine::getStepShift(uint8_t pad, uint16_t tick) const noexcept {
    if (pad >= NUM_PADS || tick >= MAX_TICKS) return 0.0f;
    return pattern_[pad][tick].shift.load(std::memory_order_relaxed);
}

uint16_t AudioEngine::getStepDurationTicks(uint8_t pad, uint16_t tick) const noexcept {
    if (pad >= NUM_PADS || tick >= MAX_TICKS) return 2;
    return pattern_[pad][tick].durationTicks.load(std::memory_order_relaxed);
}

bool AudioEngine::applyPatternSnapshot(
    int32_t lengthSteps,
    int32_t count,
    const int32_t* pads,
    const int32_t* ticks,
    const float* velocities,
    const float* shifts,
    const int32_t* durationTicks,
    const float* pitchOffsets) noexcept {
    int32_t validLen = (lengthSteps >= 1 && lengthSteps <= static_cast<int32_t>(MAX_STEPS)) ? lengthSteps : 16;
    patternLength_.store(validLen, std::memory_order_relaxed);

    for (size_t p = 0; p < NUM_PADS; ++p) {
        for (size_t t = 0; t < MAX_TICKS; ++t) {
            pattern_[p][t].active.store(0, std::memory_order_relaxed);
            pattern_[p][t].velocity.store(1.0f, std::memory_order_relaxed);
            pattern_[p][t].shift.store(0.0f, std::memory_order_relaxed);
            pattern_[p][t].durationTicks.store(2, std::memory_order_relaxed);
            pattern_[p][t].pitchOffset.store(0.0f, std::memory_order_relaxed);
        }
    }
    for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
        melodicNotes_[m].active.store(0, std::memory_order_relaxed);
    }

    size_t melodicIdx = 0;
    if (count > 0 && pads && ticks && velocities && shifts && durationTicks) {
        for (int32_t i = 0; i < count; ++i) {
            int32_t p = pads[i];
            int32_t t = ticks[i];
            float pitchOff = pitchOffsets ? clampFloat(pitchOffsets[i], -36.0f, 36.0f) : 0.0f;
            if (p >= 0 && p < static_cast<int32_t>(NUM_PADS) && t >= 0 && t < static_cast<int32_t>(MAX_TICKS)) {
                if (pattern_[p][t].active.load(std::memory_order_relaxed) == 0 && std::abs(pitchOff) < 0.01f) {
                    pattern_[p][t].active.store(1, std::memory_order_relaxed);
                    pattern_[p][t].velocity.store(clampFloat(velocities[i], 0.01f, 1.0f), std::memory_order_relaxed);
                    pattern_[p][t].shift.store(clampFloat(shifts[i], -0.50f, 0.75f), std::memory_order_relaxed);
                    pattern_[p][t].durationTicks.store(static_cast<uint16_t>(std::max<int32_t>(1, std::min<int32_t>(MAX_TICKS, durationTicks[i]))), std::memory_order_relaxed);
                    pattern_[p][t].pitchOffset.store(0.0f, std::memory_order_relaxed);
                } else if (melodicIdx < MAX_MELODIC_NOTES) {
                    melodicNotes_[melodicIdx].pad.store(static_cast<uint8_t>(p), std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].tick.store(static_cast<uint16_t>(t), std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].velocity.store(clampFloat(velocities[i], 0.01f, 1.0f), std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].shift.store(clampFloat(shifts[i], -0.50f, 0.75f), std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].durationTicks.store(static_cast<uint16_t>(std::max<int32_t>(1, std::min<int32_t>(MAX_TICKS, durationTicks[i]))), std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].pitchOffset.store(pitchOff, std::memory_order_relaxed);
                    melodicNotes_[melodicIdx].active.store(1, std::memory_order_relaxed);
                    melodicIdx++;
                }
            }
        }
    }

    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::getMelodicNote(size_t slotIndex, uint8_t& outPad, uint16_t& outTick, float& outVel, float& outShift, uint16_t& outDur, float& outPitch) const noexcept {
    if (slotIndex >= MAX_MELODIC_NOTES) return false;
    if (melodicNotes_[slotIndex].active.load(std::memory_order_relaxed) == 0) return false;
    outPad = melodicNotes_[slotIndex].pad.load(std::memory_order_relaxed);
    outTick = melodicNotes_[slotIndex].tick.load(std::memory_order_relaxed);
    outVel = melodicNotes_[slotIndex].velocity.load(std::memory_order_relaxed);
    outShift = melodicNotes_[slotIndex].shift.load(std::memory_order_relaxed);
    outDur = melodicNotes_[slotIndex].durationTicks.load(std::memory_order_relaxed);
    outPitch = melodicNotes_[slotIndex].pitchOffset.load(std::memory_order_relaxed);
    return true;
}

bool AudioEngine::clearPattern() noexcept {
    for (size_t p = 0; p < NUM_PADS; ++p) {
        for (size_t t = 0; t < MAX_TICKS; ++t) {
            pattern_[p][t].active.store(0, std::memory_order_relaxed);
            pattern_[p][t].velocity.store(1.0f, std::memory_order_relaxed);
            pattern_[p][t].shift.store(0.0f, std::memory_order_relaxed);
            pattern_[p][t].durationTicks.store(2, std::memory_order_relaxed);
            pattern_[p][t].pitchOffset.store(0.0f, std::memory_order_relaxed);
        }
    }
    for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
        melodicNotes_[m].active.store(0, std::memory_order_relaxed);
    }
    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::clearPadPattern(uint8_t pad) noexcept {
    if (pad >= NUM_PADS) return false;
    for (size_t t = 0; t < MAX_TICKS; ++t) {
        pattern_[pad][t].active.store(0, std::memory_order_relaxed);
        pattern_[pad][t].velocity.store(1.0f, std::memory_order_relaxed);
        pattern_[pad][t].shift.store(0.0f, std::memory_order_relaxed);
        pattern_[pad][t].durationTicks.store(2, std::memory_order_relaxed);
        pattern_[pad][t].pitchOffset.store(0.0f, std::memory_order_relaxed);
    }
    for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
        if (melodicNotes_[m].active.load(std::memory_order_relaxed) != 0 &&
            melodicNotes_[m].pad.load(std::memory_order_relaxed) == pad) {
            melodicNotes_[m].active.store(0, std::memory_order_relaxed);
        }
    }
    patternVersion_.fetch_add(1, std::memory_order_relaxed);
    return true;
}

bool AudioEngine::loadPresetPattern(int32_t presetId) noexcept {
    auto setTickAtomic = [this](size_t p, size_t tick, uint8_t act, float vel) {
        pattern_[p][tick].active.store(act, std::memory_order_relaxed);
        pattern_[p][tick].velocity.store(vel, std::memory_order_relaxed);
        pattern_[p][tick].shift.store(0.0f, std::memory_order_relaxed);
        pattern_[p][tick].durationTicks.store(2, std::memory_order_relaxed);
    };
    clearPattern();
    switch (presetId) {
        case 0: // 8-Bit Boom-Bap
            initDefaultPattern();
            break;
        case 1: // Four-on-the-Floor Techno / House
            for (size_t s = 0; s < 16; s += 4) {
                setTickAtomic(0, s * 2, 1, 1.0f);
            }
            setTickAtomic(1, 4 * 2, 1, 0.95f);
            setTickAtomic(1, 12 * 2, 1, 0.95f);
            for (size_t s = 2; s < 16; s += 4) {
                setTickAtomic(3, s * 2, 1, 0.85f);
            }
            for (size_t s = 0; s < 16; ++s) {
                if (s % 4 != 2) {
                    setTickAtomic(2, s * 2, 1, 0.55f);
                }
            }
            patternVersion_.fetch_add(1, std::memory_order_relaxed);
            break;
        case 2: // Trap 808
            setTickAtomic(0, 0 * 2, 1, 1.0f);
            setTickAtomic(0, 7 * 2, 1, 0.85f);
            setTickAtomic(0, 10 * 2, 1, 0.90f);
            setTickAtomic(1, 4 * 2, 1, 1.0f);
            setTickAtomic(1, 12 * 2, 1, 1.0f);
            for (size_t s = 0; s < 16; ++s) {
                setTickAtomic(2, s * 2, 1, 0.70f);
            }
            setTickAtomic(3, 14 * 2, 1, 0.80f);
            patternVersion_.fetch_add(1, std::memory_order_relaxed);
            break;
        case 3: // Clear all
        default:
            break;
    }
    return true;
}

int32_t AudioEngine::getXRunCount() noexcept {
    std::unique_lock<std::mutex> lock(streamMutex_, std::try_to_lock);
    if (!lock.owns_lock() || !stream_ || !isRunning_.load(std::memory_order_acquire)) {
        return xrunCount_.load(std::memory_order_relaxed);
    }

    // Update latency safely off the real-time audio callback thread
    auto latencyRes = stream_->calculateLatencyMillis();
    if (latencyRes) {
        latencyMillis_.store(static_cast<float>(latencyRes.value()), std::memory_order_relaxed);
    } else if (sampleRate_ > 0) {
        float estMs = (static_cast<float>(bufferSizeInFrames_.load(std::memory_order_relaxed)) * 1000.0f)
            / static_cast<float>(sampleRate_);
        latencyMillis_.store(estMs, std::memory_order_relaxed);
    }

    auto result = stream_->getXRunCount();
    if (result) {
        int32_t currentXRuns = result.value();
        xrunCount_.store(currentXRuns, std::memory_order_relaxed);

        // Auto-raise buffer size by 1 burst ONLY after repeated xrun increments (>= 3)
        if (currentXRuns > lastKnownXRuns_) {
            repeatedXRunEvents_++;
            lastKnownXRuns_ = currentXRuns;
            if (repeatedXRunEvents_ >= 3) {
                repeatedXRunEvents_ = 0;
                int32_t currentBuf = stream_->getBufferSizeInFrames();
                int32_t maxBuf = stream_->getBufferCapacityInFrames();
                int32_t newBuf = std::min(maxBuf, currentBuf + framesPerBurst_);
                if (newBuf > currentBuf) {
                    stream_->setBufferSizeInFrames(newBuf);
                    bufferSizeInFrames_.store(stream_->getBufferSizeInFrames(), std::memory_order_relaxed);
                }
            }
        }
    }
    return xrunCount_.load(std::memory_order_relaxed);
}

void AudioEngine::onErrorBeforeClose(oboe::AudioStream *audioStream, oboe::Result error) {
    (void)error;
    std::unique_lock<std::mutex> lock(streamMutex_, std::try_to_lock);
    if (!lock.owns_lock() || stream_.get() == audioStream) {
        isRunning_.store(false, std::memory_order_release);
    }
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream *audioStream, oboe::Result error) {
    {
        std::lock_guard<std::mutex> lock(streamMutex_);
        if (stream_.get() == audioStream) {
            isRunning_.store(false, std::memory_order_release);
            // Oboe has already closed audioStream before invoking onErrorAfterClose
            stream_.reset();
        }
    }
    if (error == oboe::Result::ErrorDisconnected && !shuttingDown_.load(std::memory_order_acquire)) {
        restartStream();
    }
}

// REAL-TIME AUDIO THREAD CALLBACK: Zero Lock, Zero Allocation, Zero JNI
oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream *audioStream,
    void *audioData,
    int32_t numFrames) noexcept {

    // Pin real-time Oboe audio callback thread to performance ("big") cores once at thread start.
    if (!audioThreadPinned_.exchange(true, std::memory_order_acq_rel)) {
        const bool ok = zampler::pinCurrentThreadToPerformanceCores(cpuTopology_);
        audioThreadAffinityApplied_.store(ok, std::memory_order_relaxed);
    }

    // Enable hardware FTZ/DAZ (Flush-To-Zero / Denormals-Are-Zero) to eliminate subnormal CPU spikes
#if defined(__aarch64__)
    {
        uint64_t fpcr;
        asm volatile("mrs %0, fpcr" : "=r"(fpcr));
        fpcr |= (1ULL << 24); // FZ bit
        asm volatile("msr fpcr, %0" : : "r"(fpcr));
    }
#elif defined(__x86_64__) || defined(_M_X64)
    _mm_setcsr(_mm_getcsr() | 0x8040); // FTZ | DAZ
#endif

    if (!audioData || numFrames <= 0) {
        (void)audioStream;
        return oboe::DataCallbackResult::Continue;
    }

    const auto startTime = std::chrono::steady_clock::now();
    float* outBuffer = static_cast<float*>(audioData);

    if (shuttingDown_.load(std::memory_order_acquire) || isOfflineRendering_.load(std::memory_order_acquire)) {
        std::memset(outBuffer, 0, static_cast<size_t>(numFrames) * 2 * sizeof(float));
        (void)audioStream;
        return oboe::DataCallbackResult::Continue;
    }

    // 1. Drain command queue (capped to prevent audio thread starvation)
    EngineCommand cmd;
    size_t processedCommands = 0;
    while (processedCommands++ < MAX_COMMANDS_PER_BLOCK && commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case CommandType::NOTE_ON: {
                uint8_t pad = cmd.padIndex % NUM_PADS;
                const PadConfig& config = padConfigs_[pad];
                const bool isSynfonexPad = synfonexBank_.isPadEnabled(pad);
                bool triggeredSound = false;
                if (isSynfonexPad) {
                    synfonexBank_.triggerVoice(pad, config.chokeGroup, cmd.velocity, config.pitchSemitones + cmd.value, ++voiceAgeCounter_);
                    triggeredSound = true;
                } else {
                    const SampleData* sample = padSamples_[pad];
                    if (sample && sample->frames > 0) {
                        // 1.1 Choke Group Fast Release
                        if (config.chokeGroup >= 0) {
                            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                                if (voices_[v].active && voices_[v].chokeGroup == config.chokeGroup) {
                                    voices_[v].fastRelease();
                                }
                            }
                        }

                        // 1.2 Find free voice or steal oldest active
                        int32_t bestVoice = -1;
                        uint64_t oldestAge = UINT64_MAX;

                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (!voices_[v].active) {
                                bestVoice = static_cast<int32_t>(v);
                                break;
                            }
                            if (voices_[v].age < oldestAge) {
                                oldestAge = voices_[v].age;
                                bestVoice = static_cast<int32_t>(v);
                            }
                        }

                        if (bestVoice >= 0) {
                            voices_[bestVoice].trigger(
                                pad,
                                config,
                                sample,
                                cmd.velocity,
                                static_cast<float>(sampleRate_),
                                ++voiceAgeCounter_,
                                cmd.value
                            );
                        }
                        triggeredSound = true;
                    }
                }

                if (!triggeredSound) break;

                // Live recording into pattern grid (Pattern loop mode only) with FREE (0), 1/16 (1), or 1/32 (2) quantize modes
                // AND polyphonic melodic pool for Piano Pad / Synfonex / Slice notes + 4-slot one-shot suppression!
                // In Song/Timeline mode, continuous pad+slice+knob recording is captured on the timeline clock without wrapping pattern_[].
                if (isRecording_.load(std::memory_order_relaxed) &&
                    isPlaying_.load(std::memory_order_relaxed) &&
                    !timelineSongMode_.load(std::memory_order_relaxed)) {
                    float curBpm = std::max(40.0f, std::min(300.0f, bpm_.load(std::memory_order_relaxed)));
                    float curSwing = std::max(0.0f, std::min(0.75f, swing_.load(std::memory_order_relaxed)));
                    double baseStep16Frames = (static_cast<double>(sampleRate_) * 60.0) / (static_cast<double>(curBpm) * 4.0);
                    int32_t patLen = patternLength_.load(std::memory_order_relaxed);
                    if (patLen <= 0 || patLen > static_cast<int32_t>(MAX_STEPS)) patLen = 16;
                    int32_t totalTicks = patLen * 2;
                    int32_t step16 = currentTick_ / 2;
                    double curStep16Len = (step16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                            : (baseStep16Frames * (1.0 - curSwing));
                    double tickLen = curStep16Len * 0.5;
                    const int32_t qMode = recQuantizeMode_.load(std::memory_order_relaxed);
                    const double frac = (tickLen > 0.0) ? clampFloat(static_cast<float>(stepFrameCounter_ / tickLen), 0.0f, 1.0f) : 0.0;

                    int32_t recTick = currentTick_;
                    float recShift = 0.0f;
                    if (qMode == 0) {
                        // FREE mode: exact continuous micro-shift frame placement inside the 32nd-note tick (zero snapping)
                        recTick = currentTick_;
                        recShift = clampFloat(static_cast<float>(frac * 0.5), 0.0f, 0.499f);
                    } else if (qMode == 2) {
                        // 1/32 mode: nearest 32nd-note tick
                        recTick = (frac >= 0.5) ? ((currentTick_ + 1) % totalTicks) : currentTick_;
                        recShift = 0.0f;
                    } else {
                        // Grid step snapping in ticks (1 beat = 8 ticks, 1 step 1/16 = 2 ticks)
                        int32_t gridTicks = 2; // 1/16 default
                        if (qMode == 3) gridTicks = 4;       // 1/8
                        else if (qMode == 4) gridTicks = 8;  // 1/4 (1 beat)
                        else if (qMode == 5) gridTicks = 16; // 1/2 (2 beats)
                        else if (qMode == 6) gridTicks = 32; // BAR (4 beats)
                        const double exactTick = static_cast<double>(currentTick_) + frac;
                        int32_t snapped = static_cast<int32_t>(std::llround(exactTick / static_cast<double>(gridTicks))) * gridTicks;
                        snapped %= totalTicks;
                        if (snapped < 0) snapped += totalTicks;
                        recTick = snapped;
                        recShift = 0.0f;
                    }

                    const bool isPitchedOrSynth = isSynfonexPad || (std::fabs(cmd.value) > 0.001f);
                    // Dynamic suppression window covers slow BPMs and forward 1/16 snaps so newly stamped notes NEVER double-trigger
                    const uint64_t minSuppressFrames = static_cast<uint64_t>(std::max(1024, sampleRate_ / 3));
                    const uint64_t tempoSuppressFrames = static_cast<uint64_t>(std::max(0.0, curStep16Len * 2.5));
                    const uint64_t suppressUntil = totalRenderedFrames_ + std::max(minSuppressFrames, tempoSuppressFrames);
                    if (isPitchedOrSynth) {
                        // Store polyphonically inside melodicNotes_[] so Piano Pad chords & rapid runs never overwrite each other
                        int32_t targetSlot = -1;
                        int32_t freeSlot = -1;
                        for (size_t m = 0; m < MAX_MELODIC_NOTES; ++m) {
                            if (melodicNotes_[m].active.load(std::memory_order_relaxed) == 0) {
                                if (freeSlot < 0) freeSlot = static_cast<int32_t>(m);
                                continue;
                            }
                            if (melodicNotes_[m].pad.load(std::memory_order_relaxed) == pad &&
                                melodicNotes_[m].tick.load(std::memory_order_relaxed) == static_cast<uint16_t>(recTick) &&
                                std::fabs(melodicNotes_[m].pitchOffset.load(std::memory_order_relaxed) - cmd.value) < 0.05f) {
                                targetSlot = static_cast<int32_t>(m);
                                break;
                            }
                        }
                        if (targetSlot < 0) targetSlot = freeSlot;
                        if (targetSlot >= 0) {
                            melodicNotes_[targetSlot].pad.store(pad, std::memory_order_relaxed);
                            melodicNotes_[targetSlot].tick.store(static_cast<uint16_t>(recTick), std::memory_order_relaxed);
                            melodicNotes_[targetSlot].velocity.store(cmd.velocity, std::memory_order_relaxed);
                            melodicNotes_[targetSlot].shift.store(recShift, std::memory_order_relaxed);
                            melodicNotes_[targetSlot].durationTicks.store(2, std::memory_order_relaxed);
                            melodicNotes_[targetSlot].pitchOffset.store(cmd.value, std::memory_order_relaxed);
                            suppressMelodicUntilFrame_[targetSlot] = suppressUntil;
                            melodicNotes_[targetSlot].active.store(1, std::memory_order_relaxed);
                        }
                    } else {
                        pattern_[pad][recTick].active.store(1, std::memory_order_relaxed);
                        pattern_[pad][recTick].velocity.store(cmd.velocity, std::memory_order_relaxed);
                        pattern_[pad][recTick].shift.store(recShift, std::memory_order_relaxed);
                        pattern_[pad][recTick].durationTicks.store(2, std::memory_order_relaxed);
                        pattern_[pad][recTick].pitchOffset.store(0.0f, std::memory_order_relaxed);
                        // 4-slot suppression ring prevents rapid hits on adjacent ticks from overwriting each other
                        recordRecSuppression(pad, recTick, suppressUntil);
                    }
                    patternVersion_.fetch_add(1, std::memory_order_relaxed);
                }
                break;
            }

            case CommandType::NOTE_OFF: {
                uint8_t pad = cmd.padIndex % NUM_PADS;
                if (synfonexBank_.isPadEnabled(pad)) {
                    synfonexBank_.releasePad(pad);
                }
                for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                    if (voices_[v].active && voices_[v].padIndex == pad) {
                        voices_[v].noteOff();
                    }
                }
                break;
            }

            case CommandType::SWAP_SAMPLE: {
                uint8_t pad = cmd.padIndex % NUM_PADS;
                SampleData* oldSample = padSamples_[pad];

                for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                    if (voices_[v].active && voices_[v].padIndex == pad) {
                        voices_[v].fastRelease();
                    }
                }

                padSamples_[pad] = cmd.samplePtr;
                padConfigs_[pad].startFrame = 0;
                padConfigs_[pad].endFrame = cmd.samplePtr ? cmd.samplePtr->frames : 0;

                if (oldSample && !oldSample->isBuiltin) {
                    freeQueue_.push(oldSample);
                }
                break;
            }

            case CommandType::SET_PARAM: {
                if (cmd.paramId < MAX_PARAMS) {
                    params_[cmd.paramId].store(cmd.value, std::memory_order_relaxed);
                }
                break;
            }

            case CommandType::SET_PAD_PARAM: {
                uint8_t pad = cmd.padIndex % NUM_PADS;
                switch (cmd.paramId) {
                    case PAD_PARAM_MODE:
                        padConfigs_[pad].mode = static_cast<PlayMode>(static_cast<uint8_t>(cmd.value));
                        break;
                    case PAD_PARAM_PITCH:
                        padConfigs_[pad].pitchSemitones = clampFloat(cmd.value, -36.0f, 36.0f);
                        padLivePitch_[pad].store(padConfigs_[pad].pitchSemitones, std::memory_order_relaxed);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == pad) {
                                voices_[v].updateLiveModulation(padConfigs_[pad]);
                            }
                        }
                        break;
                    case PAD_PARAM_GAIN:
                        padConfigs_[pad].gain = clampFloat(cmd.value, 0.0f, 2.0f);
                        padLiveGain_[pad].store(padConfigs_[pad].gain, std::memory_order_relaxed);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == pad) {
                                voices_[v].updateLiveModulation(padConfigs_[pad]);
                            }
                        }
                        break;
                    case PAD_PARAM_PAN:
                        padConfigs_[pad].pan = clampFloat(cmd.value, -1.0f, 1.0f);
                        padLivePan_[pad].store(padConfigs_[pad].pan, std::memory_order_relaxed);
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == pad) {
                                voices_[v].updateLiveModulation(padConfigs_[pad]);
                            }
                        }
                        break;
                    case PAD_PARAM_ATTACK:
                        padConfigs_[pad].attackMs = std::max(2.0f, cmd.value);
                        break;
                    case PAD_PARAM_DECAY:
                        padConfigs_[pad].decayMs = clampFloat(cmd.value, 5.0f, 4000.0f);
                        break;
                    case PAD_PARAM_SUSTAIN:
                        padConfigs_[pad].sustain = clampFloat(cmd.value, 0.0f, 1.0f);
                        break;
                    case PAD_PARAM_RELEASE:
                        padConfigs_[pad].releaseMs = std::max(2.0f, cmd.value);
                        break;
                    case PAD_PARAM_FILTER_CUTOFF:
                        padConfigs_[pad].filterCutoffHz = clampFloat(cmd.value, 40.0f, 20000.0f);
                        padLiveFilterCutoff_[pad].store(padConfigs_[pad].filterCutoffHz, std::memory_order_relaxed);
                        break;
                    case PAD_PARAM_FILTER_RES:
                        padConfigs_[pad].filterRes = clampFloat(cmd.value, 0.0f, 0.92f);
                        padLiveFilterRes_[pad].store(padConfigs_[pad].filterRes, std::memory_order_relaxed);
                        break;
                    case PAD_PARAM_CHOKE:
                        padConfigs_[pad].chokeGroup = static_cast<int8_t>(cmd.value);
                        break;
                    case PAD_PARAM_START_FRAME: {
                        int32_t val = static_cast<int32_t>(cmd.value);
                        int32_t totalFrames = padSamples_[pad] ? padSamples_[pad]->frames : 0;
                        if (totalFrames > 0) {
                            padConfigs_[pad].startFrame = std::max(0, std::min(val, totalFrames - 1));
                            if (padConfigs_[pad].endFrame <= padConfigs_[pad].startFrame) {
                                padConfigs_[pad].endFrame = std::min(padConfigs_[pad].startFrame + 1, totalFrames);
                            }
                        } else {
                            padConfigs_[pad].startFrame = std::max(0, val);
                        }
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == pad) {
                                voices_[v].startFrame = padConfigs_[pad].startFrame;
                                if (voices_[v].position < voices_[v].startFrame) {
                                    voices_[v].position = voices_[v].startFrame;
                                }
                            }
                        }
                        break;
                    }
                    case PAD_PARAM_END_FRAME: {
                        int32_t val = static_cast<int32_t>(cmd.value);
                        int32_t totalFrames = padSamples_[pad] ? padSamples_[pad]->frames : 0;
                        if (totalFrames > 0) {
                            padConfigs_[pad].endFrame = std::max(padConfigs_[pad].startFrame + 1, std::min(val, totalFrames));
                        } else {
                            padConfigs_[pad].endFrame = std::max(padConfigs_[pad].startFrame + 1, val);
                        }
                        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                            if (voices_[v].active && voices_[v].padIndex == pad) {
                                voices_[v].endFrame = padConfigs_[pad].endFrame;
                                if (voices_[v].position >= voices_[v].endFrame) {
                                    if (voices_[v].mode == PlayMode::Loop) {
                                        voices_[v].position = voices_[v].startFrame;
                                    } else {
                                        voices_[v].fastRelease();
                                    }
                                }
                            }
                        }
                        break;
                    }
                    case PAD_PARAM_MIXER_CH: {
                        int32_t ch = static_cast<int32_t>(std::round(cmd.value));
                        int32_t safeCh = (ch >= 0 && ch < static_cast<int32_t>(NUM_MIXER_CHANNELS)) ? ch : -1;
                        padConfigs_[pad].mixerChannel = static_cast<int8_t>(safeCh);
                        padMixerChannel_[pad].store(safeCh, std::memory_order_release);
                        break;
                    }
                    case PAD_PARAM_STRETCH_EN:
                        padConfigs_[pad].stretchEnabled = (cmd.value > 0.5f);
                        break;
                    case PAD_PARAM_STRETCH_BEATS:
                        padConfigs_[pad].stretchBeats = clampFloat(cmd.value, 0.25f, 64.0f);
                        break;
                }
                break;
            }

            case CommandType::STOP_ALL: {
                // Koala-style instant STOP ALL: silence all voices, Synfonex, triggers, preview, and FX tails
                // without muting any mixer channels so the next tap/play works immediately.
                isPlaying_.store(false, std::memory_order_release);
                isRecording_.store(false, std::memory_order_release);
                wasPlaying_ = false;
                clearScheduledTriggers();
                for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                    voices_[v].init();
                    activeGateFrames_[v] = 0;
                }
                synfonexBank_.stopAll();
                previewVoice_.init();
                previewPlaying_.store(false, std::memory_order_relaxed);
                currentTick_ = 0;
                stepFrameCounter_ = 0.0;
                timelineBeatPos_ = 0.0;
                currentPlayheadStep_.store(0, std::memory_order_relaxed);
                currentPlayheadFloat_.store(0.0f, std::memory_order_relaxed);
                timelinePlayheadBeat_.store(0.0f, std::memory_order_relaxed);
                metronomeAmp_ = 0.0f;
                const float curSr = static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000);
                delayFx_.init();
                reverbFx_.init(curSr);
                for (size_t i = 0; i < MAX_CHAN_DELAY_POOL; ++i) {
                    if (delayPoolUsed_[i]) delayPool_[i].init();
                }
                for (size_t i = 0; i < MAX_CHAN_REVERB_POOL; ++i) {
                    if (reverbPoolUsed_[i]) reverbPool_[i].init(curSr);
                }
                for (size_t i = 0; i < MAX_CHAN_CHORUS_POOL; ++i) {
                    if (chorusPoolUsed_[i]) chorusPool_[i].init();
                }
                break;
            }

            case CommandType::SET_STEP: {
                uint8_t p = cmd.padIndex % NUM_PADS;
                uint16_t tick = static_cast<uint16_t>(cmd.stepIndex % MAX_STEPS) * 2;
                pattern_[p][tick].active.store(cmd.stepActive, std::memory_order_relaxed);
                pattern_[p][tick].velocity.store(std::max(0.01f, std::min(1.0f, cmd.velocity)), std::memory_order_relaxed);
                patternVersion_.fetch_add(1, std::memory_order_relaxed);
                break;
            }

            case CommandType::CLEAR_PATTERN: {
                clearPattern();
                break;
            }

            case CommandType::CLEAR_PAD_PATTERN: {
                clearPadPattern(cmd.padIndex % NUM_PADS);
                break;
            }

            case CommandType::LOAD_PRESET: {
                loadPresetPattern(static_cast<int32_t>(cmd.value));
                break;
            }

            case CommandType::SET_MIXER_SLOT: {
                uint8_t ch = cmd.padIndex;
                uint8_t sl = static_cast<uint8_t>(cmd.stepIndex);
                if (ch < TOTAL_MIXER_BUSES && sl < NUM_MIXER_SLOTS) {
                    MixerPluginSlotDsp& targetSlot = mixerChannels_[ch].slots[sl];
                    if (targetSlot.poolIndex >= 0) {
                        RetiredPoolItem ret;
                        ret.pluginType = static_cast<uint8_t>(targetSlot.activeType);
                        ret.poolIndex = targetSlot.poolIndex;
                        retiredPoolQueue_.push(ret);
                    }
                    targetSlot.activeType = static_cast<MixerPluginType>(cmd.stepActive);
                    targetSlot.poolIndex = cmd.poolIndex;
                    targetSlot.resetDsp();
                }
                break;
            }

            case CommandType::SWAP_TIMELINE_CLIP: {
                uint8_t trackIdx = cmd.padIndex;
                if (trackIdx < MAX_TIMELINE_TRACKS) {
                    SampleData* oldSample = timelineTracks_[trackIdx].sample;
                    timelineTracks_[trackIdx].sample = cmd.samplePtr;
                    timelineTracks_[trackIdx].grainPosA = 0.0;
                    timelineTracks_[trackIdx].grainPosB = 0.0;
                    timelineTracks_[trackIdx].grainPhase = 0.0;
                    timelineTracks_[trackIdx].lastExpectedPos = -1000.0;
                    if (oldSample && !oldSample->isBuiltin) {
                        freeQueue_.push(oldSample);
                    }
                }
                break;
            }

            case CommandType::SWAP_PREVIEW_SAMPLE: {
                SampleData* oldPreview = previewSample_;
                previewSample_ = cmd.samplePtr;
                previewVoice_.init();
                if (previewSample_ && previewSample_->frames > 0 && previewSample_->left) {
                    PadConfig cfg;
                    cfg.mode = (cmd.value > 0.5f) ? PlayMode::Loop : PlayMode::OneShot;
                    cfg.gain = clampFloat(previewVolume_.load(std::memory_order_relaxed), 0.0f, 1.5f);
                    cfg.attackMs = 2.0f;
                    cfg.releaseMs = 25.0f;
                    cfg.startFrame = 0;
                    cfg.endFrame = previewSample_->frames;
                    previewVoice_.trigger(
                        0, cfg, previewSample_, 1.0f,
                        static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000),
                        ++voiceAgeCounter_, 0.0f
                    );
                    previewPlaying_.store(true, std::memory_order_relaxed);
                } else {
                    previewPlaying_.store(false, std::memory_order_relaxed);
                }
                if (oldPreview && !oldPreview->isBuiltin) {
                    freeQueue_.push(oldPreview);
                }
                break;
            }

            case CommandType::PREVIEW_CONTROL: {
                if (cmd.paramId == 0) {
                    previewVoice_.active = false;
                    previewPlaying_.store(false, std::memory_order_relaxed);
                    previewPositionNorm_.store(0.0f, std::memory_order_relaxed);
                } else if (cmd.paramId == 1 && previewSample_ && previewSample_->frames > 0) {
                    double target = clampFloat(cmd.value, 0.0f, 0.999f) * static_cast<double>(previewSample_->frames);
                    previewVoice_.position = target;
                    previewPositionNorm_.store(clampFloat(cmd.value, 0.0f, 0.999f), std::memory_order_relaxed);
                }
                break;
            }

            case CommandType::SEEK_TIMELINE: {
                timelineBeatPos_ = std::max(0.0, static_cast<double>(cmd.value));
                timelinePlayheadBeat_.store(static_cast<float>(timelineBeatPos_), std::memory_order_relaxed);
                break;
            }

            case CommandType::SWAP_PADS: {
                performPadSwap(cmd.padIndex, static_cast<uint8_t>(cmd.stepIndex));
                break;
            }
        }
    }

#if defined(ZAMPLER_USE_RUST_CORE)
    // 1b. Zero-copy Rust mmap slot swap delta (strictly wait-free: pointer swap + deferred retire only)
    if (ZSlotPipeline* pipe = slotPipeline_.load(std::memory_order_acquire)) {
        // Flush any previously buffered retires when the retire ring has headroom again.
        size_t keep = 0;
        for (size_t i = 0; i < retireRetryCount_; ++i) {
            if (!zampler_push_retire(pipe, retireRetryBuf_[i])) {
                retireRetryBuf_[keep++] = retireRetryBuf_[i];
            }
        }
        retireRetryCount_ = keep;

        ZSlotCmd sc{};
        size_t slotCmds = 0;
        while (slotCmds++ < MAX_COMMANDS_PER_BLOCK && zampler_pop_cmd(pipe, &sc)) {
            if (sc.kind == ZSLOT_CMD_SWAP) {
                const size_t idx = static_cast<size_t>(sc.slot.id % NUM_PADS);
                const ZSlotHandle prev = activeSlot_[idx];
                activeSlot_[idx] = sc.slot;
                if ((prev.flags & ZSLOT_FLAG_VALID) != 0 && prev.token != 0) {
                    const ZSlotRetire ret{prev.id, prev.gen, 0u, prev.token};
                    if (!zampler_push_retire(pipe, ret)) {
                        if (retireRetryCount_ < RETIRE_RETRY_CAPACITY) {
                            retireRetryBuf_[retireRetryCount_++] = ret;
                        } else {
                            retireDropCount_.fetch_add(1, std::memory_order_relaxed);
                        }
                    }
                }
            } else if (sc.kind == ZSLOT_CMD_STOP) {
                const uint8_t pad = static_cast<uint8_t>(sc.slot.id % NUM_PADS);
                for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                    if (voices_[v].active && voices_[v].padIndex == pad) {
                        voices_[v].fastRelease();
                    }
                }
            }
        }
    }
#endif

    // 2. Render in <= MAX_AUDIO_CHUNK_FRAMES blocks for fixed stack/member bus routing
    int32_t offset = 0;
    float maxBlockPeak = 0.0f;
    const float sr = static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000);
    const float curBpm = std::max(40.0f, std::min(300.0f, bpm_.load(std::memory_order_relaxed)));
    const int32_t liveOs = liveOversampling_.load(std::memory_order_relaxed);
    const int32_t maxSlice = std::max(1, MAX_AUDIO_CHUNK_FRAMES / std::max(1, liveOs));

    while (offset < numFrames) {
        int32_t chunkFrames = std::min(maxSlice, numFrames - offset);
        float* chunkOut = outBuffer + (offset * 2);
        renderOutputChunk(chunkOut, chunkFrames, liveOs, 0);

        if (previewVoice_.active) {
            previewVoice_.mode = previewLoop_.load(std::memory_order_relaxed) ? PlayMode::Loop : PlayMode::OneShot;
            float pVol = clampFloat(previewVolume_.load(std::memory_order_relaxed), 0.0f, 1.5f);
            previewVoice_.targetGainL = pVol;
            previewVoice_.targetGainR = pVol;
            previewVoice_.renderAdd(chunkOut, chunkFrames, curBpm, 0);
            for (int32_t i = 0; i < chunkFrames * 2; ++i) {
                chunkOut[i] = clampFloat(chunkOut[i], -1.0f, 1.0f);
            }
        }

        // Bit-exact NaN/Inf/denormal guard safe even under -O3 -ffast-math.
        for (int32_t i = 0; i < chunkFrames * 2; ++i) {
            float s = chunkOut[i];
            uint32_t bits = 0u;
            std::memcpy(&bits, &s, sizeof(float));
            const uint32_t exp = bits & 0x7F800000u;
            if (exp == 0x7F800000u || exp == 0u) {
                s = 0.0f;
            } else if (s > 1.0f) {
                s = 1.0f;
            } else if (s < -1.0f) {
                s = -1.0f;
            }
            chunkOut[i] = s;
        }

        for (int32_t i = 0; i < chunkFrames; ++i) {
            float m = std::max(std::abs(chunkOut[i * 2]), std::abs(chunkOut[i * 2 + 1]));
            if (m > maxBlockPeak) maxBlockPeak = m;
        }
        offset += chunkFrames;
    }

    // Lock-free Master Bus Recording Capture (zero heap allocation, zero mutex; guarded against delete race)
    if (masterRecActive_.load(std::memory_order_acquire) &&
        masterRecRecordBus_.load(std::memory_order_relaxed)) {
        masterRecInCallback_.fetch_add(1, std::memory_order_acq_rel);
        if (masterRecActive_.load(std::memory_order_acquire) && masterRecRing_ != nullptr) {
            const uint32_t needed = static_cast<uint32_t>(numFrames) * 2u;
            const uint32_t r = masterRecReadIdx_.load(std::memory_order_acquire);
            const uint32_t w = masterRecWriteIdx_.load(std::memory_order_relaxed);
            const uint32_t used = (w >= r) ? (w - r) : (MASTER_REC_RING_FLOATS - r + w);
            const uint32_t freeFloats = (MASTER_REC_RING_FLOATS - 2u) - used;
            const uint32_t toWrite = std::min(needed, freeFloats);
            if (toWrite > 0) {
                const uint32_t firstPart = std::min(toWrite, MASTER_REC_RING_FLOATS - w);
                std::memcpy(masterRecRing_ + w, outBuffer, firstPart * sizeof(float));
                if (toWrite > firstPart) {
                    std::memcpy(masterRecRing_, outBuffer + firstPart, (toWrite - firstPart) * sizeof(float));
                }
                masterRecWriteIdx_.store((w + toWrite) % MASTER_REC_RING_FLOATS, std::memory_order_release);
            }
        }
        masterRecInCallback_.fetch_sub(1, std::memory_order_release);
    }

    // Wait-free In-App Video+Audio Recorder Master PCM Tap (zero alloc, zero mutex; drop-on-full)
    if (inAppRecActive_.load(std::memory_order_acquire) && inAppRecRing_ != nullptr) {
        const uint32_t needed = static_cast<uint32_t>(numFrames) * 2u;
        const uint32_t r = inAppRecReadIdx_.load(std::memory_order_acquire);
        const uint32_t w = inAppRecWriteIdx_.load(std::memory_order_relaxed);
        const uint32_t used = (w >= r) ? (w - r) : (INAPP_REC_RING_FLOATS - r + w);
        const uint32_t freeFloats = (INAPP_REC_RING_FLOATS - 2u) - used;
        const uint32_t toWrite = std::min(needed, freeFloats) & ~1u;
        if (toWrite > 0) {
            const uint32_t firstPart = std::min(toWrite, INAPP_REC_RING_FLOATS - w);
            std::memcpy(inAppRecRing_ + w, outBuffer, firstPart * sizeof(float));
            if (toWrite > firstPart) {
                std::memcpy(inAppRecRing_, outBuffer + firstPart, (toWrite - firstPart) * sizeof(float));
            }
            inAppRecWriteIdx_.store((w + toWrite) % INAPP_REC_RING_FLOATS, std::memory_order_release);
        }
        if (toWrite < needed) {
            inAppRecDroppedFloats_.fetch_add(needed - toWrite, std::memory_order_relaxed);
        }
    }

    // Update browser preview playhead atomics
    if (previewVoice_.active && previewSample_ && previewSample_->frames > 0) {
        previewPlaying_.store(true, std::memory_order_relaxed);
        previewPositionNorm_.store(
            clampFloat(static_cast<float>(previewVoice_.position) / static_cast<float>(previewSample_->frames), 0.0f, 1.0f),
            std::memory_order_relaxed
        );
    } else {
        previewPlaying_.store(false, std::memory_order_relaxed);
    }

    // 3. Update atomic telemetry
    int32_t activeCount = 0;
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        if (voices_[v].active) activeCount++;
    }
    activeVoiceCount_.store(activeCount, std::memory_order_relaxed);
    peakLevel_.store(maxBlockPeak, std::memory_order_relaxed);

    const auto endTime = std::chrono::steady_clock::now();
    const int64_t renderDurationNs = std::chrono::duration_cast<std::chrono::nanoseconds>(endTime - startTime).count();
    const float renderDurationSec = static_cast<float>(renderDurationNs) * 1e-9f;
    const float blockDurationSec = static_cast<float>(numFrames) / sr;
    const float load = (blockDurationSec > 0.0f) ? (renderDurationSec / blockDurationSec) : 0.0f;
    float prevLoad = cpuLoad_.load(std::memory_order_relaxed);
    const float smoothedLoad = prevLoad * 0.9f + load * 0.1f;
    cpuLoad_.store(smoothedLoad, std::memory_order_relaxed);

    // MNAT timing update + wait-free SPFC telemetry packet publication
    mnatCoordinator_.recordCallback(numFrames, renderDurationNs);
    SpfcTelemetryPacket telePkt;
    telePkt.peakL = masterPeakL_.load(std::memory_order_relaxed);
    telePkt.peakR = masterPeakR_.load(std::memory_order_relaxed);
    telePkt.cpuLoad = smoothedLoad;
    telePkt.sampleRateHz = sampleRate_;
    telePkt.burstFrames = framesPerBurst_;
    telePkt.callbackDurationNs = renderDurationNs;
    telePkt.totalFrames = mnatCoordinator_.getTotalFrames();
    spfcTelemetryRing_.pushOverwrite(telePkt);

    (void)audioStream;

    // 4. Update per-pad playhead positions for real-time UI tracking
    float tempPlayhead[NUM_PADS];
    uint64_t latestVoiceAge[NUM_PADS];
    for (size_t p = 0; p < NUM_PADS; ++p) {
        tempPlayhead[p] = -1.0f;
        latestVoiceAge[p] = 0;
    }
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        if (voices_[v].active && voices_[v].sample && voices_[v].sample->frames > 0) {
            uint8_t p = voices_[v].padIndex;
            if (p < NUM_PADS && voices_[v].age >= latestVoiceAge[p]) {
                latestVoiceAge[p] = voices_[v].age;
                tempPlayhead[p] = static_cast<float>(voices_[v].position) / static_cast<float>(voices_[v].sample->frames);
            }
        }
    }
    uint64_t playMask = 0ULL;
    for (size_t p = 0; p < NUM_PADS; ++p) {
        padPlayhead_[p].store(tempPlayhead[p], std::memory_order_relaxed);
        if (tempPlayhead[p] >= 0.0f) {
            playMask |= (1ULL << p);
        }
    }
    activePadPlaybackMask_.store(playMask, std::memory_order_relaxed);

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::processMixerSlot(uint8_t chIdx, uint8_t slotIdx, MixerPluginSlotDsp& slot, float* buf, int32_t frames, float sr, float alpha, const bool* padActive) noexcept {
    if (slot.activeType == MixerPluginType::NONE || slot.bypassed.load(std::memory_order_relaxed) != 0) {
        slot.silentFrames = 0;
        slot.smartSleeping.store(0, std::memory_order_relaxed);
        if (slot.activeType == MixerPluginType::SIDECHAIN ||
            slot.activeType == MixerPluginType::PRO_EQ_4V ||
            slot.activeType == MixerPluginType::EXCITER_X ||
            slot.activeType == MixerPluginType::SUPER_COMP ||
            slot.activeType == MixerPluginType::TRANSIENT_SHAPE) {
            for (int m = 0; m < 5; ++m) {
                slot.meterValues[m].store(0.0f, std::memory_order_relaxed);
            }
        }
        return;
    }

    // Smart Disable & Hyperfocus Freezer (zero heap alloc / zero locks; wakes instantaneously on > -72 dBFS)
    const bool hyperFocus = smartHyperFocus_.load(std::memory_order_relaxed);
    const bool smartEnabled = smartDisableEnabled_.load(std::memory_order_relaxed) || hyperFocus;
    const bool isMonitoredEq = (static_cast<int32_t>(chIdx) == proEqMonitorCh_.load(std::memory_order_relaxed) &&
                                static_cast<int32_t>(slotIdx) == proEqMonitorSlot_.load(std::memory_order_relaxed));
    bool wakeNow = (slot.wakeRequested.exchange(0, std::memory_order_relaxed) != 0);
    float smartInPeak = 0.0f;
    if (smartEnabled && !isMonitoredEq) {
        const int32_t totalSamps = frames * 2;
        for (int32_t i = 0; i < totalSamps; ++i) {
            const float a = std::abs(buf[i]);
            if (a > smartInPeak) smartInPeak = a;
        }
        constexpr float kSmartThresh = 0.00025f; // ~-72 dBFS noise floor
        if (smartInPeak > kSmartThresh || wakeNow) {
            slot.silentFrames = 0;
            slot.smartSleeping.store(0, std::memory_order_relaxed);
        } else if (slot.smartSleeping.load(std::memory_order_relaxed) != 0) {
            // Plugin is in intelligent sleep: decay meters smoothly and skip all DSP math!
            for (int m = 0; m < 5; ++m) {
                const float prev = slot.meterValues[m].load(std::memory_order_relaxed);
                slot.meterValues[m].store(prev > 0.001f ? prev * 0.85f : 0.0f, std::memory_order_relaxed);
            }
            return;
        }
    } else {
        slot.silentFrames = 0;
        slot.smartSleeping.store(0, std::memory_order_relaxed);
    }

    const float p0 = slot.params[0].load(std::memory_order_relaxed);
    const float p1 = slot.params[1].load(std::memory_order_relaxed);
    const float p2 = slot.params[2].load(std::memory_order_relaxed);
    const float p3 = slot.params[3].load(std::memory_order_relaxed);
    const float p4 = slot.params[4].load(std::memory_order_relaxed);
    const float p5 = slot.params[5].load(std::memory_order_relaxed);
    const float msParam = slot.params[MAX_MIXER_SLOT_PARAMS - 1].load(std::memory_order_relaxed);
    // Independent Stereo (0) / Mid-only (1) / Side-only (2) routing for standard insert plugins
    const bool supportsSlotMs = (slot.activeType != MixerPluginType::SIDECHAIN &&
                                 slot.activeType != MixerPluginType::PRO_EQ_4V &&
                                 slot.activeType != MixerPluginType::OTT &&
                                 slot.activeType != MixerPluginType::FREE_CLIP &&
                                 slot.activeType != MixerPluginType::EXCITER_X);
    const int msMode = !supportsSlotMs ? 0 : (msParam < 0.25f ? 0 : (msParam < 0.75f ? 1 : 2));
    float msOtherBuf[MAX_AUDIO_CHUNK_FRAMES];
    if (msMode != 0 && frames <= static_cast<int32_t>(MAX_AUDIO_CHUNK_FRAMES)) {
        constexpr float kInvSqrt2 = 0.70710678f;
        for (int32_t i = 0; i < frames; ++i) {
            float l = buf[i * 2];
            float r = buf[i * 2 + 1];
            float m = (l + r) * kInvSqrt2;
            float s = (l - r) * kInvSqrt2;
            if (msMode == 1) {
                msOtherBuf[i] = s;
                buf[i * 2] = m;
                buf[i * 2 + 1] = m;
            } else {
                msOtherBuf[i] = m;
                buf[i * 2] = s;
                buf[i * 2 + 1] = s;
            }
        }
    }

    switch (slot.activeType) {
        case MixerPluginType::FILTER: {
            float cutoffHz = 20.0f * std::pow(1000.0f, clampFloat(p0, 0.0f, 1.0f)); // 20Hz..20kHz exponential
            float res = clampFloat(p1 * 0.92f, 0.0f, 0.92f);
            float typeVal = (p2 >= 0.5f) ? 1.0f : 0.0f;
            for (int32_t i = 0; i < frames; ++i) {
                slot.svf.processSample(buf[i * 2], buf[i * 2 + 1], cutoffHz, res, typeVal, p3, 0.0f, sr, alpha);
            }
            break;
        }
        case MixerPluginType::EQ3: {
            float lowDb  = (p0 - 0.5f) * 24.0f; // -12 .. +12 dB
            float midDb  = (p1 - 0.5f) * 24.0f;
            float highDb = (p2 - 0.5f) * 24.0f;
            float midHz  = 180.0f * std::pow(35.0f, clampFloat(p3, 0.0f, 1.0f));
            slot.eq3.processBlock(buf, frames, 100.0f, lowDb, midHz, midDb, 1.4f, 6500.0f, highDb, true, sr);
            break;
        }
        case MixerPluginType::COMPRESSOR: {
            float thresh = -40.0f + p0 * 40.0f;
            float ratio  = 1.0f + p1 * 19.0f;
            float makeup = p2 * 18.0f;
            for (int32_t i = 0; i < frames; ++i) {
                slot.comp.processSample(buf[i * 2], buf[i * 2 + 1], thresh, ratio, 8.0f, 90.0f, makeup, p3, 0.0f, sr, alpha);
            }
            break;
        }
        case MixerPluginType::SATURATOR: {
            float drive = 1.0f + p0 * 9.0f;
            float toneCoeff = 0.08f + clampFloat(p1, 0.0f, 1.0f) * 0.90f;
            float outGain = 0.25f + p2 * 1.0f;
            int satMode = static_cast<int>(std::round(clampFloat(p4, 0.0f, 1.0f) * 3.0f)); // 0=TAPE, 1=TUBE, 2=VCA, 3=TURBO
            float inPk = 0.0f, outPk = 0.0f;
            auto shapeSample = [satMode](float x) -> float {
                switch (satMode) {
                    case 1: { // TUBE: asymmetric warm even-harmonic curve
                        float bias = x + 0.14f * x * x;
                        return std::tanh(bias * 0.95f) * 1.02f;
                    }
                    case 2: { // VCA: punchy soft-knee console/glue compression curve
                        float ax = std::abs(x);
                        float shaped = ax / (1.0f + 0.35f * ax * ax);
                        return (x < 0.0f ? -shaped : shaped) * 1.15f;
                    }
                    case 3: { // TURBO: aggressive high-crest drive with diode foldback bite
                        float t = std::tanh(x * 1.65f);
                        float clip = clampFloat(t + 0.18f * std::sin(x * 2.2f), -1.0f, 1.0f);
                        return clip;
                    }
                    default: // TAPE: classic smooth tanh saturation
                        return std::tanh(x);
                }
            };
            for (int32_t i = 0; i < frames; ++i) {
                float dryL = buf[i * 2];
                float dryR = buf[i * 2 + 1];
                inPk = std::max(inPk, std::max(std::abs(dryL), std::abs(dryR)));
                float satL = shapeSample(dryL * drive);
                float satR = shapeSample(dryR * drive);
                slot.toneLpL = sanitizeFloat(slot.toneLpL + (satL - slot.toneLpL) * toneCoeff);
                slot.toneLpR = sanitizeFloat(slot.toneLpR + (satR - slot.toneLpR) * toneCoeff);
                float oL = dryL * (1.0f - p3) + slot.toneLpL * outGain * p3;
                float oR = dryR * (1.0f - p3) + slot.toneLpR * outGain * p3;
                outPk = std::max(outPk, std::max(std::abs(oL), std::abs(oR)));
                buf[i * 2] = oL;
                buf[i * 2 + 1] = oR;
            }
            slot.meterValues[0].store(inPk, std::memory_order_relaxed);
            slot.meterValues[1].store(outPk, std::memory_order_relaxed);
            slot.meterValues[2].store(static_cast<float>(satMode) / 3.0f, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::BITCRUSHER: {
            float rateDown = 1.0f + p1 * 31.0f;
            float outGain  = 0.2f + p2 * 1.0f;
            for (int32_t i = 0; i < frames; ++i) {
                float l = buf[i * 2];
                float r = buf[i * 2 + 1];
                slot.crusher.processSample(l, r, p0, rateDown, p3, 0.0f, alpha);
                buf[i * 2]     = l * outGain;
                buf[i * 2 + 1] = r * outGain;
            }
            break;
        }
        case MixerPluginType::DELAY: {
            int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_DELAY_POOL) {
                const float curBpm = bpm_.load(std::memory_order_relaxed);
                delayPool_[pidx].processBlock(buf, frames, p0, p1, p2, p3, sr, alpha, p4, p5, curBpm);
            }
            break;
        }
        case MixerPluginType::REVERB: {
            int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_REVERB_POOL) {
                const float curBpm = bpm_.load(std::memory_order_relaxed);
                const bool bpmSync = (p4 >= 0.5f);
                const float syncSec = bpmSync ? bpmSyncSecondsFromNorm(p5, curBpm) : 0.0f;
                const int32_t preDelaySamps = bpmSync
                    ? std::min(Freeverb::PRE_DELAY_MAX - 1, static_cast<int32_t>(syncSec * sr))
                    : 0;
                // When BPM sync is on, also nudge room size toward musical beat tail duration
                const float effSize = bpmSync
                    ? clampFloat(p0 * 0.45f + clampFloat(syncSec * 0.85f, 0.0f, 0.55f), 0.0f, 0.98f)
                    : p0;
                float boostWidth = 0.5f + p2 * 1.5f;
                float inPk = 0.0f, outPk = 0.0f;
                for (int32_t i = 0; i < frames; ++i) {
                    float l = buf[i * 2];
                    float r = buf[i * 2 + 1];
                    inPk = std::max(inPk, std::max(std::abs(l), std::abs(r)));
                    reverbPool_[pidx].processSample(l, r, effSize, p1, clampFloat(p3 * boostWidth, 0.0f, 1.0f), 0.0f, alpha, preDelaySamps);
                    outPk = std::max(outPk, std::max(std::abs(l), std::abs(r)));
                    buf[i * 2]     = l;
                    buf[i * 2 + 1] = r;
                }
                slot.meterValues[0].store(inPk, std::memory_order_relaxed);
                slot.meterValues[1].store(outPk, std::memory_order_relaxed);
                slot.meterValues[2].store(clampFloat(std::abs(outPk - inPk * (1.0f - p3)), 0.0f, 1.0f), std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::CHORUS: {
            int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_CHORUS_POOL) {
                chorusPool_[pidx].processBlock(buf, frames, p0, p1, p2, p3, sr, alpha);
                float outPk = 0.0f;
                for (int32_t i = 0; i < frames; ++i) {
                    outPk = std::max(outPk, std::max(std::abs(buf[i * 2]), std::abs(buf[i * 2 + 1])));
                }
                slot.meterValues[0].store(chorusPool_[pidx].lfoPhase, std::memory_order_relaxed);
                slot.meterValues[1].store(outPk, std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::AUTOPAN: {
            float rateHz = 0.2f + p0 * 9.8f;
            float depth  = clampFloat(p1, 0.0f, 1.0f);
            float tremMix = clampFloat(p2, 0.0f, 1.0f);
            float lastGL = 1.0f, lastGR = 1.0f, outPk = 0.0f;
            for (int32_t i = 0; i < frames; ++i) {
                slot.lfoPhase += rateHz / sr;
                if (slot.lfoPhase >= 1.0f) slot.lfoPhase -= 1.0f;
                float mod = 0.5f * (1.0f + std::sin(2.0f * kPi * slot.lfoPhase));
                float panL = 1.0f - depth * mod;
                float panR = 1.0f - depth * (1.0f - mod);
                float tremG = 1.0f - depth * mod;
                float gL = panL * (1.0f - tremMix) + tremG * tremMix;
                float gR = panR * (1.0f - tremMix) + tremG * tremMix;
                lastGL = gL; lastGR = gR;
                float dryL = buf[i * 2];
                float dryR = buf[i * 2 + 1];
                float oL = dryL * (1.0f - p3) + (dryL * gL) * p3;
                float oR = dryR * (1.0f - p3) + (dryR * gR) * p3;
                outPk = std::max(outPk, std::max(std::abs(oL), std::abs(oR)));
                buf[i * 2]     = oL;
                buf[i * 2 + 1] = oR;
            }
            slot.meterValues[0].store(slot.lfoPhase, std::memory_order_relaxed);
            slot.meterValues[1].store(lastGL, std::memory_order_relaxed);
            slot.meterValues[2].store(lastGR, std::memory_order_relaxed);
            slot.meterValues[3].store(outPk, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::LIMITER: {
            float ceiling = std::pow(10.0f, (-12.0f + p0 * 12.0f) * 0.05f);
            float inGain  = std::pow(10.0f, (p1 * 12.0f) * 0.05f);
            float relSec  = 0.02f + p2 * 0.28f;
            float relCoeff = 1.0f - std::exp(-1.0f / (relSec * sr));
            float inPk = 0.0f, outPk = 0.0f, maxGr = 0.0f;
            for (int32_t i = 0; i < frames; ++i) {
                float dryL = buf[i * 2];
                float dryR = buf[i * 2 + 1];
                float xL = dryL * inGain;
                float xR = dryR * inGain;
                float peak = std::max(std::abs(xL), std::abs(xR));
                inPk = std::max(inPk, peak);
                float targetEnv = (peak > ceiling && peak > 1e-6f) ? (ceiling / peak) : 1.0f;
                if (targetEnv < slot.limiterEnv) {
                    slot.limiterEnv = targetEnv; // zero-latency brickwall attack
                } else {
                    slot.limiterEnv += (targetEnv - slot.limiterEnv) * relCoeff;
                }
                maxGr = std::max(maxGr, 1.0f - slot.limiterEnv);
                float limL = xL * slot.limiterEnv;
                float limR = xR * slot.limiterEnv;
                float oL = dryL * (1.0f - p3) + limL * p3;
                float oR = dryR * (1.0f - p3) + limR * p3;
                outPk = std::max(outPk, std::max(std::abs(oL), std::abs(oR)));
                buf[i * 2]     = oL;
                buf[i * 2 + 1] = oR;
            }
            slot.meterValues[0].store(inPk, std::memory_order_relaxed);
            slot.meterValues[1].store(outPk, std::memory_order_relaxed);
            slot.meterValues[2].store(clampFloat(maxGr, 0.0f, 1.0f), std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::SIDECHAIN: {
            int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_SIDECHAIN_POOL) {
                // Decode Key Source from p5: 0=OFF, 1..10=CH 1..10, 11..74=PAD 1..64
                int32_t srcCode = static_cast<int32_t>(std::round(clampFloat(p5, 0.0f, 1.0f) * 74.0f));
                const float* keyPtr = nullptr;
                bool hasKey = false;

                if (srcCode >= 1 && srcCode <= static_cast<int32_t>(NUM_MIXER_CHANNELS)) {
                    int32_t kCh = srcCode - 1;
                    if (kCh != static_cast<int32_t>(chIdx) && sidechainChannelHasSignal_[kCh]) {
                        keyPtr = sidechainChannelDry_[kCh];
                        hasKey = true;
                    }
                } else if (srcCode >= 11 && srcCode <= 10 + static_cast<int32_t>(NUM_PADS)) {
                    int32_t kPad = srcCode - 11;
                    if (kPad >= 0 && kPad < static_cast<int32_t>(NUM_PADS) && padActive && padActive[kPad]) {
                        keyPtr = padMixBuffers_[kPad];
                        hasKey = true;
                    }
                }

                const float p6 = slot.params[6].load(std::memory_order_relaxed);
                const float p7 = slot.params[7].load(std::memory_order_relaxed);
                sidechainPool_[pidx].processBlock(buf, keyPtr, hasKey, frames, p0, p1, p2, p3, p4, sr, alpha, p6, p7);
                slot.meterValues[0].store(sidechainPool_[pidx].meterBroad, std::memory_order_relaxed);
                for (int b = 0; b < 4; ++b) {
                    slot.meterValues[1 + b].store(sidechainPool_[pidx].meterBands[b], std::memory_order_relaxed);
                }
            }
            break;
        }
        case MixerPluginType::FREE_CLIP: {
            const float inGainDb = -12.0f + p0 * 36.0f;
            const float inGain = std::pow(10.0f, inGainDb * 0.05f);
            const float ceilDb = -18.0f + p1 * 18.0f;
            const float ceilLin = std::max(0.05f, std::pow(10.0f, ceilDb * 0.05f));
            const float invCeil = 1.0f / ceilLin;
            const int clipType = static_cast<int>(clampFloat(std::round(p2 * 5.0f), 0.0f, 5.0f));
            const float dpcAmt = clampFloat(p3, 0.0f, 1.0f);
            const float erosionAmt = clampFloat(p4, 0.0f, 1.0f);
            const float mix = clampFloat(p5, 0.0f, 1.0f);

            const float hpAlpha = 1.0f - std::exp(-2.0f * kPi * 2800.0f / sr);
            const float fastCoeff = 1.0f - std::exp(-1.0f / (0.0012f * sr));
            const float slowCoeff = 1.0f - std::exp(-1.0f / (0.028f * sr));
            const float erosionFreq = 1600.0f + erosionAmt * 5900.0f;
            const float erosionInc = 2.0f * kPi * erosionFreq / sr;
            const float erosionDrive = erosionAmt * erosionAmt * 0.45f;

            float blkInPeak = 0.0f;
            float blkOutPeak = 0.0f;
            float blkGrPeak = 0.0f;
            float blkDpcPeak = 0.0f;
            float blkEroPeak = 0.0f;

            auto shapeFn = [clipType](float u) noexcept -> float {
                switch (clipType) {
                    case 0: // HARD
                        return clampFloat(u, -1.0f, 1.0f);
                    case 1: { // QUINTIC (5th-order polynomial)
                        const float v = clampFloat(u * 0.8f, -1.0f, 1.0f);
                        return (v - (v * v * v * v * v) * 0.2f) * 1.25f;
                    }
                    case 2: { // CUBIC (3rd-order polynomial)
                        const float v = clampFloat(u / 1.5f, -1.0f, 1.0f);
                        return 1.5f * v - 0.5f * v * v * v;
                    }
                    case 3: // TANH (analog soft clip)
                        return std::tanh(u * 1.4f);
                    case 4: // ARCTAN (tube saturation)
                        return std::atan(u * 1.8f) * (2.0f / kPi);
                    case 5: // SIN (smooth sinusoidal curve)
                    default:
                        return std::sin(clampFloat(u, -1.0f, 1.0f) * (kPi * 0.5f));
                }
            };

            for (int32_t i = 0; i < frames; ++i) {
                const float dryL = buf[i * 2];
                const float dryR = buf[i * 2 + 1];
                float xL = dryL * inGain;
                float xR = dryR * inGain;

                // DPC: high-frequency transient punch (differential envelope on 2.8kHz HP split)
                slot.dpcHpStateL += (xL - slot.dpcHpStateL) * hpAlpha;
                slot.dpcHpStateR += (xR - slot.dpcHpStateR) * hpAlpha;
                const float hiL = xL - slot.dpcHpStateL;
                const float hiR = xR - slot.dpcHpStateR;
                const float hiMag = std::max(std::abs(hiL), std::abs(hiR));
                slot.dpcFastEnv += (hiMag - slot.dpcFastEnv) * (hiMag > slot.dpcFastEnv ? 0.65f : fastCoeff);
                slot.dpcSlowEnv += (hiMag - slot.dpcSlowEnv) * slowCoeff;
                const float transient = clampFloat((slot.dpcFastEnv - slot.dpcSlowEnv) * 7.5f, 0.0f, 1.0f);
                if (dpcAmt > 0.001f) {
                    const float boost = transient * dpcAmt * 2.8f;
                    xL += hiL * boost;
                    xR += hiR * boost;
                    if (transient * dpcAmt > blkDpcPeak) blkDpcPeak = transient * dpcAmt;
                }

                // Erosion: Ableton-style sine + xorshift noise high-freq grit scaled by signal level
                if (erosionAmt > 0.001f) {
                    slot.erosionPhase += erosionInc;
                    if (slot.erosionPhase >= 2.0f * kPi) slot.erosionPhase -= 2.0f * kPi;
                    uint32_t r = slot.erosionRng;
                    r ^= r << 13; r ^= r >> 17; r ^= r << 5;
                    slot.erosionRng = r;
                    const float noise = (static_cast<float>(r & 0xFFFFu) / 32768.0f) - 1.0f;
                    const float mod = std::sin(slot.erosionPhase) * 0.65f + noise * 0.35f;
                    const float eL = mod * std::abs(xL) * erosionDrive;
                    const float eR = mod * std::abs(xR) * erosionDrive;
                    xL += eL;
                    xR += eR;
                    const float eMag = std::max(std::abs(eL), std::abs(eR));
                    if (eMag > blkEroPeak) blkEroPeak = eMag;
                }

                const float prePeak = std::max(std::abs(xL), std::abs(xR));
                if (prePeak > blkInPeak) blkInPeak = prePeak;

                const float outL = sanitizeFloat(shapeFn(xL * invCeil) * ceilLin);
                const float outR = sanitizeFloat(shapeFn(xR * invCeil) * ceilLin);
                const float postPeak = std::max(std::abs(outL), std::abs(outR));
                if (postPeak > blkOutPeak) blkOutPeak = postPeak;
                if (prePeak > postPeak && prePeak > 1e-4f) {
                    const float gr = clampFloat((prePeak - postPeak) / prePeak, 0.0f, 1.0f);
                    if (gr > blkGrPeak) blkGrPeak = gr;
                }

                buf[i * 2]     = dryL * (1.0f - mix) + outL * mix;
                buf[i * 2 + 1] = dryR * (1.0f - mix) + outR * mix;
            }

            // Smooth meter ballistics for 30-60fps popup visualizer
            slot.freeClipInMeter      = (blkInPeak > slot.freeClipInMeter)   ? blkInPeak   : slot.freeClipInMeter * 0.84f;
            slot.freeClipOutMeter     = (blkOutPeak > slot.freeClipOutMeter) ? blkOutPeak  : slot.freeClipOutMeter * 0.84f;
            slot.freeClipGrMeter      = (blkGrPeak > slot.freeClipGrMeter)   ? blkGrPeak   : slot.freeClipGrMeter * 0.82f;
            slot.freeClipDpcMeter     = (blkDpcPeak > slot.freeClipDpcMeter) ? blkDpcPeak  : slot.freeClipDpcMeter * 0.80f;
            slot.freeClipErosionMeter = (blkEroPeak > slot.freeClipErosionMeter) ? blkEroPeak : slot.freeClipErosionMeter * 0.80f;

            slot.meterValues[0].store(clampFloat(slot.freeClipInMeter, 0.0f, 1.5f), std::memory_order_relaxed);
            slot.meterValues[1].store(clampFloat(slot.freeClipOutMeter, 0.0f, 1.5f), std::memory_order_relaxed);
            slot.meterValues[2].store(clampFloat(slot.freeClipGrMeter, 0.0f, 1.0f), std::memory_order_relaxed);
            slot.meterValues[3].store(clampFloat(slot.freeClipDpcMeter, 0.0f, 1.0f), std::memory_order_relaxed);
            slot.meterValues[4].store(clampFloat(slot.freeClipErosionMeter * 2.5f, 0.0f, 1.0f), std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::PRO_EQ_4V: {
            const int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_PROEQ_POOL) {
                const bool isMon = (static_cast<int32_t>(chIdx) == proEqMonitorCh_.load(std::memory_order_relaxed) &&
                                    static_cast<int32_t>(slotIdx) == proEqMonitorSlot_.load(std::memory_order_relaxed));
                uint32_t wStart = 0;
                if (isMon) {
                    wStart = proEqRingWriteIdx_.load(std::memory_order_relaxed);
                    for (int32_t i = 0; i < frames; ++i) {
                        proEqPreRing_[(wStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (buf[i * 2] + buf[i * 2 + 1]);
                    }
                }
                proEqPool_[pidx].processBlock(buf, frames, slot.params, sr);
                if (isMon) {
                    for (int32_t i = 0; i < frames; ++i) {
                        proEqPostRing_[(wStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (buf[i * 2] + buf[i * 2 + 1]);
                    }
                    proEqRingWriteIdx_.store((wStart + static_cast<uint32_t>(frames)) & EQ_RING_MASK, std::memory_order_release);
                }
                slot.meterValues[0].store(proEqPool_[pidx].liveMidRms.load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[1].store(proEqPool_[pidx].liveSideRms.load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[2].store(clampFloat(proEqPool_[pidx].liveTotalSupDb.load(std::memory_order_relaxed) / 12.0f, 0.0f, 1.0f), std::memory_order_relaxed);
                slot.meterValues[3].store(clampFloat(-proEqPool_[pidx].liveResCutDb[1].load(std::memory_order_relaxed) / 12.0f, 0.0f, 1.0f), std::memory_order_relaxed);
                slot.meterValues[4].store(clampFloat(-proEqPool_[pidx].liveResCutDb[4].load(std::memory_order_relaxed) / 12.0f, 0.0f, 1.0f), std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::OTT: {
            const int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_OTT_POOL) {
                ottPool_[pidx].processBlock(buf, frames, slot.params, sr);
                const OttPoolItem& o = ottPool_[pidx];
                slot.meterValues[0].store(o.meterPost[0].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[1].store(o.meterPost[1].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[2].store(o.meterPost[2].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[3].store(clampFloat(std::max(0.0f, o.meterDelta[1].load(std::memory_order_relaxed)), 0.0f, 1.0f), std::memory_order_relaxed);
                slot.meterValues[4].store(clampFloat(std::max(0.0f, -o.meterDelta[1].load(std::memory_order_relaxed)), 0.0f, 1.0f), std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::VULF_COMP: {
            const int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_VULF_POOL) {
                vulfPool_[pidx].processBlock(buf, frames, slot.params, sr);
                const VulfCompPoolItem& v = vulfPool_[pidx];
                slot.meterValues[0].store(v.meterIn, std::memory_order_relaxed);
                slot.meterValues[1].store(v.meterOut, std::memory_order_relaxed);
                slot.meterValues[2].store(v.meterGr, std::memory_order_relaxed);
                slot.meterValues[3].store(v.meterWow, std::memory_order_relaxed);
                slot.meterValues[4].store(v.meterSat, std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::GHZ_TAPE: {
            const int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_TAPE_POOL) {
                tapePool_[pidx].processBlock(buf, frames, slot.params, sr);
                const GhzTapePoolItem& t = tapePool_[pidx];
                slot.meterValues[0].store(t.meterIn, std::memory_order_relaxed);
                slot.meterValues[1].store(t.meterOut, std::memory_order_relaxed);
                slot.meterValues[2].store(t.meterSat, std::memory_order_relaxed);
                slot.meterValues[3].store(t.meterWowPhase, std::memory_order_relaxed);
                slot.meterValues[4].store(t.meterFlut, std::memory_order_relaxed);
            }
            break;
        }
        case MixerPluginType::GHZ_TUPE: {
            slot.ghzTupe.processBlock(buf, frames, slot.params, sr);
            slot.meterValues[0].store(slot.ghzTupe.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.ghzTupe.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.ghzTupe.meterGlow, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.ghzTupe.meterTape, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.ghzTupe.meterThd, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::PUNCHER: {
            slot.puncherDsp.processBlock(buf, frames, slot.params, sr);
            slot.meterValues[0].store(slot.puncherDsp.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.puncherDsp.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.puncherDsp.meterTransient, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.puncherDsp.meterSustain, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.puncherDsp.meterGain, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::TRANSIENT_STEREO: {
            slot.transientStereoDsp.processBlock(buf, frames, slot.params, sr);
            slot.meterValues[0].store(slot.transientStereoDsp.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.transientStereoDsp.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.transientStereoDsp.meterTransient, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.transientStereoDsp.meterWidth, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.transientStereoDsp.meterSide, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::KARBURATOR: {
            slot.karburatorDsp.processBlock(buf, frames, slot.params, sr);
            slot.meterValues[0].store(slot.karburatorDsp.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.karburatorDsp.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.karburatorDsp.meterDrive, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.karburatorDsp.meterCorr, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.karburatorDsp.meterGuard, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::EXCITER_X: {
            const int16_t pidx = slot.poolIndex;
            if (pidx >= 0 && static_cast<size_t>(pidx) < MAX_CHAN_EXCITER_X_POOL) {
                const bool isMon = (static_cast<int32_t>(chIdx) == proEqMonitorCh_.load(std::memory_order_relaxed) &&
                                    static_cast<int32_t>(slotIdx) == proEqMonitorSlot_.load(std::memory_order_relaxed));
                uint32_t wStart = 0;
                if (isMon) {
                    wStart = proEqRingWriteIdx_.load(std::memory_order_relaxed);
                    for (int32_t i = 0; i < frames; ++i) {
                        proEqPreRing_[(wStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (buf[i * 2] + buf[i * 2 + 1]);
                    }
                }
                exciterXPool_[pidx].processBlock(buf, frames, slot.params, sr);
                if (isMon) {
                    for (int32_t i = 0; i < frames; ++i) {
                        proEqPostRing_[(wStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (buf[i * 2] + buf[i * 2 + 1]);
                    }
                    proEqRingWriteIdx_.store((wStart + static_cast<uint32_t>(frames)) & EQ_RING_MASK, std::memory_order_release);
                }
                const ExciterXPoolItem& ex = exciterXPool_[pidx];
                slot.meterValues[0].store(ex.liveExciteLevel[0].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[1].store(ex.liveExciteLevel[1].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[2].store(ex.liveExciteLevel[2].load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[3].store(ex.liveStereoRatio.load(std::memory_order_relaxed), std::memory_order_relaxed);
                slot.meterValues[4].store(
                    std::max(ex.liveMidRms[1].load(std::memory_order_relaxed), ex.liveSideRms[1].load(std::memory_order_relaxed)),
                    std::memory_order_relaxed
                );
            }
            break;
        }
        case MixerPluginType::SUPER_COMP: {
            slot.superCompDsp.processBlock(buf, frames, slot.params, sr, alpha);
            slot.meterValues[0].store(slot.superCompDsp.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.superCompDsp.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.superCompDsp.meterGrNorm, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.superCompDsp.meterArcNorm, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.superCompDsp.meterWarm, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::TRANSIENT_SHAPE: {
            slot.transientShapeDsp.processBlock(buf, frames, slot.params, sr, alpha);
            slot.meterValues[0].store(slot.transientShapeDsp.meterIn, std::memory_order_relaxed);
            slot.meterValues[1].store(slot.transientShapeDsp.meterOut, std::memory_order_relaxed);
            slot.meterValues[2].store(slot.transientShapeDsp.meterTransient, std::memory_order_relaxed);
            slot.meterValues[3].store(slot.transientShapeDsp.meterSustain, std::memory_order_relaxed);
            slot.meterValues[4].store(slot.transientShapeDsp.meterGainDelta, std::memory_order_relaxed);
            break;
        }
        case MixerPluginType::NONE:
        default:
            break;
    }
    if (msMode != 0 && frames <= static_cast<int32_t>(MAX_AUDIO_CHUNK_FRAMES)) {
        constexpr float kInvSqrt2 = 0.70710678f;
        for (int32_t i = 0; i < frames; ++i) {
            float proc = 0.5f * (buf[i * 2] + buf[i * 2 + 1]);
            float other = msOtherBuf[i];
            float m = (msMode == 1) ? proc : other;
            float s = (msMode == 1) ? other : proc;
            buf[i * 2]     = sanitizeFloat((m + s) * kInvSqrt2);
            buf[i * 2 + 1] = sanitizeFloat((m - s) * kInvSqrt2);
        }
    }

    // Smart Disable tail countdown: sleep plugin cleanly once both input & output stay silent past grace tail
    if (smartEnabled && !isMonitoredEq) {
        constexpr float kSmartThresh = 0.00025f;
        if (smartInPeak <= kSmartThresh) {
            float outPeak = 0.0f;
            const int32_t totalSamps = frames * 2;
            for (int32_t i = 0; i < totalSamps; ++i) {
                const float a = std::abs(buf[i]);
                if (a > outPeak) outPeak = a;
            }
            if (outPeak <= kSmartThresh) {
                const bool isTailPlugin = (slot.activeType == MixerPluginType::REVERB ||
                                           slot.activeType == MixerPluginType::DELAY ||
                                           slot.activeType == MixerPluginType::CHORUS ||
                                           slot.activeType == MixerPluginType::SIDECHAIN);
                const float tailGraceSec = hyperFocus ? 1.2f : 3.5f;
                const float dryGraceSec = hyperFocus ? 0.35f : 1.2f;
                const uint32_t graceFrames = static_cast<uint32_t>(sr * (isTailPlugin ? tailGraceSec : dryGraceSec));
                slot.silentFrames += static_cast<uint32_t>(frames);
                if (slot.silentFrames >= graceFrames) {
                    slot.smartSleeping.store(1, std::memory_order_relaxed);
                }
            } else {
                slot.silentFrames = 0;
            }
        }
    }
}

void AudioEngine::renderOutputChunk(float* chunkOut, int32_t outFrames, int32_t osFactor, int32_t resampleQuality) noexcept {
    if (osFactor <= 1) {
        renderAudioChunk(chunkOut, outFrames, resampleQuality);
        return;
    }
    const int32_t os = (osFactor >= 4) ? 4 : 2;
    const int32_t baseSr = (sampleRate_ > 0) ? sampleRate_ : 48000;
    const int32_t maxOutPerPass = std::max(1, MAX_AUDIO_CHUNK_FRAMES / os);

    // Precompute linear-phase 31-tap Blackman-windowed sinc anti-aliasing FIR filter
    // Cutoff = 0.45 * (baseSr / (baseSr * os)) = 0.45 / os (Nyquist-safe, razor-sharp highs!)
    constexpr int32_t kTaps = DECIM_FIR_TAPS;
    constexpr int32_t kHalf = kTaps / 2;
    constexpr int32_t kMask = DECIM_FIR_RING - 1;
    const float fc = 0.45f / static_cast<float>(os);
    float fir[kTaps];
    float firSum = 0.0f;
    for (int32_t t = 0; t < kTaps; ++t) {
        float m = static_cast<float>(t - kHalf);
        float sinc = (std::abs(m) < 1e-6f) ? (2.0f * fc) : (std::sin(2.0f * kPi * fc * m) / (kPi * m));
        float w = 0.42f - 0.50f * std::cos(2.0f * kPi * static_cast<float>(t) / static_cast<float>(kTaps - 1))
                + 0.08f * std::cos(4.0f * kPi * static_cast<float>(t) / static_cast<float>(kTaps - 1));
        fir[t] = sinc * w;
        firSum += fir[t];
    }
    if (firSum > 1e-6f) {
        const float inv = 1.0f / firSum;
        for (int32_t t = 0; t < kTaps; ++t) fir[t] *= inv;
    }

    sampleRate_ = baseSr * os;
    int32_t done = 0;
    while (done < outFrames) {
        int32_t outSlice = std::min(maxOutPerPass, outFrames - done);
        int32_t subFrames = outSlice * os;
        renderAudioChunk(osScratchBuffer_, subFrames, resampleQuality);

        float* dst = chunkOut + (done * 2);
        for (int32_t i = 0; i < outSlice; ++i) {
            int32_t subBase = i * os;
            for (int32_t s = 0; s < os; ++s) {
                decimFirIdx_ = (decimFirIdx_ + 1) & kMask;
                decimFirL_[decimFirIdx_] = sanitizeFloat(osScratchBuffer_[(subBase + s) * 2]);
                decimFirR_[decimFirIdx_] = sanitizeFloat(osScratchBuffer_[(subBase + s) * 2 + 1]);
            }
            float accL = 0.0f, accR = 0.0f;
            for (int32_t t = 0; t < kTaps; ++t) {
                int32_t idx = (decimFirIdx_ - t) & kMask;
                accL += decimFirL_[idx] * fir[t];
                accR += decimFirR_[idx] * fir[t];
            }
            dst[i * 2]     = accL;
            dst[i * 2 + 1] = accR;
        }
        done += outSlice;
    }
    sampleRate_ = baseSr;
}

void AudioEngine::renderAudioChunk(float* chunkOut, int32_t chunkFrames, int32_t resampleQuality) noexcept {
    const float sr = static_cast<float>(sampleRate_ > 0 ? sampleRate_ : 48000);
    if (sr != cachedAlphaSr_) {
        cachedAlphaSr_ = sr;
        cachedAlpha_ = 1.0f - std::exp(-1.0f / (0.010f * sr));
    }
    const float alpha = cachedAlpha_;
    const float curBpm = std::max(40.0f, std::min(300.0f, bpm_.load(std::memory_order_relaxed)));

    totalRenderedFrames_ += static_cast<uint64_t>(std::max(0, chunkFrames));
    std::memset(chunkOut, 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));

    // Sync wait-free live pad modulation atomics onto padConfigs_ and sounding voices (zero queue lag!)
    for (size_t p = 0; p < NUM_PADS; ++p) {
        if (padLiveModDirty_[p].exchange(0, std::memory_order_acquire) != 0) {
            padConfigs_[p].pitchSemitones = padLivePitch_[p].load(std::memory_order_relaxed);
            padConfigs_[p].gain = padLiveGain_[p].load(std::memory_order_relaxed);
            padConfigs_[p].pan = padLivePan_[p].load(std::memory_order_relaxed);
            padConfigs_[p].filterCutoffHz = padLiveFilterCutoff_[p].load(std::memory_order_relaxed);
            padConfigs_[p].filterRes = padLiveFilterRes_[p].load(std::memory_order_relaxed);
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                if (voices_[v].active && voices_[v].padIndex == p) {
                    voices_[v].updateLiveModulation(padConfigs_[p]);
                }
            }
        }
    }

    bool channelActive[NUM_MIXER_CHANNELS]{false};
    bool padActive[NUM_PADS]{false};
    for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
        if (voices_[v].active) {
            uint8_t p = voices_[v].padIndex % NUM_PADS;
            if (!padActive[p]) {
                std::memset(padMixBuffers_[p], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
                padActive[p] = true;
            }
        }
    }

    // 1. Render Voices & Sequencer timing into per-pad mix buffers (sample-accurate 32nd ticks + micro-shift)
    bool playing = isPlaying_.load(std::memory_order_acquire);
    bool songMode = timelineSongMode_.load(std::memory_order_relaxed);
    bool anyTimelineSolo = false;
    for (size_t tr = 0; tr < MAX_TIMELINE_TRACKS; ++tr) {
        if (timelineTracks_[tr].solo.load(std::memory_order_relaxed) != 0) {
            anyTimelineSolo = true;
            break;
        }
    }

    if (!playing) {
        if (wasPlaying_) {
            wasPlaying_ = false;
            clearScheduledTriggers();
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                activeGateFrames_[v] = 0;
            }
            timelineBeatPos_ = 0.0;
            timelinePlayheadBeat_.store(0.0f, std::memory_order_relaxed);
        }
        for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
            if (voices_[v].active) {
                uint8_t p = voices_[v].padIndex % NUM_PADS;
                voices_[v].renderAdd(padMixBuffers_[p], chunkFrames, curBpm, resampleQuality);
            }
        }
    } else if (songMode) {
        // FL Studio Song / Timeline Arrangement Mode (audio tracks + placed pattern clips)
        float liveBpm = curBpm;
        double beatsPerFrame = static_cast<double>(liveBpm) / (60.0 * static_cast<double>(sr));
        const TimelineArrangementSnapshot& arr = arrangementBuffers_[activeArrangementBuf_.load(std::memory_order_acquire)];

        if (!wasPlaying_) {
            wasPlaying_ = true;
            clearScheduledTriggers();
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                activeGateFrames_[v] = 0;
            }
        }

        double beat0 = timelineBeatPos_;
        double beat1 = beat0 + static_cast<double>(chunkFrames) * beatsPerFrame;
        bool loopOn = timelineLoopEnabled_.load(std::memory_order_relaxed);
        double loopEnd = static_cast<double>(std::max(1.0f, timelineLoopEndBeat_.load(std::memory_order_relaxed)));

        evaluateAutomationAtBeat(beat0, true, activePatternIndex_.load(std::memory_order_relaxed), 4.0);

        std::memset(directOutScratch_, 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
        for (size_t tr = 0; tr < MAX_TIMELINE_TRACKS; ++tr) {
            const bool bypassMaster = (timelineTracks_[tr].bypassMasterFx.load(std::memory_order_acquire) != 0);
            const int32_t mCh = timelineTracks_[tr].mixerChannel.load(std::memory_order_acquire);
            float* targetBuf;
            if (bypassMaster) {
                targetBuf = directOutScratch_;
            } else if (mCh >= 0 && mCh < static_cast<int32_t>(NUM_MIXER_CHANNELS)) {
                if (!channelActive[mCh]) {
                    std::memset(channelMixBuffers_[mCh], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
                    channelActive[mCh] = true;
                }
                targetBuf = channelMixBuffers_[mCh];
            } else {
                targetBuf = chunkOut;
            }
            timelineTracks_[tr].renderAdd(targetBuf, chunkFrames, beat0, liveBpm, sr, anyTimelineSolo, resampleQuality);
        }

        if (loopOn && beat0 < loopEnd && beat1 >= loopEnd) {
            scheduleTimelineArrangementBeatInterval(beat0, loopEnd, beatsPerFrame, arr);
            double wrappedEnd = std::fmod(beat1, loopEnd);
            scheduleTimelineArrangementBeatInterval(0.0, wrappedEnd, beatsPerFrame, arr);
            timelineBeatPos_ = wrappedEnd;
        } else {
            if (loopOn && beat0 >= loopEnd) {
                beat0 = std::fmod(beat0, loopEnd);
                beat1 = beat0 + static_cast<double>(chunkFrames) * beatsPerFrame;
            }
            scheduleTimelineArrangementBeatInterval(beat0, beat1, beatsPerFrame, arr);
            timelineBeatPos_ = beat1;
        }
        timelinePlayheadBeat_.store(static_cast<float>(timelineBeatPos_), std::memory_order_relaxed);

        // Metronome click on quarter-note beat crossings if enabled
        if (metronomeEnabled_.load(std::memory_order_relaxed)) {
            int32_t b0 = static_cast<int32_t>(std::floor(beat0));
            int32_t b1 = static_cast<int32_t>(std::floor(timelineBeatPos_));
            if (b1 != b0) {
                bool isDownbeat = (b1 % 4 == 0);
                float freq = isDownbeat ? 1760.0f : 880.0f;
                metronomePhase_ = 0.0f;
                metronomePhaseInc_ = 2.0f * kPi * freq / sr;
                metronomeAmp_ = isDownbeat ? 0.80f : 0.50f;
                metronomeDecay_ = std::exp(-1.0f / (0.012f * sr));
            }
        }

        int32_t framesRendered = 0;
        while (framesRendered < chunkFrames) {
            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s) && scheduledTriggers_[s].delayFrames <= 0) {
                        const auto trig = scheduledTriggers_[s];
                        scheduledTriggers_[s].used = false;
                        scheduledTriggers_.releaseIndex(s);
                        triggerPadImmediate(trig.pad, trig.velocity, trig.gateHoldFrames, trig.pitchOffset);
                    }
                }
            }
            int32_t framesThisSlice = chunkFrames - framesRendered;
            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s) && scheduledTriggers_[s].delayFrames > 0 && scheduledTriggers_[s].delayFrames < framesThisSlice) {
                        framesThisSlice = scheduledTriggers_[s].delayFrames;
                    }
                }
            }
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                if (voices_[v].active && activeGateFrames_[v] > 0 && activeGateFrames_[v] < framesThisSlice) {
                    framesThisSlice = activeGateFrames_[v];
                }
            }
            if (framesThisSlice <= 0) framesThisSlice = 1;

            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                if (voices_[v].active) {
                    uint8_t p = voices_[v].padIndex % NUM_PADS;
                    if (!padActive[p]) {
                        std::memset(padMixBuffers_[p], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
                        padActive[p] = true;
                    }
                    voices_[v].renderAdd(padMixBuffers_[p] + (framesRendered * 2), framesThisSlice, liveBpm, resampleQuality);
                    if (activeGateFrames_[v] > 0) {
                        activeGateFrames_[v] -= framesThisSlice;
                        if (activeGateFrames_[v] <= 0) {
                            activeGateFrames_[v] = 0;
                            voices_[v].noteOff();
                        }
                    }
                } else {
                    activeGateFrames_[v] = 0;
                }
            }

            renderMetronome(chunkOut + (framesRendered * 2), framesThisSlice);

            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s)) {
                        scheduledTriggers_[s].delayFrames -= framesThisSlice;
                    }
                }
            }
            framesRendered += framesThisSlice;
        }
    } else {
        float liveBpm = curBpm;
        float curSwing = std::max(0.0f, std::min(0.75f, swing_.load(std::memory_order_relaxed)));
        double baseStep16Frames = (static_cast<double>(sr) * 60.0) / (static_cast<double>(liveBpm) * 4.0);
        int32_t patLen = patternLength_.load(std::memory_order_relaxed);
        if (patLen <= 0 || patLen > static_cast<int32_t>(MAX_STEPS)) patLen = 16;
        int32_t totalTicks = patLen * 2;

        if (!wasPlaying_) {
            wasPlaying_ = true;
            currentTick_ = 0;
            stepFrameCounter_ = 0.0;
            timelineBeatPos_ = 0.0;
            timelinePlayheadBeat_.store(0.0f, std::memory_order_relaxed);
            clearScheduledTriggers();
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                activeGateFrames_[v] = 0;
            }
            currentPlayheadStep_.store(0, std::memory_order_relaxed);
            currentPlayheadFloat_.store(0.0f, std::memory_order_relaxed);
            scheduleTickBoundary(0, baseStep16Frames, curSwing, totalTicks);
        }

        // Evaluate Pattern-Exclusive automation clips locked to the looping pattern beat
        {
            const int32_t step16Eval = currentTick_ / 2;
            const double curStep16LenEval = (step16Eval % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                                  : (baseStep16Frames * (1.0 - curSwing));
            const double tickLenEval = std::max(1.0, curStep16LenEval * 0.5);
            const double fracEval = std::max(0.0, std::min(0.999, stepFrameCounter_ / tickLenEval));
            const double patternBeatEval = (static_cast<double>(currentTick_) + fracEval) * 0.125;
            evaluateAutomationAtBeat(
                patternBeatEval,
                false,
                activePatternIndex_.load(std::memory_order_relaxed),
                static_cast<double>(patLen) * 0.25
            );
        }

        // Render Timeline audio tracks synced to continuous song beat position (routed to Mixer CH or Master)
        for (size_t tr = 0; tr < MAX_TIMELINE_TRACKS; ++tr) {
            const bool bypassMaster = (timelineTracks_[tr].bypassMasterFx.load(std::memory_order_acquire) != 0);
            const int32_t mCh = timelineTracks_[tr].mixerChannel.load(std::memory_order_acquire);
            float* targetBuf;
            if (bypassMaster) {
                targetBuf = chunkOut;
            } else if (mCh >= 0 && mCh < static_cast<int32_t>(NUM_MIXER_CHANNELS)) {
                if (!channelActive[mCh]) {
                    std::memset(channelMixBuffers_[mCh], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
                    channelActive[mCh] = true;
                }
                targetBuf = channelMixBuffers_[mCh];
            } else {
                targetBuf = chunkOut;
            }
            timelineTracks_[tr].renderAdd(targetBuf, chunkFrames, timelineBeatPos_, liveBpm, sr, anyTimelineSolo, resampleQuality);
        }
        timelineBeatPos_ += (static_cast<double>(chunkFrames) * static_cast<double>(liveBpm)) / (60.0 * static_cast<double>(sr));
        timelinePlayheadBeat_.store(static_cast<float>(timelineBeatPos_), std::memory_order_relaxed);

        int32_t framesRendered = 0;
        while (framesRendered < chunkFrames) {
            // Fire any scheduled micro-shifted triggers whose countdown hit <= 0
            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s) && scheduledTriggers_[s].delayFrames <= 0) {
                        const auto trig = scheduledTriggers_[s];
                        scheduledTriggers_[s].used = false;
                        scheduledTriggers_.releaseIndex(s);
                        triggerPadImmediate(trig.pad, trig.velocity, trig.gateHoldFrames, trig.pitchOffset);
                    }
                }
            }

            int32_t step16 = currentTick_ / 2;
            double curStep16Len = (step16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                    : (baseStep16Frames * (1.0 - curSwing));
            double tickLen = std::max(1.0, curStep16Len * 0.5);

            int32_t framesLeftInTick = static_cast<int32_t>(std::ceil(tickLen - stepFrameCounter_));
            if (framesLeftInTick <= 0) framesLeftInTick = 1;

            int32_t framesThisSlice = std::min(chunkFrames - framesRendered, framesLeftInTick);

            // Split slice at nearest scheduled micro-shift trigger for sample-exact timing
            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s) && scheduledTriggers_[s].delayFrames > 0) {
                        if (scheduledTriggers_[s].delayFrames < framesThisSlice) {
                            framesThisSlice = scheduledTriggers_[s].delayFrames;
                        }
                    }
                }
            }
            // Split slice at nearest active Gate note-off
            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                if (voices_[v].active && activeGateFrames_[v] > 0 && activeGateFrames_[v] < framesThisSlice) {
                    framesThisSlice = activeGateFrames_[v];
                }
            }
            if (framesThisSlice <= 0) framesThisSlice = 1;

            for (size_t v = 0; v < VOICE_POOL_SIZE; ++v) {
                if (voices_[v].active) {
                    uint8_t p = voices_[v].padIndex % NUM_PADS;
                    if (!padActive[p]) {
                        std::memset(padMixBuffers_[p], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
                        padActive[p] = true;
                    }
                    voices_[v].renderAdd(padMixBuffers_[p] + (framesRendered * 2), framesThisSlice, liveBpm, resampleQuality);
                    if (activeGateFrames_[v] > 0) {
                        activeGateFrames_[v] -= framesThisSlice;
                        if (activeGateFrames_[v] <= 0) {
                            activeGateFrames_[v] = 0;
                            voices_[v].noteOff();
                        }
                    }
                } else {
                    activeGateFrames_[v] = 0;
                }
            }

            renderMetronome(chunkOut + (framesRendered * 2), framesThisSlice);

            // Advance countdowns for pending shifted triggers
            if (!scheduledTriggers_.isEmpty()) {
                for (size_t s = 0; s < MAX_SCHEDULED_TRIGGERS; ++s) {
                    if (scheduledTriggers_.isInUse(s)) {
                        scheduledTriggers_[s].delayFrames -= framesThisSlice;
                    }
                }
            }

            framesRendered += framesThisSlice;
            stepFrameCounter_ += framesThisSlice;

            if (stepFrameCounter_ >= tickLen) {
                stepFrameCounter_ -= tickLen;
                currentTick_ = (currentTick_ + 1) % totalTicks;
                currentPlayheadStep_.store(currentTick_ / 2, std::memory_order_relaxed);
                scheduleTickBoundary(currentTick_, baseStep16Frames, curSwing, totalTicks);
            }
        }

        // Store smooth continuous 16th-step playhead position (0.0 .. patternLength)
        int32_t step16 = currentTick_ / 2;
        double curStep16Len = (step16 % 2 == 0) ? (baseStep16Frames * (1.0 + curSwing))
                                                : (baseStep16Frames * (1.0 - curSwing));
        double tickLen = std::max(1.0, curStep16Len * 0.5);
        double frac = std::max(0.0, std::min(0.999, stepFrameCounter_ / tickLen));
        currentPlayheadFloat_.store(static_cast<float>(currentTick_ + frac) * 0.5f, std::memory_order_relaxed);
    }

    // 1c. Render active SYNFONEX wavetable synth voices directly into per-pad mix buffers
    {
        float sxPitch[NUM_PADS];
        float sxGain[NUM_PADS];
        float sxPan[NUM_PADS];
        for (size_t p = 0; p < NUM_PADS; ++p) {
            sxPitch[p] = padConfigs_[p].pitchSemitones;
            sxGain[p] = padConfigs_[p].gain;
            sxPan[p] = padConfigs_[p].pan;
        }
        currentParams_[PARAM_MASTER_PITCH] = params_[PARAM_MASTER_PITCH].load(std::memory_order_relaxed);
        synfonexBank_.renderIntoPadBuffers<MAX_AUDIO_CHUNK_FRAMES * 2>(
            padMixBuffers_,
            padActive,
            chunkFrames,
            sr,
            currentParams_[PARAM_MASTER_PITCH],
            sxPitch,
            sxGain,
            sxPan
        );
    }

    // Check which mixer channels have pad audio OR active time-based FX tails (Delay/Reverb/Chorus)
    for (size_t c = 0; c < NUM_MIXER_CHANNELS; ++c) {
        bool hasTailFx = false;
        for (size_t s = 0; s < NUM_MIXER_SLOTS; ++s) {
            auto t = mixerChannels_[c].slots[s].activeType;
            if (t == MixerPluginType::DELAY || t == MixerPluginType::REVERB || t == MixerPluginType::CHORUS) {
                hasTailFx = true;
                break;
            }
        }
        if (hasTailFx && !channelActive[c]) {
            std::memset(channelMixBuffers_[c], 0, static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
            channelActive[c] = true;
        }
    }

    // 2. Per-Pad Mini Sidechain Key Envelope Pre-Pass (zero allocations, multi-source bitmask)
    uint64_t activePadMask = 0ULL;
    for (size_t p = 0; p < NUM_PADS; ++p) {
        if (!padActive[p]) {
            scPadChunkEnv_[p] = 0.0f;
            continue;
        }
        activePadMask |= (uint64_t(1) << p);
        const float* pBuf = padMixBuffers_[p];
        float peak = 0.0f;
        for (int32_t i = 0; i < chunkFrames; ++i) {
            const float a = std::max(std::fabs(pBuf[i * 2]), std::fabs(pBuf[i * 2 + 1]));
            if (a > peak) peak = a;
        }
        scPadChunkEnv_[p] = peak;
    }

    // 2.1 Apply Per-Pad 3-Band EQ (with Dynamic & Mask EQ) + Mini Sidechain & Route each Pad to MAIN (-1) or Mixer Channel (0..9)
    const int32_t monPadIdx = eqMonitorPad_.load(std::memory_order_relaxed);
    bool capturedMonitorThisChunk = false;
    const float scMaskCoeff = clampFloat(1.0f - std::exp(-2.0f * 3.14159265f * 1400.0f / std::max(8000.0f, sr)), 0.01f, 0.85f);
    const float scAdaptCoeff = clampFloat(1.0f - std::exp(-2.0f * 3.14159265f * 900.0f / std::max(8000.0f, sr)), 0.01f, 0.75f);

    for (size_t p = 0; p < NUM_PADS; ++p) {
        const uint64_t srcMask = scSrcMask_[p].load(std::memory_order_relaxed);
        const float duckAmt = scDuckAmt_[p].load(std::memory_order_relaxed);
        const float maskAmt = scMaskAmt_[p].load(std::memory_order_relaxed);
        const float adaptAmt = scAdaptAmt_[p].load(std::memory_order_relaxed);
        if (srcMask != 0ULL && (duckAmt > 0.001f || maskAmt > 0.001f)) {
            uint64_t activeSources = srcMask & activePadMask;
            float keyPeak = 0.0f;
            while (activeSources != 0ULL) {
                const unsigned long sIdx = static_cast<unsigned long>(__builtin_ctzll(activeSources));
                activeSources &= (activeSources - 1ULL);
                if (sIdx < NUM_PADS && scPadChunkEnv_[sIdx] > keyPeak) {
                    keyPeak = scPadChunkEnv_[sIdx];
                }
            }
            const float relMsRaw = scReleaseMs_[p].load(std::memory_order_relaxed);
            const float relMs = (relMsRaw < 1.0f) ? 120.0f : relMsRaw;
            const float chunkMs = (static_cast<float>(chunkFrames) * 1000.0f) / std::max(8000.0f, sr);
            const float attCoef = clampFloat(1.0f - std::exp(-chunkMs / 2.5f), 0.1f, 1.0f);
            const float relCoef = clampFloat(1.0f - std::exp(-chunkMs / std::max(15.0f, relMs)), 0.01f, 1.0f);
            const float target = clampFloat(keyPeak * 1.45f, 0.0f, 1.0f);
            if (target > scEnv_[p]) scEnv_[p] += (target - scEnv_[p]) * attCoef;
            else scEnv_[p] += (target - scEnv_[p]) * relCoef;
            scGrRead_[p].store(clampFloat(scEnv_[p] * std::max(duckAmt, maskAmt), 0.0f, 1.0f), std::memory_order_relaxed);
            scKeyPeakRead_[p].store(clampFloat(keyPeak * 1.45f, 0.0f, 1.5f), std::memory_order_relaxed);
        } else {
            scEnv_[p] *= 0.80f;
            scGrRead_[p].store(0.0f, std::memory_order_relaxed);
            // Still report key peak if a trigger pad is assigned so the visualizer reacts immediately
            float keyPeak = 0.0f;
            if (srcMask != 0ULL) {
                uint64_t activeSources = srcMask & activePadMask;
                while (activeSources != 0ULL) {
                    const unsigned long sIdx = static_cast<unsigned long>(__builtin_ctzll(activeSources));
                    activeSources &= (activeSources - 1ULL);
                    if (sIdx < NUM_PADS && scPadChunkEnv_[sIdx] > keyPeak) {
                        keyPeak = scPadChunkEnv_[sIdx];
                    }
                }
            }
            scKeyPeakRead_[p].store(clampFloat(keyPeak * 1.45f, 0.0f, 1.5f), std::memory_order_relaxed);
        }
        scTargetPeakRead_[p].store(padActive[p] ? clampFloat(scPadChunkEnv_[p] * 1.25f, 0.0f, 1.5f) : 0.0f, std::memory_order_relaxed);

        if (!padActive[p]) continue;

        float* pBuf = padMixBuffers_[p];
        const bool isMonitored = (static_cast<int32_t>(p) == monPadIdx);
        uint32_t monWriteStart = 0;
        if (isMonitored) {
            monWriteStart = eqRingWriteIdx_.load(std::memory_order_relaxed);
            for (int32_t i = 0; i < chunkFrames; ++i) {
                eqPreRing_[(monWriteStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (pBuf[i * 2] + pBuf[i * 2 + 1]);
            }
        }

        // Apply per-pad Mini Sidechain DSP: DUCK + dynamic mid MASK + Gullfoss-style ADAPT tonal balance
        if (scEnv_[p] > 0.002f && (duckAmt > 0.001f || maskAmt > 0.001f)) {
            const float gainDuck = clampFloat(1.0f - scEnv_[p] * duckAmt * 0.96f, 0.04f, 1.0f);
            const float maskDip = clampFloat(scEnv_[p] * maskAmt * 0.85f, 0.0f, 0.85f);
            float lpL = scMaskLpL_[p];
            float lpR = scMaskLpR_[p];
            for (int32_t i = 0; i < chunkFrames; ++i) {
                float sL = pBuf[i * 2];
                float sR = pBuf[i * 2 + 1];
                if (maskDip > 0.002f) {
                    lpL += scMaskCoeff * (sL - lpL);
                    lpR += scMaskCoeff * (sR - lpR);
                    const float hiL = sL - lpL;
                    const float hiR = sR - lpR;
                    // Dip upper-mid/presence masking band smoothly so vocals/synths stay clear under kick/snare
                    sL = lpL + hiL * (1.0f - maskDip * 0.72f);
                    sR = lpR + hiR * (1.0f - maskDip * 0.72f);
                }
                pBuf[i * 2] = sL * gainDuck;
                pBuf[i * 2 + 1] = sR * gainDuck;
            }
            scMaskLpL_[p] = lpL;
            scMaskLpR_[p] = lpR;
        }
        if (adaptAmt > 0.005f) {
            float lpL = scAdaptLpL_[p];
            float lpR = scAdaptLpR_[p];
            float eLo = scAdaptEnvLo_[p];
            float eHi = scAdaptEnvHi_[p];
            const float envAlpha = 0.005f;
            for (int32_t i = 0; i < chunkFrames; ++i) {
                const float sL = pBuf[i * 2];
                const float sR = pBuf[i * 2 + 1];
                lpL += scAdaptCoeff * (sL - lpL);
                lpR += scAdaptCoeff * (sR - lpR);
                const float hiL = sL - lpL;
                const float hiR = sR - lpR;
                const float loMag = 0.5f * (std::fabs(lpL) + std::fabs(lpR));
                const float hiMag = 0.5f * (std::fabs(hiL) + std::fabs(hiR));
                eLo += (loMag - eLo) * envAlpha;
                eHi += (hiMag - eHi) * envAlpha;
                const float sum = eLo + eHi + 1e-4f;
                const float hiRatio = eHi / sum;
                // Gentle Gullfoss-like recover/tame tilt around 0.48 balanced ratio
                const float tilt = clampFloat((0.48f - hiRatio) * 1.4f, -0.45f, 0.45f) * adaptAmt;
                const float hiGain = 1.0f + tilt;
                const float loGain = 1.0f - tilt * 0.45f;
                pBuf[i * 2] = clampFloat(lpL * loGain + hiL * hiGain, -2.0f, 2.0f);
                pBuf[i * 2 + 1] = clampFloat(lpR * loGain + hiR * hiGain, -2.0f, 2.0f);
            }
            scAdaptLpL_[p] = lpL;
            scAdaptLpR_[p] = lpR;
            scAdaptEnvLo_[p] = eLo;
            scAdaptEnvHi_[p] = eHi;
        }

        bool eqEn = (padEqParams_[p].enabled.load(std::memory_order_relaxed) != 0);
        padEqDsps_[p].processBlock(
            pBuf,
            chunkFrames,
            padEqParams_[p].lowFreq.load(std::memory_order_relaxed),
            padEqParams_[p].lowGainDb.load(std::memory_order_relaxed),
            padEqParams_[p].midFreq.load(std::memory_order_relaxed),
            padEqParams_[p].midGainDb.load(std::memory_order_relaxed),
            padEqParams_[p].midQ.load(std::memory_order_relaxed),
            padEqParams_[p].highFreq.load(std::memory_order_relaxed),
            padEqParams_[p].highGainDb.load(std::memory_order_relaxed),
            eqEn,
            sr,
            &padEqParams_[p]
        );

        // Lightweight per-pad LP filter (skipped completely when default 20kHz / 0% res)
        const float pfCut = padConfigs_[p].filterCutoffHz;
        const float pfRes = padConfigs_[p].filterRes;
        if (pfCut < 19500.0f || pfRes > 0.01f) {
            for (int32_t i = 0; i < chunkFrames; ++i) {
                padFilters_[p].processSample(pBuf[i * 2], pBuf[i * 2 + 1], pfCut, pfRes, 0.0f, 1.0f, 0.0f, sr, alpha);
            }
        }

        if (isMonitored) {
            for (int32_t i = 0; i < chunkFrames; ++i) {
                eqPostRing_[(monWriteStart + static_cast<uint32_t>(i)) & EQ_RING_MASK] = 0.5f * (pBuf[i * 2] + pBuf[i * 2 + 1]);
            }
            eqRingWriteIdx_.store((monWriteStart + static_cast<uint32_t>(chunkFrames)) & EQ_RING_MASK, std::memory_order_release);
            capturedMonitorThisChunk = true;
        }

        const int32_t destCh = padMixerChannel_[p].load(std::memory_order_acquire);
        if (destCh >= 0 && destCh < static_cast<int32_t>(NUM_MIXER_CHANNELS)) {
            if (!channelActive[destCh]) {
                simd::clearBuffer(channelMixBuffers_[destCh], chunkFrames * 2);
                channelActive[destCh] = true;
            }
            simd::mixAdd(channelMixBuffers_[destCh], pBuf, chunkFrames * 2);
        } else {
            simd::mixAdd(chunkOut, pBuf, chunkFrames * 2);
        }
    }

    // Feed silence to monitored EQ ring when the inspected pad is idle so live FFT decays naturally
    if (!capturedMonitorThisChunk && monPadIdx >= 0 && monPadIdx < static_cast<int32_t>(NUM_PADS)) {
        const uint32_t monWriteStart = eqRingWriteIdx_.load(std::memory_order_relaxed);
        for (int32_t i = 0; i < chunkFrames; ++i) {
            const uint32_t idx = (monWriteStart + static_cast<uint32_t>(i)) & EQ_RING_MASK;
            eqPreRing_[idx] = 0.0f;
            eqPostRing_[idx] = 0.0f;
        }
        eqRingWriteIdx_.store((monWriteStart + static_cast<uint32_t>(chunkFrames)) & EQ_RING_MASK, std::memory_order_release);
        for (int b = 0; b < 3; ++b) {
            const float d = padEqParams_[monPadIdx].liveDynGainDb[b].load(std::memory_order_relaxed) * 0.85f;
            const float m = padEqParams_[monPadIdx].liveMaskCutDb[b].load(std::memory_order_relaxed) * 0.85f;
            padEqParams_[monPadIdx].liveDynGainDb[b].store(std::abs(d) < 0.02f ? 0.0f : d, std::memory_order_relaxed);
            padEqParams_[monPadIdx].liveMaskCutDb[b].store(std::abs(m) < 0.02f ? 0.0f : m, std::memory_order_relaxed);
        }
    }

    // 3. Snapshot pre-insert channel dry buses for cross-channel Sidechain Keying
    for (size_t c = 0; c < NUM_MIXER_CHANNELS; ++c) {
        sidechainChannelHasSignal_[c] = channelActive[c];
        if (channelActive[c]) {
            std::memcpy(sidechainChannelDry_[c], channelMixBuffers_[c], static_cast<size_t>(chunkFrames) * 2 * sizeof(float));
        }
    }

    // 4. Process 10 Mixer Channels (10 Insert Plugin Slots per channel + Mute/Solo/Vol/Pan -> Main)
    bool anySolo = false;
    for (size_t c = 0; c < NUM_MIXER_CHANNELS; ++c) {
        if (mixerChannels_[c].solo.load(std::memory_order_relaxed) != 0) {
            anySolo = true;
            break;
        }
    }

    for (size_t c = 0; c < NUM_MIXER_CHANNELS; ++c) {
        MixerChannelDsp& ch = mixerChannels_[c];
        if (!channelActive[c]) {
            // Drain silent zeros into Pro-Q 4 monitor ring so its FFT decays cleanly instead of freezing
            if (static_cast<int32_t>(c) == proEqMonitorCh_.load(std::memory_order_relaxed)) {
                const uint32_t wStart = proEqRingWriteIdx_.load(std::memory_order_relaxed);
                for (int32_t i = 0; i < chunkFrames; ++i) {
                    const uint32_t idx = (wStart + static_cast<uint32_t>(i)) & EQ_RING_MASK;
                    proEqPreRing_[idx] = 0.0f;
                    proEqPostRing_[idx] = 0.0f;
                }
                proEqRingWriteIdx_.store((wStart + static_cast<uint32_t>(chunkFrames)) & EQ_RING_MASK, std::memory_order_release);
            }
            float prevPeak = ch.peakLevel.load(std::memory_order_relaxed);
            float prevL = ch.peakLevelL.load(std::memory_order_relaxed);
            float prevR = ch.peakLevelR.load(std::memory_order_relaxed);
            ch.peakLevel.store(prevPeak > 0.0005f ? prevPeak * 0.88f : 0.0f, std::memory_order_relaxed);
            ch.peakLevelL.store(prevL > 0.0005f ? prevL * 0.88f : 0.0f, std::memory_order_relaxed);
            ch.peakLevelR.store(prevR > 0.0005f ? prevR * 0.88f : 0.0f, std::memory_order_relaxed);
            continue;
        }

        float* cBuf = channelMixBuffers_[c];
        for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
            processMixerSlot(static_cast<uint8_t>(c), static_cast<uint8_t>(sl), ch.slots[sl], cBuf, chunkFrames, sr, alpha, padActive);
        }

        bool isMuted = (ch.mute.load(std::memory_order_relaxed) != 0) ||
                       (anySolo && ch.solo.load(std::memory_order_relaxed) == 0);
        float vol = isMuted ? 0.0f : ch.volume.load(std::memory_order_relaxed);
        float panX = ch.pan.load(std::memory_order_relaxed);
        float panY = ch.panY.load(std::memory_order_relaxed);
        float panZ = ch.panZ.load(std::memory_order_relaxed);

        float chPeakL = 0.0f;
        float chPeakR = 0.0f;
        if (!ch.spatialPan.isBypassable(panX, panY, panZ)) {
            ch.spatialPan.processAndMixAdd(
                chunkOut, cBuf, chunkFrames,
                panX, panY, panZ,
                vol, ch.smoothVol, sr, alpha,
                chPeakL, chPeakR
            );
            const float panRad = (panX + 1.0f) * (0.25f * kPi);
            ch.smoothGainL = std::cos(panRad) * vol * 1.41421356f;
            ch.smoothGainR = std::sin(panRad) * vol * 1.41421356f;
        } else {
            ch.smoothVol = vol;
            float panRad = (panX + 1.0f) * (0.25f * kPi);
            float targetGL = std::cos(panRad) * vol * 1.41421356f;
            float targetGR = std::sin(panRad) * vol * 1.41421356f;
            if (std::abs(targetGL - ch.smoothGainL) < 1e-4f && std::abs(targetGR - ch.smoothGainR) < 1e-4f) {
                ch.smoothGainL = targetGL;
                ch.smoothGainR = targetGR;
                simd::mixScaleAddStereo(chunkOut, cBuf, chunkFrames, targetGL, targetGR, chPeakL, chPeakR);
            } else {
                for (int32_t i = 0; i < chunkFrames; ++i) {
                    ch.smoothGainL += (targetGL - ch.smoothGainL) * alpha;
                    ch.smoothGainR += (targetGR - ch.smoothGainR) * alpha;
                    float outL = cBuf[i * 2]     * ch.smoothGainL;
                    float outR = cBuf[i * 2 + 1] * ch.smoothGainR;
                    chunkOut[i * 2]     += outL;
                    chunkOut[i * 2 + 1] += outR;
                    float aL = std::abs(outL);
                    float aR = std::abs(outR);
                    if (aL > chPeakL) chPeakL = aL;
                    if (aR > chPeakR) chPeakR = aR;
                }
            }
        }
        float chPeak = std::max(chPeakL, chPeakR);
        float prevPeak = ch.peakLevel.load(std::memory_order_relaxed);
        float prevL = ch.peakLevelL.load(std::memory_order_relaxed);
        float prevR = ch.peakLevelR.load(std::memory_order_relaxed);
        ch.peakLevel.store(std::max(chPeak, prevPeak * 0.90f), std::memory_order_relaxed);
        ch.peakLevelL.store(std::max(chPeakL, prevL * 0.90f), std::memory_order_relaxed);
        ch.peakLevelR.store(std::max(chPeakR, prevR * 0.90f), std::memory_order_relaxed);
    }

    // 5. MAIN Master Bus 10-Slot Mastering Chain + Gain + Metering (LUFS & Stereo Phase Correlation)
    MixerChannelDsp& masterBus = mixerChannels_[MASTER_BUS_CHANNEL];
    for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
        processMixerSlot(static_cast<uint8_t>(MASTER_BUS_CHANNEL), static_cast<uint8_t>(sl), masterBus.slots[sl], chunkOut, chunkFrames, sr, alpha, padActive);
    }

    const float targetGain = params_[PARAM_MASTER_GAIN].load(std::memory_order_relaxed);
    const float targetDrive = params_[PARAM_DRIVE].load(std::memory_order_relaxed);

    const float fCutoff = params_[PARAM_FILTER_CUTOFF].load(std::memory_order_relaxed);
    const float fRes    = params_[PARAM_FILTER_RES].load(std::memory_order_relaxed);
    const float fType   = params_[PARAM_FILTER_TYPE].load(std::memory_order_relaxed);
    const float fWet    = params_[PARAM_FILTER_WET].load(std::memory_order_relaxed);
    const float fBypass = params_[PARAM_FILTER_BYPASS].load(std::memory_order_relaxed);

    const float cDepth  = params_[PARAM_BITCRUSH].load(std::memory_order_relaxed);
    const float cRate   = params_[PARAM_CRUSH_RATE].load(std::memory_order_relaxed);
    const float cWet    = params_[PARAM_CRUSH_WET].load(std::memory_order_relaxed);
    const float cBypass = params_[PARAM_CRUSH_BYPASS].load(std::memory_order_relaxed);

    const float dTime   = params_[PARAM_DELAY].load(std::memory_order_relaxed);
    const float dFb     = params_[PARAM_DELAY_FEEDBACK].load(std::memory_order_relaxed);
    const float dWet    = params_[PARAM_DELAY_WET].load(std::memory_order_relaxed);
    const float dBypass = params_[PARAM_DELAY_BYPASS].load(std::memory_order_relaxed);

    const float rSize   = params_[PARAM_REVERB].load(std::memory_order_relaxed);
    const float rDamp   = params_[PARAM_REVERB_DAMP].load(std::memory_order_relaxed);
    const float rWet    = params_[PARAM_REVERB_WET].load(std::memory_order_relaxed);
    const float rBypass = params_[PARAM_REVERB_BYPASS].load(std::memory_order_relaxed);

    const float cmpThresh = params_[PARAM_COMP_THRESH].load(std::memory_order_relaxed);
    const float cmpRatio  = params_[PARAM_COMP_RATIO].load(std::memory_order_relaxed);
    const float cmpAtt    = params_[PARAM_COMP_ATTACK].load(std::memory_order_relaxed);
    const float cmpRel    = params_[PARAM_COMP_RELEASE].load(std::memory_order_relaxed);
    const float cmpMake   = params_[PARAM_COMP_MAKEUP].load(std::memory_order_relaxed);
    const float cmpWet    = params_[PARAM_COMP_WET].load(std::memory_order_relaxed);
    const float cmpBypass = params_[PARAM_COMP_BYPASS].load(std::memory_order_relaxed);

    const float alphaLufs = 1.0f - std::exp(-1.0f / (0.400f * sr));
    const float alphaCorr = 1.0f - std::exp(-1.0f / (0.080f * sr));

    float mPeakL = 0.0f;
    float mPeakR = 0.0f;
    for (int32_t i = 0; i < chunkFrames; ++i) {
        currentParams_[PARAM_MASTER_GAIN] += (targetGain - currentParams_[PARAM_MASTER_GAIN]) * alpha;
        currentParams_[PARAM_DRIVE]       += (targetDrive - currentParams_[PARAM_DRIVE]) * alpha;

        float left  = chunkOut[i * 2]     * currentParams_[PARAM_MASTER_GAIN];
        float right = chunkOut[i * 2 + 1] * currentParams_[PARAM_MASTER_GAIN];

        filterFx_.processSample(left, right, fCutoff, fRes, fType, fWet, fBypass, sr, alpha);
        crushFx_.processSample(left, right, cDepth, cRate, cWet, cBypass, alpha);
        delayFx_.processSample(left, right, dTime, dFb, dWet, dBypass, sr, alpha);
        reverbFx_.processSample(left, right, rSize, rDamp, rWet, rBypass, alpha);
        compFx_.processSample(left, right, cmpThresh, cmpRatio, cmpAtt, cmpRel, cmpMake, cmpWet, cmpBypass, sr, alpha);

        float drive = currentParams_[PARAM_DRIVE];
        if (drive > 1.01f) {
            left  *= drive;
            right *= drive;
        }

        float finalL = left;
        float finalR = right;
        if (drive > 1.01f) {
            finalL = std::tanh(left);
            finalR = std::tanh(right);
        } else {
            // Transparent linear-to-0.89 soft-knee limiter (zero distortion on clean mixes!)
            constexpr float kKnee = 0.89f;
            constexpr float kHead = 0.995f - kKnee;
            if (std::abs(finalL) > kKnee) {
                float s = finalL >= 0.0f ? 1.0f : -1.0f;
                finalL = s * (kKnee + kHead * std::tanh((std::abs(finalL) - kKnee) / kHead));
            }
            if (std::abs(finalR) > kKnee) {
                float s = finalR >= 0.0f ? 1.0f : -1.0f;
                finalR = s * (kKnee + kHead * std::tanh((std::abs(finalR) - kKnee) / kHead));
            }
        }
        chunkOut[i * 2]     = finalL;
        chunkOut[i * 2 + 1] = finalR;

        // Momentary LUFS energy integration & Stereo Phase Correlation
        float sqSum = (finalL * finalL + finalR * finalR);
        lufsMeanSq_ = sanitizeFloat(lufsMeanSq_ + (sqSum - lufsMeanSq_) * alphaLufs);
        corrNum_    = sanitizeFloat(corrNum_ + (finalL * finalR - corrNum_) * alphaCorr);
        corrDenL_   = sanitizeFloat(corrDenL_ + (finalL * finalL - corrDenL_) * alphaCorr);
        corrDenR_   = sanitizeFloat(corrDenR_ + (finalR * finalR - corrDenR_) * alphaCorr);

        float aL = std::abs(finalL);
        float aR = std::abs(finalR);
        if (aL > mPeakL) mPeakL = aL;
        if (aR > mPeakR) mPeakR = aR;
    }
    // Sum direct unrouted consolidated Timeline waveforms AFTER Master FX (zero double-processing!)
    if (playing && songMode) {
        for (int32_t i = 0; i < chunkFrames; ++i) {
            float directL = directOutScratch_[i * 2];
            float directR = directOutScratch_[i * 2 + 1];
            if (std::abs(directL) > 1e-7f || std::abs(directR) > 1e-7f) {
                float mixL = chunkOut[i * 2] + directL;
                float mixR = chunkOut[i * 2 + 1] + directR;
                constexpr float kKnee = 0.89f;
                constexpr float kHead = 0.995f - kKnee;
                if (std::abs(mixL) > kKnee) {
                    float s = mixL >= 0.0f ? 1.0f : -1.0f;
                    mixL = s * (kKnee + kHead * std::tanh((std::abs(mixL) - kKnee) / kHead));
                }
                if (std::abs(mixR) > kKnee) {
                    float s = mixR >= 0.0f ? 1.0f : -1.0f;
                    mixR = s * (kKnee + kHead * std::tanh((std::abs(mixR) - kKnee) / kHead));
                }
                chunkOut[i * 2] = mixL;
                chunkOut[i * 2 + 1] = mixR;
            }
        }
    }

    // Update live Smart Disable sleeping/active plugin counters (integer only, zero alloc/lock)
    int32_t smartSleepingTotal = 0;
    int32_t smartActiveTotal = 0;
    const bool sdOn = smartDisableEnabled_.load(std::memory_order_relaxed) ||
                      smartHyperFocus_.load(std::memory_order_relaxed);
    for (size_t b = 0; b < TOTAL_MIXER_BUSES; ++b) {
        for (size_t sl = 0; sl < NUM_MIXER_SLOTS; ++sl) {
            const MixerPluginSlotDsp& ms = mixerChannels_[b].slots[sl];
            if (ms.activeType == MixerPluginType::NONE || ms.bypassed.load(std::memory_order_relaxed) != 0) continue;
            if (sdOn && (!channelActive[b] && b < NUM_MIXER_CHANNELS)) {
                ++smartSleepingTotal;
            } else if (sdOn && ms.smartSleeping.load(std::memory_order_relaxed) != 0) {
                ++smartSleepingTotal;
            } else {
                ++smartActiveTotal;
            }
        }
    }
    smartSleepingCount_.store(smartSleepingTotal, std::memory_order_relaxed);
    smartActiveCount_.store(smartActiveTotal, std::memory_order_relaxed);

    float prevMasterL = masterPeakL_.load(std::memory_order_relaxed);
    float prevMasterR = masterPeakR_.load(std::memory_order_relaxed);
    masterPeakL_.store(std::max(mPeakL, prevMasterL * 0.90f), std::memory_order_relaxed);
    masterPeakR_.store(std::max(mPeakR, prevMasterR * 0.90f), std::memory_order_relaxed);

    float lufsDb = (lufsMeanSq_ > 1e-10f) ? (-0.691f + 10.0f * std::log10(lufsMeanSq_)) : -70.0f;
    masterLufs_.store(clampFloat(lufsDb, -70.0f, 0.0f), std::memory_order_relaxed);

    float corr = 1.0f;
    if (corrDenL_ > 1e-9f && corrDenR_ > 1e-9f) {
        corr = clampFloat(corrNum_ / std::sqrt(corrDenL_ * corrDenR_), -1.0f, 1.0f);
    }
    masterCorrelation_.store(corr, std::memory_order_relaxed);

    // Feed lock-free live stereo scope ring (zero alloc, zero locks, NaN/Inf-safe)
    uint32_t scopeW = scopeWriteIdx_.load(std::memory_order_relaxed);
    for (int32_t i = 0; i < chunkFrames; ++i) {
        const uint32_t idx = (scopeW + static_cast<uint32_t>(i)) & SCOPE_RING_MASK;
        scopeRingL_[idx] = clampFloat(sanitizeFloat(chunkOut[i * 2]), -1.5f, 1.5f);
        scopeRingR_[idx] = clampFloat(sanitizeFloat(chunkOut[i * 2 + 1]), -1.5f, 1.5f);
    }
    scopeWriteIdx_.store((scopeW + static_cast<uint32_t>(chunkFrames)) & SCOPE_RING_MASK, std::memory_order_release);
}

bool AudioEngine::readLiveScopeStereo(float* outL, float* outR, int32_t count) const noexcept {
    if (!outL || !outR || count <= 0) return false;
    const int32_t n = (count > static_cast<int32_t>(SCOPE_RING_SIZE)) ? static_cast<int32_t>(SCOPE_RING_SIZE) : count;
    const uint32_t w = scopeWriteIdx_.load(std::memory_order_acquire);
    const uint32_t start = (w + SCOPE_RING_SIZE - static_cast<uint32_t>(n)) & SCOPE_RING_MASK;
    for (int32_t i = 0; i < n; ++i) {
        const uint32_t idx = (start + static_cast<uint32_t>(i)) & SCOPE_RING_MASK;
        outL[i] = scopeRingL_[idx];
        outR[i] = scopeRingR_[idx];
    }
    return true;
}
