//! Compile-time struct field offsets computed via `core::mem::offset_of!`
//! (requires Rust 1.77+) for generating TypeScript / JS TypedArray views.

use core::mem::offset_of;

use crate::{Cmd, Handle, PatternBankHeader, SeqEvent, Snapshot, SpscRingHeader};

pub const CMD_SIZE: usize = core::mem::size_of::<Cmd>();
pub const CMD_FRAME_OFFSET: usize = offset_of!(Cmd, frame);
pub const CMD_SEQ_OFFSET: usize = offset_of!(Cmd, seq);
pub const CMD_OP_OFFSET: usize = offset_of!(Cmd, op);
pub const CMD_FLAGS_OFFSET: usize = offset_of!(Cmd, flags);
pub const CMD_PAD_OFFSET: usize = offset_of!(Cmd, pad);
pub const CMD_NOTE_ID_OFFSET: usize = offset_of!(Cmd, note_id);
pub const CMD_PAYLOAD_OFFSET: usize = offset_of!(Cmd, p);

pub const HANDLE_SLOT_OFFSET: usize = offset_of!(Handle, slot);
pub const HANDLE_GEN_OFFSET: usize = offset_of!(Handle, gen);

pub const SEQ_EVENT_SIZE: usize = core::mem::size_of::<SeqEvent>();
pub const SEQ_EVENT_TICK_OFFSET: usize = offset_of!(SeqEvent, tick);
pub const SEQ_EVENT_LEN_OFFSET: usize = offset_of!(SeqEvent, len);
pub const SEQ_EVENT_PAD_OFFSET: usize = offset_of!(SeqEvent, pad);
pub const SEQ_EVENT_VELOCITY_OFFSET: usize = offset_of!(SeqEvent, velocity);
pub const SEQ_EVENT_ID_OFFSET: usize = offset_of!(SeqEvent, id);
pub const SEQ_EVENT_FIRST_LOOP_OFFSET: usize = offset_of!(SeqEvent, first_loop);

pub const BANK_HEADER_SIZE: usize = core::mem::size_of::<PatternBankHeader>();
pub const BANK_LEN_TICKS_OFFSET: usize = offset_of!(PatternBankHeader, len_ticks);
pub const BANK_SWING_OFFSET: usize = offset_of!(PatternBankHeader, swing);
pub const BANK_QUANTIZE_OFFSET: usize = offset_of!(PatternBankHeader, quantize);
pub const BANK_COUNT_OFFSET: usize = offset_of!(PatternBankHeader, count);

pub const SNAPSHOT_SIZE: usize = core::mem::size_of::<Snapshot>();
pub const SNAPSHOT_ABI_OFFSET: usize = offset_of!(Snapshot, abi);
pub const SNAPSHOT_HEARTBEAT_OFFSET: usize = offset_of!(Snapshot, heartbeat);
pub const SNAPSHOT_FRAME_OFFSET: usize = offset_of!(Snapshot, frame);
pub const SNAPSHOT_TRANSPORT_FLAGS_OFFSET: usize = offset_of!(Snapshot, transport_flags);
pub const SNAPSHOT_ORIGIN_FRAME_OFFSET: usize = offset_of!(Snapshot, origin_frame);
pub const SNAPSHOT_ORIGIN_SUBTICK_OFFSET: usize = offset_of!(Snapshot, origin_subtick);
pub const SNAPSHOT_BPM_MILLI_OFFSET: usize = offset_of!(Snapshot, bpm_milli);
pub const SNAPSHOT_LOOP_INDEX_OFFSET: usize = offset_of!(Snapshot, loop_index);
pub const SNAPSHOT_REC_STATE_OFFSET: usize = offset_of!(Snapshot, rec_state);
pub const SNAPSHOT_REC_FRAMES_OFFSET: usize = offset_of!(Snapshot, rec_frames);
pub const SNAPSHOT_ACTIVE_VOICES_OFFSET: usize = offset_of!(Snapshot, active_voices);
pub const SNAPSHOT_STOLEN_OFFSET: usize = offset_of!(Snapshot, stolen);
pub const SNAPSHOT_LATE_CMDS_OFFSET: usize = offset_of!(Snapshot, late_cmds);
pub const SNAPSHOT_DROPPED_CMDS_OFFSET: usize = offset_of!(Snapshot, dropped_cmds);
pub const SNAPSHOT_PAD_LIT_OFFSET: usize = offset_of!(Snapshot, pad_lit);
pub const SNAPSHOT_VOICE_PAD_OFFSET: usize = offset_of!(Snapshot, voice_pad);
pub const SNAPSHOT_VOICE_POS_OFFSET: usize = offset_of!(Snapshot, voice_pos);

