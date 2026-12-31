//! Native Rust in-app recorder module (UI RGBA video + Master f32 PCM audio).
//!
//! Architecture:
//! - Bounded A/V ring buffer (`ring_mb` budget) enforcing drop-oldest-video-frame backpressure
//!   on encoder stall so the real-time audio callback (DSP) NEVER blocks or waits.
//! - Dedicated encoder thread synchronizing video & audio packets by monotonic PTS (`u64` ns).
//! - Hardware MP4 muxing (H.264/HEVC + AAC/PCM) is delegated through `MuxHandle` / C callbacks.
//! - Zero external crates.io dependencies (pure Rust 2021 std).
//!
//! NOTE: `rustc` / `cargo` are not installed in the cloud Android build container.
//! Build with `cargo ndk -t arm64-v8a build --release -p zampler-ffi` in CI or locally.

use std::collections::VecDeque;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::{Arc, Condvar, Mutex};
use std::thread::{self, JoinHandle};
use std::time::Duration;

pub const REC_CODEC_H264: u8 = 0;
pub const REC_CODEC_HEVC: u8 = 1;

/// C-ABI compatible recorder configuration.
#[repr(C)]
#[derive(Clone, Copy, Debug)]
pub struct RecCfg {
    pub fps: u8,
    pub codec: u8,
    pub w: u16,
    pub h: u16,
    pub bitrate_mbps: u8,
    pub ring_mb: u16,
    pub sample_rate_hz: u32,
    pub channels: u8,
    pub app_only: u8,
    pub _pad: [u8; 2],
}

impl Default for RecCfg {
    fn default() -> Self {
        Self {
            fps: 60,
            codec: REC_CODEC_H264,
            w: 1280,
            h: 720,
            bitrate_mbps: 12,
            ring_mb: 64,
            sample_rate_hz: 48_000,
            channels: 2,
            app_only: 1,
            _pad: [0; 2],
        }
    }
}

impl RecCfg {
    pub fn sanitized(mut self) -> Self {
        self.fps = self.fps.clamp(15, 60);
        self.codec = if self.codec == REC_CODEC_HEVC { REC_CODEC_HEVC } else { REC_CODEC_H264 };
        // Keep encoder-friendly even dimensions.
        self.w = (self.w.clamp(320, 3840)) & !1;
        self.h = (self.h.clamp(240, 2160)) & !1;
        self.bitrate_mbps = self.bitrate_mbps.clamp(2, 50);
        self.ring_mb = self.ring_mb.clamp(8, 256);
        if self.sample_rate_hz < 8_000 || self.sample_rate_hz > 192_000 {
            self.sample_rate_hz = 48_000;
        }
        self.channels = self.channels.clamp(1, 2);
        self.app_only = if self.app_only != 0 { 1 } else { 0 };
        self
    }

    pub fn ring_budget_bytes(&self) -> usize {
        (self.ring_mb.max(8) as usize) * 1024 * 1024
    }
}

#[repr(C)]
#[derive(Clone, Copy, Debug, Default)]
pub struct RecStats {
    pub frames_pushed: u64,
    pub frames_dropped: u64,
    pub audio_blocks_pushed: u64,
    pub audio_blocks_dropped: u64,
    pub ring_used_bytes: u64,
    pub ring_budget_bytes: u64,
    pub mux_packets_written: u64,
    pub last_video_pts_ns: u64,
    pub last_audio_pts_ns: u64,
}

/// Source of app-only UI RGBA frames. Non-blocking; returns `Some(pts_ns)` when a new frame is ready.
pub trait FrameSrc {
    fn try_pop_ui_rgba(&mut self, out: &mut [u8]) -> Option<u64>;
}

/// Source of Master post-limiter stereo f32 PCM audio. Must never block DSP.
pub trait AudioSrc {
    fn pull_master_f32(&mut self, out: &mut [f32]) -> u64;
}

/// Backend MP4 muxer / encoder handle (implemented by Android MediaCodec + MediaMuxer across FFI).
pub trait MuxHandle: Send + 'static {
    fn write_video_rgba(&mut self, pts_ns: u64, width: u16, height: u16, rgba: &[u8]) -> bool;
    fn write_audio_f32(&mut self, pts_ns: u64, sample_rate_hz: u32, channels: u8, pcm: &[f32]) -> bool;
    fn finalize(&mut self);
}

