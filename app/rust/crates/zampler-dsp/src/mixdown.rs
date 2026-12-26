//! Chunked offline mixdown controller with atomic progress & cancellation support.

use core::sync::atomic::{AtomicBool, AtomicU32, Ordering};
use crate::error::{validate_audio_config, DspError};
use crate::plugins::SoftClipProcessor;

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct MixdownConfig {
    pub sample_rate_hz: u32,
    pub channels: u32,
    pub tail_seconds: f32,
    pub normalize: u8,
    pub apply_master_clip: u8,
    pub _pad: [u8; 2],
    pub master_drive_norm: f32,
    pub master_ceiling_norm: f32,
}

impl Default for MixdownConfig {
    fn default() -> Self {
        Self {
            sample_rate_hz: 48_000,
            channels: 2,
            tail_seconds: 1.5,
            normalize: 1,
            apply_master_clip: 1,
            _pad: [0; 2],
            master_drive_norm: 0.15,
            master_ceiling_norm: 0.98,
        }
    }
}

pub struct OfflineMixdownState {
    cancel_requested: AtomicBool,
    progress_bits: AtomicU32, // f32 0.0..1.0 stored as bits
}

impl Default for OfflineMixdownState {
    fn default() -> Self {
        Self::new()
    }
}

impl OfflineMixdownState {
    pub const fn new() -> Self {
        Self {
            cancel_requested: AtomicBool::new(false),
            progress_bits: AtomicU32::new(0),
        }
    }

    pub fn reset(&self) {
        self.cancel_requested.store(false, Ordering::Release);
        self.progress_bits.store(0.0_f32.to_bits(), Ordering::Release);
    }

    pub fn request_cancel(&self) {
        self.cancel_requested.store(true, Ordering::Release);
    }

    pub fn is_cancelled(&self) -> bool {
        self.cancel_requested.load(Ordering::Acquire)
    }

    pub fn progress(&self) -> f32 {
        f32::from_bits(self.progress_bits.load(Ordering::Relaxed))
    }

    fn set_progress(&self, v: f32) {
        self.progress_bits.store(v.clamp(0.0, 1.0).to_bits(), Ordering::Relaxed);
    }

    /// Processes an interleaved float buffer in chunks with optional master soft-clipping,
    /// peak normalization, progress updates, and cooperative cancellation.
    pub fn process_master_bus(
        &self,
        interleaved: &mut [f32],
        cfg: &MixdownConfig,
    ) -> Result<f32, DspError> {
        validate_audio_config(cfg.sample_rate_hz, cfg.channels)?;
        let ch = cfg.channels as usize;
        if interleaved.is_empty() || interleaved.len() % ch != 0 {
            return Err(DspError::BufferTooSmall);
        }

        const CHUNK_FLOATS: usize = 2048;
        let total = interleaved.len();
        let mut clipper = SoftClipProcessor::default();
        let mut peak = 0.0f32;
        let mut done = 0usize;

        while done < total {
            if self.is_cancelled() {
                return Err(DspError::Cancelled);
            }
            let end = (done + CHUNK_FLOATS).min(total);
            let slice = &mut interleaved[done..end];
            if cfg.apply_master_clip != 0 {
                clipper.process_interleaved(slice, cfg.master_drive_norm, cfg.master_ceiling_norm);
            }
            for &s in slice.iter() {
                let a = s.abs();
                if a > peak { peak = a; }
            }
            done = end;
            let pass_ratio = done as f32 / total as f32;
            self.set_progress(if cfg.normalize != 0 { pass_ratio * 0.7 } else { pass_ratio });
        }

        if cfg.normalize != 0 && peak > 1e-6 {
            let gain = cfg.master_ceiling_norm.clamp(0.1, 1.0) / peak;
            for (i, s) in interleaved.iter_mut().enumerate() {
                if (i & 4095) == 0 && self.is_cancelled() {
                    return Err(DspError::Cancelled);
                }
                *s = (*s * gain).clamp(-1.0, 1.0);
            }
            peak = cfg.master_ceiling_norm.clamp(0.1, 1.0);
        }
        self.set_progress(1.0);
        Ok(peak)
    }
}
