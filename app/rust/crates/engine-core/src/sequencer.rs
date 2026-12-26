//! Sample-accurate lookahead sequencer using integer math from a fixed origin (B4).
//!
//! `frame_of()` uses `u128` intermediate math so multi-hour renders cannot overflow or drift.

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{
    cmd_flags, op, Cmd, PatternBankHeader, SeqEvent, MAX_SEQ_EVENTS_PER_BANK,
    MAX_SEQ_EVENTS_PER_QUANTUM, PPQ, SUB,
};

use crate::ring::{EventKey, PendingHeap};

#[derive(Copy, Clone, Debug)]
pub struct Transport {
    pub playing: bool,
    pub looping: bool,
    pub sr: u32,
    pub bpm_milli: u32,
    pub origin_frame: u64,
    pub origin_st: u64,
}

impl Transport {
    pub fn new(sample_rate: u32) -> Self {
        Self {
            playing: false,
            looping: true,
            sr: sample_rate.max(8_000),
            bpm_milli: 120_000,
            origin_frame: 0,
            origin_st: 0,
        }
    }

    /// Integer sub-tick -> engine frame conversion (cannot drift).
    #[inline]
    pub fn frame_of(&self, st: u64) -> u64 {
        if st <= self.origin_st {
            return self.origin_frame;
        }
        let delta_st = (st - self.origin_st) as u128;
        let denom = (self.bpm_milli.max(1) as u128) * (PPQ as u128) * (SUB as u128);
        let offset = (delta_st * (self.sr as u128) * 60_000u128) / denom;
        self.origin_frame.saturating_add(offset as u64)
    }

    /// Inverse integer engine frame -> sub-tick conversion (used on TEMPO rebase).
    #[inline]
    pub fn st_at(&self, frame: u64) -> u64 {
        if frame <= self.origin_frame {
            return self.origin_st;
        }
        let delta_f = (frame - self.origin_frame) as u128;
        let denom = (self.sr.max(1) as u128) * 60_000u128;
        let add_st = (delta_f * (self.bpm_milli as u128) * (PPQ as u128) * (SUB as u128)) / denom;
        self.origin_st.saturating_add(add_st as u64)
    }

    /// Rebases tempo at exact `now_frame` with zero playhead position jump.
    pub fn set_tempo_at(&mut self, now_frame: u64, new_bpm_milli: u32) {
        let clamped = new_bpm_milli.clamp(20_000, 300_000);
        if self.playing {
            self.origin_st = self.st_at(now_frame);
            self.origin_frame = now_frame;
        }
        self.bpm_milli = clamped;
    }

    pub fn set_playing(&mut self, now_frame: u64, playing: bool) {
        if playing && !self.playing {
            self.origin_frame = now_frame;
            self.origin_st = 0;
            self.playing = true;
        } else if !playing && self.playing {
            self.playing = false;
        }
    }
}

/// Non-destructive quantize: rounds raw tick to nearest multiple of `q` ticks.
#[inline]
pub fn quantize_tick(raw_tick: u32, q: u16) -> u32 {
    if q == 0 {
        return raw_tick;
    }
    let q32 = q as u32;
    ((raw_tick + q32 / 2) / q32) * q32
}

/// Piecewise-linear swing warp inside each 8th note (`48` ticks @ 96 PPQ).
///
/// `swing_bp` is clamped to `5000..=7500` (`0.50..=0.75`). Strictly monotonic (keeps event order).
#[inline]
pub fn warp_subtick(tick: u32, swing_bp: u16) -> u64 {
    let s_bp = (swing_bp.clamp(5000, 7500)) as u64; // 0.50..=0.75 scaled by 10_000
    let eighth_ticks = (PPQ / 2) as u64; // 48
    let base = (tick as u64 / eighth_ticks) * eighth_ticks;
    let p = tick as u64 % eighth_ticks;
    let half = eighth_ticks / 2; // 24

    // Multiply by 2*SUB*10_000 and divide by 10_000 to stay exact in integer arithmetic.
    let warped_in_eighth_st = if p < half {
        (p * 2 * s_bp * SUB) / 10_000
    } else {
        let head = (eighth_ticks * s_bp * SUB) / 10_000;
        let tail = ((p - half) * 2 * (10_000 - s_bp) * SUB) / 10_000;
        head + tail
    };
    base * SUB + warped_in_eighth_st
}

#[derive(Clone)]
pub struct PatternBank {
    pub header: PatternBankHeader,
    pub events: Vec<SeqEvent>,
}

impl PatternBank {
    pub fn empty(len_ticks: u32) -> Self {
        Self {
            header: PatternBankHeader {
                len_ticks: len_ticks.max(PPQ as u32),
                swing: 5000,
                quantize: 0,
                count: 0,
                _reserved: 0,
            },
            events: vec![SeqEvent::default(); MAX_SEQ_EVENTS_PER_BANK],
        }
    }