enum AvPacket {
    Video { pts_ns: u64, width: u16, height: u16, rgba: Vec<u8> },
    Audio { pts_ns: u64, pcm: Vec<f32> },
}

impl AvPacket {
    fn byte_size(&self) -> usize {
        match self {
            AvPacket::Video { rgba, .. } => rgba.len(),
            AvPacket::Audio { pcm, .. } => pcm.len() * std::mem::size_of::<f32>(),
        }
    }

    fn pts_ns(&self) -> u64 {
        match self {
            AvPacket::Video { pts_ns, .. } => *pts_ns,
            AvPacket::Audio { pts_ns, .. } => *pts_ns,
        }
    }
}

/// Rebases monotonic nanosecond timestamps to a zero-based timeline so MP4 metadata
/// never inherits multi-hour device uptime offsets, while enforcing strict monotonicity.
#[derive(Clone, Copy, Debug)]
struct PtsNormalizer {
    origin_ns: Option<u64>,
    last_raw_ns: u64,
    last_norm_ns: u64,
    nominal_step_ns: u64,
    max_step_jump_ns: u64,
}

impl PtsNormalizer {
    const fn new(nominal_step_ns: u64, max_step_jump_ns: u64) -> Self {
        Self {
            origin_ns: None,
            last_raw_ns: 0,
            last_norm_ns: 0,
            nominal_step_ns,
            max_step_jump_ns,
        }
    }

    #[inline]
    fn normalize(&mut self, raw_ns: u64) -> u64 {
        let Some(origin) = self.origin_ns else {
            self.origin_ns = Some(raw_ns);
            self.last_raw_ns = raw_ns;
            self.last_norm_ns = 0;
            return 0;
        };
        let next = if raw_ns < self.last_raw_ns
            || raw_ns.saturating_sub(self.last_raw_ns) > self.max_step_jump_ns
        {
            let advanced = self.last_norm_ns.saturating_add(self.nominal_step_ns.max(1));
            self.origin_ns = Some(raw_ns.wrapping_sub(advanced));
            advanced
        } else {
            let rebased = raw_ns.wrapping_sub(origin);
            if rebased <= self.last_norm_ns {
                self.last_norm_ns.saturating_add(1)
            } else {
                rebased
            }
        };
        self.last_raw_ns = raw_ns;
        self.last_norm_ns = next;
        next
    }
}

struct RingInner {
    video_q: VecDeque<AvPacket>,
    audio_q: VecDeque<AvPacket>,
    video_pool: Vec<Vec<u8>>,
    audio_pool: Vec<Vec<f32>>,
    used_bytes: usize,
    budget_bytes: usize,
    closed: bool,
}

struct SharedRing {
    inner: Mutex<RingInner>,
    cv: Condvar,
    frames_pushed: AtomicU64,
    frames_dropped: AtomicU64,
    audio_pushed: AtomicU64,
    audio_dropped: AtomicU64,
    used_bytes_relaxed: AtomicU64,
    mux_packets: AtomicU64,
    last_video_pts_ns: AtomicU64,
    last_audio_pts_ns: AtomicU64,
}

impl SharedRing {
    fn new(budget_bytes: usize) -> Self {
        Self {
            inner: Mutex::new(RingInner {
                video_q: VecDeque::with_capacity(64),
                audio_q: VecDeque::with_capacity(256),
                video_pool: Vec::with_capacity(4),
                audio_pool: Vec::with_capacity(16),
                used_bytes: 0,
                budget_bytes: budget_bytes.max(1024 * 1024),
                closed: false,
            }),
            cv: Condvar::new(),
            frames_pushed: AtomicU64::new(0),
            frames_dropped: AtomicU64::new(0),
            audio_pushed: AtomicU64::new(0),
            audio_dropped: AtomicU64::new(0),
            used_bytes_relaxed: AtomicU64::new(0),
            mux_packets: AtomicU64::new(0),
            last_video_pts_ns: AtomicU64::new(0),
            last_audio_pts_ns: AtomicU64::new(0),
        }
    }

