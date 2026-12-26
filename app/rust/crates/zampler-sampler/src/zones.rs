//! Sampler zone & slice mapping (pre-allocated fixed tables, zero RT heap allocation).
//! Note: C++ `engine.h` currently stores only flat `startFrame`/`endFrame` on `PadConfig`;
//! multi-slice and velocity-layer mapping is introduced cleanly here.

pub const MAX_ZONES_PER_PAD: usize = 32;
pub const MAX_SLICES_PER_SAMPLE: usize = 64;

#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct SamplerZone {
    pub active: u8,
    pub pad_index: u8,
    pub root_note: u8,
    pub low_note: u8,
    pub high_note: u8,
    pub low_vel: u8,
    pub high_vel: u8,
    pub choke_group: i8,
    pub start_frame: i32,
    pub end_frame: i32,
    pub gain: f32,
    pub pan: f32,
    pub pitch_semitones: f32,
}

#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct SliceMarker {
    pub frame: i32,
    pub strength: f32,
    pub assigned_pad: i16,
    pub _pad: u16,
}

/// Reusable fixed-capacity zone map for a single pad (stack/pool safe).
#[derive(Clone, Debug)]
pub struct PadZoneMap {
    pub zones: [SamplerZone; MAX_ZONES_PER_PAD],
    pub count: usize,
}

impl Default for PadZoneMap {
    fn default() -> Self {
        Self::new()
    }
}

impl PadZoneMap {
    pub fn new() -> Self {
        Self {
            zones: [SamplerZone::default(); MAX_ZONES_PER_PAD],
            count: 0,
        }
    }

    pub fn clear(&mut self) {
        for z in &mut self.zones[..self.count] {
            z.active = 0;
        }
        self.count = 0;
    }

    pub fn push_zone(&mut self, mut zone: SamplerZone) -> bool {
        if self.count >= MAX_ZONES_PER_PAD || zone.end_frame <= zone.start_frame {
            return false;
        }
        zone.active = 1;
        self.zones[self.count] = zone;
        self.count += 1;
        true
    }

    /// Allocation-free lookup for the C++ RT audio thread or voice trigger planner.
    pub fn find_zone(&self, midi_note: u8, velocity_u8: u8) -> Option<&SamplerZone> {
        self.zones[..self.count].iter().find(|z| {
            z.active != 0
                && midi_note >= z.low_note
                && midi_note <= z.high_note
                && velocity_u8 >= z.low_vel
                && velocity_u8 <= z.high_vel
        })
    }
}

/// Builds evenly-spaced slices into a caller-provided reusable slice buffer (zero heap alloc).
pub fn slice_equal_divisions(
    total_frames: i32,
    divisions: usize,
    out_slices: &mut [SliceMarker],
) -> usize {
    if total_frames <= 0 || divisions == 0 || out_slices.is_empty() {
        return 0;
    }
    let count = divisions.min(out_slices.len()).min(MAX_SLICES_PER_SAMPLE);
    let step = total_frames as f64 / count as f64;
    for (i, slot) in out_slices.iter_mut().take(count).enumerate() {
        *slot = SliceMarker {
            frame: (i as f64 * step).round() as i32,
            strength: 1.0,
            assigned_pad: i as i16,
            _pad: 0,
        };
    }
    count
}

/// Lightweight transient slice detector writing directly into caller-provided `out_slices`.
pub fn detect_transient_slices(
    mono: &[f32],
    sample_rate: u32,
    threshold: f32,
    min_gap_ms: f32,
    out_slices: &mut [SliceMarker],
) -> usize {
    if mono.len() < 64 || sample_rate == 0 || out_slices.is_empty() {
        return 0;
    }
    let thr = threshold.clamp(0.02, 0.95);
    let min_gap = ((sample_rate as f32 * min_gap_ms.clamp(15.0, 500.0)) / 1000.0) as usize;
    let max_out = out_slices.len().min(MAX_SLICES_PER_SAMPLE);

    // Always anchor slice 0 at start
    out_slices[0] = SliceMarker {
        frame: 0,
        strength: 1.0,
        assigned_pad: 0,
        _pad: 0,
    };
    let mut written = 1usize;
    let mut last_frame = 0usize;
    let mut fast_env = 0.0f32;
    let mut slow_env = 0.0f32;
    let mut peak = 1e-4f32;

    for &s in mono {
        let a = s.abs();
        if a > peak {
            peak = a;
        }
    }
    let inv_peak = 1.0 / peak;

    for (idx, &s) in mono.iter().enumerate() {
        let x = s.abs() * inv_peak;
        fast_env = if x > fast_env {
            fast_env + 0.35 * (x - fast_env)
        } else {
            fast_env * 0.985
        };
        slow_env = slow_env + 0.008 * (x - slow_env);

        let delta = fast_env - slow_env;
        if delta > thr && idx.saturating_sub(last_frame) >= min_gap && written < max_out {
            out_slices[written] = SliceMarker {
                frame: idx as i32,
                strength: delta.min(1.0),
                assigned_pad: written as i16,
                _pad: 0,
            };
            written += 1;
            last_frame = idx;
        }
    }
    written
}
