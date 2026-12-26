//! Off-audio zero-copy slot loader, pinned `mmap` registry, and wait-free SPSC
//! `Cmd`/`Retire` bridge for swapping sample buffers without locking or allocating
//! on the real-time C++ audio callback thread.
//!
//! Offline-friendly design: uses thin POSIX `mmap`/`munmap` bindings on Linux/Android
//! (no `crates.io` dependency required). If `memmap2` is added later, `MmapRegion`
//! can wrap `memmap2::Mmap` directly without changing any FFI or caller signature.

use std::cell::UnsafeCell;
use std::collections::{HashMap, VecDeque};
use std::fs::File;
use std::mem::{align_of, size_of};
use std::path::Path;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::Mutex;

pub const SLOT_CMD_SWAP: u8 = 1;
pub const SLOT_CMD_TRIGGER: u8 = 2;
pub const SLOT_CMD_STOP: u8 = 3;

pub const SLOT_FLAG_VALID: u16 = 1 << 0;
pub const SLOT_FLAG_MMAP: u16 = 1 << 1;

pub const SLOT_RING_CAPACITY: usize = 256;

/// Explicit error codes surfaced across the C ABI.
#[repr(i32)]
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum SlotError {
    Ok = 0,
    NullArg = -1,
    IoError = -2,
    EmptyFile = -3,
    InvalidFormat = -4,
    QueueFull = -5,
    UnknownToken = -6,
}

/// Immutable read-only handle published to the C++ audio callback thread.
///
/// Layout on 64-bit targets: 40 bytes, align 8.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct SlotHandle {
    pub id: u64,
    pub gen: u32,
    pub ch: u16,
    pub flags: u16,
    pub ptr: *const f32,
    pub frames: usize,
    pub token: u64,
}

impl Default for SlotHandle {
    fn default() -> Self {
        Self {
            id: 0,
            gen: 0,
            ch: 0,
            flags: 0,
            ptr: core::ptr::null(),
            frames: 0,
            token: 0,
        }
    }
}

impl SlotHandle {
    #[inline]
    pub const fn is_valid(&self) -> bool {
        (self.flags & SLOT_FLAG_VALID) != 0 && !self.ptr.is_null() && self.frames > 0 && self.ch > 0
    }
}

// SAFETY: `ptr` points to immutable read-only memory (`PROT_READ` mmap or pinned boxed slice)
// owned by `SlotRegistry`. The pointer remains valid and unmutated until the audio thread
// emits `Retire { id, gen, token }` and the cleanup thread confirms `!voices_using(id, gen)`.
unsafe impl Send for SlotHandle {}
unsafe impl Sync for SlotHandle {}

/// Lock-free command sent off-audio -> audio thread.
///
/// Layout on 64-bit targets: 48 bytes, align 8.
#[repr(C)]
#[derive(Clone, Copy, Debug, Default)]
pub struct Cmd {
    pub kind: u8,
    pub _pad: [u8; 7],
    pub slot: SlotHandle,
}

/// Deferred reclamation token sent audio thread -> off-audio cleanup thread.
///
/// Layout on 64-bit targets: 24 bytes, align 8.
#[repr(C)]
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub struct Retire {
    pub id: u64,
    pub gen: u32,
    pub _pad: u32,
    pub token: u64,
}

/// Wait-free power-of-2 Single-Producer Single-Consumer ring buffer.
/// Indices live on separate 64-byte cache lines to eliminate false sharing.
#[repr(align(64))]
struct CacheAlignedIndex(AtomicUsize);

pub struct SpscRing<T: Copy + Default, const N: usize> {
    buffer: Box<[UnsafeCell<T>; N]>,
    write_idx: CacheAlignedIndex,
    read_idx: CacheAlignedIndex,
}

// SAFETY: Contract enforces exactly one producer thread (`push`) and one consumer thread (`pop`).
unsafe impl<T: Copy + Default + Send, const N: usize> Send for SpscRing<T, N> {}
unsafe impl<T: Copy + Default + Send, const N: usize> Sync for SpscRing<T, N> {}