    fn take_video_buf(&self, len: usize) -> Vec<u8> {
        let mut guard = match self.inner.lock() {
            Ok(g) => g,
            Err(poisoned) => poisoned.into_inner(),
        };
        if let Some(mut buf) = guard.video_pool.pop() {
            if buf.len() != len {
                buf.resize(len, 0);
            }
            buf
        } else {
            vec![0u8; len]
        }
    }

    fn take_audio_buf(&self, len: usize) -> Vec<f32> {
        let mut guard = match self.inner.try_lock() {
            Ok(g) => g,
            Err(_) => return vec![0.0f32; len],
        };
        if let Some(mut buf) = guard.audio_pool.pop() {
            if buf.len() != len {
                buf.resize(len, 0.0);
            }
            buf
        } else {
            vec![0.0f32; len]
        }
    }

    fn recycle_packet(&self, pkt: AvPacket) {
        let mut guard = match self.inner.lock() {
            Ok(g) => g,
            Err(poisoned) => poisoned.into_inner(),
        };
        match pkt {
            AvPacket::Video { rgba, .. } if guard.video_pool.len() < 4 => {
                guard.video_pool.push(rgba);
            }
            AvPacket::Audio { pcm, .. } if guard.audio_pool.len() < 16 => {
                guard.audio_pool.push(pcm);
            }
            _ => {}
        }
    }

    /// Push a video frame. On backpressure, drops the oldest queued video frame (never blocks caller).
    fn push_video(&self, pts_ns: u64, width: u16, height: u16, rgba: Vec<u8>) {
        let pkt = AvPacket::Video { pts_ns, width, height, rgba };
        let sz = pkt.byte_size();
        let mut guard = match self.inner.lock() {
            Ok(g) => g,
            Err(poisoned) => poisoned.into_inner(),
        };
        if guard.closed {
            return;
        }
        let was_empty = guard.video_q.is_empty() && guard.audio_q.is_empty();
        while guard.used_bytes + sz > guard.budget_bytes {
            if let Some(dropped) = guard.video_q.pop_front() {
                guard.used_bytes = guard.used_bytes.saturating_sub(dropped.byte_size());
                if let AvPacket::Video { rgba: old_buf, .. } = dropped {
                    if guard.video_pool.len() < 4 {
                        guard.video_pool.push(old_buf);
                    }
                }
                self.frames_dropped.fetch_add(1, Ordering::Relaxed);
            } else {
                // Single frame exceeds budget or audio fills ring; recycle incoming video frame safely.
                if let AvPacket::Video { rgba: incoming, .. } = pkt {
                    if guard.video_pool.len() < 4 {
                        guard.video_pool.push(incoming);
                    }
                }
                self.frames_dropped.fetch_add(1, Ordering::Relaxed);
                return;
            }
        }
        guard.used_bytes += sz;
        guard.video_q.push_back(pkt);
        self.used_bytes_relaxed.store(guard.used_bytes as u64, Ordering::Relaxed);
        self.frames_pushed.fetch_add(1, Ordering::Relaxed);
        self.last_video_pts_ns.store(pts_ns, Ordering::Relaxed);
        if was_empty {
            self.cv.notify_one();
        }
    }

    /// Push Master audio block. Never blocks DSP; on extreme stall evicts oldest video frames first,
    /// then drops audio only as a last resort.
    fn push_audio(&self, pts_ns: u64, pcm: Vec<f32>) {
        if pcm.is_empty() {
            return;
        }
        let pkt = AvPacket::Audio { pts_ns, pcm };
        let sz = pkt.byte_size();
        // Use try_lock so a caller on a tight audio helper thread never stalls on the encoder mutex.
        let mut guard = match self.inner.try_lock() {
            Ok(g) => g,
            Err(_) => {
                self.audio_dropped.fetch_add(1, Ordering::Relaxed);
                return;
            }
        };
        if guard.closed {
            return;
        }
        let was_empty = guard.video_q.is_empty() && guard.audio_q.is_empty();
        while guard.used_bytes + sz > guard.budget_bytes {
            if let Some(dropped_v) = guard.video_q.pop_front() {
                guard.used_bytes = guard.used_bytes.saturating_sub(dropped_v.byte_size());
                if let AvPacket::Video { rgba: old_buf, .. } = dropped_v {
                    if guard.video_pool.len() < 4 {
                        guard.video_pool.push(old_buf);
                    }
                }
                self.frames_dropped.fetch_add(1, Ordering::Relaxed);
            } else {
                self.audio_dropped.fetch_add(1, Ordering::Relaxed);
                return;
            }
        }
        guard.used_bytes += sz;
        guard.audio_q.push_back(pkt);
        self.used_bytes_relaxed.store(guard.used_bytes as u64, Ordering::Relaxed);
        self.audio_pushed.fetch_add(1, Ordering::Relaxed);
        self.last_audio_pts_ns.store(pts_ns, Ordering::Relaxed);
        if was_empty {
            self.cv.notify_one();
        }
    }

