//! Explicit error codes and strict sample-rate / channel validation across FFI boundaries.

#[repr(i32)]
#[derive(Copy, Clone, Debug, Eq, PartialEq)]
pub enum DspError {
    Ok = 0,
    NullPointer = -1,
    InvalidSampleRate = -2,
    InvalidChannels = -3,
    InvalidFormat = -4,
    InvalidParamIndex = -5,
    InvalidPluginType = -6,
    BufferTooSmall = -7,
    Cancelled = -8,
    IoError = -9,
}

pub fn validate_audio_config(sample_rate_hz: u32, channels: u32) -> Result<(), DspError> {
    if !(8_000..=192_000).contains(&sample_rate_hz) {
        return Err(DspError::InvalidSampleRate);
    }
    if channels != 1 && channels != 2 {
        return Err(DspError::InvalidChannels);
    }
    Ok(())
}
