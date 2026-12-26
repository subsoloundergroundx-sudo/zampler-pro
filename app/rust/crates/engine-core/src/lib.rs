//! `engine-core` — Deterministic, zero-RT-alloc real-time audio engine core (B1–B5).
//!
//! - `#![no_std]` with `alloc`; all heap allocation happens exclusively inside `Engine::new()`.
//! - Zero locks, zero I/O, zero syscalls, and zero reachable panics inside `Engine::render()`.
//! - Testable natively on host via `cargo test -p engine-core`.

#![no_std]

extern crate alloc;
#[cfg(test)]
extern crate std;

pub mod buffer;
pub mod capture;
pub mod dsp;
pub mod engine;
pub mod ring;
pub mod sequencer;
pub mod voice;

pub use engine::Engine;
pub use engine_abi as abi;

/// Pure-`core` math helpers (no `std` / `libm` dependency on `wasm32-unknown-unknown`).
pub mod math {
    /// Denormal floor: WASM has no hardware FTZ switch, so flush every feedback write.
    pub const DENORMAL_FLOOR: f32 = 1e-20;

    #[inline]
    pub fn abs_f32(x: f32) -> f32 {
        let bits = x.to_bits() & 0x7FFF_FFFF;
        f32::from_bits(bits)
    }

    #[inline]
    pub fn flush_denormal(x: f32) -> f32 {
        if abs_f32(x) < DENORMAL_FLOOR {
            0.0
        } else {
            x
        }
    }

    #[inline]
    pub fn sanitize_f32(x: f32, fallback: f32) -> f32 {
        if x.is_finite() {
            x
        } else {
            fallback
        }
    }

    #[inline]
    pub fn clamp_f32(x: f32, lo: f32, hi: f32) -> f32 {
        if !x.is_finite() {
            return lo;
        }
        if x < lo {
            lo
        } else if x > hi {
            hi
        } else {
            x
        }
    }

    /// Smooth C1 soft clipper approximating `tanh(x)` without `libm`.
    #[inline]
    pub fn soft_clip(x: f32) -> f32 {
        if !x.is_finite() {
            return 0.0;
        }
        let c = clamp_f32(x, -3.0, 3.0);
        let x2 = c * c;
        c * (27.0 + x2) / (27.0 + 9.0 * x2)
    }

    /// Fast rational approximation of `tan(x)` for `x` in `(0, 1.3]` (SVF cutoff prewarp).
    #[inline]
    pub fn tan_prewarp(norm_freq: f32) -> f32 {
        let x = clamp_f32(norm_freq, 0.0005, 0.42) * core::f32::consts::PI;
        let x2 = x * x;
        // Padé [3/2] approximation: accurate across 20 Hz..20 kHz @ 48 kHz
        let num = x * (15.0 - x2);
        let den = 15.0 - 6.0 * x2;
        if abs_f32(den) < 1e-6 {
            10.0
        } else {
            clamp_f32(num / den, 0.001, 20.0)
        }
    }

    /// Converts duration in seconds to linear ramp increment per frame (minimum 1 frame).
    #[inline]
    pub fn seconds_to_frames(sec: f32, sr: f32) -> u32 {
        let s = clamp_f32(sec, 0.0, 30.0);
        let raw = s * sr;
        if raw < 1.0 {
            1
        } else if raw > (u32::MAX as f32) {
            u32::MAX
        } else {
            raw as u32
        }
    }
}
