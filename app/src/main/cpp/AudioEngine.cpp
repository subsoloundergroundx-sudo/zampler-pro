#include "AudioEngine.h"
#include <android/log.h>
#include <cmath>
#include <cstring>
#include <algorithm>

#define TAG "AudioEngine"

AudioEngine::AudioEngine() {
    for (size_t b = 0; b < NUM_BUSES; ++b) {
        busPeaks_[b].store(0.0f);
        buses_[b].volumeSmoother.init(1.0f);
        buses_[b].panSmoother.init(0.0f);
    }

    // Allocate pad buffers outside audio thread
    for (size_t i = 0; i < TOTAL_PADS; ++i) {
        pads_[i].pcmBuffer = new float[MAX_SAMPLE_FRAMES];
        pads_[i].lengthFrames = 0;
        pads_[i].isLoaded.store(false);
        pads_[i].busId.store(static_cast<uint8_t>(i / PADS_PER_BANK)); // Bank to default bus
    }

    initRetroSamples();
}

AudioEngine::~AudioEngine() {
    stop();
    for (size_t i = 0; i < TOTAL_PADS; ++i) {
        delete[] pads_[i].pcmBuffer;
        pads_[i].pcmBuffer = nullptr;
    }
}

// Generate built-in 8-bit retro samples for instant sound out of the box
void AudioEngine::initRetroSamples() {
    constexpr float pi = 3.14159265359f;
    const float sr = 44100.0f;

    for (size_t pad = 0; pad < TOTAL_PADS; ++pad) {
        float* buf = pads_[pad].pcmBuffer;
        size_t len = 0;

        if (pad == 0) {
            // Retro 8-bit Chiptune Kick
            len = static_cast<size_t>(sr * 0.35f);
            float phase = 0.0f;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                float freq = 160.0f * std::exp(-t * 9.0f) + 40.0f;
                phase += 2.0f * pi * freq / sr;
                float env = std::exp(-t * 7.0f);
                float sample = std::sin(phase) * env;
                // 8-bit quantization
                buf[i] = std::round(sample * 16.0f) / 16.0f;
            }
        } else if (pad == 1) {
            // Crisp 8-bit Snare
            len = static_cast<size_t>(sr * 0.25f);
            float phase = 0.0f;
            uint32_t seed = 12345;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                float envTone = std::exp(-t * 15.0f);
                float envNoise = std::exp(-t * 9.0f);
                phase += 2.0f * pi * (220.0f * std::exp(-t * 12.0f) + 120.0f) / sr;
                seed = seed * 1664525u + 1013904223u;
                float noise = (static_cast<float>(seed >> 16) / 32768.0f) - 1.0f;
                float sample = (std::sin(phase) * 0.4f * envTone) + (noise * 0.6f * envNoise);
                buf[i] = std::round(sample * 16.0f) / 16.0f;
            }
        } else if (pad == 2) {
            // Closed Hi-Hat (8-bit noise pulse)
            len = static_cast<size_t>(sr * 0.08f);
            uint32_t seed = 98765;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                seed = seed * 1664525u + 1013904223u;
                float noise = ((seed & 0x1) ? 1.0f : -1.0f);
                float env = std::exp(-t * 30.0f);
                buf[i] = noise * env * 0.5f;
            }
        } else if (pad == 3) {
            // Open Hi-Hat
            len = static_cast<size_t>(sr * 0.35f);
            uint32_t seed = 54321;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                seed = seed * 1664525u + 1013904223u;
                float noise = ((seed & 0x1) ? 1.0f : -1.0f);
                float env = std::exp(-t * 8.0f);
                buf[i] = noise * env * 0.45f;
            }
        } else if (pad == 4) {
            // 8-bit Hand Clap
            len = static_cast<size_t>(sr * 0.28f);
            uint32_t seed = 77777;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                seed = seed * 1664525u + 1013904223u;
                float noise = (static_cast<float>(seed >> 16) / 32768.0f) - 1.0f;
                float env = std::exp(-t * 11.0f);
                if (i < 300 || (i > 600 && i < 900) || (i > 1200 && i < 1500)) env *= 1.5f;
                buf[i] = std::round(noise * env * 12.0f) / 12.0f;
            }
        } else if (pad >= 16 && pad < 32) {
            // Bank B: Circle [○] - 8-Bit Chiptune Basses
            len = static_cast<size_t>(sr * 0.5f);
            float baseFreq = 55.0f * std::pow(1.059463f, static_cast<float>(pad - 16));
            float phase = 0.0f;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                phase += 2.0f * pi * baseFreq / sr;
                if (phase > 2.0f * pi) phase -= 2.0f * pi;
                float sq = (phase < pi) ? 0.7f : -0.7f;
                float env = std::exp(-t * 4.0f);
                buf[i] = sq * env;
            }
        } else if (pad >= 32 && pad < 48) {
            // Bank C: Cross [✕] - Chords / Leads / Arps
            len = static_cast<size_t>(sr * 0.6f);
            float baseFreq = 220.0f * std::pow(1.059463f, static_cast<float>(pad - 32));
            float phase = 0.0f;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                float arpFreq = baseFreq;
                int arpStep = (static_cast<int>(t * 24.0f)) % 3;
                if (arpStep == 1) arpFreq *= 1.2599f; // Major third
                else if (arpStep == 2) arpFreq *= 1.4983f; // Fifth

                phase += 2.0f * pi * arpFreq / sr;
                if (phase > 2.0f * pi) phase -= 2.0f * pi;
                float pulse = (phase < 0.25f * 2.0f * pi) ? 0.6f : -0.6f;
                float env = std::exp(-t * 3.5f);
                buf[i] = pulse * env;
            }
        } else {
            // Bank D & other: Lasers, Blips, FX
            len = static_cast<size_t>(sr * 0.4f);
            float phase = 0.0f;
            for (size_t i = 0; i < len; ++i) {
                float t = static_cast<float>(i) / len;
                float freq = 1200.0f * std::exp(-t * 12.0f) + 100.0f;
                phase += 2.0f * pi * freq / sr;
                float env = std::exp(-t * 5.0f);
                float sample = std::sin(phase) * env * 0.7f;
                buf[i] = std::round(sample * 16.0f) / 16.0f;
            }
        }

        pads_[pad].lengthFrames = len;
        pads_[pad].isLoaded.store(true);
    }
}

