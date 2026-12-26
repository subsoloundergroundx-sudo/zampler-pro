//! Voice pool (`MAX_VOICES = 64` audible + `TAIL_VOICES = 8` declick fade-outs),
//! 32.32 fixed-point phase/step, victim stealing priority, choke groups,
//! unity fast path, 4-point Hermite interpolation, and per-frame ramps (B3).

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{
    Handle, PadMode, PadParams, FP32_ONE, MAX_PADS, MAX_VOICES, NUM_BUSES, TAIL_VOICES,
    TOTAL_VOICES,
};

use crate::buffer::{BufferEntry, BufferTable};
use crate::dsp::MixerBuses;
use crate::math::{clamp_f32, flush_denormal, seconds_to_frames};

#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum EnvStage {
    Idle,
    Attack,
    Decay,
    Sustain,
    Release,
    TailFade,
}

#[derive(Copy, Clone, Debug)]
pub struct PadSlot {
    pub handle: Handle,
    pub params: PadParams,
    pub live_gain: f32,
    pub live_pan: f32,
    pub live_pitch_ratio: f32,
}

impl Default for PadSlot {
    fn default() -> Self {
        Self {
            handle: Handle::INVALID,
            params: PadParams::default(),
            live_gain: 1.0,
            live_pan: 0.0,
            live_pitch_ratio: 1.0,
        }
    }
}

#[derive(Copy, Clone, Debug)]
pub struct Voice {
    pub active: bool,
    pub is_tail: bool,
    pub pad: u16,
    pub note_id: u16,
    pub is_sequenced: bool,
    pub held: bool,
    pub choke: u8,
    pub bus: u8,
    pub mode: PadMode,
    pub handle: Handle,
    pub age: u64,
    // 32.32 fixed-point playback coordinates
    pub pos: u64,
    pub step: u64,
    pub start_frame: u32,
    pub end_frame: u32,
    pub loop_start: u32,
    pub loop_end: u32,
    // Per-frame envelope & declick state (value = cur + inc per frame)
    pub env_stage: EnvStage,
    pub env_val: f32,
    pub env_inc: f32,
    pub env_left: u32,
    pub attack_frames: u32,
    pub decay_frames: u32,
    pub sustain_lvl: f32,
    pub release_frames: u32,
    // Velocity & stereo gains
    pub gain_l: f32,
    pub gain_r: f32,
    pub tail_left: u32,
}

impl Default for Voice {
    fn default() -> Self {
        Self {
            active: false,
            is_tail: false,
            pad: 0,
            note_id: 0,
            is_sequenced: false,
            held: false,
            choke: 0,
            bus: 0,
            mode: PadMode::OneShot,
            handle: Handle::INVALID,
            age: 0,
            pos: 0,
            step: FP32_ONE,
            start_frame: 0,
            end_frame: 0,
            loop_start: 0,
            loop_end: 0,
            env_stage: EnvStage::Idle,
            env_val: 0.0,
            env_inc: 0.0,
            env_left: 0,
            attack_frames: 1,
            decay_frames: 1,
            sustain_lvl: 1.0,
            release_frames: 1,
            gain_l: 1.0,
            gain_r: 1.0,
            tail_left: 0,
        }
    }
}

impl Voice {
    #[inline]
    pub fn is_releasing(&self) -> bool {
        matches!(self.env_stage, EnvStage::Release | EnvStage::TailFade)
    }

    #[inline]
    pub fn int_pos(&self) -> u32 {
        (self.pos >> 32) as u32
    }

    #[inline]
    pub fn frac(&self) -> u32 {
        (self.pos & 0xFFFF_FFFF) as u32
    }

