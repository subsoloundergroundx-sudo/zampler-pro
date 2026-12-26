//! Per-bus DSP chain (TPT state-variable filter on 32-frame grid, soft saturator,
//! delay line, peak meters) and master safety limiter (B3).

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::NUM_BUSES;

use crate::math::{abs_f32, clamp_f32, flush_denormal, soft_clip, tan_prewarp};

/// Delay line size per bus (~0.5 s at 48 kHz; power of two for branchless mask).
pub const DELAY_FRAMES: usize = 32_768;
const DELAY_MASK: usize = DELAY_FRAMES - 1;

#[derive(Copy, Clone, Debug)]
pub struct BusParams {
    pub filter_enabled: bool,
    pub cutoff_hz: f32,
    pub resonance: f32,
    pub drive: f32,
    pub delay_mix: f32,
    pub delay_feedback: f32,
    pub delay_frames: usize,
    pub gain: f32,
}

impl Default for BusParams {
    fn default() -> Self {
        Self {
            filter_enabled: false,
            cutoff_hz: 18_000.0,
            resonance: 0.707,
            drive: 0.0,
            delay_mix: 0.0,
            delay_feedback: 0.35,
            delay_frames: 12_000,
            gain: 1.0,
        }
    }
}

pub struct BusState {
    pub params: BusParams,
    // TPT SVF states (L/R)
    ic1eq_l: f32,
    ic2eq_l: f32,
    ic1eq_r: f32,
    ic2eq_r: f32,
    // Cached coefficients updated on an absolute 32-frame grid
    a1: f32,
    a2: f32,
    a3: f32,
    // Delay ring buffer (allocated once in Engine::new)
    delay_l: Vec<f32>,
    delay_r: Vec<f32>,
    delay_pos: usize,
    pub peak_l: f32,
    pub peak_r: f32,
}

impl BusState {
    pub fn new() -> Self {
        Self {
            params: BusParams::default(),
            ic1eq_l: 0.0,
            ic2eq_l: 0.0,
            ic1eq_r: 0.0,
            ic2eq_r: 0.0,
            a1: 0.0,
            a2: 0.0,
            a3: 0.0,
            delay_l: vec![0.0; DELAY_FRAMES],
            delay_r: vec![0.0; DELAY_FRAMES],
            delay_pos: 0,
            peak_l: 0.0,
            peak_r: 0.0,
        }
    }

    pub fn reset_state(&mut self) {
        self.ic1eq_l = 0.0;
        self.ic2eq_l = 0.0;
        self.ic1eq_r = 0.0;
        self.ic2eq_r = 0.0;
        self.delay_l.fill(0.0);
        self.delay_r.fill(0.0);
        self.delay_pos = 0;
    }

    fn update_svf_coeffs(&mut self, sr: f32) {
        let cutoff = clamp_f32(self.params.cutoff_hz, 20.0, sr * 0.42);
        let q = clamp_f32(self.params.resonance, 0.5, 12.0);
        let g = tan_prewarp(cutoff / sr.max(1.0));
        let k = 1.0 / q;
        let a1 = 1.0 / (1.0 + g * (g + k));
        self.a1 = a1;
        self.a2 = g * a1;
        self.a3 = g * self.a2;
    }

    #[inline]
    fn svf_lowpass(x: f32, ic1: &mut f32, ic2: &mut f32, a1: f32, a2: f32, a3: f32) -> f32 {
        let v3 = x - *ic2;
        let v1 = a1 * *ic1 + a2 * v3;
        let v2 = *ic2 + a2 * *ic1 + a3 * v3;
        *ic1 = flush_denormal(2.0 * v1 - *ic1);
        *ic2 = flush_denormal(2.0 * v2 - *ic2);
        v2
    }

