#pragma once

#include <oboe/Oboe.h>
#include <atomic>
#include <cstdint>
#include <memory>
#include "LockFreeQueue.h"
#include "DspEffects.h"

constexpr size_t TOTAL_PADS = 64;
constexpr size_t PADS_PER_BANK = 16;
constexpr size_t NUM_BANKS = 4;
constexpr size_t MAX_VOICES = 16;
constexpr size_t NUM_BUSES = 4;
constexpr size_t MAX_SAMPLE_FRAMES = 48000 * 10; // 10 seconds max per pad sample buffer

// Command types sent from UI thread to Audio callback via lock-free queue
enum class AudioCommandType : uint8_t {
    TRIGGER_PAD,
    STOP_PAD,
    SET_PAD_LOOP,
    SET_PAD_ONE_SHOT,
    SET_PAD_REVERSE,
    SET_PAD_CROP,
    SET_PAD_BUS,
    SET_PAD_VOLUME,
    SET_PAD_PAN,
    SET_PAD_PITCH,
    SET_TEMPO,
    SET_SWING,
    SET_SEQ_STEP,
    SET_SEQ_PLAYING,
    CLEAR_SEQUENCE,
    SET_BUS_VOLUME,
    SET_BUS_PAN,
    SET_BUS_MUTE,
    SET_BUS_SOLO,
    SET_BUS_DPC,
    SET_BUS_FILTER,
    SET_PERFORM_FX
};

struct AudioCommand {
    AudioCommandType type;
    uint8_t padId;
    uint8_t busId;
    uint8_t extra;
    float param1;
    float param2;
    float param3;
};

// Pad metadata and pre-allocated buffer
struct PadData {
    float* pcmBuffer{nullptr};
    size_t lengthFrames{0};
    std::atomic<bool> isLoaded{false};
    std::atomic<bool> loop{false};
    std::atomic<bool> oneShot{true};
    std::atomic<bool> reverse{false};
    std::atomic<float> cropStart{0.0f};
    std::atomic<float> cropEnd{1.0f};
    std::atomic<float> volume{1.0f};
    std::atomic<float> pan{0.0f};
    std::atomic<float> pitchRatio{1.0f};
    std::atomic<uint8_t> busId{0};
};

// Polyphonic voice
struct Voice {
    bool active{false};
    uint8_t padId{0};
    uint8_t busId{0};
    float currentFrame{0.0f};
    float frameIncrement{1.0f};
    float velocity{1.0f};
    bool loop{false};
    bool reverse{false};
    size_t startFrame{0};
    size_t endFrame{0};
    dsp::ParameterSmoother gainSmoother;
    dsp::ParameterSmoother panSmoother;
};

// Multi-bus mixer channel strip
struct BusChannel {
    std::atomic<float> targetVolume{1.0f};
    std::atomic<float> targetPan{0.0f};
    std::atomic<bool> mute{false};
    std::atomic<bool> solo{false};

    // DPC Clipper parameters
    std::atomic<float> dpcInputGainLinear{1.0f};
    std::atomic<float> dpcThresholdLinear{0.9f};
    std::atomic<float> dpcOutputGainLinear{1.0f};
    std::atomic<bool> dpcEnabled{false};

    // Filter parameters
    std::atomic<int> filterType{0};
    std::atomic<float> filterCutoff{10000.0f};
    std::atomic<float> filterResonance{1.0f};

    // DSP instances
    dsp::BiquadFilter filterL;
    dsp::BiquadFilter filterR;
    dsp::DetailPreservingClipper clipper;
    dsp::ParameterSmoother volumeSmoother;
    dsp::ParameterSmoother panSmoother;
};

// Sequencer step data
struct StepNote {
    bool active{false};
    float velocity{0.8f};
};

class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine() override;

    bool start();
    void stop();

    // UI-callable methods (lock-free)
    bool postCommand(const AudioCommand& cmd) noexcept;

    // Direct sample buffer loading (called on background thread outside audio callback)
    void loadSampleData(uint8_t padId, const float* data, size_t numFrames, int sampleRate);

    // Atomic meters & sequencer state for UI readout
    float getBusPeak(uint8_t busId) const noexcept;
    float getMasterPeakL() const noexcept;
    float getMasterPeakR() const noexcept;
    int32_t getCurrentStep() const noexcept;
    bool isSequencerPlaying() const noexcept;

    // Oboe callbacks
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream *audioStream,
        void *audioData,
        int32_t numFrames) noexcept override;

    void onErrorBeforeClose(oboe::AudioStream *audioStream, oboe::Result error) override;
    void onErrorAfterClose(oboe::AudioStream *audioStream, oboe::Result error) override;

private:
    void initRetroSamples();
    void processCommands() noexcept;
    void triggerVoice(uint8_t padId, float velocity, float pitchRatio) noexcept;
    void advanceSequencer(int32_t numFrames) noexcept;

    std::shared_ptr<oboe::AudioStream> stream_;
    int32_t sampleRate_{44100};

    // Lock-free queue UI -> Audio
    LockFreeQueue<AudioCommand, 1024> commandQueue_;

    // Sample storage
    PadData pads_[TOTAL_PADS];

    // Voices
    Voice voices_[MAX_VOICES];

    // 4 Mixer Buses
    BusChannel buses_[NUM_BUSES];

    // Master DSP and meters
    dsp::Bitcrusher masterCrush_;
    dsp::StereoDelay masterDelay_;
    dsp::SimpleReverb masterReverb_;
    dsp::DetailPreservingClipper masterClipper_;

    std::atomic<float> masterVolume_{0.9f};
    std::atomic<float> busPeaks_[NUM_BUSES];
    std::atomic<float> masterPeakL_{0.0f};
    std::atomic<float> masterPeakR_{0.0f};

    // Performance FX parameters
    std::atomic<float> fxCrushAmount_{0.0f};
    std::atomic<float> fxFilterCutoff_{20000.0f};
    std::atomic<float> fxDelayMix_{0.0f};
    std::atomic<float> fxReverbMix_{0.0f};
    std::atomic<float> fxStutterAmount_{0.0f};
    dsp::BiquadFilter performFilterL_;
    dsp::BiquadFilter performFilterR_;

    // Sequencer
    std::atomic<float> bpm_{120.0f};
    std::atomic<float> swing_{0.0f};
    std::atomic<bool> isSeqPlaying_{false};
    std::atomic<int32_t> currentSeqStep_{0};

    StepNote sequenceGrid_[16][TOTAL_PADS]; // 16 steps x 64 pads
    double seqSampleCounter_{0.0};
    int32_t activeStep_{0};

    // Stutter buffer
    float stutterBufferL_[4096]{0.0f};
    float stutterBufferR_[4096]{0.0f};
    size_t stutterPos_{0};
};
