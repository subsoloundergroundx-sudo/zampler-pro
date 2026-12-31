//! Real-time, zero-allocation 3D XYZ spatial panner for all 10 mixer channels.
//!
//! Coordinates (normalized, clamped to `[-1.0, +1.0]`):
//! - `x`: Left (`-1`) <-> Center (`0`) <-> Right (`+1`) — equal-power azimuth + subtle ITD & ILD head shadow.
//! - `y`: Back (`-1`) <-> Neutral (`0`) <-> Front (`+1`) — distance gain, air-absorption LPF & subtle rear early reflection halo.
//! - `z`: Low (`-1`) <-> Ear-level (`0`) <-> High/Air (`+1`) — gentle pinna/elevation high-shelf tilt & stereo width bias.
//!
//! Design constraints:
//! - Hard real-time safe: zero heap allocation, zero locks, zero I/O, zero logging in `process_block`.
//! - Denormal & NaN/Inf guarded on all filter states and outputs.
//! - Fast-path bypass when `(x, y, z)` are centered and smoothed states have settled.

use core::f32::consts::FRAC_PI_4;
use core::sync::atomic::{AtomicU32, Ordering};

pub const NUM_SPATIAL_CHANNELS: usize = 10;
const DELAY_BUF_LEN: usize = 1024; // Power of 2 (~21.3 ms at 48 kHz; covers ITD + rear early reflections)
const DELAY_BUF_MASK: usize = DELAY_BUF_LEN - 1;
const DENORMAL_GUARD: f32 = 1.0e-20;

#[inline]
fn sanitize_finite(v: f32) -> f32 {
    if v.is_finite() {
        v
    } else {
        0.0
    }
}

#[inline]
fn flush_denormal(v: f32) -> f32 {
    if v.abs() < DENORMAL_GUARD {
        0.0
    } else {
        v
    }
}

#[inline]
fn clamp_coord(v: f32) -> f32 {
    if !v.is_finite() {
        0.0
    } else {
        v.clamp(-1.0, 1.0)
    }
}

/// C-ABI compatible 3D pan coordinate block.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default, PartialEq)]
pub struct SpatialPanParams {
    pub x: f32, // Left (-1) .. Right (+1)
    pub y: f32, // Back (-1) .. Front (+1)
    pub z: f32, // Low (-1)  .. High/Air (+1)
}

impl SpatialPanParams {
    #[inline]
    pub const fn center() -> Self {
        Self { x: 0.0, y: 0.0, z: 0.0 }
    }

    #[inline]
    pub fn clamped(self) -> Self {
        Self {
            x: clamp_coord(self.x),
            y: clamp_coord(self.y),
            z: clamp_coord(self.z),
        }
    }

    #[inline]
    pub fn is_centered(&self) -> bool {
        self.x.abs() < 1.0e-3 && self.y.abs() < 1.0e-3 && self.z.abs() < 1.0e-3
    }
}

/// Lock-free atomic XYZ parameter slot shared between UI/control thread and audio thread.
#[repr(C)]
pub struct SpatialPanChannelAtomics {
    x_bits: AtomicU32,
    y_bits: AtomicU32,
    z_bits: AtomicU32,
}

impl Default for SpatialPanChannelAtomics {
    fn default() -> Self {
        Self::new()
    }
}

impl SpatialPanChannelAtomics {
    pub const fn new() -> Self {
        Self {
            x_bits: AtomicU32::new(0.0f32.to_bits()),
            y_bits: AtomicU32::new(0.0f32.to_bits()),
            z_bits: AtomicU32::new(0.0f32.to_bits()),
        }
    }

    #[inline]
    pub fn store(&self, p: SpatialPanParams) {
        let c = p.clamped();
        self.x_bits.store(c.x.to_bits(), Ordering::Relaxed);
        self.y_bits.store(c.y.to_bits(), Ordering::Relaxed);
        self.z_bits.store(c.z.to_bits(), Ordering::Relaxed);
    }

    #[inline]
    pub fn store_x(&self, x: f32) {
        self.x_bits.store(clamp_coord(x).to_bits(), Ordering::Relaxed);
    }

