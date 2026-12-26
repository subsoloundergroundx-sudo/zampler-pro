//! Lock-free, allocation-free modular DSP plugin state & parameter processing.
//! Mirrors `MixerPluginType` (0..17) and `MAX_MIXER_SLOT_PARAMS = 24` in `dsp_modules.h`.

use core::sync::atomic::{AtomicU32, AtomicU8, Ordering};
use crate::error::DspError;

pub const MAX_MIXER_SLOT_PARAMS: usize = 24;

/// Exact mirror of `MixerPluginType` in `app/src/main/cpp/dsp_modules.h:30`.
#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum MixerPluginType {
    #[default]
    None = 0,
    Filter = 1,
    Eq3 = 2,
    Compressor = 3,
    Saturator = 4,
    Bitcrusher = 5,
    Delay = 6,
    Reverb = 7,
    Chorus = 8,
    Autopan = 9,
    Limiter = 10,
    Sidechain = 11,
    FreeClip = 12,
    ProEq4v = 13,
    Ott = 14,
    VulfComp = 15,
    GhzTape = 16,
    GhzTupe = 17,
    Puncher = 18,
    TransientStereo = 19,
    Karburator = 20,
}

impl MixerPluginType {
    pub fn from_u8(id: u8) -> Result<Self, DspError> {
        match id {
            0 => Ok(Self::None),
            1 => Ok(Self::Filter),
            2 => Ok(Self::Eq3),
            3 => Ok(Self::Compressor),
            4 => Ok(Self::Saturator),
            5 => Ok(Self::Bitcrusher),
            6 => Ok(Self::Delay),
            7 => Ok(Self::Reverb),
            8 => Ok(Self::Chorus),
            9 => Ok(Self::Autopan),
            10 => Ok(Self::Limiter),
            11 => Ok(Self::Sidechain),
            12 => Ok(Self::FreeClip),
            13 => Ok(Self::ProEq4v),
            14 => Ok(Self::Ott),
            15 => Ok(Self::VulfComp),
            16 => Ok(Self::GhzTape),
            17 => Ok(Self::GhzTupe),
            18 => Ok(Self::Puncher),
            19 => Ok(Self::TransientStereo),
            20 => Ok(Self::Karburator),
            _ => Err(DspError::InvalidPluginType),
        }
    }
}

#[repr(i32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum SaturationMode {
    Fuzz = 0,
    #[default]
    Tube = 1,
    Tape = 2,
    Sp404 = 3,
}

/// Mirror of `Zampler::PuncherParams` (zero-alloc, C ABI compatible).
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct PuncherParams {
    pub attack: f32,  // -1.0 .. +1.0
    pub sustain: f32, // -1.0 .. +1.0
    pub bias: f32,    // 0.0 .. 1.0
    pub mix: f32,     // 0.0 .. 1.0
}

impl Default for PuncherParams {
    fn default() -> Self {
        Self { attack: 0.0, sustain: 0.0, bias: 0.5, mix: 1.0 }
    }
}

impl PuncherParams {
    pub fn clamped(self) -> Self {
        Self {
            attack: self.attack.clamp(-1.0, 1.0),
            sustain: self.sustain.clamp(-1.0, 1.0),
            bias: self.bias.clamp(0.0, 1.0),
            mix: self.mix.clamp(0.0, 1.0),
        }
    }
}

/// Mirror of `Zampler::TransientStereoParams` (zero-alloc, C ABI compatible).
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct TransientStereoParams {
    pub threshold: f32,
    pub transient_width: f32, // 0.0 .. 2.0
    pub body_width: f32,      // 0.0 .. 2.0
    pub mix: f32,
}

impl Default for TransientStereoParams {
    fn default() -> Self {
        Self { threshold: 0.25, transient_width: 1.0, body_width: 1.0, mix: 1.0 }
    }
}

impl TransientStereoParams {
    pub fn clamped(self) -> Self {
        Self {
            threshold: self.threshold.clamp(0.02, 1.0),
            transient_width: self.transient_width.clamp(0.0, 2.0),
            body_width: self.body_width.clamp(0.0, 2.0),
            mix: self.mix.clamp(0.0, 1.0),
        }
    }
}

/// Mirror of `Zampler::KarburatorParams` with Auto Mono-Guard threshold.
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct KarburatorParams {
    pub mode: i32,
    pub drive: f32,
    pub color: f32, // -1.0 .. +1.0
    pub stereo_turbo: f32,
    pub mix: f32,
    pub phase_safety_threshold: f32,
}

impl Default for KarburatorParams {
    fn default() -> Self {
        Self {
            mode: SaturationMode::Tube as i32,
            drive: 0.35,
            color: 0.0,
            stereo_turbo: 0.0,
            mix: 1.0,
            phase_safety_threshold: 0.05,
        }
    }
}

