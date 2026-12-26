//! Lock-free deterministic Snapshot + SPSC Command Queue model.
//! Guarantees the C++ real-time audio thread NEVER locks on UI or Rust state.

use core::cell::UnsafeCell;
use core::sync::atomic::{AtomicU64, AtomicUsize, Ordering};
use crate::transport::TransportSnapshot;
use crate::types::RtCommand;

#[repr(align(64))]
struct CachePadded<T>(T);

/// Fixed-size power-of-two Single-Producer Single-Consumer (SPSC) lock-free ring buffer.
/// Producer: UI / Kotlin / Rust control thread.
/// Consumer: C++ Oboe real-time audio callback thread (bounded drain per block).
pub struct SpscCommandRing<const CAP: usize> {
    buffer: [UnsafeCell<RtCommand>; CAP],
    write_idx: CachePadded<AtomicUsize>,
    read_idx: CachePadded<AtomicUsize>,
    seq_counter: AtomicU64,
}

unsafe impl<const CAP: usize> Sync for SpscCommandRing<CAP> {}
unsafe impl<const CAP: usize> Send for SpscCommandRing<CAP> {}

impl<const CAP: usize> SpscCommandRing<CAP> {
    const MASK: usize = CAP - 1;

    pub fn new() -> Self {
        assert!(CAP >= 2 && (CAP & (CAP - 1)) == 0, "CAP must be a power of 2 >= 2");
        Self {
            buffer: core::array::from_fn(|_| UnsafeCell::new(RtCommand::default())),
            write_idx: CachePadded(AtomicUsize::new(0)),
            read_idx: CachePadded(AtomicUsize::new(0)),
            seq_counter: AtomicU64::new(1),
        }
    }

    /// Wait-free single-producer push. Returns `false` if full (never spins, never allocates).
    pub fn push(&self, mut cmd: RtCommand) -> bool {
        let w = self.write_idx.0.load(Ordering::Relaxed);
        let r = self.read_idx.0.load(Ordering::Acquire);
        if w.wrapping_sub(r) >= CAP {
            return false;
        }
        cmd.sequence_id = self.seq_counter.fetch_add(1, Ordering::Relaxed) as u32;
        unsafe {
            *self.buffer[w & Self::MASK].get() = cmd;
        }
        self.write_idx.0.store(w.wrapping_add(1), Ordering::Release);
        true
    }

    /// Wait-free single-consumer pop for the C++ real-time audio thread.
    pub fn pop(&self) -> Option<RtCommand> {
        let r = self.read_idx.0.load(Ordering::Relaxed);
        let w = self.write_idx.0.load(Ordering::Acquire);
        if r == w {
            return None;
        }
        let item = unsafe { *self.buffer[r & Self::MASK].get() };
        self.read_idx.0.store(r.wrapping_add(1), Ordering::Release);
        Some(item)
    }

    pub fn pending(&self) -> usize {
        let w = self.write_idx.0.load(Ordering::Acquire);
        let r = self.read_idx.0.load(Ordering::Acquire);
        w.wrapping_sub(r)
    }
}

/// Lock-free double-buffered TransportSnapshot publisher (Seqlock-free atomic index swap).
/// Writer (control thread) writes strictly into the inactive slot, then flips `active_idx`
/// with Release ordering. Reader (C++ RT audio thread) reads `active_idx` with Acquire ordering.
pub struct DoubleBufferedTransport {
    slots: [UnsafeCell<TransportSnapshot>; 2],
    active_idx: CachePadded<AtomicUsize>,
}

unsafe impl Sync for DoubleBufferedTransport {}
unsafe impl Send for DoubleBufferedTransport {}

impl Default for DoubleBufferedTransport {
    fn default() -> Self {
        Self::new()
    }
}

impl DoubleBufferedTransport {
    pub fn new() -> Self {
        Self {
            slots: [
                UnsafeCell::new(TransportSnapshot::default()),
                UnsafeCell::new(TransportSnapshot::default()),
            ],
            active_idx: CachePadded(AtomicUsize::new(0)),
        }
    }

    /// Control thread only (single writer).
    pub fn publish(&self, snap: TransportSnapshot) {
        let next = 1usize ^ self.active_idx.0.load(Ordering::Relaxed);
        unsafe {
            *self.slots[next].get() = snap;
        }
        self.active_idx.0.store(next, Ordering::Release);
    }

    /// Real-time audio thread safe (wait-free, zero locks, zero spin).
    pub fn read_latest(&self) -> TransportSnapshot {
        let idx = self.active_idx.0.load(Ordering::Acquire);
        unsafe { *self.slots[idx].get() }
    }
}

/// Default 512-entry RT command ring matching `LockFreeQueue<EngineCommand, 512>` in `engine.h`.
pub type DefaultCommandRing = SpscCommandRing<512>;