    /// Processes a single bus block into `master_l`/`master_r` and updates max peak atomics.
    pub fn process_into_master(
        &mut self,
        bus_l: &mut [f32],
        bus_r: &mut [f32],
        master_l: &mut [f32],
        master_r: &mut [f32],
        now_frame: u64,
        n: usize,
        sr: f32,
        bypass_delay: bool,
    ) {
        let gain = clamp_f32(self.params.gain, 0.0, 4.0);
        let drive = clamp_f32(self.params.drive, 0.0, 4.0);
        let use_delay = !bypass_delay && self.params.delay_mix > 0.0001;
        let d_mix = clamp_f32(self.params.delay_mix, 0.0, 1.0);
        let d_fb = clamp_f32(self.params.delay_feedback, 0.0, 0.92);
        let d_len = self.params.delay_frames.clamp(1, DELAY_FRAMES - 1);

        for i in 0..n {
            // Update SVF coefficients strictly on an absolute 32-frame grid (block-size invariant).
            if self.params.filter_enabled && ((now_frame + i as u64) & 31) == 0 {
                self.update_svf_coeffs(sr);
            }

            let mut l = bus_l[i];
            let mut r = bus_r[i];

            if !l.is_finite() || !r.is_finite() {
                self.reset_state();
                l = 0.0;
                r = 0.0;
            }

            if self.params.filter_enabled {
                l = Self::svf_lowpass(l, &mut self.ic1eq_l, &mut self.ic2eq_l, self.a1, self.a2, self.a3);
                r = Self::svf_lowpass(r, &mut self.ic1eq_r, &mut self.ic2eq_r, self.a1, self.a2, self.a3);
            }

            if drive > 0.001 {
                let d = 1.0 + drive;
                l = soft_clip(l * d);
                r = soft_clip(r * d);
            }

            if use_delay {
                let read_idx = self.delay_pos.wrapping_sub(d_len) & DELAY_MASK;
                let dl = self.delay_l[read_idx];
                let dr = self.delay_r[read_idx];
                self.delay_l[self.delay_pos] = flush_denormal(l + dl * d_fb);
                self.delay_r[self.delay_pos] = flush_denormal(r + dr * d_fb);
                self.delay_pos = (self.delay_pos + 1) & DELAY_MASK;
                l = l * (1.0 - d_mix) + dl * d_mix;
                r = r * (1.0 - d_mix) + dr * d_mix;
            }

            l = flush_denormal(l * gain);
            r = flush_denormal(r * gain);

            if !l.is_finite() || !r.is_finite() {
                self.reset_state();
                l = 0.0;
                r = 0.0;
            }

            let al = abs_f32(l);
            let ar = abs_f32(r);
            if al > self.peak_l {
                self.peak_l = al;
            }
            if ar > self.peak_r {
                self.peak_r = ar;
            }

            master_l[i] += l;
            master_r[i] += r;
            bus_l[i] = 0.0;
            bus_r[i] = 0.0;
        }
    }
}

pub struct MixerBuses {
    pub buses: Vec<BusState>,
    pub bus_buf_l: Vec<Vec<f32>>,
    pub bus_buf_r: Vec<Vec<f32>>,
    pub max_block: usize,
}

impl MixerBuses {
    pub fn new(max_block: usize) -> Self {
        let cap = max_block.max(64);
        let mut buses = Vec::with_capacity(NUM_BUSES);
        let mut bus_buf_l = Vec::with_capacity(NUM_BUSES);
        let mut bus_buf_r = Vec::with_capacity(NUM_BUSES);
        for _ in 0..NUM_BUSES {
            buses.push(BusState::new());
            bus_buf_l.push(vec![0.0; cap]);
            bus_buf_r.push(vec![0.0; cap]);
        }
        Self {
            buses,
            bus_buf_l,
            bus_buf_r,
            max_block: cap,
        }
    }

    pub fn clear_buffers(&mut self, n: usize) {
        let count = n.min(self.max_block);
        for b in 0..NUM_BUSES {
            self.bus_buf_l[b][..count].fill(0.0);
            self.bus_buf_r[b][..count].fill(0.0);
        }
    }

    pub fn process_all(
        &mut self,
        master_l: &mut [f32],
        master_r: &mut [f32],
        now_frame: u64,
        n: usize,
        sr: f32,
        quality_level: u8,
    ) {
        let bypass_delay = quality_level >= 2;
        for b in 0..NUM_BUSES {
            self.buses[b].process_into_master(
                &mut self.bus_buf_l[b][..n],
                &mut self.bus_buf_r[b][..n],
                master_l,
                master_r,
                now_frame,
                n,
                sr,
                bypass_delay,
            );
        }
    }

    /// Master safety stage: non-finite guard -> soft clip -> flush denormals.
    pub fn master_safety(master_l: &mut [f32], master_r: &mut [f32], n: usize) {
        for i in 0..n {
            let l = master_l[i];
            let r = master_r[i];
            if !l.is_finite() || !r.is_finite() {
                master_l[i] = 0.0;
                master_r[i] = 0.0;
            } else {
                master_l[i] = flush_denormal(soft_clip(l));
                master_r[i] = flush_denormal(soft_clip(r));
            }
        }
    }
}
