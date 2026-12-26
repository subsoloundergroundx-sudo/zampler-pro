#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>

/**
 * SPFC (Single-Producer Flow Control / Single-Producer Single-Consumer)
 * Wait-Free Lock-Free Ring Buffer.
 *
 * Guarantees for ultra-low-latency real-time audio threads:
 * - Zero mutexes, zero syscalls, zero CAS retry loops, zero heap allocation
 * - Producer and consumer indices live on separate 64-byte cache lines (zero false sharing)
 * - Strictly acquire/release memory ordering for safe cross-thread publication on ARM64/x86_64
 */
template <typename T, size_t Capacity = 256>
class SpfcRingBuffer {
    static_assert((Capacity >= 2) && ((Capacity & (Capacity - 1)) == 0),
                  "SPFC ring buffer capacity must be a power of 2 >= 2");

public:
    SpfcRingBuffer() noexcept : writeIdx_(0), readIdx_(0) {}

    bool push(const T& item) noexcept {
        const size_t w = writeIdx_.load(std::memory_order_relaxed);
        const size_t r = readIdx_.load(std::memory_order_acquire);
        if ((w - r) >= Capacity) {
            return false; // full: drop gracefully without blocking audio thread
        }
        buffer_[w & (Capacity - 1)] = item;
        writeIdx_.store(w + 1, std::memory_order_release);
        return true;
    }

    /** Overwrites oldest unread slot semantics when latest-value telemetry matters. */
    void pushOverwrite(const T& item) noexcept {
        const size_t w = writeIdx_.load(std::memory_order_relaxed);
        buffer_[w & (Capacity - 1)] = item;
        writeIdx_.store(w + 1, std::memory_order_release);
    }

    bool pop(T& out) noexcept {
        const size_t r = readIdx_.load(std::memory_order_relaxed);
        const size_t w = writeIdx_.load(std::memory_order_acquire);
        if (r == w) {
            return false;
        }
        out = buffer_[r & (Capacity - 1)];
        readIdx_.store(r + 1, std::memory_order_release);
        return true;
    }

    size_t available() const noexcept {
        const size_t w = writeIdx_.load(std::memory_order_acquire);
        const size_t r = readIdx_.load(std::memory_order_acquire);
        return (w >= r) ? (w - r) : 0;
    }

    void reset() noexcept {
        readIdx_.store(0, std::memory_order_relaxed);
        writeIdx_.store(0, std::memory_order_release);
    }

private:
    static constexpr size_t kMask = Capacity - 1;
    T buffer_[Capacity];
    alignas(64) std::atomic<size_t> writeIdx_;
    alignas(64) std::atomic<size_t> readIdx_;
};

/** Wait-free audio-thread telemetry packet transported via SpfcRingBuffer. */
struct SpfcTelemetryPacket {
    float peakL{0.0f};
    float peakR{0.0f};
    float cpuLoad{0.0f};
    int32_t sampleRateHz{48000};
    int32_t burstFrames{192};
    int64_t callbackDurationNs{0};
    uint64_t totalFrames{0};
};

/**
 * MNAT (Monotonic Native Audio Timing) Coordinator.
 * Tracks native sample-rate lock, callback execution budget, and monotonic frame clock
 * entirely with wait-free relaxed atomics so the audio callback stays lock-free.
 */
class MnatAudioTimingCoordinator {
public:
    void onStreamConfigured(int32_t streamSampleRate, int32_t preferredRate, int32_t framesPerBurst) noexcept {
        nativeSampleRate_.store(streamSampleRate, std::memory_order_relaxed);
        framesPerBurst_.store(framesPerBurst, std::memory_order_relaxed);
        const bool locked = (preferredRate <= 0) || (streamSampleRate == preferredRate);
        rateLockedLossless_.store(locked, std::memory_order_relaxed);
        if (streamSampleRate > 0 && framesPerBurst > 0) {
            const int64_t budgetNs = (static_cast<int64_t>(framesPerBurst) * 1000000000LL) / streamSampleRate;
            callbackBudgetNs_.store(budgetNs, std::memory_order_relaxed);
        }
    }

    void recordCallback(int32_t numFrames, int64_t durationNs) noexcept {
        lastDurationNs_.store(durationNs, std::memory_order_relaxed);
        totalFramesProcessed_.fetch_add(static_cast<uint64_t>(numFrames), std::memory_order_relaxed);
        const int64_t budget = callbackBudgetNs_.load(std::memory_order_relaxed);
        if (budget > 0 && durationNs > budget) {
            budgetOverruns_.fetch_add(1, std::memory_order_relaxed);
        }
    }

    bool isRateLockedLossless() const noexcept {
        return rateLockedLossless_.load(std::memory_order_relaxed);
    }

    int32_t getNativeSampleRate() const noexcept {
        return nativeSampleRate_.load(std::memory_order_relaxed);
    }

    int64_t getLastCallbackNs() const noexcept {
        return lastDurationNs_.load(std::memory_order_relaxed);
    }

    uint64_t getTotalFrames() const noexcept {
        return totalFramesProcessed_.load(std::memory_order_relaxed);
    }

    uint32_t getBudgetOverruns() const noexcept {
        return budgetOverruns_.load(std::memory_order_relaxed);
    }

private:
    alignas(64) std::atomic<int32_t> nativeSampleRate_{48000};
    std::atomic<int32_t> framesPerBurst_{192};
    std::atomic<bool> rateLockedLossless_{true};
    std::atomic<int64_t> callbackBudgetNs_{4000000};
    std::atomic<int64_t> lastDurationNs_{0};
    std::atomic<uint64_t> totalFramesProcessed_{0};
    std::atomic<uint32_t> budgetOverruns_{0};
};
