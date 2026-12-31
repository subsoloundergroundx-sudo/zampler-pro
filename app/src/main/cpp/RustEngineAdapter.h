#pragma once

/**
 * Unified C++ adapter bridging `AudioEngine` to the Rust workspace (`libzampler_ffi.a`)
 * when built with `-DENABLE_RUST_BRIDGE=ON` (`ZAMPLER_USE_RUST_CORE=1`), and providing an
 * ABI-identical zero-lock C++17 fallback when built without the prebuilt Rust static archive.
 *
 * Guarantees preserved in BOTH modes:
 * - Zero mutex locks or heap allocations on the Oboe real-time audio callback thread.
 * - Control snapshot reads & recorder stats snapshots are wait-free / atomic.
 * - Offline mixdown/export and video/audio muxing run strictly off the audio thread.
 */

#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstdio>

#include "rust_bridge.h"

namespace zampler {

class RustEngineAdapter {
public:
    RustEngineAdapter() noexcept {
        defaultRecCfg_.fps = 60;
        defaultRecCfg_.codec = ZREC_CODEC_H264;
        defaultRecCfg_.w = 1280;
        defaultRecCfg_.h = 720;
        defaultRecCfg_.bitrate_mbps = 12;
        defaultRecCfg_.ring_mb = 64;
        defaultRecCfg_.sample_rate_hz = 48000;
        defaultRecCfg_.channels = 2;
        defaultRecCfg_.app_only = 1;
        defaultRecCfg_._pad[0] = 0;
        defaultRecCfg_._pad[1] = 0;
#if defined(ZAMPLER_USE_RUST_CORE)
        ctrl_ = zctrl_create();
        mixdown_ = zdsp_mixdown_create();
        recorder_ = zrec_create(&defaultRecCfg_);
#endif
    }

    ~RustEngineAdapter() noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        if (recorder_) zrec_destroy(recorder_);
        if (mixdown_) zdsp_mixdown_destroy(mixdown_);
        if (ctrl_) zctrl_destroy(ctrl_);
#endif
    }

    RustEngineAdapter(const RustEngineAdapter&) = delete;
    RustEngineAdapter& operator=(const RustEngineAdapter&) = delete;

    static constexpr bool isRustLinked() noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        return true;
#else
        return false;
#endif
    }

    uint32_t abiVersion() const noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        return zampler_rust_abi_version();
#else
        return ZAMPLER_RUST_ABI_VERSION;
#endif
    }

    bool isAbiCompatible() const noexcept {
        return abiVersion() == ZAMPLER_RUST_ABI_VERSION;
    }

    void formatBridgeInfo(char* outBuf, size_t outCap) const noexcept {
        if (!outBuf || outCap == 0) return;
#if defined(ZAMPLER_USE_RUST_CORE)
        std::snprintf(
            outBuf, outCap,
            "RUST_LINKED|ABI=%u|COMPAT=%d|CRATES=control,sampler,dsp,recorder,ffi",
            abiVersion(),
            isAbiCompatible() ? 1 : 0
        );
#else
        std::snprintf(
            outBuf, outCap,
            "CPP_PARITY|ABI=%u|COMPAT=1|CRATES=zampler-ffi(unlinked)",
            ZAMPLER_RUST_ABI_VERSION
        );
#endif
    }

    // ---- Real-Time Audio Thread Hooks (wait-free, zero-lock, zero-alloc) ----
    bool readTransportSnapshotRt(ZTransportSnapshot& outSnap) const noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        return ctrl_ != nullptr && zctrl_read_transport_snapshot(ctrl_, &outSnap) == 0;
#else
        outSnap = ZTransportSnapshot{};
        outSnap.bpm = fallbackBpm_.load(std::memory_order_relaxed);
        outSnap.is_playing = fallbackPlaying_.load(std::memory_order_relaxed) ? 1u : 0u;
        outSnap.is_recording = fallbackRecording_.load(std::memory_order_relaxed) ? 1u : 0u;
        return true;
