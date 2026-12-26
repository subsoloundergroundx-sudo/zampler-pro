//! `engine-abi` — Shared `#[repr(C)]` ABI layouts, constants, and offset
//! generation for the B0–B8 real-time audio engine.
//!
//! Pure `#![no_std]` with zero external dependencies.

#![no_std]

pub mod ts_offsets;

/// Checked at boot by worklet, Worker, and UI.
pub const ABI_VERSION: u32 = 1;

/// Audible voice slots.
pub const MAX_VOICES: usize = 64;
/// Stolen or choked voices fading out smoothly.
pub const TAIL_VOICES: usize = 8;
/// Total internal voice array length (`MAX_VOICES + TAIL_VOICES`).
pub const TOTAL_VOICES: usize = MAX_VOICES + TAIL_VOICES;

pub const MAX_PADS: usize = 128;
pub const MAX_BUFFERS: usize = 512;
/// RT event heap capacity; `RESERVED_CTRL_SLOTS` are reserved for OFF/PANIC.
pub const MAX_PENDING: usize = 1024;
pub const RESERVED_CTRL_SLOTS: usize = 64;

/// Power-of-two command ring capacity.
pub const RING_SLOTS: u32 = 1024;
pub const RING_MASK: u32 = RING_SLOTS - 1;
/// Max commands drained per ring per audio quantum.
pub const MAX_CMDS_PER_RING: u32 = 64;
/// Max frames copied per quantum for staging/capture bulk copies.
pub const CHUNK_FRAMES: usize = 16_384;

/// Sequencer timebase constants (B4).
pub const PPQ: u64 = 96;
pub const SUB: u64 = 256;
pub const MAX_SEQ_EVENTS_PER_QUANTUM: usize = 64;
pub const MAX_SEQ_EVENTS_PER_BANK: usize = 2048;

/// Guard frames surrounding each buffer region (1 before, 3 after) for Hermite taps.
pub const BUF_GUARD_BEFORE: usize = 1;
pub const BUF_GUARD_AFTER: usize = 3;

/// Number of stereo mixer buses and live knob parameters per pad.
pub const NUM_BUSES: usize = 8;
pub const KNOBS_PER_PAD: usize = 5; // gain, pan, pitch, cutoff, res

/// Fixed-point 32.32 unity step (`1.0`).
pub const FP32_ONE: u64 = 1u64 << 32;

/// Triple-buffer fresh bit in `mid` atomic.
pub const TRIPLE_FRESH_BIT: u32 = 0x8000_0000;
pub const TRIPLE_SLOT_MASK: u32 = 0x0000_0003;

/// Recommended declick fade length: `round(0.003 * sr)`.
#[inline]
pub const fn declick_frames(sample_rate: u32) -> u32 {
    ((sample_rate as u64 * 3 + 500) / 1000) as u32
}

/// Skipback ring length: `next_power_of_two((30 + 2) * sr)`.
/// At 48 kHz this equals `2^21 = 2,097,152` frames (~16.8 MB per stereo f32 ring).
#[inline]
pub const fn skip_frames(sample_rate: u32) -> usize {
    let min_frames = (32usize).saturating_mul(sample_rate as usize);
    if min_frames <= 1 {
        return 1;
    }
    min_frames.next_power_of_two()
}

/// Command flags (`Cmd.flags`).
pub mod cmd_flags {
    pub const ASAP: u16 = 1 << 0;
    pub const CROSSFADE: u16 = 1 << 1;
}

/// Command opcodes (`Cmd.op`).
pub mod op {
    // UI -> RT ring
    pub const NOTE_ON: u16 = 1;
    pub const NOTE_OFF: u16 = 2;
    pub const ALL_GATES_OFF: u16 = 3;
    pub const PANIC: u16 = 4;
    pub const PAD_SET: u16 = 5;
    pub const TRANSPORT: u16 = 6;
    pub const TEMPO: u16 = 7;
    pub const REC_ARM: u16 = 8;
    pub const REC_STOP: u16 = 9;
    pub const QUALITY: u16 = 10;

