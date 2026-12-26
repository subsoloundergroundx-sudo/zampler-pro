//! RT-owned skipback ring buffers (`ring_in`, `ring_master`), chunked `CopyJob`
//! capture into the sample arena, and threshold-armed recording state (B5).

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{CaptureSource, Handle, RecStateId, CHUNK_FRAMES};

use crate::buffer::BufferTable;
use crate::math::abs_f32;

#[derive(Copy, Clone, Debug)]
pub struct CopyJob {
    pub source: CaptureSource,
    /// Next read index in the wrapped skipback ring (`0..skip_frames`).
    pub next_ring_pos: u32,
    pub total_frames: u32,
    pub copied_frames: u32,
    pub dst_left_offset: usize,
    pub dst_right_offset: usize,
    pub handle: Handle,
}

#[derive(Copy, Clone, Debug)]
pub struct RecConfig {
    pub state: RecStateId,
    pub threshold: f32,
    pub preroll_frames: u32,
    pub recorded_frames: u32,
    pub trigger_ring_pos: u32,
}

impl Default for RecConfig {
    fn default() -> Self {
        Self {
            state: RecStateId::Idle,
            threshold: 0.05,
            preroll_frames: 256,
            recorded_frames: 0,
            trigger_ring_pos: 0,
        }
    }
}

/// Only the RT thread reads or writes these rings: zero race, zero seqlock.
pub struct Capture {
    pub ring_in_l: Vec<f32>,
    pub ring_in_r: Vec<f32>,
    pub ring_master_l: Vec<f32>,
    pub ring_master_r: Vec<f32>,
    pub skip_frames: usize,
    pub skip_mask: usize,
    /// Monotonic wrapped frame counter inside the skipback ring.
    pub write_pos: u32,
    pub total_written: u64,
    pub job: Option<CopyJob>,
    pub rec: RecConfig,
    pub aborted_jobs: u32,
}

impl Capture {
    pub fn new(skip_frames_pow2: usize) -> Self {
        let cap = skip_frames_pow2.max(64).next_power_of_two();
        Self {
            ring_in_l: vec![0.0; cap],
            ring_in_r: vec![0.0; cap],
            ring_master_l: vec![0.0; cap],
            ring_master_r: vec![0.0; cap],
            skip_frames: cap,
            skip_mask: cap - 1,
            write_pos: 0,
            total_written: 0,
            job: None,
            rec: RecConfig::default(),
            aborted_jobs: 0,
        }
    }

    pub fn arm_rec(&mut self, threshold: f32, preroll_frames: u32) {
        self.rec = RecConfig {
            state: RecStateId::Armed,
            threshold: threshold.clamp(0.0001, 1.0),
            preroll_frames: preroll_frames.min((self.skip_frames / 2) as u32),
            recorded_frames: 0,
            trigger_ring_pos: 0,
        };
    }

    pub fn stop_rec(&mut self) -> u32 {
        let frames = self.rec.recorded_frames;
        self.rec.state = RecStateId::Idle;
        frames
    }

    /// Starts a skipback capture ending at `end_frame` (heard at button press).
    pub fn begin_capture(
        &mut self,
        source: CaptureSource,
        end_frame: u64,
        frames: u32,
        dst_left_offset: usize,
        dst_right_offset: usize,
        handle: Handle,
    ) -> bool {
        let count = (frames as usize).min(self.skip_frames.saturating_sub(1));
        if count == 0 || (end_frame > self.total_written) {
            return false;
        }
        let age_from_now = self.total_written - end_frame;
        if age_from_now + count as u64 >= self.skip_frames as u64 {
            return false;
        }
        let start_pos = self
            .write_pos
            .wrapping_sub(age_from_now as u32)
            .wrapping_sub(count as u32);
        self.job = Some(CopyJob {
            source,
            next_ring_pos: start_pos,
            total_frames: count as u32,
            copied_frames: 0,
            dst_left_offset,
            dst_right_offset,
            handle,
        });
        true
    }