    #[inline]
    pub fn load(&self) -> SpatialPanParams {
        SpatialPanParams {
            x: f32::from_bits(self.x_bits.load(Ordering::Relaxed)),
            y: f32::from_bits(self.y_bits.load(Ordering::Relaxed)),
            z: f32::from_bits(self.z_bits.load(Ordering::Relaxed)),
        }
    }
}

/// Per-channel real-time 3D binaural/spatial processor state.
#[derive(Clone)]
pub struct SpatialPan3dState {
    smooth_x: f32,
    smooth_y: f32,
    smooth_z: f32,
    // One-pole low-pass states for head shadow (ILD) and air absorption (Y depth)
    lp_l: f32,
    lp_r: f32,
    // One-pole low-pass split states for elevation (Z) pinna/air high-shelf tilt
    elev_lp_l: f32,
    elev_lp_r: f32,
    // Tiny static delay lines for ITD (<= 0.42 ms) + rear early reflections (<= 11.7 ms)
    delay_l: [f32; DELAY_BUF_LEN],
    delay_r: [f32; DELAY_BUF_LEN],
    write_idx: usize,
    idle_settled: bool,
}

impl Default for SpatialPan3dState {
    fn default() -> Self {
        Self::new()
    }
}

impl SpatialPan3dState {
    pub const fn new() -> Self {
        Self {
            smooth_x: 0.0,
            smooth_y: 0.0,
            smooth_z: 0.0,
            lp_l: 0.0,
            lp_r: 0.0,
            elev_lp_l: 0.0,
            elev_lp_r: 0.0,
            delay_l: [0.0; DELAY_BUF_LEN],
            delay_r: [0.0; DELAY_BUF_LEN],
            write_idx: 0,
            idle_settled: true,
        }
    }

    pub fn reset(&mut self) {
        self.smooth_x = 0.0;
        self.smooth_y = 0.0;
        self.smooth_z = 0.0;
        self.lp_l = 0.0;
        self.lp_r = 0.0;
        self.elev_lp_l = 0.0;
        self.elev_lp_r = 0.0;
        self.delay_l.fill(0.0);
        self.delay_r.fill(0.0);
        self.write_idx = 0;
        self.idle_settled = true;
    }

    #[inline]
    fn read_linear(buf: &[f32; DELAY_BUF_LEN], write_idx: usize, delay_samples: f32) -> f32 {
        let clamped = delay_samples.clamp(0.0, (DELAY_BUF_LEN - 2) as f32);
        let d_int = clamped as usize;
        let frac = clamped - (d_int as f32);
        let i0 = write_idx.wrapping_sub(d_int) & DELAY_BUF_MASK;
        let i1 = i0.wrapping_sub(1) & DELAY_BUF_MASK;
        buf[i0] + (buf[i1] - buf[i0]) * frac
    }

