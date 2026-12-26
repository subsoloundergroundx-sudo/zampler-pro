//! Fixed-arena PCM buffer table with generation-checked handles, refcounting,
//! Hermite guard frames (1 before, 3 after), and deferred retirement (B1/B3).

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{Handle, BUF_GUARD_AFTER, BUF_GUARD_BEFORE, MAX_BUFFERS};

#[derive(Copy, Clone, Debug, Default)]
pub struct BufferEntry {
    pub live: bool,
    pub retiring: bool,
    pub gen: u16,
    pub refs: u32,
    /// Offset in `f32` samples inside the arena (points to frame 0, after `BUF_GUARD_BEFORE`).
    pub left_offset: usize,
    pub right_offset: usize,
    /// Usable audio frames (excluding guard frames).
    pub frames: usize,
    pub channels: u16,
}

/// Owns the fixed-size stereo `f32` sample arena allocated once in `Engine::new()`.
/// Memory never grows after init.
pub struct BufferTable {
    entries: Vec<BufferEntry>,
    pub arena: Vec<f32>,
}

impl BufferTable {
    /// `arena_bytes` is converted to `f32` count (rounded down to multiple of 4).
    pub fn new(arena_bytes: usize) -> Self {
        let f32_count = (arena_bytes / core::mem::size_of::<f32>()) & !3;
        Self {
            entries: vec![BufferEntry::default(); MAX_BUFFERS],
            arena: vec![0.0f32; f32_count],
        }
    }

    #[inline]
    pub fn arena_len_f32(&self) -> usize {
        self.arena.len()
    }

    /// Writes staging PCM into the arena at `dst_f32_offset`, bounds-checked.
    pub fn copy_into_arena(&mut self, dst_f32_offset: usize, src: &[f32]) -> bool {
        let end = match dst_f32_offset.checked_add(src.len()) {
            Some(e) => e,
            None => return false,
        };
        if end > self.arena.len() {
            return false;
        }
        self.arena[dst_f32_offset..end].copy_from_slice(src);
        true
    }

    /// Defines a buffer region inside the arena and zeroes its 1-before / 3-after Hermite guards.
    ///
    /// Layout per channel: `[guard_before: 1][frames][guard_after: 3]`.
    pub fn define(
        &mut self,
        handle: Handle,
        left_data_offset: usize,
        right_data_offset: usize,
        frames: usize,
        channels: u16,
    ) -> bool {
        let slot = handle.slot as usize;
        if slot >= MAX_BUFFERS || frames == 0 {
            return false;
        }
        let guard_total_ok = |off: usize| -> bool {
            off >= BUF_GUARD_BEFORE
                && off
                    .checked_add(frames)
                    .and_then(|e| e.checked_add(BUF_GUARD_AFTER))
                    .map_or(false, |end| end <= self.arena.len())
        };
        if !guard_total_ok(left_data_offset) || !guard_total_ok(right_data_offset) {
            return false;
        }

        // Zero Hermite guard frames for branchless interpolation at boundaries.
        self.arena[left_data_offset - BUF_GUARD_BEFORE] = 0.0;
        for g in 0..BUF_GUARD_AFTER {
            self.arena[left_data_offset + frames + g] = 0.0;
        }
        self.arena[right_data_offset - BUF_GUARD_BEFORE] = 0.0;
        for g in 0..BUF_GUARD_AFTER {
            self.arena[right_data_offset + frames + g] = 0.0;
        }

        let entry = &mut self.entries[slot];
        entry.live = true;
        entry.retiring = false;
        entry.gen = handle.gen;
        entry.refs = 0;
        entry.left_offset = left_data_offset;
        entry.right_offset = right_data_offset;
        entry.frames = frames;
        entry.channels = channels.max(1).min(2);
        true
    }

    #[inline]
    pub fn is_live(&self, handle: Handle) -> bool {
        let slot = handle.slot as usize;
        if slot >= MAX_BUFFERS {
            return false;
        }
        let e = &self.entries[slot];
        e.live && !e.retiring && e.gen == handle.gen && e.frames > 0
    }

    #[inline]
    pub fn get(&self, handle: Handle) -> Option<&BufferEntry> {
        let slot = handle.slot as usize;
        let e = self.entries.get(slot)?;
        if e.live && e.gen == handle.gen && e.frames > 0 {
            Some(e)
        } else {
            None
        }
    }

    #[inline]
    pub fn add_ref(&mut self, handle: Handle) -> bool {
        let slot = handle.slot as usize;
        let Some(e) = self.entries.get_mut(slot) else {
            return false;
        };
        if !e.live || e.gen != handle.gen {
            return false;
        }
        e.refs = e.refs.saturating_add(1);
        true
    }

    /// Decrements refcount. Returns `Some(handle)` if retiring buffer just hit `refs == 0`.
    #[inline]
    pub fn drop_ref(&mut self, handle: Handle) -> Option<Handle> {
        let slot = handle.slot as usize;
        let e = self.entries.get_mut(slot)?;
        if !e.live || e.gen != handle.gen {
            return None;
        }
        e.refs = e.refs.saturating_sub(1);
        if e.retiring && e.refs == 0 {
            e.live = false;
            e.retiring = false;
            e.frames = 0;
            return Some(handle);
        }
        None
    }

    /// Requests retirement. Returns `Some(handle)` immediately if `refs == 0`.
    pub fn request_retire(&mut self, handle: Handle) -> Option<Handle> {
        let slot = handle.slot as usize;
        let e = self.entries.get_mut(slot)?;
        if !e.live || e.gen != handle.gen {
            return None;
        }
        e.retiring = true;
        if e.refs == 0 {
            e.live = false;
            e.retiring = false;
            e.frames = 0;
            return Some(handle);
        }
        None
    }

    /// Reads stereo sample at integer frame index with safe guard handling.
    #[inline]
    pub fn sample_lr(&self, entry: &BufferEntry, frame_idx: isize) -> (f32, f32) {
        let l_idx = entry.left_offset as isize + frame_idx;
        let r_idx = entry.right_offset as isize + frame_idx;
        let l = self
            .arena
            .get(l_idx.max(0) as usize)
            .copied()
            .unwrap_or(0.0);
        let r = if entry.channels == 1 {
            l
        } else {
            self.arena
                .get(r_idx.max(0) as usize)
                .copied()
                .unwrap_or(0.0)
        };
        (l, r)
    }

    /// Helper for native tests & Worker stubs: writes stereo samples with guard frames and defines handle.
    #[cfg(test)]
    pub fn load_stereo_for_test(
        &mut self,
        handle: Handle,
        left_data_offset: usize,
        right_data_offset: usize,
        left: &[f32],
        right: &[f32],
    ) -> bool {
        let frames = left.len().min(right.len());
        if !self.copy_into_arena(left_data_offset, &left[..frames]) {
            return false;
        }
        if !self.copy_into_arena(right_data_offset, &right[..frames]) {
            return false;
        }
        self.define(handle, left_data_offset, right_data_offset, frames, 2)
    }
}