    #[inline]
    pub fn count(&self) -> usize {
        (self.header.count as usize).min(self.events.len())
    }
}

pub struct Sequencer {
    pub transport: Transport,
    pub banks: [PatternBank; 2],
    pub active_bank: usize,
    pub pending_bank_swap: bool,
    pub cursor: usize,
    pub loop_index: u32,
}

impl Sequencer {
    pub fn new(sample_rate: u32) -> Self {
        let default_len = (PPQ * 16) as u32; // 4 bars @ 4/4
        Self {
            transport: Transport::new(sample_rate),
            banks: [PatternBank::empty(default_len), PatternBank::empty(default_len)],
            active_bank: 0,
            pending_bank_swap: false,
            cursor: 0,
            loop_index: 0,
        }
    }

    #[inline]
    pub fn active(&self) -> &PatternBank {
        &self.banks[self.active_bank & 1]
    }

    #[inline]
    pub fn staging_mut(&mut self) -> &mut PatternBank {
        &mut self.banks[(self.active_bank ^ 1) & 1]
    }

    pub fn commit_bank_swap(&mut self) {
        if !self.transport.playing {
            self.active_bank ^= 1;
            self.cursor = 0;
            self.pending_bank_swap = false;
        } else {
            self.pending_bank_swap = true;
        }
    }

    pub fn reset_playhead(&mut self) {
        self.cursor = 0;
        self.loop_index = 0;
    }

    fn roll_empty_loops(&mut self, to_frame: u64, on_bank_free: &mut dyn FnMut(u16)) {
        let len_ticks = self.active().header.len_ticks.max(1) as u64;
        let len_st = len_ticks * SUB;
        let mut guard = 0usize;
        while guard < 16 {
            let next_loop_st = (self.loop_index as u64 + 1) * len_st;
            if self.transport.frame_of(next_loop_st) < to_frame {
                self.loop_index = self.loop_index.wrapping_add(1);
                if self.pending_bank_swap {
                    let freed = self.active_bank as u16;
                    self.active_bank ^= 1;
                    self.pending_bank_swap = false;
                    on_bank_free(freed);
                }
                guard += 1;
            } else {
                break;
            }
        }
    }

    /// Expands lookahead events strictly inside `[from_frame, to_frame)`.
    pub fn expand(
        &mut self,
        from_frame: u64,
        to_frame: u64,
        out: &mut PendingHeap,
        seq_gen: &mut dyn FnMut() -> u64,
        on_bank_free: &mut dyn FnMut(u16),
    ) {
        if !self.transport.playing {
            return;
        }
        let count = self.active().count();
        if count == 0 {
            self.roll_empty_loops(to_frame, on_bank_free);
            return;
        }

        for _ in 0..MAX_SEQ_EVENTS_PER_QUANTUM {
            let len_ticks = self.active().header.len_ticks.max(1) as u64;
            let len_st = len_ticks * SUB;
            let cur_count = self.active().count();
            if self.cursor >= cur_count {
                self.cursor = 0;
                self.loop_index = self.loop_index.wrapping_add(1);
                if self.pending_bank_swap {
                    let freed = self.active_bank as u16;
                    self.active_bank ^= 1;
                    self.pending_bank_swap = false;
                    on_bank_free(freed);
                }
                continue;
            }

            let ev = self.active().events[self.cursor];
            let q = self.active().header.quantize;
            let swing = self.active().header.swing;
            let q_tick = quantize_tick(ev.tick, q);
            let st = (self.loop_index as u64) * len_st + warp_subtick(q_tick, swing);
            let at = self.transport.frame_of(st);
            if at >= to_frame {
                break;
            }

            if ev.first_loop <= self.loop_index {
                let vel_norm = (ev.velocity as f32) / 65535.0;
                let on_cmd = Cmd {
                    frame: at as u32,
                    seq: 0,
                    op: op::NOTE_ON,
                    flags: cmd_flags::ASAP,
                    pad: ev.pad,
                    note_id: ev.id,
                    p: [vel_norm.to_bits(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                };
                out.push_or_reject(
                    EventKey {
                        frame: at.max(from_frame),
                        seq: seq_gen(),
                    },
                    on_cmd,
                    true,
                );

                let off_at = self.transport.frame_of(st + (ev.len as u64) * SUB);
                let off_cmd = Cmd {
                    frame: off_at as u32,
                    seq: 0,
                    op: op::NOTE_OFF,
                    flags: 0,
                    pad: ev.pad,
                    note_id: ev.id,
                    p: [0; 12],
                };
                out.push_or_reject(
                    EventKey {
                        frame: off_at.max(at.max(from_frame) + 1),
                        seq: seq_gen(),
                    },
                    off_cmd,
                    true,
                );
            }
            self.cursor += 1;
        }
    }
}