    /// Processes an interleaved stereo block in-place (`[L0, R0, L1, R1, ...]`).
    /// Also works for arbitrary render quantum sizes (never assumes 128 frames).
    pub fn process_interleaved(
        &mut self,
        interleaved: &mut [f32],
        target: SpatialPanParams,
        sample_rate_hz: f32,
        master_gain: f32,
    ) -> (f32, f32) {
        let sr = sample_rate_hz.clamp(8_000.0, 192_000.0);
        let tgt = target.clamped();
        let frames = interleaved.len() / 2;
        if frames == 0 {
            return (0.0, 0.0);
        }

        // Fast bypass when centered and settled: pure equal-power scaled pass-through.
        if tgt.is_centered() && self.idle_settled {
            let mut peak_l = 0.0f32;
            let mut peak_r = 0.0f32;
            for f in 0..frames {
                let l = sanitize_finite(interleaved[f * 2]) * master_gain;
                let r = sanitize_finite(interleaved[f * 2 + 1]) * master_gain;
                interleaved[f * 2] = l;
                interleaved[f * 2 + 1] = r;
                let al = l.abs();
                let ar = r.abs();
                if al > peak_l { peak_l = al; }
                if ar > peak_r { peak_r = ar; }
            }
            return (peak_l, peak_r);
        }

        // Smooth coordinate tracking (~6 ms time constant) to prevent zipper noise.
        let coord_alpha = (1.0 - (-1.0 / (0.006 * sr)).exp()).clamp(0.0005, 0.25);
        // Fixed ~4.5 kHz split for elevation high-shelf air/grounding bias.
        let elev_c = (1.0 - (-core::f32::consts::TAU * 4_500.0 / sr).exp()).clamp(0.02, 0.95);
        // Maximum natural ITD (~0.40 ms ear spacing).
        let max_itd_samples = (0.00040 * sr).clamp(1.0, 32.0);
        // Rear early-reflection taps (~7.3 ms & ~11.1 ms) clamped inside buffer.
        let max_tap = (DELAY_BUF_LEN - 4) as f32;
        let er_tap_l = (0.0073 * sr).min(max_tap);
        let er_tap_r = (0.0111 * sr).min(max_tap);

        let mut peak_l = 0.0f32;
        let mut peak_r = 0.0f32;

        for f in 0..frames {
            self.smooth_x += (tgt.x - self.smooth_x) * coord_alpha;
            self.smooth_y += (tgt.y - self.smooth_y) * coord_alpha;
            self.smooth_z += (tgt.z - self.smooth_z) * coord_alpha;

            let x = self.smooth_x;
            let y = self.smooth_y;
            let z = self.smooth_z;

            let in_l = sanitize_finite(interleaved[f * 2]);
            let in_r = sanitize_finite(interleaved[f * 2 + 1]);

            let w_idx = self.write_idx;
            self.delay_l[w_idx] = in_l;
            self.delay_r[w_idx] = in_r;

            // 1. Subtle ITD micro-delay based on X azimuth (far ear slightly delayed).
            let itd_l = if x > 0.0 { x * max_itd_samples } else { 0.0 };
            let itd_r = if x < 0.0 { -x * max_itd_samples } else { 0.0 };
            let mut l = Self::read_linear(&self.delay_l, w_idx, itd_l);
            let mut r = Self::read_linear(&self.delay_r, w_idx, itd_r);

            // 2. Depth Y (Back -1 .. Front +1): rear early-reflection stereo halo + narrowing.
            let back_amt = (-y).max(0.0);
            if back_amt > 1.0e-4 {
                let er_l = Self::read_linear(&self.delay_r, w_idx, er_tap_l);
                let er_r = Self::read_linear(&self.delay_l, w_idx, er_tap_r);
                let er_mix = back_amt * 0.14;
                l = l * (1.0 - er_mix * 0.35) + er_l * er_mix;
                r = r * (1.0 - er_mix * 0.35) + er_r * er_mix;
            }

            // 3. Stereo width modulation: narrower far back, slightly wider elevated/front.
            let mid = 0.5 * (l + r);
            let side = 0.5 * (l - r);
            let width = (1.0 - back_amt * 0.42 + y.max(0.0) * 0.14 + z * 0.16).clamp(0.45, 1.38);
            l = mid + side * width;
            r = mid - side * width;

            // 4. Air-absorption (Y) + ILD head-shadowing (X) 1-pole low-pass filters.
            let base_cut_hz = 20_000.0 * (1.0 - back_amt * 0.78) + back_amt * 1_600.0;
            let cut_l_hz = (base_cut_hz * (1.0 - x.max(0.0) * 0.48)).clamp(1_400.0, 20_000.0);
            let cut_r_hz = (base_cut_hz * (1.0 - (-x).max(0.0) * 0.48)).clamp(1_400.0, 20_000.0);
            let c_l = (1.0 - (-core::f32::consts::TAU * cut_l_hz / sr).exp()).clamp(0.05, 0.99);
            let c_r = (1.0 - (-core::f32::consts::TAU * cut_r_hz / sr).exp()).clamp(0.05, 0.99);
            self.lp_l = flush_denormal(self.lp_l + (l - self.lp_l) * c_l);
            self.lp_r = flush_denormal(self.lp_r + (r - self.lp_r) * c_r);
            l = self.lp_l;
            r = self.lp_r;

            // 5. Elevation Z (Low -1 .. High/Air +1): gentle pinna high-shelf tilt around 4.5 kHz.
            self.elev_lp_l = flush_denormal(self.elev_lp_l + (l - self.elev_lp_l) * elev_c);
            self.elev_lp_r = flush_denormal(self.elev_lp_r + (r - self.elev_lp_r) * elev_c);
            let hi_l = l - self.elev_lp_l;
            let hi_r = r - self.elev_lp_r;
            let air_gain = z * 0.48; // ~±3.4 dB silky tilt
            l += hi_l * air_gain;
            r += hi_r * air_gain;

            // 6. Equal-power azimuth pan + Y distance attenuation (forward +1.6 dB .. back -6.5 dB).
            let pan_rad = (x + 1.0) * FRAC_PI_4;
            let depth_gain = if y >= 0.0 {
                1.0 + y * 0.20
            } else {
                1.0 + y * 0.52 // at y=-1 -> 0.48 (-6.4 dB)
            };
            let g_l = pan_rad.cos() * 1.414_213_5 * depth_gain * master_gain;
            let g_r = pan_rad.sin() * 1.414_213_5 * depth_gain * master_gain;

            let out_l = sanitize_finite(l * g_l);
            let out_r = sanitize_finite(r * g_r);
            interleaved[f * 2] = out_l;
            interleaved[f * 2 + 1] = out_r;

            let al = out_l.abs();
            let ar = out_r.abs();
            if al > peak_l { peak_l = al; }
            if ar > peak_r { peak_r = ar; }

            self.write_idx = (w_idx + 1) & DELAY_BUF_MASK;
        }

        self.idle_settled = tgt.is_centered()
            && self.smooth_x.abs() < 1.0e-3
            && self.smooth_y.abs() < 1.0e-3
            && self.smooth_z.abs() < 1.0e-3
            && self.lp_l.abs() < 1.0e-5
            && self.lp_r.abs() < 1.0e-5;

        (peak_l, peak_r)
    }
}

