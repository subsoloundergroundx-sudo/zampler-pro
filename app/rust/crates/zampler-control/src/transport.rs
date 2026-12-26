//! Deterministic BPM clock, swing timing, and play/record transport state machine.
//! Strictly allocation-free and safe to step inside audio or control threads.

use crate::types::MAX_STEPS;

#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum TransportState {
    #[default]
    Stopped = 0,
    Playing = 1,
    Recording = 2,
    CountIn = 3,
}

/// Timing & audio-stream preference config (missing as a dedicated C++ struct today;
/// currently scattered scalars in `AudioEngine`).
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct TimingConfig {
    pub sample_rate_hz: u32,
    pub frames_per_burst: u32,
    pub live_oversampling: u8,
    pub metronome_enabled: u8,
    pub auto_quantize: u8,
    pub song_mode: u8,
    pub loop_enabled: u8,
    pub _pad: [u8; 3],
    pub loop_start_beat: f32,
    pub loop_end_beat: f32,
}

impl Default for TimingConfig {
    fn default() -> Self {
        Self {
            sample_rate_hz: 48_000,
            frames_per_burst: 192,
            live_oversampling: 1,
            metronome_enabled: 0,
            auto_quantize: 1,
            song_mode: 0,
            loop_enabled: 0,
            _pad: [0; 3],
            loop_start_beat: 0.0,
            loop_end_beat: 16.0,
        }
    }
}

/// Immutable per-block transport snapshot published to the C++ audio thread.
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct TransportSnapshot {
    pub version: u64,
    pub state: u8,
    pub is_playing: u8,
    pub is_recording: u8,
    pub song_mode: u8,
    pub loop_enabled: u8,
    pub metronome_enabled: u8,
    pub _pad: [u8; 2],
    pub bpm: f32,
    pub swing: f32,
    pub pattern_length_steps: i32,
    pub loop_start_beat: f32,
    pub loop_end_beat: f32,
    pub seek_beat: f64,
    pub sample_rate_hz: u32,
    pub frames_per_burst: u32,
}

impl Default for TransportSnapshot {
    fn default() -> Self {
        Self {
            version: 0,
            state: TransportState::Stopped as u8,
            is_playing: 0,
            is_recording: 0,
            song_mode: 0,
            loop_enabled: 0,
            metronome_enabled: 0,
            _pad: [0; 2],
            bpm: 120.0,
            swing: 0.0,
            pattern_length_steps: 16,
            loop_start_beat: 0.0,
            loop_end_beat: 16.0,
            seek_beat: 0.0,
            sample_rate_hz: 48_000,
            frames_per_burst: 192,
        }
    }
}

/// Pure, deterministic transport state machine & BPM/swing clock math.
pub struct TransportController {
    state: TransportState,
    bpm: f32,
    swing: f32,
    pattern_length_steps: i32,
    timing: TimingConfig,
    beat_pos: f64,
    current_tick: i32,
    step_frame_counter: f64,
    count_in_remaining_ticks: i32,
    version: u64,
}

impl Default for TransportController {
    fn default() -> Self {
        Self::new(TimingConfig::default())
    }
}

impl TransportController {
    pub fn new(timing: TimingConfig) -> Self {
        Self {
            state: TransportState::Stopped,
            bpm: 120.0,
            swing: 0.0,
            pattern_length_steps: 16,
            timing,
            beat_pos: 0.0,
            current_tick: 0,
            step_frame_counter: 0.0,
            count_in_remaining_ticks: 0,
            version: 1,
        }
    }

    pub fn set_bpm(&mut self, bpm: f32) {
        let clamped = bpm.clamp(40.0, 300.0);
        if (clamped - self.bpm).abs() > 1e-4 {
            self.bpm = clamped;
            self.version += 1;
        }
    }

    pub fn set_swing(&mut self, swing: f32) {
        let clamped = swing.clamp(0.0, 0.75);
        if (clamped - self.swing).abs() > 1e-4 {
            self.swing = clamped;
            self.version += 1;
        }
    }

    pub fn set_pattern_length(&mut self, steps: i32) {
        let clamped = steps.clamp(4, MAX_STEPS as i32);
        if clamped != self.pattern_length_steps {
            self.pattern_length_steps = clamped;
            self.current_tick %= (clamped * 2).max(1);
            self.version += 1;
        }
    }

    pub fn set_song_mode(&mut self, enabled: bool) {
        self.timing.song_mode = u8::from(enabled);
        self.version += 1;
    }

    pub fn set_metronome(&mut self, enabled: bool) {
        self.timing.metronome_enabled = u8::from(enabled);
        self.version += 1;
    }

    pub fn set_loop_range(&mut self, enabled: bool, start_beat: f32, end_beat: f32) {
        let s = start_beat.max(0.0);
        let e = end_beat.max(s + 1.0);
        self.timing.loop_enabled = u8::from(enabled);
        self.timing.loop_start_beat = s;
        self.timing.loop_end_beat = e;
        self.version += 1;
    }

    pub fn set_timing_config(&mut self, cfg: TimingConfig) {
        self.timing = TimingConfig {
            sample_rate_hz: cfg.sample_rate_hz.clamp(8_000, 192_000),
            frames_per_burst: cfg.frames_per_burst.clamp(32, 4_096),
            live_oversampling: cfg.live_oversampling.clamp(1, 2),
            ..cfg
        };
        self.version += 1;
    }

    pub fn play(&mut self) {
        if self.state == TransportState::Stopped {
            self.state = TransportState::Playing;
            self.version += 1;
        }
    }

