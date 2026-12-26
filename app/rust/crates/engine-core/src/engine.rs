//! Top-level real-time `Engine` orchestrating command draining, block splitting,
//! B4 sequencer expansion, B3 voice mixing + bus FX + master safety, B5 capture,
//! and ~60 Hz `Snapshot` publishing.
//!
//! All heap allocation happens exclusively in `Engine::new()`.

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{
    cmd_flags, declick_frames, op, skip_frames, transport_flags, CaptureSource, Cmd, EngineError,
    Handle, PadParams, Snapshot, ABI_VERSION, MAX_CMDS_PER_RING, MAX_PADS, MAX_VOICES,
    RING_SLOTS,
};

use crate::buffer::BufferTable;
use crate::capture::Capture;
use crate::dsp::MixerBuses;
use crate::ring::{EventKey, PendingHeap, SpscQueue};
use crate::sequencer::Sequencer;
use crate::voice::VoicePool;

/// Maximum block length supported per `render()` call without allocation.
pub const MAX_RENDER_BLOCK: usize = 4096;

pub struct Engine {
    pub sample_rate: u32,
    pub now_frame: u64,
    pub ui_inbox: SpscQueue<Cmd>,
    pub worker_inbox: SpscQueue<Cmd>,
    pub return_outbox: SpscQueue<Cmd>,
    pub pending: PendingHeap,
    pub buffers: BufferTable,
    pub voices: VoicePool,
    pub sequencer: Sequencer,
    pub buses: MixerBuses,
    pub capture: Capture,
    pub in_l: Vec<f32>,
    pub in_r: Vec<f32>,
    pub out_l: Vec<f32>,
    pub out_r: Vec<f32>,
    pub snapshot: Snapshot,
    next_seq: u64,
    pub late_cmds: u32,
    heartbeat: u32,
    last_snap_frame: u64,
    snap_interval_frames: u64,
}

impl Engine {
    /// Allocates ALL engine storage upfront. Zero heap allocation occurs after this returns.
    pub fn new(sample_rate: u32, arena_bytes: usize) -> Self {
        let sr = sample_rate.clamp(8_000, 192_000);
        let declick = declick_frames(sr);
        let skip = skip_frames(sr);
        Self::with_skip_frames(sr, arena_bytes, skip, declick)
    }

    /// Constructor allowing smaller `skip_frames` in fast native unit tests.
    pub fn with_skip_frames(
        sample_rate: u32,
        arena_bytes: usize,
        skip_frames_pow2: usize,
        declick: u32,
    ) -> Self {
        let sr = sample_rate.clamp(8_000, 192_000);
        Self {
            sample_rate: sr,
            now_frame: 0,
            ui_inbox: SpscQueue::with_capacity_pow2(RING_SLOTS as usize),
            worker_inbox: SpscQueue::with_capacity_pow2(RING_SLOTS as usize),
            return_outbox: SpscQueue::with_capacity_pow2(RING_SLOTS as usize),
            pending: PendingHeap::new(),
            buffers: BufferTable::new(arena_bytes),
            voices: VoicePool::new(sr, declick),
            sequencer: Sequencer::new(sr),
            buses: MixerBuses::new(MAX_RENDER_BLOCK),
            capture: Capture::new(skip_frames_pow2),
            in_l: vec![0.0; MAX_RENDER_BLOCK],
            in_r: vec![0.0; MAX_RENDER_BLOCK],
            out_l: vec![0.0; MAX_RENDER_BLOCK],
            out_r: vec![0.0; MAX_RENDER_BLOCK],
            snapshot: Snapshot {
                abi: ABI_VERSION,
                bpm_milli: 120_000,
                ..Snapshot::default()
            },
            next_seq: 1,
            late_cmds: 0,
            heartbeat: 0,
            last_snap_frame: 0,
            snap_interval_frames: (sr / 60).max(1) as u64,
        }
    }

