//! Pattern bank, timeline arrangement, and automation clip state mirrored from
//! `engine.h:1202-1274` and `ProjectModel.kt:89-206`.

use crate::types::{
    AutomationClip, ControlError, TimelinePatternClip, TimelineSlotNote, MAX_AUTOMATION_CLIPS,
    MAX_TIMELINE_PATTERN_SLOTS, MAX_TIMELINE_PAT_CLIPS, MAX_TIMELINE_SLOT_NOTES,
};

#[derive(Clone, Debug)]
pub struct PatternSlotState {
    pub index: u8,
    pub length_steps: i32,
    pub note_count: usize,
    pub notes: [TimelineSlotNote; MAX_TIMELINE_SLOT_NOTES],
}

impl Default for PatternSlotState {
    fn default() -> Self {
        Self {
            index: 0,
            length_steps: 16,
            note_count: 0,
            notes: [TimelineSlotNote::default(); MAX_TIMELINE_SLOT_NOTES],
        }
    }
}

#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct TimelineMetadata {
    pub lane_count: u8,
    pub active_pattern_index: u8,
    pub pattern_clip_count: u16,
    pub automation_clip_count: u16,
    pub _pad: u16,
    pub total_length_beats: f32,
}

impl Default for TimelineMetadata {
    fn default() -> Self {
        Self {
            lane_count: 8,
            active_pattern_index: 0,
            pattern_clip_count: 0,
            automation_clip_count: 0,
            _pad: 0,
            total_length_beats: 16.0,
        }
    }
}

/// Pre-allocated fixed-capacity song/arrangement store (no heap resizing on edits).
pub struct SongStructureState {
    pub patterns: Box<[PatternSlotState; MAX_TIMELINE_PATTERN_SLOTS]>,
    pub pattern_clips: [TimelinePatternClip; MAX_TIMELINE_PAT_CLIPS],
    pub pattern_clip_count: usize,
    pub automation_clips: [AutomationClip; MAX_AUTOMATION_CLIPS],
    pub automation_clip_count: usize,
    pub active_pattern_index: u8,
    pub version: u64,
}

impl Default for SongStructureState {
    fn default() -> Self {
        Self::new()
    }
}

impl SongStructureState {
    pub fn new() -> Self {
        let mut patterns: Vec<PatternSlotState> = Vec::with_capacity(MAX_TIMELINE_PATTERN_SLOTS);
        for i in 0..MAX_TIMELINE_PATTERN_SLOTS {
            let mut slot = PatternSlotState::default();
            slot.index = i as u8;
            patterns.push(slot);
        }
        let boxed: Box<[PatternSlotState; MAX_TIMELINE_PATTERN_SLOTS]> = patterns
            .try_into()
            .unwrap_or_else(|_| unreachable!("exact MAX_TIMELINE_PATTERN_SLOTS size"));
        Self {
            patterns: boxed,
            pattern_clips: [TimelinePatternClip::default(); MAX_TIMELINE_PAT_CLIPS],
            pattern_clip_count: 0,
            automation_clips: [AutomationClip::default(); MAX_AUTOMATION_CLIPS],
            automation_clip_count: 0,
            active_pattern_index: 0,
            version: 1,
        }
    }

    pub fn set_active_pattern(&mut self, slot_idx: usize) -> ControlError {
        if slot_idx >= MAX_TIMELINE_PATTERN_SLOTS {
            return ControlError::InvalidRange;
        }
        self.active_pattern_index = slot_idx as u8;
        self.version += 1;
        ControlError::Ok
    }

    pub fn replace_pattern_notes(
        &mut self,
        slot_idx: usize,
        length_steps: i32,
        notes: &[TimelineSlotNote],
    ) -> ControlError {
        if slot_idx >= MAX_TIMELINE_PATTERN_SLOTS {
            return ControlError::InvalidRange;
        }
        let slot = &mut self.patterns[slot_idx];
        slot.length_steps = length_steps.clamp(8, 256);
        let n = notes.len().min(MAX_TIMELINE_SLOT_NOTES);
        slot.notes[..n].copy_from_slice(&notes[..n]);
        slot.note_count = n;
        self.version += 1;
        ControlError::Ok
    }

    /// Clones a pattern slot into an independent slot ("Make Unique" workflow).
    pub fn make_pattern_unique(&mut self, src_slot: usize, dst_slot: usize) -> ControlError {
        if src_slot >= MAX_TIMELINE_PATTERN_SLOTS || dst_slot >= MAX_TIMELINE_PATTERN_SLOTS {
            return ControlError::InvalidRange;
        }
        if src_slot == dst_slot {
            return ControlError::Ok;
        }
        let copy = self.patterns[src_slot].clone();
        self.patterns[dst_slot] = PatternSlotState {
            index: dst_slot as u8,
            ..copy
        };
        self.version += 1;
        ControlError::Ok
    }

    pub fn set_pattern_clips(&mut self, clips: &[TimelinePatternClip]) -> ControlError {
        let n = clips.len().min(MAX_TIMELINE_PAT_CLIPS);
        self.pattern_clips[..n].copy_from_slice(&clips[..n]);
        for c in &mut self.pattern_clips[n..] {
            c.active = 0;
        }
        self.pattern_clip_count = n;
        self.version += 1;
        ControlError::Ok
    }

    pub fn set_automation_clips(&mut self, clips: &[AutomationClip]) -> ControlError {
        let n = clips.len().min(MAX_AUTOMATION_CLIPS);
        self.automation_clips[..n].copy_from_slice(&clips[..n]);
        for c in &mut self.automation_clips[n..] {
            c.active = 0;
        }
        self.automation_clip_count = n;
        self.version += 1;
        ControlError::Ok
    }

    pub fn metadata(&self) -> TimelineMetadata {
        let mut max_end = 16.0f32;
        for c in &self.pattern_clips[..self.pattern_clip_count] {
            if c.active != 0 {
                max_end = max_end.max(c.start_beat + c.length_beats);
            }
        }
        for a in &self.automation_clips[..self.automation_clip_count] {
            if a.active != 0 {
                max_end = max_end.max(a.start_beat + a.length_beats);
            }
        }
        TimelineMetadata {
            lane_count: 8,
            active_pattern_index: self.active_pattern_index,
            pattern_clip_count: self.pattern_clip_count as u16,
            automation_clip_count: self.automation_clip_count as u16,
            _pad: 0,
            total_length_beats: max_end,
        }
    }
}
