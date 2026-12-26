//! Minimal `extern "C"` boundary for the Control, Transport & State layer.
//!
//! Ownership contract:
//! - `ControlContext` is created/destroyed strictly on the Android/control thread.
//! - The C++ Oboe real-time audio thread ONLY calls `zctrl_read_transport_snapshot`
//!   and `zctrl_pop_rt_command`, both of which are wait-free and allocation-free.

use crate::camera::{CameraSnapshot, DoubleBufferedCamera};
use crate::layout_settings::LayoutEditorState;
use crate::pattern_song::{SongStructureState, TimelineMetadata};
use crate::snapshot::{DefaultCommandRing, DoubleBufferedTransport};
use crate::transport::{TimingConfig, TransportController, TransportSnapshot};
use crate::types::{CommandType, ControlError, RtCommand};
use std::sync::Mutex;

pub struct ControlContext {
    // Non-RT control-thread state (never locked by the audio thread!).
    pub control_state: Mutex<ControlInner>,
    // Strictly lock-free bridge channels read by the C++ audio thread / UI compositor.
    pub transport_buf: DoubleBufferedTransport,
    pub camera_buf: DoubleBufferedCamera,
    pub command_ring: DefaultCommandRing,
}

pub struct ControlInner {
    pub transport: TransportController,
    pub song: SongStructureState,
    pub layout: LayoutEditorState,
}

impl ControlContext {
    pub fn new() -> Self {
        let transport = TransportController::default();
        let snap = transport.snapshot();
        let transport_buf = DoubleBufferedTransport::new();
        transport_buf.publish(snap);
        Self {
            control_state: Mutex::new(ControlInner {
                transport,
                song: SongStructureState::new(),
                layout: LayoutEditorState::default(),
            }),
            transport_buf,
            camera_buf: DoubleBufferedCamera::new(),
            command_ring: DefaultCommandRing::new(),
        }
    }
}

impl Default for ControlContext {
    fn default() -> Self {
        Self::new()
    }
}