impl<T: Copy + Default, const N: usize> SpscRing<T, N> {
    pub fn new() -> Self {
        assert!(N >= 2 && N.is_power_of_two(), "SpscRing capacity must be a power of 2 >= 2");
        let vec: Vec<UnsafeCell<T>> = (0..N).map(|_| UnsafeCell::new(T::default())).collect();
        let boxed: Box<[UnsafeCell<T>; N]> = vec
            .into_boxed_slice()
            .try_into()
            .unwrap_or_else(|_| unreachable!());
        Self {
            buffer: boxed,
            write_idx: CacheAlignedIndex(AtomicUsize::new(0)),
            read_idx: CacheAlignedIndex(AtomicUsize::new(0)),
        }
    }

    /// Wait-free, lock-free, allocation-free push. Returns `false` if full.
    #[inline]
    pub fn push(&self, item: T) -> bool {
        let w = self.write_idx.0.load(Ordering::Relaxed);
        let r = self.read_idx.0.load(Ordering::Acquire);
        if w.wrapping_sub(r) >= N {
            return false;
        }
        // SAFETY: Producer exclusively owns `buffer[w & (N - 1)]` while `(w - r) < N`.
        unsafe {
            *self.buffer[w & (N - 1)].get() = item;
        }
        self.write_idx.0.store(w.wrapping_add(1), Ordering::Release);
        true
    }

    /// Wait-free, lock-free, allocation-free pop. Returns `None` if empty.
    #[inline]
    pub fn pop(&self) -> Option<T> {
        let r = self.read_idx.0.load(Ordering::Relaxed);
        let w = self.write_idx.0.load(Ordering::Acquire);
        if r == w {
            return None;
        }
        // SAFETY: Consumer exclusively reads `buffer[r & (N - 1)]` after Acquire on `write_idx`.
        let item = unsafe { *self.buffer[r & (N - 1)].get() };
        self.read_idx.0.store(r.wrapping_add(1), Ordering::Release);
        Some(item)
    }

    #[inline]
    pub fn is_empty(&self) -> bool {
        self.read_idx.0.load(Ordering::Acquire) == self.write_idx.0.load(Ordering::Acquire)
    }
}

/// Pinned immutable PCM storage backed by read-only `mmap` (zero-copy) or an
/// aligned heap buffer if the file offset/length/alignment requires conversion.
enum BackingStorage {
    #[cfg(any(target_os = "android", target_os = "linux"))]
    Mmap {
        ptr: *mut core::ffi::c_void,
        byte_len: usize,
        floats_len: usize,
    },
    OwnedAligned {
        data: Box<[f32]>,
    },
}

// SAFETY: Storage is strictly read-only after creation and only freed on Drop
// when `SlotRegistry::unmap_and_free` runs after voice reclamation.
unsafe impl Send for BackingStorage {}
unsafe impl Sync for BackingStorage {}

impl Drop for BackingStorage {
    fn drop(&mut self) {
        #[cfg(any(target_os = "android", target_os = "linux"))]
        if let BackingStorage::Mmap { ptr, byte_len, .. } = self {
            if !ptr.is_null() && *byte_len > 0 {
                unsafe {
                    posix_munmap(*ptr, *byte_len);
                }
                *ptr = core::ptr::null_mut();
                *byte_len = 0;
            }
        }
    }
}

pub struct PinnedRegion {
    storage: BackingStorage,
    is_mmap: bool,
}

impl PinnedRegion {
    pub fn from_owned_f32(data: Box<[f32]>) -> Self {
        Self {
            storage: BackingStorage::OwnedAligned { data },
            is_mmap: false,
        }
    }

    #[inline]
    pub fn as_ptr(&self) -> *const f32 {
        match &self.storage {
            #[cfg(any(target_os = "android", target_os = "linux"))]
            BackingStorage::Mmap { ptr, .. } => *ptr as *const f32,
            BackingStorage::OwnedAligned { data } => data.as_ptr(),
        }
    }

    #[inline]
    pub fn floats_len(&self) -> usize {
        match &self.storage {
            #[cfg(any(target_os = "android", target_os = "linux"))]
            BackingStorage::Mmap { floats_len, .. } => *floats_len,
            BackingStorage::OwnedAligned { data } => data.len(),
        }
    }

    #[inline]
    pub fn is_mmap(&self) -> bool {
        self.is_mmap
    }
}

