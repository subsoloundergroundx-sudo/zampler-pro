//! Shared constants, enums, and `#[repr(C)]` data types mirrored from
//! `app/src/main/cpp/engine.h`, `dsp_modules.h`, and `ProjectModel.kt`.

// ---- Constants matching engine.h / dsp_modules.h ----
pub const NUM_PADS: usize = 64;
pub const NUM_PAD_BANKS: usize = 4;
pub const PADS_PER_BANK: usize = 16;
pub const VOICE_POOL_SIZE: usize = 48;
pub const MAX_COMMANDS_PER_BLOCK: usize = 64;
pub const MAX_PARAMS: usize = 64;

pub const MAX_STEPS: usize = 256;
pub const MAX_TICKS: usize = 512; // 32nd-note resolution (2 ticks per 16th-note step)
pub const MAX_MELODIC_NOTES: usize = 768;

pub const NUM_MIXER_CHANNELS: usize = 10;
pub const MASTER_BUS_CHANNEL: usize = 10;
pub const TOTAL_MIXER_BUSES: usize = 11;
pub const NUM_MIXER_SLOTS: usize = 10;
pub const MAX_TIMELINE_TRACKS: usize = 8;

pub const MAX_TIMELINE_PATTERN_SLOTS: usize = 24;
pub const MAX_TIMELINE_SLOT_NOTES: usize = 256;
pub const MAX_TIMELINE_PAT_CLIPS: usize = 96;
pub const MAX_AUTOMATION_CLIPS: usize = 32;
pub const MAX_AUTOMATION_POINTS: usize = 64;
pub const MAX_LAYOUT_PANELS: usize = 16; // Up to 16 modular panels across all 5 workspaces
pub const WORKSPACE_LAYOUT_COUNT: usize = 5; // 0=Sample, 1=Sequence, 2=Mix, 3=Timeline, 4=Browser

/// Mirrors `PlayMode` in `engine.h:31`.
#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum PlayMode {
    #[default]
    OneShot = 0,
    Gate = 1,
    Loop = 2,
}

/// Mirrors `CommandType` in `engine.h:46` plus explicit transport commands.
#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum CommandType {
    NoteOn = 1,
    NoteOff = 2,
    SetParam = 3,
    StopAll = 4,
    SetPadParam = 5,
    SwapSample = 6,
    SetStep = 7,
    ClearPattern = 8,
    ClearPadPattern = 9,
    LoadPreset = 10,
    SetMixerSlot = 11,
    SwapTimelineClip = 12,
    SwapPreviewSample = 13,
    PreviewControl = 14,
    SeekTimeline = 15,
    SwapPads = 16,
    // Control-layer extensions:
    SetPlaying = 17,
    SetRecording = 18,
    SetBpm = 19,
    SetSwing = 20,
    SetSongMode = 21,
    SetLoopRange = 22,
}

/// Mirrors `AutomationTargetType` in `engine.h:1238` and `ProjectModel.kt:163`.
#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq, Default)]
pub enum AutomationTargetType {
    #[default]
    GlobalParam = 0,
    PadGain = 1,
    PadPitch = 2,
    PadPan = 3,
    MixerChVol = 4,
    MixerChPan = 5,
    MixerSlotParam = 6,
    TimelineTrackGain = 7,
    TimelineTrackPitch = 8,
    TimelineTrackPan = 9,
    SynfonexParam = 10,
}

/// Mirrors `TimelineSlotNote` in `engine.h:1206`.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct TimelineSlotNote {
    pub pad: u8,
    pub _pad0: u8,
    pub tick: u16,
    pub velocity: f32,
    pub shift: f32,
    pub duration_ticks: u16,
    pub _pad1: u16,
    pub pitch_offset: f32,
}

/// Mirrors `TimelinePatternClipDsp` in `engine.h:1221`.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct TimelinePatternClip {
    pub active: u8,
    pub pattern_idx: u8,
    pub lane_index: u8,
    pub mute: u8,
    pub start_beat: f32,
    pub length_beats: f32,
}

/// Mirrors `AutomationPointDsp` in `engine.h:1251`.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct AutomationPoint {
    pub beat_offset: f32,
    pub value_norm: f32,
}