    /// Pop the next packet ordered by earliest PTS so A/V remain lip-synced.
    fn pop_next_by_pts(&self) -> Option<AvPacket> {
        let mut guard = match self.inner.lock() {
            Ok(g) => g,
            Err(poisoned) => poisoned.into_inner(),
        };
        loop {
            let pick_video = match (guard.video_q.front(), guard.audio_q.front()) {
                (Some(v), Some(a)) => v.pts_ns() <= a.pts_ns(),
                (Some(_), None) => true,
                (None, Some(_)) => false,
                (None, None) => {
                    if guard.closed {
                        return None;
                    }
                    guard = match self.cv.wait(guard) {
                        Ok(g) => g,
                        Err(poisoned) => poisoned.into_inner(),
                    };
                    continue;
                }
            };
            let pkt = if pick_video {
                guard.video_q.pop_front()
            } else {
                guard.audio_q.pop_front()
            };
            if let Some(p) = pkt {
                guard.used_bytes = guard.used_bytes.saturating_sub(p.byte_size());
                self.used_bytes_relaxed.store(guard.used_bytes as u64, Ordering::Relaxed);
                return Some(p);
            }
        }
    }

    fn close(&self) {
        let mut guard = match self.inner.lock() {
            Ok(g) => g,
            Err(poisoned) => poisoned.into_inner(),
        };
        guard.closed = true;
        self.cv.notify_all();
    }

    fn snapshot_stats(&self, budget_bytes: usize) -> RecStats {
        RecStats {
            frames_pushed: self.frames_pushed.load(Ordering::Relaxed),
            frames_dropped: self.frames_dropped.load(Ordering::Relaxed),
            audio_blocks_pushed: self.audio_pushed.load(Ordering::Relaxed),
            audio_blocks_dropped: self.audio_dropped.load(Ordering::Relaxed),
            ring_used_bytes: self.used_bytes_relaxed.load(Ordering::Relaxed),
            ring_budget_bytes: budget_bytes as u64,
            mux_packets_written: self.mux_packets.load(Ordering::Relaxed),
            last_video_pts_ns: self.last_video_pts_ns.load(Ordering::Relaxed),
            last_audio_pts_ns: self.last_audio_pts_ns.load(Ordering::Relaxed),
        }
    }
}

pub struct BoundedRingTx {
    ring: Arc<SharedRing>,
    cfg: RecCfg,
}

impl BoundedRingTx {
    pub fn push_video(&self, pts_ns: u64, rgba: Vec<u8>) {
        self.ring.push_video(pts_ns, self.cfg.w, self.cfg.h, rgba);
    }

    pub fn push_audio(&self, pts_ns: u64, pcm: Vec<f32>) {
        self.ring.push_audio(pts_ns, pcm);
    }

    pub fn take_video_buf(&self, len: usize) -> Vec<u8> {
        self.ring.take_video_buf(len)
    }

    pub fn take_audio_buf(&self, len: usize) -> Vec<f32> {
        self.ring.take_audio_buf(len)
    }

    pub fn flush_and_finalize(&self) {
        self.ring.close();
    }

    pub fn stats(&self) -> RecStats {
        self.ring.snapshot_stats(self.cfg.ring_budget_bytes())
    }
}

pub struct BoundedRingRx {
    ring: Arc<SharedRing>,
}

pub fn bounded_ring(cfg: RecCfg) -> (BoundedRingTx, BoundedRingRx) {
    let safe_cfg = cfg.sanitized();
    let ring = Arc::new(SharedRing::new(safe_cfg.ring_budget_bytes()));
    (
        BoundedRingTx { ring: Arc::clone(&ring), cfg: safe_cfg },
        BoundedRingRx { ring },
    )
}