#[no_mangle]
pub extern "C" fn zctrl_create() -> *mut ControlContext {
    Box::into_raw(Box::new(ControlContext::new()))
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_destroy(ctx: *mut ControlContext) {
    if !ctx.is_null() {
        drop(Box::from_raw(ctx));
    }
}

/// Wait-free read called by the C++ real-time audio thread (ZERO locks, ZERO alloc).
#[no_mangle]
pub unsafe extern "C" fn zctrl_read_transport_snapshot(
    ctx: *const ControlContext,
    out_snap: *mut TransportSnapshot,
) -> i32 {
    if ctx.is_null() || out_snap.is_null() {
        return ControlError::NullPointer as i32;
    }
    *out_snap = (*ctx).transport_buf.read_latest();
    ControlError::Ok as i32
}

/// Wait-free single-consumer pop called by the C++ real-time audio thread (ZERO locks, ZERO alloc).
#[no_mangle]
pub unsafe extern "C" fn zctrl_pop_rt_command(
    ctx: *const ControlContext,
    out_cmd: *mut RtCommand,
) -> bool {
    if ctx.is_null() || out_cmd.is_null() {
        return false;
    }
    match (*ctx).command_ring.pop() {
        Some(cmd) => {
            *out_cmd = cmd;
            true
        }
        None => false,
    }
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_push_rt_command(
    ctx: *const ControlContext,
    cmd: RtCommand,
) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    if (*ctx).command_ring.push(cmd) {
        ControlError::Ok as i32
    } else {
        ControlError::QueueFull as i32
    }
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_set_bpm(ctx: *const ControlContext, bpm: f32) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    let ctx_ref = &*ctx;
    let Ok(mut inner) = ctx_ref.control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    inner.transport.set_bpm(bpm);
    ctx_ref.transport_buf.publish(inner.transport.snapshot());
    let _ = ctx_ref.command_ring.push(RtCommand {
        cmd_type: CommandType::SetBpm as u8,
        value: inner.transport.bpm(),
        ..Default::default()
    });
    ControlError::Ok as i32
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_set_playing(ctx: *const ControlContext, play: bool) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    let ctx_ref = &*ctx;
    let Ok(mut inner) = ctx_ref.control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    if play {
        inner.transport.play();
    } else {
        inner.transport.stop();
    }
    ctx_ref.transport_buf.publish(inner.transport.snapshot());
    let _ = ctx_ref.command_ring.push(RtCommand {
        cmd_type: CommandType::SetPlaying as u8,
        flag: u8::from(play),
        ..Default::default()
    });
    ControlError::Ok as i32
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_toggle_record(
    ctx: *const ControlContext,
    count_in_bars: i32,
) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    let ctx_ref = &*ctx;
    let Ok(mut inner) = ctx_ref.control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    inner.transport.toggle_record(count_in_bars);
    let snap = inner.transport.snapshot();
    ctx_ref.transport_buf.publish(snap);
    let _ = ctx_ref.command_ring.push(RtCommand {
        cmd_type: CommandType::SetRecording as u8,
        flag: snap.is_recording,
        ..Default::default()
    });
    ControlError::Ok as i32
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_set_timing_config(
    ctx: *const ControlContext,
    cfg: *const TimingConfig,
) -> i32 {
    if ctx.is_null() || cfg.is_null() {
        return ControlError::NullPointer as i32;
    }
    let c = *cfg;
    if !(8_000..=192_000).contains(&c.sample_rate_hz) {
        return ControlError::InvalidSampleRate as i32;
    }
    let ctx_ref = &*ctx;
    let Ok(mut inner) = ctx_ref.control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    inner.transport.set_timing_config(c);
    ctx_ref.transport_buf.publish(inner.transport.snapshot());
    ControlError::Ok as i32
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_get_timeline_metadata(
    ctx: *const ControlContext,
    out_meta: *mut TimelineMetadata,
) -> i32 {
    if ctx.is_null() || out_meta.is_null() {
        return ControlError::NullPointer as i32;
    }
    let Ok(inner) = (*ctx).control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    *out_meta = inner.song.metadata();
    ControlError::Ok as i32
}

#[no_mangle]
pub unsafe extern "C" fn zctrl_apply_layout_preset(
    ctx: *const ControlContext,
    preset_id: u8,
    out_state: *mut LayoutEditorState,
) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    let Ok(mut inner) = (*ctx).control_state.lock() else {
        return ControlError::InvalidState as i32;
    };
    inner.layout.apply_preset(preset_id);
    if !out_state.is_null() {
        *out_state = inner.layout;
    }
    ControlError::Ok as i32
}

/// Koala-style instant Stop All command: stops transport and pushes `StopAll`
/// without muting any mixer channels.
#[no_mangle]
pub unsafe extern "C" fn zctrl_stop_all(ctx: *const ControlContext) -> i32 {
    if ctx.is_null() {
        return ControlError::NullPointer as i32;
    }
    let ctx_ref = &*ctx;
    if let Ok(mut inner) = ctx_ref.control_state.lock() {
        inner.transport.stop();
        ctx_ref.transport_buf.publish(inner.transport.snapshot());
    }
    if ctx_ref.command_ring.push(RtCommand {
        cmd_type: CommandType::StopAll as u8,
        ..Default::default()
    }) {
        ControlError::Ok as i32
    } else {
        ControlError::QueueFull as i32
    }
}

/// Lock-free publish of the latest double-buffered camera snapshot.
#[no_mangle]
pub unsafe extern "C" fn zctrl_camera_publish(
    ctx: *const ControlContext,
    snap: *const CameraSnapshot,
) -> i32 {
    if ctx.is_null() || snap.is_null() {
        return ControlError::NullPointer as i32;
    }
    (*ctx).camera_buf.publish(*snap);
    ControlError::Ok as i32
}

/// Wait-free read of the latest double-buffered camera snapshot.
#[no_mangle]
pub unsafe extern "C" fn zctrl_camera_read(
    ctx: *const ControlContext,
    out_snap: *mut CameraSnapshot,
) -> i32 {
    if ctx.is_null() || out_snap.is_null() {
        return ControlError::NullPointer as i32;
    }
    *out_snap = (*ctx).camera_buf.read_latest();
    ControlError::Ok as i32
}
