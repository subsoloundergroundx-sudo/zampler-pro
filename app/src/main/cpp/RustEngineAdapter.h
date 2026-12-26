#pragma once

/**
 * Opt-in C++ adapter hooks bridging `AudioEngine` to the Rust workspace (`libzampler_ffi.a`).
 * Compiled when CMake is configured with `-DENABLE_RUST_BRIDGE=ON` (defines `ZAMPLER_USE_RUST_CORE`).
 *
 * Guarantees preserved:
 * - Zero mutex locks or heap allocations on the Oboe real-time audio callback thread.
 * - ControlContext snapshot reads & command pops are strictly wait-free.
 * - Offline mixdown/export cancellation & progress live outside the audio thread.
 */

#include <cstdint>
#include <cstddef>

#if defined(ZAMPLER_USE_RUST_CORE)
#include "rust_bridge.h"

namespace zampler {

class RustEngineAdapter {
public:
    RustEngineAdapter() noexcept
        : ctrl_(zctrl_create()), mixdown_(zdsp_mixdown_create()) {}

    ~RustEngineAdapter() noexcept {
        if (mixdown_) zdsp_mixdown_destroy(mixdown_);
        if (ctrl_) zctrl_destroy(ctrl_);
    }

    RustEngineAdapter(const RustEngineAdapter&) = delete;
    RustEngineAdapter& operator=(const RustEngineAdapter&) = delete;

    bool isAbiCompatible() const noexcept {
        return zampler_rust_abi_version() == ZAMPLER_RUST_ABI_VERSION;
    }

    // ---- Real-Time Audio Thread Hooks (wait-free, zero-lock, zero-alloc) ----
    bool readTransportSnapshotRt(ZTransportSnapshot& outSnap) const noexcept {
        return ctrl_ != nullptr && zctrl_read_transport_snapshot(ctrl_, &outSnap) == 0;
    }

    bool popCommandRt(ZRtCommand& outCmd) const noexcept {
        return ctrl_ != nullptr && zctrl_pop_rt_command(ctrl_, &outCmd);
    }

    bool applySoftClipRt(float* interleaved, size_t totalFloats, float driveNorm, float ceilNorm, float* outGr = nullptr) const noexcept {
        return zdsp_process_soft_clip_rt(interleaved, totalFloats, driveNorm, ceilNorm, outGr) == 0;
    }

    // ---- Control / UI Thread Hooks ----
    bool setBpm(float bpm) const noexcept {
        return ctrl_ != nullptr && zctrl_set_bpm(ctrl_, bpm) == 0;
    }

    bool setPlaying(bool play) const noexcept {
        return ctrl_ != nullptr && zctrl_set_playing(ctrl_, play) == 0;
    }

    bool toggleRecord(int32_t countInBars = 0) const noexcept {
        return ctrl_ != nullptr && zctrl_toggle_record(ctrl_, countInBars) == 0;
    }

    // ---- Sampler / Waveform Hooks (reusable caller-owned buffers) ----
    size_t computeWaveformPeaks(const float* l, const float* r, size_t frames, float* outPeaks, size_t outLen) const noexcept {
        return zsamp_compute_abs_peaks(l, r, frames, outPeaks, outLen);
    }

    bool planStretch(uint8_t modeId, int32_t frames, double srcSr, double engSr, float bpm, float beats, float pitchSemi, ZStretchPlan& outPlan) const noexcept {
        return zsamp_plan_stretch(modeId, frames, srcSr, engSr, bpm, beats, pitchSemi, &outPlan);
    }

    // ---- Offline Mixdown & Export Hooks ----
    void cancelExport() const noexcept {
        if (mixdown_) zdsp_mixdown_cancel(mixdown_);
    }

    float exportProgress() const noexcept {
        return mixdown_ ? zdsp_mixdown_progress(mixdown_) : 0.0f;
    }

    int32_t mixdownAndExportWav(const char* pathUtf8, float* interleaved, size_t totalFloats, const ZMixdownConfig& cfg, int32_t formatId, bool dither) const noexcept {
        if (!mixdown_) return -1;
        return zdsp_mixdown_and_export_wav(mixdown_, pathUtf8, interleaved, totalFloats, &cfg, formatId, dither);
    }

private:
    ControlContext* ctrl_{nullptr};
    OfflineMixdownState* mixdown_{nullptr};
};

} // namespace zampler

#endif // ZAMPLER_USE_RUST_CORE
