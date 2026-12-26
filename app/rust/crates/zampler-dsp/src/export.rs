//! Export pipeline for WAV 16-bit, WAV 24-bit, and WAV 32-bit float with TPDF dither,
//! explicit validation, cancellation, and progress reporting.
//! MP3 encoding (`mp3_encoder.h`) remains in C++ or can be plugged into a future Rust encoder.

use crate::error::{validate_audio_config, DspError};
use crate::mixdown::OfflineMixdownState;
use std::fs::File;
use std::io::{BufWriter, Write};

/// Mirrors `NativeEngine.RENDER_FMT_*` constants (`NativeEngine.kt:130-135`).
#[repr(i32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum ExportFormat {
    Wav16 = 0,
    Wav24 = 1,
    Mp3320 = 2,
    Mp3192 = 3,
    Wav32Float = 4,
    Mp3128 = 5,
}

impl ExportFormat {
    pub fn from_i32(v: i32) -> Result<Self, DspError> {
        match v {
            0 => Ok(Self::Wav16),
            1 => Ok(Self::Wav24),
            2 => Ok(Self::Mp3320),
            3 => Ok(Self::Mp3192),
            4 => Ok(Self::Wav32Float),
            5 => Ok(Self::Mp3128),
            _ => Err(DspError::InvalidFormat),
        }
    }
}

/// Fast deterministic xorshift32 PRNG for TPDF dither (zero allocation, zero OS entropy call).
struct TpdfRng(u32);
impl TpdfRng {
    fn next_unit_minus1_to_1(&mut self) -> f32 {
        let mut x = self.0;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        self.0 = x;
        let r1 = (x & 0x00FF_FFFF) as f32 / 16_777_216.0;
        x ^= x << 13;
        x ^= x >> 17;
        x ^= x << 5;
        self.0 = x;
        let r2 = (x & 0x00FF_FFFF) as f32 / 16_777_216.0;
        r1 - r2 // Triangular PDF in [-1, 1]
    }
}

pub fn write_wav_file(
    path: &str,
    interleaved: &[f32],
    sample_rate_hz: u32,
    channels: u32,
    format: ExportFormat,
    dither_enabled: bool,
    state: Option<&OfflineMixdownState>,
) -> Result<(), DspError> {
    validate_audio_config(sample_rate_hz, channels)?;
    let ch = channels as usize;
    if interleaved.is_empty() || interleaved.len() % ch != 0 {
        return Err(DspError::BufferTooSmall);
    }
    let (audio_fmt, bits_per_sample): (u16, u16) = match format {
        ExportFormat::Wav16 => (1, 16),
        ExportFormat::Wav24 => (1, 24),
        ExportFormat::Wav32Float => (3, 32),
        // MP3 encoding stays in C++ `mp3_encoder.h` until migrated.
        ExportFormat::Mp3320 | ExportFormat::Mp3192 | ExportFormat::Mp3128 => {
            return Err(DspError::InvalidFormat);
        }
    };

    let file = File::create(path).map_err(|_| DspError::IoError)?;
    let mut w = BufWriter::with_capacity(64 * 1024, file);
    let bytes_per_sample = (bits_per_sample / 8) as u32;
    let total_frames = (interleaved.len() / ch) as u32;
    let data_bytes = total_frames
        .checked_mul(channels)
        .and_then(|v| v.checked_mul(bytes_per_sample))
        .ok_or(DspError::BufferTooSmall)?;
    let riff_size = 36u32.checked_add(data_bytes).ok_or(DspError::BufferTooSmall)?;
    let block_align = (channels as u16) * (bits_per_sample / 8);
    let byte_rate = sample_rate_hz * block_align as u32;

    let write_all = |wr: &mut BufWriter<File>, b: &[u8]| wr.write_all(b).map_err(|_| DspError::IoError);

    write_all(&mut w, b"RIFF")?;
    write_all(&mut w, &riff_size.to_le_bytes())?;
    write_all(&mut w, b"WAVE")?;
    write_all(&mut w, b"fmt ")?;
    write_all(&mut w, &16u32.to_le_bytes())?;
    write_all(&mut w, &audio_fmt.to_le_bytes())?;
    write_all(&mut w, &(channels as u16).to_le_bytes())?;
    write_all(&mut w, &sample_rate_hz.to_le_bytes())?;
    write_all(&mut w, &byte_rate.to_le_bytes())?;
    write_all(&mut w, &block_align.to_le_bytes())?;
    write_all(&mut w, &bits_per_sample.to_le_bytes())?;
    write_all(&mut w, b"data")?;
    write_all(&mut w, &data_bytes.to_le_bytes())?;

    let mut rng = TpdfRng(0xA3C5_9E21);
    for (idx, &s) in interleaved.iter().enumerate() {
        if (idx & 8191) == 0 {
            if let Some(st) = state {
                if st.is_cancelled() {
                    return Err(DspError::Cancelled);
                }
            }
        }
        let clamped = s.clamp(-1.0, 1.0);
        match format {
            ExportFormat::Wav16 => {
                let d = if dither_enabled { rng.next_unit_minus1_to_1() / 32_767.0 } else { 0.0 };
                let q = ((clamped + d).clamp(-1.0, 1.0) * 32_767.0).round() as i16;
                write_all(&mut w, &q.to_le_bytes())?;
            }
            ExportFormat::Wav24 => {
                let d = if dither_enabled { rng.next_unit_minus1_to_1() / 8_388_607.0 } else { 0.0 };
                let q = ((clamped + d).clamp(-1.0, 1.0) * 8_388_607.0).round() as i32;
                let bytes = q.to_le_bytes();
                write_all(&mut w, &bytes[0..3])?;
            }
            ExportFormat::Wav32Float => {
                write_all(&mut w, &clamped.to_le_bytes())?;
            }
            _ => unreachable!(),
        }
    }
    w.flush().map_err(|_| DspError::IoError)
}