    pub fn stop(&mut self) {
        self.state = TransportState::Stopped;
        self.current_tick = 0;
        self.step_frame_counter = 0.0;
        self.beat_pos = if self.timing.loop_enabled != 0 {
            self.timing.loop_start_beat as f64
        } else {
            0.0
        };
        self.count_in_remaining_ticks = 0;
        self.version += 1;
    }

    pub fn toggle_record(&mut self, with_count_in_bars: i32) {
        match self.state {
            TransportState::Recording | TransportState::CountIn => {
                self.state = TransportState::Playing;
                self.count_in_remaining_ticks = 0;
            }
            TransportState::Stopped if with_count_in_bars > 0 => {
                self.count_in_remaining_ticks = with_count_in_bars.clamp(1, 4) * 32;
                self.state = TransportState::CountIn;
            }
            _ => {
                self.state = TransportState::Recording;
            }
        }
        self.version += 1;
    }

    pub fn seek_beat(&mut self, beat: f64) {
        self.beat_pos = beat.max(0.0);
        let total_ticks = (self.pattern_length_steps * 2).max(1) as f64;
        self.current_tick = ((self.beat_pos * 8.0) % total_ticks) as i32;
        self.step_frame_counter = 0.0;
        self.version += 1;
    }

    /// Quantizes a live pad hit relative to the current tick length with swing compensation.
    pub fn quantize_hit_tick(&self, sample_rate_hz: f64) -> i32 {
        let total_ticks = (self.pattern_length_steps * 2).max(1);
        let base_step16_frames = (sample_rate_hz * 60.0) / (self.bpm as f64 * 4.0);
        let step16 = self.current_tick / 2;
        let tick_len = if step16 % 2 == 0 {
            base_step16_frames * (1.0 + self.swing as f64) * 0.5
        } else {
            base_step16_frames * (1.0 - self.swing as f64) * 0.5
        };
        let target = if tick_len > 0.0 && (self.step_frame_counter / tick_len) >= 0.5 {
            (self.current_tick + 1) % total_ticks
        } else {
            self.current_tick
        };
        // Snap cleanly to 16th-note boundary matching engine.cpp:3929
        let snapped = ((target + 1) / 2) * 2;
        if snapped >= total_ticks { 0 } else { snapped }
    }

    /// Advances the deterministic transport clock by `frames` samples.
    /// Returns the number of 32nd-note tick boundaries crossed.
    pub fn advance_frames(&mut self, frames: u32) -> u32 {
        if self.state == TransportState::Stopped || frames == 0 {
            return 0;
        }
        let sr = self.timing.sample_rate_hz.max(8_000) as f64;
        let beats_per_frame = (self.bpm as f64) / (60.0 * sr);
        self.beat_pos += frames as f64 * beats_per_frame;

        if self.timing.song_mode != 0 && self.timing.loop_enabled != 0 {
            let start = self.timing.loop_start_beat as f64;
            let end = self.timing.loop_end_beat.max(self.timing.loop_start_beat + 1.0) as f64;
            if self.beat_pos >= end {
                let span = end - start;
                self.beat_pos = start + ((self.beat_pos - start) % span);
            }
        }

        let base_step16_frames = (sr * 60.0) / (self.bpm as f64 * 4.0);
        let total_ticks = (self.pattern_length_steps * 2).max(1);
        let mut ticks_crossed = 0u32;
        self.step_frame_counter += frames as f64;

        loop {
            let step16 = self.current_tick / 2;
            let tick_len = if step16 % 2 == 0 {
                (base_step16_frames * (1.0 + self.swing as f64) * 0.5).max(1.0)
            } else {
                (base_step16_frames * (1.0 - self.swing as f64) * 0.5).max(1.0)
            };
            if self.step_frame_counter < tick_len {
                break;
            }
            self.step_frame_counter -= tick_len;
            self.current_tick = (self.current_tick + 1) % total_ticks;
            ticks_crossed += 1;

            if self.state == TransportState::CountIn && self.count_in_remaining_ticks > 0 {
                self.count_in_remaining_ticks -= 1;
                if self.count_in_remaining_ticks == 0 {
                    self.state = TransportState::Recording;
                    self.beat_pos = 0.0;
                    self.current_tick = 0;
                    self.version += 1;
                }
            }
        }
        ticks_crossed
    }

    pub fn snapshot(&self) -> TransportSnapshot {
        let is_playing = matches!(
            self.state,
            TransportState::Playing | TransportState::Recording | TransportState::CountIn
        );
        let is_recording = matches!(self.state, TransportState::Recording);
        TransportSnapshot {
            version: self.version,
            state: self.state as u8,
            is_playing: u8::from(is_playing),
            is_recording: u8::from(is_recording),
            song_mode: self.timing.song_mode,
            loop_enabled: self.timing.loop_enabled,
            metronome_enabled: self.timing.metronome_enabled,
            _pad: [0; 2],
            bpm: self.bpm,
            swing: self.swing,
            pattern_length_steps: self.pattern_length_steps,
            loop_start_beat: self.timing.loop_start_beat,
            loop_end_beat: self.timing.loop_end_beat,
            seek_beat: self.beat_pos,
            sample_rate_hz: self.timing.sample_rate_hz,
            frames_per_burst: self.timing.frames_per_burst,
        }
    }

    pub fn bpm(&self) -> f32 { self.bpm }
    pub fn swing(&self) -> f32 { self.swing }
    pub fn state(&self) -> TransportState { self.state }
    pub fn beat_pos(&self) -> f64 { self.beat_pos }
    pub fn current_tick(&self) -> i32 { self.current_tick }
}