#endif
    }

    bool popCommandRt(ZRtCommand& outCmd) const noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        return ctrl_ != nullptr && zctrl_pop_rt_command(ctrl_, &outCmd);
#else
        (void)outCmd;
        return false;
#endif
    }

    bool applySoftClipRt(float* interleaved, size_t totalFloats, float driveNorm, float ceilNorm, float* outGr = nullptr) const noexcept {
#if defined(ZAMPLER_USE_RUST_CORE)
        return zdsp_process_soft_clip_rt(interleaved, totalFloats, driveNorm, ceilNorm, outGr) == 0;
#else
        if (!interleaved || totalFloats == 0) return false;
        const float drive = 1.0f + std::clamp(driveNorm, 0.0f, 1.0f) * 3.0f;
        const float ceil = std::clamp(ceilNorm, 0.1f, 1.0f);
        float maxGr = 0.0f;
        for (size_t i = 0; i < totalFloats; ++i) {
            float x = interleaved[i];
            if (!std::isfinite(x)) { interleaved[i] = 0.0f; continue; }
            const float driven = x * drive;
            const float shaped = std::tanh(driven) * ceil;
            const float diff = std::abs(driven) - std::abs(shaped);
            if (diff > maxGr) maxGr = diff;
            interleaved[i] = std::clamp(shaped, -ceil, ceil);
        }
        if (outGr) *outGr = maxGr;
        return true;
#endif
    }

    // ---- Control / UI Thread Hooks ----
    bool setBpm(float bpm) noexcept {
        fallbackBpm_.store(bpm, std::memory_order_relaxed);
#if defined(ZAMPLER_USE_RUST_CORE)
        return ctrl_ != nullptr && zctrl_set_bpm(ctrl_, bpm) == 0;
#else
        return true;
#endif
    }

    bool setPlaying(bool play) noexcept {
        fallbackPlaying_.store(play, std::memory_order_relaxed);
#if defined(ZAMPLER_USE_RUST_CORE)
        return ctrl_ != nullptr && zctrl_set_playing(ctrl_, play) == 0;
#else
        return true;
#endif
    }

    bool toggleRecord(int32_t countInBars = 0) noexcept {
        const bool next = !fallbackRecording_.load(std::memory_order_relaxed);
        fallbackRecording_.store(next, std::memory_order_relaxed);
#if defined(ZAMPLER_USE_RUST_CORE)
        return ctrl_ != nullptr && zctrl_toggle_record(ctrl_, countInBars) == 0;
#else
        (void)countInBars;
        return true;
#endif
    }

    // ---- Recorder Config & Stats (unified ABI mirror for Kotlin/UI) ----
    void setRecorderConfig(const ZRecCfg& cfg) noexcept {
        ZRecCfg safe = cfg;
        safe.fps = static_cast<uint8_t>(std::clamp<int>(cfg.fps, 15, 60));
        safe.codec = (cfg.codec == ZREC_CODEC_HEVC) ? ZREC_CODEC_HEVC : ZREC_CODEC_H264;
        safe.w = static_cast<uint16_t>(std::clamp<int>(cfg.w, 320, 3840) & ~1);
        safe.h = static_cast<uint16_t>(std::clamp<int>(cfg.h, 240, 2160) & ~1);
        safe.bitrate_mbps = static_cast<uint8_t>(std::clamp<int>(cfg.bitrate_mbps, 2, 50));
        safe.ring_mb = static_cast<uint16_t>(std::clamp<int>(cfg.ring_mb, 8, 256));
        if (safe.sample_rate_hz < 8000u || safe.sample_rate_hz > 192000u) safe.sample_rate_hz = 48000u;
        safe.channels = static_cast<uint8_t>(std::clamp<int>(cfg.channels, 1, 2));
        safe.app_only = cfg.app_only ? 1u : 0u;
        defaultRecCfg_ = safe;
        recRingBudgetBytes_.store(static_cast<uint64_t>(safe.ring_mb) * 1024ull * 1024ull, std::memory_order_relaxed);
    }

    ZRecCfg getRecorderConfig() const noexcept { return defaultRecCfg_; }

    void updateFallbackRecorderStats(const ZRecStats& stats) noexcept {
        recFramesPushed_.store(stats.frames_pushed, std::memory_order_relaxed);
        recFramesDropped_.store(stats.frames_dropped, std::memory_order_relaxed);
        recAudioPushed_.store(stats.audio_blocks_pushed, std::memory_order_relaxed);
        recAudioDropped_.store(stats.audio_blocks_dropped, std::memory_order_relaxed);
        recRingUsedBytes_.store(stats.ring_used_bytes, std::memory_order_relaxed);
        recRingBudgetBytes_.store(stats.ring_budget_bytes, std::memory_order_relaxed);
        recMuxPackets_.store(stats.mux_packets_written, std::memory_order_relaxed);
        recLastVideoPts_.store(stats.last_video_pts_ns, std::memory_order_relaxed);
        recLastAudioPts_.store(stats.last_audio_pts_ns, std::memory_order_relaxed);
    }

    ZRecStats getRecorderStats() const noexcept {
        ZRecStats s{};
#if defined(ZAMPLER_USE_RUST_CORE)
        if (recorder_ && zrec_get_stats(recorder_, &s) == 0 && s.mux_packets_written > 0) {
            return s;
        }
#endif
        s.frames_pushed = recFramesPushed_.load(std::memory_order_relaxed);
        s.frames_dropped = recFramesDropped_.load(std::memory_order_relaxed);
        s.audio_blocks_pushed = recAudioPushed_.load(std::memory_order_relaxed);
        s.audio_blocks_dropped = recAudioDropped_.load(std::memory_order_relaxed);
        s.ring_used_bytes = recRingUsedBytes_.load(std::memory_order_relaxed);
        s.ring_budget_bytes = recRingBudgetBytes_.load(std::memory_order_relaxed);
        s.mux_packets_written = recMuxPackets_.load(std::memory_order_relaxed);
        s.last_video_pts_ns = recLastVideoPts_.load(std::memory_order_relaxed);
        s.last_audio_pts_ns = recLastAudioPts_.load(std::memory_order_relaxed);
        return s;
    }