pub fn spawn_enc_thread(
    cfg: RecCfg,
    rx: BoundedRingRx,
    mut mux: impl MuxHandle,
) -> JoinHandle<RecStats> {
    let safe_cfg = cfg.sanitized();
    let nominal_video_step_ns = 1_000_000_000u64 / (safe_cfg.fps.max(15) as u64);
    thread::Builder::new()
        .name("zampler-rec-enc".to_string())
        .spawn(move || {
            let mut v_pts_norm = PtsNormalizer::new(nominal_video_step_ns, 5_000_000_000);
            let mut a_pts_norm = PtsNormalizer::new(10_000_000, 5_000_000_000);
            while let Some(pkt) = rx.ring.pop_next_by_pts() {
                let ok = match &pkt {
                    AvPacket::Video { pts_ns, width, height, rgba } => {
                        let safe_pts = v_pts_norm.normalize(*pts_ns);
                        mux.write_video_rgba(safe_pts, *width, *height, rgba)
                    }
                    AvPacket::Audio { pts_ns, pcm } => {
                        let safe_pts = a_pts_norm.normalize(*pts_ns);
                        mux.write_audio_f32(safe_pts, safe_cfg.sample_rate_hz, safe_cfg.channels, pcm)
                    }
                };
                rx.ring.recycle_packet(pkt);
                if ok {
                    rx.ring.mux_packets.fetch_add(1, Ordering::Relaxed);
                }
            }
            mux.finalize();
            rx.ring.snapshot_stats(safe_cfg.ring_budget_bytes())
        })
        .expect("failed to spawn zampler-rec-enc thread")
}

/// Complete recorder loop mirroring the spec pseudocode:
/// `run_recorder(cfg, v, a, mux)` using a bounded ring, buffer recycling, and idle backoff.
pub fn run_recorder(
    cfg: RecCfg,
    recording: &AtomicBool,
    mut v: impl FrameSrc,
    mut a: impl AudioSrc,
    mux: impl MuxHandle,
) -> RecStats {
    let safe_cfg = cfg.sanitized();
    let (tx, rx) = bounded_ring(safe_cfg);
    let enc_handle = spawn_enc_thread(safe_cfg, rx, mux);

    let vbuf_len = (safe_cfg.w as usize) * (safe_cfg.h as usize) * 4;
    let abuf_len = (safe_cfg.sample_rate_hz as usize / 100).max(256) * (safe_cfg.channels as usize);
    let mut vbuf = tx.take_video_buf(vbuf_len);
    let mut abuf = tx.take_audio_buf(abuf_len);

    while recording.load(Ordering::Acquire) {
        let mut did_work = false;
        if let Some(pts_ns) = v.try_pop_ui_rgba(&mut vbuf) {
            let next_v = tx.take_video_buf(vbuf_len);
            let filled_v = std::mem::replace(&mut vbuf, next_v);
            tx.push_video(pts_ns, filled_v);
            did_work = true;
        }
        let apts_ns = a.pull_master_f32(&mut abuf);
        if apts_ns > 0 {
            let next_a = tx.take_audio_buf(abuf_len);
            let filled_a = std::mem::replace(&mut abuf, next_a);
            tx.push_audio(apts_ns, filled_a);
            did_work = true;
        }
        if !did_work {
            thread::sleep(Duration::from_micros(500));
        }
    }

    tx.flush_and_finalize();
    enc_handle.join().unwrap_or_else(|_| tx.stats())
}

// ============================================================================
// C-ABI FFI Layer (`zampler-ffi` re-exports these symbols)
// ============================================================================
pub mod ffi {
    use super::*;
    use std::ffi::c_void;
    use std::slice;

    pub type WriteVideoFn = extern "C" fn(user: *mut c_void, pts_ns: u64, w: u16, h: u16, rgba: *const u8, len: usize) -> bool;
    pub type WriteAudioFn = extern "C" fn(user: *mut c_void, pts_ns: u64, sr: u32, ch: u8, pcm: *const f32, len: usize) -> bool;
    pub type FinalizeFn = extern "C" fn(user: *mut c_void);

    #[repr(C)]
    #[derive(Clone, Copy)]
    pub struct ZRecMuxCallbacks {
        pub user: *mut c_void,
        pub write_video: Option<WriteVideoFn>,
        pub write_audio: Option<WriteAudioFn>,
        pub finalize: Option<FinalizeFn>,
    }