/// Mirrors `AutomationClipDsp` in `engine.h:1256`.
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct AutomationClip {
    pub active: u8,
    pub mute: u8,
    pub target_type: u8,
    pub _pad0: u8,
    pub target_id: i16,
    pub target_sub_id: i16,
    pub target_param_id: i16,
    pub _pad1: i16,
    pub start_beat: f32,
    pub length_beats: f32,
    pub min_val: f32,
    pub max_val: f32,
    pub point_count: i32,
    /// `-1` for global Song/Timeline automation; `>= 0` for Pattern-Exclusive automation.
    pub pattern_index: i16,
    pub _pad2: i16,
    pub points: [AutomationPoint; MAX_AUTOMATION_POINTS],
}

impl Default for AutomationClip {
    fn default() -> Self {
        Self {
            active: 0,
            mute: 0,
            target_type: AutomationTargetType::GlobalParam as u8,
            _pad0: 0,
            target_id: 0,
            target_sub_id: 0,
            target_param_id: 0,
            _pad1: 0,
            start_beat: 0.0,
            length_beats: 4.0,
            min_val: 0.0,
            max_val: 1.0,
            point_count: 0,
            pattern_index: -1,
            _pad2: 0,
            points: [AutomationPoint::default(); MAX_AUTOMATION_POINTS],
        }
    }
}

/// Evaluates an automation clip at `beat` with zero heap allocations.
/// Mirrors `AudioEngine::evaluateAutomationAtBeat` in `engine.cpp`.
pub fn evaluate_automation_clip(
    clip: &AutomationClip,
    beat: f64,
    is_song_mode: bool,
    active_pattern_index: i32,
    pattern_length_beats: f64,
) -> Option<f32> {
    if clip.active == 0 || clip.mute != 0 || clip.point_count <= 0 {
        return None;
    }
    let local_beat = if clip.pattern_index >= 0 {
        if is_song_mode || (clip.pattern_index as i32) != active_pattern_index {
            return None;
        }
        let wrap_len = (clip.length_beats as f64).max(pattern_length_beats).max(0.25);
        let mut wrapped = beat % wrap_len;
        if wrapped < 0.0 {
            wrapped += wrap_len;
        }
        wrapped as f32
    } else {
        if !is_song_mode {
            return None;
        }
        let start_b = clip.start_beat as f64;
        let end_b = start_b + clip.length_beats as f64;
        if beat < start_b || beat > end_b {
            return None;
        }
        (beat - start_b) as f32
    };

    let n = (clip.point_count as usize).min(MAX_AUTOMATION_POINTS);
    let norm = if n == 1 || local_beat <= clip.points[0].beat_offset {
        clip.points[0].value_norm
    } else if local_beat >= clip.points[n - 1].beat_offset {
        clip.points[n - 1].value_norm
    } else {
        let mut out = clip.points[n - 1].value_norm;
        for i in 0..(n - 1) {
            let b0 = clip.points[i].beat_offset;
            let b1 = clip.points[i + 1].beat_offset;
            if local_beat >= b0 && local_beat <= b1 {
                let denom = (b1 - b0).max(0.0001);
                let frac = ((local_beat - b0) / denom).clamp(0.0, 1.0);
                out = clip.points[i].value_norm
                    + (clip.points[i + 1].value_norm - clip.points[i].value_norm) * frac;
                break;
            }
        }
        out
    };
    Some(clip.min_val + norm.clamp(0.0, 1.0) * (clip.max_val - clip.min_val))
}

/// Flat `#[repr(C)]` command packet pushed from UI/Kotlin/Rust into the lock-free SPSC ring
/// and drained deterministically by the C++ audio callback (zero locks, zero pointers to Rust heap).
#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct RtCommand {
    pub cmd_type: u8,
    pub pad_index: u8,
    pub param_id: u8,
    pub flag: u8,
    pub step_index: u16,
    pub pool_index: i16,
    pub value: f32,
    pub velocity: f32,
    pub aux_value: f32,
    pub sequence_id: u32,
}

/// Deterministic status codes returned across the C/JNI boundary.
#[repr(i32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum ControlError {
    Ok = 0,
    NullPointer = -1,
    InvalidRange = -2,
    QueueFull = -3,
    InvalidState = -4,
    InvalidSampleRate = -5,
}
