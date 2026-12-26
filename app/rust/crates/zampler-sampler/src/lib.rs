pub mod editor;
pub mod ffi;
pub mod slot_mmap;
pub mod stretch;
pub mod waveform;
pub mod zones;

pub use slot_mmap::{
    Cmd, PinnedRegion, Retire, SlotError, SlotHandle, SlotPipeline, SlotRegistry,
    SLOT_CMD_STOP, SLOT_CMD_SWAP, SLOT_CMD_TRIGGER, SLOT_FLAG_MMAP, SLOT_FLAG_VALID,
};
pub use stretch::{plan_stretch, suggest_stretch_beats, SmartStretchMode, StretchPlan};
pub use waveform::{compute_abs_peaks, compute_mip_level, PeakPair, MIP_BLOCK_SIZES, PEAK_MIP_LEVELS};
pub use zones::{
    detect_transient_slices, slice_equal_divisions, PadZoneMap, SamplerZone, SliceMarker,
    MAX_SLICES_PER_SAMPLE, MAX_ZONES_PER_PAD,
};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn zone_lookup_and_slice_equal_work_without_alloc() {
        let mut map = PadZoneMap::new();
        assert!(map.push_zone(SamplerZone {
            pad_index: 0,
            root_note: 60,
            low_note: 48,
            high_note: 72,
            low_vel: 1,
            high_vel: 127,
            start_frame: 0,
            end_frame: 24_000,
            gain: 1.0,
            ..Default::default()
        }));
        assert!(map.find_zone(60, 100).is_some());
        assert!(map.find_zone(36, 100).is_none());

        let mut slices = [SliceMarker::default(); 8];
        let count = slice_equal_divisions(48_000, 4, &mut slices);
        assert_eq!(count, 4);
        assert_eq!(slices[1].frame, 12_000);
    }

    #[test]
    fn stretch_plan_matches_resample_and_lock_pitch_modes() {
        let p_res = plan_stretch(SmartStretchMode::Resample, 48_000, 48_000.0, 48_000.0, 120.0, 4.0, 12.0);
        assert_eq!(p_res.preserve_pitch, 0);
        assert!(p_res.playback_rate > 0.9);
        let p_str = plan_stretch(SmartStretchMode::Stretch, 48_000, 48_000.0, 48_000.0, 120.0, 4.0, 12.0);
        assert_eq!(p_str.preserve_pitch, 1);
        assert!(p_str.grain_size_frames >= 512.0);
    }
}