    // Worker -> RT ring
    pub const BULK_COPY: u16 = 101;
    pub const BUFFER_DEFINE: u16 = 102;
    pub const PAD_BIND: u16 = 103;
    pub const BUFFER_RETIRE: u16 = 104;
    pub const PATTERN_COMMIT: u16 = 105;
    pub const CAPTURE: u16 = 106;

    // RT -> Worker return ring
    pub const RETIRED: u16 = 201;
    pub const BANK_FREE: u16 = 202;
    pub const STAGING_FREE: u16 = 203;
    pub const CAPTURE_DONE: u16 = 204;
    pub const ERROR: u16 = 205;
}

/// Pad playback modes stored in bits `0..2` of `PadParams.mode_choke_bus_flags`.
#[repr(u8)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum PadMode {
    OneShot = 0,
    Loop = 1,
    Gate = 2,
    Hold = 3,
}

impl PadMode {
    #[inline]
    pub const fn from_packed(packed: u32) -> Self {
        match packed & 0x3 {
            1 => Self::Loop,
            2 => Self::Gate,
            3 => Self::Hold,
            _ => Self::OneShot,
        }
    }
}

/// Recording state values reported in `Snapshot.rec_state`.
#[repr(u32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum RecStateId {
    Idle = 0,
    Armed = 1,
    Recording = 2,
}

/// Capture source selector (`CAPTURE` command).
#[repr(u32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum CaptureSource {
    Input = 0,
    Master = 1,
}

/// Transport flags in `Snapshot.transport_flags`.
pub mod transport_flags {
    pub const PLAYING: u32 = 1 << 0;
    pub const LOOPING: u32 = 1 << 1;
}

/// Error codes returned across the C ABI and `ERROR` return-ring commands.
#[repr(u32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum EngineError {
    Ok = 0,
    AbiMismatch = 1,
    InvalidHandle = 2,
    StaleGeneration = 3,
    RingFull = 4,
    QueueFull = 5,
    OutOfArena = 6,
    BufferBounds = 7,
    InvalidParam = 8,
    CaptureLapped = 9,
}

/// Live knob indices inside `[AtomicU32; MAX_PADS * KNOBS_PER_PAD]`.
pub mod knob_idx {
    pub const GAIN: usize = 0;
    pub const PAN: usize = 1;
    pub const PITCH_RATIO: usize = 2;
    pub const CUTOFF_HZ: usize = 3;
    pub const RESONANCE: usize = 4;
}

/// 64-byte aligned single-command packet: one command = one atomic edit.
#[repr(C, align(64))]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub struct Cmd {
    pub frame: u32,
    pub seq: u32,
    pub op: u16,
    pub flags: u16,
    pub pad: u16,
    pub note_id: u16,
    /// Payload words (`f32` travels via `to_bits()` / `from_bits()`).
    pub p: [u32; 12],
}

impl Default for Cmd {
    #[inline]
    fn default() -> Self {
        Self {
            frame: 0,
            seq: 0,
            op: 0,
            flags: 0,
            pad: 0,
            note_id: 0,
            p: [0; 12],
        }
    }
}

/// Generation-checked buffer handle. Wrong `gen` => ignore, never dereference.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default, Eq, PartialEq)]
pub struct Handle {
    pub slot: u16,
    pub gen: u16,
}

impl Handle {
    pub const INVALID: Self = Self { slot: u16::MAX, gen: 0 };

    #[inline]
    pub const fn pack(self) -> u32 {
        (self.slot as u32) | ((self.gen as u32) << 16)
    }

    #[inline]
    pub const fn unpack(raw: u32) -> Self {
        Self {
            slot: (raw & 0xFFFF) as u16,
            gen: (raw >> 16) as u16,
        }
    }
}

/// Unpacked `PAD_SET` parameters; RT engine clamps all positions to the bound buffer.
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct PadParams {
    pub start: u32,
    pub end: u32,
    pub loop_start: u32,
    pub loop_end: u32,
    /// Bits `0..2`: `PadMode`, bits `8..16`: choke group, bits `16..20`: bus, bits `20..24`: flags.
    pub mode_choke_bus_flags: u32,
    pub attack: f32,
    pub decay: f32,
    pub sustain: f32,
    pub release: f32,
    pub gain: f32,
    pub step_ratio: f32,
}

