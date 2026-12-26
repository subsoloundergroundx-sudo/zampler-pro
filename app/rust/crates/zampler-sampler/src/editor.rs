//! In-place, allocation-free sample editor operations mirroring `engine.cpp`
//! (`normalize`, `reverse`, `fade`, `findZeroCrossing`) and `ProjectModel.kt` flags
//! (`removeDcOffset`, `reversePolarity`, `swapStereo`).

pub fn find_zero_crossing(samples: &[f32], target_frame: i32, search_radius: i32) -> i32 {
    if samples.is_empty() {
        return 0;
    }
    let len = samples.len() as i32;
    let center = target_frame.clamp(0, len - 1);
    let radius = search_radius.max(0);
    let start = (center - radius).max(1);
    let end = (center + radius).min(len - 1);

    let mut best_idx = center;
    let mut best_dist = i32::MAX;
    let mut prev = samples[(start - 1) as usize];
    for i in start..=end {
        let cur = samples[i as usize];
        let crossed = (prev <= 0.0 && cur >= 0.0) || (prev >= 0.0 && cur <= 0.0);
        if crossed {
            let d = (i - center).abs();
            if d < best_dist {
                best_dist = d;
                best_idx = i;
                if d == 0 {
                    break;
                }
            }
        }
        prev = cur;
    }
    best_idx
}

pub fn normalize_stereo_in_place(left: &mut [f32], right: &mut [f32], target_peak: f32) -> f32 {
    let n = left.len().min(right.len());
    if n == 0 {
        return 1.0;
    }
    let mut peak = 0.0f32;
    for i in 0..n {
        peak = peak.max(left[i].abs()).max(right[i].abs());
    }
    if peak < 1e-6 {
        return 1.0;
    }
    let gain = target_peak.clamp(0.05, 1.0) / peak;
    for i in 0..n {
        left[i] *= gain;
        right[i] *= gain;
    }
    gain
}

pub fn reverse_stereo_in_place(left: &mut [f32], right: &mut [f32]) {
    let n = left.len().min(right.len());
    left[..n].reverse();
    right[..n].reverse();
}

pub fn apply_fade_in_place(left: &mut [f32], right: &mut [f32], is_fade_in: bool, fade_frames: usize) {
    let n = left.len().min(right.len());
    let f = fade_frames.min(n);
    if f <= 1 {
        return;
    }
    let inv = 1.0 / (f - 1) as f32;
    if is_fade_in {
        for i in 0..f {
            // Smooth equal-power quarter-sine curve to eliminate clicks
            let g = (i as f32 * inv * core::f32::consts::FRAC_PI_2).sin();
            left[i] *= g;
            right[i] *= g;
        }
    } else {
        let start = n - f;
        for i in 0..f {
            let g = (1.0 - (i as f32 * inv)).max(0.0);
            let env = (g * core::f32::consts::FRAC_PI_2).sin();
            left[start + i] *= env;
            right[start + i] *= env;
        }
    }
}

pub fn remove_dc_offset_in_place(left: &mut [f32], right: &mut [f32]) {
    let n = left.len().min(right.len());
    if n == 0 {
        return;
    }
    let mut sum_l = 0.0f64;
    let mut sum_r = 0.0f64;
    for i in 0..n {
        sum_l += left[i] as f64;
        sum_r += right[i] as f64;
    }
    let dc_l = (sum_l / n as f64) as f32;
    let dc_r = (sum_r / n as f64) as f32;
    for i in 0..n {
        left[i] -= dc_l;
        right[i] -= dc_r;
    }
}

pub fn reverse_polarity_in_place(left: &mut [f32], right: &mut [f32]) {
    let n = left.len().min(right.len());
    for i in 0..n {
        left[i] = -left[i];
        right[i] = -right[i];
    }
}

pub fn swap_stereo_in_place(left: &mut [f32], right: &mut [f32]) {
    let n = left.len().min(right.len());
    for i in 0..n {
        core::mem::swap(&mut left[i], &mut right[i]);
    }
}