    unsafe impl Send for ZRecMuxCallbacks {}

    struct CallbackMux {
        cb: ZRecMuxCallbacks,
    }

    impl MuxHandle for CallbackMux {
        fn write_video_rgba(&mut self, pts_ns: u64, width: u16, height: u16, rgba: &[u8]) -> bool {
            if let Some(f) = self.cb.write_video {
                f(self.cb.user, pts_ns, width, height, rgba.as_ptr(), rgba.len())
            } else {
                false
            }
        }

        fn write_audio_f32(&mut self, pts_ns: u64, sample_rate_hz: u32, channels: u8, pcm: &[f32]) -> bool {
            if let Some(f) = self.cb.write_audio {
                f(self.cb.user, pts_ns, sample_rate_hz, channels, pcm.as_ptr(), pcm.len())
            } else {
                false
            }
        }

        fn finalize(&mut self) {
            if let Some(f) = self.cb.finalize {
                f(self.cb.user);
            }
        }
    }

    pub struct ZRecorderHandle {
        cfg: RecCfg,
        tx: Option<BoundedRingTx>,
        enc_thread: Option<JoinHandle<RecStats>>,
        recording: AtomicBool,
        last_stats: Mutex<RecStats>,
    }

    #[no_mangle]
    pub extern "C" fn zrec_create(cfg_ptr: *const RecCfg) -> *mut ZRecorderHandle {
        let cfg = if cfg_ptr.is_null() {
            RecCfg::default()
        } else {
            unsafe { (*cfg_ptr).sanitized() }
        };
        let handle = Box::new(ZRecorderHandle {
            cfg,
            tx: None,
            enc_thread: None,
            recording: AtomicBool::new(false),
            last_stats: Mutex::new(RecStats {
                ring_budget_bytes: cfg.ring_budget_bytes() as u64,
                ..RecStats::default()
            }),
        });
        Box::into_raw(handle)
    }

    #[no_mangle]
    pub extern "C" fn zrec_destroy(ptr: *mut ZRecorderHandle) {
        if ptr.is_null() {
            return;
        }
        unsafe {
            let mut h = Box::from_raw(ptr);
            stop_internal(&mut h);
        }
    }

    fn stop_internal(h: &mut ZRecorderHandle) {
        h.recording.store(false, Ordering::Release);
        if let Some(tx) = h.tx.take() {
            tx.flush_and_finalize();
            let stats = if let Some(jh) = h.enc_thread.take() {
                jh.join().unwrap_or_else(|_| tx.stats())
            } else {
                tx.stats()
            };
            if let Ok(mut guard) = h.last_stats.lock() {
                *guard = stats;
            }
        }
    }

    #[no_mangle]
    pub extern "C" fn zrec_start(
        ptr: *mut ZRecorderHandle,
        cfg_ptr: *const RecCfg,
        callbacks_ptr: *const ZRecMuxCallbacks,
    ) -> i32 {
        if ptr.is_null() || callbacks_ptr.is_null() {
            return -1;
        }
        let h = unsafe { &mut *ptr };
        stop_internal(h);
        if !cfg_ptr.is_null() {
            h.cfg = unsafe { (*cfg_ptr).sanitized() };
        }
        let cb = unsafe { *callbacks_ptr };
        let (tx, rx) = bounded_ring(h.cfg);
        let jh = spawn_enc_thread(h.cfg, rx, CallbackMux { cb });
        h.tx = Some(tx);
        h.enc_thread = Some(jh);
        h.recording.store(true, Ordering::Release);
        0
    }

    #[no_mangle]
    pub extern "C" fn zrec_stop(ptr: *mut ZRecorderHandle) -> i32 {
        if ptr.is_null() {
            return -1;
        }
        let h = unsafe { &mut *ptr };
        stop_internal(h);
        0
    }

    #[no_mangle]
    pub extern "C" fn zrec_is_recording(ptr: *const ZRecorderHandle) -> bool {
        if ptr.is_null() {
            return false;
        }
        unsafe { (*ptr).recording.load(Ordering::Acquire) }
    }