bool AudioEngine::start() {
    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
           ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
           ->setSharingMode(oboe::SharingMode::Exclusive)
           ->setFormat(oboe::AudioFormat::Float)
           ->setChannelCount(oboe::ChannelCount::Stereo)
           ->setDataCallback(this)
           ->setErrorCallback(this);

    oboe::Result result = builder.openStream(stream_);
    if (result != oboe::Result::OK) {
        // Fall back to Shared if Exclusive fails
        builder.setSharingMode(oboe::SharingMode::Shared);
        result = builder.openStream(stream_);
        if (result != oboe::Result::OK) {
            return false;
        }
    }

    sampleRate_ = stream_->getSampleRate();
    result = stream_->requestStart();
    return (result == oboe::Result::OK);
}

void AudioEngine::stop() {
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

bool AudioEngine::postCommand(const AudioCommand& cmd) noexcept {
    return commandQueue_.push(cmd);
}

void AudioEngine::loadSampleData(uint8_t padId, const float* data, size_t numFrames, int sampleRate) {
    if (padId >= TOTAL_PADS || data == nullptr) return;

    size_t copyLen = std::min(numFrames, MAX_SAMPLE_FRAMES);
    std::memcpy(pads_[padId].pcmBuffer, data, copyLen * sizeof(float));
    pads_[padId].lengthFrames = copyLen;
    pads_[padId].isLoaded.store(true);
}

float AudioEngine::getBusPeak(uint8_t busId) const noexcept {
    if (busId < NUM_BUSES) {
        return busPeaks_[busId].load(std::memory_order_relaxed);
    }
    return 0.0f;
}

float AudioEngine::getMasterPeakL() const noexcept {
    return masterPeakL_.load(std::memory_order_relaxed);
}

float AudioEngine::getMasterPeakR() const noexcept {
    return masterPeakR_.load(std::memory_order_relaxed);
}

int32_t AudioEngine::getCurrentStep() const noexcept {
    return currentSeqStep_.load(std::memory_order_relaxed);
}

bool AudioEngine::isSequencerPlaying() const noexcept {
    return isSeqPlaying_.load(std::memory_order_relaxed);
}

void AudioEngine::onErrorBeforeClose(oboe::AudioStream *audioStream, oboe::Result error) {
    // Error handling outside audio callback
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream *audioStream, oboe::Result error) {
    // Attempt restart if disconnected
    if (error == oboe::Result::ErrorDisconnected) {
        start();
    }
}

// AUDIO CALLBACK - STRICT REAL-TIME CONSTRAINTS
// 1. No malloc / free / new / delete
// 2. No locks, mutexes, waiting, file I/O, logging
// 3. No JNI or Java calls
// 4. Lock-free command queue
// 5. Atomic state sharing
// 6. Parameter smoothing per sample
oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream *audioStream,
    void *audioData,
    int32_t numFrames) noexcept {

    auto *output = static_cast<float *>(audioData);

    // 1. Process all pending UI commands from lock-free queue
    processCommands();

    // 2. Advance step sequencer if playing
    if (isSeqPlaying_.load(std::memory_order_relaxed)) {
        advanceSequencer(numFrames);
    }

    // 3. Temporary bus accumulation buffers (allocated on stack, fixed small size)
    // 4 buses x 2 channels
    float busL[NUM_BUSES]{0.0f};
    float busR[NUM_BUSES]{0.0f};

    float peakBus[NUM_BUSES]{0.0f};
    float masterPeakL = 0.0f;
    float masterPeakR = 0.0f;

    // Cache atomic perform FX parameters once per block
    const float fxCrush = fxCrushAmount_.load(std::memory_order_relaxed);
    const float fxFilterCutoff = fxFilterCutoff_.load(std::memory_order_relaxed);
    const float fxDelay = fxDelayMix_.load(std::memory_order_relaxed);
    const float fxReverb = fxReverbMix_.load(std::memory_order_relaxed);
    const float fxStutter = fxStutterAmount_.load(std::memory_order_relaxed);
    const float masterVol = masterVolume_.load(std::memory_order_relaxed);

    if (fxFilterCutoff < 19000.0f) {
        performFilterL_.configure(dsp::BiquadFilter::Type::LOWPASS, fxFilterCutoff, 1.4f, static_cast<float>(sampleRate_));
        performFilterR_.configure(dsp::BiquadFilter::Type::LOWPASS, fxFilterCutoff, 1.4f, static_cast<float>(sampleRate_));
    } else {
        performFilterL_.configure(dsp::BiquadFilter::Type::BYPASS, 20000.0f, 1.0f, static_cast<float>(sampleRate_));
        performFilterR_.configure(dsp::BiquadFilter::Type::BYPASS, 20000.0f, 1.0f, static_cast<float>(sampleRate_));
    }

    // Render frame-by-frame with per-sample smoothing
    for (int32_t f = 0; f < numFrames; ++f) {
        for (size_t b = 0; b < NUM_BUSES; ++b) {
            busL[b] = 0.0f;
            busR[b] = 0.0f;
        }

        // Render all active voices
        for (size_t v = 0; v < MAX_VOICES; ++v) {
            Voice& voice = voices_[v];
            if (!voice.active) continue;

            const PadData& pad = pads_[voice.padId];
            if (!pad.isLoaded.load(std::memory_order_relaxed)) {
                voice.active = false;
                continue;
            }

            size_t idx0 = static_cast<size_t>(voice.currentFrame);
            if (voice.reverse) {
                if (voice.currentFrame <= voice.startFrame) {
                    if (voice.loop) {
                        voice.currentFrame = static_cast<float>(voice.endFrame);
                        idx0 = voice.endFrame;
                    } else {
                        voice.active = false;
                        continue;
                    }
                }
            } else {
                if (voice.currentFrame >= voice.endFrame) {
                    if (voice.loop) {
                        voice.currentFrame = static_cast<float>(voice.startFrame);
                        idx0 = voice.startFrame;
                    } else {
                        voice.active = false;
                        continue;
                    }
                }
            }

            // Linear interpolation between samples
            float frac = voice.currentFrame - static_cast<float>(idx0);
            size_t idx1 = std::min(idx0 + 1, pad.lengthFrames - 1);
            float sample = pad.pcmBuffer[idx0] * (1.0f - frac) + pad.pcmBuffer[idx1] * frac;

            // Advance frame
            if (voice.reverse) {
                voice.currentFrame -= voice.frameIncrement;
            } else {
                voice.currentFrame += voice.frameIncrement;
            }

            float currentGain = voice.gainSmoother.next() * voice.velocity;
            float currentPan = voice.panSmoother.next();

            float leftGain = currentGain * std::min(1.0f, 1.0f - currentPan);
            float rightGain = currentGain * std::min(1.0f, 1.0f + currentPan);

            uint8_t targetBus = voice.busId;
            if (targetBus < NUM_BUSES) {
                busL[targetBus] += sample * leftGain;
                busR[targetBus] += sample * rightGain;
            }
        }

        // Process Bus DSP & Mixer
        float masterMixL = 0.0f;
        float masterMixR = 0.0f;

        for (size_t b = 0; b < NUM_BUSES; ++b) {
            BusChannel& ch = buses_[b];
            float bL = busL[b];
            float bR = busR[b];

            // Bus Filter
            bL = ch.filterL.process(bL);
            bR = ch.filterR.process(bR);

            // Bus DPC (Detail Preserving Clipper)
            if (ch.dpcEnabled.load(std::memory_order_relaxed)) {
                float inGain = ch.dpcInputGainLinear.load(std::memory_order_relaxed);
                float thresh = ch.dpcThresholdLinear.load(std::memory_order_relaxed);
                float outGain = ch.dpcOutputGainLinear.load(std::memory_order_relaxed);
                bL = ch.clipper.process(bL, inGain, thresh, outGain);
                bR = ch.clipper.process(bR, inGain, thresh, outGain);
            }

            // Bus faders and panning
            float busVol = ch.volumeSmoother.next();
            float busPan = ch.panSmoother.next();
            if (ch.mute.load(std::memory_order_relaxed)) {
                busVol = 0.0f;
            }

            float busLeft = bL * busVol * std::min(1.0f, 1.0f - busPan);
            float busRight = bR * busVol * std::min(1.0f, 1.0f + busPan);

            // Track bus peak
            float curPeak = std::max(std::abs(busLeft), std::abs(busRight));
            if (curPeak > peakBus[b]) peakBus[b] = curPeak;

            masterMixL += busLeft;
            masterMixR += busRight;
        }

        // Apply Master Perform FX
        // Bitcrush
        masterMixL = masterCrush_.process(masterMixL, fxCrush);
        masterMixR = masterCrush_.process(masterMixR, fxCrush);

        // Filter
        masterMixL = performFilterL_.process(masterMixL);
        masterMixR = performFilterR_.process(masterMixR);

        // Stutter / Cutter
        if (fxStutter > 0.05f) {
            size_t stutterWindow = std::max<size_t>(64, static_cast<size_t>(2048.0f * (1.0f - fxStutter * 0.8f)));
            masterMixL = stutterBufferL_[stutterPos_ % stutterWindow];
            masterMixR = stutterBufferR_[stutterPos_ % stutterWindow];
        } else {
            stutterBufferL_[stutterPos_ % 4096] = masterMixL;
            stutterBufferR_[stutterPos_ % 4096] = masterMixR;
        }
        stutterPos_++;

        // Delay & Reverb
        masterDelay_.process(masterMixL, masterMixR, static_cast<float>(sampleRate_) * 0.25f, 0.45f, fxDelay, masterMixL, masterMixR);
        masterReverb_.process(masterMixL, masterMixR, 0.75f, fxReverb, masterMixL, masterMixR);

        // Master Output Clipper & Gain
        masterMixL = masterClipper_.process(masterMixL * masterVol, 1.0f, 0.95f, 1.0f);
        masterMixR = masterClipper_.process(masterMixR * masterVol, 1.0f, 0.95f, 1.0f);

        // Write stereo frame
        output[f * 2] = masterMixL;
        output[f * 2 + 1] = masterMixR;

        if (std::abs(masterMixL) > masterPeakL) masterPeakL = std::abs(masterMixL);
        if (std::abs(masterMixR) > masterPeakR) masterPeakR = std::abs(masterMixR);
    }

    // Publish atomic peaks for UI metering with exponential decay
    for (size_t b = 0; b < NUM_BUSES; ++b) {
        float prev = busPeaks_[b].load(std::memory_order_relaxed);
        busPeaks_[b].store(std::max(peakBus[b], prev * 0.85f), std::memory_order_relaxed);
    }
    float prevML = masterPeakL_.load(std::memory_order_relaxed);
    float prevMR = masterPeakR_.load(std::memory_order_relaxed);
    masterPeakL_.store(std::max(masterPeakL, prevML * 0.85f), std::memory_order_relaxed);
    masterPeakR_.store(std::max(masterPeakR, prevMR * 0.85f), std::memory_order_relaxed);

    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::processCommands() noexcept {
    AudioCommand cmd;
    while (commandQueue_.pop(cmd)) {
        switch (cmd.type) {
            case AudioCommandType::TRIGGER_PAD:
                triggerVoice(cmd.padId, cmd.param1, cmd.param2);
                break;
            case AudioCommandType::STOP_PAD:
                for (size_t v = 0; v < MAX_VOICES; ++v) {
                    if (voices_[v].active && voices_[v].padId == cmd.padId) {
                        voices_[v].active = false;
                    }
                }
                break;
            case AudioCommandType::SET_PAD_LOOP:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].loop.store(cmd.extra != 0);
                break;
            case AudioCommandType::SET_PAD_ONE_SHOT:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].oneShot.store(cmd.extra != 0);
                break;
            case AudioCommandType::SET_PAD_REVERSE:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].reverse.store(cmd.extra != 0);
                break;
            case AudioCommandType::SET_PAD_CROP:
                if (cmd.padId < TOTAL_PADS) {
                    pads_[cmd.padId].cropStart.store(cmd.param1);
                    pads_[cmd.padId].cropEnd.store(cmd.param2);
                }
                break;
            case AudioCommandType::SET_PAD_BUS:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].busId.store(cmd.busId);
                break;
            case AudioCommandType::SET_PAD_VOLUME:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].volume.store(cmd.param1);
                break;
            case AudioCommandType::SET_PAD_PAN:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].pan.store(cmd.param1);
                break;
            case AudioCommandType::SET_PAD_PITCH:
                if (cmd.padId < TOTAL_PADS) pads_[cmd.padId].pitchRatio.store(cmd.param1);
                break;
            case AudioCommandType::SET_TEMPO:
                bpm_.store(cmd.param1);
                break;
            case AudioCommandType::SET_SWING:
                swing_.store(cmd.param1);
                break;
            case AudioCommandType::SET_SEQ_STEP:
                if (cmd.extra < 16 && cmd.padId < TOTAL_PADS) {
                    sequenceGrid_[cmd.extra][cmd.padId].active = (cmd.param1 > 0.0f);
                    sequenceGrid_[cmd.extra][cmd.padId].velocity = cmd.param2;
                }
                break;
            case AudioCommandType::SET_SEQ_PLAYING:
                isSeqPlaying_.store(cmd.extra != 0);
                if (cmd.extra != 0) {
                    seqSampleCounter_ = 0.0;
                    activeStep_ = 0;
                    currentSeqStep_.store(0);
                }
                break;
            case AudioCommandType::CLEAR_SEQUENCE:
                for (size_t s = 0; s < 16; ++s) {
                    for (size_t p = 0; p < TOTAL_PADS; ++p) {
                        sequenceGrid_[s][p].active = false;
                    }
                }
                break;
            case AudioCommandType::SET_BUS_VOLUME:
                if (cmd.busId < NUM_BUSES) {
                    buses_[cmd.busId].targetVolume.store(cmd.param1);
                    buses_[cmd.busId].volumeSmoother.setTarget(cmd.param1);
                }
                break;
            case AudioCommandType::SET_BUS_PAN:
                if (cmd.busId < NUM_BUSES) {
                    buses_[cmd.busId].targetPan.store(cmd.param1);
                    buses_[cmd.busId].panSmoother.setTarget(cmd.param1);
                }
                break;
            case AudioCommandType::SET_BUS_MUTE:
                if (cmd.busId < NUM_BUSES) buses_[cmd.busId].mute.store(cmd.extra != 0);
                break;
            case AudioCommandType::SET_BUS_SOLO:
                if (cmd.busId < NUM_BUSES) buses_[cmd.busId].solo.store(cmd.extra != 0);
                break;
            case AudioCommandType::SET_BUS_DPC:
                if (cmd.busId < NUM_BUSES) {
                    buses_[cmd.busId].dpcInputGainLinear.store(cmd.param1);
                    buses_[cmd.busId].dpcThresholdLinear.store(cmd.param2);
                    buses_[cmd.busId].dpcOutputGainLinear.store(cmd.param3);
                    buses_[cmd.busId].dpcEnabled.store(cmd.extra != 0);
                }
                break;
            case AudioCommandType::SET_BUS_FILTER:
                if (cmd.busId < NUM_BUSES) {
                    auto fType = static_cast<dsp::BiquadFilter::Type>(cmd.extra);
                    buses_[cmd.busId].filterL.configure(fType, cmd.param1, cmd.param2, static_cast<float>(sampleRate_));
                    buses_[cmd.busId].filterR.configure(fType, cmd.param1, cmd.param2, static_cast<float>(sampleRate_));
                }
                break;
            case AudioCommandType::SET_PERFORM_FX:
                switch (cmd.extra) {
                    case 0: fxCrushAmount_.store(cmd.param1); break;
                    case 1: fxFilterCutoff_.store(cmd.param1); break;
                    case 2: fxDelayMix_.store(cmd.param1); break;
                    case 3: fxReverbMix_.store(cmd.param1); break;
                    case 4: fxStutterAmount_.store(cmd.param1); break;
                    default: break;
                }
                break;
        }
    }
}