impl Default for PadParams {
    fn default() -> Self {
        Self {
            start: 0,
            end: 0,
            loop_start: 0,
            loop_end: 0,
            mode_choke_bus_flags: 0,
            attack: 0.001,
            decay: 0.05,
            sustain: 1.0,
            release: 0.02,
            gain: 1.0,
            step_ratio: 1.0,
        }
    }
}

impl PadParams {
    #[inline]
    pub const fn pack_mode_choke_bus_flags(mode: PadMode, choke: u8, bus: u8, flags: u8) -> u32 {
        (mode as u32 & 0x3)
            | ((choke as u32) << 8)
            | (((bus as u32) & 0xF) << 16)
            | (((flags as u32) & 0xF) << 20)
    }

    #[inline]
    pub const fn mode(&self) -> PadMode {
        PadMode::from_packed(self.mode_choke_bus_flags)
    }

    #[inline]
    pub const fn choke_group(&self) -> u8 {
        ((self.mode_choke_bus_flags >> 8) & 0xFF) as u8
    }

    #[inline]
    pub const fn bus_index(&self) -> usize {
        (((self.mode_choke_bus_flags >> 16) & 0xF) as usize) % NUM_BUSES
    }

    #[inline]
    pub fn from_cmd_payload(p: &[u32; 12]) -> Self {
        Self {
            start: p[0],
            end: p[1],
            loop_start: p[2],
            loop_end: p[3],
            mode_choke_bus_flags: p[4],
            attack: f32::from_bits(p[5]),
            decay: f32::from_bits(p[6]),
            sustain: f32::from_bits(p[7]),
            release: f32::from_bits(p[8]),
            gain: f32::from_bits(p[9]),
            step_ratio: f32::from_bits(p[10]),
        }
    }

    #[inline]
    pub fn to_cmd_payload(&self) -> [u32; 12] {
        [
            self.start,
            self.end,
            self.loop_start,
            self.loop_end,
            self.mode_choke_bus_flags,
            self.attack.to_bits(),
            self.decay.to_bits(),
            self.sustain.to_bits(),
            self.release.to_bits(),
            self.gain.to_bits(),
            self.step_ratio.to_bits(),
            0,
        ]
    }
}

/// Sequencer event stored sorted by raw tick in a double-buffered `PatternBank`.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default, Eq, PartialEq)]
pub struct SeqEvent {
    pub tick: u32,
    pub len: u16,
    pub pad: u16,
    pub velocity: u16,
    pub id: u16,
    /// Overdub guard: event only fires when `loop_index >= first_loop`.
    pub first_loop: u32,
}

/// Fixed header for a `PatternBank` shared across Worker and RT threads.
#[repr(C)]
#[derive(Copy, Clone, Debug, Default, Eq, PartialEq)]
pub struct PatternBankHeader {
    pub len_ticks: u32,
    /// Swing ratio in basis points mapped to `5000..=7500` (`0.50..=0.75`).
    pub swing: u16,
    /// Quantize step in ticks (`0` = off, `24` = 1/16, `12` = 1/32, `48` = 1/8).
    pub quantize: u16,
    pub count: u32,
    pub _reserved: u32,
}

/// RT -> UI telemetry snapshot published via 3-slot triple buffer (~60 Hz).
#[repr(C)]
#[derive(Copy, Clone, Debug)]
pub struct Snapshot {
    pub abi: u32,
    pub heartbeat: u32,
    pub frame: u32,
    pub transport_flags: u32,
    pub origin_frame: u32,
    pub origin_subtick: u32,
    pub bpm_milli: u32,
    pub loop_index: u32,
    pub rec_state: u32,
    pub rec_frames: u32,
    pub active_voices: u32,
    pub stolen: u32,
    pub late_cmds: u32,
    pub dropped_cmds: u32,
    pub pad_lit: [u32; 4],
    pub voice_pad: [u16; MAX_VOICES],
    pub voice_pos: [u32; MAX_VOICES],
}