#[cfg(any(target_os = "android", target_os = "linux"))]
mod posix {
    use core::ffi::c_void;

    pub const PROT_READ: i32 = 1;
    pub const MAP_PRIVATE: i32 = 2;
    pub const MAP_FAILED: *mut c_void = !0usize as *mut c_void;

    extern "C" {
        pub fn mmap(
            addr: *mut c_void,
            length: usize,
            prot: i32,
            flags: i32,
            fd: i32,
            offset: i64,
        ) -> *mut c_void;
        pub fn munmap(addr: *mut c_void, length: usize) -> i32;
    }
}

#[cfg(any(target_os = "android", target_os = "linux"))]
unsafe fn posix_munmap(ptr: *mut core::ffi::c_void, byte_len: usize) {
    let _ = posix::munmap(ptr, byte_len);
}

/// Maps a raw little-endian `f32` PCM file read-only off the audio thread.
/// Validates alignment & sample-size divisibility; if unaligned or non-Unix,
/// converts into an aligned `Box<[f32]>` off-thread.
pub fn map_readonly_or_convert(path: &Path) -> Result<PinnedRegion, SlotError> {
    let file = File::open(path).map_err(|_| SlotError::IoError)?;
    let meta = file.metadata().map_err(|_| SlotError::IoError)?;
    let byte_len = meta.len() as usize;
    if byte_len == 0 {
        return Err(SlotError::EmptyFile);
    }
    if (byte_len % size_of::<f32>()) != 0 {
        return Err(SlotError::InvalidFormat);
    }

    #[cfg(any(target_os = "android", target_os = "linux"))]
    {
        use std::os::unix::io::AsRawFd;
        let fd = file.as_raw_fd();
        let mapped = unsafe {
            posix::mmap(
                core::ptr::null_mut(),
                byte_len,
                posix::PROT_READ,
                posix::MAP_PRIVATE,
                fd,
                0,
            )
        };
        if mapped != posix::MAP_FAILED && !mapped.is_null() {
            if (mapped as usize) % align_of::<f32>() == 0 {
                return Ok(PinnedRegion {
                    storage: BackingStorage::Mmap {
                        ptr: mapped,
                        byte_len,
                        floats_len: byte_len / size_of::<f32>(),
                    },
                    is_mmap: true,
                });
            }
            // Rare unaligned mapping fallback: copy into aligned heap slice, then unmap.
            let float_count = byte_len / size_of::<f32>();
            let mut out = Vec::<f32>::with_capacity(float_count);
            unsafe {
                let bytes = core::slice::from_raw_parts(mapped as *const u8, byte_len);
                for chunk in bytes.chunks_exact(4) {
                    out.push(f32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]));
                }
                posix_munmap(mapped, byte_len);
            }
            return Ok(PinnedRegion::from_owned_f32(out.into_boxed_slice()));
        }
    }

    // Fallback when mmap fails or on non-Linux/Android targets (still strictly off audio thread).
    use std::io::Read;
    let mut reader = file;
    let mut bytes = Vec::with_capacity(byte_len);
    reader.read_to_end(&mut bytes).map_err(|_| SlotError::IoError)?;
    if bytes.len() % size_of::<f32>() != 0 {
        return Err(SlotError::InvalidFormat);
    }
    let mut floats = Vec::with_capacity(bytes.len() / size_of::<f32>());
    for chunk in bytes.chunks_exact(4) {
        floats.push(f32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]));
    }
    Ok(PinnedRegion::from_owned_f32(floats.into_boxed_slice()))
}

struct RegistryEntry {
    id: u64,
    gen: u32,
    region: PinnedRegion,
}

struct RegistryInner {
    next_token: u64,
    entries: HashMap<u64, RegistryEntry>,
}

/// Off-audio pinned mapping registry. Never touched by the real-time audio thread!
pub struct SlotRegistry {
    inner: Mutex<RegistryInner>,
}

impl SlotRegistry {
    pub fn new() -> Self {
        Self {
            inner: Mutex::new(RegistryInner {
                next_token: 1, // 0 reserved as invalid
                entries: HashMap::new(),
            }),
        }
    }

