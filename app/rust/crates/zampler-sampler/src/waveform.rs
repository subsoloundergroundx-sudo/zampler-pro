//! Multi-resolution waveform peak/mipmap cache using caller-owned reusable buffers
//! so zoomed Timeline & Sample Editor renders never allocate or re-scan raw PCM.

pub const PEAK_MIP_LEVELS: usize = 4; // e.g., 64, 256, 1024, 4096 frames per bin
pub const MIP_BLOCK_SIZES: [usize; PEAK_MIP_LEVELS] = [64, 256, 1024, 4096];

#[repr(C)]
#[derive(Copy, Clone, Debug, Default)]
pub struct PeakPair {
    pub min: f32,
    pub max: f32,
}

/// Computes flat absolute peak envelope into a reusable `out_peaks` slice (matches JNI `getWaveformPeaks`).
pub fn compute_abs_peaks(left: &[f32], right: &[f32], out_peaks: &mut [f32]) -> usize {
    let total = left.len().min(right.len());
    let num_pts = out_peaks.len();
    if total == 0 || num_pts == 0 {
        return 0;
    }
    let frames_per_pt = total as f64 / num_pts as f64;
    for (i, dst) in out_peaks.iter_mut().enumerate() {
        let start = ((i as f64) * frames_per_pt) as usize;
        let end = (((i + 1) as f64) * frames_per_pt).ceil() as usize;
        let clamped_end = end.min(total).max(start + 1).min(total);
        let mut peak = 0.0f32;
        for f in start..clamped_end {
            let v = left[f].abs().max(right[f].abs());
            if v > peak {
                peak = v;
            }
        }
        *dst = peak.min(1.0);
    }
    num_pts
}

/// Computes signed min/max mip level directly into a reusable caller buffer.
pub fn compute_mip_level(
    mono: &[f32],
    mip_level: usize,
    out_bins: &mut [PeakPair],
) -> usize {
    if mono.is_empty() || out_bins.is_empty() || mip_level >= PEAK_MIP_LEVELS {
        return 0;
    }
    let block = MIP_BLOCK_SIZES[mip_level];
    let total_bins = (mono.len() + block - 1) / block;
    let count = total_bins.min(out_bins.len());
    for (b, dst) in out_bins.iter_mut().take(count).enumerate() {
        let start = b * block;
        let end = (start + block).min(mono.len());
        let mut lo = f32::MAX;
        let mut hi = f32::MIN;
        for &s in &mono[start..end] {
            if s < lo { lo = s; }
            if s > hi { hi = s; }
        }
        *dst = PeakPair { min: lo, max: hi };
    }
    count
}

/// Computes packed `[64, 256, 1024]` flat absolute peak buckets (1344 floats total)
/// into a caller-owned slice with zero heap allocations.
pub fn compute_consolidate_mipmap_1344(
    left: &[f32],
    right: &[f32],
    out_1344: &mut [f32],
) -> bool {
    if out_1344.len() < 64 + 256 + 1024 {
        return false;
    }
    if left.is_empty() || right.is_empty() {
        return false;
    }
    compute_abs_peaks(left, right, &mut out_1344[0..64]);
    compute_abs_peaks(left, right, &mut out_1344[64..320]);
    compute_abs_peaks(left, right, &mut out_1344[320..1344]);
    true
}
