pub mod error;
pub mod export;
pub mod ffi;
pub mod mixdown;
pub mod plugins;
pub mod spatial_pan;

pub use error::{validate_audio_config, DspError};
pub use export::{write_wav_file, ExportFormat};
pub use mixdown::{MixdownConfig, OfflineMixdownState};
pub use plugins::{
    KarburatorParams, MixerPluginType, PuncherParams, RtPluginParams, SaturationMode,
    SoftClipProcessor, TransientStereoParams, TransportUiState, MAX_MIXER_SLOT_PARAMS,
};
pub use spatial_pan::{
    SpatialPan3dState, SpatialPanBank, SpatialPanChannelAtomics, SpatialPanParams,
    NUM_SPATIAL_CHANNELS,
};

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn validates_sample_rate_and_channels() {
        assert_eq!(validate_audio_config(48_000, 2), Ok(()));
        assert_eq!(validate_audio_config(1_000, 2), Err(DspError::InvalidSampleRate));
        assert_eq!(validate_audio_config(48_000, 6), Err(DspError::InvalidChannels));
    }

    #[test]
    fn mixdown_supports_cancellation_and_normalization() {
        let st = OfflineMixdownState::new();
        let mut buf = vec![0.25f32, -0.25, 0.5, -0.5];
        let cfg = MixdownConfig {
            apply_master_clip: 0,
            normalize: 1,
            master_ceiling_norm: 0.9,
            ..Default::default()
        };
        let peak = st.process_master_bus(&mut buf, &cfg).unwrap();
        assert!((peak - 0.9).abs() < 1e-4);
        assert!((st.progress() - 1.0).abs() < 1e-4);

        st.request_cancel();
        assert_eq!(st.process_master_bus(&mut buf, &cfg), Err(DspError::Cancelled));
    }
}
