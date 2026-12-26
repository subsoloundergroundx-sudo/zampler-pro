//! Time-stretch parameter & planning layer mirroring `SmartStretchMode` in `PadInlineEditor.kt`
//! and dual-grain Hann OLA settings in `engine.h:232-238`.

#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum SmartStretchMode {
    #[default]
    Resample = 0,
    Stretch = 1,
    AutoBeat = 2,
    Granular = 3,
}

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct StretchPlan {
    pub mode: u8,
    pub preserve_pitch: u8,
    pub _pad: [u8; 2],
    pub target_beats: f32,
    pub playback_rate: f64,
    pub grain_size_frames: f64,
    pub pitch_ratio: f64,
}

impl Default for StretchPlan {
    fn default() -> Self {
        Self {
            mode: SmartStretchMode::Resample as u8,
            preserve_pitch: 0,
            _pad: [0; 2],
            target_beats: 4.0,
            playback_rate: 1.0,
            grain_size_frames: 2048.0,
            pitch_ratio: 1.0,
        }
    }
}

/// Snaps sample duration to nearest musical bar power-of-two beat count (`PadInlineEditor.kt:106`).
pub fn suggest_stretch_beats(duration_sec: f32, project_bpm: f32) -> f32 {
    if duration_sec <= 0.01 || project_bpm <= 10.0 {
        return 4.0;
    }
    let raw_beats = duration_sec * (project_bpm / 60.0);
    const CANDIDATES: [f32; 7] = [1.0, 2.0, 4.0, 8.0, 16.0, 32.0, 64.0];
    let mut best = 4.0f32;
    let mut best_diff = f32::MAX;
    for c in CANDIDATES {
        let d = (c - raw_beats).abs();
        if d < best_diff {
            best_diff = d;
            best = c;
        }
    }
    best
}

/// Computes deterministic playback increment + Hann grain parameters with zero heap allocation.
pub fn plan_stretch(
    mode: SmartStretchMode,
    sample_frames: i32,
    sample_rate_hz: f64,
    engine_sample_rate_hz: f64,
    project_bpm: f32,
    stretch_beats: f32,
    pitch_semitones: f32,
) -> StretchPlan {
    let eng_sr = engine_sample_rate_hz.max(8_000.0);
    let src_sr = sample_rate_hz.max(8_000.0);
    let sr_ratio = src_sr / eng_sr;
    let pitch_ratio = 2.0_f64.powf(pitch_semitones as f64 / 12.0);
    let safe_bpm = project_bpm.clamp(40.0, 300.0) as f64;
    let dur_sec = (sample_frames.max(1) as f64) / src_sr;
    let beats = match mode {
        SmartStretchMode::AutoBeat => suggest_stretch_beats(dur_sec as f32, safe_bpm as f32) as f64,
        _ => stretch_beats.max(0.25) as f64,
    };
    let target_frames_at_eng_sr = (beats * 60.0 / safe_bpm) * eng_sr;
    let stretch_rate = (sample_frames.max(1) as f64) / target_frames_at_eng_sr.max(1.0);

    match mode {
        SmartStretchMode::Resample => StretchPlan {
            mode: mode as u8,
            preserve_pitch: 0,
            _pad: [0; 2],
            target_beats: beats as f32,
            playback_rate: (stretch_rate * pitch_ratio).clamp(0.125, 8.0),
            grain_size_frames: 0.0,
            pitch_ratio,
        },
        SmartStretchMode::Stretch | SmartStretchMode::AutoBeat => StretchPlan {
            mode: mode as u8,
            preserve_pitch: 1,
            _pad: [0; 2],
            target_beats: beats as f32,
            playback_rate: stretch_rate.clamp(0.25, 4.0),
            grain_size_frames: (eng_sr * 0.042).clamp(512.0, 4096.0),
            pitch_ratio: pitch_ratio * sr_ratio,
        },
        SmartStretchMode::Granular => StretchPlan {
            mode: mode as u8,
            preserve_pitch: 1,
            _pad: [0; 2],
            target_beats: beats as f32,
            playback_rate: stretch_rate.clamp(0.125, 4.0),
            grain_size_frames: (eng_sr * 0.025).clamp(256.0, 2048.0),
            pitch_ratio: pitch_ratio * sr_ratio,
        },
    }
}