    #[inline]
    pub fn advance_env_frame(&mut self) -> f32 {
        let out = self.env_val;
        match self.env_stage {
            EnvStage::Idle => return 0.0,
            EnvStage::Attack => {
                self.env_val = clamp_f32(self.env_val + self.env_inc, 0.0, 1.0);
                if self.env_left <= 1 {
                    self.env_val = 1.0;
                    if self.decay_frames > 0 && self.sustain_lvl < 0.999 {
                        self.env_stage = EnvStage::Decay;
                        self.env_left = self.decay_frames;
                        self.env_inc = (self.sustain_lvl - 1.0) / (self.decay_frames as f32);
                    } else {
                        self.env_stage = EnvStage::Sustain;
                        self.env_val = self.sustain_lvl;
                        self.env_inc = 0.0;
                        self.env_left = 0;
                    }
                } else {
                    self.env_left -= 1;
                }
            }
            EnvStage::Decay => {
                self.env_val = clamp_f32(self.env_val + self.env_inc, self.sustain_lvl, 1.0);
                if self.env_left <= 1 {
                    self.env_stage = EnvStage::Sustain;
                    self.env_val = self.sustain_lvl;
                    self.env_inc = 0.0;
                    self.env_left = 0;
                } else {
                    self.env_left -= 1;
                }
            }
            EnvStage::Sustain => {}
            EnvStage::Release => {
                self.env_val = (self.env_val + self.env_inc).max(0.0);
                if self.env_left <= 1 || self.env_val <= 1e-6 {
                    self.env_val = 0.0;
                    self.env_stage = EnvStage::Idle;
                    self.active = false;
                } else {
                    self.env_left -= 1;
                }
            }
            EnvStage::TailFade => {
                self.env_val = (self.env_val + self.env_inc).max(0.0);
                if self.tail_left <= 1 || self.env_val <= 1e-6 {
                    self.env_val = 0.0;
                    self.env_stage = EnvStage::Idle;
                    self.active = false;
                } else {
                    self.tail_left -= 1;
                }
            }
        }
        flush_denormal(out)
    }

    pub fn start_release(&mut self, frames: u32) {
        if !self.active || self.env_stage == EnvStage::TailFade {
            return;
        }
        let n = frames.max(1);
        self.held = false;
        self.env_stage = EnvStage::Release;
        self.env_left = n;
        self.env_inc = -self.env_val / (n as f32);
    }

    pub fn start_tail_fade(&mut self, frames: u32) {
        if !self.active {
            return;
        }
        let n = frames.max(1);
        self.held = false;
        self.is_tail = true;
        self.env_stage = EnvStage::TailFade;
        self.tail_left = n;
        self.env_inc = -self.env_val / (n as f32);
    }
}

/// 4-point Catmull-Rom / Hermite interpolation kernel.
#[inline]
fn hermite4(xm1: f32, x0: f32, x1: f32, x2: f32, t: f32) -> f32 {
    let c = (x1 - xm1) * 0.5;
    let v = x0 - x1;
    let w = c + v;
    let a = w + v + (x2 - x0) * 0.5;
    let b_neg = w + a;
    (((a * t) - b_neg) * t + c) * t + x0
}

pub struct VoicePool {
    /// `[0..MAX_VOICES]` are primary audible slots; `[MAX_VOICES..TOTAL_VOICES]` are tail fade slots.
    pub voices: Vec<Voice>,
    pub pads: Vec<PadSlot>,
    next_age: u64,
    pub stolen: u32,
    pub declick_frames: u32,
    pub sr: f32,
    /// Quality tier: 0 = Hermite4, 1 = linear, 2 = linear + reduced voice budget + delay bypass.
    pub quality_level: u8,
}

impl VoicePool {
    pub fn new(sample_rate: u32, declick_frames: u32) -> Self {
        Self {
            voices: vec![Voice::default(); TOTAL_VOICES],
            pads: vec![PadSlot::default(); MAX_PADS],
            next_age: 1,
            stolen: 0,
            declick_frames: declick_frames.max(1),
            sr: (sample_rate.max(8_000)) as f32,
            quality_level: 0,
        }
    }

    #[inline]
    fn alloc_age(&mut self) -> u64 {
        let a = self.next_age;
        self.next_age = self.next_age.wrapping_add(1);
        a
    }

    #[inline]
    pub fn active_count(&self) -> u32 {
        let mut c = 0u32;
        for v in self.voices.iter().take(MAX_VOICES) {
            if v.active {
                c += 1;
            }
        }
        c
    }

    pub fn pad_lit_mask(&self) -> [u32; 4] {
        let mut mask = [0u32; 4];
        for v in self.voices.iter().take(MAX_VOICES) {
            if v.active && !v.is_tail {
                let p = v.pad as usize;
                if p < MAX_PADS {
                    mask[p / 32] |= 1u32 << (p & 31);
                }
            }
        }
        mask
    }

    /// Selects a victim slot using B3 priority:
    /// `releasing + quietest > oldest same pad > oldest not held > oldest`, tie: lowest index.
    fn pick_victim(&self, pad: u16, limit: usize) -> usize {
        let mut best_idx = 0usize;
        let mut best_rank = u8::MAX;
        let mut best_metric = f32::MAX;
        let mut best_age = u64::MAX;

        for i in 0..limit {
            let v = &self.voices[i];
            if !v.active {
                return i;
            }
            let (rank, metric, age) = if v.is_releasing() {
                (0u8, v.env_val, v.age)
            } else if v.pad == pad {
                (1u8, 0.0, v.age)
            } else if !v.held {
                (2u8, 0.0, v.age)
            } else {
                (3u8, 0.0, v.age)
            };

            let better = rank < best_rank
                || (rank == best_rank && metric < best_metric)
                || (rank == best_rank && metric == best_metric && age < best_age);
            if better {
                best_idx = i;
                best_rank = rank;
                best_metric = metric;
                best_age = age;
            }
        }
        best_idx
    }