    pub fn insert_pinned(&self, id: u64, gen: u32, region: PinnedRegion) -> Result<(u64, *const f32, usize, bool), SlotError> {
        let ptr = region.as_ptr();
        let floats = region.floats_len();
        let is_mmap = region.is_mmap();
        if ptr.is_null() || floats == 0 {
            return Err(SlotError::EmptyFile);
        }
        let mut guard = self.inner.lock().unwrap_or_else(|p| p.into_inner());
        let token = guard.next_token;
        guard.next_token = token.wrapping_add(1).max(1);
        guard.entries.insert(token, RegistryEntry { id, gen, region });
        Ok((token, ptr, floats, is_mmap))
    }

    pub fn ptr(&self, token: u64) -> Option<*const f32> {
        let guard = self.inner.lock().unwrap_or_else(|p| p.into_inner());
        guard.entries.get(&token).map(|e| e.region.as_ptr())
    }

    pub fn unmap_and_free(&self, token: u64) -> bool {
        let removed = {
            let mut guard = self.inner.lock().unwrap_or_else(|p| p.into_inner());
            guard.entries.remove(&token)
        };
        // Drop happens outside the mutex so munmap never holds the registry lock.
        removed.is_some()
    }

    pub fn active_count(&self) -> usize {
        self.inner.lock().unwrap_or_else(|p| p.into_inner()).entries.len()
    }

    pub fn entry_meta(&self, token: u64) -> Option<(u64, u32)> {
        let guard = self.inner.lock().unwrap_or_else(|p| p.into_inner());
        guard.entries.get(&token).map(|e| (e.id, e.gen))
    }
}

/// Complete lock-free slot swap + deferred reclamation pipeline.
/// Shared via opaque pointer across Rust and C++.
pub struct SlotPipeline {
    pub cmd_ring: SpscRing<Cmd, SLOT_RING_CAPACITY>,
    pub retire_ring: SpscRing<Retire, SLOT_RING_CAPACITY>,
    pub registry: SlotRegistry,
    /// Off-audio overflow queue so `try_push_non_blocking_or_defer` never drops a published swap.
    deferred_cmds: Mutex<VecDeque<Cmd>>,
    /// Off-audio holding buffer for retired tokens whose `(id, gen)` is still held by an active voice.
    pending_retires: Mutex<VecDeque<Retire>>,
}

impl SlotPipeline {
    pub fn new() -> Self {
        Self {
            cmd_ring: SpscRing::new(),
            retire_ring: SpscRing::new(),
            registry: SlotRegistry::new(),
            deferred_cmds: Mutex::new(VecDeque::new()),
            pending_retires: Mutex::new(VecDeque::new()),
        }
    }

    /// Non-blocking publish off-audio: pushes into SPSC ring, or defers into off-audio VecDeque.
    pub fn try_push_non_blocking_or_defer(&self, cmd: Cmd) -> bool {
        self.flush_deferred_cmds();
        if self.cmd_ring.push(cmd) {
            return true;
        }
        let mut q = self.deferred_cmds.lock().unwrap_or_else(|p| p.into_inner());
        q.push_back(cmd);
        false
    }

    /// Drains any previously deferred off-audio commands into the SPSC ring.
    pub fn flush_deferred_cmds(&self) -> usize {
        let mut pushed = 0usize;
        let mut q = self.deferred_cmds.lock().unwrap_or_else(|p| p.into_inner());
        while let Some(front) = q.front().copied() {
            if self.cmd_ring.push(front) {
                q.pop_front();
                pushed += 1;
            } else {
                break;
            }
        }
        pushed
    }

    /// RT-SAFE wait-free pop called exclusively by the C++ audio callback thread.
    #[inline]
    pub fn pop_cmd_rt(&self) -> Option<Cmd> {
        self.cmd_ring.pop()
    }

    /// RT-SAFE wait-free push called exclusively by the C++ audio callback thread.
    #[inline]
    pub fn push_retire_rt(&self, r: Retire) -> bool {
        self.retire_ring.push(r)
    }