    /// Writes wrapped stereo input & master blocks (at most two slice copies per channel),
    /// advances any active `CopyJob`, and updates `REC_ARM`/`RECORDING` state.
    pub fn run(
        &mut self,
        in_l: &[f32],
        in_r: &[f32],
        master_l: &[f32],
        master_r: &[f32],
        n: usize,
        buffers: &mut BufferTable,
        on_capture_done: &mut dyn FnMut(Handle),
        on_capture_error: &mut dyn FnMut(Handle),
    ) {
        let count = n.min(in_l.len()).min(in_r.len()).min(master_l.len()).min(master_r.len());
        let start_w = (self.write_pos as usize) & self.skip_mask;
        let first = (self.skip_frames - start_w).min(count);
        let second = count - first;

        self.ring_in_l[start_w..start_w + first].copy_from_slice(&in_l[..first]);
        self.ring_in_r[start_w..start_w + first].copy_from_slice(&in_r[..first]);
        self.ring_master_l[start_w..start_w + first].copy_from_slice(&master_l[..first]);
        self.ring_master_r[start_w..start_w + first].copy_from_slice(&master_r[..first]);
        if second > 0 {
            self.ring_in_l[..second].copy_from_slice(&in_l[first..count]);
            self.ring_in_r[..second].copy_from_slice(&in_r[first..count]);
            self.ring_master_l[..second].copy_from_slice(&master_l[first..count]);
            self.ring_master_r[..second].copy_from_slice(&master_r[first..count]);
        }

        self.write_pos = self.write_pos.wrapping_add(count as u32);
        self.total_written = self.total_written.wrapping_add(count as u64);

        // Threshold trigger + preroll accounting (STUB: streaming span emission to Worker belongs to Step 3).
        match self.rec.state {
            RecStateId::Idle => {}
            RecStateId::Armed => {
                for i in 0..count {
                    let peak = abs_f32(in_l[i]).max(abs_f32(in_r[i]));
                    if peak >= self.rec.threshold {
                        self.rec.state = RecStateId::Recording;
                        let triggered_at = self
                            .write_pos
                            .wrapping_sub(count as u32)
                            .wrapping_add(i as u32);
                        self.rec.trigger_ring_pos = triggered_at.wrapping_sub(self.rec.preroll_frames);
                        self.rec.recorded_frames = self.rec.preroll_frames + (count - i) as u32;
                        break;
                    }
                }
            }
            RecStateId::Recording => {
                self.rec.recorded_frames = self.rec.recorded_frames.saturating_add(count as u32);
            }
        }

        // Advance active chunked skipback copy job (at most CHUNK_FRAMES per quantum).
        if let Some(mut job) = self.job.take() {
            let lag = self.write_pos.wrapping_sub(job.next_ring_pos) as usize;
            if lag > self.skip_frames.saturating_sub(count) {
                self.aborted_jobs = self.aborted_jobs.wrapping_add(1);
                on_capture_error(job.handle);
                return;
            }
            let remaining = (job.total_frames - job.copied_frames) as usize;
            let k = remaining.min(CHUNK_FRAMES);
            let src_start = (job.next_ring_pos as usize) & self.skip_mask;
            let c1 = (self.skip_frames - src_start).min(k);
            let c2 = k - c1;

            let (ring_l, ring_r) = match job.source {
                CaptureSource::Input => (&self.ring_in_l, &self.ring_in_r),
                CaptureSource::Master => (&self.ring_master_l, &self.ring_master_r),
            };
            let dst_l = job.dst_left_offset + job.copied_frames as usize;
            let dst_r = job.dst_right_offset + job.copied_frames as usize;

            let ok = buffers.copy_into_arena(dst_l, &ring_l[src_start..src_start + c1])
                && buffers.copy_into_arena(dst_r, &ring_r[src_start..src_start + c1])
                && (c2 == 0
                    || (buffers.copy_into_arena(dst_l + c1, &ring_l[..c2])
                        && buffers.copy_into_arena(dst_r + c1, &ring_r[..c2])));

            if !ok {
                self.aborted_jobs = self.aborted_jobs.wrapping_add(1);
                on_capture_error(job.handle);
                return;
            }

            job.next_ring_pos = job.next_ring_pos.wrapping_add(k as u32);
            job.copied_frames += k as u32;
            if job.copied_frames >= job.total_frames {
                if buffers.define(
                    job.handle,
                    job.dst_left_offset,
                    job.dst_right_offset,
                    job.total_frames as usize,
                    2,
                ) {
                    on_capture_done(job.handle);
                } else {
                    on_capture_error(job.handle);
                }
            } else {
                self.job = Some(job);
            }
        }
    }
}