    /// Moves an active primary voice into a tail fade slot; if all 8 busy, replaces the quietest.
    fn move_to_tail(&mut self, src_idx: usize, buffers: &mut BufferTable, on_retire: &mut dyn FnMut(Handle)) {
        if !self.voices[src_idx].active {
            return;
        }
        let mut tail_idx = MAX_VOICES;
        let mut quietest = f32::MAX;
        for i in MAX_VOICES..TOTAL_VOICES {
            if !self.voices[i].active {
                tail_idx = i;
                break;
            }
            if self.voices[i].env_val < quietest {
                quietest = self.voices[i].env_val;
                tail_idx = i;
            }
        }
        if self.voices[tail_idx].active {
            let old_h = self.voices[tail_idx].handle;
            self.voices[tail_idx].active = false;
            if let Some(done) = buffers.drop_ref(old_h) {
                on_retire(done);
            }
        }
        let mut fading = self.voices[src_idx];
        fading.start_tail_fade(self.declick_frames);
        self.voices[tail_idx] = fading;
        self.voices[src_idx].active = false;
    }

    /// Clamps pad positions against the bound buffer so out-of-range params never trap.
    fn clamp_pad_positions(params: &PadParams, buf_frames: usize) -> (u32, u32, u32, u32) {
        let max_f = buf_frames as u32;
        let start = params.start.min(max_f.saturating_sub(1));
        let end = if params.end == 0 || params.end > max_f {
            max_f
        } else {
            params.end
        }
        .max(start + 1)
        .min(max_f);
        let loop_start = params.loop_start.clamp(start, end.saturating_sub(1));
        let loop_end = if params.loop_end == 0 || params.loop_end > end {
            end
        } else {
            params.loop_end
        }
        .max(loop_start + 1)
        .min(end);
        (start, end, loop_start, loop_end)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn note_on(
        &mut self,
        pad_idx: usize,
        note_id: u16,
        velocity: f32,
        is_sequenced: bool,
        buffers: &mut BufferTable,
        on_retire: &mut dyn FnMut(Handle),
    ) {
        if pad_idx >= MAX_PADS {
            return;
        }
        let pad_slot = self.pads[pad_idx];
        if !buffers.is_live(pad_slot.handle) {
            return; // Empty or retiring pad is silent.
        }
        let Some(entry) = buffers.get(pad_slot.handle) else {
            return;
        };
        let buf_frames = entry.frames;
        let mode = pad_slot.params.mode();
        let choke = pad_slot.params.choke_group();

        // HOLD toggle: pressing an already-playing held/latched voice releases it smoothly.
        if mode == PadMode::Hold && !is_sequenced {
            let mut toggled_off = false;
            for v in self.voices.iter_mut().take(MAX_VOICES) {
                if v.active && !v.is_tail && v.pad == pad_idx as u16 && v.mode == PadMode::Hold && !v.is_releasing() {
                    v.start_tail_fade(self.declick_frames);
                    toggled_off = true;
                }
            }
            if toggled_off {
                return;
            }
        }

        // Choke group fade-out (non-zero group).
        if choke != 0 {
            let fade = self.declick_frames;
            for v in self.voices.iter_mut().take(MAX_VOICES) {
                if v.active && !v.is_tail && v.choke == choke && !v.is_releasing() {
                    v.start_tail_fade(fade);
                }
            }
        }

        let voice_limit = if self.quality_level >= 2 { 32 } else { MAX_VOICES };
        let slot_idx = match self.voices.iter().take(voice_limit).position(|v| !v.active) {
            Some(free_idx) => free_idx,
            None => {
                let victim = self.pick_victim(pad_idx as u16, voice_limit);
                self.move_to_tail(victim, buffers, on_retire);
                self.stolen = self.stolen.wrapping_add(1);
                victim
            }
        };

        let (start_f, end_f, loop_s, loop_e) = Self::clamp_pad_positions(&pad_slot.params, buf_frames);
        let vel = clamp_f32(velocity, 0.0, 1.0);
        let gain = clamp_f32(pad_slot.params.gain, 0.0, 4.0) * clamp_f32(pad_slot.live_gain, 0.0, 4.0) * vel;
        let pan = clamp_f32(pad_slot.live_pan, -1.0, 1.0);
        let gain_l = gain * (1.0 - pan.max(0.0));
        let gain_r = gain * (1.0 + pan.min(0.0));

        let ratio = clamp_f32(pad_slot.params.step_ratio, 0.0625, 16.0)
            * clamp_f32(pad_slot.live_pitch_ratio, 0.0625, 16.0);
        let step_fp = (clamp_f32(ratio, 0.0625, 16.0) as f64 * (FP32_ONE as f64)) as u64;

        let atk_f = seconds_to_frames(pad_slot.params.attack, self.sr);
        let dec_f = seconds_to_frames(pad_slot.params.decay, self.sr);
        let sus = clamp_f32(pad_slot.params.sustain, 0.0, 1.0);
        let rel_f = seconds_to_frames(pad_slot.params.release, self.sr);
        let (stage, env_val, env_inc, env_left) = if atk_f <= 1 {
            (EnvStage::Sustain, 1.0, 0.0, 0)
        } else {
            (EnvStage::Attack, 0.0, 1.0 / (atk_f as f32), atk_f)
        };

        if !buffers.add_ref(pad_slot.handle) {
            return;
        }
        let age = self.alloc_age();
        self.voices[slot_idx] = Voice {
            active: true,
            is_tail: false,
            pad: pad_idx as u16,
            note_id,
            is_sequenced,
            held: true,
            choke,
            bus: (pad_slot.params.bus_index() % NUM_BUSES) as u8,
            mode,
            handle: pad_slot.handle,
            age,
            pos: (start_f as u64) << 32,
            step: step_fp.max(1),
            start_frame: start_f,
            end_frame: end_f,
            loop_start: loop_s,
            loop_end: loop_e,
            env_stage: stage,
            env_val,
            env_inc,
            env_left,
            attack_frames: atk_f,
            decay_frames: dec_f,
            sustain_lvl: sus,
            release_frames: rel_f,
            gain_l,
            gain_r,
            tail_left: 0,
        };
    }

    /// Releases by `note_id`, so a sequenced NOTE_OFF never cuts a finger-held note.
    pub fn note_off(&mut self, note_id: u16) {
        for v in self.voices.iter_mut().take(MAX_VOICES) {
            if v.active && !v.is_tail && v.note_id == note_id {
                v.held = false;
                if matches!(v.mode, PadMode::Gate | PadMode::Loop) {
                    v.start_release(v.release_frames);
                }
            }
        }
    }

    /// Stops all held gates smoothly (e.g. tab blur / visibilitychange).
    pub fn all_gates_off(&mut self) {
        let fade = self.declick_frames;
        for v in self.voices.iter_mut().take(MAX_VOICES) {
            if v.active && !v.is_tail && !v.is_releasing() {
                v.start_tail_fade(fade);
            }
        }
    }

    /// Releases only sequenced voices on transport STOP; finger-held notes continue.
    pub fn release_sequenced(&mut self) {
        let fade = self.declick_frames;
        for v in self.voices.iter_mut().take(MAX_VOICES) {
            if v.active && !v.is_tail && v.is_sequenced && !v.is_releasing() {
                v.start_tail_fade(fade);
            }
        }
    }

    /// Hard panic: fade every audible & tail voice down over `declick_frames`.
    pub fn panic(&mut self) {
        let fade = self.declick_frames;
        for v in self.voices.iter_mut() {
            if v.active {
                v.start_tail_fade(fade);
            }
        }
    }

    /// Renders active primary and tail voices across sample slice `seg_start..seg_end`.
    pub fn mix_voices(
        &mut self,
        seg_start: usize,
        seg_end: usize,
        buffers: &mut BufferTable,
        buses: &mut MixerBuses,
        on_retire: &mut dyn FnMut(Handle),
    ) {
        if seg_start >= seg_end {
            return;
        }
        let use_linear = self.quality_level >= 1;
        for i in 0..TOTAL_VOICES {
            if !self.voices[i].active {
                continue;
            }
            let v = &mut self.voices[i];
            let Some(entry) = buffers.get(v.handle).copied() else {
                v.active = false;
                continue;
            };
            let bus_idx = (v.bus as usize).min(NUM_BUSES - 1);
            let dst_l = &mut buses.bus_buf_l[bus_idx];
            let dst_r = &mut buses.bus_buf_r[bus_idx];

            if v.step == FP32_ONE && v.frac() == 0 {
                // Unity fast path (SIMD128-ready linear ramp loop)
                Self::mix_unity_ramped(v, &entry, buffers, dst_l, dst_r, seg_start, seg_end);
            } else if use_linear {
                Self::mix_linear(v, &entry, buffers, dst_l, dst_r, seg_start, seg_end);
            } else {
                Self::mix_hermite4(v, &entry, buffers, dst_l, dst_r, seg_start, seg_end);
            }

            if !v.active {
                let h = v.handle;
                if let Some(done) = buffers.drop_ref(h) {
                    on_retire(done);
                }
            }
        }
    }

    #[inline]
    fn wrap_or_finish(v: &mut Voice) -> bool {
        let pos_i = v.int_pos();
        if v.mode == PadMode::Loop && v.loop_end > v.loop_start {
            if pos_i >= v.loop_end {
                let span = (v.loop_end - v.loop_start) as u64;
                let over = (pos_i - v.loop_end) as u64;
                let wrapped = v.loop_start as u64 + (over % span);
                v.pos = (wrapped << 32) | (v.frac() as u64);
            }
            true
        } else if pos_i >= v.end_frame {
            v.active = false;
            v.env_stage = EnvStage::Idle;
            false
        } else {
            true
        }
    }

    fn mix_unity_ramped(
        v: &mut Voice,
        entry: &BufferEntry,
        buffers: &BufferTable,
        dst_l: &mut [f32],
        dst_r: &mut [f32],
        seg_start: usize,
        seg_end: usize,
    ) {
        for f in seg_start..seg_end {
            if !v.active || !Self::wrap_or_finish(v) {
                break;
            }
            let idx = v.int_pos() as isize;
            let (sl, sr) = buffers.sample_lr(entry, idx);
            let env = v.advance_env_frame();
            dst_l[f] += sl * env * v.gain_l;
            dst_r[f] += sr * env * v.gain_r;
            v.pos = v.pos.wrapping_add(FP32_ONE);
        }
    }

    fn mix_linear(
        v: &mut Voice,
        entry: &BufferEntry,
        buffers: &BufferTable,
        dst_l: &mut [f32],
        dst_r: &mut [f32],
        seg_start: usize,
        seg_end: usize,
    ) {
        for f in seg_start..seg_end {
            if !v.active || !Self::wrap_or_finish(v) {
                break;
            }
            let i0 = v.int_pos() as isize;
            let i1 = if v.mode == PadMode::Loop && (i0 as u32 + 1) >= v.loop_end {
                v.loop_start as isize
            } else {
                i0 + 1
            };
            let t = (v.frac() as f32) * (1.0 / 4_294_967_296.0);
            let (l0, r0) = buffers.sample_lr(entry, i0);
            let (l1, r1) = buffers.sample_lr(entry, i1);
            let sl = l0 + (l1 - l0) * t;
            let sr = r0 + (r1 - r0) * t;
            let env = v.advance_env_frame();
            dst_l[f] += sl * env * v.gain_l;
            dst_r[f] += sr * env * v.gain_r;
            v.pos = v.pos.wrapping_add(v.step);
        }
    }

    fn mix_hermite4(
        v: &mut Voice,
        entry: &BufferEntry,
        buffers: &BufferTable,
        dst_l: &mut [f32],
        dst_r: &mut [f32],
        seg_start: usize,
        seg_end: usize,
    ) {
        let is_loop = v.mode == PadMode::Loop && v.loop_end > v.loop_start;
        let ls = v.loop_start as isize;
        let le = v.loop_end as isize;
        let lspan = (le - ls).max(1);

        let wrap_idx = |idx: isize| -> isize {
            if !is_loop {
                return idx;
            }
            let rel = (idx - ls).rem_euclid(lspan);
            ls + rel
        };

        for f in seg_start..seg_end {
            if !v.active || !Self::wrap_or_finish(v) {
                break;
            }
            let i0 = v.int_pos() as isize;
            let t = (v.frac() as f32) * (1.0 / 4_294_967_296.0);
            let (lm1, rm1) = buffers.sample_lr(entry, wrap_idx(i0 - 1));
            let (l0, r0) = buffers.sample_lr(entry, i0);
            let (l1, r1) = buffers.sample_lr(entry, wrap_idx(i0 + 1));
            let (l2, r2) = buffers.sample_lr(entry, wrap_idx(i0 + 2));
            let sl = hermite4(lm1, l0, l1, l2, t);
            let sr = hermite4(rm1, r0, r1, r2, t);
            let env = v.advance_env_frame();
            dst_l[f] += sl * env * v.gain_l;
            dst_r[f] += sr * env * v.gain_r;
            v.pos = v.pos.wrapping_add(v.step);
        }
    }
}