/// Complete 10-channel mixer 3D spatial panner bank (zero dynamic allocation).
pub struct SpatialPanBank {
    pub atomics: [SpatialPanChannelAtomics; NUM_SPATIAL_CHANNELS],
    pub states: [SpatialPan3dState; NUM_SPATIAL_CHANNELS],
}

impl Default for SpatialPanBank {
    fn default() -> Self {
        Self::new()
    }
}

impl SpatialPanBank {
    pub const fn new() -> Self {
        Self {
            atomics: [
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
                SpatialPanChannelAtomics::new(),
            ],
            states: [
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
                SpatialPan3dState::new(),
            ],
        }
    }

    #[inline]
    pub fn set_channel_xyz(&self, ch: usize, p: SpatialPanParams) -> bool {
        if ch >= NUM_SPATIAL_CHANNELS {
            return false;
        }
        self.atomics[ch].store(p);
        true
    }

    #[inline]
    pub fn process_channel(
        &mut self,
        ch: usize,
        interleaved: &mut [f32],
        sample_rate_hz: f32,
        master_gain: f32,
    ) -> (f32, f32) {
        if ch >= NUM_SPATIAL_CHANNELS {
            return (0.0, 0.0);
        }
        let target = self.atomics[ch].load();
        self.states[ch].process_interleaved(interleaved, target, sample_rate_hz, master_gain)
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn clamps_and_sanitizes_coords() {
        let p = SpatialPanParams { x: 5.0, y: f32::NAN, z: -2.0 }.clamped();
        assert_eq!(p.x, 1.0);
        assert_eq!(p.y, 0.0);
        assert_eq!(p.z, -1.0);
    }

    #[test]
    fn hard_left_and_depth_attenuate_as_expected() {
        let mut st = SpatialPan3dState::new();
        let mut buf = [0.5f32; 512 * 2];
        let (pl, pr) = st.process_interleaved(
            &mut buf,
            SpatialPanParams { x: -1.0, y: 0.0, z: 0.0 },
            48_000.0,
            1.0,
        );
        assert!(pl > pr * 4.0);

        let mut front = [0.5f32; 512 * 2];
        let mut back = [0.5f32; 512 * 2];
        let mut st_f = SpatialPan3dState::new();
        let mut st_b = SpatialPan3dState::new();
        let (pf, _) = st_f.process_interleaved(&mut front, SpatialPanParams { x: 0.0, y: 1.0, z: 0.0 }, 48_000.0, 1.0);
        let (pb, _) = st_b.process_interleaved(&mut back, SpatialPanParams { x: 0.0, y: -1.0, z: 0.0 }, 48_000.0, 1.0);
        assert!(pf > pb);
    }
}