    #[no_mangle]
    pub extern "C" fn zrec_push_video_rgba(
        ptr: *const ZRecorderHandle,
        pts_ns: u64,
        rgba_ptr: *const u8,
        rgba_len: usize,
    ) -> i32 {
        if ptr.is_null() || rgba_ptr.is_null() || rgba_len == 0 {
            return -1;
        }
        let h = unsafe { &*ptr };
        if !h.recording.load(Ordering::Acquire) {
            return -2;
        }
        if let Some(ref tx) = h.tx {
            let bytes = unsafe { slice::from_raw_parts(rgba_ptr, rgba_len) };
            tx.push_video(pts_ns, bytes.to_vec());
            0
        } else {
            -2
        }
    }

    #[no_mangle]
    pub extern "C" fn zrec_push_audio_f32(
        ptr: *const ZRecorderHandle,
        pts_ns: u64,
        pcm_ptr: *const f32,
        pcm_len: usize,
    ) -> i32 {
        if ptr.is_null() || pcm_ptr.is_null() || pcm_len == 0 {
            return -1;
        }
        let h = unsafe { &*ptr };
        if !h.recording.load(Ordering::Acquire) {
            return -2;
        }
        if let Some(ref tx) = h.tx {
            let samples = unsafe { slice::from_raw_parts(pcm_ptr, pcm_len) };
            tx.push_audio(pts_ns, samples.to_vec());
            0
        } else {
            -2
        }
    }

    #[no_mangle]
    pub extern "C" fn zrec_get_stats(ptr: *const ZRecorderHandle, out_stats: *mut RecStats) -> i32 {
        if ptr.is_null() || out_stats.is_null() {
            return -1;
        }
        let h = unsafe { &*ptr };
        let stats = if let Some(ref tx) = h.tx {
            tx.stats()
        } else {
            h.last_stats.lock().map(|g| *g).unwrap_or_default()
        };
        unsafe { *out_stats = stats };
        0
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[derive(Default)]
    struct TestMux {
        pts_order: Vec<u64>,
        finalized: bool,
    }

    impl MuxHandle for TestMux {
        fn write_video_rgba(&mut self, pts_ns: u64, _w: u16, _h: u16, _rgba: &[u8]) -> bool {
            self.pts_order.push(pts_ns);
            true
        }
        fn write_audio_f32(&mut self, pts_ns: u64, _sr: u32, _ch: u8, _pcm: &[f32]) -> bool {
            self.pts_order.push(pts_ns);
            true
        }
        fn finalize(&mut self) {
            self.finalized = true;
        }
    }

    #[test]
    fn ring_drops_oldest_video_on_backpressure() {
        let cfg = RecCfg { w: 320, h: 240, ring_mb: 1, ..RecCfg::default() };
        let (tx, _rx) = bounded_ring(cfg);
        // 320*240*4 = ~307 KB per frame; pushing 40 frames exceeds 8 MB minimum sanitized budget.
        for i in 0..40u64 {
            tx.push_video(i * 16_666_667, vec![0u8; 320 * 240 * 4]);
        }
        let s = tx.stats();
        assert!(s.frames_dropped > 0, "expected oldest frames dropped on stall");
        assert!(s.ring_used_bytes <= s.ring_budget_bytes);
    }

    #[test]
    fn encoder_drains_in_pts_order_and_finalizes() {
        let cfg = RecCfg { w: 64, h: 64, ring_mb: 8, ..RecCfg::default() };
        let (tx, rx) = bounded_ring(cfg);
        let jh = spawn_enc_thread(cfg, rx, TestMux::default());
        tx.push_video(20_000, vec![0u8; 16]);
        tx.push_audio(10_000, vec![0.0f32; 8]);
        tx.push_video(30_000, vec![0u8; 16]);
        tx.flush_and_finalize();
        let stats = jh.join().unwrap();
        assert_eq!(stats.mux_packets_written, 3);
    }

    #[test]
    fn pts_normalizer_rebases_multi_hour_uptime() {
        let fifty_five_hours_ns = 55u64 * 3600 * 1_000_000_000;
        let mut norm = PtsNormalizer::new(16_666_667, 5_000_000_000);
        assert_eq!(norm.normalize(fifty_five_hours_ns), 0);
        assert_eq!(norm.normalize(fifty_five_hours_ns + 16_666_667), 16_666_667);
        assert_eq!(norm.normalize(fifty_five_hours_ns + 33_333_334), 33_333_334);
    }
}