impl Default for Snapshot {
    fn default() -> Self {
        Self {
            abi: ABI_VERSION,
            heartbeat: 0,
            frame: 0,
            transport_flags: 0,
            origin_frame: 0,
            origin_subtick: 0,
            bpm_milli: 120_000,
            loop_index: 0,
            rec_state: RecStateId::Idle as u32,
            rec_frames: 0,
            active_voices: 0,
            stolen: 0,
            late_cmds: 0,
            dropped_cmds: 0,
            pad_lit: [0; 4],
            voice_pad: [u16::MAX; MAX_VOICES],
            voice_pos: [0; MAX_VOICES],
        }
    }
}

/// Cache-line separated SPSC ring head/tail indices (64 bytes apart).
#[repr(C, align(64))]
#[derive(Copy, Clone, Debug, Default)]
pub struct CachePaddedU32 {
    pub value: u32,
}

#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct SpscRingHeader {
    pub head: CachePaddedU32,
    pub tail: CachePaddedU32,
}

/// Helper verifying whether `slot_index` is valid for a buffer table.
#[inline]
pub const fn is_valid_buffer_slot(slot: u16) -> bool {
    (slot as usize) < MAX_BUFFERS
}

/// Helper verifying whether `pad_index` is valid.
#[inline]
pub const fn is_valid_pad_index(pad: u16) -> bool {
    (pad as usize) < MAX_PADS
}

// Compile-time ABI layout invariants enforced on every target.
const _: () = assert!(core::mem::size_of::<Cmd>() == 64);
const _: () = assert!(core::mem::align_of::<Cmd>() == 64);
const _: () = assert!(core::mem::size_of::<Handle>() == 4);
const _: () = assert!(core::mem::size_of::<SeqEvent>() == 16);
const _: () = assert!(core::mem::size_of::<PatternBankHeader>() == 16);
const _: () = assert!(core::mem::size_of::<Snapshot>() == 456);
const _: () = assert!(core::mem::size_of::<SpscRingHeader>() == 128);
const _: () = assert!(RING_SLOTS.is_power_of_two());
const _: () = assert!(skip_frames(48_000) == (1usize << 21));

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn abi_layout_and_constants() {
        assert_eq!(ABI_VERSION, 1);
        assert_eq!(core::mem::size_of::<Cmd>(), 64);
        assert_eq!(core::mem::align_of::<Cmd>(), 64);
        assert_eq!(core::mem::size_of::<Handle>(), 4);
        assert_eq!(core::mem::size_of::<SeqEvent>(), 16);
        assert_eq!(core::mem::size_of::<Snapshot>(), 456);
        assert_eq!(declick_frames(48_000), 144);
        assert_eq!(skip_frames(48_000), 1 << 21);
        let h = Handle { slot: 17, gen: 42 };
        assert_eq!(Handle::unpack(h.pack()), h);
    }

    #[test]
    fn pad_params_round_trip() {
        let p = PadParams {
            start: 100,
            end: 4000,
            loop_start: 500,
            loop_end: 3500,
            mode_choke_bus_flags: PadParams::pack_mode_choke_bus_flags(PadMode::Loop, 3, 2, 1),
            attack: 0.01,
            decay: 0.2,
            sustain: 0.8,
            release: 0.15,
            gain: 0.75,
            step_ratio: 1.5,
        };
        let decoded = PadParams::from_cmd_payload(&p.to_cmd_payload());
        assert_eq!(decoded.start, 100);
        assert_eq!(decoded.end, 4000);
        assert_eq!(decoded.mode(), PadMode::Loop);
        assert_eq!(decoded.choke_group(), 3);
        assert_eq!(decoded.bus_index(), 2);
        let diff = decoded.step_ratio - 1.5;
        assert!(diff > -1e-6 && diff < 1e-6);
    }

    #[test]
    fn ts_offset_table_matches_repr_c() {
        assert_eq!(ts_offsets::CMD_OP_OFFSET, 8);
        assert_eq!(ts_offsets::CMD_PAYLOAD_OFFSET, 16);
        assert_eq!(ts_offsets::SNAPSHOT_PAD_LIT_OFFSET, 56);
        assert_eq!(ts_offsets::SNAPSHOT_VOICE_PAD_OFFSET, 72);
        assert_eq!(ts_offsets::SNAPSHOT_VOICE_POS_OFFSET, 200);
    }
}
