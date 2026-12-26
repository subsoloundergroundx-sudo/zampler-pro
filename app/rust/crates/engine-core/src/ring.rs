//! Pre-allocated SPSC queues and the bounded RT `PendingHeap` (B1/B3).

use alloc::vec;
use alloc::vec::Vec;
use engine_abi::{op, Cmd, MAX_PENDING, RESERVED_CTRL_SLOTS};

/// Fixed-capacity single-threaded/SPSC ring buffer (all storage allocated in `new()`).
pub struct SpscQueue<T: Copy + Default> {
    buf: Vec<T>,
    mask: usize,
    head: usize,
    tail: usize,
}

impl<T: Copy + Default> SpscQueue<T> {
    pub fn with_capacity_pow2(cap: usize) -> Self {
        let cap_pow2 = cap.max(2).next_power_of_two();
        Self {
            buf: vec![T::default(); cap_pow2],
            mask: cap_pow2 - 1,
            head: 0,
            tail: 0,
        }
    }

    #[inline]
    pub fn len(&self) -> usize {
        self.tail.wrapping_sub(self.head)
    }

    #[inline]
    pub fn is_empty(&self) -> bool {
        self.head == self.tail
    }

    #[inline]
    pub fn is_full(&self) -> bool {
        self.len() == self.buf.len()
    }

    #[inline]
    pub fn push(&mut self, item: T) -> bool {
        if self.is_full() {
            return false;
        }
        let idx = self.tail & self.mask;
        if let Some(slot) = self.buf.get_mut(idx) {
            *slot = item;
        }
        self.tail = self.tail.wrapping_add(1);
        true
    }

    #[inline]
    pub fn pop(&mut self) -> Option<T> {
        if self.is_empty() {
            return None;
        }
        let idx = self.head & self.mask;
        let item = self.buf.get(idx).copied()?;
        self.head = self.head.wrapping_add(1);
        Some(item)
    }

    #[inline]
    pub fn clear(&mut self) {
        self.head = 0;
        self.tail = 0;
    }
}

/// Ordered key for sample-accurate event scheduling.
#[derive(Copy, Clone, Debug, Default, Eq, PartialEq)]
pub struct EventKey {
    pub frame: u64,
    pub seq: u64,
}

impl EventKey {
    #[inline]
    fn lt(self, other: Self) -> bool {
        self.frame < other.frame || (self.frame == other.frame && self.seq < other.seq)
    }
}

#[derive(Copy, Clone, Debug, Default)]
pub struct PendingEvent {
    pub key: EventKey,
    pub cmd: Cmd,
    pub is_sequenced: bool,
}

/// Bounded binary min-heap allocated once in `Engine::new()`.
///
/// Reserves `RESERVED_CTRL_SLOTS` strictly for critical release/panic commands
/// so bursts of `NOTE_ON` events can never drop `NOTE_OFF`, `ALL_GATES_OFF`, or `PANIC`.
pub struct PendingHeap {
    items: Vec<PendingEvent>,
    len: usize,
    cap: usize,
    reserved_ctrl: usize,
    pub dropped_cmds: u32,
}

impl PendingHeap {
    pub fn new() -> Self {
        Self::with_capacity(MAX_PENDING, RESERVED_CTRL_SLOTS)
    }

    pub fn with_capacity(cap: usize, reserved_ctrl: usize) -> Self {
        let safe_cap = cap.max(16);
        let safe_res = reserved_ctrl.min(safe_cap / 2);
        Self {
            items: vec![PendingEvent::default(); safe_cap],
            len: 0,
            cap: safe_cap,
            reserved_ctrl: safe_res,
            dropped_cmds: 0,
        }
    }

    #[inline]
    pub fn len(&self) -> usize {
        self.len
    }

    #[inline]
    pub fn is_empty(&self) -> bool {
        self.len == 0
    }

    #[inline]
    pub fn next_frame(&self) -> Option<u64> {
        if self.len == 0 {
            None
        } else {
            self.items.first().map(|e| e.key.frame)
        }
    }

    #[inline]
    pub fn is_critical_op(cmd_op: u16) -> bool {
        matches!(cmd_op, op::NOTE_OFF | op::ALL_GATES_OFF | op::PANIC)
    }

    /// Inserts into the min-heap; rejects non-critical commands before exhausting reserved slots.
    pub fn push_or_reject(&mut self, key: EventKey, cmd: Cmd, is_sequenced: bool) -> bool {
        let critical = Self::is_critical_op(cmd.op);
        let limit = if critical {
            self.cap
        } else {
            self.cap.saturating_sub(self.reserved_ctrl)
        };
        if self.len >= limit {
            self.dropped_cmds = self.dropped_cmds.wrapping_add(1);
            return false;
        }
        let idx = self.len;
        if let Some(slot) = self.items.get_mut(idx) {
            *slot = PendingEvent {
                key,
                cmd,
                is_sequenced,
            };
        } else {
            self.dropped_cmds = self.dropped_cmds.wrapping_add(1);
            return false;
        }
        self.len += 1;
        self.sift_up(idx);
        true
    }

    /// Pops the earliest event with `key.frame <= due_frame`.
    pub fn pop_due(&mut self, due_frame: u64) -> Option<PendingEvent> {
        if self.len == 0 {
            return None;
        }
        let top_frame = self.items.first()?.key.frame;
        if top_frame > due_frame {
            return None;
        }
        let out = self.items[0];
        self.len -= 1;
        if self.len > 0 {
            self.items[0] = self.items[self.len];
            self.sift_down(0);
        }
        Some(out)
    }

    /// Removes queued sequencer events on `STOP`, preserving live finger-held commands.
    pub fn drop_sequenced(&mut self) {
        let mut write = 0usize;
        for read in 0..self.len {
            let ev = self.items[read];
            if !ev.is_sequenced {
                self.items[write] = ev;
                write += 1;
            }
        }
        self.len = write;
        // Re-heapify bottom-up in O(n) with zero allocations.
        let mut i = self.len / 2;
        while i > 0 {
            i -= 1;
            self.sift_down(i);
        }
    }

    #[inline]
    pub fn clear(&mut self) {
        self.len = 0;
    }

    fn sift_up(&mut self, mut idx: usize) {
        while idx > 0 {
            let parent = (idx - 1) / 2;
            if self.items[idx].key.lt(self.items[parent].key) {
                self.items.swap(idx, parent);
                idx = parent;
            } else {
                break;
            }
        }
    }

    fn sift_down(&mut self, mut idx: usize) {
        loop {
            let left = idx * 2 + 1;
            if left >= self.len {
                break;
            }
            let right = left + 1;
            let mut smallest = left;
            if right < self.len && self.items[right].key.lt(self.items[left].key) {
                smallest = right;
            }
            if self.items[smallest].key.lt(self.items[idx].key) {
                self.items.swap(idx, smallest);
                idx = smallest;
            } else {
                break;
            }
        }
    }
}
