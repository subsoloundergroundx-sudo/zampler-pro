#pragma once

#include <cmath>
#include <cstdint>
#include <cstring>

#if defined(__ARM_NEON) || defined(__ARM_NEON__)
#include <arm_neon.h>
#define ZAMPLER_HAS_NEON 1
#else
#define ZAMPLER_HAS_NEON 0
#endif

/**
 * ARM NEON / SIMD accelerated mixing & buffer helpers with portable scalar fallback.
 * Designed for zero-allocation hot paths inside the real-time Oboe audio callback.
 */
namespace simd {

inline void clearBuffer(float* dst, int32_t sampleCount) noexcept {
#if ZAMPLER_HAS_NEON
    const float32x4_t zero = vdupq_n_f32(0.0f);
    int32_t i = 0;
    for (; i + 4 <= sampleCount; i += 4) {
        vst1q_f32(dst + i, zero);
    }
    for (; i < sampleCount; ++i) {
        dst[i] = 0.0f;
    }
#else
    if (sampleCount > 0) {
        std::memset(dst, 0, static_cast<size_t>(sampleCount) * sizeof(float));
    }
#endif
}

inline void mixAdd(float* __restrict dst, const float* __restrict src, int32_t sampleCount) noexcept {
#if ZAMPLER_HAS_NEON
    int32_t i = 0;
    for (; i + 8 <= sampleCount; i += 8) {
        float32x4_t d0 = vld1q_f32(dst + i);
        float32x4_t s0 = vld1q_f32(src + i);
        float32x4_t d1 = vld1q_f32(dst + i + 4);
        float32x4_t s1 = vld1q_f32(src + i + 4);
        vst1q_f32(dst + i, vaddq_f32(d0, s0));
        vst1q_f32(dst + i + 4, vaddq_f32(d1, s1));
    }
    for (; i + 4 <= sampleCount; i += 4) {
        vst1q_f32(dst + i, vaddq_f32(vld1q_f32(dst + i), vld1q_f32(src + i)));
    }
    for (; i < sampleCount; ++i) {
        dst[i] += src[i];
    }
#else
    for (int32_t i = 0; i < sampleCount; ++i) {
        dst[i] += src[i];
    }
#endif
}

/**
 * Vectorized interleaved stereo gain + sum + peak tracker.
 * Used when mixer channel gain has converged to target (eliminating per-sample branching).
 */
inline void mixScaleAddStereo(
    float* __restrict dst,
    const float* __restrict src,
    int32_t frames,
    float gainL,
    float gainR,
    float& outPeakL,
    float& outPeakR
) noexcept {
    float pL = outPeakL;
    float pR = outPeakR;
#if ZAMPLER_HAS_NEON
    const float gArr[4] = { gainL, gainR, gainL, gainR };
    const float32x4_t vGain = vld1q_f32(gArr);
    float32x4_t vPeak = vdupq_n_f32(0.0f);
    int32_t f = 0;
    for (; f + 2 <= frames; f += 2) {
        const int32_t idx = f * 2;
        float32x4_t s = vld1q_f32(src + idx);
        float32x4_t scaled = vmulq_f32(s, vGain);
        float32x4_t d = vld1q_f32(dst + idx);
        vst1q_f32(dst + idx, vaddq_f32(d, scaled));
        vPeak = vmaxq_f32(vPeak, vabsq_f32(scaled));
    }
    float pk[4];
    vst1q_f32(pk, vPeak);
    if (pk[0] > pL) pL = pk[0];
    if (pk[2] > pL) pL = pk[2];
    if (pk[1] > pR) pR = pk[1];
    if (pk[3] > pR) pR = pk[3];
    for (; f < frames; ++f) {
        const int32_t idx = f * 2;
        const float oL = src[idx] * gainL;
        const float oR = src[idx + 1] * gainR;
        dst[idx] += oL;
        dst[idx + 1] += oR;
        const float aL = std::abs(oL);
        const float aR = std::abs(oR);
        if (aL > pL) pL = aL;
        if (aR > pR) pR = aR;
    }
#else
    for (int32_t f = 0; f < frames; ++f) {
        const int32_t idx = f * 2;
        const float oL = src[idx] * gainL;
        const float oR = src[idx + 1] * gainR;
        dst[idx] += oL;
        dst[idx + 1] += oR;
        const float aL = std::abs(oL);
        const float aR = std::abs(oR);
        if (aL > pL) pL = aL;
        if (aR > pR) pR = aR;
    }
#endif
    outPeakL = pL;
    outPeakR = pR;
}

inline void clampBuffer(float* buf, int32_t sampleCount, float limit = 1.0f) noexcept {
#if ZAMPLER_HAS_NEON
    const float32x4_t vMax = vdupq_n_f32(limit);
    const float32x4_t vMin = vdupq_n_f32(-limit);
    int32_t i = 0;
    for (; i + 4 <= sampleCount; i += 4) {
        float32x4_t x = vld1q_f32(buf + i);
        vst1q_f32(buf + i, vminq_f32(vMax, vmaxq_f32(vMin, x)));
    }
    for (; i < sampleCount; ++i) {
        if (buf[i] > limit) buf[i] = limit;
        else if (buf[i] < -limit) buf[i] = -limit;
    }
#else
    for (int32_t i = 0; i < sampleCount; ++i) {
        if (buf[i] > limit) buf[i] = limit;
        else if (buf[i] < -limit) buf[i] = -limit;
    }
#endif
}

} // namespace simd