impl KarburatorParams {
    pub fn clamped(self) -> Self {
        Self {
            mode: self.mode.clamp(0, 3),
            drive: self.drive.clamp(0.0, 1.0),
            color: self.color.clamp(-1.0, 1.0),
            stereo_turbo: self.stereo_turbo.clamp(0.0, 1.0),
            mix: self.mix.clamp(0.0, 1.0),
            phase_safety_threshold: self.phase_safety_threshold.clamp(0.0, 0.5),
        }
    }
}

/// Mirror of `Zampler::TransportUIState`.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct TransportUiState {
    pub left_handed: u8,
    pub _pad: [u8; 3],
}

/// Wait-free parameter block shared between UI thread (writers) and C++ RT audio thread (reader).
/// Stores normalized `f32` values as `AtomicU32` bit patterns — zero mutexes, zero locks.
pub struct RtPluginParams {
    plugin_type: AtomicU8,
    bypassed: AtomicU8,
    params_bits: [AtomicU32; MAX_MIXER_SLOT_PARAMS],
}

impl Default for RtPluginParams {
    fn default() -> Self {
        Self::new()
    }
}

impl RtPluginParams {
    pub fn new() -> Self {
        const HALF_BITS: u32 = 0.5_f32.to_bits();
        let params_bits = core::array::from_fn(|i| {
            let init = if i == MAX_MIXER_SLOT_PARAMS - 1 { 0.0_f32.to_bits() } else { HALF_BITS };
            AtomicU32::new(init)
        });
        Self {
            plugin_type: AtomicU8::new(0),
            bypassed: AtomicU8::new(0),
            params_bits,
        }
    }

    pub fn set_plugin_type(&self, plugin_id: u8) -> Result<(), DspError> {
        let _ = MixerPluginType::from_u8(plugin_id)?;
        self.plugin_type.store(plugin_id, Ordering::Release);
        Ok(())
    }

    pub fn plugin_type(&self) -> u8 {
        self.plugin_type.load(Ordering::Acquire)
    }

    pub fn set_bypassed(&self, bypassed: bool) {
        self.bypassed.store(u8::from(bypassed), Ordering::Release);
    }

    pub fn is_bypassed(&self) -> bool {
        self.bypassed.load(Ordering::Acquire) != 0
    }

    pub fn set_param(&self, idx: usize, norm_value: f32) -> Result<(), DspError> {
        if idx >= MAX_MIXER_SLOT_PARAMS {
            return Err(DspError::InvalidParamIndex);
        }
        let clamped = norm_value.clamp(0.0, 1.0);
        self.params_bits[idx].store(clamped.to_bits(), Ordering::Relaxed);
        Ok(())
    }

    pub fn get_param(&self, idx: usize) -> f32 {
        if idx >= MAX_MIXER_SLOT_PARAMS {
            return 0.0;
        }
        f32::from_bits(self.params_bits[idx].load(Ordering::Relaxed))
    }
}

/// Real-time-callable, zero-lock, zero-allocation stereo saturator/soft-clipper
/// (used for `Saturator` / `FreeClip` / `Limiter` smoke validation and offline mastering).
pub struct SoftClipProcessor {
    pub in_meter: f32,
    pub out_meter: f32,
    pub gr_meter: f32,
}

impl Default for SoftClipProcessor {
    fn default() -> Self {
        Self { in_meter: 0.0, out_meter: 0.0, gr_meter: 0.0 }
    }
}

impl SoftClipProcessor {
    /// Interleaved stereo in-place processing. Zero locks, zero allocation, FTZ-safe.
    pub fn process_interleaved(&mut self, buf: &mut [f32], drive_norm: f32, ceiling_norm: f32) {
        let drive = 1.0 + drive_norm.clamp(0.0, 1.0) * 11.0;
        let ceil = ceiling_norm.clamp(0.1, 1.0);
        let mut peak_in = 0.0f32;
        let mut peak_out = 0.0f32;
        let mut max_gr = 0.0f32;

        for s in buf.iter_mut() {
            let x = if s.abs() < 1e-18 { 0.0 } else { *s };
            let ax = x.abs();
            if ax > peak_in { peak_in = ax; }
            let driven = x * drive;
            let shaped = driven.tanh() * ceil;
            if shaped.abs() > peak_out { peak_out = shaped.abs(); }
            if ax > 1e-5 {
                let gr = (1.0 - (shaped.abs() / ax).min(1.0)).max(0.0);
                if gr > max_gr { max_gr = gr; }
            }
            *s = shaped;
        }
        self.in_meter = self.in_meter * 0.8 + peak_in * 0.2;
        self.out_meter = self.out_meter * 0.8 + peak_out * 0.2;
        self.gr_meter = self.gr_meter * 0.8 + max_gr * 0.2;
    }
}
