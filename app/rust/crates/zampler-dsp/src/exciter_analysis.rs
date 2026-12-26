//! Non-realtime spectral analysis for the Exciter popup and band detection.
//!
//! Runs on the telemetry side, never on the audio thread. No external crates.
//!
//! - `magnitude_spectrum`: Hann-windowed radix-2 FFT, returns linear magnitudes
//!   for bins 0..=N/2.
//! - `suggest_crossovers`: heuristic that picks low/high cut frequencies so the
//!   three bands each hold roughly one third of the spectral energy.

use std::f32::consts::PI;

#[derive(Debug, Clone, Copy, PartialEq)]
pub enum AnalysisError {
    /// FFT length must be a power of two and at least 4.
    InvalidLength,
    /// Output buffer must hold N/2 + 1 bins.
    OutputTooSmall,
}

/// Magnitude spectrum of `samples` (length must be a power of two).
/// Writes `N/2 + 1` linear magnitudes into `out`.
pub fn magnitude_spectrum(samples: &[f32], out: &mut [f32]) -> Result<(), AnalysisError> {
    let n = samples.len();
    if n < 4 || !n.is_power_of_two() {
        return Err(AnalysisError::InvalidLength);
    }
    let bins = n / 2 + 1;
    if out.len() < bins {
        return Err(AnalysisError::OutputTooSmall);
    }

    // Hann window into complex buffers.
    let mut re = vec![0.0f32; n];
    let mut im = vec![0.0f32; n];
    for i in 0..n {
        let w = 0.5 * (1.0 - (2.0 * PI * i as f32 / (n as f32 - 1.0)).cos());
        re[i] = samples[i] * w;
    }

    fft_in_place(&mut re, &mut im);

    // Scale so a full-scale sine reads roughly 1.0 at its bin.
    let scale = 2.0 / n as f32;
    for k in 0..bins {
        out[k] = (re[k] * re[k] + im[k] * im[k]).sqrt() * scale;
    }
    Ok(())
}

/// In-place iterative radix-2 Cooley-Tukey FFT. `re.len()` must be a power of two.
fn fft_in_place(re: &mut [f32], im: &mut [f32]) {
    let n = re.len();

    // Bit-reversal permutation.
    let mut j = 0usize;
    for i in 1..n {
        let mut bit = n >> 1;
        while j & bit != 0 {
            j ^= bit;
            bit >>= 1;
        }
        j |= bit;
        if i < j {
            re.swap(i, j);
            im.swap(i, j);
        }
    }

    let mut len = 2;
    while len <= n {
        let ang = -2.0 * PI / len as f32;
        let (wlen_im, wlen_re) = ang.sin_cos();
        for start in (0..n).step_by(len) {
            let mut w_re = 1.0f32;
            let mut w_im = 0.0f32;
            for k in 0..len / 2 {
                let a = start + k;
                let b = start + k + len / 2;
                let t_re = re[b] * w_re - im[b] * w_im;
                let t_im = re[b] * w_im + im[b] * w_re;
                re[b] = re[a] - t_re;
                im[b] = im[a] - t_im;
                re[a] += t_re;
                im[a] += t_im;
                let next_re = w_re * wlen_re - w_im * wlen_im;
                w_im = w_re * wlen_im + w_im * wlen_re;
                w_re = next_re;
            }
        }
        len <<= 1;
    }
}

/// Heuristic crossover suggestion. Returns `(low_hz, high_hz)`.
///
/// Walks the magnitude spectrum (energy = mag^2) and places the low cut where
/// cumulative energy reaches 1/3, and the high cut at 2/3. Results are clamped
/// to 80..800 Hz (low) and 1000..8000 Hz (high) so the bands stay musical.
pub fn suggest_crossovers(mag: &[f32], sample_rate: f32) -> Result<(f32, f32), AnalysisError> {
    if mag.len() < 2 {
        return Err(AnalysisError::InvalidLength);
    }
    let n_bins = mag.len();
    let bin_hz = sample_rate / (2.0 * (n_bins - 1) as f32);

    let total: f32 = mag.iter().map(|m| m * m).sum();
    if total <= 0.0 {
        return Ok((200.0, 2000.0)); // silence: keep the default split
    }

    let mut acc = 0.0f32;
    let mut low_bin = 0usize;
    let mut high_bin = n_bins - 1;
    let mut found_low = false;
    for (k, m) in mag.iter().enumerate() {
        acc += m * m;
        if !found_low && acc >= total / 3.0 {
            low_bin = k;
            found_low = true;
        }
        if acc >= 2.0 * total / 3.0 {
            high_bin = k;
            break;
        }
    }

    let low = (low_bin as f32 * bin_hz).clamp(80.0, 800.0);
    let high = (high_bin as f32 * bin_hz).clamp(1000.0, 8000.0);
    Ok((low, high))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sine(freq: f32, sr: f32, n: usize) -> Vec<f32> {
        (0..n).map(|i| (2.0 * PI * freq * i as f32 / sr).sin()).collect()
    }

    #[test]
    fn rejects_non_power_of_two() {
        let mut out = vec![0.0f32; 8];
        assert_eq!(magnitude_spectrum(&[0.0; 6], &mut out), Err(AnalysisError::InvalidLength));
    }

    #[test]
    fn rejects_small_output() {
        let mut out = vec![0.0f32; 3];
        assert_eq!(magnitude_spectrum(&[0.0; 8], &mut out), Err(AnalysisError::OutputTooSmall));
    }

    #[test]
    fn sine_peaks_at_its_bin() {
        let sr = 48_000.0;
        let n = 4096;
        let freq = 1000.0;
        let mut out = vec![0.0f32; n / 2 + 1];
        magnitude_spectrum(&sine(freq, sr, n), &mut out).unwrap();
        let (peak_bin, _) = out
            .iter()
            .enumerate()
            .fold((0, 0.0f32), |acc, (k, &m)| if m > acc.1 { (k, m) } else { acc });
        let peak_hz = peak_bin as f32 * sr / n as f32;
        assert!((peak_hz - freq).abs() < sr / n as f32 * 1.5, "peak at {peak_hz} Hz");
    }

    #[test]
    fn silence_returns_default_split() {
        let mut out = vec![0.0f32; 129];
        magnitude_spectrum(&[0.0; 256], &mut out).unwrap();
        assert_eq!(suggest_crossovers(&out, 48_000.0), Ok((200.0, 2000.0)));
    }

    #[test]
    fn suggestions_stay_inside_clamp_ranges() {
        let sr = 48_000.0;
        let n = 4096;
        for &f in &[40.0f32, 300.0, 5000.0, 16_000.0] {
            let mut out = vec![0.0f32; n / 2 + 1];
            magnitude_spectrum(&sine(f, sr, n), &mut out).unwrap();
            let (lo, hi) = suggest_crossovers(&out, sr).unwrap();
            assert!((80.0..=800.0).contains(&lo), "low {lo} for {f} Hz");
            assert!((1000.0..=8000.0).contains(&hi), "high {hi} for {f} Hz");
            assert!(lo < hi);
        }
    }
}
