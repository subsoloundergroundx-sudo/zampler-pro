//! `extern "C"` FFI boundary for modular DSP parameters, RT soft-clipping,
//! offline mixdown, export pipeline, cancellation, and progress reporting.

use crate::error::DspError;
use crate::export::{write_wav_file, ExportFormat};
use crate::mixdown::{MixdownConfig, OfflineMixdownState};
use crate::plugins::{RtPluginParams, SoftClipProcessor};
use core::ffi::{c_char, CStr};
use core::slice;

#[no_mangle]
pub extern "C" fn zdsp_params_create() -> *mut RtPluginParams {
    Box::into_raw(Box::new(RtPluginParams::new()))
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_params_destroy(ptr: *mut RtPluginParams) {
    if !ptr.is_null() {
        drop(Box::from_raw(ptr));
    }
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_params_set(
    ptr: *const RtPluginParams,
    param_idx: usize,
    norm_val: f32,
) -> i32 {
    if ptr.is_null() {
        return DspError::NullPointer as i32;
    }
    match (*ptr).set_param(param_idx, norm_val) {
        Ok(()) => DspError::Ok as i32,
        Err(e) => e as i32,
    }
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_params_get(ptr: *const RtPluginParams, param_idx: usize) -> f32 {
    if ptr.is_null() {
        return 0.0;
    }
    (*ptr).get_param(param_idx)
}

/// Strictly lock-free, allocation-free, RT-audio-thread-safe soft-clipper entry point.
#[no_mangle]
pub unsafe extern "C" fn zdsp_process_soft_clip_rt(
    buf_ptr: *mut f32,
    total_floats: usize,
    drive_norm: f32,
    ceiling_norm: f32,
    out_gr: *mut f32,
) -> i32 {
    if buf_ptr.is_null() || total_floats == 0 {
        return DspError::NullPointer as i32;
    }
    let mut proc_state = SoftClipProcessor::default();
    proc_state.process_interleaved(
        slice::from_raw_parts_mut(buf_ptr, total_floats),
        drive_norm,
        ceiling_norm,
    );
    if !out_gr.is_null() {
        *out_gr = proc_state.gr_meter;
    }
    DspError::Ok as i32
}

#[no_mangle]
pub extern "C" fn zdsp_mixdown_create() -> *mut OfflineMixdownState {
    Box::into_raw(Box::new(OfflineMixdownState::new()))
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_mixdown_destroy(ptr: *mut OfflineMixdownState) {
    if !ptr.is_null() {
        drop(Box::from_raw(ptr));
    }
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_mixdown_cancel(ptr: *const OfflineMixdownState) {
    if !ptr.is_null() {
        (*ptr).request_cancel();
    }
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_mixdown_progress(ptr: *const OfflineMixdownState) -> f32 {
    if ptr.is_null() {
        return 0.0;
    }
    (*ptr).progress()
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_mixdown_and_export_wav(
    state_ptr: *const OfflineMixdownState,
    path_utf8: *const c_char,
    interleaved_ptr: *mut f32,
    total_floats: usize,
    cfg_ptr: *const MixdownConfig,
    format_id: i32,
    dither_enabled: bool,
) -> i32 {
    if state_ptr.is_null() || path_utf8.is_null() || interleaved_ptr.is_null() || cfg_ptr.is_null() {
        return DspError::NullPointer as i32;
    }
    let state = &*state_ptr;
    state.reset();
    let cfg = *cfg_ptr;
    let Ok(path_str) = CStr::from_ptr(path_utf8).to_str() else {
        return DspError::IoError as i32;
    };
    let fmt = match ExportFormat::from_i32(format_id) {
        Ok(f) => f,
        Err(e) => return e as i32,
    };
    let buf = slice::from_raw_parts_mut(interleaved_ptr, total_floats);
    if let Err(e) = state.process_master_bus(buf, &cfg) {
        return e as i32;
    }
    match write_wav_file(
        path_str,
        buf,
        cfg.sample_rate_hz,
        cfg.channels,
        fmt,
        dither_enabled,
        Some(state),
    ) {
        Ok(()) => DspError::Ok as i32,
        Err(e) => e as i32,
    }
}

/// Validates and clamps Zampler Rack parameter blocks in place (zero allocation).
#[no_mangle]
pub unsafe extern "C" fn zdsp_clamp_rack_params(
    puncher: *mut crate::plugins::PuncherParams,
    transient_stereo: *mut crate::plugins::TransientStereoParams,
    karburator: *mut crate::plugins::KarburatorParams,
) -> i32 {
    if !puncher.is_null() {
        *puncher = (*puncher).clamped();
    }
    if !transient_stereo.is_null() {
        *transient_stereo = (*transient_stereo).clamped();
    }
    if !karburator.is_null() {
        *karburator = (*karburator).clamped();
    }
    DspError::Ok as i32
}

#[no_mangle]
pub extern "C" fn zdsp_spatial_bank_create() -> *mut crate::spatial_pan::SpatialPanBank {
    Box::into_raw(Box::new(crate::spatial_pan::SpatialPanBank::new()))
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_spatial_bank_destroy(ptr: *mut crate::spatial_pan::SpatialPanBank) {
    if !ptr.is_null() {
        drop(Box::from_raw(ptr));
    }
}

#[no_mangle]
pub unsafe extern "C" fn zdsp_spatial_bank_set_xyz(
    ptr: *const crate::spatial_pan::SpatialPanBank,
    ch: usize,
    x: f32,
    y: f32,
    z: f32,
) -> i32 {
    if ptr.is_null() {
        return DspError::NullPointer as i32;
    }
    let ok = (*ptr).set_channel_xyz(ch, crate::spatial_pan::SpatialPanParams { x, y, z });
    if ok { DspError::Ok as i32 } else { DspError::InvalidChannels as i32 }
}

/// Hard real-time safe stereo 3D XYZ panner entry point (zero alloc, zero locks).
#[no_mangle]
pub unsafe extern "C" fn zdsp_spatial_bank_process_rt(
    ptr: *mut crate::spatial_pan::SpatialPanBank,
    ch: usize,
    interleaved_ptr: *mut f32,
    total_floats: usize,
    sample_rate_hz: f32,
    gain: f32,
    out_peak_l: *mut f32,
    out_peak_r: *mut f32,
) -> i32 {
    if ptr.is_null() || interleaved_ptr.is_null() {
        return DspError::NullPointer as i32;
    }
    let buf = slice::from_raw_parts_mut(interleaved_ptr, total_floats);
    let (pl, pr) = (*ptr).process_channel(ch, buf, sample_rate_hz, gain);
    if !out_peak_l.is_null() { *out_peak_l = pl; }
    if !out_peak_r.is_null() { *out_peak_r = pr; }
    DspError::Ok as i32
}
