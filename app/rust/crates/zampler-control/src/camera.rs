//! Lock-free double-buffered viewport camera snapshot and gesture accumulator.
//! Mirrors `ViewportCameraPipeline.kt` for smooth zero-jitter pinch-zoom and inertia.

use core::cell::UnsafeCell;
use core::sync::atomic::{AtomicUsize, Ordering};

pub const LOD_MACRO: u8 = 0;
pub const LOD_MID: u8 = 1;
pub const LOD_DETAIL: u8 = 2;

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct CameraSnapshot {
    pub zoom_x: f32,
    pub zoom_y: f32,
    pub pan_x: f32,
    pub pan_y: f32,
    pub vel_x: f32,
    pub lod_tier: u8,
    pub gesture_active: u8,
    pub _pad: [u8; 6],
    pub seq: u64,
}

impl Default for CameraSnapshot {
    fn default() -> Self {
        Self {
            zoom_x: 36.0,
            zoom_y: 68.0,
            pan_x: 0.0,
            pan_y: 0.0,
            vel_x: 0.0,
            lod_tier: LOD_MID,
            gesture_active: 0,
            _pad: [0; 6],
            seq: 0,
        }
    }
}

#[inline]
pub fn select_lod_tier(zoom_x: f32, gesture_active: bool) -> u8 {
    if zoom_x < 22.0 {
        LOD_MACRO
    } else if gesture_active || zoom_x < 64.0 {
        LOD_MID
    } else {
        LOD_DETAIL
    }
}

/// Non-allocating gesture accumulator updated on pointer callbacks.
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct GestureAccumulator {
    pub pending_pinch_ratio: f32,
    pub pending_delta_x: f32,
    pub pending_delta_y: f32,
    pub anchor_norm_x: f32,
    pub anchor_norm_y: f32,
    pub dirty: u8,
}

impl Default for GestureAccumulator {
    fn default() -> Self {
        Self {
            pending_pinch_ratio: 1.0,
            pending_delta_x: 0.0,
            pending_delta_y: 0.0,
            anchor_norm_x: 0.5,
            anchor_norm_y: 0.5,
            dirty: 0,
        }
    }
}

impl GestureAccumulator {
    pub fn on_pinch_move(&mut self, scale_delta: f32, focal_x: f32, focal_y: f32, vw: f32, vh: f32) {
        self.pending_pinch_ratio = (self.pending_pinch_ratio * scale_delta.clamp(0.75, 1.35)).clamp(0.25, 4.0);
        self.anchor_norm_x = (focal_x / vw.max(1.0)).clamp(0.0, 1.0);
        self.anchor_norm_y = (focal_y / vh.max(1.0)).clamp(0.0, 1.0);
        self.dirty = 1;
    }

    pub fn on_pan_move(&mut self, dx: f32, dy: f32) {
        self.pending_delta_x += dx;
        self.pending_delta_y += dy;
        self.dirty = 1;
    }

    pub fn reset(&mut self) {
        self.pending_pinch_ratio = 1.0;
        self.pending_delta_x = 0.0;
        self.pending_delta_y = 0.0;
        self.dirty = 0;
    }
}

/// Single-writer / wait-free-reader double buffer for `CameraSnapshot`.
pub struct DoubleBufferedCamera {
    active: AtomicUsize,
    slots: [UnsafeCell<CameraSnapshot>; 2],
}

unsafe impl Sync for DoubleBufferedCamera {}

impl Default for DoubleBufferedCamera {
    fn default() -> Self {
        Self::new()
    }
}

impl DoubleBufferedCamera {
    pub const fn new() -> Self {
        let def = CameraSnapshot {
            zoom_x: 36.0,
            zoom_y: 68.0,
            pan_x: 0.0,
            pan_y: 0.0,
            vel_x: 0.0,
            lod_tier: LOD_MID,
            gesture_active: 0,
            _pad: [0; 6],
            seq: 0,
        };
        Self {
            active: AtomicUsize::new(0),
            slots: [UnsafeCell::new(def), UnsafeCell::new(def)],
        }
    }

    pub fn publish(&self, snap: CameraSnapshot) {
        let next = 1 - self.active.load(Ordering::Relaxed);
        unsafe {
            *self.slots[next].get() = snap;
        }
        self.active.store(next, Ordering::Release);
    }

    pub fn read_latest(&self) -> CameraSnapshot {
        let idx = self.active.load(Ordering::Acquire);
        unsafe { *self.slots[idx].get() }
    }
}
