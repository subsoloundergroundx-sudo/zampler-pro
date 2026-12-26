pub mod camera;
pub mod ffi;
pub mod layout_settings;
pub mod pattern_song;
pub mod snapshot;
pub mod transport;
pub mod types;

pub use camera::{
    select_lod_tier, CameraSnapshot, DoubleBufferedCamera, GestureAccumulator, LOD_DETAIL,
    LOD_MACRO, LOD_MID,
};
pub use layout_settings::{LayoutEditorState, ModularPanelId, ModularPanelSpec};
pub use pattern_song::{PatternSlotState, SongStructureState, TimelineMetadata};
pub use snapshot::{DefaultCommandRing, DoubleBufferedTransport, SpscCommandRing};
pub use transport::{TimingConfig, TransportController, TransportSnapshot, TransportState};
pub use types::{
    evaluate_automation_clip, AutomationClip, AutomationPoint, AutomationTargetType, CommandType,
    ControlError, PlayMode, RtCommand, TimelinePatternClip, TimelineSlotNote,
};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn spsc_ring_is_fifo_and_bounded() {
        let ring: SpscCommandRing<4> = SpscCommandRing::new();
        for i in 0..4u8 {
            assert!(ring.push(RtCommand { pad_index: i, ..Default::default() }));
        }
        assert!(!ring.push(RtCommand { pad_index: 99, ..Default::default() }));
        for i in 0..4u8 {
            assert_eq!(ring.pop().unwrap().pad_index, i);
        }
        assert!(ring.pop().is_none());
    }

    #[test]
    fn transport_clock_advances_and_loops() {
        let mut t = TransportController::new(TimingConfig {
            sample_rate_hz: 48_000,
            song_mode: 1,
            loop_enabled: 1,
            loop_start_beat: 0.0,
            loop_end_beat: 4.0,
            ..Default::default()
        });
        t.set_bpm(120.0);
        t.play();
        let ticks = t.advance_frames(48_000); // 1 sec @ 120 BPM = 2 beats = 16 32nd-ticks
        assert_eq!(ticks, 16);
        assert!((t.beat_pos() - 2.0).abs() < 1e-4);
        t.advance_frames(48_000); // wraps at beat 4 -> 0
        assert!(t.beat_pos() < 0.05);
    }

    #[test]
    fn make_unique_clones_independently() {
        let mut song = SongStructureState::new();
        let notes = [TimelineSlotNote { pad: 3, tick: 4, velocity: 0.8, ..Default::default() }];
        assert_eq!(song.replace_pattern_notes(0, 32, &notes), ControlError::Ok);
        assert_eq!(song.make_pattern_unique(0, 5), ControlError::Ok);
        assert_eq!(song.patterns[5].length_steps, 32);
        assert_eq!(song.patterns[5].note_count, 1);
        assert_eq!(song.patterns[5].notes[0].pad, 3);
    }

    #[test]
    fn pattern_exclusive_automation_wraps_and_isolates_from_song_mode() {
        let mut clip = AutomationClip {
            active: 1,
            mute: 0,
            pattern_index: 2,
            start_beat: 0.0,
            length_beats: 4.0,
            min_val: -12.0,
            max_val: 12.0,
            point_count: 2,
            ..Default::default()
        };
        clip.points[0] = AutomationPoint { beat_offset: 0.0, value_norm: 0.0 };
        clip.points[1] = AutomationPoint { beat_offset: 4.0, value_norm: 1.0 };

        // Ignored in Song Mode and on other patterns
        assert!(evaluate_automation_clip(&clip, 2.0, true, 2, 4.0).is_none());
        assert!(evaluate_automation_clip(&clip, 2.0, false, 0, 4.0).is_none());
        // Midpoint evaluates to 0.0 semitones on pattern 2 and wraps at 6.0 -> 2.0
        let v1 = evaluate_automation_clip(&clip, 2.0, false, 2, 4.0).unwrap();
        let v2 = evaluate_automation_clip(&clip, 6.0, false, 2, 4.0).unwrap();
        assert!(v1.abs() < 1e-4);
        assert!(v2.abs() < 1e-4);
    }

    #[test]
    fn camera_double_buffer_publishes_and_selects_lod() {
        let cam = DoubleBufferedCamera::new();
        let snap = CameraSnapshot {
            zoom_x: 96.0,
            lod_tier: select_lod_tier(96.0, false),
            seq: 7,
            ..Default::default()
        };
        cam.publish(snap);
        let latest = cam.read_latest();
        assert_eq!(latest.seq, 7);
        assert_eq!(latest.lod_tier, LOD_DETAIL);
    }
}