#if defined(ZAMPLER_USE_RUST_CORE)
    ZRecorderHandle* recorderHandle() const noexcept { return recorder_; }

    size_t computeWaveformPeaks(const float* l, const float* r, size_t frames, float* outPeaks, size_t outLen) const noexcept {
        return zsamp_compute_abs_peaks(l, r, frames, outPeaks, outLen);
    }

    bool planStretch(uint8_t modeId, int32_t frames, double srcSr, double engSr, float bpm, float beats, float pitchSemi, ZStretchPlan& outPlan) const noexcept {
        return zsamp_plan_stretch(modeId, frames, srcSr, engSr, bpm, beats, pitchSemi, &outPlan);
    }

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
#endif

private:
#if defined(ZAMPLER_USE_RUST_CORE)
    ControlContext* ctrl_{nullptr};
    OfflineMixdownState* mixdown_{nullptr};
    ZRecorderHandle* recorder_{nullptr};
#endif
    ZRecCfg defaultRecCfg_{};
    std::atomic<float> fallbackBpm_{120.0f};
    std::atomic<bool> fallbackPlaying_{false};
    std::atomic<bool> fallbackRecording_{false};
    std::atomic<uint64_t> recFramesPushed_{0};
    std::atomic<uint64_t> recFramesDropped_{0};
    std::atomic<uint64_t> recAudioPushed_{0};
    std::atomic<uint64_t> recAudioDropped_{0};
    std::atomic<uint64_t> recRingUsedBytes_{0};
    std::atomic<uint64_t> recRingBudgetBytes_{64ull * 1024ull * 1024ull};
    std::atomic<uint64_t> recMuxPackets_{0};
    std::atomic<uint64_t> recLastVideoPts_{0};
    std::atomic<uint64_t> recLastAudioPts_{0};
};

} // namespace zampler