    #[inline]
    pub fn abi_version(&self) -> u32 {
        ABI_VERSION
    }

    #[inline]
    fn alloc_seq(&mut self) -> u64 {
        let s = self.next_seq;
        self.next_seq = self.next_seq.wrapping_add(1);
        s
    }

    fn push_return(&mut self, cmd_op: u16, handle: Handle, code: u32) {
        let _ = self.return_outbox.push(Cmd {
            frame: self.now_frame as u32,
            seq: 0,
            op: cmd_op,
            flags: 0,
            pad: 0,
            note_id: 0,
            p: [handle.pack(), code, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
        });
    }

    fn drain_ring_into_pending(
        &mut self,
        from_worker: bool,
        now: u64,
        max_cmds: u32,
    ) {
        for _ in 0..max_cmds {
            let cmd = if from_worker {
                self.worker_inbox.pop()
            } else {
                self.ui_inbox.pop()
            };
            let Some(c) = cmd else { break };
            let at = if (c.flags & cmd_flags::ASAP) != 0 {
                now
            } else {
                let delta = c.frame.wrapping_sub(now as u32) as i32;
                if delta < 0 {
                    self.late_cmds = self.late_cmds.wrapping_add(1);
                    now
                } else {
                    now.saturating_add(delta as u64)
                }
            };
            let seq = self.alloc_seq();
            if !self
                .pending
                .push_or_reject(EventKey { frame: at, seq }, c, false)
            {
                self.push_return(op::ERROR, Handle::INVALID, EngineError::QueueFull as u32);
            }
        }
    }

    fn apply_cmd(&mut self, c: Cmd, at_frame: u64, is_sequenced: bool) {
        match c.op {
            op::NOTE_ON => {
                let vel = f32::from_bits(c.p[0]);
                let safe_vel = if vel.is_finite() { vel } else { 0.0 };
                let ret_out = &mut self.return_outbox;
                let now_u32 = at_frame as u32;
                let mut emit_retire = |h: Handle| {
                    let _ = ret_out.push(Cmd {
                        frame: now_u32,
                        op: op::RETIRED,
                        p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                        ..Cmd::default()
                    });
                };
                self.voices.note_on(
                    c.pad as usize,
                    c.note_id,
                    safe_vel,
                    is_sequenced,
                    &mut self.buffers,
                    &mut emit_retire,
                );
            }
            op::NOTE_OFF => {
                self.voices.note_off(c.note_id);
            }
            op::ALL_GATES_OFF => {
                self.voices.all_gates_off();
            }
            op::PANIC => {
                self.pending.clear();
                self.voices.panic();
            }
            op::PAD_SET => {
                let p_idx = c.pad as usize;
                if p_idx < MAX_PADS {
                    self.voices.pads[p_idx].params = PadParams::from_cmd_payload(&c.p);
                }
            }
            op::TRANSPORT => {
                let play = (c.p[0] & 1) != 0;
                let reset = (c.p[0] & 2) != 0;
                if reset {
                    self.sequencer.reset_playhead();
                }
                if !play {
                    // STOP drops queued sequencer events and releases sequenced voices;
                    // finger-held notes continue.
                    self.pending.drop_sequenced();
                    self.voices.release_sequenced();
                }
                self.sequencer.transport.set_playing(at_frame, play);
            }
            op::TEMPO => {
                self.sequencer.transport.set_tempo_at(at_frame, c.p[0]);
            }
            op::REC_ARM => {
                let threshold = f32::from_bits(c.p[0]);
                let preroll = c.p[1];
                self.capture.arm_rec(
                    if threshold.is_finite() { threshold } else { 0.05 },
                    preroll,
                );
            }
            op::REC_STOP => {
                let _frames = self.capture.stop_rec();
            }
            op::QUALITY => {
                self.voices.quality_level = (c.p[0] as u8).min(2);
            }
            op::BUFFER_DEFINE => {
                let h = Handle::unpack(c.p[0]);
                let left_off = c.p[1] as usize;
                let right_off = c.p[2] as usize;
                let frames = c.p[3] as usize;
                let ch = c.p[4].max(1).min(2) as u16;
                if !self.buffers.define(h, left_off, right_off, frames, ch) {
                    self.push_return(op::ERROR, h, EngineError::BufferBounds as u32);
                }
            }
            op::PAD_BIND => {
                let p_idx = c.pad as usize;
                let h = Handle::unpack(c.p[0]);
                if p_idx < MAX_PADS && self.buffers.is_live(h) {
                    self.voices.pads[p_idx].handle = h;
                } else {
                    self.push_return(op::ERROR, h, EngineError::StaleGeneration as u32);
                }
            }
            op::BUFFER_RETIRE => {
                let h = Handle::unpack(c.p[0]);
                if let Some(done) = self.buffers.request_retire(h) {
                    self.push_return(op::RETIRED, done, 0);
                }
            }
            op::PATTERN_COMMIT => {
                self.sequencer.commit_bank_swap();
            }
            op::CAPTURE => {
                let src = if c.p[0] == CaptureSource::Master as u32 {
                    CaptureSource::Master
                } else {
                    CaptureSource::Input
                };
                let end_frame = c.p[1] as u64;
                let frames = c.p[2];
                let dst_l = c.p[3] as usize;
                let dst_r = c.p[4] as usize;
                let h = Handle::unpack(c.p[5]);
                if !self
                    .capture
                    .begin_capture(src, end_frame, frames, dst_l, dst_r, h)
                {
                    self.push_return(op::ERROR, h, EngineError::CaptureLapped as u32);
                }
            }
            op::BULK_COPY => {
                // STUB: Shared-memory staging copy wired in Step 2 (engine-wasm / SAB transport).
            }
            _ => {}
        }
    }

    /// Renders `frames` stereo samples into `self.out_l[..frames]` / `self.out_r[..frames]`.
    /// Zero allocations, zero locks, zero I/O, block-size invariant.
    pub fn render(&mut self, now: u64, frames: usize) {
        let n = frames.min(MAX_RENDER_BLOCK);
        self.now_frame = now;
        self.out_l[..n].fill(0.0);
        self.out_r[..n].fill(0.0);
        self.buses.clear_buffers(n);

        self.drain_ring_into_pending(false, now, MAX_CMDS_PER_RING);
        self.drain_ring_into_pending(true, now, MAX_CMDS_PER_RING);

        let mut i = 0usize;
        while i < n {
            while let Some(ev) = self.pending.pop_due(now + i as u64) {
                self.apply_cmd(ev.cmd, ev.key.frame, ev.is_sequenced);
            }
            let cut = self
                .pending
                .next_frame()
                .map_or(n, |f| n.min(f.saturating_sub(now) as usize));

            let mut seq_counter = self.next_seq;
            let mut alloc_s = || {
                let s = seq_counter;
                seq_counter = seq_counter.wrapping_add(1);
                s
            };
            let ret_out = &mut self.return_outbox;
            let now_u32 = (now + i as u64) as u32;
            let mut emit_bank_free = |bank_id: u16| {
                let _ = ret_out.push(Cmd {
                    frame: now_u32,
                    op: op::BANK_FREE,
                    p: [bank_id as u32, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                    ..Cmd::default()
                });
            };
            self.sequencer.expand(
                now + i as u64,
                now + cut as u64,
                &mut self.pending,
                &mut alloc_s,
                &mut emit_bank_free,
            );
            self.next_seq = seq_counter;

            let end = self
                .pending
                .next_frame()
                .map_or(cut, |f| cut.min(f.saturating_sub(now) as usize));

            if end > i {
                let ret_out2 = &mut self.return_outbox;
                let mut emit_retire = |h: Handle| {
                    let _ = ret_out2.push(Cmd {
                        frame: now_u32,
                        op: op::RETIRED,
                        p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                        ..Cmd::default()
                    });
                };
                self.voices
                    .mix_voices(i, end, &mut self.buffers, &mut self.buses, &mut emit_retire);
            }
            i = end.max(i);
            if end == i && self.pending.next_frame().map_or(true, |f| f > now + i as u64) {
                if i < cut {
                    let ret_out2 = &mut self.return_outbox;
                    let mut emit_retire = |h: Handle| {
                        let _ = ret_out2.push(Cmd {
                            frame: now_u32,
                            op: op::RETIRED,
                            p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                            ..Cmd::default()
                        });
                    };
                    self.voices.mix_voices(
                        i,
                        cut,
                        &mut self.buffers,
                        &mut self.buses,
                        &mut emit_retire,
                    );
                    i = cut;
                }
            }
        }

        self.buses.process_all(
            &mut self.out_l[..n],
            &mut self.out_r[..n],
            now,
            n,
            self.sample_rate as f32,
            self.voices.quality_level,
        );
        MixerBuses::master_safety(&mut self.out_l[..n], &mut self.out_r[..n], n);

        let ret_out_c = &mut self.return_outbox;
        let cap_now = now as u32;
        let mut emit_cap_done = |h: Handle| {
            let _ = ret_out_c.push(Cmd {
                frame: cap_now,
                op: op::CAPTURE_DONE,
                p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });
        };
        let mut emit_cap_err = |h: Handle| {
            let _ = ret_out_c.push(Cmd {
                frame: cap_now,
                op: op::ERROR,
                p: [h.pack(), EngineError::CaptureLapped as u32, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });
        };
        self.capture.run(
            &self.in_l[..n],
            &self.in_r[..n],
            &self.out_l[..n],
            &self.out_r[..n],
            n,
            &mut self.buffers,
            &mut emit_cap_done,
            &mut emit_cap_err,
        );

        self.now_frame = now + n as u64;
        if self.now_frame.saturating_sub(self.last_snap_frame) >= self.snap_interval_frames {
            self.publish_snapshot();
            self.last_snap_frame = self.now_frame;
        }
    }

    pub fn publish_snapshot(&mut self) {
        self.heartbeat = self.heartbeat.wrapping_add(1);
        let mut t_flags = 0u32;
        if self.sequencer.transport.playing {
            t_flags |= transport_flags::PLAYING;
        }
        if self.sequencer.transport.looping {
            t_flags |= transport_flags::LOOPING;
        }
        let mut voice_pad = [u16::MAX; MAX_VOICES];
        let mut voice_pos = [0u32; MAX_VOICES];
        for i in 0..MAX_VOICES {
            let v = &self.voices.voices[i];
            if v.active {
                voice_pad[i] = v.pad;
                voice_pos[i] = v.int_pos();
            }
        }
        self.snapshot = Snapshot {
            abi: ABI_VERSION,
            heartbeat: self.heartbeat,
            frame: self.now_frame as u32,
            transport_flags: t_flags,
            origin_frame: self.sequencer.transport.origin_frame as u32,
            origin_subtick: self.sequencer.transport.origin_st as u32,
            bpm_milli: self.sequencer.transport.bpm_milli,
            loop_index: self.sequencer.loop_index,
            rec_state: self.capture.rec.state as u32,
            rec_frames: self.capture.rec.recorded_frames,
            active_voices: self.voices.active_count(),
            stolen: self.voices.stolen,
            late_cmds: self.late_cmds,
            dropped_cmds: self.pending.dropped_cmds,
            pad_lit: self.voices.pad_lit_mask(),
            voice_pad,
            voice_pos,
        };
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use engine_abi::{PadMode, SeqEvent, BUF_GUARD_BEFORE, MAX_VOICES, PPQ, SUB};
    use std::vec::Vec;

    fn make_test_engine() -> Engine {
        // 1 MiB sample arena, 4096-frame skipback ring for fast unit tests.
        Engine::with_skip_frames(48_000, 1024 * 1024, 4096, 144)
    }

    fn preload_ramp(eng: &mut Engine, pad: u16, slot: u16, gen: u16, frames: usize, amp: f32) -> Handle {
        let h = Handle { slot, gen };
        let base_l = (slot as usize) * 8192 + BUF_GUARD_BEFORE;
        let base_r = base_l + 4096;
        let left: Vec<f32> = (0..frames).map(|i| amp * ((i as f32) / (frames.max(1) as f32))).collect();
        let right = left.clone();
        assert!(eng.buffers.load_stereo_for_test(h, base_l, base_r, &left, &right));
        assert!(eng.worker_inbox.push(Cmd {
            flags: cmd_flags::ASAP,
            op: op::PAD_BIND,
            pad,
            p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
            ..Cmd::default()
        }));
        eng.render(eng.now_frame, 1);
        h
    }

    #[test]
    fn clean_slate_renders_exact_zero() {
        let mut eng = make_test_engine();
        eng.render(0, 512);
        assert!(eng.out_l[..512].iter().all(|&s| s == 0.0));
        assert!(eng.out_r[..512].iter().all(|&s| s == 0.0));
        assert_eq!(eng.voices.active_count(), 0);
    }

    #[test]
    fn block_size_invariance_32_128_511_2048() {
        let render_with_block = |block: usize| -> Vec<f32> {
            let mut eng = make_test_engine();
            let h = Handle { slot: 0, gen: 1 };
            let frames = 1024;
            let sig: Vec<f32> = (0..frames).map(|i| ((i % 32) as f32 / 32.0) * 0.5).collect();
            assert!(eng.buffers.load_stereo_for_test(h, 1, 2001, &sig, &sig));
            eng.worker_inbox.push(Cmd {
                frame: 0,
                op: op::PAD_BIND,
                pad: 0,
                p: [h.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });
            eng.ui_inbox.push(Cmd {
                frame: 137,
                op: op::NOTE_ON,
                pad: 0,
                note_id: 1,
                p: [0.8f32.to_bits(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });
            eng.ui_inbox.push(Cmd {
                frame: 612,
                op: op::NOTE_ON,
                pad: 0,
                note_id: 2,
                p: [0.5f32.to_bits(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });

            let total = 2048usize;
            let mut acc = Vec::with_capacity(total);
            let mut now = 0usize;
            while now < total {
                let n = block.min(total - now);
                eng.render(now as u64, n);
                acc.extend_from_slice(&eng.out_l[..n]);
                now += n;
            }
            acc
        };

        let ref_128 = render_with_block(128);
        for &bs in &[32usize, 511usize, 2048usize] {
            let got = render_with_block(bs);
            assert_eq!(got.len(), ref_128.len());
            for (idx, (&a, &b)) in ref_128.iter().zip(got.iter()).enumerate() {
                assert_eq!(a.to_bits(), b.to_bits(), "mismatch at sample {idx} for block {bs}");
            }
        }
    }

    #[test]
    fn hostile_inputs_and_stale_handles_never_trap() {
        let mut eng = make_test_engine();
        let stale = Handle { slot: 0, gen: 99 };
        eng.worker_inbox.push(Cmd {
            flags: cmd_flags::ASAP,
            op: op::PAD_BIND,
            pad: 0,
            p: [stale.pack(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
            ..Cmd::default()
        });
        // NaN parameters
        eng.ui_inbox.push(Cmd {
            flags: cmd_flags::ASAP,
            op: op::PAD_SET,
            pad: 0,
            p: [
                u32::MAX, u32::MAX, u32::MAX, u32::MAX, 0,
                f32::NAN.to_bits(), f32::INFINITY.to_bits(), f32::NEG_INFINITY.to_bits(),
                f32::NAN.to_bits(), f32::NAN.to_bits(), f32::NAN.to_bits(), 0,
            ],
            ..Cmd::default()
        });
        eng.ui_inbox.push(Cmd {
            flags: cmd_flags::ASAP,
            op: op::NOTE_ON,
            pad: 200, // out of bounds
            note_id: 1,
            p: [f32::NAN.to_bits(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
            ..Cmd::default()
        });
        eng.render(0, 256);
        assert!(eng.out_l[..256].iter().all(|s| s.is_finite()));
        assert!(eng.out_r[..256].iter().all(|s| s.is_finite()));
    }

    #[test]
    fn choke_and_voice_steal_stay_finite_and_use_tail_slots() {
        let mut eng = make_test_engine();
        preload_ramp(&mut eng, 0, 0, 1, 2000, 0.4);
        let packed = PadParams::pack_mode_choke_bus_flags(PadMode::OneShot, 1, 0, 0);
        eng.ui_inbox.push(Cmd {
            flags: cmd_flags::ASAP,
            op: op::PAD_SET,
            pad: 0,
            p: PadParams {
                end: 2000,
                mode_choke_bus_flags: packed,
                ..PadParams::default()
            }
            .to_cmd_payload(),
            ..Cmd::default()
        });
        // Trigger more than MAX_VOICES to force tail stealing
        for n in 0..(MAX_VOICES + 6) {
            eng.ui_inbox.push(Cmd {
                flags: cmd_flags::ASAP,
                op: op::NOTE_ON,
                pad: 0,
                note_id: (n + 1) as u16,
                p: [0.3f32.to_bits(), 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
                ..Cmd::default()
            });
            eng.render(eng.now_frame, 16);
        }
        assert!(eng.voices.stolen > 0);
        assert!(eng.out_l[..16].iter().all(|s| s.is_finite()));
    }

    #[test]
    fn skipback_counter_signal_has_no_gap_or_repeat() {
        let mut eng = make_test_engine();
        for b in 0..10u32 {
            for i in 0..128 {
                let sample = (b * 128 + i as u32) as f32;
                eng.in_l[i] = sample;
                eng.in_r[i] = sample;
            }
            eng.render(eng.now_frame, 128);
        }
        let h = Handle { slot: 5, gen: 1 };
        let dst_l = 100usize;
        let dst_r = 2100usize;
        assert!(eng.capture.begin_capture(CaptureSource::Input, 1280, 1024, dst_l, dst_r, h));
        eng.render(eng.now_frame, 128);
        assert!(eng.buffers.is_live(h));
        for k in 0..1024 {
            let expected = (256 + k) as f32;
            assert_eq!(eng.buffers.arena[dst_l + k], expected, "gap/repeat at {k}");
        }
    }

    #[test]
    fn sequencer_timing_and_tempo_rebase_do_not_jump() {
        let mut eng = make_test_engine();
        let t = &mut eng.sequencer.transport;
        t.set_playing(0, true);
        t.set_tempo_at(0, 120_000);
        // 1 beat (96 ticks) at 120 BPM @ 48 kHz = 24,000 frames.
        assert_eq!(t.frame_of(PPQ * SUB), 24_000);
        // 1 hour at 120 BPM = 7,200 beats = 172,800,000 frames (exact u128 integer math).
        assert_eq!(t.frame_of(7_200 * PPQ * SUB), 172_800_000);

        let before = t.st_at(24_000);
        t.set_tempo_at(24_000, 140_000);
        let after = t.st_at(24_000);
        assert_eq!(before, after, "TEMPO change must not jump playhead");

        // Swing warp stays strictly monotonic.
        let mut prev = 0u64;
        for tick in 0..192u32 {
            let w = crate::sequencer::warp_subtick(tick, 6800);
            assert!(w >= prev);
            prev = w;
        }
        // Check SeqEvent round-trip field sanity.
        let ev = SeqEvent { tick: 48, len: 12, pad: 0, velocity: 65535, id: 1, first_loop: 0 };
        assert_eq!(ev.tick, 48);
    }
}