pub const RING_HEADER_SIZE: usize = core::mem::size_of::<SpscRingHeader>();
pub const RING_HEAD_OFFSET: usize = offset_of!(SpscRingHeader, head);
pub const RING_TAIL_OFFSET: usize = offset_of!(SpscRingHeader, tail);

/// Emits TypeScript offset constants directly into a caller-provided buffer (no_std friendly).
/// Intended to be invoked by a native build script / CLI generator (Step 2).
pub const TS_OFFSET_SCHEMA: &[(&str, usize)] = &[
    ("ABI_VERSION", crate::ABI_VERSION as usize),
    ("CMD_SIZE", CMD_SIZE),
    ("CMD_FRAME_OFFSET", CMD_FRAME_OFFSET),
    ("CMD_SEQ_OFFSET", CMD_SEQ_OFFSET),
    ("CMD_OP_OFFSET", CMD_OP_OFFSET),
    ("CMD_FLAGS_OFFSET", CMD_FLAGS_OFFSET),
    ("CMD_PAD_OFFSET", CMD_PAD_OFFSET),
    ("CMD_NOTE_ID_OFFSET", CMD_NOTE_ID_OFFSET),
    ("CMD_PAYLOAD_OFFSET", CMD_PAYLOAD_OFFSET),
    ("SNAPSHOT_SIZE", SNAPSHOT_SIZE),
    ("SNAPSHOT_ABI_OFFSET", SNAPSHOT_ABI_OFFSET),
    ("SNAPSHOT_HEARTBEAT_OFFSET", SNAPSHOT_HEARTBEAT_OFFSET),
    ("SNAPSHOT_FRAME_OFFSET", SNAPSHOT_FRAME_OFFSET),
    ("SNAPSHOT_TRANSPORT_FLAGS_OFFSET", SNAPSHOT_TRANSPORT_FLAGS_OFFSET),
    ("SNAPSHOT_ORIGIN_FRAME_OFFSET", SNAPSHOT_ORIGIN_FRAME_OFFSET),
    ("SNAPSHOT_ORIGIN_SUBTICK_OFFSET", SNAPSHOT_ORIGIN_SUBTICK_OFFSET),
    ("SNAPSHOT_BPM_MILLI_OFFSET", SNAPSHOT_BPM_MILLI_OFFSET),
    ("SNAPSHOT_LOOP_INDEX_OFFSET", SNAPSHOT_LOOP_INDEX_OFFSET),
    ("SNAPSHOT_REC_STATE_OFFSET", SNAPSHOT_REC_STATE_OFFSET),
    ("SNAPSHOT_REC_FRAMES_OFFSET", SNAPSHOT_REC_FRAMES_OFFSET),
    ("SNAPSHOT_ACTIVE_VOICES_OFFSET", SNAPSHOT_ACTIVE_VOICES_OFFSET),
    ("SNAPSHOT_STOLEN_OFFSET", SNAPSHOT_STOLEN_OFFSET),
    ("SNAPSHOT_LATE_CMDS_OFFSET", SNAPSHOT_LATE_CMDS_OFFSET),
    ("SNAPSHOT_DROPPED_CMDS_OFFSET", SNAPSHOT_DROPPED_CMDS_OFFSET),
    ("SNAPSHOT_PAD_LIT_OFFSET", SNAPSHOT_PAD_LIT_OFFSET),
    ("SNAPSHOT_VOICE_PAD_OFFSET", SNAPSHOT_VOICE_PAD_OFFSET),
    ("SNAPSHOT_VOICE_POS_OFFSET", SNAPSHOT_VOICE_POS_OFFSET),
    ("RING_HEAD_OFFSET", RING_HEAD_OFFSET),
    ("RING_TAIL_OFFSET", RING_TAIL_OFFSET),
];
