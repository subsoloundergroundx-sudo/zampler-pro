//! `extern "C"` FFI entry points for Sampler logic & Waveform analysis.
//! All routines operate on caller-owned buffers (zero heap allocation inside FFI calls).

use crate::editor::{
    apply_fade_in_place, find_zero_crossing, normalize_stereo_in_place, remove_dc_offset_in_place,
    reverse_polarity_in_place, reverse_stereo_in_place, swap_stereo_in_place,
};
use crate::stretch::{plan_stretch, SmartStretchMode, StretchPlan};
use crate::waveform::{compute_abs_peaks, compute_mip_level, PeakPair};
use crate::zones::{detect_transient_slices, slice_equal_divisions, SliceMarker};
use core::slice;

#[no_mangle]
pub unsafe extern "C" fn zsamp_find_zero_crossing(
    mono_ptr: *const f32,
    frames: usize,
    target_frame: i32,
    search_radius: i32,
) -> i32 {
    if mono_ptr.is_null() || frames == 0 {
        return target_frame;
    }
    let mono = slice::from_raw_parts(mono_ptr, frames);
    find_zero_crossing(mono, target_frame, search_radius)
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_normalize_stereo(
    left_ptr: *mut f32,
    right_ptr: *mut f32,
    frames: usize,
    target_peak: f32,
) -> f32 {
    if left_ptr.is_null() || right_ptr.is_null() || frames == 0 {
        return 1.0;
    }
    let left = slice::from_raw_parts_mut(left_ptr, frames);
    let right = slice::from_raw_parts_mut(right_ptr, frames);
    normalize_stereo_in_place(left, right, target_peak)
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_reverse_stereo(
    left_ptr: *mut f32,
    right_ptr: *mut f32,
    frames: usize,
) -> bool {
    if left_ptr.is_null() || right_ptr.is_null() || frames == 0 {
        return false;
    }
    reverse_stereo_in_place(
        slice::from_raw_parts_mut(left_ptr, frames),
        slice::from_raw_parts_mut(right_ptr, frames),
    );
    true
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_fade_stereo(
    left_ptr: *mut f32,
    right_ptr: *mut f32,
    frames: usize,
    is_fade_in: bool,
    fade_frames: usize,
) -> bool {
    if left_ptr.is_null() || right_ptr.is_null() || frames == 0 {
        return false;
    }
    apply_fade_in_place(
        slice::from_raw_parts_mut(left_ptr, frames),
        slice::from_raw_parts_mut(right_ptr, frames),
        is_fade_in,
        fade_frames,
    );
    true
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_utility_ops(
    left_ptr: *mut f32,
    right_ptr: *mut f32,
    frames: usize,
    remove_dc: bool,
    reverse_polarity: bool,
    swap_lr: bool,
) -> bool {
    if left_ptr.is_null() || right_ptr.is_null() || frames == 0 {
        return false;
    }
    let left = slice::from_raw_parts_mut(left_ptr, frames);
    let right = slice::from_raw_parts_mut(right_ptr, frames);
    if remove_dc { remove_dc_offset_in_place(left, right); }
    if reverse_polarity { reverse_polarity_in_place(left, right); }
    if swap_lr { swap_stereo_in_place(left, right); }
    true
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_plan_stretch(
    mode_id: u8,
    sample_frames: i32,
    sample_rate_hz: f64,
    engine_sample_rate_hz: f64,
    project_bpm: f32,
    stretch_beats: f32,
    pitch_semitones: f32,
    out_plan: *mut StretchPlan,
) -> bool {
    if out_plan.is_null() {
        return false;
    }
    let mode = match mode_id {
        1 => SmartStretchMode::Stretch,
        2 => SmartStretchMode::AutoBeat,
        3 => SmartStretchMode::Granular,
        _ => SmartStretchMode::Resample,
    };
    *out_plan = plan_stretch(
        mode,
        sample_frames,
        sample_rate_hz,
        engine_sample_rate_hz,
        project_bpm,
        stretch_beats,
        pitch_semitones,
    );
    true
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_compute_abs_peaks(
    left_ptr: *const f32,
    right_ptr: *const f32,
    frames: usize,
    out_peaks_ptr: *mut f32,
    out_len: usize,
) -> usize {
    if left_ptr.is_null() || right_ptr.is_null() || out_peaks_ptr.is_null() || frames == 0 || out_len == 0 {
        return 0;
    }
    compute_abs_peaks(
        slice::from_raw_parts(left_ptr, frames),
        slice::from_raw_parts(right_ptr, frames),
        slice::from_raw_parts_mut(out_peaks_ptr, out_len),
    )
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_compute_waveform_mip(
    mono_ptr: *const f32,
    frames: usize,
    mip_level: usize,
    out_bins_ptr: *mut PeakPair,
    out_len: usize,
) -> usize {
    if mono_ptr.is_null() || out_bins_ptr.is_null() || frames == 0 || out_len == 0 {
        return 0;
    }
    compute_mip_level(
        slice::from_raw_parts(mono_ptr, frames),
        mip_level,
        slice::from_raw_parts_mut(out_bins_ptr, out_len),
    )
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_slice_equal(
    total_frames: i32,
    divisions: usize,
    out_slices_ptr: *mut SliceMarker,
    out_len: usize,
) -> usize {
    if out_slices_ptr.is_null() || out_len == 0 {
        return 0;
    }
    slice_equal_divisions(
        total_frames,
        divisions,
        slice::from_raw_parts_mut(out_slices_ptr, out_len),
    )
}

#[no_mangle]
pub unsafe extern "C" fn zsamp_detect_transient_slices(
    mono_ptr: *const f32,
    frames: usize,
    sample_rate: u32,
    threshold: f32,
    min_gap_ms: f32,
    out_slices_ptr: *mut SliceMarker,
    out_len: usize,
) -> usize {
    if mono_ptr.is_null() || out_slices_ptr.is_null() || frames == 0 || out_len == 0 {
        return 0;
    }
    detect_transient_slices(
        slice::from_raw_parts(mono_ptr, frames),
        sample_rate,
        threshold,
        min_gap_ms,
        slice::from_raw_parts_mut(out_slices_ptr, out_len),
    )
}

// ============================================================================
// Zero-Copy Mmap Slot Swap & Deferred Reclamation C ABI
// ============================================================================

use crate::slot_mmap::{Cmd, Retire, SlotError, SlotHandle, SlotPipeline};
use core::ffi::{c_char, c_void};
use std::ffi::CStr;
use std::path::Path;

pub type ZSlotVoicesInUseFn = extern "C" fn(id: u64, gen: u32, user: *mut c_void) -> bool;

#[no_mangle]
pub extern "C" fn zampler_slot_pipeline_create() -> *mut SlotPipeline {
    Box::into_raw(Box::new(SlotPipeline::new()))
}

#[no_mangle]
pub unsafe extern "C" fn zampler_slot_pipeline_destroy(pipeline: *mut SlotPipeline) {
    if !pipeline.is_null() {
        drop(Box::from_raw(pipeline));
    }
}

/// Off-audio loader: maps file read-only (or converts off-thread if unaligned),
/// pins mapping in registry, and publishes `Cmd { kind: SWAP_SLOT, slot }`.
#[no_mangle]
pub unsafe extern "C" fn zampler_map_and_publish(
    pipeline: *const SlotPipeline,
    path_utf8: *const c_char,
    id: u64,
    gen: u32,
    ch: u16,
    out_handle: *mut SlotHandle,
) -> i32 {
    if pipeline.is_null() || path_utf8.is_null() {
        return SlotError::NullArg as i32;
    }
    let Ok(cstr) = CStr::from_ptr(path_utf8).to_str() else {
        return SlotError::InvalidFormat as i32;
    };
    let pipe = &*pipeline;
    match pipe.map_and_publish(Path::new(cstr), id, gen, ch) {
        Ok(handle) => {
            if !out_handle.is_null() {
                *out_handle = handle;
            }
            SlotError::Ok as i32
        }
        Err(e) => e as i32,
    }
}

#[no_mangle]
pub unsafe extern "C" fn zampler_flush_deferred_cmds(pipeline: *const SlotPipeline) -> usize {
    if pipeline.is_null() {
        return 0;
    }
    (*pipeline).flush_deferred_cmds()
}

/// RT-SAFE wait-free pop (zero locks, zero allocation). Called by C++ audio callback.
#[no_mangle]
pub unsafe extern "C" fn zampler_pop_cmd(rx: *const SlotPipeline, out: *mut Cmd) -> bool {
    if rx.is_null() || out.is_null() {
        return false;
    }
    match (*rx).pop_cmd_rt() {
        Some(cmd) => {
            *out = cmd;
            true
        }
        None => false,
    }
}

/// RT-SAFE wait-free push (zero locks, zero allocation). Called by C++ audio callback.
#[no_mangle]
pub unsafe extern "C" fn zampler_push_retire(tx: *const SlotPipeline, r: Retire) -> bool {
    if tx.is_null() {
        return false;
    }
    (*tx).push_retire_rt(r)
}

/// Off-audio cleanup loop: frees retired mappings ONLY when `!in_use_cb(id, gen, user)`.
#[no_mangle]
pub unsafe extern "C" fn zampler_drain_retire(
    pipeline: *const SlotPipeline,
    in_use_cb: Option<ZSlotVoicesInUseFn>,
    user: *mut c_void,
) -> usize {
    if pipeline.is_null() {
        return 0;
    }
    let pipe = &*pipeline;
    match in_use_cb {
        Some(cb) => pipe.drain_retire(|id, gen| cb(id, gen, user)),
        None => pipe.drain_retire(|_, _| false),
    }
}

#[no_mangle]
pub unsafe extern "C" fn zampler_slot_registry_count(pipeline: *const SlotPipeline) -> usize {
    if pipeline.is_null() {
        return 0;
    }
    (*pipeline).registry.active_count()
}

/// Zero-alloc zoomed waveform range decimator matching `AudioEngine::getWaveformSamplesRange`.
/// Writes signed mono samples across `[start_frame, start_frame + frame_count)` into `out_ptr`.
#[no_mangle]
pub unsafe extern "C" fn zsamp_sample_range_mono(
    left_ptr: *const f32,
    right_ptr: *const f32,
    total_frames: usize,
    start_frame: usize,
    frame_count: usize,
    out_ptr: *mut f32,
    out_len: usize,
) -> usize {
    if left_ptr.is_null() || out_ptr.is_null() || total_frames == 0 || frame_count == 0 || out_len == 0 {
        return 0;
    }
    let left = slice::from_raw_parts(left_ptr, total_frames);
    let right = if right_ptr.is_null() {
        None
    } else {
        Some(slice::from_raw_parts(right_ptr, total_frames))
    };
    let out = slice::from_raw_parts_mut(out_ptr, out_len);
    let safe_start = start_frame.min(total_frames - 1);
    let safe_span = frame_count.max(1).min(total_frames - safe_start);
    let step = safe_span as f64 / out_len as f64;
    for (i, dst) in out.iter_mut().enumerate() {
        let idx = (safe_start as f64 + i as f64 * step) as usize;
        let clamped_idx = idx.min(total_frames - 1);
        *dst = match right {
            Some(r) => 0.5 * (left[clamped_idx] + r[clamped_idx]),
            None => left[clamped_idx],
        };
    }
    out_len
}
