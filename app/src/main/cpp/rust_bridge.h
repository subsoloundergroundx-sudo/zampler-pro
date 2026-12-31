#pragma once

#include <stdint.h>
#include <stddef.h>
#include <stdbool.h>

#ifdef __cplusplus
extern "C" {
#endif

// ============================================================================
// ABI Version
// ============================================================================
#define ZAMPLER_RUST_ABI_VERSION 3u
uint32_t zampler_rust_abi_version(void);

// ============================================================================
// Opaque handles (owned by control/non-RT thread; RT reads are wait-free)
// ============================================================================
typedef struct ControlContext ControlContext;
typedef struct RtPluginParams RtPluginParams;
typedef struct OfflineMixdownState OfflineMixdownState;

// ============================================================================
// Layer 1: Control, Transport & State (#[repr(C)] mirrors of zampler-control)
// ============================================================================
typedef struct ZTimingConfig {
    uint32_t sample_rate_hz;
    uint32_t frames_per_burst;
    uint8_t  live_oversampling;
    uint8_t  metronome_enabled;
    uint8_t  auto_quantize;
    uint8_t  song_mode;
    uint8_t  loop_enabled;
    uint8_t  _pad[3];
    float    loop_start_beat;
    float    loop_end_beat;
} ZTimingConfig;

typedef struct ZTransportSnapshot {
    uint64_t version;
    uint8_t  state;
    uint8_t  is_playing;
    uint8_t  is_recording;
    uint8_t  song_mode;
    uint8_t  loop_enabled;
    uint8_t  metronome_enabled;
    uint8_t  _pad[2];
    float    bpm;
    float    swing;
    int32_t  pattern_length_steps;
    float    loop_start_beat;
    float    loop_end_beat;
    double   seek_beat;
    uint32_t sample_rate_hz;
    uint32_t frames_per_burst;
} ZTransportSnapshot;

typedef struct ZRtCommand {
    uint8_t  cmd_type;
    uint8_t  pad_index;
    uint8_t  param_id;
    uint8_t  flag;
    uint16_t step_index;
    int16_t  pool_index;
    float    value;
    float    velocity;
    float    aux_value;
    uint32_t sequence_id;
} ZRtCommand;

typedef struct ZTimelineMetadata {
    uint8_t  lane_count;
    uint8_t  active_pattern_index;
    uint16_t pattern_clip_count;
    uint16_t automation_clip_count;
    uint16_t _pad;
    float    total_length_beats;
} ZTimelineMetadata;

typedef struct ZModularPanelSpec {
    uint8_t id;
    uint8_t order;
    uint8_t _pad[2];
    float   height_weight;
    float   width_scale;
    float   offset_x;
    float   offset_y;
} ZModularPanelSpec;

typedef struct ZLayoutEditorState {
    ZModularPanelSpec panels[2];
    uint8_t snap_enabled;
    uint8_t active_preset_id;
    uint8_t _pad[2];
    float   snap_grid_dp;
    float   ui_dpi_scale;
} ZLayoutEditorState;

ControlContext* zctrl_create(void);
void zctrl_destroy(ControlContext* ctx);
// Wait-free RT audio thread entry points (ZERO locks, ZERO allocation):
int32_t zctrl_read_transport_snapshot(const ControlContext* ctx, ZTransportSnapshot* out_snap);
bool zctrl_pop_rt_command(const ControlContext* ctx, ZRtCommand* out_cmd);
// Control/UI thread entry points:
int32_t zctrl_push_rt_command(const ControlContext* ctx, ZRtCommand cmd);
int32_t zctrl_set_bpm(const ControlContext* ctx, float bpm);
int32_t zctrl_set_playing(const ControlContext* ctx, bool play);
int32_t zctrl_toggle_record(const ControlContext* ctx, int32_t count_in_bars);
int32_t zctrl_set_timing_config(const ControlContext* ctx, const ZTimingConfig* cfg);
int32_t zctrl_get_timeline_metadata(const ControlContext* ctx, ZTimelineMetadata* out_meta);
int32_t zctrl_apply_layout_preset(const ControlContext* ctx, uint8_t preset_id, ZLayoutEditorState* out_state);

// ============================================================================
// Layer 2: Sampler Logic & Waveform Analysis (zampler-sampler)
// ============================================================================
typedef struct ZSliceMarker {
    int32_t  frame;
    float    strength;
    int16_t  assigned_pad;
    uint16_t _pad;
} ZSliceMarker;

typedef struct ZStretchPlan {
    uint8_t mode;
    uint8_t preserve_pitch;
    uint8_t _pad[2];
    float   target_beats;
    double  playback_rate;
    double  grain_size_frames;
    double  pitch_ratio;
} ZStretchPlan;

typedef struct ZPeakPair {
    float min;
    float max;
} ZPeakPair;

int32_t zsamp_find_zero_crossing(const float* mono_ptr, size_t frames, int32_t target_frame, int32_t search_radius);
float zsamp_normalize_stereo(float* left_ptr, float* right_ptr, size_t frames, float target_peak);
bool zsamp_reverse_stereo(float* left_ptr, float* right_ptr, size_t frames);
bool zsamp_fade_stereo(float* left_ptr, float* right_ptr, size_t frames, bool is_fade_in, size_t fade_frames);
bool zsamp_utility_ops(float* left_ptr, float* right_ptr, size_t frames, bool remove_dc, bool reverse_polarity, bool swap_lr);
bool zsamp_plan_stretch(
    uint8_t mode_id,
    int32_t sample_frames,
    double sample_rate_hz,
    double engine_sample_rate_hz,
    float project_bpm,
    float stretch_beats,
    float pitch_semitones,
    ZStretchPlan* out_plan
);
size_t zsamp_compute_abs_peaks(const float* left_ptr, const float* right_ptr, size_t frames, float* out_peaks_ptr, size_t out_len);
size_t zsamp_compute_waveform_mip(const float* mono_ptr, size_t frames, size_t mip_level, ZPeakPair* out_bins_ptr, size_t out_len);
size_t zsamp_slice_equal(int32_t total_frames, size_t divisions, ZSliceMarker* out_slices_ptr, size_t out_len);
size_t zsamp_detect_transient_slices(
    const float* mono_ptr,
    size_t frames,
    uint32_t sample_rate,
    float threshold,
    float min_gap_ms,
    ZSliceMarker* out_slices_ptr,
    size_t out_len
);

// ============================================================================
// Layer 3: Offline & Modular DSP Processing (zampler-dsp)
// ============================================================================
typedef struct ZMixdownConfig {
    uint32_t sample_rate_hz;
    uint32_t channels;
    float    tail_seconds;
    uint8_t  normalize;
    uint8_t  apply_master_clip;
    uint8_t  _pad[2];
    float    master_drive_norm;
    float    master_ceiling_norm;
} ZMixdownConfig;

RtPluginParams* zdsp_params_create(void);
void zdsp_params_destroy(RtPluginParams* ptr);
int32_t zdsp_params_set(const RtPluginParams* ptr, size_t param_idx, float norm_val);
float zdsp_params_get(const RtPluginParams* ptr, size_t param_idx);
int32_t zdsp_process_soft_clip_rt(float* buf_ptr, size_t total_floats, float drive_norm, float ceiling_norm, float* out_gr);

OfflineMixdownState* zdsp_mixdown_create(void);
void zdsp_mixdown_destroy(OfflineMixdownState* ptr);
void zdsp_mixdown_cancel(const OfflineMixdownState* ptr);
float zdsp_mixdown_progress(const OfflineMixdownState* ptr);
int32_t zdsp_mixdown_and_export_wav(
    const OfflineMixdownState* state_ptr,
    const char* path_utf8,
    float* interleaved_ptr,
    size_t total_floats,
    const ZMixdownConfig* cfg_ptr,
    int32_t format_id,
    bool dither_enabled
);

// ============================================================================
// Layer 2 Delta: Zero-Copy Mmap Slot Swap & Deferred Reclamation
// ============================================================================
#define ZSLOT_CMD_SWAP    1u
#define ZSLOT_CMD_TRIGGER 2u
#define ZSLOT_CMD_STOP    3u

#define ZSLOT_FLAG_VALID  (1u << 0)
#define ZSLOT_FLAG_MMAP   (1u << 1)

typedef struct ZSlotPipeline ZSlotPipeline;

typedef struct ZSlotHandle {
    uint64_t     id;
    uint32_t     gen;
    uint16_t     ch;
    uint16_t     flags;
    const float* ptr;
    size_t       frames;
    uint64_t     token;
} ZSlotHandle;

typedef struct ZSlotCmd {
    uint8_t     kind;
    uint8_t     _pad[7];
    ZSlotHandle slot;
} ZSlotCmd;

typedef struct ZSlotRetire {
    uint64_t id;
    uint32_t gen;
    uint32_t _pad;
    uint64_t token;
} ZSlotRetire;

typedef bool (*ZSlotVoicesInUseFn)(uint64_t id, uint32_t gen, void* user);

ZSlotPipeline* zampler_slot_pipeline_create(void);
void zampler_slot_pipeline_destroy(ZSlotPipeline* pipeline);
int32_t zampler_map_and_publish(
    const ZSlotPipeline* pipeline,
    const char* path_utf8,
    uint64_t id,
    uint32_t gen,
    uint16_t ch,
    ZSlotHandle* out_handle
);
size_t zampler_flush_deferred_cmds(const ZSlotPipeline* pipeline);
// Wait-free RT audio thread entry points (ZERO locks, ZERO allocation):
bool zampler_pop_cmd(const ZSlotPipeline* rx, ZSlotCmd* out);
bool zampler_push_retire(const ZSlotPipeline* tx, ZSlotRetire r);
// Off-audio cleanup thread:
size_t zampler_drain_retire(const ZSlotPipeline* pipeline, ZSlotVoicesInUseFn in_use_cb, void* user);
size_t zampler_slot_registry_count(const ZSlotPipeline* pipeline);

// ============================================================================
// Layer 4: Native In-App Recorder (zampler-recorder)
// ============================================================================
#define ZREC_CODEC_H264 0u
#define ZREC_CODEC_HEVC 1u

typedef struct ZRecorderHandle ZRecorderHandle;

typedef struct ZRecCfg {
    uint8_t  fps;
    uint8_t  codec;
    uint16_t w;
    uint16_t h;
    uint8_t  bitrate_mbps;
    uint16_t ring_mb;
    uint32_t sample_rate_hz;
    uint8_t  channels;
    uint8_t  app_only;
    uint8_t  _pad[2];
} ZRecCfg;

typedef struct ZRecStats {
    uint64_t frames_pushed;
    uint64_t frames_dropped;
    uint64_t audio_blocks_pushed;
    uint64_t audio_blocks_dropped;
    uint64_t ring_used_bytes;
    uint64_t ring_budget_bytes;
    uint64_t mux_packets_written;
    uint64_t last_video_pts_ns;
    uint64_t last_audio_pts_ns;
} ZRecStats;

typedef bool (*ZRecWriteVideoFn)(void* user, uint64_t pts_ns, uint16_t w, uint16_t h, const uint8_t* rgba, size_t len);
typedef bool (*ZRecWriteAudioFn)(void* user, uint64_t pts_ns, uint32_t sr, uint8_t ch, const float* pcm, size_t len);
typedef void (*ZRecFinalizeFn)(void* user);

typedef struct ZRecMuxCallbacks {
    void*            user;
    ZRecWriteVideoFn write_video;
    ZRecWriteAudioFn write_audio;
    ZRecFinalizeFn   finalize;
} ZRecMuxCallbacks;

ZRecorderHandle* zrec_create(const ZRecCfg* cfg_ptr);
void zrec_destroy(ZRecorderHandle* ptr);
int32_t zrec_start(ZRecorderHandle* ptr, const ZRecCfg* cfg_ptr, const ZRecMuxCallbacks* callbacks_ptr);
int32_t zrec_stop(ZRecorderHandle* ptr);
bool zrec_is_recording(const ZRecorderHandle* ptr);
int32_t zrec_push_video_rgba(const ZRecorderHandle* ptr, uint64_t pts_ns, const uint8_t* rgba_ptr, size_t rgba_len);
int32_t zrec_push_audio_f32(const ZRecorderHandle* ptr, uint64_t pts_ns, const float* pcm_ptr, size_t pcm_len);
int32_t zrec_get_stats(const ZRecorderHandle* ptr, ZRecStats* out_stats);

#ifdef __cplusplus
}
static_assert(sizeof(void*) != 8 || sizeof(ZSlotHandle) == 40, "ZSlotHandle ABI mismatch with Rust");
static_assert(sizeof(void*) != 8 || sizeof(ZSlotCmd) == 48, "ZSlotCmd ABI mismatch with Rust");
static_assert(sizeof(void*) != 8 || sizeof(ZSlotRetire) == 24, "ZSlotRetire ABI mismatch with Rust");
static_assert(sizeof(ZRecCfg) == 20, "ZRecCfg ABI mismatch with Rust");
static_assert(sizeof(ZRecStats) == 72, "ZRecStats ABI mismatch with Rust");
#endif