    /// Off-audio loader: maps file, validates `f32` alignment & channel count, pins in registry,
    /// and publishes `Cmd { kind: SLOT_CMD_SWAP, slot }`.
    pub fn map_and_publish(&self, path: &Path, id: u64, gen: u32, ch: u16) -> Result<SlotHandle, SlotError> {
        if ch == 0 {
            return Err(SlotError::InvalidFormat);
        }
        let region = map_readonly_or_convert(path)?;
        let total_floats = region.floats_len();
        if total_floats == 0 || (total_floats % ch as usize) != 0 {
            return Err(SlotError::InvalidFormat);
        }
        let frames = total_floats / ch as usize;
        let (token, ptr, _, is_mmap) = self.registry.insert_pinned(id, gen, region)?;
        let mut flags = SLOT_FLAG_VALID;
        if is_mmap {
            flags |= SLOT_FLAG_MMAP;
        }
        let handle = SlotHandle {
            id,
            gen,
            ch,
            flags,
            ptr,
            frames,
            token,
        };
        self.try_push_non_blocking_or_defer(Cmd {
            kind: SLOT_CMD_SWAP,
            _pad: [0; 7],
            slot: handle,
        });
        Ok(handle)
    }

    /// Off-audio cleanup loop: drains `retire_ring`, rechecks previously deferred entries,
    /// and only unmaps/frees when `!voices_using(r.id, r.gen)`.
    pub fn drain_retire<F>(&self, mut voices_using: F) -> usize
    where
        F: FnMut(u64, u32) -> bool,
    {
        let mut pending = self.pending_retires.lock().unwrap_or_else(|p| p.into_inner());
        while let Some(r) = self.retire_ring.pop() {
            pending.push_back(r);
        }
        let mut freed = 0usize;
        let count = pending.len();
        for _ in 0..count {
            if let Some(r) = pending.pop_front() {
                if voices_using(r.id, r.gen) {
                    pending.push_back(r);
                } else if self.registry.unmap_and_free(r.token) {
                    freed += 1;
                }
            }
        }
        freed
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn swap_publish_and_guarded_retire_lifecycle() {
        let pipe = SlotPipeline::new();
        let pcm1 = vec![0.1f32; 256].into_boxed_slice();
        let pcm2 = vec![0.2f32; 512].into_boxed_slice();

        let (tok1, ptr1, len1, _) = pipe.registry.insert_pinned(3, 1, PinnedRegion::from_owned_f32(pcm1)).unwrap();
        let h1 = SlotHandle {
            id: 3,
            gen: 1,
            ch: 2,
            flags: SLOT_FLAG_VALID,
            ptr: ptr1,
            frames: len1 / 2,
            token: tok1,
        };
        assert!(pipe.try_push_non_blocking_or_defer(Cmd { kind: SLOT_CMD_SWAP, _pad: [0; 7], slot: h1 }));

        let (tok2, ptr2, len2, _) = pipe.registry.insert_pinned(3, 2, PinnedRegion::from_owned_f32(pcm2)).unwrap();
        let h2 = SlotHandle {
            id: 3,
            gen: 2,
            ch: 2,
            flags: SLOT_FLAG_VALID,
            ptr: ptr2,
            frames: len2 / 2,
            token: tok2,
        };
        assert!(pipe.try_push_non_blocking_or_defer(Cmd { kind: SLOT_CMD_SWAP, _pad: [0; 7], slot: h2 }));
        assert_eq!(pipe.registry.active_count(), 2);

        // Simulated C++ audio callback swap
        let mut active = SlotHandle::default();
        while let Some(cmd) = pipe.pop_cmd_rt() {
            if cmd.kind == SLOT_CMD_SWAP {
                let prev = active;
                active = cmd.slot;
                if prev.is_valid() {
                    assert!(pipe.push_retire_rt(Retire {
                        id: prev.id,
                        gen: prev.gen,
                        _pad: 0,
                        token: prev.token,
                    }));
                }
            }
        }
        assert_eq!(active.gen, 2);

        // While a voice still holds (id=3, gen=1), cleanup must NOT free tok1.
        assert_eq!(pipe.drain_retire(|id, gen| id == 3 && gen == 1), 0);
        assert_eq!(pipe.registry.active_count(), 2);

        // Once voices release (id=3, gen=1), cleanup unmaps/frees tok1 cleanly.
        assert_eq!(pipe.drain_retire(|_, _| false), 1);
        assert_eq!(pipe.registry.active_count(), 1);
        assert!(pipe.registry.ptr(tok1).is_none());
        assert!(pipe.registry.ptr(tok2).is_some());
    }
}