void AudioEngine::triggerVoice(uint8_t padId, float velocity, float pitchRatio) noexcept {
    if (padId >= TOTAL_PADS) return;

    PadData& pad = pads_[padId];
    if (!pad.isLoaded.load(std::memory_order_relaxed) || pad.lengthFrames == 0) return;

    // Find free voice or steal oldest/inactive
    size_t voiceIdx = 0;
    bool found = false;
    for (size_t v = 0; v < MAX_VOICES; ++v) {
        if (!voices_[v].active) {
            voiceIdx = v;
            found = true;
            break;
        }
    }
    if (!found) {
        // Voice stealing
        voiceIdx = 0;
    }

    Voice& v = voices_[voiceIdx];
    v.padId = padId;
    v.busId = pad.busId.load(std::memory_order_relaxed);
    v.velocity = std::max(0.01f, std::min(1.0f, velocity));
    v.loop = pad.loop.load(std::memory_order_relaxed);
    v.reverse = pad.reverse.load(std::memory_order_relaxed);

    float cStart = pad.cropStart.load(std::memory_order_relaxed);
    float cEnd = pad.cropEnd.load(std::memory_order_relaxed);
    v.startFrame = static_cast<size_t>(cStart * pad.lengthFrames);
    v.endFrame = std::max(v.startFrame + 1, static_cast<size_t>(cEnd * pad.lengthFrames));

    v.currentFrame = v.reverse ? static_cast<float>(v.endFrame) : static_cast<float>(v.startFrame);

    float basePitch = pad.pitchRatio.load(std::memory_order_relaxed);
    v.frameIncrement = std::max(0.1f, std::min(8.0f, basePitch * pitchRatio));

    float padVol = pad.volume.load(std::memory_order_relaxed);
    float padPan = pad.pan.load(std::memory_order_relaxed);
    v.gainSmoother.init(padVol);
    v.panSmoother.init(padPan);
    v.active = true;
}

void AudioEngine::advanceSequencer(int32_t numFrames) noexcept {
    float currentBpm = bpm_.load(std::memory_order_relaxed);
    double samplesPerStep = (static_cast<double>(sampleRate_) * 60.0) / (static_cast<double>(currentBpm) * 4.0);

    seqSampleCounter_ += numFrames;
    if (seqSampleCounter_ >= samplesPerStep) {
        seqSampleCounter_ -= samplesPerStep;
        activeStep_ = (activeStep_ + 1) % 16;
        currentSeqStep_.store(activeStep_, std::memory_order_relaxed);

        // Trigger notes for this step
        for (size_t p = 0; p < TOTAL_PADS; ++p) {
            if (sequenceGrid_[activeStep_][p].active) {
                triggerVoice(static_cast<uint8_t>(p), sequenceGrid_[activeStep_][p].velocity, 1.0f);
            }
        }
    }
}
